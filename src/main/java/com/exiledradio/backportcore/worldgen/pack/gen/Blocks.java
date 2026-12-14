package com.exiledradio.backportcore.worldgen.pack.gen;

import com.exiledradio.backportcore.worldgen.pack.block.State;

import java.util.Arrays;
import java.util.BitSet;

/** A chunk's blocks before they are put into a world. */
public final class Blocks {
    public final int chunkX;
    public final int chunkZ;
    public final int minY;
    public final int height;
    private final State[] states;
    /** Where water or lava has to start flowing once the chunk is in the world; see {@link #flowing}. */
    private final BitSet flows = new BitSet();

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

    /** A block by its place in the array: the column, {@code x << 4 | z}, times the height, plus the height in it. */
    public State at(int index) {
        return this.states[index];
    }

    public void put(int index, State state) {
        this.states[index] = state;
    }

    public Blocks copy() {
        Blocks out = new Blocks(this.chunkX, this.chunkZ, this.minY, this.height);
        System.arraycopy(this.states, 0, out.states, 0, this.states.length);
        return out;
    }

    void flow(int x, int y, int z) {
        int i = y - this.minY;
        if (i >= 0 && i < this.height) {
            this.flows.set(((x & 15) << 4 | z & 15) * this.height + i);
        }
    }

    /** The places whose fluid has to flow, {@code x << 4 | z} times the height plus the height above the lowest block. */
    public BitSet flowing() {
        return this.flows;
    }

    public void set(int x, int y, int z, State state) {
        int i = y - this.minY;
        if (i >= 0 && i < this.height) {
            this.states[((x & 15) << 4 | z & 15) * this.height + i] = state;
        }
    }
}
