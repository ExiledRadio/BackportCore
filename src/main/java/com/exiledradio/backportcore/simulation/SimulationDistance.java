package com.exiledradio.backportcore.simulation;

import com.exiledradio.backportcore.BackportCore;
import com.exiledradio.backportcore.CoreConfig;
import com.exiledradio.backportcore.presentation.Presentation;

import com.google.common.base.Predicate;
import com.google.common.collect.AbstractIterator;
import com.google.common.collect.ImmutableSetMultimap;
import net.minecraft.entity.Entity;
import net.minecraft.entity.EntityLiving;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.entity.player.EntityPlayerMP;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.management.PlayerChunkMap;
import net.minecraft.server.management.PlayerChunkMapEntry;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.ChunkPos;
import net.minecraft.util.math.MathHelper;
import net.minecraft.world.World;
import net.minecraft.world.WorldProvider;
import net.minecraft.world.WorldServer;
import net.minecraft.world.chunk.Chunk;
import net.minecraftforge.event.world.WorldEvent;
import net.minecraftforge.fml.common.FMLCommonHandler;
import net.minecraftforge.fml.common.Loader;
import net.minecraftforge.fml.common.ModContainer;
import net.minecraftforge.fml.common.eventhandler.EventPriority;
import net.minecraftforge.fml.common.eventhandler.SubscribeEvent;
import net.minecraftforge.fml.relauncher.ReflectionHelper;

import java.lang.ref.WeakReference;
import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.util.Iterator;
import java.util.List;

import javax.annotation.Nullable;

/**
 * 1.18's Simulation Distance on 1.12.2's server: entities, block entities, block ticks, random ticks and natural
 * spawning run only near players, apart from render distance, which still decides what is loaded. Patch P46
 * ({@code asm/SimulationDistanceTransformer}) and one event.
 *
 * <p>26.3's {@code DistanceManager}: each player puts a ticket on their chunk at level {@code 31 - distance}
 * ({@code ChunkLevel.byStatus(ENTITY_TICKING) - simulationDistance}), and levels rise by one a chunk in every
 * direction. A chunk at level 31 or lower ticks entities and its scheduled block and fluid ticks
 * ({@code inEntityTickingRange}; {@code LevelTicks} runs only there) and spawns mobs; at 32 or lower, block entities and
 * random ticks ({@code inBlockTickingRange}). So with the square (chessboard) distance {@code d} from a player's chunk:
 * entities and scheduled ticks at {@code d <= distance}, block entities and random ticks at {@code d <= distance + 1}.
 * Entities outside still get their despawn check ({@code ServerLevel.tick} calls {@code checkDespawn} first).
 *
 * <p>What 1.12.2 keeps loaded and ticking for other reasons ticks as before: chunks a mod keeps loaded (Forge's chunk
 * tickets, as 1.18's forced chunks) and the spawn chunks (1.18 keeps them ticking too). Random ticks reach the whole
 * block-ticking area, as 26.3 (since 1.21.5 every fully loaded chunk is random-ticked, with no player needed nearby):
 * 1.12.2's {@code PlayerChunkMap.getChunkIterator} keeps only chunks within 128 blocks of a player, so P46 builds the
 * list from the player chunk map itself ({@link #randomTickChunks}). Lightning still needs a player within 128 blocks
 * (26.3's 8 chunks), as before.
 *
 * <p>Where the distance comes from: the game's own world (and a LAN world it opens) from the Video Settings option, as
 * 1.18's {@code IntegratedServer} ({@code max(2, option)}), once the newest version shows it; a dedicated server from
 * {@code simulation-distance} in server.properties (1.18's default 10), once a 1.18 or later backport is installed.
 * Otherwise none: 1.12.2's ticking.
 */
public final class SimulationDistance {

    /** 1.18's server.properties key and default. */
    public static final String PROPERTY = "simulation-distance";
    public static final int DEFAULT_SERVER = 10;

