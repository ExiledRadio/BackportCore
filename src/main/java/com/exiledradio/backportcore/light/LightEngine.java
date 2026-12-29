package com.exiledradio.backportcore.light;

import com.exiledradio.backportcore.BackportCore;
import com.exiledradio.backportcore.CoreConfig;
import com.exiledradio.backportcore.asm.LightTakeover;
import com.exiledradio.backportcore.terrain.WorldHeights;
import com.exiledradio.backportcore.waterlog.builtin.BuiltinWater;
import com.exiledradio.backportcore.waterlog.builtin.ChunkWater;
import com.exiledradio.backportcore.waterlog.builtin.WaterHooks;
import com.exiledradio.backportcore.waterlog.builtin.WaterStore;
import it.unimi.dsi.fastutil.longs.Long2IntOpenHashMap;
import it.unimi.dsi.fastutil.longs.Long2ObjectMap;
import it.unimi.dsi.fastutil.longs.Long2ObjectOpenHashMap;
import it.unimi.dsi.fastutil.longs.LongArrayFIFOQueue;
import it.unimi.dsi.fastutil.longs.LongArrayList;
import it.unimi.dsi.fastutil.longs.LongIterator;
import it.unimi.dsi.fastutil.longs.LongLinkedOpenHashSet;
import it.unimi.dsi.fastutil.longs.LongOpenHashSet;
import net.minecraft.block.Block;
import net.minecraft.block.material.Material;
import net.minecraft.block.state.IBlockState;
import net.minecraft.init.Blocks;
import net.minecraft.server.management.PlayerChunkMapEntry;
import net.minecraft.util.math.BlockPos;
import net.minecraft.world.IBlockAccess;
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

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Set;
import java.util.WeakHashMap;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Future;
import java.util.Map;

