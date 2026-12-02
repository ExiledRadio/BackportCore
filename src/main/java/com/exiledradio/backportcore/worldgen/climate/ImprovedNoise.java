package com.exiledradio.backportcore.worldgen.climate;

/**
 * 1.18's ImprovedNoise (one Perlin octave), the plain 3D form the climate noises use. Same arithmetic in the same order
 * as Mojang's, so results are bit-identical; the permutation table is doubled so lookups need no wrap.
 */
final class ImprovedNoise {
    final double xo;
    final double yo;
    final double zo;
    /** The permutation, doubled plus one, so {@code p[p[i] + j]} needs no wrap for j in 0..256. */
    private final int[] p = new int[514];

    ImprovedNoise(Xoroshiro random) {
        this.xo = random.nextDouble() * 256.0D;
        this.yo = random.nextDouble() * 256.0D;
        this.zo = random.nextDouble() * 256.0D;
        byte[] t = new byte[256];
        for (int i = 0; i < 256; i++) {
            t[i] = (byte) i;
        }
        for (int k = 0; k < 256; k++) {
            int j = random.nextInt(256 - k);
            byte b = t[k];
            t[k] = t[k + j];
            t[k + j] = b;
        }
        for (int i = 0; i < 514; i++) {
            this.p[i] = t[i & 255] & 255;
        }
    }

    private static int floor(double v) {
        int i = (int) v;
        return v < (double) i ? i - 1 : i;
    }

    /** {@code noise(x, y, z)}: no y snapping. */
    double noise(double x, double y, double z) {
        double d0 = x + this.xo;
        double d1 = y + this.yo;
        double d2 = z + this.zo;
        int i = floor(d0);
        int j = floor(d1);
        int k = floor(d2);
        double fx = d0 - (double) i;
        double fy = d1 - (double) j;
        double fz = d2 - (double) k;
        return sampleAndLerp(i, j, k, fx, fy, fz);
    }

    /** SimplexNoise.GRADIENT as doubles: x, y, z per hash. */
    private static final double[] GX = {1, -1, 1, -1, 1, -1, 1, -1, 0, 0, 0, 0, 1, 0, -1, 0};
    private static final double[] GY = {1, 1, -1, -1, 0, 0, 0, 0, 1, -1, 1, -1, 1, -1, 1, -1};
    private static final double[] GZ = {0, 0, 0, 0, 1, 1, -1, -1, 1, 1, -1, -1, 0, 1, 0, -1};

    private static double grad(int hash, double x, double y, double z) {
        int h = hash & 15;
        return GX[h] * x + GY[h] * y + GZ[h] * z;
    }

    private double sampleAndLerp(int x, int y, int z, double fx, double fy, double fz) {
        int[] p = this.p;
        int xi = x & 255;
        int yi = y & 255;
        int zi = z & 255;
        int i = p[xi];
        int j = p[xi + 1];
        int k = p[i + yi];
        int l = p[i + yi + 1];
        int i1 = p[j + yi];
        int j1 = p[j + yi + 1];
        double d0 = grad(p[k + zi], fx, fy, fz);
        double d1 = grad(p[i1 + zi], fx - 1.0D, fy, fz);
        double d2 = grad(p[l + zi], fx, fy - 1.0D, fz);
        double d3 = grad(p[j1 + zi], fx - 1.0D, fy - 1.0D, fz);
        double d4 = grad(p[k + zi + 1], fx, fy, fz - 1.0D);
        double d5 = grad(p[i1 + zi + 1], fx - 1.0D, fy, fz - 1.0D);
        double d6 = grad(p[l + zi + 1], fx, fy - 1.0D, fz - 1.0D);
        double d7 = grad(p[j1 + zi + 1], fx - 1.0D, fy - 1.0D, fz - 1.0D);
        double sx = fx * fx * fx * (fx * (fx * 6.0D - 15.0D) + 10.0D);
        double sy = fy * fy * fy * (fy * (fy * 6.0D - 15.0D) + 10.0D);
        double sz = fz * fz * fz * (fz * (fz * 6.0D - 15.0D) + 10.0D);
        // Mth.lerp3(sx, sy, sz, d0..d7)
        double a = d0 + sx * (d1 - d0);
        double b = d2 + sx * (d3 - d2);
        double c = d4 + sx * (d5 - d4);
        double d = d6 + sx * (d7 - d6);
        double ab = a + sy * (b - a);
        double cd = c + sy * (d - c);
        return ab + sz * (cd - ab);
    }
}
