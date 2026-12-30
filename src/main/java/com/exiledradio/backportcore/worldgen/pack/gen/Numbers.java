package com.exiledradio.backportcore.worldgen.pack.gen;

import com.exiledradio.backportcore.util.ResourceIds;
import com.exiledradio.backportcore.worldgen.pack.density.Anchor;
import com.exiledradio.backportcore.worldgen.pack.density.Fns;
import com.exiledradio.backportcore.worldgen.pack.noise.ModernMath;
import com.exiledradio.backportcore.worldgen.pack.noise.Rng;
import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;

import java.util.ArrayList;
import java.util.List;

/**
 * Numbers a pack leaves to chance: whole ones, fractions and heights. Each draws from the random source exactly as
 * today's game does, and the forms of 1.16 on ({@code {"type", "value": {...}}}, {@code {"base", "spread"}}) are read too.
 */
public final class Numbers {

    /** Where heights are counted from. */
    public static final class Heights {
        public final int minY;
        public final int height;
        public final int seaLevel;

        public Heights(int minY, int height, int seaLevel) {
            this.minY = minY;
            this.height = height;
            this.seaLevel = seaLevel;
        }

        public int maxY() {
            return this.minY + this.height - 1;
        }

        public int y(Anchor anchor) {
            return anchor.y(this.minY, this.height, this.seaLevel);
        }
    }

    public abstract static class Whole {
        public abstract int pick(Rng r);
    }

    public abstract static class Fraction {
        public abstract float pick(Rng r);
    }

    public abstract static class Height {
        public abstract int pick(Rng r, Heights h);
    }

    private static final class Weighted<T> {
        final List<T> values = new ArrayList<T>();
        final List<Integer> weights = new ArrayList<Integer>();
        int total;

        T pick(Rng r) {
            int at = r.nextInt(this.total);
            for (int i = 0; i < this.values.size(); i++) {
                at -= this.weights.get(i);
                if (at < 0) {
                    return this.values.get(i);
                }
            }
            throw new IllegalStateException();
        }

        void add(T value, JsonObject entry) {
            int weight = entry.has("weight") ? entry.get("weight").getAsInt() : 1;
            this.values.add(value);
            this.weights.add(weight);
            this.total += weight;
        }
    }

    private Numbers() {
    }

    private static String type(JsonObject o) {
        String id = ResourceIds.full(o.get("type").getAsString());
        return id.substring(id.indexOf(':') + 1);
    }

    /** The fields of {@code o}, which 1.17 to 20.4 kept one level down. */
    private static JsonObject fields(JsonObject o) {
        JsonElement inner = o.get("value");
        return inner != null && inner.isJsonObject() && !o.has("min_inclusive") && !o.has("min") && !o.has("source") ? inner.getAsJsonObject() : o;
    }

    private static int i(JsonObject o, String name) {
        return o.get(name).getAsInt();
    }

    private static float f(JsonObject o, String name) {
        return o.get(name).getAsFloat();
    }

    public static Whole constant(final int v) {
        return new Whole() {
            @Override
            public int pick(Rng r) {
                return v;
            }
        };
    }

    static int betweenSkewed(Rng r, int min, int max) {
        return min >= max ? min : r.nextInt(max - min + 1) + min;
    }

    public static Whole whole(JsonElement json) {
        if (json.isJsonPrimitive()) {
            return constant(json.getAsInt());
        }
        JsonObject top = json.getAsJsonObject();
        if (!top.has("type")) {
            final int base = top.has("base") ? i(top, "base") : 0;
            final int spread = top.has("spread") ? i(top, "spread") : 0;
            return new Whole() {
                @Override
                public int pick(Rng r) {
                    return base + r.nextInt(spread + 1);
                }
            };
        }
        String type = type(top);
        if (type.equals("constant")) {
            return constant(i(top, "value"));
        }
        final JsonObject o = fields(top);
        if (type.equals("weighted_list")) {
            final Weighted<Whole> list = new Weighted<Whole>();
            for (JsonElement e : o.getAsJsonArray("distribution")) {
                list.add(whole(e.getAsJsonObject().get("data")), e.getAsJsonObject());
            }
            return new Whole() {
                @Override
                public int pick(Rng r) {
                    return list.pick(r).pick(r);
                }
            };
        }
        if (type.equals("trapezoid")) {
            final int min = i(o, "min");
            final int max = i(o, "max");
            final int plateau = i(o, "plateau");
            return new Whole() {
                @Override
                public int pick(Rng r) {
                    if (plateau == 0 && max == -min) {
                        return r.nextInt(max + 1) - r.nextInt(max + 1);
                    }
                    int range = max - min;
                    if (plateau == range) {
                        return r.between(min, max);
                    }
                    int start = (range - plateau) / 2;
                    int a = r.between(0, range - start);
                    return min + a + r.between(0, start);
                }
            };
        }
        final int min = i(o, "min_inclusive");
        final int max = i(o, "max_inclusive");
        if (type.equals("uniform")) {
            return new Whole() {
                @Override
                public int pick(Rng r) {
                    return r.between(min, max);
                }
            };
        }
        if (type.equals("biased_to_bottom")) {
            return new Whole() {
                @Override
                public int pick(Rng r) {
                    return min + r.nextInt(r.nextInt(max - min + 1) + 1);
                }
            };
        }
        if (type.equals("very_biased_to_bottom")) {
            return new Whole() {
                @Override
                public int pick(Rng r) {
                    return min + r.nextInt(r.nextInt(r.nextInt(max - min + 1) + 1) + 1);
                }
            };
        }
        if (type.equals("clamped")) {
            final Whole source = whole(o.get("source"));
            return new Whole() {
                @Override
                public int pick(Rng r) {
                    return ModernMath.clamp(source.pick(r), min, max);
                }
            };
        }
        if (type.equals("clamped_normal")) {
            final float mean = f(o, "mean");
            final float deviation = f(o, "deviation");
            return new Whole() {
                @Override
                public int pick(Rng r) {
                    return (int) ModernMath.clamp(mean + (float) r.nextGaussian() * deviation, (float) min, (float) max);
                }
            };
        }
        throw new IllegalArgumentException("no such number: " + json);
    }