    /** The distance in force, in chunks; 0 for none (1.12.2's ticking). */
    private static volatile int distance;
    /** From the client thread: the option's value while it is shown, else 0. */
    private static volatile int fromClient;
    private static boolean dedicated;

    /** For the self-tests: what was held back. */
    private static volatile int skippedEntities;
    private static volatile int skippedTiles;
    private static volatile int deferredTicks;
    private static volatile int skippedChunks;
    private static volatile int deniedSpawns;

    private static Method despawn;
    private static boolean despawnBroken;

    private SimulationDistance() {
    }

    /** @return the distance in force, in chunks, or 0 for none */
    public static int distance() {
        return distance;
    }

    /** For the self-test: sets the distance directly (0 for none); the next server start sets it again. */
    public static void set(int chunks) {
        distance = Math.max(0, chunks);
    }

    /** From the client tick: the Video Settings option, or 0 while it is not shown. */
    public static void fromClient(int chunks) {
        fromClient = chunks;
        if (!dedicated) {
            MinecraftServer server = FMLCommonHandler.instance().getMinecraftServerInstance();
            int want = chunks <= 0 ? 0 : Math.max(2, chunks);
            if (server != null && server.isSinglePlayer() && want != distance) {
                BackportCore.LOGGER.info("Changing simulation distance to {}", want);
                distance = want;
            }
        }
    }

    /** From Core's server-about-to-start: where the distance comes from for this server. */
    public static void serverAboutToStart(MinecraftServer server) {
        dedicated = server.isDedicatedServer();
        if (dedicated) {
            // Core's simulation.forceOnServers: the distance without a 1.18+ backport (off by default).
            boolean on = Presentation.newest().isAtLeast("1.18") || CoreConfig.simulation.forceOnServers;
            int d = on ? Math.max(2, DedicatedProperties.simulationDistance(server)) : 0;
            String test = selfTest();
            if (d > 0 && test != null) {
                // A backport's headless self-test server has no players, so only spawn chunks would tick.
                BackportCore.LOGGER.info("Simulation distance off for the self-test ({} is set)", test);
                d = 0;
            }
            distance = d;
            if (d > 0) {
                BackportCore.LOGGER.info("Simulation distance {} ({} in server.properties{})", d, PROPERTY,
                        Presentation.newest().isAtLeast("1.18") ? "" : ", simulation.forceOnServers");
            }
        } else {
            distance = fromClient <= 0 ? 0 : Math.max(2, fromClient);
        }
    }

    /** @return the {@code <modid>.selftest} system property a loaded mod's self-test run sets (the family's convention), or null */
    @Nullable
    private static String selfTest() {
        for (ModContainer mod : Loader.instance().getActiveModList()) {
            String key = mod.getModId() + ".selftest";
            if (System.getProperty(key) != null) {
                return key;
            }
        }
        return null;
    }

    // ---- The rule --------------------------------------------------------------------------------------------------

    /** @return true when chunk ({@code cx}, {@code cz}) is within {@code reach} chunks (square) of a player, kept loaded by a mod, or a spawn chunk */
    static boolean near(World world, int cx, int cz, int reach) {
        List<EntityPlayer> players = world.playerEntities;
        for (int i = 0, n = players.size(); i < n; i++) {
            EntityPlayer p = players.get(i);
            if (Math.abs(p.chunkCoordX - cx) <= reach && Math.abs(p.chunkCoordZ - cz) <= reach) {
                return true;
            }
        }
        if (world.provider.getDimensionType().shouldLoadSpawn() && world.isSpawnChunk(cx, cz)) {
            return true;
        }
        ImmutableSetMultimap<ChunkPos, ?> forced = persistentChunks(world);
        return !forced.isEmpty() && forced.containsKey(new ChunkPos(cx, cz));
    }