/**
 * Core's light engine (P123, docs/PATCHES.md): {@code lighting.engine}, on by default.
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
 * <p>Server worlds work on the server thread. The client's world has an engine of its own on the client thread ({@code
 * lighting.client}, {@code light.client.LightEngineClient}), worked a few milliseconds a frame; its reads never wait.
 * New chunks get their sky gaps and light sources worked at once ({@code lighting.worldgenSky}, {@code
 * worldgenSources}), which 1.12.2 leaves until a player is near.
 *
 * <p>With Alfheim, Phosphor or Hesperus installed, their mixins are switched off before they apply ({@code
 * asm.LightTakeover}, P127) and this engine runs; if that fails it steps aside for them, with a warning. It steps aside
 * for Cubic Chunks and for Pulsar (a whole engine of its own). Any other thread: a read sees the light as it is, a check runs vanilla's.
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
    private final LongArrayList touched = new LongArrayList();
    long verifyBad;
    /** Tests: "x,y,z" of one block whose checks and writes are logged. */
    private static final LongOpenHashSet TRACED = traceKeys(System.getProperty("backportcore.lightTrace"));
    private static final long TRACE = TRACED.isEmpty() ? Long.MIN_VALUE : 0;
    /** Light trace on: call sites build their message only then. */
    private static final boolean TRACING = !TRACED.isEmpty();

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
                    Arrays.toString(more));
        }
    }

    private static final int[] DX = {0, 0, 0, 0, -1, 1};
    private static final int[] DY = {-1, 1, 0, 0, 0, 0};
    private static final int[] DZ = {0, 0, -1, 1, 0, 0};

    private static final Map<World, LightEngine> ENGINES = new IdentityHashMap<World, LightEngine>();
    private static boolean active;
    private static String off = "not set up";
    /** Queued checks over the server's engines: a light read does nothing more while this is 0. Server thread. */
    private static int queuedTotal;

    /**
     * Multi-Core's light thread ({@link #useThread}): server worlds' batches run there, and reads do not wait (Mode B).
     * Null: batches run on the server thread, and light reads wait for them (Mode A, as Alfheim).
     */
    private static volatile ExecutorService executor;
    /** The client's engine, for {@link #clientWorld}, and the client thread (set by {@code client/LightEngineClient}). */
    private static LightEngine client;
    private static World clientWorld;
    private static Thread clientThread;
    /** Per thread side (0 server, 1 client): the chunk whose relightBlock runs, and the sky map kept around generateSkylightMap. */
    private static final Chunk[] RELIGHTING = new Chunk[2];
    private static final Chunk[] MAP_CHUNK = new Chunk[2];
    private static final LightEngine[] MAP_ENGINE = new LightEngine[2];
    private static final int[][] MAP_BEFORE = new int[2][];
    private static final byte[][][] MAP_KEPT = new byte[2][][];

    /** Client thread: the client's world now ({@code null} when it leaves one). */
    public static void clientWorld(World world) {
        clientThread = Thread.currentThread();
        clientWorld = world;
    }

    private static int side() {
        return Thread.currentThread() == clientThread ? 1 : 0;
    }

    /** One more queued check (the server's count; the client's engine keeps its own). */
    private void added() {
        if (!this.remote && executor == null) {
            queuedTotal++;
        }
    }

    private final World world;
    /** The client's world (its engine never adds to {@link #queuedTotal}, which is the server thread's). */
    private final boolean remote;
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
    /**
     * Chunks whose waiting checks were let go (the chunk unloaded with them, or the waiting list was full): relit from
     * their columns and sources once the chunks around them are loaded. A chunk key each, where a check is a long.
     */
    private final LongOpenHashSet relight = new LongOpenHashSet();
    long relit;
    private boolean working;

    private final Long2ObjectOpenHashMap<Chunk> chunks = new Long2ObjectOpenHashMap<Chunk>();

    // Mode B (light thread). The server thread adds checks to incoming while a batch runs on the thread; the thread
    // owns queued, waiting, chunks and the light it writes until the batch is joined.
    private final LongLinkedOpenHashSet[] incoming = {new LongLinkedOpenHashSet(), new LongLinkedOpenHashSet()};
    /** Mode B: the chunks incoming's checks are in, so a chunk send far from them needn't work the queue. */
    private final LongOpenHashSet incomingChunks = new LongOpenHashSet();
    /** Mode B: incoming's checks by chunk, so a chunk send takes those around it without walking all of incoming. */
    @SuppressWarnings("unchecked")
    private final Long2ObjectOpenHashMap<LongArrayList>[] incomingBy = new Long2ObjectOpenHashMap[] {
            new Long2ObjectOpenHashMap<LongArrayList>(), new Long2ObjectOpenHashMap<LongArrayList>()};
    private final long[] lastByKey = new long[2];
    private final LongArrayList[] lastByList = new LongArrayList[2];
    /** Checks the thread could not do (a block that reads the world, a new section, a chunk it was not given). */
    private final LongLinkedOpenHashSet[] deferred = {new LongLinkedOpenHashSet(), new LongLinkedOpenHashSet()};
    /** Light changes made on the thread, told to the world's listeners on the server thread. */
    private final LongArrayList lit = new LongArrayList();
    /** Chunks loaded while a batch ran: their waiting checks go back once it is joined. */
    private final LongArrayList loadedLater = new LongArrayList();
    /** The chunks the thread was given (present in chunks, or known to be absent). */
    private final LongOpenHashSet known = new LongOpenHashSet();
    /** Given chunks that hold built-in water (its opacity is read from the world). */
    private final LongOpenHashSet waterChunks = new LongOpenHashSet();
    private final long[][] batchTodo = new long[2][];
    private Future<?> pending;
    long handovers;
    long waitNanos;
    long deferredCount;
    long failures;
    private final LongArrayFIFOQueue[] darker = new LongArrayFIFOQueue[16];
    private final LongArrayFIFOQueue[] brighter = new LongArrayFIFOQueue[16];
    private final BlockPos.MutableBlockPos at = new BlockPos.MutableBlockPos();

    long checks;
    long changes;
    long nanos;
    long batches;

    private LightEngine(World world) {
        this.world = world;
        this.remote = world.isRemote;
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
        String other = otherEngine();
        if (!CoreConfig.lighting.engine) {
            off = "lighting.engine is off";
        } else if (Loader.isModLoaded("cubicchunks")) {
            off = "Cubic Chunks lights its own worlds";
        } else if (Loader.isModLoaded("pulsar")) {
            // Pulsar (Cleanroom) is a whole light engine of its own, RGB light and all, hooked where this one is
            // (World.checkLightFor, Chunk.getLightFor, chunk sends): it is left to light the world.
            off = "Pulsar lights the world";
        } else if (other != null) {
            // P127 could not switch its mixins off (they were read first, or this mixin version has no way to).
            off = other + " lights the world (its mixins were already loaded)";
            BackportCore.LOGGER.warn("Light engine off: {}'s lighting mixins could not be switched off, so {} lights"
                    + " the world as before.", other, other);
        } else {
            off = null;
            active = true;
        }
        BackportCore.LOGGER.info(active ? "Light engine on." : "Light engine off: " + off + ".");
        List<String> taken = new ArrayList<String>();
        if (Loader.isModLoaded("alfheim") && LightTakeover.OFF.contains("mixins.alfheim.json")) {
            taken.add("Alfheim");
        }
        if (Loader.isModLoaded("phosphor-lighting") && LightTakeover.OFF.contains("mixins.phosphor.json")) {
            taken.add(Loader.instance().getIndexedModList().get("phosphor-lighting").getName().contains("Hesperus")
                    ? "Hesperus" : "Phosphor");
        }
        if (active && !taken.isEmpty()) {
            BackportCore.LOGGER.warn("Backport Core's light engine replaces {}: its lighting changes are switched off."
                    + " {} can be removed.", String.join(" and ", taken), taken.size() == 1 ? "It" : "They");
        }
    }

    /** The light engine mod whose mixins changed {@code World}, if any (their interfaces are on it). */
    private static String otherEngine() {
        for (Class<?> i : World.class.getInterfaces()) {
            String n = i.getName();
            if (n.startsWith("dev.redstudio.alfheim.")) {
                return "Alfheim";
            }
            if (n.startsWith("me.jellysquid.mods.phosphor.")) {
                return Loader.isModLoaded("phosphor-lighting")
                        && Loader.instance().getIndexedModList().get("phosphor-lighting").getName().contains("Hesperus")
                        ? "Hesperus" : "Phosphor";
            }
        }
        return null;
    }

    public static boolean active() {
        return active;
    }

    private static LightEngine of(World world) {
        if (!active) {
            return null;
        }
        if (world.isRemote) {
            // The client's own world only (not the fake worlds some mods render with), on the client thread.
            LightEngine c = client;
            if (c != null && c.world == world) {
                return Thread.currentThread() == clientThread ? c : null;
            }
            if (world != clientWorld || Thread.currentThread() != clientThread || !CoreConfig.lighting.client) {
                return null;
            }
            client = new LightEngine(world);
            return client;
        }
        if (!(world instanceof WorldServer)) {
            return null;
        }
        LightEngine e = ENGINES.get(world);
        if (e == null) {
            if (world.getMinecraftServer() == null || !world.getMinecraftServer().isCallingFromMinecraftThread()) {
                return null;
            }
            e = new LightEngine(world);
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
        if (TRACING) {
            trace("check " + type, pack(pos.getX(), y, pos.getZ()));
        }
        if (e.remote) {
            // The client: a block change's light is worked before the change is drawn, as vanilla's is. Celeritas
            // meshes a changed section in this frame's render pass; a check still queued behind a backlog (chunks
            // streaming in) would draw the torch with the old light, then again with the new: a flicker. So the
            // newest checks go first, and the first few of each frame are worked at once.
            if (e.queued[type.ordinal()].addAndMoveToFirst(pack(pos.getX(), y, pos.getZ())) && !e.working
                    && e.immediate < CLIENT_IMMEDIATE) {
                e.immediate++;
                e.work(CLIENT_IMMEDIATE);
            }
            return true;
        }
        e.enqueue(type.ordinal(), pack(pos.getX(), y, pos.getZ()));
        return true;
    }

    /** Client checks worked at once each frame; past this a burst (an explosion, a fill) waits for the frame budget. */
    private static final int CLIENT_IMMEDIATE = 64;
    /** Client checks worked at once this frame. */
    private int immediate;

    /** HEAD of {@code Chunk.relightBlock}. */
    public static void relightStart(Chunk chunk, int x, int y, int z) {
        RELIGHTING[side()] = chunk;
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
        Chunk chunk = RELIGHTING[side()];
        LightEngine e = chunk == null || !active ? null : of(chunk.getWorld());
        if (e == null || Thread.currentThread() != e.thread) {
            storage.setSkyLight(x, y, z, value);
            return;
        }
        int wy = storage.getYLocation() + y;
        if (TRACING) {
            trace("relightSky", pack((chunk.x << 4) + x, wy, (chunk.z << 4) + z), value);
        }
        if (wy >= e.minY && wy < e.maxY) {
            e.enqueue(0, pack((chunk.x << 4) + x, wy, (chunk.z << 4) + z));
        }
    }

    /**
     * Around {@code generateSkylightMap()} in {@code Chunk.setBlockState} and {@code Chunk.setLightFor} (a new
     * section), which stays in place so other mods' redirects of it still apply: before it the heights and the sky
     * light of the sections that are there are kept; after it ({@link #skyMapAfter}) that light is put back, and the
     * blocks whose column height changed, and the new section's blocks below full light, are checked.
     */
    public static void skyMapBefore(Chunk chunk) {
        int side = side();
        MAP_CHUNK[side] = null;
        LightEngine e = !active ? null : of(chunk.getWorld());
        if (e == null || Thread.currentThread() != e.thread || !e.sky) {
            return;
        }
        // It keeps and puts back the sky light of whole sections: the light thread must not be writing them.
        e.join();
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
        MAP_CHUNK[side] = chunk;
        MAP_ENGINE[side] = e;
        MAP_BEFORE[side] = before;
        MAP_KEPT[side] = kept;
    }

    /** After {@code generateSkylightMap()}: see {@link #skyMapBefore}. */
    public static void skyMapAfter(Chunk chunk) {
        int side = side();
        if (MAP_CHUNK[side] != chunk) {
            return;
        }
        MAP_CHUNK[side] = null;
        LightEngine e = MAP_ENGINE[side];
        int[] before = MAP_BEFORE[side];
        byte[][] kept = MAP_KEPT[side];
        MAP_ENGINE[side] = null;
        MAP_BEFORE[side] = null;
        MAP_KEPT[side] = null;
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
            Arrays.fill(data, (byte) 0);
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

    /**
     * In {@code Chunk.setBlockState}, a new section made for a block, before it goes into the chunk: its sky light as the
     * absent section read (15 from each column's height up). 1.12.2 leaves it at 0 unless the block is at or above its
     * column's height (then the sky map fills it): a block placed under a tree or a structure's upper part left the whole
     * section dark, lit only by what crept in from its sides, and the shadow stayed once what stood above was gone.
     */
    public static void newSection(Chunk chunk, ExtendedBlockStorage s) {
        if (!active || s == null || s.getSkyLight() == null) {
            return;
        }
        World w = chunk.getWorld();
        if (w == null || !w.provider.hasSkyLight()) {
            return;
        }
        NibbleArray sky = s.getSkyLight();
        int base = s.getYLocation();
        for (int lz = 0; lz < 16; lz++) {
            for (int lx = 0; lx < 16; lx++) {
                for (int ly = Math.max(0, chunk.getHeightValue(lx, lz) - base); ly < 16; ly++) {
                    sky.set(lx, ly, lz, 15);
                }
            }
        }
    }

    /**
     * A saved chunk loaded: a block in the open (at or above its column's height, nothing at all above it) with sky light
     * below 15 is checked, and the light spreads on from there: a section left dark by {@link #newSection}'s bug before
     * it was fixed, whose cover was cut away later. Blocks under something the height map leaves out (Dynamic Trees'
     * crowns) are left as they are.
     */
    private void darkAboveGround(Chunk c) {
        ExtendedBlockStorage[] array = c.getBlockStorageArray();
        int bx = c.x << 4;
        int bz = c.z << 4;
        int found = 0;
        for (int lz = 0; lz < 16; lz++) {
            for (int lx = 0; lx < 16; lx++) {
                int from = c.getHeightValue(lx, lz);
                // Above the highest block of any kind in the column.
                int top = Integer.MIN_VALUE;
                for (int i = array.length - 1; i >= 0 && top == Integer.MIN_VALUE; i--) {
                    ExtendedBlockStorage s = array[i];
                    if (s == Chunk.NULL_BLOCK_STORAGE || s.isEmpty()) {
                        continue;
                    }
                    for (int ly = 15; ly >= 0; ly--) {
                        if (s.get(lx, ly, lz).getMaterial() != Material.AIR) {
                            top = s.getYLocation() + ly;
                            break;
                        }
                    }
                }
                if (top != Integer.MIN_VALUE) {
                    from = Math.max(from, top + 1);
                }
                for (ExtendedBlockStorage s : array) {
                    if (s == Chunk.NULL_BLOCK_STORAGE || s.getSkyLight() == null) {
                        continue;
                    }
                    int base = s.getYLocation();
                    NibbleArray sky = s.getSkyLight();
                    for (int ly = Math.max(0, from - base); ly < 16; ly++) {
                        if (sky.get(lx, ly, lz) != 15) {
                            this.queueSky(bx + lx, base + ly, bz + lz);
                            found++;
                        }
                    }
                }
            }
        }
        if (found != 0) {
            this.darkRepaired += found;
            this.darkChunks++;
        }
    }

    long darkRepaired;
    long darkChunks;

    private void queueSky(int x, int y, int z) {
        if (y >= this.minY && y < this.maxY) {
            this.enqueue(0, pack(x, y, z));
        }
    }

    /** A check from the server thread: on the queue, or (Mode B) on incoming, which the light thread never touches. */
    private void enqueue(int type, long p) {
        if (executor != null && !this.remote) {
            if (this.incoming[type].add(p)) {
                long key = ChunkPos.asLong(unpackX(p) >> 4, unpackZ(p) >> 4);
                if (key != this.lastIncoming) {
                    this.lastIncoming = key;
                    this.incomingChunks.add(key);
                }
                LongArrayList list = this.lastByList[type];
                if (list == null || key != this.lastByKey[type]) {
                    list = this.incomingBy[type].get(key);
                    if (list == null) {
                        list = new LongArrayList();
                        this.incomingBy[type].put(key, list);
                    }
                    this.lastByKey[type] = key;
                    this.lastByList[type] = list;
                }
                list.add(p);
            }
        } else if (this.queued[type].add(p)) {
            this.added();
        }
    }

    /**
     * HEAD of {@code Chunk.checkLight()} (light population, from the chunk's first ticks): true to return at once.
     * 1.12.2 checks every open block below each column's first opaque one and every emitter, thousands of checks a
     * chunk, and does it all again every tick while a neighbor is missing. The engine queues the chunk's sky gaps
     * (against the neighbors there, both ways) and its emitters once; checks whose neighbors are missing wait for them.
     * The chunk is marked light-populated when vanilla marks it: once the chunks around it are loaded (in a world with
     * sky); until then each tick asks again and only that is tested. Light-populated is half of
     * {@code Chunk.isPopulated}, which lets the chunk be sent: with the chunks around it loaded, every population that
     * writes into it has run. Marked earlier, the chunk went to players before its neighbors' population wrote into
     * it, and worldgen that writes without telling clients (Quark's stone, structure pieces) left blocks the client
     * never got.
     */
    public static boolean chunkLight(Chunk chunk) {
        World w = chunk.getWorld();
        if (w == null || w.isRemote) {
            return false;
        }
        LightEngine e = of(w);
        if (e == null || Thread.currentThread() != e.thread) {
            return false;
        }
        chunk.setTerrainPopulated(true);
        boolean around = !w.provider.hasSkyLight() || w.isAreaLoaded(new BlockPos((chunk.x << 4) - 1, 0, (chunk.z << 4) - 1),
                new BlockPos((chunk.x << 4) + 16, w.getSeaLevel(), (chunk.z << 4) + 16));
        boolean first = e.lightQueued.add(chunk);
        if (around) {
            chunk.setLightPopulated(true);
            e.lightQueued.remove(chunk);
        }
        if (!first) {
            // Queued on an earlier tick: it only waited for the chunks around it.
            return true;
        }
        long t = System.nanoTime();
        if (e.sky) {
            e.skyGaps(chunk);
        }
        e.sources(chunk, true);
        e.genNanos += System.nanoTime() - t;
        e.lightPopulations++;
        return true;
    }

    long lightPopulations;
    /** Chunks whose light population is queued and that wait for the chunks around them (server thread only). */
    private final Set<Chunk> lightQueued = Collections.newSetFromMap(new WeakHashMap<Chunk, Boolean>());

    /** HEAD of {@code Chunk.getLightFor} and {@code Chunk.getLightSubtracted}. */
    public static void read(Chunk chunk) {
        // Mode B: reads see the light as it is (at most a tick and a batch behind); queuedTotal stays 0.
        if (queuedTotal != 0) {
            drain(chunk.getWorld());
        }
    }

    /**
     * HEAD of {@code PlayerChunkMapEntry.sendToPlayers}, Mode B: true holds the chunk's first send (the entry tries
     * again next tick) while light checks in it or the eight around it wait for the light thread, so the thread does
     * them instead of the send's sync on the server thread. A chunk is held {@link #HOLD_TICKS} times at most; then
     * it is sent and its 3 x 3 synced here, as before.
     */
    public static boolean holdSend(PlayerChunkMapEntry entry) {
        if (executor == null || entry.isSentToPlayers()) {
            return false;
        }
        Chunk chunk = entry.getChunk();
        if (chunk == null || !chunk.isPopulated()) {
            return false;
        }
        LightEngine e = ENGINES.get(chunk.getWorld());
        if (e == null || Thread.currentThread() != e.thread || e.working) {
            return false;
        }
        long key = ChunkPos.asLong(chunk.x, chunk.z);
        boolean pendingNear;
        if (e.pending != null && !e.pending.isDone()) {
            // The thread is still on the last batch: its chunks may be these.
            pendingNear = true;
        } else {
            e.join();
            pendingNear = !e.deferred[0].isEmpty() || !e.deferred[1].isEmpty() || e.incomingNear(chunk.x, chunk.z);
        }
        if (!pendingNear) {
            e.held.remove(key);
            return false;
        }
        int n = e.held.get(key);
        if (n >= HOLD_TICKS) {
            e.held.remove(key);
            e.sendsHeldOut++;
            return false;
        }
        if (n == 0 && e.held.size() >= 4096) {
            // Entries of chunks that unloaded before their send.
            e.held.clear();
            e.held.trim(TABLE);
        }
        e.held.put(key, n + 1);
        e.sendsHeld++;
        return true;
    }

    /** Ticks a chunk's first send waits for the light thread at most. */
    static final int HOLD_TICKS = 3;
    private final Long2IntOpenHashMap held = new Long2IntOpenHashMap();
    long sendsHeld;
    long sendsHeldOut;

    /** HEAD of {@code SPacketChunkData(Chunk, int)}. */
    public static void send(Chunk chunk) {
        if (executor != null) {
            LightEngine e = ENGINES.get(chunk.getWorld());
            if (e != null && Thread.currentThread() == e.thread && !e.working) {
                // Light reaches 15 blocks: checks two chunks away or more can't change this one. The batch on the
                // light thread is taken first; checks it gave back (rare) may be anywhere, so they mean a full sync.
                e.join();
                if (e.deferred[0].isEmpty() && e.deferred[1].isEmpty() && !e.incomingNear(chunk.x, chunk.z)) {
                    e.sendsSkipped++;
                    return;
                }
                if (!e.working) {
                    // Only the checks in the chunk and the eight around it; the rest go to the light thread at the
                    // tick's end (a full sync here worked the whole tick's checks on the server thread).
                    e.syncAround(chunk.x - 1, chunk.z - 1, chunk.x + 1, chunk.z + 1);
                    return;
                }
            }
            sync(chunk.getWorld());
        } else if (queuedTotal != 0) {
            drain(chunk.getWorld());
        }
    }

    private boolean incomingNear(int cx, int cz) {
        if (this.incomingChunks.isEmpty()) {
            return false;
        }
        for (int dx = -1; dx <= 1; dx++) {
            for (int dz = -1; dz <= 1; dz++) {
                if (this.incomingChunks.contains(ChunkPos.asLong(cx + dx, cz + dz))) {
                    return true;
                }
            }
        }
        return false;
    }

    private void incomingTaken() {
        for (int t = 0; t < 2; t++) {
            this.incoming[t].clear();
            this.incoming[t].trim(QUEUE_TABLE);
        }
        this.incomingChunks.clear();
        this.incomingChunks.trim(TABLE);
        this.lastIncoming = Long.MIN_VALUE;
        for (int t = 0; t < 2; t++) {
            this.incomingBy[t].clear();
            this.incomingBy[t].trim(TABLE);
            this.lastByList[t] = null;
        }
    }

    /** HEAD of {@code AnvilChunkLoader.saveChunk}. */
    public static void save(World world) {
        if (executor != null) {
            sync(world);
        } else if (queuedTotal != 0) {
            drain(world);
        }
    }

    /** HEAD of {@code Chunk.populate(IChunkGenerator)}: decoration reads light (snow, ice, leaves), so it is final. */
    public static void populate(Chunk chunk) {
        if (executor != null) {
            sync(chunk.getWorld());
        }
    }

    /**
     * Mode B, server thread, batch joined: works the incoming and deferred checks in chunks x0..x1, z0..z1 (light reaches
     * 15 blocks, so checks farther out can't change the light there); the rest stay for the light thread.
     */
    private void syncAround(int x0, int z0, int x1, int z1) {
        boolean deferredAny = !this.deferred[0].isEmpty() || !this.deferred[1].isEmpty();
        if (!deferredAny && this.allIncomingWithin(x0, z0, x1, z1)) {
            // Every incoming check is in the square: a full sync, no scan.
            sync(this.world);
            return;
        }
        int taken = 0;
        for (int t = 0; t < 2; t++) {
            for (int cx = x0; cx <= x1; cx++) {
                for (int cz = z0; cz <= z1; cz++) {
                    LongArrayList list = this.incomingBy[t].remove(ChunkPos.asLong(cx, cz));
                    if (list == null) {
                        continue;
                    }
                    for (int i = 0; i < list.size(); i++) {
                        long p = list.getLong(i);
                        this.partialScanned++;
                        if (this.incoming[t].remove(p)) {
                            this.queued[t].add(p);
                            taken++;
                        }
                    }
                }
            }
            this.lastByList[t] = null;
            if (deferredAny) {
                taken += this.take(this.deferred[t], this.queued[t], x0, z0, x1, z1);
            }
        }
        for (int cx = x0; cx <= x1; cx++) {
            for (int cz = z0; cz <= z1; cz++) {
                this.incomingChunks.remove(ChunkPos.asLong(cx, cz));
            }
        }
        // The last chunk added to may be one just removed: the next check there must add it again.
        this.lastIncoming = Long.MIN_VALUE;
        this.partialSyncs++;
        this.partialChecks += taken;
        if (!this.queued[0].isEmpty() || !this.queued[1].isEmpty()) {
            this.work(Integer.MAX_VALUE);
        }
    }

    private boolean allIncomingWithin(int x0, int z0, int x1, int z1) {
        for (LongIterator it = this.incomingChunks.iterator(); it.hasNext(); ) {
            long key = it.nextLong();
            int cx = (int) key;
            int cz = (int) (key >> 32);
            if (cx < x0 || cx > x1 || cz < z0 || cz > z1) {
                return false;
            }
        }
        return true;
    }

    /** Moves the checks of {@code from} in chunks x0..x1, z0..z1 to {@code to}, in order. */
    private int take(LongLinkedOpenHashSet from, LongLinkedOpenHashSet to, int x0, int z0, int x1, int z1) {
        int n = 0;
        for (LongIterator it = from.iterator(); it.hasNext(); ) {
            long p = it.nextLong();
            this.partialScanned++;
            int cx = unpackX(p) >> 4;
            int cz = unpackZ(p) >> 4;
            if (cx >= x0 && cx <= x1 && cz >= z0 && cz <= z1) {
                to.add(p);
                it.remove();
                n++;
            }
        }
        return n;
    }

    long partialSyncs;
    long partialChecks;
    long partialScanned;

    /** HEAD of {@code Chunk.setLightFor}: a mod writing light itself waits for the light thread's batch. */
    public static void direct(Chunk chunk) {
        if (executor != null && chunk.getWorld() != null && !chunk.getWorld().isRemote) {
            LightEngine e = ENGINES.get(chunk.getWorld());
            if (e != null && Thread.currentThread() == e.thread) {
                e.join();
            }
        }
    }

    /**
     * Multi-Core: run server worlds' light batches on this executor (one thread), Mode B. Called once, before worlds
     * load; null goes back to Mode A.
     */
    public static void useThread(ExecutorService thread) {
        executor = thread;
        BackportCore.LOGGER.info(thread == null ? "Light engine: batches on the server thread."
                : "Light engine: batches on Multi-Core's light thread; light reads do not wait.");
    }

    /** Mode B: the world's light final (send, save, unload, population): the batch joined, every check worked here. */
    public static void sync(World world) {
        if (world == null || world.isRemote) {
            return;
        }
        LightEngine e = ENGINES.get(world);
        if (e == null || Thread.currentThread() != e.thread) {
            return;
        }
        e.join();
        if (e.working) {
            // Already working here (a hook reached from inside the batch).
            return;
        }
        for (int t = 0; t < 2; t++) {
            if (!e.deferred[t].isEmpty()) {
                e.queued[t].addAll(e.deferred[t]);
                e.deferred[t].clear();
                e.deferred[t].trim(TABLE);
            }
            e.queued[t].addAll(e.incoming[t]);
        }
        e.incomingTaken();
        if (!e.queued[0].isEmpty() || !e.queued[1].isEmpty()) {
            e.work(Integer.MAX_VALUE);
        }
    }

    /** Mode B: waits for the batch on the light thread, if one runs, and takes its results (server thread). */
    private void join() {
        if (this.pending == null) {
            return;
        }
        long t = System.nanoTime();
        try {
            this.pending.get();
        } catch (InterruptedException ex) {
            Thread.currentThread().interrupt();
            throw new IllegalStateException("interrupted waiting for the light thread", ex);
        } catch (ExecutionException ex) {
            // The task catches everything itself (thread()).
            BackportCore.LOGGER.error("Light engine: light thread task failed", ex);
        }
        this.waitNanos += System.nanoTime() - t;
        this.pending = null;
        for (int i = 0; i < this.lit.size(); i++) {
            long p = this.lit.getLong(i);
            this.world.notifyLightSet(new BlockPos(unpackX(p), unpackY(p), unpackZ(p)));
        }
        this.lit.clear();
        this.lit.trim(TABLE);
        for (int i = 0; i < this.loadedLater.size(); i++) {
            long key = this.loadedLater.getLong(i);
            this.loaded((int) key, (int) (key >> 32));
        }
        this.loadedLater.clear();
    }

    /** Mode B, end of tick, before {@link LightUpdates} sends: the last batch joined and the deferred checks worked. */
    private void joinAndDefer() {
        this.join();
        if (!this.deferred[0].isEmpty() || !this.deferred[1].isEmpty()) {
            for (int t = 0; t < 2; t++) {
                this.deferredCount += this.deferred[t].size();
                this.queued[t].addAll(this.deferred[t]);
                this.deferred[t].clear();
                this.deferred[t].trim(TABLE);
            }
            this.work(Integer.MAX_VALUE);
        }
    }

    /**
     * Mode B, end of tick, after {@link LightUpdates} sent: the tick's checks handed to the light thread. After the send,
     * so the light packets copy no section the thread is writing (a torn copy reached the client as a flicker).
     */
    private void submit() {
        if (this.pending != null) {
            return;
        }
        for (int t = 0; t < 2; t++) {
            this.queued[t].addAll(this.incoming[t]);
        }
        this.incomingTaken();
        if (this.queued[0].isEmpty() && this.queued[1].isEmpty()) {
            return;
        }
        // The chunks within two of each queued check's chunk: the fill stays within one chunk of a check (light
        // reaches 15 blocks), and reads one block past. Anything past them is deferred to the server thread.
        this.known.clear();
        this.waterChunks.clear();
        this.chunks.clear();
        this.forget();
        boolean water = BuiltinWater.active();
        LongOpenHashSet centers = new LongOpenHashSet();
        long last = Long.MIN_VALUE;
        for (int t = 0; t < 2; t++) {
            for (LongIterator it = this.queued[t].iterator(); it.hasNext(); ) {
                long p = it.nextLong();
                long key = ChunkPos.asLong(unpackX(p) >> 4, unpackZ(p) >> 4);
                if (key == last || !centers.add(key)) {
                    last = key;
                    continue;
                }
                last = key;
                int cx = (int) key;
                int cz = (int) (key >> 32);
                for (int dx = -2; dx <= 2; dx++) {
                    for (int dz = -2; dz <= 2; dz++) {
                        long k = ChunkPos.asLong(cx + dx, cz + dz);
                        if (!this.known.add(k)) {
                            continue;
                        }
                        Chunk c = this.world.getChunkProvider().getLoadedChunk(cx + dx, cz + dz);
                        if (c != null) {
                            this.chunks.put(k, c);
                            if (water) {
                                ChunkWater w =
                                        WaterStore.of(c);
                                if (w != null && w.size() > 0) {
                                    this.waterChunks.add(k);
                                }
                            }
                        }
                    }
                }
            }
        }
        this.handovers++;
        this.pending = executor.submit(this::thread);
    }

    /** The light thread's batch. */
    private void thread() {
        try {
            this.work(Integer.MAX_VALUE);
        } catch (Throwable t) {
            this.failures++;
            if (this.failures <= 3) {
                BackportCore.LOGGER.error("Light engine: a batch failed on the light thread; its checks are redone on"
                        + " the server thread.", t);
            }
            for (int i = 0; i < 2; i++) {
                if (this.batchTodo[i] != null) {
                    this.deferred[i].addAll(LongArrayList.wrap(this.batchTodo[i]));
                }
                this.deferred[i].addAll(this.queued[i]);
                this.queued[i].clear();
            }
            for (int i = 0; i < 16; i++) {
                this.darker[i].clear();
                this.brighter[i].clear();
            }
            this.working = false;
        } finally {
            this.batchTodo[0] = null;
            this.batchTodo[1] = null;
        }
    }

    /** On the light thread: not the server thread the engine belongs to. */
    private boolean worker() {
        return Thread.currentThread() != this.thread;
    }

    private void defer(int type, long p) {
        this.deferred[type].add(p);
    }

    /**
     * Blocks whose class has its own position-aware light value or opacity (Forge's {@code getLightValue} and {@code
     * getLightOpacity} with a world and a position): they may read the world, so the light thread leaves them to the
     * server thread. For every other block the plain state values are the same.
     */
    private static final ClassValue<Boolean> READS_WORLD = new ClassValue<Boolean>() {
        @Override
        protected Boolean computeValue(Class<?> type) {
            try {
                return type.getMethod("getLightOpacity", IBlockState.class, IBlockAccess.class, BlockPos.class)
                        .getDeclaringClass() != Block.class
                        || type.getMethod("getLightValue", IBlockState.class, IBlockAccess.class, BlockPos.class)
                        .getDeclaringClass() != Block.class;
            } catch (NoSuchMethodException | LinkageError e) {
                // LinkageError: a mod block with a client-only type in a method signature, on a dedicated server
                // (NoClassDefFoundError: ITooltipFlag). Reflection can't tell, so the server thread does its checks.
                return true;
            }
        }
    };

    /** On the light thread: whether this block's light values must come from the server thread. */
    private boolean readsWorld(Chunk c, IBlockState state) {
        return READS_WORLD.get(state.getBlock().getClass())
                || state.getBlock() != Blocks.AIR && this.waterChunks.contains(ChunkPos.asLong(c.x, c.z));
    }

    /** Works every queued check of the world, if it has an engine and this is its thread. */
    public static void drain(World world) {
        if (world == null || world.isRemote || executor != null) {
            // Mode B: light changes reach the listeners when the thread's batch is joined.
            return;
        }
        LightEngine e = ENGINES.get(world);
        if (e != null && !e.working && Thread.currentThread() == e.thread
                && (!e.queued[0].isEmpty() || !e.queued[1].isEmpty())) {
            e.work(Integer.MAX_VALUE);
        }
    }

    /**
     * The client's light, once a frame and once a tick (client thread): queued checks in batches of {@code
     * CLIENT_BATCH} while the frame's budget lasts, so a burst of changes costs a few frames a little each instead
     * of one frame a lot (Alfheim #20). What is left waits for the next frame.
     */
    public static void clientFrame(long budgetNanos) {
        LightEngine e = client;
        if (e == null || e.working || Thread.currentThread() != clientThread || e.world != clientWorld) {
            return;
        }
        e.immediate = 0;
        long start = System.nanoTime();
        while (!e.queued[0].isEmpty() || !e.queued[1].isEmpty()) {
            e.work(CLIENT_BATCH);
            if (System.nanoTime() - start >= budgetNanos) {
                break;
            }
        }
    }

    private static final int CLIENT_BATCH = 2048;

    /** The size the queue and chunk tables shrink back to when empty. */
    private static final int TABLE = 1024;
    /** The check queues shrink back to this when empty: big enough that a usual tick's checks don't regrow them. */
    private static final int QUEUE_TABLE = 1 << 15;
    private long lastIncoming = Long.MIN_VALUE;
    long sendsSkipped;
    long slowBatches;
    long longestBatch;
    /** The last chunk looked up, and the last chunk found ready, in this batch: most lookups repeat them. */
    private long lastKey;
    private Chunk lastChunk;
    private long readyKey;
    private boolean readyValid;

    /** Queued checks of the client's engine (tests). */
    public static int clientQueued() {
        LightEngine e = client;
        return e == null ? -1 : e.queued[0].size() + e.queued[1].size();
    }

    // ---------------------------------------------------------------------------------------------
    // The batch
    // ---------------------------------------------------------------------------------------------

    private void work(int limit) {
        this.working = true;
        long start = System.nanoTime();
        try {
            for (EnumSkyBlock type : EnumSkyBlock.values()) {
                LongLinkedOpenHashSet set = this.queued[type.ordinal()];
                if (!set.isEmpty()) {
                    // Taken one by one: fastutil's clear() wipes the whole table, which stays as big as the largest
                    // burst (worldgen queues hundreds of thousands), so clearing a few checks cost milliseconds.
                    long[] todo = new long[Math.min(limit, set.size())];
                    for (int i = 0; i < todo.length; i++) {
                        todo[i] = set.removeFirstLong();
                    }
                    if (set.isEmpty()) {
                        set.trim(QUEUE_TABLE);
                    }
                    if (!this.remote && executor == null) {
                        queuedTotal -= todo.length;
                    }
                    this.batchTodo[type.ordinal()] = todo;
                    this.run(type, todo);
                }
            }
        } finally {
            this.chunks.clear();
            this.chunks.trim(TABLE);
            this.forget();
            this.working = false;
            this.batches++;
            long took = System.nanoTime() - start;
            this.nanos += took;
            if (took > 20_000_000L) {
                this.slowBatches++;
            }
            this.longestBatch = Math.max(this.longestBatch, took);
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
            if (raw < 0) {
                this.defer(type.ordinal(), p);
                continue;
            }
            if (TRACING) {
                trace("run " + type, p, cur, raw, c.getHeightValue(x & 15, z & 15));
            }
            if (raw > cur) {
                if (this.set(c, isSky, x, y, z, raw)) {
                    this.brighter[raw].enqueue(p);
                } else {
                    this.defer(type.ordinal(), p);
                }
            } else if (raw < cur) {
                int own = this.own(c, isSky, x, y, z);
                if (own < 0 || !this.set(c, isSky, x, y, z, own)) {
                    this.defer(type.ordinal(), p);
                    continue;
                }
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
            if (raw >= 0 && cur != raw) {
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
                    if (own < 0 || opacity < 0) {
                        // Checked on the server thread once this batch is done (it sees the light removed here).
                        this.defer(type.ordinal(), np);
                        continue;
                    }
                    if (TRACING) {
                        trace("darken from " + x + "," + y + "," + z + " at " + level, np, ln, own, opacity);
                    }
                    if (ln > own && (opacity >= 15 || ln <= level - opacity)) {
                        // Could have come from the removed light: remove it too.
                        if (!this.set(c, isSky, nx, ny, nz, own)) {
                            this.defer(type.ordinal(), np);
                            continue;
                        }
                        this.darker[ln].enqueue(np);
                        if (own > 0) {
                            this.brighter[own].enqueue(np);
                        }
                    } else {
                        // Lit from elsewhere: spreads back in (at least at its own light, for a source never lit).
                        if (own > ln) {
                            if (!this.set(c, isSky, nx, ny, nz, own)) {
                                this.defer(type.ordinal(), np);
                                continue;
                            }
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
                    if (opacity < 0) {
                        this.defer(type.ordinal(), pack(nx, ny, nz));
                        continue;
                    }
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
                        if (!this.set(c, isSky, nx, ny, nz, v)) {
                            this.defer(type.ordinal(), pack(nx, ny, nz));
                            continue;
                        }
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
        if (own < 0 || opacity < 0) {
            return -1;
        }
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
            return y >= this.maxY || y >= c.getHeightValue(x & 15, z & 15) ? 15 : 0;
        }
        IBlockState state = this.state(c, x, y, z);
        int emit;
        if (this.worker()) {
            if (this.readsWorld(c, state)) {
                return -1;
            }
            emit = state.getLightValue();
        } else {
            emit = state.getLightValue(this.world, this.at.setPos(x, y, z));
        }
        return emit <= 0 ? 0 : Math.min(15, emit);
    }

    /**
     * Vanilla's opacity for the light rule: at least 1; for block light, 1 for a block that glows, however opaque
     * (sky light still stops at it: vanilla tests the light type's own emission, 0 for sky).
     */
    private int opacity(Chunk c, boolean isSky, int x, int y, int z) {
        IBlockState state = this.state(c, x, y, z);
        if (this.worker()) {
            // The light thread: the plain state values (the same for every block that does not read the world).
            if (this.readsWorld(c, state)) {
                return -1;
            }
            int plain = state.getLightOpacity();
            if (plain >= 15 && !isSky && state.getLightValue() > 0) {
                return 1;
            }
            return Math.max(1, plain);
        }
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

    private void forget() {
        this.lastChunk = null;
        this.readyValid = false;
    }

    private Chunk chunk(int cx, int cz) {
        long key = ChunkPos.asLong(cx, cz);
        if (this.lastChunk != null && key == this.lastKey) {
            return this.lastChunk;
        }
        Chunk c = this.chunks.get(key);
        if (c == null && !this.worker()) {
            // (The light thread has only the chunks it was given.)
            c = this.world.getChunkProvider().getLoadedChunk(cx, cz);
            if (c != null) {
                this.chunks.put(key, c);
            }
        }
        if (c != null) {
            this.lastKey = key;
            this.lastChunk = c;
        }
        return c;
    }

    private boolean ready(int cx, int cz) {
        long key = ChunkPos.asLong(cx, cz);
        if (this.readyValid && key == this.readyKey) {
            // Chunks don't unload during a batch, and the map only grows in one.
            return true;
        }
        for (int dx = -1; dx <= 1; dx++) {
            for (int dz = -1; dz <= 1; dz++) {
                if (this.chunk(cx + dx, cz + dz) == null) {
                    return false;
                }
            }
        }
        this.readyKey = key;
        this.readyValid = true;
        return true;
    }

    /** The section at y, or none outside the world's heights (a height map can say more than the top). */
    private ExtendedBlockStorage section(Chunk c, int y) {
        if (y < this.minY || y >= this.maxY) {
            return Chunk.NULL_BLOCK_STORAGE;
        }
        int slot = this.slots[(y - this.minY) >> 4];
        ExtendedBlockStorage[] array = c.getBlockStorageArray();
        return slot < 0 || slot >= array.length ? null : array[slot];
    }

    private IBlockState state(Chunk c, int x, int y, int z) {
        ExtendedBlockStorage s = this.section(c, y);
        return s == Chunk.NULL_BLOCK_STORAGE ? Blocks.AIR.getDefaultState() : s.get(x & 15, y & 15, z & 15);
    }

    private int get(Chunk c, boolean isSky, int x, int y, int z) {
        if (y >= this.maxY) {
            return isSky ? 15 : 0;
        }
        if (y < this.minY) {
            return 0;
        }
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

    /** Sets the light; false when the light thread would need a new section here (the server thread makes those). */
    private boolean set(Chunk c, boolean isSky, int x, int y, int z, int value) {
        if (y < this.minY || y >= this.maxY) {
            return true;
        }
        int slot = this.slots[(y - this.minY) >> 4];
        ExtendedBlockStorage[] array = c.getBlockStorageArray();
        if (slot < 0 || slot >= array.length) {
            return true;
        }
        ExtendedBlockStorage s = array[slot];
        if (s == Chunk.NULL_BLOCK_STORAGE) {
            if (value == this.get(c, isSky, x, y, z)) {
                return true;
            }
            if (this.worker()) {
                return false;
            }
            s = this.create(c, array, slot, y);
        }
        NibbleArray a = isSky ? s.getSkyLight() : s.getBlockLight();
        if (a == null || a.get(x & 15, y & 15, z & 15) == value) {
            return true;
        }
        if (TRACE != Long.MIN_VALUE && !this.worker()) {
            Chunk live = this.world.getChunkProvider().getLoadedChunk(x >> 4, z >> 4);
            if (TRACING) {
                trace("set " + (isSky ? "SKY" : "BLOCK"), pack(x, y, z), a.get(x & 15, y & 15, z & 15), value,
                        live == c, live == null ? null : live.getBlockStorageArray()[slot] == s, slot);
            }
        }
        a.set(x & 15, y & 15, z & 15, value);
        if (VERIFY && this.touched.size() < 1_000_000) {
            this.touched.add(pack(x, y, z));
        }
        c.markDirty();
        this.changes++;
        if (this.worker()) {
            this.lit.add(pack(x, y, z));
        } else {
            this.world.notifyLightSet(new BlockPos(x, y, z));
        }
        return true;
    }

    // ---------------------------------------------------------------------------------------------
    // Waiting for chunks
    // ---------------------------------------------------------------------------------------------

    private void wait(EnumSkyBlock type, long p, int cx, int cz) {
        if (this.worker() && !this.known.contains(ChunkPos.asLong(cx, cz))) {
            // A chunk the light thread was not given (it may be loaded): the server thread does it.
            this.defer(type.ordinal(), p);
            return;
        }
        if (this.waitingCount >= MAX_WAITING) {
            if (!this.warnedFull) {
                this.warnedFull = true;
                BackportCore.LOGGER.warn("Light engine: {} light checks are waiting for chunks in {}; more are kept as"
                        + " chunks to relight.", this.waitingCount, this.world.provider.getDimensionType().getName());
            }
            if (!this.remote) {
                this.relight.add(ChunkPos.asLong(cx, cz));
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

    /**
     * A chunk loaded: the checks waiting in it and the eight around it go back on the queue, for those of the nine
     * whose own 3 x 3 is now all loaded. A check whose chunk still misses a neighbor would only fail {@code ready} and
     * wait again (at a pregen's edge each waiting chunk was put back once per neighbor that loaded).
     */
    private void loaded(int cx, int cz) {
        if (this.pending != null) {
            // The light thread owns the waiting checks until its batch is joined.
            this.loadedLater.add(ChunkPos.asLong(cx, cz));
            return;
        }
        for (int t = 0; t < 2 && this.waitingCount != 0; t++) {
            Long2ObjectOpenHashMap<LongOpenHashSet> map = this.waiting[t];
            if (map.isEmpty()) {
                continue;
            }
            for (int dx = -1; dx <= 1; dx++) {
                for (int dz = -1; dz <= 1; dz++) {
                    long key = ChunkPos.asLong(cx + dx, cz + dz);
                    if (!map.containsKey(key)) {
                        continue;
                    }
                    if (!this.loadedAround(cx + dx, cz + dz, cx, cz)) {
                        this.waitsKept++;
                        continue;
                    }
                    LongOpenHashSet set = map.remove(key);
                    this.waitingCount -= set.size();
                    for (LongIterator it = set.iterator(); it.hasNext(); ) {
                        this.enqueue(t, it.nextLong());
                    }
                }
            }
        }
        this.relightAround(cx, cz);
    }

    /** The chunks to relight in the 3 x 3 around a loaded chunk whose own 3 x 3 is now loaded: relit. */
    private void relightAround(int cx, int cz) {
        if (this.relight.isEmpty()) {
            return;
        }
        for (int dx = -1; dx <= 1; dx++) {
            for (int dz = -1; dz <= 1; dz++) {
                long key = ChunkPos.asLong(cx + dx, cz + dz);
                if (!this.relight.contains(key) || !this.loadedAround(cx + dx, cz + dz, cx, cz)) {
                    continue;
                }
                Chunk c = this.world.getChunkProvider().getLoadedChunk(cx + dx, cz + dz);
                if (c == null) {
                    continue;
                }
                this.relight.remove(key);
                this.relit++;
                if (this.sky) {
                    this.skyGaps(c);
                }
                this.sources(c, true);
            }
        }
    }

    /**
     * Server, a chunk unloading: its waiting checks go (they held it in memory for good: an explorer's edge chunks
     * filled the waiting list, and every check after that was dropped, leaving shadows until a block changed near
     * them). The chunk is kept as one to relight when it loads again with the chunks around it.
     */
    private void unloadWaiting(int cx, int cz) {
        long key = ChunkPos.asLong(cx, cz);
        boolean had = false;
        for (int t = 0; t < 2; t++) {
            LongOpenHashSet set = this.waiting[t].remove(key);
            if (set != null) {
                this.waitingCount -= set.size();
                had = true;
            }
        }
        if (had) {
            this.relight.add(key);
            if (this.waitingCount < MAX_WAITING / 2) {
                this.warnedFull = false;
            }
        }
    }

    /** Waiting chunks a load left waiting: a neighbor of theirs still missing. */
    long waitsKept;

    /** The 3 x 3 around a chunk loaded; the chunk whose load event this is counts as loaded. */
    private boolean loadedAround(int cx, int cz, int justX, int justZ) {
        for (int dx = -1; dx <= 1; dx++) {
            for (int dz = -1; dz <= 1; dz++) {
                int x = cx + dx;
                int z = cz + dz;
                if ((x != justX || z != justZ) && this.world.getChunkProvider().getLoadedChunk(x, z) == null) {
                    return false;
                }
            }
        }
        return true;
    }

    long genNanos;
    long genChecks;

    private void dropWaiting(int cx, int cz) {
        for (int t = 0; t < 2; t++) {
            LongOpenHashSet set = this.waiting[t].remove(ChunkPos.asLong(cx, cz));
            if (set != null) {
                this.waitingCount -= set.size();
            }
        }
    }

    /**
     * A new chunk's sky gaps: 1.12.2's {@code generateSkylightMap} lit each column straight down and left the
     * sideways light to {@code recheckGaps}, which runs only while a player is near. For each pair of side-by-side
     * columns (inside the chunk, and across its borders with the chunks already there) the taller column's blocks
     * between the two heights are checked, and the light spreads on from them; so are the blocks below a neighbor's
     * height that its light, fading down through water or leaves, should reach sideways.
     */
    private void skyGaps(Chunk c) {
        int bx = c.x << 4;
        int bz = c.z << 4;
        for (int lz = 0; lz < 16; lz++) {
            for (int lx = 0; lx < 16; lx++) {
                int h = c.getHeightValue(lx, lz);
                for (int d = 2; d < 6; d++) {
                    int nlx = lx + DX[d];
                    int nlz = lz + DZ[d];
                    if (nlx >= 0 && nlx < 16 && nlz >= 0 && nlz < 16) {
                        // Inside: each column against its lower neighbors (the pair's other side does the rest).
                        this.gap(c, bx + lx, bz + lz, h, c, bx + nlx, bz + nlz);
                        continue;
                    }
                    Chunk n = this.world.getChunkProvider().getLoadedChunk((bx + nlx) >> 4, (bz + nlz) >> 4);
                    if (n == null) {
                        continue;
                    }
                    int nh = n.getHeightValue(nlx & 15, nlz & 15);
                    // Across a border both ways: the chunk there was lit without this one.
                    this.gap(c, bx + lx, bz + lz, h, n, bx + nlx, bz + nlz);
                    this.gap(n, bx + nlx, bz + nlz, nh, c, bx + lx, bz + lz);
                }
            }
        }
    }

    /**
     * The lowest y of a column's sky light from above: its height, or lower where the top blocks let light through
     * (water, leaves, ice: {@code generateSkylightMap} lights them straight down, fading). A neighbor's blocks beside
     * that faded light get light sideways too, so the gap starts there rather than at the neighbor's height.
     */
    private int litBottom(Chunk c, int lx, int lz) {
        // Clamped: a height map can hold more than the top (a mod's block at the top of the world).
        int h = Math.min(c.getHeightValue(lx, lz), this.maxY);
        int x = (c.x << 4) + lx;
        int z = (c.z << 4) + lz;
        int y = h - 1;
        while (y >= this.minY && h - y <= 15 && this.get(c, true, x, y, z) > 1) {
            y--;
        }
        return y + 1;
    }

    /**
     * The column at x, z (chunk c, height h) beside the neighbor column nx, nz (chunk n): its blocks from the
     * neighbor's height to its own, checked (the neighbor sees the sky there); and below the neighbor's height, where
     * the neighbor's light fades down through water or leaves, the blocks darker than that light allows.
     */
    private void gap(Chunk c, int x, int z, int h, Chunk n, int nx, int nz) {
        int nh = Math.min(n.getHeightValue(nx & 15, nz & 15), this.maxY);
        h = Math.min(h, this.maxY);
        for (int y = Math.max(nh, this.minY); y < h; y++) {
            this.queueSky(x, y, z);
            this.genChecks++;
        }
        int top = Math.min(nh, h);
        for (int y = Math.max(this.litBottom(n, nx & 15, nz & 15), this.minY); y < top; y++) {
            if (this.get(c, true, x, y, z) < this.get(n, true, nx, y, nz) - 1) {
                this.queueSky(x, y, z);
                this.genChecks++;
            }
        }
    }

    /** A new chunk's light sources from the generator, which 1.12.2 leaves unlit until the chunk ticks: checked. */
    private void sources(Chunk c) {
        this.sources(c, false);
    }

    /** {@code all}: every emitter, lit or not (a chunk loaded with its light unfinished). */
    private void sources(Chunk c, boolean all) {
        int bx = c.x << 4;
        int bz = c.z << 4;
        for (ExtendedBlockStorage s : c.getBlockStorageArray()) {
            if (s == Chunk.NULL_BLOCK_STORAGE || s.isEmpty()) {
                continue;
            }
            int by = s.getYLocation();
            NibbleArray light = s.getBlockLight();
            if (!SectionPalettes.mayHave(s, this::mayEmit)) {
                // No state in the section's palette gives light: nothing below would be queued.
                this.sectionsSkipped++;
                if (VERIFY) {
                    this.verifySkipped(s, bx, bz);
                }
                continue;
            }
            this.sectionsScanned++;
            for (int ly = 0; ly < 16; ly++) {
                for (int lz = 0; lz < 16; lz++) {
                    for (int lx = 0; lx < 16; lx++) {
                        if ((all || light.get(lx, ly, lz) == 0) && this.emits(s.get(lx, ly, lz), bx + lx, by + ly, bz + lz)) {
                            int y = by + ly;
                            if (y >= this.minY && y < this.maxY) {
                                this.enqueue(1, pack(bx + lx, y, bz + lz));
                                this.genChecks++;
                            }
                        }
                    }
                }
            }
        }
    }

    long sectionsSkipped;
    long sectionsScanned;
    long skipBad;

    /** Whether a state could give light anywhere ({@link #emits} without a position). */
    private boolean mayEmit(IBlockState state) {
        return state.getLightValue() > 0
                || state.getBlock() != Blocks.AIR && READS_WORLD.get(state.getBlock().getClass());
    }

    /** backportcore.lightVerify: a section the palette skipped is scanned anyway; any emitter is a mismatch. */
    private void verifySkipped(ExtendedBlockStorage s, int bx, int bz) {
        int by = s.getYLocation();
        for (int ly = 0; ly < 16; ly++) {
            for (int lz = 0; lz < 16; lz++) {
                for (int lx = 0; lx < 16; lx++) {
                    if (this.emits(s.get(lx, ly, lz), bx + lx, by + ly, bz + lz)) {
                        this.skipBad++;
                        return;
                    }
                }
            }
        }
    }

    /** A generated block's light value: blocks with their own position-aware value are asked with the world. */
    private boolean emits(IBlockState state, int x, int y, int z) {
        if (state.getLightValue() > 0) {
            return true;
        }
        if (state.getBlock() == Blocks.AIR || !READS_WORLD.get(state.getBlock().getClass())) {
            return false;
        }
        // (Server thread, while the light thread may be using this.at.)
        return state.getLightValue(this.world, new BlockPos(x, y, z)) > 0;
    }

    String stats() {
        return String.format("%s: %d batches, %d checks, %d light changes, %.1f ms, %d waiting for chunks, "
                        + "worldgen: %d checks queued in %.1f ms, batches over 20 ms: %d, longest %.1f ms%s",
                this.world.provider.getDimensionType().getName(), this.batches, this.checks, this.changes,
                this.nanos / 1e6, this.waitingCount, this.genChecks, this.genNanos / 1e6, this.slowBatches,
                this.longestBatch / 1e6, VERIFY ? ", verify mismatches " + this.verifyBad : "")
                + (this.waitsKept == 0 ? "" : ", " + this.waitsKept + " waiting chunks left waiting")
                + (this.relit == 0 && this.relight.isEmpty() ? "" : ", " + this.relit + " chunks relit, "
                        + this.relight.size() + " to relight")
                + (this.lightPopulations == 0 ? "" : ", " + this.lightPopulations + " chunk light populations")
                + (this.sectionsSkipped + this.sectionsScanned == 0 ? "" : ", source scan: " + this.sectionsSkipped
                        + " sections skipped by palette, " + this.sectionsScanned + " scanned"
                        + (VERIFY ? ", skipped with a source " + this.skipBad : ""))
                + (this.darkChunks == 0 ? "" : ", " + this.darkRepaired + " dark blocks in the open rechecked in "
                        + this.darkChunks + " saved chunks")
                + (this.handovers == 0 ? "" : String.format("; light thread: %d batches handed over, %.1f ms waited for,"
                        + " %d checks done on the server thread, %d chunk sends without a sync, %d failures, chunk sends"
                        + " that synced only their 3 x 3: %d (%d checks, %d looked at), sends held for the thread: %d (%d sent"
                        + " after the most holds)", this.handovers,
                        this.waitNanos / 1e6, this.deferredCount, this.sendsSkipped, this.failures, this.partialSyncs,
                        this.partialChecks, this.partialScanned, this.sendsHeld, this.sendsHeldOut));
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
            if (w == null) {
                return;
            }
            if (w.isRemote) {
                LightEngine c = client;
                if (c != null && c.world == w && Thread.currentThread() == clientThread) {
                    c.loaded(event.getChunk().x, event.getChunk().z);
                }
                return;
            }
            LightEngine e = ENGINES.get(w);
            if (e == null) {
                e = of(w);
            }
            if (e != null) {
                Chunk c = event.getChunk();
                if (!c.isTerrainPopulated() && Thread.currentThread() == e.thread) {
                    // New from the generator (population comes right after the load event).
                    long t = System.nanoTime();
                    if (e.sky && CoreConfig.lighting.worldgenSky) {
                        e.skyGaps(c);
                    }
                    if (CoreConfig.lighting.worldgenSources) {
                        e.sources(c);
                    }
                    e.genNanos += System.nanoTime() - t;
                }
                if (c.isTerrainPopulated() && e.sky && Thread.currentThread() == e.thread) {
                    // Saved light (light-populated or not yet): sections a placed block left dark before newSection.
                    e.darkAboveGround(c);
                }
                e.loaded(c.x, c.z);
            }
        }

        /** Light is final at the end of each world tick (before {@link LightUpdates} sends it). */
        @SubscribeEvent(priority = EventPriority.HIGHEST)
        public void worldTick(TickEvent.WorldTickEvent event) {
            if (event.phase == TickEvent.Phase.END && !event.world.isRemote) {
                if (executor != null) {
                    LightEngine e = ENGINES.get(event.world);
                    // A batch still running keeps running: this tick's checks wait for the next tick end.
                    if (e != null && Thread.currentThread() == e.thread && (e.pending == null || e.pending.isDone())
                            && !e.working) {
                        e.joinAndDefer();
                    }
                } else {
                    drain(event.world);
                }
            }
        }

        /** Mode B: the next batch starts once this tick's light is sent ({@link LightUpdates} listens between). */
        @SubscribeEvent(priority = EventPriority.LOWEST)
        public void worldTickSubmit(TickEvent.WorldTickEvent event) {
            if (event.phase == TickEvent.Phase.END && !event.world.isRemote && executor != null) {
                LightEngine e = ENGINES.get(event.world);
                if (e != null && Thread.currentThread() == e.thread && !e.working) {
                    e.submit();
                }
            }
        }

        /** The client forgets the checks waiting in a chunk it drops: the server sends the chunk's light again. */
        @SubscribeEvent
        public void chunkUnload(ChunkEvent.Unload event) {
            if (!event.getWorld().isRemote) {
                if (executor != null) {
                    // The chunk leaves the world: its light, and its neighbors', final first (Mode B).
                    sync(event.getWorld());
                }
                LightEngine e = ENGINES.get(event.getWorld());
                if (e != null && Thread.currentThread() == e.thread && e.pending == null && !e.working) {
                    e.unloadWaiting(event.getChunk().x, event.getChunk().z);
                }
                return;
            }
            LightEngine c = client;
            if (c != null && c.world == event.getWorld() && Thread.currentThread() == clientThread) {
                c.dropWaiting(event.getChunk().x, event.getChunk().z);
            }
        }

        @SubscribeEvent
        public void unload(WorldEvent.Unload event) {
            if (event.getWorld().isRemote) {
                LightEngine c = client;
                if (c != null && c.world == event.getWorld()) {
                    client = null;
                    BackportCore.LOGGER.info("Light engine, client {}", c.stats());
                }
                return;
            }
            if (executor != null) {
                sync(event.getWorld());
            }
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
        LightEngine c = client;
        if (c != null) {
            b.append(b.length() == 0 ? "" : "; ").append("client ").append(c.stats());
        }
        return b.length() == 0 ? (active ? "no worlds" : "off: " + off) : b.toString();
    }
}
