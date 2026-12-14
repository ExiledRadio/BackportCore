package com.exiledradio.backportcore.worldgen.pack.gen;

import com.exiledradio.backportcore.worldgen.pack.block.State;

import java.util.Arrays;

/** A chunk's blocks before they are put into a world. */
public final class Blocks {
    public final int chunkX;
    public final int chunkZ;
    public final int minY;
    public final int height;
    private final State[] states;

    public Blocks(int chunkX, int chunkZ, int minY, int height) {
        this.chunkX = chunkX;
        this.chunkZ = chunkZ;
        this.minY = minY;
        this.height = height;
        this.states = new State[256 * height];
        Arrays.fill(this.states, State.AIR);
    }

    /** {@code x} and {@code z} in the chunk or the world; above and below there is only air. */
    public State get(int x, int y, int z) {
        int i = y - this.minY;
        return i < 0 || i >= this.height ? State.AIR : this.states[((x & 15) << 4 | z & 15) * this.height + i];
    }

    public void set(int x, int y, int z, State state) {
        int i = y - this.minY;
        if (i >= 0 && i < this.height) {
            this.states[((x & 15) << 4 | z & 15) * this.height + i] = state;
        }
    }
}
