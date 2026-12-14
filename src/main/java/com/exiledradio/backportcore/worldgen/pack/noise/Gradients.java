package com.exiledradio.backportcore.worldgen.pack.noise;

import java.util.Random;

/** What the gradient noises share: a shuffled table and the sixteen directions. */
abstract class Gradients extends Noise {

    /** Directions by hash, x, y, z in a row. */
    static final float[] GX = {1, -1, 1, -1, 1, -1, 1, -1, 0, 0, 0, 0, 1, 0, -1, 0};
    static final float[] GY = {1, 1, -1, -1, 0, 0, 0, 0, 1, -1, 1, -1, 1, -1, 1, -1};
    static final float[] GZ = {0, 0, 0, 0, 1, 1, -1, -1, 1, 1, -1, -1, 0, 1, 0, -1};

    private static final double HALF = Math.nextDown(1.6777216E7D);

    final int[] perm = new int[256];
    final double ox;
    final double oy;
    final double oz;

    Gradients(Random random, double spread) {
        this.ox = random.nextDouble() * spread;
        this.oy = random.nextDouble() * spread;
        this.oz = random.nextDouble() * spread;
        for (int i = 0; i < 256; i++) {
            this.perm[i] = i;
        }
        for (int i = 0; i < 256; i++) {
            int at = random.nextInt(256 - i);
            int was = this.perm[i];
            this.perm[i] = this.perm[at + i];
            this.perm[at + i] = was;
        }
    }

    static double wrap(double v) {
        return v >= -HALF && v < HALF ? v : v - Math.floor(v / 3.3554432E7D + 0.5D) * 3.3554432E7D;
    }
}
