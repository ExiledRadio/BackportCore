package com.exiledradio.backportcore.worldgen.pack.world;

import com.exiledradio.backportcore.worldgen.pack.biome.ChunkBiomes;
import com.exiledradio.backportcore.worldgen.pack.biome.Source;
import com.exiledradio.backportcore.worldgen.pack.block.BlockTable;
import com.exiledradio.backportcore.worldgen.pack.block.State;
import com.exiledradio.backportcore.worldgen.pack.density.Sampler;
import com.exiledradio.backportcore.worldgen.pack.gen.Blocks;
import com.exiledradio.backportcore.worldgen.pack.gen.Numbers;
import com.exiledradio.backportcore.worldgen.pack.noise.Rng;

import java.util.List;

/** The terrain of a {@code minecraft:flat} generator, the same at every column, and of a {@code minecraft:debug} one. */
final class FlatGround implements Ground {
    static final int SEA_LEVEL = -63;
    private static final int BARRIERS = 60;
    private static final int SHOWN = 70;

    private final State[] layers;
    private final List<State> shown;
    private final ChunkBiomes biomes;
    private final Numbers.Heights heights;
    private final Rng.Positional random;
    private final int minY;
    private final int height;
    private final int[] bare;

    /**
     * @param layers from the world's lowest block up, null for nothing
     * @param debug whether every state there is stands in a grid over them
     */
    FlatGround(State[] layers, boolean debug, Source source, long seed, int minY, int height) {
        this.layers = layers;
        this.shown = debug ? BlockTable.states() : null;
        this.biomes = new ChunkBiomes(source, null, seed, minY, height);
        // Today's flat generator says it begins at 0, wherever its layers do.
        this.heights = new Numbers.Heights(Math.max(minY, 0), Math.min(height, 384), SEA_LEVEL);
        this.random = new Rng.Xoro(seed).positional().named("minecraft:worldgen_region_random").positional();
        this.minY = minY;
        this.height = height;
        this.bare = new int[] {minY, minY};
        byte[] all = this.whole(0, 0);
        for (int i = 0; i < all.length; i++) {
            this.bare[0] = all[i] > 0 ? minY + i + 1 : this.bare[0];
            this.bare[1] = all[i] > 1 ? minY + i + 1 : this.bare[1];
        }
    }

    @Override
    public Blocks chunk(int chunkX, int chunkZ, Sampler beard) {
        Blocks out = new Blocks(chunkX, chunkZ, this.minY, this.height);
        for (int x = 0; x < 16; x++) {
            for (int z = 0; z < 16; z++) {
                for (int i = 0; i < Math.min(this.height, this.layers.length); i++) {
                    if (this.layers[i] != null) {
                        out.set(x, this.minY + i, z, this.layers[i]);
                    }
                }
                if (this.shown != null) {
                    out.set(x, BARRIERS, z, State.of("minecraft:barrier"));
                    out.set(x, SHOWN, z, this.shown(chunkX << 4 | x, chunkZ << 4 | z));
                }
            }
        }
        return out;
    }

    private State shown(int x, int z) {
        int n = this.shown.size();
        int width = (int) Math.ceil(Math.sqrt((double) n));
        if (x <= 0 || z <= 0 || (x & 1) == 0 || (z & 1) == 0 || x / 2 >= width || z / 2 >= (n + width - 1) / width) {
            return State.AIR;
        }
        int i = x / 2 * width + z / 2;
        return i < n ? this.shown.get(i) : State.AIR;
    }

    @Override
    public ChunkBiomes biomes() {
        return this.biomes;
    }

    @Override
    public int surface(int x, int z) {
        return this.bare[0];
    }

    @Override
    public int[] bare(int x, int z) {
        return this.bare.clone();
    }

    @Override
    public byte[] whole(int x, int z) {
        byte[] out = new byte[this.height];
        for (int i = 0; i < Math.min(this.height, this.layers.length); i++) {
            State s = this.layers[i];
            out[i] = (byte) (s == null || s.air ? 0 : s.water || s.lava ? 1 : 2);
        }
        return out;
    }

    @Override
    public int[] origin() {
        return new int[2];
    }

    @Override
    public int spawnHeight() {
        return this.shown != null ? 64 : this.minY + Math.min(this.height, this.layers.length);
    }

    @Override
    public Numbers.Heights heights() {
        return this.heights;
    }

    @Override
    public Rng region(int chunkX, int chunkZ) {
        return this.random.at(chunkX << 4, 0, chunkZ << 4);
    }
}
