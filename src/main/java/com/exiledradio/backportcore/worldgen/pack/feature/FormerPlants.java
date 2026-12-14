package com.exiledradio.backportcore.worldgen.pack.feature;

import com.exiledradio.backportcore.worldgen.pack.block.Dir;
import com.exiledradio.backportcore.worldgen.pack.block.Pos;
import com.exiledradio.backportcore.worldgen.pack.block.State;
import com.exiledradio.backportcore.worldgen.pack.gen.Numbers;
import com.exiledradio.backportcore.worldgen.pack.noise.Rng;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;

import java.util.ArrayList;
import java.util.Collections;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

/** The plants of before 26.3 that had a type each: patches and flowers, what grows under water, the vines of the Nether. */
final class FormerPlants {
    private static final State KELP = State.of("minecraft:kelp");
    private static final State KELP_PLANT = State.of("minecraft:kelp_plant");
    private static final State SEAGRASS = State.of("minecraft:seagrass");
    private static final State TALL_SEAGRASS = State.of("minecraft:tall_seagrass");
    private static final State PICKLE = State.of("minecraft:sea_pickle");
    private static final State WART = State.of("minecraft:nether_wart_block");

    private FormerPlants() {
    }

    static Feature read(String type, JsonObject o, Features f) {
        if (type.equals("random_patch") || type.equals("flower") || type.equals("no_bonemeal_flower")) {
            if (!o.has("feature")) {
                return new OldPatch(o, f, !type.equals("random_patch"));
            }
            return patch(f.placed(o.get("feature")), number(o, "tries", 128), number(o, "xz_spread", 7), number(o, "y_spread", 3));
        }
        if (type.equals("growing_plant")) {
            return growing(o, f);
        }
        if (type.equals("kelp")) {
            return kelp();
        }
        if (type.equals("seagrass")) {
            return seagrass((double) o.get("probability").getAsFloat());
        }
        if (type.equals("sea_pickle")) {
            return pickles(Numbers.whole(o.get("count")));
        }
        if (type.equals("nether_forest_vegetation")) {
            return netherPlants(Chooser.read(o.get("state_provider"), f), number(o, "spread_width", 8), number(o, "spread_height", 4));
        }
        if (type.equals("twisting_vines")) {
            return twisting(number(o, "spread_width", 8), number(o, "spread_height", 4), number(o, "max_height", 8));
        }
        return type.equals("weeping_vines") ? weeping() : null;
    }

    private static int number(JsonObject o, String name, int otherwise) {
        return o.has(name) ? o.get(name).getAsInt() : otherwise;
    }

    private static boolean yes(JsonObject o, String name, boolean otherwise) {
        return o.has(name) ? o.get(name).getAsBoolean() : otherwise;
    }

    /** A place nearby, most often a close one; each number is how far it goes. */
    private static Pos near(Rng random, Pos at, int x, int y, int z) {
        int dx = random.nextInt(x + 1) - random.nextInt(x + 1);
        int dy = random.nextInt(y + 1) - random.nextInt(y + 1);
        return at.add(dx, dy, random.nextInt(z + 1) - random.nextInt(z + 1));
    }

    /** 1.18 to 1.21: another feature placed around here a number of times. */
    private static Feature patch(final Placed feature, final int tries, final int aside, final int up) {
        return new Feature() {
            @Override
            public boolean place(Region r, Rng random, Pos at) {
                boolean any = false;
                for (int i = 0; i < tries; i++) {
                    any |= feature.place(r, random, near(random, at, aside, up, aside));
                }
                return any;
            }
        };
    }

    /** 1.16 and 1.17: a patch of one block, with its own rules about the ground. */
    private static final class OldPatch extends Feature {
        private final boolean flower;
        private final Chooser chooser;
        private final int tries;
        private final int x;
        private final int y;
        private final int z;
        private final Set<String> only = new HashSet<String>();
        private final Set<State> never = new HashSet<State>();
        private final boolean replaces;
        private final boolean onSurface;
        private final boolean byWater;
        private final boolean tall;
        /** How high a column is, or null for single blocks. */
        private final Numbers.Whole height;
        private final int extra;

        OldPatch(JsonObject o, Features f, boolean flower) {
            this.flower = flower;
            this.chooser = Chooser.read(o.get("state_provider"), f);
            this.tries = number(o, "tries", 128);
            this.x = number(o, "xspread", 7);
            this.y = number(o, "yspread", 3);
            this.z = number(o, "zspread", 7);
            if (o.has("whitelist")) {
                for (JsonElement e : o.getAsJsonArray("whitelist")) {
                    this.only.add(State.read(e).block);
                }
            }
            if (o.has("blacklist")) {
                for (JsonElement e : o.getAsJsonArray("blacklist")) {
                    this.never.add(State.read(e));
                }
            }
            this.replaces = yes(o, "can_replace", false);
            this.onSurface = yes(o, "project", true);
            this.byWater = yes(o, "need_water", false);
            JsonObject placer = o.has("block_placer") ? o.getAsJsonObject("block_placer") : new JsonObject();
            String type = placer.has("type") ? Features.type(placer) : "";
            this.tall = type.equals("double_plant_placer");
            boolean column = type.equals("column_placer");
            this.height = !column ? null : placer.has("size") ? Numbers.whole(placer.get("size")) : Numbers.constant(number(placer, "min_size", 1));
            this.extra = column && !placer.has("size") ? number(placer, "extra_size", 0) : -1;
        }

