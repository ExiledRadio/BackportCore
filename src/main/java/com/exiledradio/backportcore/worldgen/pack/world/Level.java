package com.exiledradio.backportcore.worldgen.pack.world;

import com.exiledradio.backportcore.worldgen.pack.biome.BiomeSet;
import com.exiledradio.backportcore.worldgen.pack.biome.PackBiome;
import com.exiledradio.backportcore.worldgen.pack.biome.Source;
import com.exiledradio.backportcore.worldgen.pack.density.Fns;
import com.exiledradio.backportcore.worldgen.pack.feature.Decorator;
import com.exiledradio.backportcore.worldgen.pack.feature.Features;
import com.exiledradio.backportcore.worldgen.pack.gen.PackData;
import com.exiledradio.backportcore.worldgen.pack.gen.Settings;
import com.exiledradio.backportcore.worldgen.pack.gen.Terrain;
import com.google.gson.JsonObject;

import java.util.Set;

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
    private final Source source;
    private final Settings settings;
    private final ThreadLocal<Ground> ground = new ThreadLocal<Ground>() {
        @Override
        protected Ground initialValue() {
            return Level.this.make();
        }
    };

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
        String type = Fns.id(generator.get("type").getAsString());
        if (!type.equals("minecraft:noise")) {
            throw new IllegalArgumentException("no such generator: " + type);
        }
        this.settings = Settings.read(generator.get("settings"), data);
        this.source = Source.read(generator.getAsJsonObject("biome_source"), this.biomes, data);
        this.decorator = new Decorator(this.features, this.source);
    }

    private Ground make() {
        return new NoiseGround(new Terrain(this.settings, this.data, this.biomes, this.source, this.seed, this.minY, this.height));
    }

    /** This thread's. */
    Ground ground() {
        return this.ground.get();
    }

    /** Every biome the dimension can have. */
    public Set<PackBiome> possible() {
        return this.source.biomes;
    }

    /** The biome of a block. */
    public PackBiome biome(int x, int y, int z) {
        return this.ground().biomes().at(x, y, z);
    }

    /** The biome of a step of four blocks, read from the source and not kept. */
    public PackBiome coarse(int x, int y, int z) {
        return this.ground().biomes().spot(x, y, z);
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

    public int seaLevel() {
        return this.settings.seaLevel;
    }

    /** False where the dimension asks for no animals at all. */
    public boolean mobs() {
        return !this.settings.noMobs;
    }
}
