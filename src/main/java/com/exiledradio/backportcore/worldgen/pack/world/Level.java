package com.exiledradio.backportcore.worldgen.pack.world;

import com.exiledradio.backportcore.util.ResourceIds;
import com.exiledradio.backportcore.worldgen.pack.biome.BiomeSet;
import com.exiledradio.backportcore.worldgen.pack.biome.ChunkBiomes;
import com.exiledradio.backportcore.worldgen.pack.biome.PackBiome;
import com.exiledradio.backportcore.worldgen.pack.biome.Source;
import com.exiledradio.backportcore.worldgen.pack.block.State;
import com.exiledradio.backportcore.worldgen.pack.density.Fns;
import com.exiledradio.backportcore.worldgen.pack.feature.Decorator;
import com.exiledradio.backportcore.worldgen.pack.feature.Features;
import com.exiledradio.backportcore.worldgen.pack.feature.Region;
import com.exiledradio.backportcore.worldgen.pack.gen.Numbers;
import com.exiledradio.backportcore.worldgen.pack.gen.PackData;
import com.exiledradio.backportcore.worldgen.pack.gen.Settings;
import com.exiledradio.backportcore.worldgen.pack.gen.Tags;
import com.exiledradio.backportcore.worldgen.pack.gen.Terrain;
import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;

import java.util.HashSet;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;

/** One dimension as the world's packs describe it: what its chunks are made from. */
public final class Level {
    public final String id;
    public final PackData data;
    public final BiomeSet biomes;
    public final Features features;
    public final long seed;
    public final int minY;
    public final int height;
    final Decorator decorator;
    /** What another mod grows in this world, or null. Set by the host before the first chunk. */
    public volatile Region.Grower grower;
    private final Source source;
    /** Null where there is no noise in it. */
    private final Settings settings;
    /** The blocks of a flat world from the lowest up, or null. */
    private final State[] flat;
    public final boolean debug;
    private int[] origin;
    /** The only structure sets it has, or null for all. */
    private final Set<String> sets;
    /** The biomes the terrain threads worked out, which the thread that decorates needs again. */
    private final ChunkBiomes.Shared shared =
            new ChunkBiomes.Shared();
    /** Each thread's, with what it remembers and its scratch arrays: megabytes, so not a thread's for good. */
    private final Map<Thread, Ground> grounds = new ConcurrentHashMap<Thread, Ground>();

    /**
     * @param generator the {@code generator} of the dimension's file
     * @param minY,height the heights the world has, which may be less than the dimension asks for
     */
    public Level(String id, JsonObject generator, PackData data, long seed, int minY, int height) {
        this.id = id;
        this.data = data;
        this.seed = seed;
        this.minY = minY;
        this.height = height;
        this.biomes = new BiomeSet(data);
        this.features = new Features(data);
        String type = ResourceIds.full(generator.get("type").getAsString());
        if (type.equals("minecraft:noise")) {
            this.settings = Settings.read(generator.get("settings"), data);
            this.source = Source.read(biomes(generator), this.biomes, data);
            this.flat = null;
        } else if (type.equals("minecraft:flat")) {
            this.settings = null;
            this.source = Source.read(biomes(generator), this.biomes, data);
            Flat flat = new Flat(generator.getAsJsonObject("settings"), data);
            flat.adjust(this.source.biomes.iterator().next(), this.features, data);
            this.flat = flat.layers;
        } else if (type.equals("minecraft:debug")) {
            this.settings = null;
            this.source = Source.read(biomes(generator), this.biomes, data);
            this.features.put(this.source.biomes.iterator().next(), new JsonArray());
            this.flat = new State[0];
        } else {
            throw new IllegalArgumentException("no such generator: " + type);
        }
        this.debug = type.equals("minecraft:debug");
        JsonElement only = type.equals("minecraft:flat") ? generator.getAsJsonObject("settings").get("structure_overrides") : null;
        this.sets = only == null ? null : new HashSet<String>(new Tags(data, "worldgen/structure_set").list(only));
        this.decorator = new Decorator(this.features, this.source);
    }

