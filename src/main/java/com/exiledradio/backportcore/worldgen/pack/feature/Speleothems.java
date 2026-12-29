package com.exiledradio.backportcore.worldgen.pack.feature;

import com.exiledradio.backportcore.worldgen.pack.block.BlockSet;
import com.exiledradio.backportcore.worldgen.pack.block.Dir;
import com.exiledradio.backportcore.worldgen.pack.block.Pos;
import com.exiledradio.backportcore.worldgen.pack.block.State;
import com.exiledradio.backportcore.worldgen.pack.gen.Numbers;
import com.exiledradio.backportcore.worldgen.pack.noise.ModernMath;
import com.exiledradio.backportcore.worldgen.pack.noise.Rng;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;

/**
 * Pointed stones of caves: one alone, or a cluster of them; {@link Pillars} are the large ones. Up to 26.1 they were all
 * of dripstone and named after it.
 */
final class Speleothems {
    /** No floor, or no ceiling. */
    static final int NONE = Integer.MIN_VALUE;

    private Speleothems() {
    }

    static Feature read(String type, JsonObject o, Features f) {
        if (type.equals("speleothem") || type.equals("pointed_dripstone")) {
            return new Single(o, f);
        }
        if (type.equals("speleothem_cluster") || type.equals("dripstone_cluster")) {
            return new Cluster(o, f);
        }
        return type.equals("large_speleothem") || type.equals("large_dripstone") ? new Pillars(o, f) : null;
    }

    /** A field by today's name or the one it had for dripstone; null when neither is there. */
    private static JsonElement field(JsonObject o, String now, String before) {
        return o.has(now) ? o.get(now) : o.get(before);
    }

    private static float chance(JsonElement json, float own) {
        return json == null ? own : json.getAsFloat();
    }

    /** What a stone is made of and what it may turn into that. */
    static final class Rock {
        final State base;
        private final State tip;
        private final BlockSet replaceable;

        Rock(JsonObject o, Features f) {
            this.base = State.of(o.has("base_block") ? State.read(o.get("base_block")).block : "minecraft:dripstone_block");
            this.tip = State.of(o.has("pointed_block") ? State.read(o.get("pointed_block")).block : "minecraft:pointed_dripstone");
            this.replaceable = o.has("replaceable_blocks") ? Caves.blocks(o.get("replaceable_blocks"), f) : f.blocks.blocks("dripstone_replaceable_blocks");
        }

        boolean holds(State s) {
            return s.block.equals(this.base.block) || this.replaceable.has(s);
        }

        private boolean turn(Region r, Pos p) {
            if (!this.replaceable.has(r.get(p))) {
                return false;
            }
            r.set(p, this.base);
            return true;
        }

        /** Turns up to some blocks one after another. */
        private void turn(Region r, Pos p, int dir, int most) {
            for (int i = 0; i < most && this.turn(r, p); i++) {
                p = p.to(dir);
            }
        }

        /**
         * Grows a pointed stone.
         *
         * @param meets whether its tip touches another's
         * @param attached whether its first block is marked as the one that holds on
         */
        private void grow(Region r, Pos p, int dir, int tall, boolean meets, boolean attached) {
            if (!this.holds(r.get(p.to(Dir.back(dir))))) {
                return;
            }
            State s = this.tip.with("vertical_direction", Dir.name(dir));
            for (int left = tall; left > 0; left--) {
                String part = left == 1 ? meets ? "tip_merge" : "tip" : left == 2 ? "frustum" : left == tall ? "base" : "middle";
                State here = s.with("thickness", part).with("waterlogged", String.valueOf(r.get(p).isWater()));
                r.set(p, attached && left == tall ? here.with("attached", "true") : here);
                p = p.to(dir);
            }
        }
    }

    /** One short pointed stone with some of its rock around the root. */
    private static final class Single extends Feature {
        private final Rock rock;
        private final float taller;
        private final float spread;
        private final float spread2;
        private final float spread3;

        Single(JsonObject o, Features f) {
            this.rock = new Rock(o, f);
            this.taller = chance(field(o, "chance_of_taller_generation", "chance_of_taller_dripstone"), 0.2F);
            this.spread = chance(o.get("chance_of_directional_spread"), 0.7F);
            this.spread2 = chance(o.get("chance_of_spread_radius2"), 0.5F);
            this.spread3 = chance(o.get("chance_of_spread_radius3"), 0.5F);
        }

