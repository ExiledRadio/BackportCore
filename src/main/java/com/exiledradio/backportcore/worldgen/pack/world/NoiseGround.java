package com.exiledradio.backportcore.worldgen.pack.world;

import com.exiledradio.backportcore.worldgen.pack.biome.ChunkBiomes;
import com.exiledradio.backportcore.worldgen.pack.density.Sampler;
import com.exiledradio.backportcore.worldgen.pack.gen.Blocks;
import com.exiledradio.backportcore.worldgen.pack.gen.Numbers;
import com.exiledradio.backportcore.worldgen.pack.gen.Terrain;
import com.exiledradio.backportcore.worldgen.pack.noise.Rng;

/** A {@code minecraft:noise} generator's terrain. */
final class NoiseGround implements Ground {
    private final Terrain terrain;

    NoiseGround(Terrain terrain) {
        this.terrain = terrain;
    }

    @Override
    public Blocks chunk(int chunkX, int chunkZ, Sampler beard) {
        return this.terrain.chunk(chunkX, chunkZ, beard);
    }

    @Override
    public ChunkBiomes biomes() {
        return this.terrain.biomes;
    }

    @Override
    public int surface(int x, int z) {
        return this.terrain.surface(x, z);
    }

    @Override
    public int[] bare(int x, int z) {
        return this.terrain.bare(x, z);
    }

    @Override
    public byte[] whole(int x, int z) {
        return this.terrain.whole(x, z);
    }

    @Override
    public int[] origin() {
        return this.terrain.origin();
    }

    @Override
    public int spawnHeight() {
        return 64;
    }

    @Override
    public Numbers.Heights heights() {
        return this.terrain.seeds.heights;
    }

    @Override
    public Rng region(int chunkX, int chunkZ) {
        return this.terrain.seeds.blocks("minecraft:worldgen_region_random").at(chunkX << 4, 0, chunkZ << 4);
    }
}
