package com.exiledradio.backportcore.light;

import com.exiledradio.backportcore.BackportCore;
import com.exiledradio.backportcore.CoreConfig;
import com.exiledradio.backportcore.terrain.WorldHeights;
import com.exiledradio.backportcore.waterlog.builtin.WaterHooks;
import it.unimi.dsi.fastutil.longs.Long2ObjectMap;
import it.unimi.dsi.fastutil.longs.Long2ObjectOpenHashMap;
import it.unimi.dsi.fastutil.longs.LongArrayFIFOQueue;
import it.unimi.dsi.fastutil.longs.LongIterator;
import it.unimi.dsi.fastutil.longs.LongLinkedOpenHashSet;
import it.unimi.dsi.fastutil.longs.LongOpenHashSet;
import net.minecraft.block.state.IBlockState;
import net.minecraft.init.Blocks;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.ChunkPos;
import net.minecraft.world.EnumSkyBlock;
import net.minecraft.world.World;
import net.minecraft.world.WorldServer;
import net.minecraft.world.chunk.Chunk;
import net.minecraft.world.chunk.NibbleArray;
import net.minecraft.world.chunk.storage.ExtendedBlockStorage;
import net.minecraftforge.event.world.ChunkEvent;
import net.minecraftforge.event.world.WorldEvent;
import net.minecraftforge.fml.common.Loader;
import net.minecraftforge.fml.common.eventhandler.EventPriority;
import net.minecraftforge.fml.common.eventhandler.SubscribeEvent;
import net.minecraftforge.fml.common.gameevent.TickEvent;

import java.util.IdentityHashMap;
import java.util.Map;

/**
 * Core's light engine (P123, docs/PATCHES.md), server worlds only: {@code lighting.engine}, off by default.
 *
 * <p>1.12.2's {@code World.checkLightFor} relights one position at once, through a flood fill that stops 17 blocks
 * out and that does nothing at all unless those 17 blocks are loaded. Light removed farther out stays (the bright
 * spots under a large platform, MC-117067 and MC-117094), checks made while neighbors were missing are lost (worldgen
 * glowstone and torches that light nothing, MC-3329), and a burst of block changes floods the same area again and
 * again. Here, a check only queues its position. The queue is worked when anything needs the light: a light read on
 * the server thread, a chunk sent, a chunk saved, and the end of the world's tick, the way Alfheim and Phosphor wait.
 *
 * <p>The light each block ends with is vanilla's own rule ({@code World.getRawLight}): a block's emission, or 15 for
 * sky light where it sees the sky, else its brightest neighbor's light less its opacity (at least 1; nothing through
 * opacity 15, unless the block glows). Darker light spreads out first, in level order, from 15 down, as far as the
 * light it removes reaches; then brighter light spreads back in from the blocks that kept theirs. No range limit.
 *
 * <p>A position is worked only once its chunk and the eight around it are loaded, so the fill never reaches a missing
 * chunk from a checked position. Until then it waits, kept by chunk, and goes back on the queue when one of those
 * chunks loads (this takes {@link LateLight}'s place while the engine runs). A fill that still meets a missing chunk
 * leaves the block it could not reach waiting the same way, so light carries over the border once that chunk loads.
 *
 * <p>Light is read and written in the chunk's own sections, at the slot {@link WorldHeights} gives each height, so
 * Caves &amp; Cliffs' extended height (y -64 to 319) works. Each change goes to the world's listeners ({@code
 * notifyLightSet}), as {@code World.setLightFor} does: {@link LightUpdates} sends it to players. Opacity is {@link
 * WaterHooks#lightOpacity}, as the patched vanilla checks have it.
 *
 * <p>Steps aside, with one log line, for Alfheim, Phosphor, Hesperus and Cubic Chunks (later: take over from the first
 * three). Server thread only: a read from another thread sees the light as it is.
 */
public final class LightEngine {

    /** Positions as {@code BlockPos.toLong} packs them: x 26 bits, y 12, z 26. */
    private static final int Y_BITS = 12;
    private static final int Z_BITS = 26;
    private static final int X_SHIFT = Y_BITS + Z_BITS;
    private static final long Y_MASK = (1L << Y_BITS) - 1;
    private static final long Z_MASK = (1L << Z_BITS) - 1;
    private static final int MAX_WAITING = 1 << 20;
    /** Tests: after each batch, every block it changed is checked against the rule; mismatches are logged. */
    private static final boolean VERIFY = Boolean.getBoolean("backportcore.lightVerify");
    private final it.unimi.dsi.fastutil.longs.LongArrayList touched = new it.unimi.dsi.fastutil.longs.LongArrayList();
    long verifyBad;
    /** Tests: "x,y,z" of one block whose checks and writes are logged. */
    private static final LongOpenHashSet TRACED = traceKeys(System.getProperty("backportcore.lightTrace"));
    private static final long TRACE = TRACED.isEmpty() ? Long.MIN_VALUE : 0;

