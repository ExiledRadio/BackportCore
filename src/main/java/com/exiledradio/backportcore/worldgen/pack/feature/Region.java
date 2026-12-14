package com.exiledradio.backportcore.worldgen.pack.feature;

import com.exiledradio.backportcore.worldgen.pack.biome.ChunkBiomes;
import com.exiledradio.backportcore.worldgen.pack.biome.PackBiome;
import com.exiledradio.backportcore.worldgen.pack.block.Pos;
import com.exiledradio.backportcore.worldgen.pack.block.State;
import com.exiledradio.backportcore.worldgen.pack.gen.Blocks;
import com.exiledradio.backportcore.worldgen.pack.gen.Numbers;
import com.exiledradio.backportcore.worldgen.pack.gen.Tags;
import com.exiledradio.backportcore.worldgen.pack.noise.Rng;
import com.google.gson.JsonObject;

/**
 * The piece of a world features are put into: the chunk being decorated and the eight around it. Everything outside is
 * air and can't be changed, as in today's game.
 */
public abstract class Region {
    /** What is above and below the world: air, but not the same block. */
    private static final State VOID = State.of("minecraft:void_air");
    /** The heights the dimension's generator counts from. */
    public final Numbers.Heights heights;
    /** The dimension's own. */
    public final int minY;
    public final int height;
    public final int seaLevel;
    public final long seed;
    public final Tags tags;
    public final Tags fluids;
    public final ChunkBiomes biomes;
    public final int chunkX;
    public final int chunkZ;
    /** The region's own random source, which a few blocks draw from instead of the feature's. */
    public final Rng own;

    protected Region(Numbers.Heights heights, int minY, int height, int seaLevel, long seed, Tags tags, Tags fluids, ChunkBiomes biomes, int chunkX, int chunkZ, Rng own) {
        this.heights = heights;
        this.minY = minY;
        this.height = height;
        this.seaLevel = seaLevel;
        this.seed = seed;
        this.tags = tags;
        this.fluids = fluids;
        this.biomes = biomes;
        this.chunkX = chunkX;
        this.chunkZ = chunkZ;
        this.own = own;
    }

    /** A chunk by its place, or null when it is not one of the nine. */
    protected abstract Blocks blocks(int chunkX, int chunkZ);

    protected abstract Heightmap heightmap(int chunkX, int chunkZ);

    /** What a block entity holds, in the words of today's save files. */
    protected abstract void tile(Pos at, JsonObject tag);

    /** A block to look over again once every chunk around is done: water to flow, shapes to join. */
    protected abstract void again(int x, int y, int z);

    /** Called after a block has changed. */
    protected void wrote(int x, int y, int z) {
    }

    /** Water or lava that has to flow from here. */
    protected void flow(Pos p) {
        this.again(p.x, p.y, p.z);
    }

    public final State get(int x, int y, int z) {
        Blocks b = this.blocks(x >> 4, z >> 4);
        return this.outside(y) ? VOID : b == null ? State.AIR : b.get(x, y, z);
    }

    public final State get(Pos p) {
        return this.get(p.x, p.y, p.z);
    }

    public final boolean canWrite(int x, int z) {
        return Math.abs((x >> 4) - this.chunkX) <= 1 && Math.abs((z >> 4) - this.chunkZ) <= 1;
    }

    public final boolean set(int x, int y, int z, State state) {
        return this.set(x, y, z, state, true);
    }

    /** @param shapes false to leave the block as it is, whatever comes next to it */
    public final boolean set(int x, int y, int z, State state, boolean shapes) {
        if (!this.canWrite(x, z)) {
            return false;
        }
        if (!this.outside(y)) {
            Blocks b = this.blocks(x >> 4, z >> 4);
            State was = b.get(x, y, z);
            b.set(x, y, z, state);
            this.heightmap(x >> 4, z >> 4).set(x, y, z, state);
            if (was.hasTile()) {
                this.tile(new Pos(x, y, z), null);
            }
            this.wrote(x, y, z);
        }
        if (shapes && state.again() != 9) {
            this.again(x, y + state.again(), z);
        }
        return true;
    }

    /** Puts a block straight into its chunk: no heights, no second look, as ores are. The place has to be writable. */
    final void raw(int x, int y, int z, State state) {
        this.blocks(x >> 4, z >> 4).set(x, y, z, state);
        this.wrote(x, y, z);
    }

    public final boolean set(Pos p, State state) {
        return this.set(p.x, p.y, p.z, state, true);
    }

    /** Marks a block to be looked over again. */
    public final void mark(Pos p) {
        if (this.canWrite(p.x, p.z)) {
            this.again(p.x, p.y, p.z);
        }
    }

    /** Marks up to two blocks above, until one is air. */
    public final void markAbove(Pos p) {
        for (int i = 1; i <= 2; i++) {
            Pos up = p.up(i);
            if (this.get(up).air) {
                return;
            }
            this.mark(up);
        }
    }

    /** Gives a block entity its data. */
    public final void data(Pos p, JsonObject tag) {
        if (this.canWrite(p.x, p.z) && !this.outside(p.y)) {
            this.tile(p, tag);
        }
    }

    public final boolean empty(int x, int y, int z) {
        return this.get(x, y, z).air;
    }

    public final boolean empty(Pos p) {
        return this.get(p).air;
    }

    public final boolean outside(int y) {
        return y < this.minY || y >= this.minY + this.height;
    }

    public final int maxY() {
        return this.minY + this.height - 1;
    }

    /** One above the highest block of a kind; see {@link Heightmap}. */
    public final int top(int type, int x, int z) {
        Heightmap h = this.heightmap(x >> 4, z >> 4);
        return h == null ? this.minY : h.get(type, x, z);
    }

    public final PackBiome biome(int x, int y, int z) {
        return this.biomes.at(x, y, z);
    }

    public final PackBiome biome(Pos p) {
        return this.biomes.at(p.x, p.y, p.z);
    }

    /** Whether a block is in a tag, {@code minecraft:}'s by its short name. */
    public final boolean in(State state, String tag) {
        return this.tags.blocks(tag).has(state);
    }

    /** Whether a block's fluid is in a tag of fluids. */
    public final boolean fluidIn(State state, String tag) {
        return !state.dry() && this.fluids.get(tag).contains(state.fluid);
    }
}
