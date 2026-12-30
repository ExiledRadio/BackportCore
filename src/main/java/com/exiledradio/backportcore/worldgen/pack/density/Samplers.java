package com.exiledradio.backportcore.worldgen.pack.density;

import com.exiledradio.backportcore.worldgen.pack.noise.ModernMath;

import java.util.Arrays;

/** What the functions in {@link Ops} turn into. */
final class Samplers {

    private Samplers() {
    }

    static final class Fixed extends Sampler {
        final float value;

        Fixed(float value) {
            this.value = value;
        }

        @Override
        public void fill(Ctx c, float[] out, Volume v) {
            Arrays.fill(out, 0, v.size, this.value);
        }

        @Override
        public float at(Ctx c, int x, int y, int z) {
            return this.value;
        }
    }

    /** One value from one, by {@link Ops.Unary}'s and then {@link Ops.Round}'s types. */
    static final class Unary extends Sampler {
        static final int ROUND = 11;

        final int type;
        final Sampler in;

        Unary(int type, Sampler in) {
            this.type = type;
            this.in = in;
        }

        static float one(int type, float v) {
            switch (type) {
                case 0:
                    return Math.abs(v);
                case 1:
                    return v * v;
                case 2:
                    return v * v * v;
                case 3:
                    return ModernMath.sqrt(v);
                case 4:
                    return v > 0.0F ? v : v * 0.5F;
                case 5:
                    return v > 0.0F ? v : v * 0.25F;
                case 6:
                    return 1.0F / v;
                case 7:
                    return -v;
                case 8:
                    float k = ModernMath.clamp(v, -1.0F, 1.0F);
                    return k / 2.0F - k * k * k / 24.0F;
                case 9:
                    return (float) Math.log((double) v);
                case 10:
                    return Math.signum(v);
                default:
                    return whole(type - ROUND, v);
            }
        }

        static float whole(int type, float v) {
            switch (type) {
                case 0:
                    return (float) Math.floor((double) v);
                case 1:
                    return (float) Math.round(v);
                case 2:
                    return (float) Math.ceil((double) v);
                default:
                    return v > 0.0F ? (float) Math.floor((double) v) : (float) Math.ceil((double) v);
            }
        }

        @Override
        public void fill(Ctx c, float[] out, Volume v) {
            this.in.fill(c, out, v);
            int t = this.type;
            for (int i = 0; i < v.size; i++) {
                out[i] = one(t, out[i]);
            }
        }

        @Override
        public float at(Ctx c, int x, int y, int z) {
            return one(this.type, this.in.at(c, x, y, z));
        }
    }

    /** A function and a number. */
    static final class One extends Sampler {
        static final int ADD = 0;
        static final int FROM = 1;
        static final int MUL = 2;
        static final int INTO = 3;
        static final int MIN = 4;
        static final int MAX = 5;

        final int type;
        final Sampler in;
        final float k;

        One(int type, Sampler in, float k) {
            this.type = type;
            this.in = in;
            this.k = k;
        }

        @Override
        public void fill(Ctx c, float[] out, Volume v) {
            this.in.fill(c, out, v);
            int n = v.size;
            float k = this.k;
            switch (this.type) {
                case ADD:
                    for (int i = 0; i < n; i++) {
                        out[i] += k;
                    }
                    return;
                case FROM:
                    for (int i = 0; i < n; i++) {
                        out[i] = k - out[i];
                    }
                    return;
                case MUL:
                    for (int i = 0; i < n; i++) {
                        out[i] *= k;
                    }
                    return;
                case INTO:
                    for (int i = 0; i < n; i++) {
                        out[i] = k / out[i];
                    }
                    return;
                case MIN:
                    for (int i = 0; i < n; i++) {
                        if (k < out[i]) {
                            out[i] = k;
                        }
                    }
                    return;
                default:
                    for (int i = 0; i < n; i++) {
                        if (k > out[i]) {
                            out[i] = k;
                        }
                    }
            }
        }

        @Override
        public float at(Ctx c, int x, int y, int z) {
            float v = this.in.at(c, x, y, z);
            switch (this.type) {
                case ADD:
                    return v + this.k;
                case FROM:
                    return this.k - v;
                case MUL:
                    return v * this.k;
                case INTO:
                    return this.k / v;
                case MIN:
                    return Math.min(v, this.k);
                default:
                    return Math.max(v, this.k);
            }
        }
    }

    /** Two functions. A single point leaves the second out when the first already decides. */
    static final class Two extends Sampler {
        static final int ADD = 0;
        static final int SUB = 1;
        static final int MUL = 2;
        static final int DIV = 3;
        static final int MIN = 4;
        static final int MAX = 5;
        static final int POW = 6;
        static final int ROUND = 7;

