package com.exiledradio.backportcore.worldgen.pack.feature;

import com.exiledradio.backportcore.worldgen.pack.block.BlockSet;
import com.exiledradio.backportcore.worldgen.pack.block.Dir;
import com.exiledradio.backportcore.worldgen.pack.block.Pos;
import com.exiledradio.backportcore.worldgen.pack.block.State;
import com.exiledradio.backportcore.worldgen.pack.gen.Numbers;
import com.exiledradio.backportcore.worldgen.pack.noise.Rng;
import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;

import java.util.ArrayList;
import java.util.List;

/** Features that place other features, and the plain ones: one block, a disk, a column, a pile, a spring. */
final class Basics {
    private static final String CACTUS = "minecraft:cactus";

    private Basics() {
    }

    static Feature read(String type, JsonObject o, Features f) {
        Feature out = others(type, o, f);
        if (out != null) {
            return out;
        }
        if (type.equals("simple_block")) {
            return block(Chooser.read(o.get("to_place"), f), o.has("schedule_tick") && o.get("schedule_tick").getAsBoolean());
        }
        if (type.equals("disk")) {
            return disk(o, f);
        }
        if (type.equals("block_column")) {
            return column(o, f);
        }
        if (type.equals("block_pile")) {
            return pile(Chooser.read(o.get("state_provider"), f));
        }
        if (type.equals("spring_feature")) {
            return spring(o, f);
        }
        if (type.equals("random_neighbor_spread")) {
            return spread(o, f);
        }
        if (type.equals("projected_random_patchy_square")) {
            return square(o, f);
        }
        if (type.equals("fill_layer")) {
            final int up = o.get("height").getAsInt();
            final State state = State.read(o.get("state"));
            return new Feature() {
                @Override
                public boolean place(Region r, Rng random, Pos at) {
                    for (int x = at.x; x < at.x + 16; x++) {
                        for (int z = at.z; z < at.z + 16; z++) {
                            if (r.empty(x, r.minY + up, z)) {
                                r.set(x, r.minY + up, z, state);
                            }
                        }
                    }
                    return true;
                }
            };
        }
        return null;
    }

    private static Feature others(String type, JsonObject o, Features f) {
        if (type.equals("no_op")) {
            return new Feature() {
                @Override
                public boolean place(Region r, Rng random, Pos at) {
                    return true;
                }
            };
        }
        if (type.equals("random_selector")) {
            final List<Placed> list = new ArrayList<Placed>();
            final List<Float> chances = new ArrayList<Float>();
            for (JsonElement e : o.getAsJsonArray("features")) {
                list.add(f.placed(e.getAsJsonObject().get("feature")));
                chances.add(e.getAsJsonObject().get("chance").getAsFloat());
            }
            final Placed rest = f.placed(o.get("default"));
            return new Feature() {
                @Override
                public boolean place(Region r, Rng random, Pos at) {
                    for (int i = 0; i < list.size(); i++) {
                        if (random.nextFloat() < chances.get(i)) {
                            return list.get(i).place(r, random, at);
                        }
                    }
                    return rest.place(r, random, at);
                }
            };
        }
        if (type.equals("simple_random_selector")) {
            final List<Placed> list = f.placedList(o.get("features"));
            return new Feature() {
                @Override
                public boolean place(Region r, Rng random, Pos at) {
                    return Chooser.pick(list, random).place(r, random, at);
                }
            };
        }
        if (type.equals("random_boolean_selector")) {
            final Placed yes = f.placed(o.get("feature_true"));
            final Placed no = f.placed(o.get("feature_false"));
            return new Feature() {
                @Override
                public boolean place(Region r, Rng random, Pos at) {
                    return (random.nextBoolean() ? yes : no).place(r, random, at);
                }
            };
        }
        if (type.equals("weighted_random_selector")) {
            final Weights<Placed> list = new Weights<Placed>();
            for (JsonElement e : o.getAsJsonArray("features")) {
                list.add(f.placed(e.getAsJsonObject().get("data")), e.getAsJsonObject());
            }
            return new Feature() {
                @Override
                public boolean place(Region r, Rng random, Pos at) {
                    Placed p = list.pick(random);
                    return p != null && p.place(r, random, at);
                }
            };
        }
        if (type.equals("sequence") || type.equals("overlay")) {
            final boolean stops = type.equals("sequence");
            final List<Placed> list = f.placedList(o.get("features"));
            return new Feature() {
                @Override
                public boolean place(Region r, Rng random, Pos at) {
                    boolean any = false;
                    for (Placed p : list) {
                        boolean placed = p.place(r, random, at);
                        if (stops && !placed) {
                            return false;
                        }
                        any |= placed;
                    }
                    return stops || any;
                }
            };
        }
        return null;
    }