        @Override
        public boolean place(Region r, Rng random, Pos at) {
            State s = this.chooser.get(r, random, at);
            Pos middle = this.onSurface && !this.flower ? at.at(r.top(Heightmap.WORLD_SURFACE_WG, at.x, at.z)) : at;
            boolean any = false;
            for (int i = 0; i < this.tries; i++) {
                Pos p = near(random, middle, this.x, this.y, this.z);
                if (this.fits(r, s, p)) {
                    this.put(r, random, s, p);
                    any = true;
                }
            }
            return any;
        }

        private boolean fits(Region r, State s, Pos p) {
            if (!r.empty(p) && (this.flower || !this.replaces || !r.get(p).replaceable()) || !Survival.can(r, s, p)) {
                return false;
            }
            Pos under = p.down();
            State below = r.get(under);
            if (this.never.contains(below) || !this.flower && !this.only.isEmpty() && !this.only.contains(below.block)) {
                return false;
            }
            if (this.flower || !this.byWater) {
                return true;
            }
            for (int dir : Dir.AROUND) {
                if (r.get(under.to(dir)).isWater()) {
                    return true;
                }
            }
            return false;
        }

        private void put(Region r, Rng random, State s, Pos p) {
            if (this.flower || this.height == null && !this.tall) {
                r.set(p, s);
            } else if (this.tall) {
                r.set(p, s.with("half", "lower"));
                r.set(p.up(), s.with("half", "upper"));
            } else {
                int n = this.height.pick(random) + (this.extra < 0 ? 0 : random.nextInt(random.nextInt(this.extra + 1) + 1));
                for (int i = 0; i < n; i++) {
                    r.set(p.up(i), s);
                }
            }
        }
    }

    /** 1.17: a line of bodies and a head at its end, as far as there is room. */
    private static Feature growing(JsonObject o, Features f) {
        final Weights<Numbers.Whole> heights = new Weights<Numbers.Whole>();
        for (JsonElement e : o.getAsJsonArray("height_distribution")) {
            heights.add(Numbers.whole(e.getAsJsonObject().get("data")), e.getAsJsonObject());
        }
        final int dir = Dir.of(o.get("direction").getAsString());
        final Chooser body = Chooser.read(o.get("body_provider"), f);
        final Chooser head = Chooser.read(o.get("head_provider"), f);
        final boolean inWater = yes(o, "allow_water", false);
        return new Feature() {
            @Override
            public boolean place(Region r, Rng random, Pos at) {
                int height = heights.pick(random).pick(random);
                for (int i = 1; i <= height; i++, at = at.to(dir)) {
                    State here = r.get(at);
                    if (!here.air && !(inWater && here.isWater())) {
                        continue;
                    }
                    if (i == height || !r.empty(at.to(dir))) {
                        r.set(at, head.get(r, random, at));
                        break;
                    }
                    r.set(at, body.get(r, random, at));
                }
                return true;
            }
        };
    }

    private static Feature kelp() {
        return new Feature() {
            @Override
            public boolean place(Region r, Rng random, Pos at) {
                Pos p = at.at(r.top(Heightmap.OCEAN_FLOOR, at.x, at.z));
                if (!r.get(p).water) {
                    return false;
                }
                int height = 1 + random.nextInt(10);
                for (int i = 0; i <= height; i++, p = p.up()) {
                    if (!r.get(p).water || !r.get(p.up()).water || !Survival.can(r, KELP_PLANT, p)) {
                        if (i == 0) {
                            // Only one deep: the next turn puts the tip here.
                            continue;
                        }
                        // Too high: the block below becomes the tip, unless it stands on another's.
                        return Survival.can(r, KELP, p.down()) && !r.get(p.down(2)).is("minecraft:kelp") && this.tip(r, random, p.down());
                    }
                    if (i == height) {
                        return this.tip(r, random, p);
                    }
                    r.set(p, KELP_PLANT);
                }
                return false;
            }

            private boolean tip(Region r, Rng random, Pos p) {
                r.set(p, KELP.with("age", String.valueOf(random.nextInt(4) + 20)));
                return true;
            }
        };
    }

    /** A place nearby on the sea floor. */
    private static Pos floor(Region r, Rng random, Pos at) {
        int x = at.x + random.nextInt(8) - random.nextInt(8);
        int z = at.z + random.nextInt(8) - random.nextInt(8);
        return new Pos(x, r.top(Heightmap.OCEAN_FLOOR, x, z), z);
    }