        @Override
        public boolean place(Region r, Rng random, Pos at) {
            boolean above = this.rock.holds(r.get(at.up()));
            boolean below = this.rock.holds(r.get(at.down()));
            if (!above && !below) {
                return false;
            }
            int tip = above && (!below || random.nextBoolean()) ? Dir.DOWN : Dir.UP;
            this.root(r, random, at.to(Dir.back(tip)));
            boolean tall = random.nextFloat() < this.taller && Caves.airOrWater(r.get(at.to(tip)));
            this.rock.grow(r, at, tip, tall ? 2 : 1, false, false);
            return true;
        }

        private void root(Region r, Rng random, Pos p) {
            this.rock.turn(r, p);
            for (int dir : Dir.AROUND) {
                if (random.nextFloat() > this.spread) {
                    continue;
                }
                Pos next = p.to(dir);
                this.rock.turn(r, next);
                if (random.nextFloat() > this.spread2) {
                    continue;
                }
                next = next.to(Dir.random(random));
                this.rock.turn(r, next);
                if (random.nextFloat() > this.spread3) {
                    continue;
                }
                this.rock.turn(r, next.to(Dir.random(random)));
            }
        }
    }

    /** Pointed stones on the floor and the ceiling of a cave, less of them outwards, with small pools between. */
    private static final class Cluster extends Feature {
        private final Rock rock;
        private final int range;
        private final Numbers.Whole height;
        private final Numbers.Whole radius;
        private final int difference;
        private final float deviation;
        private final Numbers.Whole layer;
        private final Numbers.Fraction density;
        private final Numbers.Fraction wetness;
        private final float edgeChance;
        private final float edge;
        private final double center;
        private final boolean onFloor;
        private final boolean onCeiling;
        private final boolean attached;
        private final boolean inWater;

        Cluster(JsonObject o, Features f) {
            this.rock = new Rock(o, f);
            this.range = o.get("floor_to_ceiling_search_range").getAsInt();
            this.height = Numbers.whole(o.get("height"));
            this.radius = Numbers.whole(o.get("radius"));
            this.difference = o.get("max_stalagmite_stalactite_height_diff").getAsInt();
            this.deviation = (float) o.get("height_deviation").getAsInt();
            this.layer = Numbers.whole(field(o, "speleothem_block_layer_thickness", "dripstone_block_layer_thickness"));
            this.density = Numbers.fraction(o.get("density"));
            this.wetness = Numbers.fraction(o.get("wetness"));
            this.edgeChance = field(o, "chance_of_speleothem_at_max_distance_from_center", "chance_of_dripstone_column_at_max_distance_from_center")
                    .getAsFloat();
            this.edge = (float) field(o, "max_distance_from_edge_affecting_chance_of_speleothem",
                    "max_distance_from_edge_affecting_chance_of_dripstone_column").getAsInt();
            this.center = (double) o.get("max_distance_from_center_affecting_height_bias").getAsInt();
            JsonObject options = o.has("placement_options") ? o.getAsJsonObject("placement_options") : null;
            String mode = options == null ? "" : options.get("placement_mode").getAsString();
            this.onFloor = !mode.equals("ceiling_only");
            this.onCeiling = !mode.equals("floor_only");
            this.attached = options != null && options.get("base_block_transformer").getAsString().equals("set_attached");
            this.inWater = options == null || options.get("allow_water_placement").getAsBoolean();
        }

        private boolean free(State s) {
            return s.air || this.inWater && s.water;
        }

        @Override
        public boolean place(Region r, Rng random, Pos at) {
            if (!Caves.airOrWater(r.get(at))) {
                return false;
            }
            int tall = this.height.pick(random);
            float wet = this.wetness.pick(random);
            float dense = this.density.pick(random);
            int rx = this.radius.pick(random);
            int rz = this.radius.pick(random);
            for (int dx = -rx; dx <= rx; dx++) {
                for (int dz = -rz; dz <= rz; dz++) {
                    int in = Math.min(rx - Math.abs(dx), rz - Math.abs(dz));
                    double chance = (double) ModernMath.clampedMap((float) in, 0.0F, this.edge, this.edgeChance, 1.0F);
                    this.column(r, random, at.add(dx, 0, dz), Math.abs(dx) + Math.abs(dz), wet, chance, tall, dense);
                }
            }
            return true;
        }

