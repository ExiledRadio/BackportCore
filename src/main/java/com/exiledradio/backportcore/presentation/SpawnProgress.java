package com.exiledradio.backportcore.presentation;

import com.exiledradio.backportcore.BackportCore;

import net.minecraft.entity.Entity;
import net.minecraft.entity.player.EntityPlayerMP;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.ChunkPos;
import net.minecraft.util.math.MathHelper;
import net.minecraft.world.World;
import net.minecraft.world.chunk.Chunk;
import net.minecraftforge.common.util.FakePlayer;
import net.minecraftforge.event.AttachCapabilitiesEvent;
import net.minecraftforge.event.entity.EntityJoinWorldEvent;
import net.minecraftforge.event.world.ChunkEvent;
import net.minecraftforge.event.world.WorldEvent;
import net.minecraftforge.fml.common.Loader;
import net.minecraftforge.fml.common.eventhandler.SubscribeEvent;
import net.minecraftforge.fml.common.gameevent.TickEvent;

import javax.annotation.Nullable;
import java.lang.reflect.Method;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Which overworld chunks the server has loaded, generated and populated while it prepares the spawn area at
 * startup: what the world-loading grid draws ({@link LoadingStatus} has the mapping from 1.12.2's steps to
 * 1.14's statuses).
 *
 * <p>It records from the moment the server is about to start until it has started, on the integrated and
 * the dedicated server alike, and then keeps a final {@link Snapshot}, which the grid shows until the loading screen
 * closes, and lets the chunks go. The server thread writes; the client's loading screen reads from its own thread,
 * which is why everything here is either a concurrent map or a volatile field.
 *
 * <p>The grid shows from the moment the overworld exists (black, 0%), as 1.14 on show it while the server creates
 * its levels, and centers on the spawn chunk once the spawn is set. The area prepared is 1.12.2's 25 by 25 chunks
 * around the spawn chunk, or what a backport makes of it: Trails &amp; Tales Backport prepares 1.20.5's 5 by 5 (its
 * {@code spawnChunkRadius}), Tricky Trials Backport none (1.21.9 removed spawn chunks). The percentage is the share
 * of that area loaded, as 1.12.2's own "Preparing spawn area" log line counts.
 *
 * <p>With nothing prepared (1.21.9's rule, Tricky Trials' default), 1.21.9's {@code LevelLoadingScreen} tracks the
 * chunks loading around the joining player instead ({@code PrepareSpawnTask}: the 7 by 7 around the player's spawn
 * chunk, the screen's focus moved there). On an integrated server this then keeps recording after the server has
 * started, in every dimension: the grid moves to the first player's chunk as the player joins the world, and the
 * percentage is {@code LevelLoadProgressTracker}'s, 10 for the server's start and one for each of the 49 chunks full. Only
 * the chunks that 7 by 7 needs are drawn ({@link #PLAYER_VIEW_RADIUS}), so it fills as a square, as 1.21.9's. The
 * client's join screen ({@code JoinLoadingScreen}) ends it with {@link #release()}; 40 seconds after the player
 * joined, or if no one joins within two minutes, the server ends it itself.
 */
public final class SpawnProgress {

    /** 1.12.2's spawn square: 12 chunks each side of the spawn chunk (192 blocks). */
    public static final int SPAWN_RADIUS = 12;
    /** 1.14.1's grid: 43 by 43 chunks, 21 each side of the spawn chunk. */
    public static final int GRID_RADIUS = 21;
    /** 1.21.9's {@code PrepareSpawnTask.PREPARE_CHUNK_RADIUS}: the 7 by 7 chunks around the player's spawn chunk. */
    public static final int PLAYER_RADIUS = 3;
    /**
     * How far the grid shows chunks around the joining player: the 7 by 7, and the chunks 1.12.2 needs for it to be full
     * ({@link LoadingStatus#FULL}: every neighbor populated, which needs theirs generated). 1.21.9 likewise shows only
     * the chunks its {@code PLAYER_SPAWN} ticket generates, a square; 1.12.2's view-distance loading, nearest first,
     * would otherwise draw a disc.
     */
    public static final int PLAYER_VIEW_RADIUS = PLAYER_RADIUS + 2;
    /** 1.21.9's {@code LevelLoadProgressTracker.PREPARE_SERVER_WEIGHT}; the player's chunks weigh one each (49). */
    static final int SERVER_WEIGHT = 10;
    /** How long the player stage records at most: before anyone joins, and after the first player joined. */
    private static final long JOIN_WAIT_MS = 120000L;
    /** As long as the join screen may stay up (it waits while chunks keep loading: minutes in a large pack's first world). */
    private static final long JOINED_WAIT_MS = JoinShield.MAX_MS;

    /** The classes that resize {@code initialWorldChunkLoad}'s area (their {@code prepareBlocks()}), first found wins. */
    private static final String[][] AREA_OWNERS = {
            {"trailsandtalesbackport", "com.exiledradio.trailsandtalesbackport.mechanics.SpawnChunks"},
            {"trickytrialsbackport", "com.exiledradio.trickytrialsbackport.tweaks.SpawnChunks"},
    };

    /** By dimension, then chunk. */
    private static final ConcurrentHashMap<Integer, Map<Long, Chunk>> CHUNKS = new ConcurrentHashMap<Integer, Map<Long, Chunk>>();
    private static volatile boolean active;
    /** True after the server has started with nothing prepared, while the first player joins (1.21.9). */
    private static volatile boolean playerStage;
    /** True once the first player has joined in the player stage: {@link #center} is then the player's chunk. */
    private static volatile boolean playerJoined;
    /** That player, on the server, while recording. */
    @Nullable
    private static volatile EntityPlayerMP joined;
    /** The dimension the grid shows: the overworld, or the joining player's. */
    private static volatile int dimension;
    private static volatile long stageEnds;
    /** For the self-tests: the prepared radius in place of the installed backports' answer (below 0 for none). */
    @Nullable
    private static volatile Integer testRadius;
    /** True once the overworld has been made (its capabilities attached), before its spawn is set. */
    private static volatile boolean worldMade;
    @Nullable
    private static volatile ChunkPos center;
    /** The prepared square's radius in chunks around the spawn chunk; below 0, nothing is prepared. */
    private static volatile int prepared = SPAWN_RADIUS;
    @Nullable
    private static volatile Snapshot last;

    private SpawnProgress() {
    }

    /** The server is about to start: forget the last world's chunks and record this one's. */
    public static void start() {
        CHUNKS.clear();
        center = null;
        worldMade = false;
        playerStage = false;
        playerJoined = false;
        joined = null;
        dimension = 0;
        prepared = SPAWN_RADIUS;
        last = null;
        active = true;
    }

    /**
     * The server has started: keep the final picture and let the chunks go; or, when nothing was prepared and a player
     * of this game will join (an integrated server), go on recording the chunks loading around that player (1.21.9).
     */
    public static void finish(boolean playerJoins) {
        if (active && playerJoins && prepared < 0) {
            stageEnds = System.currentTimeMillis() + JOIN_WAIT_MS;
            playerStage = true;
            return;
        }
        end();
    }

    /** The join screen has closed (or the server stops): the player stage is over. */
    public static void release() {
        if (playerStage) {
            end();
        }
    }

    /** The server has stopped: nothing more to record. */
    public static void stop() {
        if (active) {
            end();
        }
    }

    private static void end() {
        if (active) {
            last = snapshot(GRID_RADIUS);
        }
        active = false;
        playerStage = false;
        joined = null;
        CHUNKS.clear();
    }

    /** @return true after the server has started with nothing prepared, until the first player's join screen closes */
    public static boolean isPlayerStage() {
        return active && playerStage;
    }

    /**
     * @return how many chunks the server holds loaded in the grid's dimension while recording, or -1: the join screen
     * reads a change as the server still loading
     */
    public static int chunksLoaded() {
        if (!active) {
            return -1;
        }
        Map<Long, Chunk> chunks = CHUNKS.get(dimension);
        return chunks == null ? 0 : chunks.size();
    }

    /** @return true once the first player has joined in the player stage (the grid is then around the player) */
    public static boolean playerJoined() {
        return active && playerStage && playerJoined;
    }

    /**
     * @return true when every chunk of the joining player's 7 by 7 is full, as 1.21.9's {@code PrepareSpawnTask} waits
     * for before it places the player; also when there is no player stage (any more)
     */
    public static boolean playerAreaLoaded() {
        if (!isPlayerStage()) {
            return true;
        }
        return playerJoined && fullAround(PLAYER_RADIUS) >= fullable();
    }

    /**
     * Whether a chunk near the joining player gets done at all. The server loads the square of its view radius around the
     * player's chunk and no more, and 1.12.2 populates a chunk once those to its south and east are there: the last row
     * there never is (short of other loading). And its idea of the player's chunk is a cast to int, one further than the
     * client's in the first block of a chunk at negative coordinates. Both matter at a view radius of 3 only.
     *
     * @param edge 1 for a chunk that is sent to the player, 2 for one that is {@link LoadingStatus#FULL} (its neighbors done too)
     */
    public static boolean comes(int x, int z, int edge) {
        EntityPlayerMP player = joined;
        if (player == null) {
            return true;
        }
        // PlayerChunkMap.addPlayer, which runs just after the join event, sets the managed position.
        boolean managed = player.managedPosX != 0.0D || player.managedPosZ != 0.0D;
        int px = (int) (managed ? player.managedPosX : player.posX) >> 4;
        int pz = (int) (managed ? player.managedPosZ : player.posZ) >> 4;
        int r = MathHelper.clamp(player.server.getPlayerList().getViewDistance(), 3, 32);
        return x >= px - r + edge - 1 && x <= px + r - edge && z >= pz - r + edge - 1 && z <= pz + r - edge;
    }

    /** @return how many chunks of the joining player's 7 by 7 can become full: 49 but at a short render distance */
    private static int fullable() {
        ChunkPos c = center;
        int n = 0;
        for (int dx = -PLAYER_RADIUS; dx <= PLAYER_RADIUS; dx++) {
            for (int dz = -PLAYER_RADIUS; dz <= PLAYER_RADIUS; dz++) {
                n += c == null || comes(c.x + dx, c.z + dz, 2) ? 1 : 0;
            }
        }
        return n;
    }

    /**
     * A singleplayer world starts loading (the client, before its server thread runs): the last world's picture is
     * no longer what the grid shows.
     */
    public static void loadBegins() {
        if (!active) {
            last = null;
        }
    }

    /** @return true while the server is preparing its spawn area and this is recording */
    public static boolean isActive() {
        return active;
    }

    /**
     * @return true while the grid has something to show: from the moment the overworld exists while recording, and
     * the final picture once the server has started
     */
    public static boolean showsGrid() {
        return active ? worldMade || center != null : last != null;
    }

    /**
     * @return the spawn chunk, once the overworld has loaded and set its spawn, or the joining player's chunk in the
     * player stage; null before
     */
    @Nullable
    public static ChunkPos center() {
        if (!active) {
            Snapshot s = last;
            return s == null ? null : s.center;
        }
        return center;
    }

    /** @return the prepared square's radius in chunks around the spawn chunk (12 in 1.12.2); below 0 when none */
    public static int preparedRadius() {
        if (!active) {
            Snapshot s = last;
            return s == null ? SPAWN_RADIUS : s.prepared;
        }
        return prepared;
    }

    /** @return the picture taken when the last server finished starting, or null */
    @Nullable
    public static Snapshot last() {
        return last;
    }

    /** @return the status of the chunk {@code dx, dz} chunks from the spawn chunk, or null if none recorded */
    @Nullable
    public static LoadingStatus status(int dx, int dz) {
        if (!active) {
            Snapshot s = last;
            return s == null ? null : s.at(dx, dz);
        }
        ChunkPos c = center;
        if (c == null) {
            return null;
        }
        if (playerStage && playerJoined && Math.max(Math.abs(dx), Math.abs(dz)) > PLAYER_VIEW_RADIUS) {
            return null;
        }
        return statusAt(c.x + dx, c.z + dz);
    }

    /**
     * @return the percentage of the prepared square loaded so far, 0 to 100; with nothing prepared, 1.21.9's: 0 while
     * the server starts, then 10 of 59 for the start and one for each of the joining player's 49 chunks
     */
    public static int percent() {
        if (!active) {
            Snapshot s = last;
            return s == null ? 0 : s.percent;
        }
        ChunkPos c = center;
        if (c == null) {
            return 0;
        }
        int r = prepared;
        if (r < 0) {
            // LevelLoadProgressTracker: the server's start weighs 10, each of the player's 49 chunks 1.
            int player = fullable();
            if (!playerStage) {
                return 0;
            }
            int loaded = playerJoined ? fullAround(PLAYER_RADIUS) : 0;
            return Math.min(100, (SERVER_WEIGHT + loaded) * 100 / (SERVER_WEIGHT + player));
        }
        int side = r * 2 + 1;
        return Math.min(100, loadedAround(r) * 100 / (side * side));
    }

    /** @return how many chunks of the square of radius r around the grid's center have loaded */
    private static int loadedAround(int r) {
        ChunkPos c = center;
        if (c == null) {
            return 0;
        }
        Map<Long, Chunk> chunks = chunks(dimension);
        int loaded = 0;
        for (int dx = -r; dx <= r; dx++) {
            for (int dz = -r; dz <= r; dz++) {
                if (chunks.containsKey(ChunkPos.asLong(c.x + dx, c.z + dz))) {
                    loaded++;
                }
            }
        }
        return loaded;
    }

    /** @return how many chunks of the square of radius r around the grid's center are full */
    private static int fullAround(int r) {
        ChunkPos c = center;
        if (c == null) {
            return 0;
        }
        int full = 0;
        for (int dx = -r; dx <= r; dx++) {
            for (int dz = -r; dz <= r; dz++) {
                if (statusAt(c.x + dx, c.z + dz) == LoadingStatus.FULL) {
                    full++;
                }
            }
        }
        return full;
    }

    private static Map<Long, Chunk> chunks(int dim) {
        Map<Long, Chunk> chunks = CHUNKS.get(dim);
        if (chunks == null) {
            chunks = new ConcurrentHashMap<Long, Chunk>();
            Map<Long, Chunk> before = CHUNKS.putIfAbsent(dim, chunks);
            if (before != null) {
                chunks = before;
            }
        }
        return chunks;
    }

    /** @return every cell of a {@code (2 * radius + 1)} square around the spawn chunk, and the percentage */
    public static Snapshot snapshot(int radius) {
        int side = radius * 2 + 1;
        LoadingStatus[] cells = new LoadingStatus[side * side];
        for (int z = 0; z < side; z++) {
            for (int x = 0; x < side; x++) {
                cells[z * side + x] = status(x - radius, z - radius);
            }
        }
        return new Snapshot(radius, cells, percent(), center(), preparedRadius());
    }

    @Nullable
    private static LoadingStatus statusAt(int x, int z) {
        Map<Long, Chunk> chunks = chunks(dimension);
        Chunk chunk = chunks.get(ChunkPos.asLong(x, z));
        if (chunk == null) {
            return null;
        }
        if (!chunk.isTerrainPopulated()) {
            return LoadingStatus.LIQUID_CARVERS;
        }
        boolean allGenerated = true;
        boolean allPopulated = true;
        for (int dx = -1; dx <= 1; dx++) {
            for (int dz = -1; dz <= 1; dz++) {
                if (dx == 0 && dz == 0) {
                    continue;
                }
                Chunk n = chunks.get(ChunkPos.asLong(x + dx, z + dz));
                if (n == null) {
                    allGenerated = false;
                    allPopulated = false;
                } else if (!n.isTerrainPopulated()) {
                    allPopulated = false;
                }
            }
        }
        return allPopulated ? LoadingStatus.FULL : allGenerated ? LoadingStatus.LIGHT : LoadingStatus.FEATURES;
    }

    /**
     * The radius {@code initialWorldChunkLoad} prepares: 1.12.2's 12, or what the backport that patches its 192
     * answers ({@code prepareBlocks()}, in blocks; negative runs its loops no times). Read once the overworld exists,
     * since Trails &amp; Tales' answer follows the overworld's {@code spawnChunkRadius} rule.
     */
    static int areaRadius() {
        Integer test = testRadius;
        if (test != null) {
            return test < 0 ? -1 : test;
        }
        for (String[] owner : AREA_OWNERS) {
            if (!Loader.isModLoaded(owner[0])) {
                continue;
            }
            try {
                Method m = Class.forName(owner[1]).getMethod("prepareBlocks");
                int blocks = ((Number) m.invoke(null)).intValue();
                return blocks < 0 ? -1 : blocks / 16;
            } catch (ReflectiveOperationException | RuntimeException e) {
                BackportCore.LOGGER.debug("Loading screen: no spawn area size from {} ({})", owner[0], e.toString());
            }
        }
        return SPAWN_RADIUS;
    }

    /** Registered on Forge's event bus by Core. */
    public static final class Events {

        @SubscribeEvent
        public void onChunkLoad(ChunkEvent.Load event) {
            World world = event.getWorld();
            if (active && !world.isRemote) {
                Chunk chunk = event.getChunk();
                chunks(world.provider.getDimension()).put(ChunkPos.asLong(chunk.x, chunk.z), chunk);
            }
        }

        @SubscribeEvent
        public void onChunkUnload(ChunkEvent.Unload event) {
            World world = event.getWorld();
            if (active && !world.isRemote) {
                chunks(world.provider.getDimension()).remove(ChunkPos.asLong(event.getChunk().x, event.getChunk().z));
            }
        }

        /**
         * The first player enters its world ({@code PlayerList.playerLoggedIn}, before the player's chunks are
         * queued): 1.21.9's {@code PrepareSpawnTask} moves the screen's focus to the player's spawn chunk.
         */
        @SubscribeEvent
        public void onJoin(EntityJoinWorldEvent event) {
            World world = event.getWorld();
            Entity entity = event.getEntity();
            if (playerStage && !playerJoined && active && !world.isRemote && entity instanceof EntityPlayerMP
                    && !(entity instanceof FakePlayer)) {
                dimension = world.provider.getDimension();
                center = new ChunkPos(MathHelper.floor(entity.posX) >> 4, MathHelper.floor(entity.posZ) >> 4);
                stageEnds = System.currentTimeMillis() + JOINED_WAIT_MS;
                joined = (EntityPlayerMP) entity;
                playerJoined = true;
            }
        }

        /** Ends a player stage no join screen ended (no client screen, or no one joined). */
        @SubscribeEvent
        public void onServerTick(TickEvent.ServerTickEvent event) {
            if (event.phase == TickEvent.Phase.END && playerStage && System.currentTimeMillis() > stageEnds) {
                release();
            }
        }

        /**
         * The overworld is being made ({@code WorldServer.init}), before it finds its spawn: the grid shows from here,
         * as 1.14's screen shows while the server creates its levels.
         */
        @SubscribeEvent
        public void onWorldMade(AttachCapabilitiesEvent<World> event) {
            World world = event.getObject();
            if (active && world != null && !world.isRemote && world.provider != null && world.provider.getDimension() == 0) {
                worldMade = true;
            }
        }

        /** The overworld's spawn is final by now: it is what the spawn square is laid out around. */
        @SubscribeEvent
        public void onWorldLoad(WorldEvent.Load event) {
            World world = event.getWorld();
            if (active && !world.isRemote && world.provider.getDimension() == 0) {
                BlockPos spawn = world.getSpawnPoint();
                prepared = areaRadius();
                center = new ChunkPos(spawn.getX() >> 4, spawn.getZ() >> 4);
                worldMade = true;
            }
        }
    }

    /** A picture of the grid: cells row by row (z, then x), null for chunks never loaded. */
    public static final class Snapshot {
        public final int radius;
        public final int side;
        public final LoadingStatus[] cells;
        public final int percent;
        @Nullable
        public final ChunkPos center;
        /** The prepared square's radius around the spawn chunk; below 0 when nothing was prepared. */
        public final int prepared;

        Snapshot(int radius, LoadingStatus[] cells, int percent, @Nullable ChunkPos center, int prepared) {
            this.radius = radius;
            this.side = radius * 2 + 1;
            this.cells = cells;
            this.percent = percent;
            this.center = center;
            this.prepared = prepared;
        }

        /** @return the cell {@code dx, dz} chunks from the spawn chunk, or null outside the picture */
        @Nullable
        public LoadingStatus at(int dx, int dz) {
            if (Math.abs(dx) > this.radius || Math.abs(dz) > this.radius) {
                return null;
            }
            return this.cells[(dz + this.radius) * this.side + dx + this.radius];
        }
    }

    /** For Core's self-tests: {@link #testRadius}. */
    public static void setRadiusForTests(Integer value) {
        testRadius = value;
    }

    /** For Core's self-tests: {@link #testRadius}. */
    public static Integer testRadiusForTests() {
        return testRadius;
    }
}