        final int type;
        final Sampler a;
        final Sampler b;
        final float bound;

        Two(int type, Sampler a, Sampler b, float bound) {
            this.type = type;
            this.a = a;
            this.b = b;
            this.bound = bound;
        }

        private static float round(int type, float v, float multiple) {
            return multiple == 0.0F ? v : Unary.whole(type - ROUND, v / multiple) * multiple;
        }

        @Override
        public void fill(Ctx c, float[] out, Volume v) {
            this.a.fill(c, out, v);
            int n = v.size;
            float[] r = c.take(n);
            this.b.fill(c, r, v);
            switch (this.type) {
                case ADD:
                    for (int i = 0; i < n; i++) {
                        out[i] += r[i];
                    }
                    break;
                case SUB:
                    for (int i = 0; i < n; i++) {
                        out[i] -= r[i];
                    }
                    break;
                case MUL:
                    for (int i = 0; i < n; i++) {
                        out[i] *= r[i];
                    }
                    break;
                case DIV:
                    for (int i = 0; i < n; i++) {
                        out[i] /= r[i];
                    }
                    break;
                case MIN:
                    for (int i = 0; i < n; i++) {
                        if (r[i] < out[i]) {
                            out[i] = r[i];
                        }
                    }
                    break;
                case MAX:
                    for (int i = 0; i < n; i++) {
                        if (r[i] > out[i]) {
                            out[i] = r[i];
                        }
                    }
                    break;
                case POW:
                    for (int i = 0; i < n; i++) {
                        out[i] = (float) Math.pow((double) out[i], (double) r[i]);
                    }
                    break;
                default:
                    for (int i = 0; i < n; i++) {
                        out[i] = round(this.type, out[i], r[i]);
                    }
            }
            c.give(r);
        }

        @Override
        public float at(Ctx c, int x, int y, int z) {
            float v = this.a.at(c, x, y, z);
            switch (this.type) {
                case ADD:
                    return v + this.b.at(c, x, y, z);
                case SUB:
                    return v - this.b.at(c, x, y, z);
                case MUL:
                    return v == 0.0F ? 0.0F : v * this.b.at(c, x, y, z);
                case DIV:
                    return v == 0.0F ? 0.0F : v / this.b.at(c, x, y, z);
                case MIN:
                    return v <= this.bound ? v : Math.min(v, this.b.at(c, x, y, z));
                case MAX:
                    return v >= this.bound ? v : Math.max(v, this.b.at(c, x, y, z));
                case POW:
                    return (float) Math.pow((double) v, (double) this.b.at(c, x, y, z));
                default:
                    return round(this.type, v, this.b.at(c, x, y, z));
            }
        }
    }

    static final class Clamped extends Sampler {
        final Sampler in;
        final float min;
        final float max;

        Clamped(Sampler in, float min, float max) {
            this.in = in;
            this.min = min;
            this.max = max;
        }

        @Override
        public void fill(Ctx c, float[] out, Volume v) {
            this.in.fill(c, out, v);
            for (int i = 0; i < v.size; i++) {
                out[i] = ModernMath.clamp(out[i], this.min, this.max);
            }
        }

        @Override
        public float at(Ctx c, int x, int y, int z) {
            return ModernMath.clamp(this.in.at(c, x, y, z), this.min, this.max);
        }
    }

    /** Between two functions by a third, and exactly one of them at 0 and 1. */
    static final class Between extends Sampler {
        final Sampler alpha;
        final Sampler first;
        final Sampler second;

        Between(Sampler alpha, Sampler first, Sampler second) {
            this.alpha = alpha;
            this.first = first;
            this.second = second;
        }

        @Override
        public void fill(Ctx c, float[] out, Volume v) {
            this.alpha.fill(c, out, v);
            int n = v.size;
            float[] p = c.take(n);
            float[] q = c.take(n);
            this.first.fill(c, p, v);
            this.second.fill(c, q, v);
            for (int i = 0; i < n; i++) {
                float a = out[i];
                out[i] = a == 0.0F ? p[i] : a == 1.0F ? q[i] : ModernMath.lerp(a, p[i], q[i]);
            }
            c.give(p);
            c.give(q);
        }

        @Override
        public float at(Ctx c, int x, int y, int z) {
            float a = this.alpha.at(c, x, y, z);
            if (a == 0.0F) {
                return this.first.at(c, x, y, z);
            }
            if (a == 1.0F) {
                return this.second.at(c, x, y, z);
            }
            return ModernMath.lerp(a, this.first.at(c, x, y, z), this.second.at(c, x, y, z));
        }
    }

