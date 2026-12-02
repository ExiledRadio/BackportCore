package com.exiledradio.backportcore.presentation;

import com.exiledradio.backportcore.BackportCore;

import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.ChunkPos;
import net.minecraft.world.World;
import net.minecraft.world.chunk.Chunk;
import net.minecraftforge.event.AttachCapabilitiesEvent;
import net.minecraftforge.event.world.ChunkEvent;
import net.minecraftforge.event.world.WorldEvent;
import net.minecraftforge.fml.common.Loader;
import net.minecraftforge.fml.common.eventhandler.SubscribeEvent;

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
 * of that area loaded, as 1.12.2's own "Preparing spawn area" log line counts; with nothing to prepare it is 100.
 */
public final class SpawnProgress {

    /** 1.12.2's spawn square: 12 chunks each side of the spawn chunk (192 blocks). */
    public static final int SPAWN_RADIUS = 12;
    /** 1.14.1's grid: 43 by 43 chunks, 21 each side of the spawn chunk. */
    public static final int GRID_RADIUS = 21;

    /** The classes that resize {@code initialWorldChunkLoad}'s area (their {@code prepareBlocks()}), first found wins. */
    private static final String[][] AREA_OWNERS = {
            {"trailsandtalesbackport", "com.exiledradio.trailsandtalesbackport.mechanics.SpawnChunks"},
            {"trickytrialsbackport", "com.exiledradio.trickytrialsbackport.tweaks.SpawnChunks"},
    };

    private static final Map<Long, Chunk> CHUNKS = new ConcurrentHashMap<Long, Chunk>();
    private static volatile boolean active;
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
        prepared = SPAWN_RADIUS;
        last = null;
        active = true;
    }

    /** The server has started: keep the final picture, let the chunks go. */
    public static void finish() {
        if (active) {
            last = snapshot(GRID_RADIUS);
        }
        active = false;
        CHUNKS.clear();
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

    /** @return the spawn chunk, once the overworld has loaded and set its spawn; null before */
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
        return statusAt(c.x + dx, c.z + dz);
    }

    /** @return the percentage of the prepared square loaded so far, 0 to 100 (100 when nothing is prepared) */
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
            return 100;
        }
        int loaded = 0;
        for (int dx = -r; dx <= r; dx++) {
            for (int dz = -r; dz <= r; dz++) {
                if (CHUNKS.containsKey(ChunkPos.asLong(c.x + dx, c.z + dz))) {
                    loaded++;
                }
            }
        }
        int side = r * 2 + 1;
        return Math.min(100, loaded * 100 / (side * side));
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
        Chunk chunk = CHUNKS.get(ChunkPos.asLong(x, z));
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
                Chunk n = CHUNKS.get(ChunkPos.asLong(x + dx, z + dz));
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
            if (active && !world.isRemote && world.provider.getDimension() == 0) {
                Chunk chunk = event.getChunk();
                CHUNKS.put(ChunkPos.asLong(chunk.x, chunk.z), chunk);
            }
        }

        @SubscribeEvent
        public void onChunkUnload(ChunkEvent.Unload event) {
            World world = event.getWorld();
            if (active && !world.isRemote && world.provider.getDimension() == 0) {
                CHUNKS.remove(ChunkPos.asLong(event.getChunk().x, event.getChunk().z));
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
}