    /** One world's force-loaded chunks as read at one world time. */
    private static final class Forced {
        final WeakReference<World> world;
        final long time;
        final ImmutableSetMultimap<ChunkPos, ?> chunks;

        Forced(World world, long time, ImmutableSetMultimap<ChunkPos, ?> chunks) {
            this.world = new WeakReference<World>(world);
            this.time = time;
            this.chunks = chunks;
        }
    }

    private static volatile Forced forced;

    /**
     * Forge's force-loaded chunks for the world, read once per world tick. {@code World.getPersistentChunks} goes through
     * a synchronized map each call, and {@link #near} is asked for every scheduled tick outside the distance (thousands a
     * tick while new terrain's water and lava wait): 69 of 127 seconds of a flying server's tick (Spark, 2026-11-28).
     * The answer is an immutable snapshot, so one per tick is the same answer.
     */
    private static ImmutableSetMultimap<ChunkPos, ?> persistentChunks(World world) {
        long time = world.getTotalWorldTime();
        Forced f = forced;
        if (f == null || f.time != time || f.world.get() != world) {
            f = new Forced(world, time, world.getPersistentChunks());
            forced = f;
        }
        return f.chunks;
    }

    /** @return true while the distance applies to this world (a server world, a distance set) */
    private static boolean applies(World world) {
        return distance > 0 && !world.isRemote;
    }

    /** @return true when entities and scheduled ticks at this block run (26.3's {@code inEntityTickingRange}) */
    public static boolean entityTicking(World world, BlockPos pos) {
        return !applies(world) || near(world, pos.getX() >> 4, pos.getZ() >> 4, distance);
    }

    /** @return true when block entities and random ticks in this chunk run (26.3's {@code inBlockTickingRange}) */
    public static boolean blockTicking(World world, int cx, int cz) {
        return !applies(world) || near(world, cx, cz, distance + 1);
    }

    // ---- P46's hooks -----------------------------------------------------------------------------------------------

    /**
     * P46, after {@code World.updateEntityWithOptionalForce}'s area check (reached only for a forced update of an
     * entity that is not a player): an entity outside the distance gets only its despawn check, as 26.3's
     * {@code ServerLevel.tick}. Answering false skips the tick, as an unloaded area does in 1.12.2 (Forge's
     * {@code EntityEvent.CanUpdate} may still let it tick).
     */
    public static boolean entityArea(boolean loaded, World world, Entity entity) {
        if (!loaded || !applies(world)) {
            return loaded;
        }
        int cx = MathHelper.floor(entity.posX) >> 4;
        int cz = MathHelper.floor(entity.posZ) >> 4;
        if (near(world, cx, cz, distance) || entity.isBeingRidden() && hasPlayerPassenger(entity)) {
            return true;
        }
        skippedEntities++;
        if (entity instanceof EntityLiving && !entity.isDead) {
            checkDespawn((EntityLiving) entity);
        }
        return false;
    }

    private static boolean hasPlayerPassenger(Entity entity) {
        for (Entity e : entity.getRecursivePassengers()) {
            if (e instanceof EntityPlayer) {
                return true;
            }
        }
        return false;
    }

    private static void checkDespawn(EntityLiving entity) {
        if (despawnBroken) {
            return;
        }
        try {
            if (despawn == null) {
                despawn = ReflectionHelper.findMethod(EntityLiving.class, "despawnEntity", "func_70623_bb");
            }
            despawn.invoke(entity);
        } catch (Exception e) {
            despawnBroken = true;
            BackportCore.LOGGER.warn("Simulation distance: no despawn check for entities outside it ({})", e.toString());
        }
    }

    /** P46, in place of {@code World.updateEntities}' {@code isBlockLoaded(pos, false)} before a block entity's tick. */
    public static boolean tileLoaded(World world, BlockPos pos, boolean allowEmpty) {
        if (!world.isBlockLoaded(pos, allowEmpty)) {
            return false;
        }
        if (blockTicking(world, pos.getX() >> 4, pos.getZ() >> 4)) {
            return true;
        }
        skippedTiles++;
        return false;
    }