    public static Fraction fixed(final float v) {
        return new Fraction() {
            @Override
            public float pick(Rng r) {
                return v;
            }
        };
    }

    public static Fraction fraction(JsonElement json) {
        if (json.isJsonPrimitive()) {
            return fixed(json.getAsFloat());
        }
        JsonObject top = json.getAsJsonObject();
        if (!top.has("type")) {
            final float base = top.has("base") ? f(top, "base") : 0.0F;
            final float spread = top.has("spread") ? f(top, "spread") : 0.0F;
            return new Fraction() {
                @Override
                public float pick(Rng r) {
                    return base + (spread == 0.0F ? 0.0F : r.nextFloat() * spread);
                }
            };
        }
        String type = type(top);
        if (type.equals("constant")) {
            return fixed(f(top, "value"));
        }
        JsonObject o = fields(top);
        if (type.equals("uniform")) {
            final float min = f(o, "min_inclusive");
            final float max = f(o, "max_exclusive");
            return new Fraction() {
                @Override
                public float pick(Rng r) {
                    return r.nextFloat() * (max - min) + min;
                }
            };
        }
        if (type.equals("trapezoid")) {
            final float min = f(o, "min");
            final float max = f(o, "max");
            final float plateau = f(o, "plateau");
            return new Fraction() {
                @Override
                public float pick(Rng r) {
                    float range = max - min;
                    float start = (range - plateau) / 2.0F;
                    float end = range - start;
                    float a = min + r.nextFloat() * end;
                    return a + r.nextFloat() * start;
                }
            };
        }
        if (type.equals("clamped_normal")) {
            final float mean = f(o, "mean");
            final float deviation = f(o, "deviation");
            final float min = f(o, "min");
            final float max = f(o, "max");
            return new Fraction() {
                @Override
                public float pick(Rng r) {
                    return ModernMath.clamp(mean + (float) r.nextGaussian() * deviation, min, max);
                }
            };
        }
        throw new IllegalArgumentException("no such number: " + json);
    }

    public static Height height(JsonElement json) {
        if (json.isJsonPrimitive() || !json.getAsJsonObject().has("type")) {
            final Anchor at = Anchor.read(json);
            return new Height() {
                @Override
                public int pick(Rng r, Heights h) {
                    return h.y(at);
                }
            };
        }
        JsonObject o = json.getAsJsonObject();
        final String type = type(o);
        if (type.equals("constant")) {
            return height(o.get("value"));
        }
        if (type.equals("weighted_list")) {
            final Weighted<Height> list = new Weighted<Height>();
            JsonArray entries = o.getAsJsonArray("distribution");
            for (JsonElement e : entries) {
                list.add(height(e.getAsJsonObject().get("data")), e.getAsJsonObject());
            }
            return new Height() {
                @Override
                public int pick(Rng r, Heights h) {
                    return list.pick(r).pick(r, h);
                }
            };
        }
        final Anchor low = Anchor.read(o.get("min_inclusive"));
        final Anchor high = Anchor.read(o.get("max_inclusive"));
        final int inner = o.has("inner") ? i(o, "inner") : 1;
        final int plateau = o.has("plateau") ? i(o, "plateau") : 0;
        if (!type.equals("uniform") && !type.equals("trapezoid") && !type.equals("biased_to_bottom") && !type.equals("very_biased_to_bottom")) {
            throw new IllegalArgumentException("no such height: " + json);
        }
        return new Height() {
            @Override
            public int pick(Rng r, Heights h) {
                int min = h.y(low);
                int max = h.y(high);
                if (type.equals("uniform")) {
                    return min > max ? min : r.between(min, max);
                }
                if (type.equals("trapezoid")) {
                    int range = max - min;
                    if (range < 0) {
                        return min;
                    }
                    if (plateau >= range) {
                        return r.between(min, max);
                    }
                    int start = (range - plateau) / 2;
                    int a = min + r.between(0, range - start);
                    return a + r.between(0, start);
                }
                if (max - min - inner + 1 <= 0) {
                    return min;
                }
                if (type.equals("biased_to_bottom")) {
                    return r.nextInt(r.nextInt(max - min - inner + 1) + inner) + min;
                }
                int upper = betweenSkewed(r, min + inner, max);
                int biased = betweenSkewed(r, min, upper - 1);
                return betweenSkewed(r, min, biased - 1 + inner);
            }
        };
    }
}