    private static LongOpenHashSet traceKeys(String s) {
        LongOpenHashSet set = new LongOpenHashSet();
        if (s != null) {
            for (String one : s.split(";")) {
                String[] a = one.split(",");
                set.add(pack(Integer.parseInt(a[0].trim()), Integer.parseInt(a[1].trim()), Integer.parseInt(a[2].trim())));
            }
        }
        return set;
    }

    private static void trace(String what, long p, Object... more) {
        if (!TRACED.isEmpty() && TRACED.contains(p)) {
            BackportCore.LOGGER.info("Light trace {},{},{} {} {}", unpackX(p), unpackY(p), unpackZ(p), what,
                    java.util.Arrays.toString(more));
        }
    }

    private static final int[] DX = {0, 0, 0, 0, -1, 1};
    private static final int[] DY = {-1, 1, 0, 0, 0, 0};
    private static final int[] DZ = {0, 0, -1, 1, 0, 0};

    private static final Map<World, LightEngine> ENGINES = new IdentityHashMap<World, LightEngine>();
    private static boolean active;
    private static String off = "not set up";
    /** Queued checks over every engine: a light read does nothing more while this is 0. */
    private static int queuedTotal;

    private final WorldServer world;
    private final Thread thread;
    private final boolean sky;
    private final int minY;
    private final int maxY;
    /** Section slot by (section y - minY >> 4), or -1. */
    private final int[] slots;
    private final LongLinkedOpenHashSet[] queued = {new LongLinkedOpenHashSet(), new LongLinkedOpenHashSet()};
    /** Checks waiting for their chunks, by chunk key; per light type. */
    @SuppressWarnings("unchecked")
    private final Long2ObjectOpenHashMap<LongOpenHashSet>[] waiting = new Long2ObjectOpenHashMap[] {
            new Long2ObjectOpenHashMap<LongOpenHashSet>(), new Long2ObjectOpenHashMap<LongOpenHashSet>()};
    private int waitingCount;
    private boolean warnedFull;
    private boolean working;

    private final Long2ObjectOpenHashMap<Chunk> chunks = new Long2ObjectOpenHashMap<Chunk>();
    private final LongArrayFIFOQueue[] darker = new LongArrayFIFOQueue[16];
    private final LongArrayFIFOQueue[] brighter = new LongArrayFIFOQueue[16];
    private final BlockPos.MutableBlockPos at = new BlockPos.MutableBlockPos();

    long checks;
    long changes;
    long nanos;
    long batches;

    private LightEngine(WorldServer world) {
        this.world = world;
        this.thread = Thread.currentThread();
        this.sky = world.provider.hasSkyLight();
        this.minY = WorldHeights.minY(world);
        this.maxY = WorldHeights.maxYExclusive(world);
        this.slots = new int[(this.maxY - this.minY + 15) >> 4];
        for (int i = 0; i < this.slots.length; i++) {
            this.slots[i] = WorldHeights.storageIndex(world, this.minY + (i << 4));
        }
        for (int i = 0; i < 16; i++) {
            this.darker[i] = new LongArrayFIFOQueue();
            this.brighter[i] = new LongArrayFIFOQueue();
        }
    }

    // ---------------------------------------------------------------------------------------------
    // Setup
    // ---------------------------------------------------------------------------------------------

    /** Once, at init: whether the engine runs this game. */
    public static void init() {
        if (!CoreConfig.lighting.engine) {
            off = "lighting.engine is off";
        } else if (Loader.isModLoaded("alfheim")) {
            off = "Alfheim lights the world";
        } else if (Loader.isModLoaded("phosphor-lighting") || Loader.isModLoaded("phosphor")) {
            off = "Phosphor lights the world";
        } else if (Loader.isModLoaded("hesperus")) {
            off = "Hesperus lights the world";
        } else if (Loader.isModLoaded("cubicchunks")) {
            off = "Cubic Chunks lights its own worlds";
        } else {
            off = null;
            active = true;
        }
        BackportCore.LOGGER.info(active ? "Light engine on (server worlds)." : "Light engine off: " + off + ".");
    }

    public static boolean active() {
        return active;
    }

