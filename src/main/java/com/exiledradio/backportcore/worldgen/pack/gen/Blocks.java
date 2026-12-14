package com.exiledradio.backportcore.worldgen.pack.gen;

import com.exiledradio.backportcore.worldgen.pack.block.State;

import java.util.Arrays;
import java.util.BitSet;

/**
 * A chunk's blocks before they are put into a world. Kept in sections of sixteen layers, each with its own list of the
 * states in it, and none where there is only air: hundreds of chunks wait at once.
 */
public final class Blocks {

    /** Sixteen layers. A cell is the place of its state in the list; with more than 256 of those, the states themselves. */
    private static final class Section {
        State[] states = new State[8];
        byte[] cells = new byte[4096];
        int count = 1;
        int last;

        Section() {
            this.states[0] = State.AIR;
        }

        Section(Section of) {
            this.states = of.states.clone();
            this.cells = of.cells == null ? null : of.cells.clone();
            this.count = of.count;
            this.last = of.last;
        }

        State get(int i) {
            return this.cells == null ? this.states[i] : this.states[this.cells[i] & 255];
        }

        void set(int i, State state) {
            if (this.cells == null) {
                this.states[i] = state;
                return;
            }
            int at = this.last;
            if (this.states[at] != state) {
                at = 0;
                while (at < this.count && this.states[at] != state) {
                    at++;
                }
                if (at == 256) {
                    this.spread();
                    this.states[i] = state;
                    return;
                }
                if (at == this.count) {
                    if (at == this.states.length) {
                        this.states = Arrays.copyOf(this.states, at * 2);
                    }
                    this.states[at] = state;
                    this.count++;
                }
                this.last = at;
            }
            this.cells[i] = (byte) at;
        }

        private void spread() {
            State[] all = new State[4096];
            for (int i = 0; i < 4096; i++) {
                all[i] = this.get(i);
            }
            this.states = all;
            this.cells = null;
        }
    }

    public final int chunkX;
    public final int chunkZ;
    public final int minY;
    public final int height;
    private final Section[] sections;
    /** Where water or lava has to start flowing once the chunk is in the world; see {@link #flowing}. */
    private final BitSet flows = new BitSet();

    public Blocks(int chunkX, int chunkZ, int minY, int height) {
        this.chunkX = chunkX;
        this.chunkZ = chunkZ;
        this.minY = minY;
        this.height = height;
        this.sections = new Section[height + 15 >> 4];
    }

    /** {@code x} and {@code z} in the chunk or the world; above and below there is only air. */
    public State get(int x, int y, int z) {
        int i = y - this.minY;
        return i < 0 || i >= this.height ? State.AIR : this.at((x & 15) << 4 | z & 15, i);
    }

    /** A block by its column, {@code x << 4 | z}, and its height above the lowest. */
    public State at(int column, int up) {
        Section s = this.sections[up >> 4];
        return s == null ? State.AIR : s.get((up & 15) << 8 | column);
    }

    public void put(int column, int up, State state) {
        Section s = this.sections[up >> 4];
        if (s == null) {
            if (state == State.AIR) {
                return;
            }
            s = this.sections[up >> 4] = new Section();
        }
        s.set((up & 15) << 8 | column, state);
    }

    /** Whether there is nothing at all in the sixteen layers around one. */
    public boolean empty(int y) {
        int i = y - this.minY;
        return i < 0 || i >= this.height || this.sections[i >> 4] == null;
    }

    /** About what they take in memory. */
    public long bytes() {
        long n = 200L;
        for (Section s : this.sections) {
            n += s == null ? 4L : 80L + 4L * s.states.length + (s.cells == null ? 0L : 4112L);
        }
        return n;
    }

    public Blocks copy() {
        Blocks out = new Blocks(this.chunkX, this.chunkZ, this.minY, this.height);
        for (int i = 0; i < this.sections.length; i++) {
            out.sections[i] = this.sections[i] == null ? null : new Section(this.sections[i]);
        }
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
            this.put((x & 15) << 4 | z & 15, i, state);
        }
    }
}
