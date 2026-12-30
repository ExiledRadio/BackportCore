package com.exiledradio.backportcore.worldgen.pack.noise;

import com.exiledradio.backportcore.worldgen.pack.density.Range;

import java.util.Random;

/** Simplex noise: the end's islands, biome temperatures and the older noises of surfaces and plants. */
public final class Simplex extends Gradients {

    private static final double F2 = 0.5D * (Math.sqrt(3.0D) - 1.0D);
    private static final double G2 = (3.0D - Math.sqrt(3.0D)) / 6.0D;

    public Simplex(Random random) {
        super(random, 256.0D);
    }

    /** @param centered true to leave out the random offset (the end's islands) */
    public Simplex(Random random, boolean centered) {
        super(random, centered ? 0.0D : 256.0D);
    }

    @Override
    public Range range() {
        return Range.symmetric(2.0F);
    }

    private static double corner(int g, double x, double y, double z, double base) {
        double t = base - x * x - y * y - z * z;
        if (t < 0.0D) {
            return 0.0D;
        }
        t *= t;
        return t * t * ((double) GX[g] * x + (double) GY[g] * y + (double) GZ[g] * z);
    }

    private int p(int i) {
        return this.perm[i & 255];
    }

    @Override
    public float get(double px, double py) {
        double x = px + this.ox;
        double y = py + this.oy;
        double s = (x + y) * F2;
        int i = ModernMath.floor(x + s);
        int j = ModernMath.floor(y + s);
        double t = (double) (i + j) * G2;
        double x0 = x - ((double) i - t);
        double y0 = y - ((double) j - t);
        int i1 = x0 > y0 ? 1 : 0;
        int j1 = 1 - i1;
        double x1 = x0 - (double) i1 + G2;
        double y1 = y0 - (double) j1 + G2;
        double x2 = x0 - 1.0D + 2.0D * G2;
        double y2 = y0 - 1.0D + 2.0D * G2;
        int ii = i & 255;
        int jj = j & 255;
        double n0 = corner(this.p(ii + this.p(jj)) % 12, x0, y0, 0.0D, 0.5D);
        double n1 = corner(this.p(ii + i1 + this.p(jj + j1)) % 12, x1, y1, 0.0D, 0.5D);
        double n2 = corner(this.p(ii + 1 + this.p(jj + 1)) % 12, x2, y2, 0.0D, 0.5D);
        return (float) (70.0D * (n0 + n1 + n2));
    }

    @Override
    public float get(double px, double py, double pz) {
        double x = px + this.ox;
        double y = py + this.oy;
        double z = pz + this.oz;
        double s = (x + y + z) * 0.3333333333333333D;
        int i = ModernMath.floor(x + s);
        int j = ModernMath.floor(y + s);
        int k = ModernMath.floor(z + s);
        double g3 = 0.16666666666666666D;
        double t = (double) (i + j + k) * g3;
        double x0 = x - ((double) i - t);
        double y0 = y - ((double) j - t);
        double z0 = z - ((double) k - t);
        int i1 = 0, j1 = 0, k1 = 0, i2 = 0, j2 = 0, k2 = 0;
        if (x0 >= y0) {
            i2 = 1;
            if (y0 >= z0) {
                i1 = 1;
                j2 = 1;
            } else {
                k2 = 1;
                if (x0 >= z0) {
                    i1 = 1;
                } else {
                    k1 = 1;
                }
            }
        } else {
            j2 = 1;
            if (y0 < z0) {
                k1 = 1;
                k2 = 1;
            } else {
                j1 = 1;
                if (x0 < z0) {
                    k2 = 1;
                } else {
                    i2 = 1;
                }
            }
        }
        double x1 = x0 - (double) i1 + g3;
        double y1 = y0 - (double) j1 + g3;
        double z1 = z0 - (double) k1 + g3;
        double x2 = x0 - (double) i2 + 0.3333333333333333D;
        double y2 = y0 - (double) j2 + 0.3333333333333333D;
        double z2 = z0 - (double) k2 + 0.3333333333333333D;
        double x3 = x0 - 1.0D + 0.5D;
        double y3 = y0 - 1.0D + 0.5D;
        double z3 = z0 - 1.0D + 0.5D;
        int ii = i & 255;
        int jj = j & 255;
        int kk = k & 255;
        double n0 = corner(this.p(ii + this.p(jj + this.p(kk))) % 12, x0, y0, z0, 0.6D);
        double n1 = corner(this.p(ii + i1 + this.p(jj + j1 + this.p(kk + k1))) % 12, x1, y1, z1, 0.6D);
        double n2 = corner(this.p(ii + i2 + this.p(jj + j2 + this.p(kk + k2))) % 12, x2, y2, z2, 0.6D);
        double n3 = corner(this.p(ii + 1 + this.p(jj + 1 + this.p(kk + 1))) % 12, x3, y3, z3, 0.6D);
        return (float) (32.0D * (n0 + n1 + n2 + n3));
    }
}
