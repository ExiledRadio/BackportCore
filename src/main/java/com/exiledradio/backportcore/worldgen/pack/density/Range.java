package com.exiledradio.backportcore.worldgen.pack.density;

/**
 * The least and most a density function can answer. Not only a hint: it decides which side of a {@code min} or
 * {@code max} is worked out at all, so it has to come out as today's does. {@link #NONE} is "not a number".
 */
public final class Range {
    public static final Range NONE = new Range(Float.NaN, Float.NaN);
    public static final Range ALL = new Range(Float.NEGATIVE_INFINITY, Float.POSITIVE_INFINITY);

    public final float min;
    public final float max;

    interface Map {
        float at(float v);
    }

    private Range(float min, float max) {
        this.min = min;
        this.max = max;
    }

    public static Range of(float min, float max) {
        if (max < min || Float.isNaN(min) || Float.isNaN(max)) {
            throw new IllegalArgumentException("no range from " + min + " to " + max);
        }
        return new Range(min, max);
    }

    public static Range symmetric(float r) {
        return of(-r, r);
    }

    public static Range exact(float v) {
        return of(v, v);
    }

    public boolean none() {
        return Float.isNaN(this.min);
    }

    private boolean has(float v) {
        return v >= this.min && v <= this.max;
    }

    public static Range around(Range... all) {
        float min = Float.POSITIVE_INFINITY;
        float max = Float.NEGATIVE_INFINITY;
        for (Range r : all) {
            if (!r.none()) {
                min = Math.min(r.min, min);
                max = Math.max(r.max, max);
            }
        }
        return max < min ? NONE : of(min, max);
    }

    public static Range around(float a, float b) {
        if (Float.isNaN(a)) {
            return Float.isNaN(b) ? NONE : exact(b);
        }
        return Float.isNaN(b) ? exact(a) : of(Math.min(a, b), Math.max(a, b));
    }

    private static Range around(Range a, float b) {
        return Float.isNaN(b) ? a : a.none() ? exact(b) : of(Math.min(a.min, b), Math.max(a.max, b));
    }

    static Range add(Range a, Range b) {
        float min = a.min + b.min;
        float max = a.max + b.max;
        return Float.isNaN(min) || Float.isNaN(max) ? NONE : of(min, max);
    }

    static Range sub(Range a, Range b) {
        float min = a.min - b.max;
        float max = a.max - b.min;
        return Float.isNaN(min) || Float.isNaN(max) ? NONE : of(min, max);
    }

    static Range mul(Range a, Range b) {
        if (a.none() || b.none()) {
            return NONE;
        }
        float p = times(a.min, b.min);
        float q = times(a.min, b.max);
        float r = times(a.max, b.min);
        float s = times(a.max, b.max);
        return of(Math.min(Math.min(p, q), Math.min(r, s)), Math.max(Math.max(p, q), Math.max(r, s)));
    }

    private static float times(float a, float b) {
        return a != 0.0F && b != 0.0F ? a * b : 0.0F;
    }

    static Range reciprocal(Range a) {
        if (a.none() || a.min == 0.0F && a.max == 0.0F) {
            return NONE;
        }
        if (!a.has(0.0F)) {
            return of(1.0F / a.max, 1.0F / a.min);
        }
        if (a.max == 0.0F) {
            return of(Float.NEGATIVE_INFINITY, 1.0F / a.min);
        }
        return a.min == 0.0F ? of(1.0F / a.max, Float.POSITIVE_INFINITY) : ALL;
    }

    static Range div(Range a, Range b) {
        return mul(a, reciprocal(b));
    }

    static Range min(Range a, Range b) {
        return a.none() || b.none() ? NONE : of(Math.min(a.min, b.min), Math.min(a.max, b.max));
    }

    static Range max(Range a, Range b) {
        return a.none() || b.none() ? NONE : of(Math.max(a.min, b.min), Math.max(a.max, b.max));
    }

    static Range clamp(Range a, float min, float max) {
        if (a.none()) {
            return NONE;
        }
        if (a.min >= max) {
            return exact(max);
        }
        return a.max <= min ? exact(min) : of(Math.max(a.min, min), Math.min(a.max, max));
    }

    static Range abs(Range a) {
        if (a.none()) {
            return NONE;
        }
        float p = Math.abs(a.min);
        float q = Math.abs(a.max);
        return of(a.has(0.0F) ? 0.0F : Math.min(p, q), Math.max(p, q));
    }

    static Range square(Range a) {
        if (a.none()) {
            return NONE;
        }
        float p = a.min * a.min;
        float q = a.max * a.max;
        return of(a.has(0.0F) ? 0.0F : Math.min(p, q), Math.max(p, q));
    }

    static Range map(Range a, Map f) {
        if (a.none()) {
            return NONE;
        }
        float p = f.at(a.min);
        float q = f.at(a.max);
        return of(Math.min(p, q), Math.max(p, q));
    }

