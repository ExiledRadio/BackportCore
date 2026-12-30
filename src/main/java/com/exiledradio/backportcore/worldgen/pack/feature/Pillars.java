package com.exiledradio.backportcore.worldgen.pack.feature;

import com.exiledradio.backportcore.worldgen.pack.block.Dir;
import com.exiledradio.backportcore.worldgen.pack.block.Pos;
import com.exiledradio.backportcore.worldgen.pack.block.State;
import com.exiledradio.backportcore.worldgen.pack.gen.Numbers;
import com.exiledradio.backportcore.worldgen.pack.noise.ModernMath;
import com.exiledradio.backportcore.worldgen.pack.noise.Rng;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;

/** A large stone from a cave's floor and one from its ceiling, both bent by the same wind. */
final class Pillars extends Feature {
    private final Speleothems.Rock rock;
    private final int range;
    private final int minRadius;
    private final int maxRadius;
    private final Numbers.Fraction scale;
    private final float ratio;
    private final Numbers.Fraction upperBluntness;
    private final Numbers.Fraction lowerBluntness;
    private final Numbers.Fraction wind;
    private final int windRadius;
    private final float windBluntness;

    Pillars(JsonObject o, Features f) {
        this.rock = new Speleothems.Rock(o, f);
        this.range = o.has("floor_to_ceiling_search_range") ? o.get("floor_to_ceiling_search_range").getAsInt() : 30;
        int[] radius = span(o.get("column_radius"));
        // Wider ones than 16 were allowed once; today's own files cut them down to that.
        this.maxRadius = Math.min(radius[1], 16);
        this.minRadius = Math.min(radius[0], this.maxRadius);
        this.scale = Numbers.fraction(o.get("height_scale"));
        this.ratio = o.get("max_column_radius_to_cave_height_ratio").getAsFloat();
        this.upperBluntness = Numbers.fraction(o.get("stalactite_bluntness"));
        this.lowerBluntness = Numbers.fraction(o.get("stalagmite_bluntness"));
        this.wind = Numbers.fraction(o.get("wind_speed"));
        this.windRadius = o.get("min_radius_for_wind").getAsInt();
        this.windBluntness = o.get("min_bluntness_for_wind").getAsFloat();
    }

    /** The least and the most a whole number can come to. */
    private static int[] span(JsonElement json) {
        if (json.isJsonPrimitive()) {
            return new int[] {json.getAsInt(), json.getAsInt()};
        }
        JsonObject o = json.getAsJsonObject();
        if (o.has("value")) {
            return span(o.get("value"));
        }
        if (o.has("distribution")) {
            int[] out = {Integer.MAX_VALUE, Integer.MIN_VALUE};
            for (JsonElement e : o.getAsJsonArray("distribution")) {
                int[] one = span(e.getAsJsonObject().get("data"));
                out[0] = Math.min(out[0], one[0]);
                out[1] = Math.max(out[1], one[1]);
            }
            return out;
        }
        if (o.has("min_inclusive")) {
            int[] out = {o.get("min_inclusive").getAsInt(), o.get("max_inclusive").getAsInt()};
            if (o.has("source")) {
                int[] inner = span(o.get("source"));
                out[0] = Math.max(out[0], inner[0]);
                out[1] = Math.min(out[1], inner[1]);
            }
            return out;
        }
        if (o.has("min")) {
            return new int[] {o.get("min").getAsInt(), o.get("max").getAsInt()};
        }
        int base = o.get("base").getAsInt();
        return new int[] {base, base + (o.has("spread") ? o.get("spread").getAsInt() : 0)};
    }

    @Override
    public boolean place(Region r, Rng random, Pos at) {
        if (!Caves.airOrWater(r.get(at))) {
            return false;
        }
        int ceiling = this.edgeOfCave(r, at, 1);
        int floor = this.edgeOfCave(r, at, -1);
        int high = ceiling - floor - 1;
        if (ceiling == Speleothems.NONE || floor == Speleothems.NONE || high < 4) {
            return false;
        }
        int most = ModernMath.clamp((int) ((float) high * this.ratio), this.minRadius, this.maxRadius);
        int radius = random.between(this.minRadius, most);
        Stone upper = new Stone(at.at(ceiling - 1), false, radius, (double) this.upperBluntness.pick(random), (double) this.scale.pick(random));
        Stone lower = new Stone(at.at(floor + 1), true, radius, (double) this.lowerBluntness.pick(random), (double) this.scale.pick(random));
        boolean bends = radius >= this.windRadius && upper.bluntness >= (double) this.windBluntness && lower.bluntness >= (double) this.windBluntness;
        Wind wind = bends ? new Wind(at.y, this.wind.pick(random), random.nextFloat() * (float) Math.PI, 16 - radius) : new Wind();
        boolean hangs = upper.settle(r, wind);
        boolean stands = lower.settle(r, wind);
        if (hangs) {
            upper.build(r, random, wind);
        }
        if (stands) {
            lower.build(r, random, wind);
        }
        return true;
    }