    /**
     * P46, in place of {@code WorldServer.tickUpdates}' {@code isAreaLoaded(pos, pos)}: a scheduled tick outside the
     * distance waits (1.12.2 schedules it again for the next tick, as for an unloaded area), as 26.3's
     * {@code LevelTicks} keeps it until its chunk ticks.
     */
    public static boolean scheduledTickLoaded(World world, BlockPos from, BlockPos to) {
        // The distance first: a few comparisons per player, where isAreaLoaded walks the chunk map. Both refusals
        // wait the same way, and outside the distance is most of what waits (thousands of water and lava ticks a tick
        // over new terrain or a melting frozen ocean: isAreaLoaded was 27% of a 108 ms client tick, Spark 2026-11-28).
        if (!entityTicking(world, from)) {
            deferredTicks++;
            return false;
        }
        return world.isAreaLoaded(from, to);
    }

    /**
     * P46, in place of {@code WorldServer.updateBlocks}' {@code getPersistentChunkIterable(iterator)}: the chunks that
     * random-tick are those inside the distance ({@link #blockTicking}), not 1.12.2's 128 blocks of a player, so with the
     * distance the list comes from the player chunk map itself ({@link #simulatedChunks}); Forge's force-loaded chunks
     * still join it. Chunks outside the distance get only their lighting work (what the loop does first:
     * {@code enqueueRelightChecks} and {@code onTick}); thunder, ice and snow and random ticks are left to the chunks
     * inside.
     */
    public static Iterator<Chunk> randomTickChunks(World world, Iterator<Chunk> chunks) {
        if (!applies(world)) {
            return world.getPersistentChunkIterable(chunks);
        }
        Iterator<Chunk> all = world.getPersistentChunkIterable(simulatedChunks(world, chunks));
        return new AbstractIterator<Chunk>() {
            @Override
            protected Chunk computeNext() {
                while (all.hasNext()) {
                    Chunk c = all.next();
                    if (blockTicking(world, c.x, c.z)) {
                        return c;
                    }
                    skippedChunks++;
                    c.enqueueRelightChecks();
                    c.onTick(false);
                }
                return endOfData();
            }
        };
    }

    /** Set (as a system property) by P46 when {@code updateBlocks}' lightning check goes through {@link #lightning}. */
    public static final String LIGHTNING_HOOKED = "backportcore.p46.lightning";

    private static Field entries;
    private static boolean entriesBroken;
    /** For the self-test: chunks the list took that 1.12.2's 128 blocks would have left out. */
    private static volatile int fartherChunks;

    /**
     * {@code PlayerChunkMap.getChunkIterator} with its 128-block test replaced by {@link #blockTicking}: every entry's
     * loaded chunk, the ones waiting for light or never ticked as before (their lighting runs wherever they are), the
     * rest when inside the distance. Only when P46 also hooked the lightning (so a chunk past 128 blocks gets no
     * lightning, as before); otherwise, or if the entries cannot be read, 1.12.2's own list.
     */
    @SuppressWarnings("unchecked")
    private static Iterator<Chunk> simulatedChunks(final World world, Iterator<Chunk> vanilla) {
        if (entriesBroken || !(world instanceof WorldServer) || System.getProperty(LIGHTNING_HOOKED) == null) {
            return vanilla;
        }
        PlayerChunkMap map = ((WorldServer) world).getPlayerChunkMap();
        List<PlayerChunkMapEntry> list;
        try {
            if (entries == null) {
                entries = ReflectionHelper.findField(PlayerChunkMap.class, "entries", "field_111193_e");
            }
            list = (List<PlayerChunkMapEntry>) entries.get(map);
        } catch (Exception e) {
            entriesBroken = true;
            BackportCore.LOGGER.warn("Simulation distance: random ticks stay within 128 blocks of a player ({})", e.toString());
            return vanilla;
        }
        final Iterator<PlayerChunkMapEntry> it = list.iterator();
        return new AbstractIterator<Chunk>() {
            @Override
            protected Chunk computeNext() {
                while (it.hasNext()) {
                    PlayerChunkMapEntry entry = it.next();
                    Chunk chunk = entry.getChunk();
                    if (chunk == null) {
                        continue;
                    }
                    if (!chunk.isLightPopulated() && chunk.isTerrainPopulated() || !chunk.wasTicked()) {
                        return chunk;
                    }
                    if (blockTicking(world, chunk.x, chunk.z)) {
                        if (!entry.hasPlayerMatchingInRange(128.0D, NOT_SPECTATOR)) {
                            fartherChunks++;
                        }
                        return chunk;
                    }
                }
                return endOfData();
            }
        };
    }

