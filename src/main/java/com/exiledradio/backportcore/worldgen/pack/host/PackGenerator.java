package com.exiledradio.backportcore.worldgen.pack.host;

import com.exiledradio.backportcore.BackportCore;
import com.exiledradio.backportcore.structure.DecorationRegion;
import com.exiledradio.backportcore.structure.FreezeTopLayer;
import com.exiledradio.backportcore.structure.StartRule;
import com.exiledradio.backportcore.structure.StructureSource;
import com.exiledradio.backportcore.structure.StructureSteps;
import com.exiledradio.backportcore.terrain.ColumnTerrain;
import com.exiledradio.backportcore.terrain.DecorationSource;
import com.exiledradio.backportcore.terrain.ModernGeneration;
import com.exiledradio.backportcore.terrain.TerrainSource;
import com.exiledradio.backportcore.terrain.WorldHeights;
import com.exiledradio.backportcore.worldgen.FeatureSource;
import com.exiledradio.backportcore.worldgen.UndergroundBiomes;
import com.exiledradio.backportcore.worldgen.pack.biome.PackBiome;
import com.exiledradio.backportcore.worldgen.pack.block.Pos;
import com.exiledradio.backportcore.worldgen.pack.block.State;
import com.exiledradio.backportcore.worldgen.pack.density.Sampler;
import com.exiledradio.backportcore.worldgen.pack.feature.Decorator;
import com.exiledradio.backportcore.worldgen.pack.feature.Heightmap;
import com.exiledradio.backportcore.worldgen.pack.feature.Placed;
import com.exiledradio.backportcore.worldgen.pack.feature.Region;
import com.exiledradio.backportcore.worldgen.pack.gen.Blocks;
import com.exiledradio.backportcore.worldgen.pack.noise.Rng;
import com.exiledradio.backportcore.worldgen.pack.world.Level;
import com.exiledradio.backportcore.worldgen.pack.world.Pipeline;
import com.exiledradio.backportcore.worldgen.pack.world.Proto;
import com.google.gson.JsonObject;
import it.unimi.dsi.fastutil.ints.IntArrayList;
import net.minecraft.block.BlockFalling;
import net.minecraft.block.state.IBlockState;
import net.minecraft.entity.Entity;
import net.minecraft.entity.EnumCreatureType;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.tileentity.TileEntity;
import net.minecraft.util.math.BlockPos;
import net.minecraft.world.World;
import net.minecraft.world.WorldEntitySpawner;
import net.minecraft.world.WorldServer;
import net.minecraft.world.biome.Biome;
import net.minecraft.world.chunk.Chunk;
import net.minecraft.world.chunk.storage.ExtendedBlockStorage;
import net.minecraft.world.gen.IChunkGenerator;
import net.minecraftforge.event.ForgeEventFactory;
import net.minecraftforge.event.terraingen.PopulateChunkEvent;
import net.minecraftforge.event.terraingen.TerrainGen;

import javax.annotation.Nullable;
import java.io.File;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.Set;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.LinkedBlockingQueue;
import java.util.concurrent.ThreadPoolExecutor;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicLong;

/**
 * Makes the chunks of a dimension as the world's data packs describe it. {@link #generateChunk} gives a chunk with its
 * terrain and features done (and those of every chunk around it that reach in); {@link #populate} adds what 1.12.2
 * still brings: its structures, the first animals, and other mods' generators.
 */
