package com.exiledradio.backportcore.worldgen.pack.host;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;

import javax.annotation.Nullable;
import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * 26.x's timelines: how a dimension's attributes change with the time of its clock. A track's keyframes give an
 * argument for each moment, and its modifier joins that to the value the dimension and the biome give.
 *
 * <p>26.4's own {@code minecraft:day} isn't here: this game's day does the same. A type that names it unchanged keeps
 * this game's day, and its other timelines go on top; one that doesn't has no other day than its tracks'.
 */
public final class Timeline {
    /** What one attribute does: keyframes in order, each a moment and its argument. */
    public static final class Track {
        final String modifier;
        final long period;
        final int[] ticks;
        final float[][] values;
        private final JsonElement[] plain;
        private final Ease ease;

        Track(JsonObject json, long period) {
            this.period = period;
            this.modifier = json.has("modifier") ? json.get("modifier").getAsString() : "override";
            this.ease = Ease.read(json.get("ease"));
            JsonArray frames = json.getAsJsonArray("keyframes");
            this.ticks = new int[frames.size()];
            this.values = new float[frames.size()][];
            this.plain = new JsonElement[frames.size()];
            for (int i = 0; i < this.ticks.length; i++) {
                JsonObject f = frames.get(i).getAsJsonObject();
                this.ticks[i] = f.get("ticks").getAsInt();
                this.plain[i] = f.get("value");
                this.values[i] = Attributes.argument(this.plain[i], this.modifier);
            }
        }

        /** The argument at this time, numbers and colors run into each other. */
        @Nullable
        float[] sample(double time) {
            int i = this.from(time);
            float[] a = this.values[this.index(i)];
            float[] b = this.values[this.index(i + 1)];
            float at = this.between(i, time);
            if (a == null || b == null || a == b || at == 0.0F) {
                return a;
            }
            float[] out = new float[a.length];
            for (int k = 0; k < out.length; k++) {
                out[k] = a[k] + at * (b[k] - a[k]);
            }
            return out;
        }

        /** What can't be in between stays the last keyframe's, until the ease says the next is reached. */
        JsonElement step(double time) {
            int i = this.from(time);
            return this.plain[this.index(this.between(i, time) >= 1.0F ? i + 1 : i)];
        }

        /** The keyframe before the first is the last, where time goes round. */
        private int index(int i) {
            int n = this.ticks.length;
            return i < 0 ? this.period > 0 ? n - 1 : 0 : i < n ? i : this.period > 0 ? 0 : n - 1;
        }

        /** How far it is from the keyframe {@code i} to the next. */
        private float between(int i, double time) {
            int from = this.index(i);
            int to = this.index(i + 1);
            if (from == to) {
                return 0.0F;
            }
            double start = i < 0 ? this.ticks[from] - this.period : this.ticks[from];
            double end = i + 1 < this.ticks.length ? this.ticks[to] : this.ticks[to] + this.period;
            double t = this.in(time);
            return t <= start ? 0.0F : this.ease.apply((float) ((t - start) / (end - start)));
        }

        private double in(double time) {
            double t = this.period > 0 ? time % this.period : time;
            return t < 0.0D && this.period > 0 ? t + this.period : t;
        }

        /** The last keyframe at or before this time; -1 where none is. */
        private int from(double time) {
            double t = this.in(time);
            int i = this.ticks.length - 1;
            while (i >= 0 && this.ticks[i] > t) {
                i--;
            }
            return i;
        }
    }

    /** {@code EasingType}. */
    static final class Ease {
        private final String name;
        private final float[] bezier;

        private Ease(String name, @Nullable float[] bezier) {
            this.name = name;
            this.bezier = bezier;
        }

        static Ease read(@Nullable JsonElement e) {
            if (e != null && e.isJsonObject() && e.getAsJsonObject().has("cubic_bezier")) {
                JsonArray a = e.getAsJsonObject().getAsJsonArray("cubic_bezier");
                return new Ease("", new float[] {a.get(0).getAsFloat(), a.get(1).getAsFloat(), a.get(2).getAsFloat(), a.get(3).getAsFloat()});
            }
            String s = e != null && e.isJsonPrimitive() ? e.getAsString() : "linear";
            return new Ease(s.substring(s.indexOf(':') + 1), null);
        }

        float apply(float x) {
            if (this.bezier != null) {
                double lo = 0.0D;
                double hi = 1.0D;
                for (int i = 0; i < 40; i++) {
                    double m = (lo + hi) / 2.0D;
                    if (curve(this.bezier[0], this.bezier[2], m) < x) {
                        lo = m;
                    } else {
                        hi = m;
                    }
                }
                return (float) curve(this.bezier[1], this.bezier[3], (lo + hi) / 2.0D);
            }
            if (this.name.equals("constant")) {
                return 0.0F;
            }
            if (this.name.startsWith("in_out_")) {
                String kind = this.name.substring(7);
                if (kind.equals("back")) {
                    // Its overshoot is larger than in_back's.
                    double c = 1.70158D * 1.525D;
                    double a = x < 0.5F ? 2.0D * x : 2.0D * x - 2.0D;
                    return (float) (x < 0.5F ? a * a * ((c + 1.0D) * a - c) / 2.0D : (a * a * ((c + 1.0D) * a + c) + 2.0D) / 2.0D);
                }
                if (kind.equals("elastic")) {
                    if (x == 0.0F || x == 1.0F) {
                        return x;
                    }
                    double s = Math.sin((20.0D * x - 11.125D) * Math.PI * 2.0D / 4.5D);
                    return (float) (x < 0.5F ? -(Math.pow(2.0D, 20.0D * x - 10.0D) * s) / 2.0D : Math.pow(2.0D, -20.0D * x + 10.0D) * s / 2.0D + 1.0D);
                }
                return (float) (x < 0.5F ? in(kind, 2.0D * x) / 2.0D : 1.0D - in(kind, 2.0D - 2.0D * x) / 2.0D);
            }
            if (this.name.startsWith("in_")) {
                return (float) in(this.name.substring(3), x);
            }
            return this.name.startsWith("out_") ? (float) (1.0D - in(this.name.substring(4), 1.0D - x)) : x;
        }

