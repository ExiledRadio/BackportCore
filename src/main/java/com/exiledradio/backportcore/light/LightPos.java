package com.exiledradio.backportcore.light;

import net.minecraft.block.Block;
import net.minecraft.util.math.BlockPos;

/** Block positions packed in a long as {@code BlockPos.toLong} packs them: x 26 bits, y 12, z 26. */
final class LightPos {

    private static final int Y_BITS = 12;
    private static final int Z_BITS = 26;
    private static final int X_SHIFT = Y_BITS + Z_BITS;
    private static final long X_MASK = (1L << 26) - 1;
    private static final long Y_MASK = (1L << Y_BITS) - 1;
    private static final long Z_MASK = (1L << Z_BITS) - 1;

    private LightPos() {
    }

    static long pack(int x, int y, int z) {
        return ((long) x & X_MASK) << X_SHIFT | ((long) y & Y_MASK) << Z_BITS | ((long) z & Z_MASK);
    }

    static int x(long p) {
        return (int) (p >> X_SHIFT);
    }

    static int y(long p) {
        return (int) (p << (64 - X_SHIFT) >> (64 - Y_BITS));
    }

    static int z(long p) {
        return (int) (p << (64 - Z_BITS) >> (64 - Z_BITS));
    }
}