    static final class Chosen extends Sampler {
        final Sampler in;
        final float[] at;
        final boolean range;
        final Sampler[] from;

        Chosen(Sampler in, float[] at, boolean range, Sampler[] from) {
            this.in = in;
            this.at = at;
            this.range = range;
            this.from = from;
        }

        private int pick(float v) {
            if (this.range) {
                return v >= this.at[0] && v < this.at[1] ? 0 : 1;
            }
            for (int i = 0; i < this.at.length; i++) {
                if (v < this.at[i]) {
                    return i;
                }
            }
            return this.from.length - 1;
        }

        @Override
        public void fill(Ctx c, float[] out, Volume v) {
            int n = v.size;
            float[] by = c.take(n);
            this.in.fill(c, by, v);
            int first = this.pick(by[0]);
            this.from[first].fill(c, out, v);
            float[][] sides = null;
            for (int i = 1; i < n; i++) {
                int which = this.pick(by[i]);
                if (which != first) {
                    if (sides == null) {
                        sides = new float[this.from.length][];
                    }
                    if (sides[which] == null) {
                        sides[which] = c.take(n);
                        this.from[which].fill(c, sides[which], v);
                    }
                    out[i] = sides[which][i];
                }
            }
            if (sides != null) {
                for (float[] side : sides) {
                    if (side != null) {
                        c.give(side);
                    }
                }
            }
            c.give(by);
        }

        @Override
        public float at(Ctx c, int x, int y, int z) {
            return this.from[this.pick(this.in.at(c, x, y, z))].at(c, x, y, z);
        }
    }

    /** The values at one place along an axis, or along x and z both, used all along it. */
    static final class Sliced extends Sampler {
        final Sampler in;
        final int axes;
        final int x;
        final int other;

        /** @param other the place along y or z */
        Sliced(Sampler in, int axes, int x, int other) {
            this.in = in;
            this.axes = axes;
            this.x = x;
            this.other = other;
        }

        @Override
        public void fill(Ctx c, float[] out, Volume v) {
            boolean sx = (this.axes & Fn.X) != 0;
            boolean sy = (this.axes & Fn.Y) != 0;
            boolean sz = (this.axes & Fn.Z) != 0;
            if ((!sx || v.sizeX == 1 && v.minX == this.x) && (!sy || v.sizeY == 1 && v.minY == this.other)
                    && (!sz || v.sizeZ == 1 && v.minZ == this.other)) {
                this.in.fill(c, out, v);
                return;
            }
            Volume one = new Volume(sx ? 1 : v.sizeX, sy ? 1 : v.sizeY, sz ? 1 : v.sizeZ, sx ? this.x : v.minX, sy ? this.other : v.minY,
                    sz ? this.other : v.minZ, v.stepX, v.stepY, v.stepZ);
            if (sx) {
                this.in.fill(c, out, one);
                for (int i = one.size; i < v.size; i += one.size) {
                    System.arraycopy(out, 0, out, i, one.size);
                }
                return;
            }
            float[] from = c.take(one.size);
            this.in.fill(c, from, one);
            if (sy) {
                for (int i = 0; i < one.size; i++) {
                    Arrays.fill(out, i * v.sizeY, (i + 1) * v.sizeY, from[i]);
                }
            } else {
                int to = 0;
                for (int ix = 0; ix < v.sizeX; ix++) {
                    for (int iz = 0; iz < v.sizeZ; iz++) {
                        System.arraycopy(from, ix * v.sizeY, out, to, v.sizeY);
                        to += v.sizeY;
                    }
                }
            }
            c.give(from);
        }

        @Override
        public float at(Ctx c, int x, int y, int z) {
            return this.in.at(c, (this.axes & Fn.X) != 0 ? this.x : x, (this.axes & Fn.Y) != 0 ? this.other : y,
                    (this.axes & Fn.Z) != 0 ? this.other : z);
        }
    }

    /** Goes down from a place in steps until a function is above 0. Only ever asked about flat volumes. */
    static final class TopSurface extends Sampler {
        final Sampler density;
        final Sampler upper;
        final int lower;
        final int cell;

        TopSurface(Sampler density, Sampler upper, int lower, int cell) {
            this.density = density;
            this.upper = upper;
            this.lower = lower;
            this.cell = cell;
        }

        @Override
        public void fill(Ctx c, float[] out, Volume v) {
            this.upper.fill(c, out, v);
            int i = 0;
            for (int ix = 0; ix < v.sizeX; ix++) {
                for (int iz = 0; iz < v.sizeZ; iz++) {
                    out[i] = this.from(c, v.x(ix), v.z(iz), out[i]);
                    i++;
                }
            }
        }