    private static LightEngine of(World world) {
        if (!active || world.isRemote || !(world instanceof WorldServer)) {
            return null;
        }
        LightEngine e = ENGINES.get(world);
        if (e == null) {
            if (world.getMinecraftServer() == null || !world.getMinecraftServer().isCallingFromMinecraftThread()) {
                return null;
            }
            e = new LightEngine((WorldServer) world);
            ENGINES.put(world, e);
        }
        return e;
    }

    // ---------------------------------------------------------------------------------------------
    // Hooks (P123)
    // ---------------------------------------------------------------------------------------------

    /** HEAD of {@code World.checkLightFor}: true to return true at once, the check queued. */
    public static boolean check(World world, EnumSkyBlock type, BlockPos pos) {
        LightEngine e = of(world);
        if (e == null || Thread.currentThread() != e.thread) {
            // Another thread (1.12 runs RCON commands on their own): vanilla's check, as before.
            return false;
        }
        if (type == EnumSkyBlock.SKY && !e.sky) {
            return true;
        }
        int y = pos.getY();
        if (y < e.minY || y >= e.maxY) {
            return true;
        }
        trace("check " + type, pack(pos.getX(), y, pos.getZ()));
        if (e.queued[type.ordinal()].add(pack(pos.getX(), y, pos.getZ()))) {
            queuedTotal++;
        }
        return true;
    }

    /** The chunk whose {@code relightBlock} is running (server thread). */
    private static Chunk relighting;

    /** HEAD of {@code Chunk.relightBlock}. */
    public static void relightStart(Chunk chunk, int x, int y, int z) {
        relighting = chunk;
        LightEngine e = !active ? null : of(chunk.getWorld());
        if (e != null && e.sky && Thread.currentThread() == e.thread) {
            e.keepSections(chunk, x, y, z);
        }
    }

    /**
     * In place of each {@code ExtendedBlockStorage.setSkyLight} call in {@code Chunk.relightBlock}: with the engine
     * running for the chunk's world, the block is checked instead (1.12.2 writes the column straight down, and the
     * light that spread sideways from the old values would stay); otherwise the write, as vanilla.
     */
    public static void relightSky(ExtendedBlockStorage storage, int x, int y, int z, int value) {
        Chunk chunk = relighting;
        LightEngine e = chunk == null || !active ? null : of(chunk.getWorld());
        if (e == null || Thread.currentThread() != e.thread) {
            storage.setSkyLight(x, y, z, value);
            return;
        }
        int wy = storage.getYLocation() + y;
        trace("relightSky", pack((chunk.x << 4) + x, wy, (chunk.z << 4) + z), value);
        if (wy >= e.minY && wy < e.maxY && e.queued[0].add(pack((chunk.x << 4) + x, wy, (chunk.z << 4) + z))) {
            queuedTotal++;
        }
    }

    /**
     * Around {@code generateSkylightMap()} in {@code Chunk.setBlockState} and {@code Chunk.setLightFor} (a new
     * section), which stays in place so other mods' redirects of it still apply: before it the heights and the sky
     * light of the sections that are there are kept; after it ({@link #skyMapAfter}) that light is put back, and the
     * blocks whose column height changed, and the new section's blocks below full light, are checked.
     */
    public static void skyMapBefore(Chunk chunk) {
        mapChunk = null;
        LightEngine e = !active ? null : of(chunk.getWorld());
        if (e == null || Thread.currentThread() != e.thread || !e.sky) {
            return;
        }
        int[] before = chunk.getHeightMap().clone();
        ExtendedBlockStorage[] array = chunk.getBlockStorageArray();
        byte[][] kept = new byte[array.length][];
        for (int i = 0; i < array.length; i++) {
            ExtendedBlockStorage s = array[i];
            NibbleArray sky = s == Chunk.NULL_BLOCK_STORAGE ? null : s.getSkyLight();
            if (sky == null) {
                continue;
            }
            byte[] data = sky.getData();
            boolean fresh = true;
            for (byte b : data) {
                if (b != 0) {
                    fresh = false;
                    break;
                }
            }
            // A section with no sky light at all is the new one (or one never lit): vanilla's values stay for it.
            kept[i] = fresh ? null : data.clone();
        }
        mapChunk = chunk;
        mapEngine = e;
        mapBefore = before;
        mapKept = kept;
    }

    private static Chunk mapChunk;
    private static LightEngine mapEngine;
    private static int[] mapBefore;
    private static byte[][] mapKept;

