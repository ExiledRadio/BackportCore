package com.exiledradio.backportcore.worldgen.pack.block;

import java.util.Arrays;
import java.util.Collection;
import java.util.HashSet;
import java.util.Set;

/** Some blocks, quick to ask for a state of one. */
public final class BlockSet {
    private final Set<String> blocks;
    private volatile byte[] known = new byte[64];

    public BlockSet(Collection<String> blocks) {
        this.blocks = new HashSet<String>(blocks);
    }

    public boolean has(State state) {
        byte[] known = this.known;
        int i = state.number;
        if (i < known.length && known[i] != 0) {
            return known[i] == 1;
        }
        boolean in = this.blocks.contains(state.block);
        if (i >= known.length) {
            known = Arrays.copyOf(known, Math.max(i + 1, known.length * 2));
        }
        known[i] = in ? (byte) 1 : (byte) 2;
        this.known = known;
        return in;
    }
}