        @Override
        public float at(Ctx c, int x, int y, int z) {
            return this.from(c, x, z, this.upper.at(c, x, y, z));
        }

        private float from(Ctx c, int x, int z, float most) {
            int top = ModernMath.floor(most / (float) this.cell) * this.cell;
            if (top > this.lower) {
                for (int y = top; y >= this.lower; y -= this.cell) {
                    if (this.density.at(c, x, y, z) > 0.0F) {
                        return (float) y;
                    }
                }
            }
            return (float) this.lower;
        }
    }

    static final class Moved extends Sampler {
        final Sampler in;
        final int x;
        final int y;
        final int z;

        Moved(Sampler in, int x, int y, int z) {
            this.in = in;
            this.x = x;
            this.y = y;
            this.z = z;
        }

        @Override
        public void fill(Ctx c, float[] out, Volume v) {
            this.in.fill(c, out, new Volume(v.sizeX, v.sizeY, v.sizeZ, v.minX + this.x, v.minY + this.y, v.minZ + this.z,
                    v.stepX, v.stepY, v.stepZ));
        }

        @Override
        public float at(Ctx c, int x, int y, int z) {
            return this.in.at(c, x + this.x, y + this.y, z + this.z);
        }
    }

    /** A function asked for at a place moved by three others. */
    static final class Warped extends Sampler {
        final Sampler in;
        final Sampler dx;
        /** Null when the function does not vary with height: it is then asked for at y 0. */
        final Sampler dy;
        final Sampler dz;

        Warped(Sampler in, Sampler dx, Sampler dy, Sampler dz) {
            this.in = in;
            this.dx = dx;
            this.dy = dy;
            this.dz = dz;
        }

        private static boolean tooLarge(Volume v, int[] lo, int[] hi) {
            long x = (long) hi[0] - (long) lo[0] + 1L;
            long y = (long) hi[1] - (long) lo[1] + 1L;
            long z = (long) hi[2] - (long) lo[2] + 1L;
            long n;
            try {
                n = Math.multiplyExact(Math.multiplyExact(x, y), z);
            } catch (ArithmeticException e) {
                return true;
            }
            return n > 2147483647L || n > (long) v.size * 16L;
        }

        @Override
        public void fill(Ctx c, float[] out, Volume v) {
            int[] to = new int[v.size * 3];
            int[] lo = {Integer.MAX_VALUE, Integer.MAX_VALUE, Integer.MAX_VALUE};
            int[] hi = {Integer.MIN_VALUE, Integer.MIN_VALUE, Integer.MIN_VALUE};
            for (int axis = 0; axis < 3; axis++) {
                Sampler by = axis == 0 ? this.dx : axis == 1 ? this.dy : this.dz;
                if (by == null) {
                    lo[axis] = 0;
                    hi[axis] = 0;
                    continue;
                }
                by.fill(c, out, v);
                int i = 0;
                for (int ix = 0; ix < v.sizeX; ix++) {
                    for (int iz = 0; iz < v.sizeZ; iz++) {
                        for (int iy = 0; iy < v.sizeY; iy++) {
                            int p = (axis == 0 ? v.x(ix) : axis == 1 ? v.y(iy) : v.z(iz)) + (int) out[i];
                            lo[axis] = Math.min(lo[axis], p);
                            hi[axis] = Math.max(hi[axis], p);
                            to[i * 3 + axis] = p;
                            i++;
                        }
                    }
                }
            }
            if (tooLarge(v, lo, hi)) {
                for (int i = 0; i < v.size; i++) {
                    out[i] = this.in.at(c, to[i * 3], to[i * 3 + 1], to[i * 3 + 2]);
                }
                return;
            }
            Volume around = new Volume(hi[0] - lo[0] + 1, hi[1] - lo[1] + 1, hi[2] - lo[2] + 1, lo[0], lo[1], lo[2]);
            float[] from = c.take(around.size);
            this.in.fill(c, from, around);
            for (int i = 0; i < v.size; i++) {
                out[i] = from[around.index(to[i * 3] - lo[0], to[i * 3 + 1] - lo[1], to[i * 3 + 2] - lo[2])];
            }
            c.give(from);
        }

        @Override
        public float at(Ctx c, int x, int y, int z) {
            int mx = x + (int) this.dx.at(c, x, y, z);
            int my = this.dy == null ? 0 : y + (int) this.dy.at(c, x, y, z);
            return this.in.at(c, mx, my, z + (int) this.dz.at(c, x, y, z));
        }
    }
}