    private int edgeOfCave(Region r, Pos p, int step) {
        int y = p.y;
        for (int i = 1; i < this.range && Caves.airOrWater(r.get(p.x, y, p.z)); i++) {
            y += step;
        }
        State s = r.get(p.x, y, p.z);
        return this.rock.holds(s) || s.lava ? y : Speleothems.NONE;
    }

    /** Moves blocks aside, the further the more they are above or below where it is still. */
    private static final class Wind {
        private final int still;
        private final double x;
        private final double z;
        private final int most;

        Wind() {
            this(0, 0.0F, 0.0F, 0);
        }

        Wind(int still, float speed, float angle, int most) {
            this.still = still;
            this.x = (double) (ModernMath.cos((double) angle) * speed);
            this.z = (double) (ModernMath.sin((double) angle) * speed);
            this.most = most;
        }

        Pos move(Pos p) {
            if (this.most == 0) {
                return p;
            }
            double dy = (double) (this.still - p.y);
            return p.add(ModernMath.clamp(ModernMath.floor(this.x * dy), -this.most, this.most), 0,
                    ModernMath.clamp(ModernMath.floor(this.z * dy), -this.most, this.most));
        }
    }

    private final class Stone {
        private Pos root;
        private final boolean up;
        private int radius;
        final double bluntness;
        private final double scale;

        Stone(Pos root, boolean up, int radius, double bluntness, double scale) {
            this.root = root;
            this.up = up;
            this.radius = radius;
            this.bluntness = bluntness;
            this.scale = scale;
        }

        /** How high it is so far from its middle. */
        private int height(float out) {
            double at = Math.max((double) out, this.bluntness) / (double) this.radius * 0.384;
            double wide = 0.75 * Math.pow(at, 1.3333333333333333);
            double thin = Math.pow(at, 0.6666666666666666);
            double tip = 0.3333333333333333 * Math.log(at);
            return (int) (Math.max(this.scale * (wide - thin - tip), 0.0) / 0.384 * (double) this.radius);
        }

        /** Moves the root into the rock, and makes it thinner until that works. */
        boolean settle(Region r, Wind wind) {
            while (this.radius > 1) {
                Pos p = this.root;
                int tries = Math.min(10, this.height(0.0F));
                for (int i = 0; i < tries; i++) {
                    if (r.get(p).lava) {
                        return false;
                    }
                    if (this.inRock(r, wind.move(p))) {
                        this.root = p;
                        return true;
                    }
                    p = p.to(this.up ? Dir.DOWN : Dir.UP);
                }
                this.radius /= 2;
            }
            return false;
        }

        private boolean inRock(Region r, Pos p) {
            if (open(r.get(p))) {
                return false;
            }
            float step = 6.0F / (float) this.radius;
            for (float angle = 0.0F; angle < (float) (Math.PI * 2.0); angle += step) {
                int dx = (int) (ModernMath.cos((double) angle) * (float) this.radius);
                int dz = (int) (ModernMath.sin((double) angle) * (float) this.radius);
                if (open(r.get(p.add(dx, 0, dz)))) {
                    return false;
                }
            }
            return true;
        }

        private boolean open(State s) {
            return s.air || s.water || s.lava;
        }

        void build(Region r, Rng random, Wind wind) {
            for (int dx = -this.radius; dx <= this.radius; dx++) {
                for (int dz = -this.radius; dz <= this.radius; dz++) {
                    float out = ModernMath.sqrt((float) (dx * dx + dz * dz));
                    int tall = out > (float) this.radius ? 0 : this.height(out);
                    if (tall > 0) {
                        if ((double) random.nextFloat() < 0.2) {
                            tall = (int) ((float) tall * (random.nextFloat() * (1.0F - 0.8F) + 0.8F));
                        }
                        this.column(r, wind, this.root.add(dx, 0, dz), tall);
                    }
                }
            }
        }

        private void column(Region r, Wind wind, Pos p, int tall) {
            int top = this.up ? r.top(Heightmap.WORLD_SURFACE_WG, p.x, p.z) : Integer.MAX_VALUE;
            boolean outside = false;
            for (int i = 0; i < tall && p.y < top; i++) {
                Pos at = wind.move(p);
                State s = r.get(at);
                if (open(s)) {
                    outside = true;
                    r.set(at, Pillars.this.rock.base);
                } else if (outside && r.in(s, "base_stone_overworld")) {
                    return;
                }
                p = p.to(this.up ? Dir.UP : Dir.DOWN);
            }
        }
    }
}