        private int edgeOfCave(Region r, Pos p, int dir) {
            int y = p.y;
            for (int i = 1; i < this.range && this.free(r.get(p.x, y, p.z)); i++) {
                y += Dir.y(dir);
            }
            return Caves.airOrWater(r.get(p.x, y, p.z)) ? NONE : y;
        }

        private void column(Region r, Rng random, Pos p, int out, float wet, double chance, int tall, float dense) {
            if (!this.free(r.get(p))) {
                return;
            }
            int ceiling = this.edgeOfCave(r, p, Dir.UP);
            int floor = this.edgeOfCave(r, p, Dir.DOWN);
            boolean both = this.onFloor && this.onCeiling;
            // With one end only, stones are no longer than the cave is high.
            int most = !both && ceiling != NONE && floor != NONE ? Math.min(tall, ceiling - floor - 1) : tall;
            ceiling = this.onCeiling ? ceiling : NONE;
            floor = this.onFloor ? floor : NONE;
            if (ceiling == NONE && floor == NONE) {
                return;
            }
            if (random.nextFloat() < wet && floor != NONE && this.canPool(r, p.at(floor))) {
                r.set(p.at(floor), State.WATER);
                floor--;
            }
            int down = 0;
            if (random.nextDouble() < chance && ceiling != NONE && !r.get(p.at(ceiling)).lava) {
                this.rock.turn(r, p.at(ceiling), Dir.UP, this.layer.pick(random));
                down = this.length(random, out, dense, both && floor != NONE ? Math.min(tall, ceiling - floor) : most);
            }
            int up = 0;
            if (random.nextDouble() < chance && floor != NONE && !r.get(p.at(floor)).lava) {
                this.rock.turn(r, p.at(floor), Dir.DOWN, this.layer.pick(random));
                up = ceiling != NONE ? Math.max(0, down + random.between(-this.difference, this.difference)) : this.length(random, out, dense, most);
            }
            if (ceiling != NONE && floor != NONE && ceiling - down <= floor + up) {
                int low = Math.max(ceiling - down, floor + 1);
                int high = Math.min(floor + up, ceiling - 1);
                int bottom = random.between(low, high + 1);
                down = ceiling - bottom;
                up = bottom - 1 - floor;
            }
            down = ceiling == NONE ? down : this.room(r, p.at(ceiling - 1), Dir.DOWN, down);
            up = floor == NONE ? up : this.room(r, p.at(floor + 1), Dir.UP, up);
            boolean meets = random.nextBoolean() && down > 0 && up > 0 && ceiling != NONE && floor != NONE && down + up == ceiling - floor - 1;
            if (ceiling != NONE) {
                this.rock.grow(r, p.at(ceiling - 1), Dir.DOWN, down, meets, this.attached);
            }
            if (floor != NONE) {
                this.rock.grow(r, p.at(floor + 1), Dir.UP, up, meets, this.attached);
            }
        }

        /** How much of a length is free. */
        private int room(Region r, Pos p, int dir, int most) {
            int n = 0;
            while (n < most && this.free(r.get(p.to(dir, n)))) {
                n++;
            }
            return n;
        }

        private int length(Rng random, int out, float dense, int most) {
            if (random.nextFloat() > dense) {
                return 0;
            }
            float mean = (float) ModernMath.clampedMap((double) out, 0.0, this.center, (double) most / 2.0, 0.0);
            return (int) ModernMath.clamp(mean + (float) random.nextGaussian() * this.deviation, 0.0F, (float) most);
        }

        private boolean canPool(Region r, Pos p) {
            State s = r.get(p);
            if (s.water || s.block.equals(this.rock.base.block) || s.block.equals(this.rock.tip.block) || r.fluidIn(r.get(p.up()), "minecraft:water")) {
                return false;
            }
            for (int dir : Dir.AROUND) {
                if (!keepsWater(r, p.to(dir))) {
                    return false;
                }
            }
            return keepsWater(r, p.down());
        }

        private static boolean keepsWater(Region r, Pos p) {
            State s = r.get(p);
            return r.in(s, "base_stone_overworld") || r.fluidIn(s, "minecraft:water");
        }
    }
}
