package com.exiledradio.backportcore.worldgen.pack.density;

import com.exiledradio.backportcore.worldgen.pack.noise.ModernMath;
import com.exiledradio.backportcore.worldgen.pack.noise.Noise;
import com.exiledradio.backportcore.worldgen.pack.noise.Octaves;
import com.exiledradio.backportcore.worldgen.pack.noise.Rng;
import com.exiledradio.backportcore.worldgen.pack.noise.Simplex;
import com.exiledradio.backportcore.worldgen.pack.noise.Stack;

import java.util.Arrays;

/** The functions that are not made of others: noises, gradients, distances. */
final class Gens {

    private Gens() {
    }

    /** A noise at a place, scaled and moved. */
    static final class NoiseAt extends Ops.Made {
        final String id;
        final Octaves noise;
        final double xz;
        final double y;

        NoiseAt(String id, Octaves noise, double xz, double y, Fn... shifts) {
            super(shifts);
            this.id = id;
            this.noise = noise;
            this.xz = xz;
            this.y = y;
        }

        @Override
        Fn with(Fn[] of) {
            return new NoiseAt(this.id, this.noise, this.xz, this.y, of);
        }

        @Override
        Range findRange() {
            return this.noise.range();
        }

        @Override
        int findAxes() {
            return super.findAxes() | (this.y == 0.0D ? 0 : Y) | (this.xz == 0.0D ? 0 : X | Z);
        }

        @Override
        Sampler compile(Compiler c) {
            Noise noise = c.world.noise(this.id);
            if (this.of[0].isZero() && this.of[1].isZero() && this.of[2].isZero()) {
                return new Plain(noise, this.xz, this.y);
            }
            return new Shifted(noise, this.xz, this.y, c.compile(this.of[0]), this.of[1].isZero() ? null : c.compile(this.of[1]),
                    c.compile(this.of[2]));
        }
    }

    static final class Plain extends Sampler {
        final Noise noise;
        final double xz;
        final double y;

        Plain(Noise noise, double xz, double y) {
            this.noise = noise;
            this.xz = xz;
            this.y = y;
        }

        @Override
        public void fill(Ctx c, float[] out, Volume v) {
            Arrays.fill(out, 0, v.size, 0.0F);
            this.noise.addTo(out, v, this.xz, this.y, 1.0F);
        }

        @Override
        public float at(Ctx c, int x, int y, int z) {
            return this.noise.get((double) x * this.xz, (double) y * this.y, (double) z * this.xz);
        }
    }

    private static final class Shifted extends Sampler {
        final Noise noise;
        final double xz;
        final double y;
        final Sampler dx;
        final Sampler dy;
        final Sampler dz;

        Shifted(Noise noise, double xz, double y, Sampler dx, Sampler dy, Sampler dz) {
            this.noise = noise;
            this.xz = xz;
            this.y = y;
            this.dx = dx;
            this.dy = dy;
            this.dz = dz;
        }

        @Override
        public void fill(Ctx c, float[] out, Volume v) {
            this.dx.fill(c, out, v);
            float[] sy = null;
            if (this.dy != null) {
                sy = c.take(v.size);
                this.dy.fill(c, sy, v);
            }
            float[] sz = c.take(v.size);
            this.dz.fill(c, sz, v);
            int i = 0;
            for (int ix = 0; ix < v.sizeX; ix++) {
                double x = (double) v.x(ix) * this.xz;
                for (int iz = 0; iz < v.sizeZ; iz++) {
                    double z = (double) v.z(iz) * this.xz;
                    for (int iy = 0; iy < v.sizeY; iy++) {
                        double y = (double) v.y(iy) * this.y;
                        out[i] = this.noise.get(x + (double) out[i], sy == null ? y : y + (double) sy[i], z + (double) sz[i]);
                        i++;
                    }
                }
            }
            if (sy != null) {
                c.give(sy);
            }
            c.give(sz);
        }

        @Override
        public float at(Ctx c, int x, int y, int z) {
            double sy = (double) y * this.y;
            return this.noise.get((double) x * this.xz + (double) this.dx.at(c, x, y, z),
                    this.dy == null ? sy : sy + (double) this.dy.at(c, x, y, z), (double) z * this.xz + (double) this.dz.at(c, x, y, z));
        }
    }

    /** What the overworld moves its noises by. Type 0 is {@code shift_a}, 1 {@code shift_b}, 2 {@code shift}. */
    static final class Shift extends Fn {
        static final String[] NAMES = {"shift_a", "shift_b", "shift"};
        final int type;
        final String id;
        final Octaves noise;

        Shift(int type, String id, Octaves noise) {
            this.type = type;
            this.id = id;
            this.noise = noise;
        }

        @Override
        Range findRange() {
            return Range.mul(this.noise.range(), Range.exact(4.0F));
        }

        @Override
        int findAxes() {
            return this.type == 2 ? ALL : X | Z;
        }