    /** After {@code generateSkylightMap()}: see {@link #skyMapBefore}. */
    public static void skyMapAfter(Chunk chunk) {
        if (mapChunk != chunk) {
            return;
        }
        mapChunk = null;
        LightEngine e = mapEngine;
        int[] before = mapBefore;
        byte[][] kept = mapKept;
        mapEngine = null;
        mapBefore = null;
        mapKept = null;
        ExtendedBlockStorage[] array = chunk.getBlockStorageArray();
        int bx = chunk.x << 4;
        int bz = chunk.z << 4;
        for (int i = 0; i < array.length; i++) {
            ExtendedBlockStorage s = array[i];
            if (s == Chunk.NULL_BLOCK_STORAGE || s.getSkyLight() == null) {
                continue;
            }
            byte[] data = s.getSkyLight().getData();
            if (kept[i] != null) {
                System.arraycopy(kept[i], 0, data, 0, data.length);
                continue;
            }
            // The new section: the light it read while absent (15 from each column's old height up). The columns whose
            // height changed are checked below.
            java.util.Arrays.fill(data, (byte) 0);
            int base = s.getYLocation();
            for (int lz = 0; lz < 16; lz++) {
                for (int lx = 0; lx < 16; lx++) {
                    for (int ly = Math.max(0, before[lz << 4 | lx] - base); ly < 16; ly++) {
                        s.getSkyLight().set(lx, ly, lz, 15);
                    }
                }
            }
        }
        int[] after = chunk.getHeightMap();
        for (int col = 0; col < 256; col++) {
            if (before[col] != after[col]) {
                int lx = col & 15;
                int lz = col >> 4;
                // Absent sections the height moved across: give them the light they read before.
                for (int sy = (Math.min(before[col], after[col]) - 1) >> 4; sy <= Math.max(before[col], after[col]) >> 4; sy++) {
                    int si = ((sy << 4) - e.minY) >> 4;
                    int slot = si < 0 || si >= e.slots.length ? -1 : e.slots[si];
                    if (slot >= 0 && slot < array.length && array[slot] == Chunk.NULL_BLOCK_STORAGE) {
                        e.create(chunk, array, slot, sy << 4, before);
                    }
                }
                for (int y = Math.min(before[col], after[col]) - 1; y <= Math.max(before[col], after[col]); y++) {
                    e.queueSky(bx + lx, y, bz + lz);
                }
            }
        }
    }

    private void queueSky(int x, int y, int z) {
        if (y >= this.minY && y < this.maxY && this.queued[0].add(pack(x, y, z))) {
            queuedTotal++;
        }
    }

    /** HEAD of {@code Chunk.getLightFor} and {@code Chunk.getLightSubtracted}. */
    public static void read(Chunk chunk) {
        if (queuedTotal != 0) {
            drain(chunk.getWorld());
        }
    }

    /** HEAD of {@code SPacketChunkData(Chunk, int)}. */
    public static void send(Chunk chunk) {
        if (queuedTotal != 0) {
            drain(chunk.getWorld());
        }
    }

    /** HEAD of {@code AnvilChunkLoader.saveChunk}. */
    public static void save(World world) {
        if (queuedTotal != 0) {
            drain(world);
        }
    }

    /** Works every queued check of the world, if it has an engine and this is its thread. */
    public static void drain(World world) {
        if (world == null || world.isRemote) {
            return;
        }
        LightEngine e = ENGINES.get(world);
        if (e != null && !e.working && Thread.currentThread() == e.thread
                && (!e.queued[0].isEmpty() || !e.queued[1].isEmpty())) {
            e.work();
        }
    }

    // ---------------------------------------------------------------------------------------------
    // The batch
    // ---------------------------------------------------------------------------------------------

    private void work() {
        this.working = true;
        long start = System.nanoTime();
        try {
            for (EnumSkyBlock type : EnumSkyBlock.values()) {
                LongLinkedOpenHashSet set = this.queued[type.ordinal()];
                if (!set.isEmpty()) {
                    long[] todo = set.toLongArray();
                    set.clear();
                    queuedTotal -= todo.length;
                    this.run(type, todo);
                }
            }
        } finally {
            this.chunks.clear();
            this.working = false;
            this.batches++;
            this.nanos += System.nanoTime() - start;
        }
    }

    private void run(EnumSkyBlock type, long[] todo) {
        boolean isSky = type == EnumSkyBlock.SKY;
        for (long p : todo) {
            int x = unpackX(p);
            int y = unpackY(p);
            int z = unpackZ(p);
            if (!this.ready(x >> 4, z >> 4)) {
                this.wait(type, p, x >> 4, z >> 4);
                continue;
            }
            this.checks++;
            Chunk c = this.chunk(x >> 4, z >> 4);
            int cur = this.get(c, isSky, x, y, z);
            int raw = this.raw(c, isSky, x, y, z);
            trace("run " + type, p, cur, raw, c.getHeightValue(x & 15, z & 15));
            if (raw > cur) {
                this.set(c, isSky, x, y, z, raw);
                this.brighter[raw].enqueue(p);
            } else if (raw < cur) {
                int own = this.own(c, isSky, x, y, z);
                this.set(c, isSky, x, y, z, own);
                this.darker[cur].enqueue(p);
                if (own > 0) {
                    this.brighter[own].enqueue(p);
                }
            }
        }
        this.darken(type);
        this.brighten(type);
        if (VERIFY) {
            this.verify(isSky);
        }
    }