    /** 1.12.2's {@code PlayerChunkMap.NOT_SPECTATOR} (private there). */
    private static final Predicate<EntityPlayerMP> NOT_SPECTATOR = new Predicate<EntityPlayerMP>() {
        @Override
        public boolean apply(@Nullable EntityPlayerMP player) {
            return player != null && !player.isSpectator();
        }
    };

    /**
     * P46, in place of {@code WorldServer.updateBlocks}' {@code provider.canDoLightning(chunk)}: lightning needs a
     * player within 128 blocks of the chunk (26.3's 8 chunks) or a force-loaded chunk, as 1.12.2's list had it, so the
     * farther chunks {@link #simulatedChunks} adds get random ticks, ice and snow but no lightning.
     */
    public static boolean lightning(WorldProvider provider, Chunk chunk) {
        if (!provider.canDoLightning(chunk)) {
            return false;
        }
        World world = chunk.getWorld();
        // updateBlocks strikes only while it thunders (its own flag1, read before the loop), so without thunder the
        // answer is never used: skip the player search, asked for every chunk every tick (0.25% of the server thread
        // flying into new chunks, 2026-12-01 Spark profile). Weather only changes in updateWeather, before the loop.
        if (!world.isThundering()) {
            return false;
        }
        if (!applies(world) || !(world instanceof WorldServer)) {
            return true;
        }
        PlayerChunkMapEntry entry = ((WorldServer) world).getPlayerChunkMap().getEntry(chunk.x, chunk.z);
        if (entry != null && entry.hasPlayerMatchingInRange(128.0D, NOT_SPECTATOR)) {
            return true;
        }
        ImmutableSetMultimap<ChunkPos, ?> forced = persistentChunks(world);
        return !forced.isEmpty() && forced.containsKey(chunk.getPos());
    }

    // ---- Natural spawning ------------------------------------------------------------------------------------------

    /**
     * Natural spawning ({@code WorldEntitySpawner.findChunksForSpawning}, through {@code getSpawnListEntryForTypeAt})
     * finds nothing to spawn outside the distance, as 26.3 spawns only in entity-ticking chunks. Spawners are block
     * entities (held back above) and chunk generation's animals do not ask this, so neither is touched.
     */
    public static final class Events {
        @SubscribeEvent(priority = EventPriority.LOWEST)
        public void onPotentialSpawns(WorldEvent.PotentialSpawns event) {
            World world = event.getWorld();
            if (world instanceof WorldServer && applies(world) && !event.isCanceled() && !entityTicking(world, event.getPos())) {
                deniedSpawns++;
                event.setCanceled(true);
            }
        }
    }

    public static int skippedEntities() {
        return skippedEntities;
    }

    public static int skippedTiles() {
        return skippedTiles;
    }

    public static int deferredTicks() {
        return deferredTicks;
    }

    public static int deniedSpawns() {
        return deniedSpawns;
    }

    public static int fartherChunks() {
        return fartherChunks;
    }

    public static int skippedChunks() {
        return skippedChunks;
    }
}