        @Override
        Sampler compile(Compiler c) {
            final Noise noise = c.world.noise(this.id);
            if (this.type != 1) {
                return new Samplers.One(Samplers.One.MUL, new Plain(noise, 0.25D, this.type == 0 ? 0.0D : 0.25D), 4.0F);
            }
            return new Sampler() {
                @Override
                public void fill(Ctx c, float[] out, Volume v) {
                    Volume turned = new Volume(v.sizeZ, v.sizeX, 1, v.minZ, v.minX, 0, v.stepZ, v.stepX, 1);
                    float[] from = c.take(turned.size);
                    Arrays.fill(from, 0, turned.size, 0.0F);
                    noise.addTo(from, turned, 0.25D, 0.25D, 4.0F);
                    for (int ix = 0; ix < v.sizeX; ix++) {
                        for (int iz = 0; iz < v.sizeZ; iz++) {
                            int at = v.index(ix, 0, iz);
                            Arrays.fill(out, at, at + v.sizeY, from[turned.index(iz, ix, 0)]);
                        }
                    }
                    c.give(from);
                }

                @Override
                public float at(Ctx c, int x, int y, int z) {
                    return noise.get((double) z * 0.25D, (double) x * 0.25D, 0.0D) * 4.0F;
                }
            };
        }
    }

    /** A straight rise along an axis. */
    static final class Gradient extends Fn {
        static final String[] TILING = {"clamp_to_edge", "repeat", "mirrored_repeat"};
        final int axis;
        final int tiling;
        final Anchor from;
        final Anchor to;
        final float fromValue;
        final float toValue;

        Gradient(int axis, int tiling, Anchor from, Anchor to, float fromValue, float toValue) {
            this.axis = axis;
            this.tiling = tiling;
            this.from = from;
            this.to = to;
            this.fromValue = fromValue;
            this.toValue = toValue;
        }

        @Override
        Range findRange() {
            return Range.around(this.fromValue, this.toValue);
        }

        @Override
        int findAxes() {
            return this.axis;
        }

        @Override
        Sampler compile(Compiler c) {
            final int from = this.from.y(c.world.minY(), c.world.height(), c.world.seaLevel());
            int to = this.to.y(c.world.minY(), c.world.height(), c.world.seaLevel());
            if (from == to) {
                to = from + 1;
            }
            final int length = to - from;
            final int min = Math.min(from, to);
            final int max = Math.max(from, to);
            final float start = this.fromValue;
            final float rise = (this.toValue - this.fromValue) / (float) length;
            final int axis = this.axis;
            final int tiling = this.tiling;
            return new Sampler() {
                private float value(int at) {
                    if (tiling == 0) {
                        return start + (float) (ModernMath.clamp(at, min, max) - from) * rise;
                    }
                    int past = at - from;
                    int within = Math.floorMod(past, length);
                    if (tiling == 2 && (Math.floorDiv(past, length) & 1) != 0) {
                        within = length - within;
                    }
                    return start + (float) within * rise;
                }

                @Override
                public void fill(Ctx c, float[] out, Volume v) {
                    int i = 0;
                    if (axis == Y) {
                        for (int iy = 0; iy < v.sizeY; iy++) {
                            out[iy] = this.value(v.y(iy));
                        }
                        for (i = v.sizeY; i < v.size; i += v.sizeY) {
                            System.arraycopy(out, 0, out, i, v.sizeY);
                        }
                        return;
                    }
                    for (int ix = 0; ix < v.sizeX; ix++) {
                        for (int iz = 0; iz < v.sizeZ; iz++) {
                            Arrays.fill(out, i, i + v.sizeY, this.value(axis == X ? v.x(ix) : v.z(iz)));
                            i += v.sizeY;
                        }
                    }
                }

                @Override
                public float at(Ctx c, int x, int y, int z) {
                    return this.value(axis == X ? x : axis == Y ? y : z);
                }
            };
        }
    }

    static final class Distance extends Fn {
        static final String[] METRICS = {"euclidean", "euclidean_squared", "manhattan", "chebyshev"};
        final int x;
        final int y;
        final int z;
        final int metric;

        Distance(int x, int y, int z, int metric) {
            this.x = x;
            this.y = y;
            this.z = z;
            this.metric = metric;
        }

        @Override
        Range findRange() {
            return Range.of(0.0F, Float.POSITIVE_INFINITY);
        }

        @Override
        int findAxes() {
            return ALL;
        }

        @Override
        Sampler compile(Compiler c) {
            return new Sampler() {
                @Override
                public void fill(Ctx c, float[] out, Volume v) {
                    eachPoint(this, c, out, v);
                }

                @Override
                public float at(Ctx c, int x, int y, int z) {
                    float dx = (float) (Distance.this.x - x);
                    float dy = (float) (Distance.this.y - y);
                    float dz = (float) (Distance.this.z - z);
                    switch (Distance.this.metric) {
                        case 0:
                            return ModernMath.sqrt(dx * dx + dy * dy + dz * dz);
                        case 1:
                            return dx * dx + dy * dy + dz * dz;
                        case 2:
                            return Math.abs(dx) + Math.abs(dy) + Math.abs(dz);
                        default:
                            return Math.max(Math.max(Math.abs(dx), Math.abs(dy)), Math.abs(dz));
                    }
                }
            };
        }
    }