    private void verify(boolean isSky) {
        int logged = 0;
        for (int i = 0; i < this.touched.size(); i++) {
            long p = this.touched.getLong(i);
            int x = unpackX(p);
            int y = unpackY(p);
            int z = unpackZ(p);
            Chunk c = this.chunk(x >> 4, z >> 4);
            if (c == null || !this.ready(x >> 4, z >> 4)) {
                continue;
            }
            int cur = this.get(c, isSky, x, y, z);
            int raw = this.raw(c, isSky, x, y, z);
            if (cur != raw) {
                this.verifyBad++;
                if (logged++ < 3 && this.verifyBad < 200) {
                    StringBuilder n = new StringBuilder();
                    for (int d = 0; d < 6; d++) {
                        Chunk nc = this.chunk((x + DX[d]) >> 4, (z + DZ[d]) >> 4);
                        n.append(' ').append(nc == null ? -1 : this.get(nc, isSky, x + DX[d], y + DY[d], z + DZ[d]));
                    }
                    BackportCore.LOGGER.warn("Light verify {} {},{},{}: {} should be {} (neighbors d u n s w e:{}; own {} opacity {} height {})",
                            isSky ? "SKY" : "BLOCK", x, y, z, cur, raw, n, this.own(c, isSky, x, y, z),
                            this.opacity(c, isSky, x, y, z), c.getHeightValue(x & 15, z & 15));
                }
            }
        }
        this.touched.clear();
    }

    /** Removes light that came from removed light, level by level from the top; keeps the edges for brighten. */
    private void darken(EnumSkyBlock type) {
        boolean isSky = type == EnumSkyBlock.SKY;
        for (int level = 15; level > 0; level--) {
            LongArrayFIFOQueue q = this.darker[level];
            while (!q.isEmpty()) {
                long p = q.dequeueLong();
                int x = unpackX(p);
                int y = unpackY(p);
                int z = unpackZ(p);
                for (int d = 0; d < 6; d++) {
                    int nx = x + DX[d];
                    int ny = y + DY[d];
                    int nz = z + DZ[d];
                    if (ny < this.minY || ny >= this.maxY) {
                        continue;
                    }
                    Chunk c = this.chunk(nx >> 4, nz >> 4);
                    if (c == null) {
                        this.wait(type, pack(nx, ny, nz), nx >> 4, nz >> 4);
                        continue;
                    }
                    int ln = this.get(c, isSky, nx, ny, nz);
                    if (ln == 0) {
                        continue;
                    }
                    int own = this.own(c, isSky, nx, ny, nz);
                    int opacity = this.opacity(c, isSky, nx, ny, nz);
                    long np = pack(nx, ny, nz);
                    trace("darken from " + x + "," + y + "," + z + " at " + level, np, ln, own, opacity);
                    if (ln > own && (opacity >= 15 || ln <= level - opacity)) {
                        // Could have come from the removed light: remove it too.
                        this.set(c, isSky, nx, ny, nz, own);
                        this.darker[ln].enqueue(np);
                        if (own > 0) {
                            this.brighter[own].enqueue(np);
                        }
                    } else {
                        // Lit from elsewhere: spreads back in (at least at its own light, for a source never lit).
                        if (own > ln) {
                            this.set(c, isSky, nx, ny, nz, own);
                            ln = own;
                        }
                        this.brighter[ln].enqueue(np);
                    }
                }
            }
        }
    }