    static Range log(Range a) {
        return a.none() || a.max < 0.0F ? NONE : map(max(a, exact(0.0F)), v -> (float) Math.log((double) v));
    }

    static Range sign(Range a) {
        if (a.none()) {
            return NONE;
        }
        if (a.min == a.max) {
            return exact(Math.signum(a.min));
        }
        if (a.has(0.0F)) {
            return of(a.min == 0.0F ? 0.0F : -1.0F, a.max == 0.0F ? 0.0F : 1.0F);
        }
        return exact(a.min > 0.0F ? 1.0F : -1.0F);
    }

    static Range lerp(Range alpha, Range a, Range b) {
        return alpha.none() || a.none() || b.none() ? NONE
                : around(lerp(alpha, a.min, b.min), lerp(alpha, a.max, b.min), lerp(alpha, a.min, b.max), lerp(alpha, a.max, b.max));
    }

    private static boolean finite(float v) {
        return !Float.isNaN(v) && !Float.isInfinite(v);
    }

    private static Range lerp(Range alpha, float a, float b) {
        if (finite(a) && finite(b)) {
            return around(a + times(alpha.min, b - a), a + times(alpha.max, b - a));
        }
        if (a == b) {
            return exact(a);
        }
        float p = endless(alpha.min, a, b);
        float q = endless(alpha.max, a, b);
        return Float.isNaN(p) || Float.isNaN(q) ? NONE : around(p, q);
    }

    private static float endless(float alpha, float a, float b) {
        float p = times(1.0F - alpha, a);
        float q = times(alpha, b);
        if (!Float.isInfinite(p) || !Float.isInfinite(q)) {
            return p + q;
        }
        if (alpha <= 0.0F) {
            return b > a ? Float.NEGATIVE_INFINITY : Float.POSITIVE_INFINITY;
        }
        if (alpha >= 1.0F) {
            return b > a ? Float.POSITIVE_INFINITY : Float.NEGATIVE_INFINITY;
        }
        return Float.NaN;
    }

    static Range pow(Range base, Range exponent) {
        if (base.none() || exponent.none()) {
            return NONE;
        }
        if (base.min == base.max) {
            return pow(base.min, exponent);
        }
        Range out = around(pow(base.min, exponent), pow(base.max, exponent));
        if (base.has(0.0F)) {
            if (base.max > 0.0F) {
                out = around(out, pow(0.0F, exponent));
            }
            if (base.min < 0.0F) {
                out = around(out, pow(-0.0F, exponent));
            }
        }
        return out;
    }

    private static float pow(float a, float b) {
        return (float) Math.pow((double) a, (double) b);
    }

    private static Range pow(float base, Range e) {
        if (Float.isNaN(base)) {
            return NONE;
        }
        if (e.min == e.max) {
            float v = pow(base, e.min);
            return Float.isNaN(v) ? NONE : exact(v);
        }
        if (base == 0.0F) {
            Range zero = !e.has(0.0F) ? exact(e.max < 0.0F ? Float.POSITIVE_INFINITY : 0.0F)
                    : e.max == 0.0F ? of(1.0F, Float.POSITIVE_INFINITY) : e.min == 0.0F ? of(0.0F, 1.0F) : of(0.0F, Float.POSITIVE_INFINITY);
            return mul(zero, exact(Math.copySign(1.0F, base)));
        }
        if (base == 1.0F) {
            return exact(1.0F);
        }
        if (base > 0.0F) {
            if (finite(e.min) && finite(e.max)) {
                return around(pow(base, e.min), pow(base, e.max));
            }
            if (Float.isInfinite(e.min) && Float.isInfinite(e.max)) {
                return of(0.0F, Float.POSITIVE_INFINITY);
            }
            float v = pow(base, Float.isInfinite(e.min) ? e.max : e.min);
            return base < 1.0F == Float.isInfinite(e.min) ? of(v, Float.POSITIVE_INFINITY) : of(0.0F, v);
        }
        float lo = (float) Math.ceil((double) e.min);
        float hi = (float) Math.floor((double) e.max);
        if (hi < lo) {
            return NONE;
        }
        float atLo = pow(base, lo);
        float atHi = pow(base, hi);
        Range out = around(atLo, atHi);
        if (Float.isInfinite(lo)) {
            out = around(out, -atLo);
        } else if (lo + 1.0F < hi) {
            out = around(out, pow(base, lo + 1.0F));
        }
        if (Float.isInfinite(hi)) {
            out = around(out, -atHi);
        } else if (hi - 1.0F > lo) {
            out = around(out, pow(base, hi - 1.0F));
        }
        return out;
    }

    @Override
    public String toString() {
        return "[" + this.min + "; " + this.max + "]";
    }
}
