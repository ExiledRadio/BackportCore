package com.exiledradio.backportcore.worldgen.pack.density;

import com.exiledradio.backportcore.worldgen.pack.noise.ModernMath;
import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;

import java.util.Arrays;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;

/** Curves through points, each point's height a number or another curve: what the overworld's shape is made of. */
final class Spline extends Ops.Made {

    /** One curve, its coordinate by number; or a plain height. */
    static final class Curve {
        final float value;
        final int coordinate;
        final float[] locations;
        final float[] derivatives;
        final Curve[] values;

        Curve(float value) {
            this(value, -1, null, null, null);
        }

        private Curve(float value, int coordinate, float[] locations, float[] derivatives, Curve[] values) {
            this.value = value;
            this.coordinate = coordinate;
            this.locations = locations;
            this.derivatives = derivatives;
            this.values = values;
        }

        /** Reads a curve, adding each coordinate it names to the list. */
        static Curve read(JsonElement json, Fns fns, List<Fn> coordinates) {
            if (json.isJsonPrimitive()) {
                return new Curve(json.getAsFloat());
            }
            JsonObject o = json.getAsJsonObject();
            Fn by = fns.read(o.get("coordinate"));
            int coordinate = coordinates.indexOf(by);
            if (coordinate < 0) {
                coordinate = coordinates.size();
                coordinates.add(by);
            }
            JsonArray points = o.getAsJsonArray("points");
            int n = points.size();
            if (n == 0) {
                throw new IllegalArgumentException("a spline with no points");
            }
            float[] locations = new float[n];
            float[] derivatives = new float[n];
            Curve[] values = new Curve[n];
            for (int i = 0; i < n; i++) {
                JsonObject p = points.get(i).getAsJsonObject();
                locations[i] = p.get("location").getAsFloat();
                derivatives[i] = p.get("derivative").getAsFloat();
                values[i] = read(p.get("value"), fns, coordinates);
            }
            return new Curve(0.0F, coordinate, locations, derivatives, values);
        }

        private float past(float in, float value, int i) {
            float d = this.derivatives[i];
            return d == 0.0F ? value : value + d * (in - this.locations[i]);
        }

        Range range(Fn[] coordinates) {
            if (this.values == null) {
                return Range.exact(this.value);
            }
            Range in = coordinates[this.coordinate].range();
            if (in.none()) {
                return in;
            }
            int last = this.locations.length - 1;
            float min = Float.POSITIVE_INFINITY;
            float max = Float.NEGATIVE_INFINITY;
            Range[] all = new Range[last + 1];
            for (int i = 0; i <= last; i++) {
                all[i] = this.values[i].range(coordinates);
            }
            if (in.min < this.locations[0]) {
                float a = this.past(in.min, all[0].min, 0);
                float b = this.past(in.min, all[0].max, 0);
                min = Math.min(min, Math.min(a, b));
                max = Math.max(max, Math.max(a, b));
            }
            if (in.max > this.locations[last]) {
                float a = this.past(in.max, all[last].min, last);
                float b = this.past(in.max, all[last].max, last);
                min = Math.min(min, Math.min(a, b));
                max = Math.max(max, Math.max(a, b));
            }
            for (Range r : all) {
                min = Math.min(min, r.min);
                max = Math.max(max, r.max);
            }
            for (int i = 0; i < last; i++) {
                float wide = this.locations[i + 1] - this.locations[i];
                Range a = all[i];
                Range b = all[i + 1];
                float d1 = this.derivatives[i];
                float d2 = this.derivatives[i + 1];
                if (d1 != 0.0F || d2 != 0.0F) {
                    float p1 = d1 * wide;
                    float p2 = d2 * wide;
                    float lowA = p1 - b.max + a.min;
                    float highA = p1 - b.min + a.max;
                    float lowB = -p2 + b.min - a.max;
                    float highB = -p2 + b.max - a.min;
                    min = Math.min(min, Math.min(a.min, b.min) + 0.25F * Math.min(lowA, lowB));
                    max = Math.max(max, Math.max(a.max, b.max) + 0.25F * Math.max(highA, highB));
                }
            }
            return Range.of(min, max);
        }

