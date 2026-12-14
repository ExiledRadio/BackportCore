package com.exiledradio.backportcore.worldgen.pack.world;

import com.exiledradio.backportcore.worldgen.pack.biome.ChunkBiomes;
import com.exiledradio.backportcore.worldgen.pack.density.Sampler;
import com.exiledradio.backportcore.worldgen.pack.gen.Blocks;
import com.exiledradio.backportcore.worldgen.pack.gen.Numbers;
import com.exiledradio.backportcore.worldgen.pack.noise.Rng;

/** What makes a dimension's chunks before anything grows on them. For one thread. */
interface Ground {

    /** @param beard what structures add to the ground here, or null */
    Blocks chunk(int chunkX, int chunkZ, Sampler beard);

    ChunkBiomes biomes();

    /** The heights features count from. */
    Numbers.Heights heights();

    /** The random numbers of the region around a chunk. */
    Rng region(int chunkX, int chunkZ);

    /** The chunk the world's middle is taken to be in, where its first spawn is looked for. */
    int[] origin();

    /** The height a player starts at where no ground is found, if the world reaches it. */
    int spawnHeight();

    /** About how high the ground is at a column, without making its chunk. */
    int surface(int x, int z);

    /** One above a column's highest block before anything is laid on it, and one above its highest that is not a fluid. */
    int[] bare(int x, int z);

    /** The same column block by block, from the world's lowest up: 0 air, 1 a fluid, 2 the ground. */
    byte[] whole(int x, int z);
}