    private void brighten(EnumSkyBlock type) {
        boolean isSky = type == EnumSkyBlock.SKY;
        // Highest level first. A never-lit source raised to its own light can land in a higher bucket than the one
        // being worked: the loop goes back up to it.
        int level = 15;
        while (level > 1) {
            LongArrayFIFOQueue q = this.brighter[level];
            if (q.isEmpty()) {
                level--;
                continue;
            }
            int top = level;
            {
                long p = q.dequeueLong();
                int x = unpackX(p);
                int y = unpackY(p);
                int z = unpackZ(p);
                Chunk here = this.chunk(x >> 4, z >> 4);
                if (here == null || this.get(here, isSky, x, y, z) != level) {
                    continue;
                }
                for (int d = 0; d < 6; d++) {
                    int nx = x + DX[d];
                    int ny = y + DY[d];
                    int nz = z + DZ[d];
                    if (ny < this.minY || ny >= this.maxY) {
                        continue;
                    }
                    Chunk c = this.chunk(nx >> 4, nz >> 4);
                    if (c == null) {
                        this.wait(type, pack(nx, ny, nz), nx >> 4, nz >> 4);
                        continue;
                    }
                    int opacity = this.opacity(c, isSky, nx, ny, nz);
                    if (opacity >= 15) {
                        continue;
                    }
                    int v = level - opacity;
                    int cur = this.get(c, isSky, nx, ny, nz);
                    if (v > cur && !isSky) {
                        // A source never lit (worldgen's lava): at least its own light.
                        v = Math.max(v, this.own(c, false, nx, ny, nz));
                    }
                    if (v > cur) {
                        this.set(c, isSky, nx, ny, nz, v);
                        if (v > 1) {
                            this.brighter[v].enqueue(pack(nx, ny, nz));
                            top = Math.max(top, v);
                        }
                    }
                }
            }
            level = top;
        }
        this.brighter[1].clear();
        this.brighter[0].clear();
    }

    // ---------------------------------------------------------------------------------------------
    // Vanilla's rule (World.getRawLight)
    // ---------------------------------------------------------------------------------------------

    /** The light the position should have from its own state and its neighbors' current light. */
    private int raw(Chunk c, boolean isSky, int x, int y, int z) {
        int own = this.own(c, isSky, x, y, z);
        if (isSky && own == 15) {
            return 15;
        }
        int opacity = this.opacity(c, isSky, x, y, z);
        if (opacity >= 15) {
            return 0;
        }
        if (own >= 14) {
            return own;
        }
        int best = own;
        for (int d = 0; d < 6; d++) {
            int nx = x + DX[d];
            int ny = y + DY[d];
            int nz = z + DZ[d];
            int ln;
            if (ny >= this.maxY) {
                ln = isSky ? 15 : 0;
            } else if (ny < this.minY) {
                continue;
            } else {
                Chunk n = (nx >> 4) == c.x && (nz >> 4) == c.z ? c : this.chunk(nx >> 4, nz >> 4);
                if (n == null) {
                    continue;
                }
                ln = this.get(n, isSky, nx, ny, nz);
            }
            int v = ln - opacity;
            if (v > best) {
                best = v;
                if (best >= 14) {
                    break;
                }
            }
        }
        return best;
    }

    /**
     * The light a position has by itself: sky light 15 where it sees the sky; block light its emission, none in a
     * block of opacity 15 (a glowing one counts as opacity 1, so it keeps its emission).
     */
    private int own(Chunk c, boolean isSky, int x, int y, int z) {
        if (isSky) {
            return y >= c.getHeightValue(x & 15, z & 15) ? 15 : 0;
        }
        IBlockState state = this.state(c, x, y, z);
        int emit = state.getLightValue(this.world, this.at.setPos(x, y, z));
        return emit <= 0 ? 0 : Math.min(15, emit);
    }

    /**
     * Vanilla's opacity for the light rule: at least 1; for block light, 1 for a block that glows, however opaque
     * (sky light still stops at it: vanilla tests the light type's own emission, 0 for sky).
     */
    private int opacity(Chunk c, boolean isSky, int x, int y, int z) {
        IBlockState state = this.state(c, x, y, z);
        this.at.setPos(x, y, z);
        int opacity = WaterHooks.lightOpacity(state, this.world, this.at);
        if (opacity >= 15 && !isSky && state.getLightValue(this.world, this.at) > 0) {
            return 1;
        }
        return Math.max(1, opacity);
    }

    // ---------------------------------------------------------------------------------------------
    // Chunks and sections
    // ---------------------------------------------------------------------------------------------

    private Chunk chunk(int cx, int cz) {
        long key = ChunkPos.asLong(cx, cz);
        Chunk c = this.chunks.get(key);
        if (c == null) {
            c = this.world.getChunkProvider().getLoadedChunk(cx, cz);
            if (c != null) {
                this.chunks.put(key, c);
            }
        }
        return c;
    }

    private boolean ready(int cx, int cz) {
        for (int dx = -1; dx <= 1; dx++) {
            for (int dz = -1; dz <= 1; dz++) {
                if (this.chunk(cx + dx, cz + dz) == null) {
                    return false;
                }
            }
        }
        return true;
    }