    private static Feature block(final Chooser chooser, final boolean tick) {
        return new Feature() {
            @Override
            public boolean place(Region r, Rng random, Pos at) {
                State s = chooser.find(r, random, at);
                if (s == null || !Survival.can(r, s, at) || s.is(CACTUS) && r.grown(Region.CACTUS, at)) {
                    return false;
                }
                if (Plants.isTall(s)) {
                    State up = r.get(at.up());
                    if (!up.air && (!up.replaceable() || !up.fluid.equals(s.fluid) || up.fluidAmount != s.fluidAmount || up.source() != s.source())) {
                        return false;
                    }
                    Plants.tall(r, s, at);
                } else if (Plants.isCarpet(s)) {
                    Plants.carpet(r, at, r.own);
                } else {
                    r.set(at, s);
                }
                if (tick) {
                    r.flow(at);
                }
                return true;
            }
        };
    }

    private static Feature disk(JsonObject o, Features f) {
        final Chooser chooser = Chooser.read(o.get("state_provider"), f);
        final Test target = Test.read(o.get("target"), f);
        final Numbers.Whole radius = Numbers.whole(o.get("radius"));
        final int half = o.get("half_height").getAsInt();
        return new Feature() {
            @Override
            public boolean place(Region r, Rng random, Pos at) {
                boolean any = false;
                int n = radius.pick(random);
                for (int dz = -n; dz <= n; dz++) {
                    for (int dx = -n; dx <= n; dx++) {
                        if (dx * dx + dz * dz <= n * n) {
                            any |= this.column(r, random, at.add(dx, 0, dz));
                        }
                    }
                }
                return any;
            }

            private boolean column(Region r, Rng random, Pos at) {
                boolean any = false;
                boolean above = false;
                for (int y = at.y + half; y > at.y - half - 1; y--) {
                    Pos p = at.at(y);
                    if (target.test(r, p)) {
                        State s = chooser.find(r, random, p);
                        if (s != null) {
                            r.set(p, s);
                            if (!above) {
                                r.markAbove(p);
                            }
                            any = true;
                            above = true;
                        }
                    } else {
                        above = false;
                    }
                }
                return any;
            }
        };
    }

    private static Feature column(JsonObject o, Features f) {
        JsonArray list = o.getAsJsonArray("layers");
        final int n = list.size();
        final Numbers.Whole[] heights = new Numbers.Whole[n];
        final Chooser[] choosers = new Chooser[n];
        for (int i = 0; i < n; i++) {
            heights[i] = Numbers.whole(list.get(i).getAsJsonObject().get("height"));
            choosers[i] = Chooser.read(list.get(i).getAsJsonObject().get("provider"), f);
        }
        final int dir = Dir.of(o.get("direction").getAsString());
        final Test allowed = Test.read(o.get("allowed_placement"), f);
        final boolean tip = o.get("prioritize_tip").getAsBoolean();
        return new Feature() {
            @Override
            public boolean place(Region r, Rng random, Pos at) {
                int[] tall = new int[n];
                int total = 0;
                for (int i = 0; i < n; i++) {
                    tall[i] = heights[i].pick(random);
                    total += tall[i];
                }
                if (total == 0) {
                    return false;
                }
                for (int i = 0; i < total; i++) {
                    if (!allowed.test(r, at.to(dir, i + 1))) {
                        this.cut(tall, total - i);
                        break;
                    }
                }
                Pos p = at;
                for (int i = 0; i < n; i++) {
                    for (int j = 0; j < tall[i]; j++) {
                        State s = choosers[i].get(r, random, p);
                        if (p == at && s.is(CACTUS) && r.grown(Region.CACTUS, at)) {
                            return false;
                        }
                        r.set(p, s);
                        p = p.to(dir);
                    }
                }
                return true;
            }

            /** Takes blocks away, from the far end unless the tip is to be kept. */
            private void cut(int[] tall, int blocks) {
                for (int i = 0; i < n && blocks > 0; i++) {
                    int layer = tip ? i : n - 1 - i;
                    int less = Math.min(tall[layer], blocks);
                    blocks -= less;
                    tall[layer] -= less;
                }
            }
        };
    }

