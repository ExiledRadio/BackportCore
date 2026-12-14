package com.exiledradio.backportcore.worldgen.pack.density;

import com.exiledradio.backportcore.worldgen.pack.density.Samplers.One;
import com.exiledradio.backportcore.worldgen.pack.density.Samplers.Two;

/** The functions made of other functions. */
final class Ops {

    private Ops() {
    }

    static final class Const extends Fn {
        final float value;

        Const(float value) {
            this.value = value;
        }

        @Override
        Range findRange() {
            return Float.isNaN(this.value) ? Range.NONE : Range.exact(this.value);
        }

        @Override
        int findAxes() {
            return 0;
        }

        @Override
        float constant() {
            return this.value;
        }

        @Override
        Sampler compile(Compiler c) {
            return new Samplers.Fixed(this.value);
        }
    }

    /** A function named by its id. */
    static final class Ref extends Fn {
        final String id;
        private final Fns from;

        Ref(String id, Fns from) {
            this.id = id;
            this.from = from;
        }

        Fn target() {
            return this.from.named(this.id);
        }

        @Override
        Range findRange() {
            return this.target().range();
        }

        @Override
        int findAxes() {
            return this.target().axes();
        }

        @Override
        Sampler compile(Compiler c) {
            return c.compile(this.target());
        }
    }

    /** A function made of a fixed list of others. */
    abstract static class Made extends Fn {
        final Fn[] of;

        Made(Fn... of) {
            this.of = of;
        }

        abstract Fn with(Fn[] of);

        @Override
        int findAxes() {
            int axes = 0;
            for (Fn f : this.of) {
                axes |= f.axes();
            }
            return axes;
        }

        @Override
        final Fn rewriteInside(Rule rule) {
            boolean same = true;
            Fn[] to = new Fn[this.of.length];
            for (int i = 0; i < to.length; i++) {
                to[i] = rule.rewrite(this.of[i]);
                same &= to[i] == this.of[i];
            }
            return same ? this : this.with(to);
        }
    }

    static final class Cache extends Made {
        Cache(Fn in) {
            super(in);
        }

        @Override
        Fn with(Fn[] of) {
            return new Cache(of[0]);
        }

        @Override
        Range findRange() {
            return this.of[0].range();
        }

        @Override
        Sampler compile(Compiler c) {
            throw new IllegalStateException("a cache that was not prepared");
        }
    }

    /** One value from one. */
    static final class Unary extends Made {
        static final String[] NAMES = {"abs", "square", "cube", "sqrt", "half_negative", "quarter_negative", "reciprocal", "negate", "squeeze", "log", "sign"};
        final int type;

        Unary(int type, Fn in) {
            super(in);
            this.type = type;
        }

        @Override
        Fn with(Fn[] of) {
            return new Unary(this.type, of[0]);
        }

        @Override
        Range findRange() {
            Range r = this.of[0].range();
            final int t = this.type;
            switch (t) {
                case 0:
                    return Range.abs(r);
                case 1:
                    return Range.square(r);
                case 3:
                    return Range.pow(r, Range.exact(0.5F));
                case 6:
                    return Range.reciprocal(r);
                case 7:
                    return Range.sub(Range.exact(0.0F), r);
                case 9:
                    return Range.log(r);
                case 10:
                    return Range.sign(r);
                default:
                    return Range.map(r, v -> Samplers.Unary.one(t, v));
            }
        }

        @Override
        Sampler compile(Compiler c) {
            return new Samplers.Unary(this.type, c.compile(this.of[0]));
        }
    }

    /** Rounds the first to multiples of the second. */
    static final class Round extends Made {
        static final String[] NAMES = {"floor", "round", "ceil", "truncate"};
        final int type;

        Round(int type, Fn in, Fn multiple) {
            super(in, multiple);
            this.type = type;
        }

        @Override
        Fn with(Fn[] of) {
            return new Round(this.type, of[0], of[1]);
        }

        @Override
        Range findRange() {
            Range m = this.of[1].range();
            final int t = this.type;
            return Range.mul(Range.map(Range.div(this.of[0].range(), m), v -> Samplers.Unary.whole(t, v)), m);
        }

        @Override
        Sampler compile(Compiler c) {
            Sampler in = c.compile(this.of[0]);
            return this.of[1].constant() == 1.0F ? new Samplers.Unary(Samplers.Unary.ROUND + this.type, in)
                    : new Two(Two.ROUND + this.type, in, c.compile(this.of[1]), 0.0F);
        }
    }