    private ExtendedBlockStorage section(Chunk c, int y) {
        int slot = this.slots[(y - this.minY) >> 4];
        ExtendedBlockStorage[] array = c.getBlockStorageArray();
        return slot < 0 || slot >= array.length ? null : array[slot];
    }

    private IBlockState state(Chunk c, int x, int y, int z) {
        ExtendedBlockStorage s = this.section(c, y);
        return s == Chunk.NULL_BLOCK_STORAGE ? Blocks.AIR.getDefaultState() : s.get(x & 15, y & 15, z & 15);
    }

    private int get(Chunk c, boolean isSky, int x, int y, int z) {
        ExtendedBlockStorage s = this.section(c, y);
        if (s == Chunk.NULL_BLOCK_STORAGE) {
            return isSky && y >= c.getHeightValue(x & 15, z & 15) ? 15 : 0;
        }
        NibbleArray a = isSky ? s.getSkyLight() : s.getBlockLight();
        return a == null ? 0 : a.get(x & 15, y & 15, z & 15);
    }

    /** A new section where there was none, its sky light as the absent section read: 15 where the column sees the sky. */
    private ExtendedBlockStorage create(Chunk c, ExtendedBlockStorage[] array, int slot, int y) {
        return this.create(c, array, slot, y, c.getHeightMap());
    }

    private ExtendedBlockStorage create(Chunk c, ExtendedBlockStorage[] array, int slot, int y, int[] heights) {
        ExtendedBlockStorage s = new ExtendedBlockStorage(y >> 4 << 4, this.sky);
        if (this.sky) {
            NibbleArray skyLight = s.getSkyLight();
            int base = y >> 4 << 4;
            for (int lx = 0; lx < 16; lx++) {
                for (int lz = 0; lz < 16; lz++) {
                    int h = heights[lz << 4 | lx];
                    for (int ly = Math.max(0, h - base); ly < 16; ly++) {
                        skyLight.set(lx, ly, lz, 15);
                    }
                }
            }
        }
        array[slot] = s;
        return s;
    }

    /**
     * Before a column's height changes: the absent sections between its old and new height get their light, so the
     * blocks there keep reading what they read before (an absent section reads 15 above the height and 0 below), and
     * the checks that follow see the change and spread it.
     */
    private void keepSections(Chunk c, int lx, int y, int lz) {
        int old = c.getHeightValue(lx, lz);
        int top = Math.max(old, y);
        int bottom = top;
        BlockPos.MutableBlockPos pos = new BlockPos.MutableBlockPos();
        int bx = c.x << 4;
        int bz = c.z << 4;
        while (bottom > this.minY) {
            pos.setPos(bx + lx, bottom - 1, bz + lz);
            if (WaterHooks.lightOpacity(this.state(c, bx + lx, bottom - 1, bz + lz), this.world, pos) != 0) {
                break;
            }
            bottom--;
        }
        int low = Math.max(this.minY, Math.min(old, bottom) - 1);
        int high = Math.min(this.maxY - 1, Math.max(old, top));
        ExtendedBlockStorage[] array = c.getBlockStorageArray();
        for (int sy = low >> 4; sy <= high >> 4; sy++) {
            int slot = this.slots[((sy << 4) - this.minY) >> 4];
            if (slot >= 0 && slot < array.length && array[slot] == Chunk.NULL_BLOCK_STORAGE) {
                this.create(c, array, slot, sy << 4);
            }
        }
    }

    private void set(Chunk c, boolean isSky, int x, int y, int z, int value) {
        int slot = this.slots[(y - this.minY) >> 4];
        ExtendedBlockStorage[] array = c.getBlockStorageArray();
        if (slot < 0 || slot >= array.length) {
            return;
        }
        ExtendedBlockStorage s = array[slot];
        if (s == Chunk.NULL_BLOCK_STORAGE) {
            if (value == this.get(c, isSky, x, y, z)) {
                return;
            }
            s = this.create(c, array, slot, y);
        }
        NibbleArray a = isSky ? s.getSkyLight() : s.getBlockLight();
        if (a == null || a.get(x & 15, y & 15, z & 15) == value) {
            return;
        }
        if (TRACE != Long.MIN_VALUE) {
            Chunk live = this.world.getChunkProvider().getLoadedChunk(x >> 4, z >> 4);
            trace("set " + (isSky ? "SKY" : "BLOCK"), pack(x, y, z), a.get(x & 15, y & 15, z & 15), value,
                    live == c, live == null ? null : live.getBlockStorageArray()[y >> 4] == s, slot);
        }
        a.set(x & 15, y & 15, z & 15, value);
        if (VERIFY && this.touched.size() < 1_000_000) {
            this.touched.add(pack(x, y, z));
        }
        c.markDirty();
        this.changes++;
        this.world.notifyLightSet(new BlockPos(x, y, z));
    }