    /** The end's outer islands. */
    static final class EndIslands extends Fn {
        @Override
        Range findRange() {
            return Range.of(-0.84375F, 0.5625F);
        }

        @Override
        int findAxes() {
            return X | Z;
        }

        static float height(Simplex noise, int sectionX, int sectionZ) {
            int chunkX = sectionX / 2;
            int chunkZ = sectionZ / 2;
            int restX = sectionX % 2;
            int restZ = sectionZ % 2;
            float best = -100.0F;
            for (int dx = -12; dx <= 12; dx++) {
                for (int dz = -12; dz <= 12; dz++) {
                    long x = (long) (chunkX + dx);
                    long z = (long) (chunkZ + dz);
                    if (x * x + z * z > 4096L && noise.get((double) x, (double) z) < -0.9F) {
                        float size = (Math.abs((float) x) * 3439.0F + Math.abs((float) z) * 147.0F) % 13.0F + 9.0F;
                        float ox = (float) (restX - dx * 2);
                        float oz = (float) (restZ - dz * 2);
                        best = Math.max(best, ModernMath.clamp(100.0F - ModernMath.sqrt(ox * ox + oz * oz) * size, -100.0F, 80.0F));
                    }
                }
            }
            return best;
        }

        @Override
        Sampler compile(Compiler c) {
            Rng random = c.world.endIslandRandom();
            random.skip(17292);
            final Simplex noise = new Simplex(random, true);
            return new Sampler() {
                @Override
                public void fill(Ctx c, float[] out, Volume v) {
                    int i = 0;
                    for (int ix = 0; ix < v.sizeX; ix++) {
                        for (int iz = 0; iz < v.sizeZ; iz++) {
                            Arrays.fill(out, i, i + v.sizeY, this.at(c, v.x(ix), 0, v.z(iz)));
                            i += v.sizeY;
                        }
                    }
                }

                @Override
                public float at(Ctx c, int x, int y, int z) {
                    return (height(noise, x / 8, z / 8) - 8.0F) / 128.0F;
                }
            };
        }
    }

    /** What only the world at hand knows: type 0 {@code blend_alpha}, 1 {@code blend_offset}, 2 {@code beardifier}. */
    static final class Given extends Fn {
        static final String[] NAMES = {"blend_alpha", "blend_offset", "beardifier"};
        final int type;

        Given(int type) {
            this.type = type;
        }

        @Override
        Range findRange() {
            return this.type == 0 ? Range.of(0.0F, 1.0F) : Range.ALL;
        }

        @Override
        int findAxes() {
            return this.type == 2 ? ALL : X | Z;
        }

        @Override
        Sampler compile(Compiler c) {
            if (this.type != 2) {
                return new Samplers.Fixed(this.type == 0 ? 1.0F : 0.0F);
            }
            return new Sampler() {
                @Override
                public void fill(Ctx c, float[] out, Volume v) {
                    if (c.beard == null) {
                        Arrays.fill(out, 0, v.size, 0.0F);
                    } else {
                        c.beard.fill(c, out, v);
                    }
                }

                @Override
                public float at(Ctx c, int x, int y, int z) {
                    return c.beard == null ? 0.0F : c.beard.at(c, x, y, z);
                }
            };
        }
    }

    /** The terrain noise from before 1.18: between two stacks of sixteen octaves by a third of eight. */
    static final class OldTerrain extends Fn {
        private static final double LIMIT = (double) 0.99998474F;
        final double xz;
        final double y;
        final double xzFactor;
        final double yFactor;
        final double smear;

        OldTerrain(double xz, double y, double xzFactor, double yFactor, double smear) {
            this.xz = 684.412D * xz;
            this.y = 684.412D * y;
            this.xzFactor = xzFactor;
            this.yFactor = yFactor;
            this.smear = smear;
        }

        @Override
        Range findRange() {
            return Stack.oldRange(-15, this.y * this.smear, LIMIT);
        }

        @Override
        int findAxes() {
            return ALL;
        }

        @Override
        Sampler compile(Compiler c) {
            Rng random = c.world.terrainRandom();
            double smear = this.y * this.smear;
            Stack low = Stack.old(random, -15, smear, LIMIT);
            Stack high = Stack.old(random, -15, smear, LIMIT);
            Stack main = Stack.old(random, -7, smear / this.yFactor, 12.75D);
            Sampler choice = new Samplers.Clamped(new Samplers.One(Samplers.One.ADD,
                    new Plain(main, this.xz / this.xzFactor, this.y / this.yFactor), 0.5F), 0.0F, 1.0F);
            return new Samplers.Between(choice, new Plain(low, this.xz, this.y), new Plain(high, this.xz, this.y));
        }
    }
}