    static final class Binary extends Made {
        static final String[] NAMES = {"add", "sub", "mul", "div", "min", "max"};
        final int type;

        Binary(int type, Fn left, Fn right) {
            super(left, right);
            this.type = type;
        }

        @Override
        Fn with(Fn[] of) {
            return new Binary(this.type, of[0], of[1]);
        }

        @Override
        Range findRange() {
            Range a = this.of[0].range();
            Range b = this.of[1].range();
            switch (this.type) {
                case 0:
                    return Range.add(a, b);
                case 1:
                    return Range.sub(a, b);
                case 2:
                    return Range.mul(a, b);
                case 3:
                    return Range.div(a, b);
                case 4:
                    return Range.min(a, b);
                default:
                    return Range.max(a, b);
            }
        }

        @Override
        Sampler compile(Compiler c) {
            Fn left = this.of[0];
            Fn right = this.of[1];
            Sampler a = c.compile(left);
            Sampler b = c.compile(right);
            boolean leftFixed = left.isConstant();
            boolean fixed = leftFixed || right.isConstant();
            float k = leftFixed ? left.constant() : right.constant();
            Sampler other = leftFixed ? b : a;
            Range ra = left.range();
            Range rb = right.range();
            switch (this.type) {
                case 0:
                    return fixed ? new One(One.ADD, other, k) : new Two(Two.ADD, a, b, 0.0F);
                case 1:
                    return leftFixed ? new One(One.FROM, other, k) : fixed ? new One(One.ADD, other, -k) : new Two(Two.SUB, a, b, 0.0F);
                case 2:
                    return fixed ? new One(One.MUL, other, k) : new Two(Two.MUL, a, b, 0.0F);
                case 3:
                    return leftFixed ? new One(One.INTO, other, k) : fixed ? new One(One.MUL, other, 1.0F / k) : new Two(Two.DIV, a, b, 0.0F);
                case 4:
                    if (ra.max < rb.min) {
                        return a;
                    }
                    if (rb.max < ra.min) {
                        return b;
                    }
                    return fixed ? new One(One.MIN, other, k) : new Two(Two.MIN, a, b, rb.min);
                default:
                    if (ra.min > rb.max) {
                        return a;
                    }
                    if (rb.min > ra.max) {
                        return b;
                    }
                    return fixed ? new One(One.MAX, other, k) : new Two(Two.MAX, a, b, rb.max);
            }
        }
    }

    static final class Pow extends Made {
        Pow(Fn base, Fn exponent) {
            super(base, exponent);
        }

        @Override
        Fn with(Fn[] of) {
            return new Pow(of[0], of[1]);
        }

        @Override
        Range findRange() {
            return Range.pow(this.of[0].range(), this.of[1].range());
        }

        @Override
        Sampler compile(Compiler c) {
            Sampler base = c.compile(this.of[0]);
            if (this.of[0].isConstant() || !this.of[1].isConstant()) {
                return new Two(Two.POW, base, c.compile(this.of[1]), 0.0F);
            }
            float e = this.of[1].constant();
            float size = Math.abs(e);
            Sampler s;
            if (size == 0.5F) {
                s = new Samplers.Unary(3, base);
            } else if (size == 1.0F) {
                s = base;
            } else if (size == 2.0F) {
                s = new Samplers.Unary(1, base);
            } else if (size == 3.0F) {
                s = new Samplers.Unary(2, base);
            } else {
                return new Two(Two.POW, base, new Samplers.Fixed(e), 0.0F);
            }
            return e >= 0.0F ? s : new Samplers.Unary(6, s);
        }
    }

    static final class Clamp extends Made {
        final float min;
        final float max;

        Clamp(Fn in, float min, float max) {
            super(in);
            this.min = min;
            this.max = max;
        }

        @Override
        Fn with(Fn[] of) {
            return new Clamp(of[0], this.min, this.max);
        }

        @Override
        Range findRange() {
            return Range.clamp(this.of[0].range(), this.min, this.max);
        }

        @Override
        Sampler compile(Compiler c) {
            Range r = this.of[0].range();
            Sampler s = c.compile(this.of[0]);
            if (this.min <= r.min && this.max >= r.max) {
                return s;
            }
            if (this.max >= r.max) {
                return new One(One.MAX, s, this.min);
            }
            return this.min <= r.min ? new One(One.MIN, s, this.max) : new Samplers.Clamped(s, this.min, this.max);
        }
    }