        float at(In in) {
            if (this.values == null) {
                return this.value;
            }
            float v = in.coordinate(this.coordinate);
            if (Float.isNaN(v)) {
                return Float.NaN;
            }
            int last = this.locations.length - 1;
            if (v <= this.locations[0]) {
                return this.past(v, this.values[0].at(in), 0);
            }
            if (v >= this.locations[last]) {
                return this.past(v, this.values[last].at(in), last);
            }
            int i = 1;
            while (i < last && v >= this.locations[i]) {
                i++;
            }
            float from = this.locations[i - 1];
            float y1 = this.values[i - 1].at(in);
            float y2 = this.values[i].at(in);
            float dx = this.locations[i] - from;
            float dy = y2 - y1;
            float t = (v - from) / dx;
            float a = this.derivatives[i - 1] * dx - dy;
            float b = -this.derivatives[i] * dx + dy;
            return ModernMath.lerp(t, y1, y2) + t * (1.0F - t) * ModernMath.lerp(t, a, b);
        }

        void key(StringBuilder to) {
            if (this.values == null) {
                to.append(Float.floatToIntBits(this.value));
                return;
            }
            to.append('c').append(this.coordinate).append('[');
            for (int i = 0; i < this.values.length; i++) {
                to.append(Float.floatToIntBits(this.locations[i])).append(':').append(Float.floatToIntBits(this.derivatives[i])).append(':');
                this.values[i].key(to);
                to.append(',');
            }
            to.append(']');
        }
    }

    private abstract static class In {
        abstract float coordinate(int i);
    }

    final Curve curve;

    Spline(Curve curve, Fn... coordinates) {
        super(coordinates);
        this.curve = curve;
    }

    @Override
    Fn with(Fn[] of) {
        return new Spline(this.curve, of);
    }

    @Override
    Range findRange() {
        return this.curve.range(this.of);
    }

    @Override
    Sampler compile(Compiler c) {
        if (this.curve.values == null) {
            return new Samplers.Fixed(this.curve.value);
        }
        // Two coordinates that became the same function after the rewriting are worked out once.
        final int[] which = new int[this.of.length];
        Map<Sampler, Integer> seen = new IdentityHashMap<Sampler, Integer>();
        Sampler[] samplers = new Sampler[this.of.length];
        for (int i = 0; i < which.length; i++) {
            Sampler s = c.compile(this.of[i]);
            Integer known = seen.get(s);
            if (known == null) {
                known = seen.size();
                seen.put(s, known);
                samplers[known] = s;
            }
            which[i] = known;
        }
        return new Curved(this.curve, which, Arrays.copyOf(samplers, seen.size()));
    }

    private static final class Curved extends Sampler {
        final Curve curve;
        final int[] which;
        final Sampler[] coordinates;

        Curved(Curve curve, int[] which, Sampler[] coordinates) {
            this.curve = curve;
            this.which = which;
            this.coordinates = coordinates;
        }

        @Override
        public void fill(final Ctx c, float[] out, final Volume v) {
            final float[][] known = new float[this.coordinates.length][];
            final int[] index = new int[1];
            In in = new In() {
                @Override
                float coordinate(int i) {
                    int k = Curved.this.which[i];
                    float[] values = known[k];
                    if (values == null) {
                        values = known[k] = c.take(v.size);
                        Curved.this.coordinates[k].fill(c, values, v);
                    }
                    return values[index[0]];
                }
            };
            for (int i = 0; i < v.size; i++) {
                index[0] = i;
                out[i] = this.curve.at(in);
            }
            for (float[] values : known) {
                if (values != null) {
                    c.give(values);
                }
            }
        }

        @Override
        public float at(final Ctx c, final int x, final int y, final int z) {
            final float[] known = new float[this.coordinates.length];
            Arrays.fill(known, Float.NaN);
            return this.curve.at(new In() {
                @Override
                float coordinate(int i) {
                    int k = Curved.this.which[i];
                    float value = known[k];
                    if (Float.isNaN(value)) {
                        value = known[k] = Curved.this.coordinates[k].at(c, x, y, z);
                    }
                    return value;
                }
            });
        }
    }
}