    private static Feature seagrass(final double tallChance) {
        return new Feature() {
            @Override
            public boolean place(Region r, Rng random, Pos at) {
                Pos p = floor(r, random, at);
                if (!r.get(p).water) {
                    return false;
                }
                boolean tall = random.nextDouble() < tallChance;
                if (!Survival.can(r, tall ? TALL_SEAGRASS : SEAGRASS, p)) {
                    return false;
                }
                if (!tall) {
                    r.set(p, SEAGRASS);
                } else if (r.get(p.up()).water) {
                    r.set(p, TALL_SEAGRASS);
                    r.set(p.up(), TALL_SEAGRASS.with("half", "upper"));
                }
                return true;
            }
        };
    }

    private static Feature pickles(final Numbers.Whole count) {
        return new Feature() {
            @Override
            public boolean place(Region r, Rng random, Pos at) {
                boolean any = false;
                int n = count.pick(random);
                for (int i = 0; i < n; i++) {
                    Pos p = floor(r, random, at);
                    State s = PICKLE.with("pickles", String.valueOf(random.nextInt(4) + 1));
                    if (r.get(p).water && Survival.can(r, s, p)) {
                        r.set(p, s);
                        any = true;
                    }
                }
                return any;
            }
        };
    }

    private static Feature netherPlants(final Chooser chooser, final int width, final int height) {
        return new Feature() {
            @Override
            public boolean place(Region r, Rng random, Pos at) {
                if (!r.in(r.get(at.down()), "nylium") || at.y < r.minY + 1 || at.y + 1 > r.maxY()) {
                    return false;
                }
                boolean any = false;
                for (int i = 0; i < width * width; i++) {
                    Pos p = near(random, at, width - 1, height - 1, width - 1);
                    State s = chooser.get(r, random, p);
                    if (r.empty(p) && p.y > r.minY && Survival.can(r, s, p)) {
                        r.set(p, s);
                        any = true;
                    }
                }
                return any;
            }
        };
    }

    /** How long a vine gets: at times twice that, at times one block. */
    private static int length(Rng random, int max) {
        int n = max <= 1 ? 1 : random.between(1, max);
        n = random.nextInt(6) == 0 ? n * 2 : n;
        return random.nextInt(5) == 0 ? 1 : n;
    }

    private static void vine(Region r, Rng random, State tip, State plant, Pos p, int dir, int length) {
        for (int i = 1; i <= length; i++, p = p.to(dir)) {
            if (!r.empty(p)) {
                continue;
            }
            if (i == length || !r.empty(p.to(dir))) {
                r.set(p, tip.with("age", String.valueOf(random.between(17, 25))));
                return;
            }
            r.set(p, plant);
        }
    }

    private static Feature twisting(final int width, final int height, final int max) {
        final State tip = State.of("minecraft:twisting_vines");
        final State plant = State.of("minecraft:twisting_vines_plant");
        return new Feature() {
            @Override
            public boolean place(Region r, Rng random, Pos at) {
                if (!this.fits(r, at)) {
                    return false;
                }
                for (int i = 0; i < width * width; i++) {
                    int dx = random.between(-width, width);
                    int dy = random.between(-height, height);
                    Pos p = at.add(dx, dy, random.between(-width, width)).down();
                    while (!r.outside(p.y) && r.empty(p)) {
                        p = p.down();
                    }
                    if (!r.outside(p.y) && this.fits(r, p.up())) {
                        vine(r, random, tip, plant, p.up(), Dir.UP, length(random, max));
                    }
                }
                return true;
            }

            private boolean fits(Region r, Pos p) {
                State below = r.get(p.down());
                return r.empty(p) && (below.is("minecraft:netherrack") || below.is("minecraft:warped_nylium") || below.is("minecraft:warped_wart_block"));
            }
        };
    }

    private static Feature weeping() {
        final State tip = State.of("minecraft:weeping_vines");
        final State plant = State.of("minecraft:weeping_vines_plant");
        return new Feature() {
            @Override
            public boolean place(Region r, Rng random, Pos at) {
                if (!r.empty(at) || !roof(r.get(at.up()))) {
                    return false;
                }
                r.set(at, WART);
                for (int i = 0; i < 200; i++) {
                    Pos p = this.under(random, at, 6, 5);
                    if (r.empty(p) && this.touches(r, p) == 1) {
                        r.set(p, WART);
                    }
                }
                for (int i = 0; i < 100; i++) {
                    Pos p = this.under(random, at, 8, 7);
                    if (r.empty(p) && roof(r.get(p.up()))) {
                        vine(r, random, tip, plant, p, Dir.DOWN, length(random, 8) + 1);
                    }
                }
                return true;
            }

            private boolean roof(State s) {
                return s.is("minecraft:netherrack") || s == WART;
            }

            private Pos under(Rng random, Pos at, int wide, int deep) {
                int dx = random.nextInt(wide) - random.nextInt(wide);
                int dy = random.nextInt(2) - random.nextInt(deep);
                return at.add(dx, dy, random.nextInt(wide) - random.nextInt(wide));
            }

            private int touches(Region r, Pos p) {
                int n = 0;
                for (int dir = 0; dir < 6; dir++) {
                    n += roof(r.get(p.to(dir))) ? 1 : 0;
                }
                return n;
            }
        };
    }
}