    /** The biome source of a generator; a flat world's is its one biome. */
    public static JsonObject biomes(JsonObject generator) {
        if (generator.has("biome_source")) {
            return generator.getAsJsonObject("biome_source");
        }
        JsonObject flat = generator.has("settings") && generator.get("settings").isJsonObject() ? generator.getAsJsonObject("settings") : new JsonObject();
        JsonObject out = new JsonObject();
        out.addProperty("type", "minecraft:fixed");
        out.addProperty("biome", flat.has("biome") ? flat.get("biome").getAsString() : "minecraft:plains");
        return out;
    }

    private Ground make() {
        if (this.flat != null) {
            return new FlatGround(this.flat, this.debug, this.source, this.seed, this.minY, this.height);
        }
        return new NoiseGround(new Terrain(this.settings, this.data, this.biomes, this.source, this.seed, this.minY, this.height, this.shared));
    }

    /** Whether it is the same at every column. */
    public boolean flat() {
        return this.flat != null;
    }

    /** The only biome there is, or null where there are more. */
    public String fixed() {
        return this.source.fixed() == null ? null : this.source.fixed().id;
    }

    /** Whether structures of a set can start in it; a flat world may name the only ones that do. */
    public boolean hasSet(String id) {
        return !this.debug && (this.sets == null || this.sets.contains(id));
    }

    /** This thread's. */
    Ground ground() {
        Thread t = Thread.currentThread();
        Ground g = this.grounds.get(t);
        if (g == null) {
            g = this.make();
            this.grounds.put(t, g);
        }
        return g;
    }

    /** About what the threads' grounds take in memory. */
    public long bytes() {
        return this.grounds.size() * 2000000L + this.shared.bytes();
    }

    /** This thread ends. */
    public void leave() {
        this.grounds.remove(Thread.currentThread());
    }

    /** Nobody asks for anything: the threads' grounds go, and are made again when one is needed. */
    public void forget() {
        this.grounds.clear();
        this.shared.clear();
    }

    /** Every biome the dimension can have. */
    public Set<PackBiome> possible() {
        return this.source.biomes;
    }

    /** The biome of a block. */
    public PackBiome biome(int x, int y, int z) {
        return this.ground().biomes().at(x, y, z);
    }

    /** The biomes of a column's blocks, from {@code y} up. */
    public void column(int x, int z, int y, PackBiome[] out) {
        this.ground().biomes().column(x, z, y, out);
    }

    /** The biome of a step of four blocks, read from the source and not kept. */
    public PackBiome coarse(int x, int y, int z) {
        return this.ground().biomes().spot(x, y, z);
    }

    /** The chunk the world's middle is taken to be in. */
    public synchronized int[] origin() {
        if (this.origin == null) {
            this.origin = this.ground().origin();
        }
        return this.origin.clone();
    }

    /** The height a player starts at where no ground is found. */
    public int spawnHeight() {
        return this.ground().spawnHeight();
    }

    /** About how high the ground is before any chunk is there. */
    public int surface(int x, int z) {
        return this.ground().surface(x, z);
    }

    /** One above a column's highest block before anything is laid on it, and one above its highest that is not a fluid. */
    public int[] bare(int x, int z) {
        return this.ground().bare(x, z);
    }

    /** The same column block by block, from {@link #minY} up: 0 air, 1 a fluid, 2 the ground. */
    public byte[] whole(int x, int z) {
        return this.ground().whole(x, z);
    }

    /** The heights the terrain has, which structures and features count from. */
    public Numbers.Heights heights() {
        return this.ground().heights();
    }

    public int seaLevel() {
        return this.settings == null ? FlatGround.SEA_LEVEL : this.settings.seaLevel;
    }

    /** False where the dimension asks for no animals at all. */
    public boolean mobs() {
        return this.settings != null && !this.settings.noMobs;
    }
}