public final class PackGenerator implements IChunkGenerator, ModernGeneration, DecorationSource, FeatureSource, TerrainSource,
        StructureSource, FreezeTopLayer.Climate {
    private static final int AHEAD = 4;

    public final PackDimension dimension;
    final WorldServer world;
    final Level level;
    /** The ids of the biomes this dimension can have. */
    private final Set<String> possible = new java.util.HashSet<String>();
    private final Pipeline pipeline;
    /** Every one whose world is open. */
    private static final Set<PackGenerator> OPEN = new java.util.LinkedHashSet<PackGenerator>();
    /** What the waiting chunks of every dimension take. */
    private static final AtomicLong WAITING = new AtomicLong();
    private volatile long counted;
    /** When a chunk was last asked for, and the thread that asked. */
    private volatile long asked = System.nanoTime();
    private volatile Thread server;
    private final ExecutorService workers;
    @Nullable
    private final ChunkStore store;
    private final PackBiomeProvider biomes;
    private final Sections sections = new Sections();
    private final boolean sky;
    /** The heights of the world, which may be fewer than the dimension's. */
    private final int low;
    private final int high;
    private final Structures112 structures;
    /** What the pipeline is told of structures, or null without any. */
    final Pipeline.Structures building;
    private final Random rand = new Random();
    private final Set<String> failed = new HashSet<String>();
    /** Waterlogged blocks of chunks not in the world yet. */
    private final Map<Long, List<BlockPos>> water = new HashMap<Long, List<BlockPos>>();
    final Map<String, Map<EnumCreatureType, List<Biome.SpawnListEntry>>> mobs =
            new HashMap<String, Map<EnumCreatureType, List<Biome.SpawnListEntry>>>();
    /** For the benchmark. */
    public long chunks;
    public long nanos;

    PackGenerator(WorldServer world, PackDimension dimension, Level level, PackBiomeProvider biomes, @Nullable File folder) {
        this.world = world;
        this.dimension = dimension;
        this.level = level;
        for (com.exiledradio.backportcore.worldgen.pack.biome.PackBiome b : level.possible()) {
            this.possible.add(b.id);
        }
        this.biomes = biomes;
        this.sky = world.provider.hasSkyLight();
        this.low = Math.max(level.minY, WorldHeights.minY(world));
        this.high = Math.min(level.minY + level.height, WorldHeights.maxYExclusive(world));
        this.store = folder == null ? null : new ChunkStore(new File(folder, "backportcore_unfinished"));
        final int threads = Math.max(1, Math.min(6, Runtime.getRuntime().availableProcessors() - 2));
        final AtomicInteger number = new AtomicInteger();
        ThreadPoolExecutor pool = new ThreadPoolExecutor(threads, threads, 10L, TimeUnit.SECONDS, new LinkedBlockingQueue<Runnable>(), task -> {
            Thread t = new Thread(() -> {
                try {
                    task.run();
                } finally {
                    level.leave();
                }
            }, "Pack terrain " + dimension.id + " #" + number.incrementAndGet());
            t.setDaemon(true);
            t.setPriority(Thread.NORM_PRIORITY - 1);
            return t;
        });
        pool.allowCoreThreadTimeOut(true);
        synchronized (OPEN) {
            OPEN.add(this);
        }
        this.workers = pool;
        level.features.templates = new PackTemplates();
        level.grower = DynamicGrower.of(world);
        boolean built = world.getWorldInfo().isMapFeaturesEnabled();
        // Half of its sections, as most of the ground is: how many may wait at all. What they do take is counted.
        long size = 128L * level.height * 4L + 10000L;
        int most = (int) Math.max(256L, Math.min(1536L, Runtime.getRuntime().maxMemory() / 12L / size));
        this.building = built ? new PackStructures() : null;
        this.pipeline = new Pipeline(level, this.workers, this.building, this::failed, this.store, most);
        this.structures = built ? new Structures112(world, this, this.workers) : null;
        BackportCore.LOGGER.info("Data pack world generation: {} from its packs, y {} to {}, {} threads, at most {} chunks waiting.", dimension.id,
                level.minY, level.minY + level.height - 1, threads, most);
    }

    boolean canHave(Set<String> biomes) {
        for (String b : biomes) {
            if (this.possible.contains(b)) {
                return true;
            }
        }
        return false;
    }

    private void failed(Placed feature, RuntimeException e) {
        Throwable t = e;
        while (t.getCause() != null) {
            t = t.getCause();
        }
        if (this.failed.add(feature + "|" + t.getClass())) {
            BackportCore.LOGGER.error("Data pack feature {} in {} stopped: {}", feature, this.dimension.id, String.valueOf(t), e);
        }
    }

    WorldServer world() {
        return this.world;
    }

    public Level level() {
        return this.level;
    }

    /** The game's own structures here, each with what names a start of its. Since 1.9.0. */
    public java.util.Map<net.minecraft.world.gen.structure.MapGenStructure, java.util.function.Function<net.minecraft.world.gen.structure.StructureStart, String>> structures() {
        return this.structures == null ? java.util.Collections.emptyMap() : this.structures.named();
    }

    /** Null in a world without structures. */
    @Nullable
    Starts starts() {
        return this.structures == null ? null : this.structures.starts;
    }

    public Pipeline pipeline() {
        return this.pipeline;
    }

    /** The world ticks. A dimension nobody has asked for a chunk in a while lets its waiting chunks go. */
    void tick() {
        if (this.counted > 0L && System.nanoTime() - this.asked > 30000000000L) {
            this.rest();
        }
    }

    private void rest() {
        this.pipeline.rest();
        if (this.pipeline.waiting() == 0) {
            this.level.forget();
        }
        this.count();
    }

    private void count() {
        long now = this.pipeline.bytes() + this.level.bytes();
        WAITING.addAndGet(now - this.counted);
        this.counted = now;
    }

    /**
     * When the waiting chunks of all dimensions together take a quarter of the memory, the dimensions asked longest ago
     * let theirs go: a pack may have dozens, and a server nobody is on doesn't tick them. Only those this thread serves.
     */
    private void makeRoom() {
        this.count();
        long most = Runtime.getRuntime().maxMemory() / 4L;
        while (WAITING.get() > most) {
            PackGenerator oldest = null;
            synchronized (OPEN) {
                for (PackGenerator g : OPEN) {
                    if (g != this && g.counted > 0L && g.server == this.server && (oldest == null || g.asked - oldest.asked < 0L)) {
                        oldest = g;
                    }
                }
            }
            long before = oldest == null ? 0L : oldest.counted;
            if (oldest == null || this.asked - oldest.asked < 1000000000L) {
                return;
            }
            oldest.rest();
            if (oldest.counted == before) {
                return;
            }
        }
    }

    /** The world saves. */
    void save() {
        this.pipeline.save();
    }

    /** The world is gone. */
    void close() {
        this.workers.shutdownNow();
        synchronized (OPEN) {
            OPEN.remove(this);
        }
        WAITING.addAndGet(-this.counted);
        this.counted = 0L;
        if (this.store != null) {
            this.store.close();
        }
    }

    // ---- chunks

    @Override
    public Chunk generateChunk(int x, int z) {
        long t = System.nanoTime();
        Proto p = this.pipeline.finish(x, z);
        Chunk chunk = new Chunk(this.world, x, z);
        ExtendedBlockStorage[] slots = chunk.getBlockStorageArray();
        if (this.low > p.blocks.minY) {
            floor(p.blocks, this.low);
        }
        for (int base = Math.max(this.low, p.blocks.minY); base < Math.min(this.high, p.blocks.minY + p.blocks.height); base += 16) {
            int slot = WorldHeights.storageIndex(this.world, base);
            if (slot >= 0 && slot < slots.length) {
                slots[slot] = this.sections.write(p.blocks, base, this.sky);
            }
        }
        this.special(chunk, p);
        for (JsonObject e : p.entities) {
            this.entity(chunk, e);
        }
        this.biomes(chunk, p);
        Later.put(chunk, p.again, this.low, this.high);
        if (this.structures != null) {
            this.structures.begin(x, z);
        }
        chunk.generateSkylightMap();
        this.pipeline.ahead(x, z, AHEAD);
        this.asked = System.nanoTime();
        this.server = Thread.currentThread();
        this.makeRoom();
        this.chunks++;
        this.nanos += System.nanoTime() - t;
        return chunk;
    }

    /** The lowest five layers again at the world's own lowest, where those are bedrock: what is under it is cut off. */
    private static void floor(Blocks blocks, int low) {
        for (int x = 0; x < 16; x++) {
            for (int z = 0; z < 16; z++) {
                for (int y = 0; y < 5; y++) {
                    if (blocks.at(x << 4 | z, y).is("minecraft:bedrock")) {
                        blocks.set(x, low + y, z, blocks.at(x << 4 | z, y));
                    }
                }
            }
        }
    }

    /** Block entities, and water in blocks. */
    private void special(Chunk chunk, Proto p) {
        Blocks blocks = p.blocks;
        State last = null;
        boolean special = false;
        List<BlockPos> wet = null;
        for (int i = 0; i < 256 * blocks.height; i++) {
            if (blocks.empty(blocks.minY + i % blocks.height)) {
                i += 15 - (i % blocks.height & 15);
                continue;
            }
            State s = blocks.at(i / blocks.height, i % blocks.height);
            if (s != last) {
                last = s;
                special = !s.air && States.to(s).special;
            }
            int height = blocks.minY + i % blocks.height;
            if (!special || height < this.low || height >= this.high) {
                continue;
            }
            States.Entry e = States.to(s);
            int column = i / blocks.height;
            BlockPos pos = new BlockPos((chunk.x << 4) + (column >> 4), height, (chunk.z << 4) + (column & 15));
            if (e.water) {
                if (wet == null) {
                    wet = new ArrayList<BlockPos>();
                }
                wet.add(pos);
            }
            if (e.tile != null || e.state.getBlock().hasTileEntity(e.state)) {
                TileEntity te = this.tile(pos, e, p.tiles.get(new Pos(pos.getX(), pos.getY(), pos.getZ())));
                if (te != null) {
                    chunk.addTileEntity(pos, te);
                }
            }
        }
        if (wet != null) {
            synchronized (this.water) {
                this.water.put(key(chunk.x, chunk.z), wet);
            }
        }
    }

    @Nullable
    private TileEntity tile(BlockPos pos, States.Entry e, @Nullable JsonObject data) {
        try {
            return Tiles.make(this.world, pos, e, data);
        } catch (RuntimeException ex) {
            if (this.failed.add("tile " + e.state.getBlock().getRegistryName())) {
                BackportCore.LOGGER.error("Data pack world generation: {} at {} can't be given its data.", e.state, pos, ex);
            }
            return null;
        }
    }

    /** Comes into the world with the chunk. */
    private void entity(Chunk chunk, JsonObject e) {
        try {
            Entity entity = Entities.make(this.world, e);
            if (entity != null && entity.posY >= (double) this.low && entity.posY < (double) this.high) {
                chunk.addEntity(entity);
            }
        } catch (RuntimeException ex) {
            if (this.failed.add("entity")) {
                BackportCore.LOGGER.error("Data pack world generation: an entity can't be made: {}", e, ex);
            }
        }
    }

    private static long key(int x, int z) {
        return (long) x << 32 | (long) z & 4294967295L;
    }

    /** The chunk is in the world: its waterlogged blocks get their water. */
    void loaded(Chunk chunk) {
        List<BlockPos> wet;
        synchronized (this.water) {
            wet = this.water.remove(key(chunk.x, chunk.z));
        }
        if (wet == null || !com.exiledradio.backportcore.waterlog.Waterlogging.isAvailable()) {
            return;
        }
        for (BlockPos pos : wet) {
            // No updates: one at the chunk's edge would load, and so make, the next chunk.
            com.exiledradio.backportcore.waterlog.Waterlogging.setWater(this.world, pos, true, 2 | 16);
        }
    }

    /** The column's biome is the one its top block is in; where others lie under it, {@link UndergroundBiomes} has them. */
    private void biomes(Chunk chunk, Proto p) {
        int[] ids = new int[256];
        int x0 = chunk.x << 4;
        int z0 = chunk.z << 4;
        int minY = this.low;
        int maxY = this.high;
        PackBiome[] column = new PackBiome[maxY - minY];
        IntArrayList spans = new IntArrayList();
        for (int x = 0; x < 16; x++) {
            for (int z = 0; z < 16; z++) {
                int top = Math.min(maxY - 1, Math.max(minY, p.top(Heightmap.WORLD_SURFACE, x, z) - 1));
                this.level.column(x0 + x, z0 + z, minY, column);
                PackBiome surface = column[top - minY];
                Biome of = this.biomes.of(surface);
                ids[z << 4 | x] = Biome.getIdForBiome(of);
                this.under(spans, z << 4 | x, minY, maxY, surface, column);
            }
        }
        Chunk112.biomes(chunk, ids);
        UndergroundBiomes.generated(this.world, chunk.x, chunk.z, spans.toIntArray());
    }

    private void under(IntArrayList spans, int at, int minY, int maxY, PackBiome surface, PackBiome[] column) {
        int from = minY;
        PackBiome is = null;
        for (int y = minY; y <= maxY; y++) {
            // A block's biome is one of its eight neighbors' of four blocks: it can change at any height.
            PackBiome b = y == maxY ? null : column[y - minY];
            if (b != is) {
                if (is != null && is != surface) {
                    spans.add(at);
                    spans.add(from);
                    spans.add(y);
                    spans.add(Biome.getIdForBiome(this.biomes.of(is)));
                }
                is = b;
                from = y;
            }
        }
    }

    // ---- after the terrain

    @Override
    public void populate(int x, int z) {
        BlockFalling.fallInstantly = true;
        this.rand.setSeed(this.world.getSeed());
        long a = this.rand.nextLong() / 2L * 2L + 1L;
        long b = this.rand.nextLong() / 2L * 2L + 1L;
        this.rand.setSeed((long) x * a + (long) z * b ^ this.world.getSeed());
        ForgeEventFactory.onChunkPopulate(true, this, this.world, this.rand, x, z, false);
        boolean village = this.structures != null && this.structures.build(this.rand, x, z);
        if (this.level.mobs() && TerrainGen.populate(this, this.world, this.rand, x, z, village, PopulateChunkEvent.Populate.EventType.ANIMALS)) {
            Biome biome = this.world.getBiome(new BlockPos(x * 16 + 16, 0, z * 16 + 16));
            if (biome instanceof WorldBiome) {
                ((WorldBiome) biome).withOthers();
            }
            WorldEntitySpawner.performWorldGenSpawning(this.world, biome, x * 16 + 8, z * 16 + 8, 16, 16, this.rand);
        }
        ForgeEventFactory.onChunkPopulate(false, this, this.world, this.rand, x, z, village);
        BlockFalling.fallInstantly = false;
    }

    @Override
    public boolean generateStructures(Chunk chunk, int x, int z) {
        return this.structures != null && this.structures.later(chunk, this.rand, x, z);
    }

    @Override
    public List<Biome.SpawnListEntry> getPossibleCreatures(EnumCreatureType type, BlockPos pos) {
        List<Biome.SpawnListEntry> own = this.structures == null ? null : this.structures.mobs(type, pos);
        if (own != null) {
            return own;
        }
        PackBiome biome = this.level.biome(pos.getX(), pos.getY(), pos.getZ());
        Map<EnumCreatureType, List<Biome.SpawnListEntry>> kinds = this.mobs.get(biome.id);
        if (kinds == null) {
            kinds = OtherMobs.with(biome);
            this.mobs.put(biome.id, kinds);
        }
        List<Biome.SpawnListEntry> list = kinds.get(type);
        return list == null ? Collections.<Biome.SpawnListEntry>emptyList() : new ArrayList<Biome.SpawnListEntry>(list);
    }

    @Nullable
    @Override
    public BlockPos getNearestStructurePos(World world, String name, BlockPos pos, boolean unexplored) {
        return this.structures == null ? null : this.structures.nearest(name, pos, unexplored);
    }

    @Override
    public void recreateStructures(Chunk chunk, int x, int z) {
        if (this.structures != null) {
            this.structures.begin(x, z);
        }
    }

    @Override
    public boolean isInsideStructure(World world, String name, BlockPos pos) {
        return this.structures != null && this.structures.inside(name, pos);
    }

    // ---- what the backports ask

    @Override
    public String generationVersion() {
        return "26.4";
    }

    @Override
    public String biomeId(int x, int y, int z) {
        return this.level.biome(x, y, z).id;
    }

    @Override
    public boolean generates(String id) {
        for (PackBiome b : this.level.possible()) {
            if (b.id.equals(id)) {
                return true;
            }
        }
        return false;
    }

    @Override
    public boolean placesFeature(World world, String feature) {
        return true;
    }

    @Override
    public String featureVersion(World world) {
        return "26.4";
    }

    @Override
    public boolean coldEnoughToSnow(World world, BlockPos pos) {
        return this.level.biome(pos.getX(), pos.getY(), pos.getZ()).cold(pos.getX(), pos.getY(), pos.getZ(), this.level.seaLevel());
    }

    @Override
    public ColumnTerrain columnTerrain(World world) {
        final Level of = this.level;
        return new ColumnTerrain() {
            @Override
            public int height(int x, int z) {
                return of.bare(x, z)[0];
            }

            @Override
            public boolean wet(int x, int z) {
                int[] tops = of.bare(x, z);
                return tops[0] > tops[1];
            }

            @Override
            public int floor(int x, int z) {
                return of.bare(x, z)[1];
            }
        };
    }

    @Nullable
    @Override
    public StartRule startRule(World world, String kind) {
        return world != this.world || this.structures == null ? null : this.structures.starts.rule(kind);
    }

    // ---- packs' structures, step by step

    private final class PackStructures implements Pipeline.Structures {
        @Override
        public Sampler beard(int chunkX, int chunkZ) {
            return PackGenerator.this.structures.beard(chunkX, chunkZ);
        }

        @Override
        public void place(Region r, Rng.Decor random, long seed, int step) {
            if (step < StructureSteps.COUNT) {
                StructureSteps.stamp(PackGenerator.this.world, r.chunkX, r.chunkZ, step, new Target(r, seed));
            }
        }
    }

    /** The chunk being decorated, in this game's blocks. */
    private static final class Target implements DecorationRegion.Target {
        private final Region region;
        private final long seed;

        Target(Region region, long seed) {
            this.region = region;
            this.seed = seed;
        }

        @Override
        public int minY() {
            return this.region.minY;
        }

        @Override
        public int maxYExclusive() {
            return this.region.minY + this.region.height;
        }

        @Override
        public boolean readable(int x, int z) {
            return this.region.canWrite(x, z);
        }

        @Override
        public IBlockState get(int x, int y, int z) {
            return States.to(this.region.get(x, y, z)).state;
        }

        @Override
        public boolean water(int x, int y, int z) {
            State s = this.region.get(x, y, z);
            return s.isWater() && s.source();
        }

        @Override
        public boolean set(int x, int y, int z, IBlockState state, boolean water, @Nullable NBTTagCompound tile) {
            if (!this.region.set(x, y, z, States.from(state, water))) {
                return false;
            }
            if (tile != null) {
                this.region.data(new Pos(x, y, z), Tiles.raw(tile));
            }
            return true;
        }

        @Override
        public boolean caveAir(int x, int y, int z) {
            return this.region.get(x, y, z).block.equals("minecraft:cave_air");
        }

        @Override
        public boolean entity(Entity entity) {
            return Entities.hand(this.region, entity);
        }

        @Override
        public int height(String heightmap, int x, int z) {
            return this.region.top(Heightmap.of(heightmap), x, z);
        }

        @Override
        public Random random(int index, int step) {
            Rng.Decor r = new Rng.Decor(new Rng.Xoro(0L));
            r.feature(this.seed, index, step);
            return new Draws(r);
        }
    }

    /** {@code java.util.Random}'s draws over the decoration's bits. */
    private static final class Draws extends Random {
        private static final long serialVersionUID = 1L;
        private final transient Rng.Decor from;

        Draws(Rng.Decor from) {
            super(0L);
            this.from = from;
        }

        @Override
        protected int next(int bits) {
            return this.from.nextInt() >>> 32 - bits;
        }
    }
}