    static final class Lerp extends Made {
        Lerp(Fn alpha, Fn first, Fn second) {
            super(alpha, first, second);
        }

        @Override
        Fn with(Fn[] of) {
            return new Lerp(of[0], of[1], of[2]);
        }

        @Override
        Range findRange() {
            return Range.lerp(this.of[0].range(), this.of[1].range(), this.of[2].range());
        }

        @Override
        Sampler compile(Compiler c) {
            return new Samplers.Between(c.compile(this.of[0]), c.compile(this.of[1]), c.compile(this.of[2]));
        }
    }

    /** One of several functions by where the first one's value falls: {@code range_choice} and {@code interval_select}. */
    static final class Choice extends Made {
        /** Thresholds, or the low and high end of a {@code range_choice}'s range. */
        final float[] at;
        final boolean range;

        Choice(float[] at, boolean range, Fn... inThenChoices) {
            super(inThenChoices);
            this.at = at;
            this.range = range;
        }

        @Override
        Fn with(Fn[] of) {
            return new Choice(this.at, this.range, of);
        }

        @Override
        Range findRange() {
            Range[] all = new Range[this.of.length - 1];
            for (int i = 0; i < all.length; i++) {
                all[i] = this.of[i + 1].range();
            }
            return Range.around(all);
        }

        @Override
        Sampler compile(Compiler c) {
            Sampler[] to = new Sampler[this.of.length - 1];
            for (int i = 0; i < to.length; i++) {
                to[i] = c.compile(this.of[i + 1]);
            }
            return new Samplers.Chosen(c.compile(this.of[0]), this.at, this.range, to);
        }
    }

    /** The values at one place along an axis, used all along it. */
    static final class Slice extends Made {
        final int axis;
        final int at;

        Slice(int axis, int at, Fn in) {
            super(in);
            this.axis = axis;
            this.at = at;
        }

        @Override
        Fn with(Fn[] of) {
            return new Slice(this.axis, this.at, of[0]);
        }

        @Override
        Range findRange() {
            return this.of[0].range();
        }

        @Override
        int findAxes() {
            return this.of[0].axes() & ~this.axis;
        }

        @Override
        Sampler compile(Compiler c) {
            if (this.of[0] instanceof Slice) {
                Slice inner = (Slice) this.of[0];
                if (this.axis != inner.axis && (this.axis | inner.axis) == (X | Z)) {
                    return new Samplers.Sliced(c.compile(inner.of[0]), X | Z, this.axis == X ? this.at : inner.at,
                            this.axis == X ? inner.at : this.at);
                }
            }
            return new Samplers.Sliced(c.compile(this.of[0]), this.axis, this.at, this.at);
        }
    }

    /** The highest place, going down in steps, where a function is above 0. */
    static final class TopSurface extends Made {
        final int lower;
        final int cell;

        TopSurface(Fn density, Fn upper, int lower, int cell) {
            super(density, upper);
            this.lower = lower;
            this.cell = cell;
        }

        @Override
        Fn with(Fn[] of) {
            return new TopSurface(of[0], of[1], this.lower, this.cell);
        }

        @Override
        Range findRange() {
            return Range.of((float) this.lower, Math.max((float) this.lower, this.of[1].range().max));
        }

        @Override
        int findAxes() {
            return super.findAxes() & ~Y;
        }

        @Override
        Sampler compile(Compiler c) {
            return new Samplers.Sliced(new Samplers.TopSurface(c.compile(this.of[0]), c.compile(this.of[1]), this.lower, this.cell), Y, 0, 0);
        }
    }

    /** A function asked for at a place moved by three others. */
    static final class Warp extends Made {
        Warp(Fn in, Fn dx, Fn dy, Fn dz) {
            super(in, dx, dy, dz);
        }

        @Override
        Fn with(Fn[] of) {
            return new Warp(of[0], of[1], of[2], of[3]);
        }

        @Override
        Range findRange() {
            return this.of[0].range();
        }

        @Override
        Sampler compile(Compiler c) {
            Sampler in = c.compile(this.of[0]);
            if (this.of[1].isConstant() && this.of[2].isConstant() && this.of[3].isConstant()) {
                return new Samplers.Moved(in, (int) this.of[1].constant(), (int) this.of[2].constant(), (int) this.of[3].constant());
            }
            boolean flat = (this.of[0].axes() & Y) == 0;
            return new Samplers.Warped(in, c.compile(this.of[1]), flat ? null : c.compile(this.of[2]), c.compile(this.of[3]));
        }
    }
}