        private static double curve(double a, double b, double t) {
            return ((1.0D + 3.0D * a - 3.0D * b) * t + 3.0D * b - 6.0D * a) * t * t + 3.0D * a * t;
        }

        private static double in(String kind, double x) {
            switch (kind) {
                case "sine":
                    return 1.0D - Math.cos(x * Math.PI / 2.0D);
                case "quad":
                    return x * x;
                case "cubic":
                    return x * x * x;
                case "quart":
                    return x * x * x * x;
                case "quint":
                    return x * x * x * x * x;
                case "expo":
                    return x <= 0.0D ? 0.0D : Math.pow(2.0D, 10.0D * x - 10.0D);
                case "circ":
                    return 1.0D - Math.sqrt(Math.max(0.0D, 1.0D - x * x));
                case "back":
                    return 2.70158D * x * x * x - 1.70158D * x * x;
                case "elastic":
                    return x <= 0.0D ? 0.0D : x >= 1.0D ? 1.0D : -Math.pow(2.0D, 10.0D * x - 10.0D) * Math.sin((x * 10.0D - 10.75D) * Math.PI * 2.0D / 3.0D);
                case "bounce":
                    return 1.0D - bounce(1.0D - x);
                default:
                    return x;
            }
        }

        private static double bounce(double x) {
            if (x < 1.0D / 2.75D) {
                return 7.5625D * x * x;
            }
            double back = x < 2.0D / 2.75D ? 1.5D : x < 2.5D / 2.75D ? 2.25D : 2.625D;
            double up = x < 2.0D / 2.75D ? 0.75D : x < 2.5D / 2.75D ? 0.9375D : 0.984375D;
            double t = x - back / 2.75D;
            return 7.5625D * t * t + up;
        }
    }

    private final Map<String, List<Track>> tracks = new LinkedHashMap<String, List<Track>>();
    /** This game's own day is among them. */
    private boolean day;

    Timeline(@Nullable JsonElement list) {
        if (list == null || !list.isJsonArray()) {
            return;
        }
        for (JsonElement e : list.getAsJsonArray()) {
            if (e.isJsonPrimitive()) {
                this.day |= e.getAsString().equals("minecraft:day");
                continue;
            }
            JsonObject o = e.getAsJsonObject();
            long period = o.has("period_ticks") ? o.get("period_ticks").getAsLong() : 0L;
            if (!o.has("tracks")) {
                continue;
            }
            for (Map.Entry<String, JsonElement> t : o.getAsJsonObject("tracks").entrySet()) {
                String name = t.getKey().startsWith("minecraft:") ? t.getKey().substring(10) : t.getKey();
                if (t.getValue().getAsJsonObject().getAsJsonArray("keyframes").size() == 0) {
                    continue;
                }
                List<Track> all = this.tracks.get(name);
                if (all == null) {
                    this.tracks.put(name, all = new ArrayList<Track>());
                }
                all.add(new Track(t.getValue().getAsJsonObject(), period));
            }
        }
    }

    boolean day() {
        return this.day;
    }

    public boolean has(String attribute) {
        return this.tracks.containsKey(attribute);
    }

    private List<Track> of(String attribute) {
        List<Track> all = this.tracks.get(attribute);
        return all == null ? Collections.<Track>emptyList() : all;
    }

    /** A number or a color ({@link Attributes#rgba}) as it is at this time. */
    public float[] at(String attribute, float[] base, double time) {
        float[] out = base;
        for (Track t : this.of(attribute)) {
            float[] argument = t.sample(time);
            if (argument != null) {
                out = Attributes.join(t.modifier, out, argument);
            }
        }
        return out;
    }

    public float at(String attribute, float base, double time) {
        return this.has(attribute) ? this.at(attribute, new float[] {base}, time)[0] : base;
    }

    public boolean at(String attribute, boolean base, double time) {
        boolean out = base;
        for (Track t : this.of(attribute)) {
            JsonElement e = t.step(time);
            if (e.isJsonPrimitive()) {
                out = Attributes.join(t.modifier, out, e.getAsBoolean());
            }
        }
        return out;
    }

    /** What isn't a number, a color or a yes: the last value given; null where no track says. */
    @Nullable
    public JsonElement at(String attribute, double time) {
        JsonElement out = null;
        for (Track t : this.of(attribute)) {
            out = t.step(time);
        }
        return out;
    }
}