    private static Feature pile(final Chooser chooser) {
        return new Feature() {
            @Override
            public boolean place(Region r, Rng random, Pos at) {
                if (at.y < r.minY + 5) {
                    return false;
                }
                int rx = 2 + random.nextInt(2);
                int rz = 2 + random.nextInt(2);
                for (int dz = -rz; dz <= rz; dz++) {
                    for (int dy = 0; dy <= 1; dy++) {
                        for (int dx = -rx; dx <= rx; dx++) {
                            if ((float) (dx * dx + dz * dz) <= random.nextFloat() * 10.0F - random.nextFloat() * 6.0F || (double) random.nextFloat() < 0.031) {
                                this.block(r, random, at.add(dx, dy, dz));
                            }
                        }
                    }
                }
                return true;
            }

            private void block(Region r, Rng random, Pos p) {
                if (!r.empty(p)) {
                    return;
                }
                State below = r.get(p.down());
                if (below.is("minecraft:dirt_path") ? random.nextBoolean() : below.sturdy(Dir.UP)) {
                    r.set(p, chooser.get(r, random, p));
                }
            }
        };
    }

    private static Feature spring(JsonObject o, Features f) {
        JsonObject state = o.getAsJsonObject("state");
        JsonElement name = state.has("id") ? state.get("id") : state.get("Name");
        final State fluid = State.of(name.getAsString().replace("flowing_", ""));
        final boolean onBlock = !o.has("requires_block_below") || o.get("requires_block_below").getAsBoolean();
        final int rocks = o.has("rock_count") ? o.get("rock_count").getAsInt() : 4;
        final int holes = o.has("hole_count") ? o.get("hole_count").getAsInt() : 1;
        final BlockSet valid = new BlockSet(f.blocks.list(o.get("valid_blocks")));
        return new Feature() {
            @Override
            public boolean place(Region r, Rng random, Pos at) {
                State here = r.get(at);
                if (!valid.has(r.get(at.up())) || onBlock && !valid.has(r.get(at.down())) || !here.air && !valid.has(here)) {
                    return false;
                }
                int rock = 0;
                int hole = 0;
                for (int dir = 0; dir < 6; dir++) {
                    if (dir != Dir.UP) {
                        State side = r.get(at.to(dir));
                        rock += valid.has(side) ? 1 : 0;
                        hole += side.air ? 1 : 0;
                    }
                }
                if (rock != rocks || hole != holes) {
                    return false;
                }
                r.set(at, fluid);
                r.flow(at);
                return true;
            }
        };
    }

    private static Feature spread(JsonObject o, Features f) {
        final Chooser chooser = Chooser.read(o.get("block"), f);
        final BlockSet accepted = new BlockSet(f.blocks.list(o.get("accepted_neighbors")));
        final Test replace = Test.read(o.get("can_replace"), f);
        final Numbers.Whole attempts = Numbers.whole(o.get("attempts"));
        final Numbers.Whole aside = Numbers.whole(o.get("xz_offset"));
        final Numbers.Whole up = Numbers.whole(o.get("y_offset"));
        return new Feature() {
            @Override
            public boolean place(Region r, Rng random, Pos at) {
                r.set(at, chooser.get(r, random, at));
                int n = attempts.pick(random);
                for (int i = 0; i < n; i++) {
                    int dx = aside.pick(random);
                    int dy = up.pick(random);
                    int dz = aside.pick(random);
                    Pos p = at.add(dx, dy, dz);
                    if (replace.test(r, p)) {
                        int near = 0;
                        for (int dir = 0; dir < 6 && near < 2; dir++) {
                            near += accepted.has(r.get(p.to(dir))) ? 1 : 0;
                        }
                        if (near == 1) {
                            r.set(p, chooser.get(r, random, p));
                        }
                    }
                }
                return true;
            }
        };
    }

    private static Feature square(JsonObject o, Features f) {
        final Chooser chooser = Chooser.read(o.get("block"), f);
        final Test through = Test.read(o.get("project_through"), f);
        final Numbers.Whole sizes = Numbers.whole(o.get("size"));
        final int max = o.get("max_projection_height").getAsInt();
        return new Feature() {
            @Override
            public boolean place(Region r, Rng random, Pos at) {
                int size = sizes.pick(random);
                int bound = size * size + 1;
                for (int dx = -size; dx <= size; dx++) {
                    for (int dz = -size; dz <= size; dz++) {
                        if (random.nextInt(bound) >= bound - Math.abs(dx) * Math.abs(dz)) {
                            continue;
                        }
                        Pos p = at.add(dx, 0, dz);
                        int left = max;
                        while (through.test(r, p.down())) {
                            p = p.down();
                            if (--left <= 0) {
                                break;
                            }
                        }
                        State s = chooser.find(r, random, p);
                        if (s != null) {
                            r.set(p, s);
                        }
                    }
                }
                return true;
            }
        };
    }
}