    // ---------------------------------------------------------------------------------------------
    // Waiting for chunks
    // ---------------------------------------------------------------------------------------------

    private void wait(EnumSkyBlock type, long p, int cx, int cz) {
        if (this.waitingCount >= MAX_WAITING) {
            if (!this.warnedFull) {
                this.warnedFull = true;
                BackportCore.LOGGER.warn("Light engine: {} light checks are waiting for chunks in {}; dropping more.",
                        this.waitingCount, this.world.provider.getDimensionType().getName());
            }
            return;
        }
        long key = ChunkPos.asLong(cx, cz);
        Long2ObjectOpenHashMap<LongOpenHashSet> map = this.waiting[type.ordinal()];
        LongOpenHashSet set = map.get(key);
        if (set == null) {
            set = new LongOpenHashSet();
            map.put(key, set);
        }
        if (set.add(p)) {
            this.waitingCount++;
        }
    }

    /** A chunk loaded: the checks waiting in it and the eight around it go back on the queue. */
    private void loaded(int cx, int cz) {
        if (this.waitingCount == 0) {
            return;
        }
        for (int t = 0; t < 2; t++) {
            Long2ObjectOpenHashMap<LongOpenHashSet> map = this.waiting[t];
            if (map.isEmpty()) {
                continue;
            }
            for (int dx = -1; dx <= 1; dx++) {
                for (int dz = -1; dz <= 1; dz++) {
                    LongOpenHashSet set = map.remove(ChunkPos.asLong(cx + dx, cz + dz));
                    if (set == null) {
                        continue;
                    }
                    this.waitingCount -= set.size();
                    for (LongIterator it = set.iterator(); it.hasNext(); ) {
                        if (this.queued[t].add(it.nextLong())) {
                            queuedTotal++;
                        }
                    }
                }
            }
        }
    }

    String stats() {
        return String.format("%s: %d batches, %d checks, %d light changes, %.1f ms, %d waiting for chunks%s",
                this.world.provider.getDimensionType().getName(), this.batches, this.checks, this.changes,
                this.nanos / 1e6, this.waitingCount, VERIFY ? ", verify mismatches " + this.verifyBad : "");
    }

    // ---------------------------------------------------------------------------------------------
    // Packing
    // ---------------------------------------------------------------------------------------------

    static long pack(int x, int y, int z) {
        return ((long) x & ((1L << 26) - 1)) << X_SHIFT | ((long) y & Y_MASK) << Z_BITS | ((long) z & Z_MASK);
    }

    static int unpackX(long p) {
        return (int) (p >> X_SHIFT);
    }

    static int unpackY(long p) {
        return (int) (p << (64 - X_SHIFT) >> (64 - Y_BITS));
    }

    static int unpackZ(long p) {
        return (int) (p << (64 - Z_BITS) >> (64 - Z_BITS));
    }

    // ---------------------------------------------------------------------------------------------
    // Events
    // ---------------------------------------------------------------------------------------------

    public static final class Events {

        @SubscribeEvent(priority = EventPriority.HIGHEST)
        public void chunkLoad(ChunkEvent.Load event) {
            World w = event.getWorld();
            if (w == null || w.isRemote) {
                return;
            }
            LightEngine e = ENGINES.get(w);
            if (e != null) {
                Chunk c = event.getChunk();
                e.loaded(c.x, c.z);
            }
        }

        /** Light is final at the end of each world tick (before {@link LightUpdates} sends it). */
        @SubscribeEvent(priority = EventPriority.HIGHEST)
        public void worldTick(TickEvent.WorldTickEvent event) {
            if (event.phase == TickEvent.Phase.END && !event.world.isRemote) {
                drain(event.world);
            }
        }

        @SubscribeEvent
        public void unload(WorldEvent.Unload event) {
            LightEngine e = ENGINES.remove(event.getWorld());
            if (e != null) {
                queuedTotal -= e.queued[0].size() + e.queued[1].size();
                BackportCore.LOGGER.info("Light engine, {}", e.stats());
            }
        }
    }

    /** Every engine's counters, for tests. */
    public static String allStats() {
        StringBuilder b = new StringBuilder();
        for (LightEngine e : ENGINES.values()) {
            b.append(b.length() == 0 ? "" : "; ").append(e.stats());
        }
        return b.length() == 0 ? (active ? "no worlds" : "off: " + off) : b.toString();
    }
}
