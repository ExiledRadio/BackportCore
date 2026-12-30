package com.exiledradio.backportcore.worldgen.pack.noise;

import com.exiledradio.backportcore.worldgen.pack.density.Range;
import com.exiledradio.backportcore.worldgen.pack.density.Volume;

import java.util.Random;

/**
 * Perlin noise, in floats past the first subtraction as since 26.3. With a smear (the old terrain noise only) the height
 * within a cell moves in steps of {@code smear}.
 */
public final class Perlin extends Gradients {

    public static final double DEVIATION = 0.2702247831245211D;

    private final double smear;

    public Perlin(Random random) {
        this(random, 0.0D);
    }

    Perlin(Random random, double smear) {
        super(random, 256.0D);
        this.smear = smear;
    }

    static Range range(double smear) {
        return Range.symmetric((float) (Math.abs(smear) + 2.0D));
    }

    @Override
    public Range range() {
        return range(this.smear);
    }

    private double step(double original, double within) {
        double limit = original >= 0.0D && original < within ? original : within;
        return (double) ModernMath.floor(limit / this.smear + (double) 1.0E-7F) * this.smear;
    }

    @Override
    public float get(double x, double z) {
        return this.get(wrap(x), 0.0D, wrap(z));
    }

    @Override
    public float get(double px, double py, double pz) {
        double x = wrap(px) + this.ox;
        double y = wrap(py) + this.oy;
        double z = wrap(pz) + this.oz;
        int fx = ModernMath.floor(x);
        int fy = ModernMath.floor(y);
        int fz = ModernMath.floor(z);
        float rx = (float) (x - (double) fx);
        double dy = y - (double) fy;
        float rz = (float) (z - (double) fz);
        float smoothY = (float) dy;
        float ry = this.smear == 0.0D ? smoothY : (float) (dy - this.step(py, dy));
        int[] p = this.perm;
        int x0 = p[fx & 255];
        int x1 = p[fx + 1 & 255];
        int a = p[x0 + fy & 255];
        int b = p[x0 + fy + 1 & 255];
        int c = p[x1 + fy & 255];
        int d = p[x1 + fy + 1 & 255];
        return ModernMath.lerp3(ModernMath.smooth(rx), ModernMath.smooth(smoothY), ModernMath.smooth(rz),
                dot(p[a + fz & 255], rx, ry, rz), dot(p[c + fz & 255], rx - 1.0F, ry, rz),
                dot(p[b + fz & 255], rx, ry - 1.0F, rz), dot(p[d + fz & 255], rx - 1.0F, ry - 1.0F, rz),
                dot(p[a + fz + 1 & 255], rx, ry, rz - 1.0F), dot(p[c + fz + 1 & 255], rx - 1.0F, ry, rz - 1.0F),
                dot(p[b + fz + 1 & 255], rx, ry - 1.0F, rz - 1.0F), dot(p[d + fz + 1 & 255], rx - 1.0F, ry - 1.0F, rz - 1.0F));
    }

    private static float dot(int hash, float x, float y, float z) {
        int g = hash & 15;
        return GX[g] * x + GY[g] * y + GZ[g] * z;
    }

    @Override
    public void addTo(float[] out, Volume v, double xzScale, double yScale, float amplitude) {
        int[] p = this.perm;
        int sizeY = v.sizeY;
        int at = 0;
        for (int ix = 0; ix < v.sizeX; ix++) {
            double x = wrap((double) v.x(ix) * xzScale) + this.ox;
            int fx = ModernMath.floor(x);
            float rx = (float) (x - (double) fx);
            float ux = rx - 1.0F;
            int x0 = p[fx & 255];
            int x1 = p[fx + 1 & 255];
            float ax = ModernMath.smooth(rx);
            for (int iz = 0; iz < v.sizeZ; iz++) {
                double z = wrap((double) v.z(iz) * xzScale) + this.oz;
                int fz = ModernMath.floor(z);
                float rz = (float) (z - (double) fz);
                float uz = rz - 1.0F;
                float az = ModernMath.smooth(rz);
                int last = Integer.MIN_VALUE;
                float s000 = 0.0F, s100 = 0.0F, s010 = 0.0F, s110 = 0.0F, s001 = 0.0F, s101 = 0.0F, s011 = 0.0F, s111 = 0.0F;
                float g000 = 0.0F, g100 = 0.0F, g010 = 0.0F, g110 = 0.0F, g001 = 0.0F, g101 = 0.0F, g011 = 0.0F, g111 = 0.0F;
                for (int iy = 0; iy < sizeY; iy++) {
                    double original = (double) v.y(iy) * yScale;
                    double y = wrap(original) + this.oy;
                    int fy = ModernMath.floor(y);
                    double dy = y - (double) fy;
                    float ry = (float) dy;
                    float ay = ModernMath.smooth(ry);
                    if (fy != last) {
                        int a = p[x0 + fy & 255] + fz;
                        int b = p[x0 + fy + 1 & 255] + fz;
                        int c = p[x1 + fy & 255] + fz;
                        int d = p[x1 + fy + 1 & 255] + fz;
                        int g = p[a & 255] & 15;
                        s000 = GX[g] * rx + GZ[g] * rz;
                        g000 = GY[g];
                        g = p[c & 255] & 15;
                        s100 = GX[g] * ux + GZ[g] * rz;
                        g100 = GY[g];
                        g = p[b & 255] & 15;
                        s010 = GX[g] * rx + GZ[g] * rz;
                        g010 = GY[g];
                        g = p[d & 255] & 15;
                        s110 = GX[g] * ux + GZ[g] * rz;
                        g110 = GY[g];
                        g = p[a + 1 & 255] & 15;
                        s001 = GX[g] * rx + GZ[g] * uz;
                        g001 = GY[g];
                        g = p[c + 1 & 255] & 15;
                        s101 = GX[g] * ux + GZ[g] * uz;
                        g101 = GY[g];
                        g = p[b + 1 & 255] & 15;
                        s011 = GX[g] * rx + GZ[g] * uz;
                        g011 = GY[g];
                        g = p[d + 1 & 255] & 15;
                        s111 = GX[g] * ux + GZ[g] * uz;
                        g111 = GY[g];
                        last = fy;
                    }
                    if (this.smear != 0.0D) {
                        ry = (float) (dy - this.step(original, dy));
                    }
                    float uy = ry - 1.0F;
                    out[at] = out[at] + amplitude * ModernMath.lerp3(ax, ay, az, s000 + g000 * ry, s100 + g100 * ry, s010 + g010 * uy, s110 + g110 * uy,
                            s001 + g001 * ry, s101 + g101 * ry, s011 + g011 * uy, s111 + g111 * uy);
                    at++;
                }
            }
        }
    }
}
