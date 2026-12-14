package com.exiledradio.backportcore.worldgen.pack.feature;

import com.exiledradio.backportcore.worldgen.pack.block.Dir;
import com.exiledradio.backportcore.worldgen.pack.block.Pos;
import com.exiledradio.backportcore.worldgen.pack.block.State;
import com.exiledradio.backportcore.worldgen.pack.noise.Rng;
import com.google.gson.JsonArray;
import com.google.gson.JsonObject;

import java.util.ArrayList;
import java.util.List;

/** What grows around a tree's foot and lives on its trunk. */
final class Decorations {
    private static final State NEST = State.of("minecraft:bee_nest").with("facing", "south");
    private static final State HEART = State.of("minecraft:creaking_heart").with("creaking_heart_state", "dormant").with("natural", "true");
    private static final State COCOA = State.of("minecraft:cocoa");
    private static final State SHELF = State.of("minecraft:shelf_mushroom");

    private Decorations() {
    }

    static Decoration read(String type, JsonObject o, Features f, boolean old) {
        if (type.equals("alter_ground")) {
            Chooser ground = Chooser.read(o.get("provider"), f);
            return ground(old ? Footing.onSoil(ground, f) : ground);
        }
        if (type.equals("place_on_ground")) {
            return litter(o, f);
        }
        if (type.equals("beehive")) {
            return nest(Decoration.chance(o, "probability"));
        }
        if (type.equals("cocoa")) {
            return cocoa(Decoration.chance(o, "probability"));
        }
        if (type.equals("creaking_heart")) {
            return heart(Decoration.chance(o, "probability"));
        }
        return type.equals("shelf_mushroom") ? new Shelves(Decoration.chance(o, "probability")) : null;
    }

    /** Circles of another soil, podzol around the big spruces. */
    private static Decoration ground(final Chooser ground) {
        return new Decoration() {
            @Override
            void place(Place t) {
                List<Pos> foot = t.foot();
                for (Pos p : foot) {
                    if (p.y != foot.get(0).y) {
                        continue;
                    }
                    this.circle(t, p.add(-1, 0, -1));
                    this.circle(t, p.add(2, 0, -1));
                    this.circle(t, p.add(-1, 0, 2));
                    this.circle(t, p.add(2, 0, 2));
                    for (int i = 0; i < 5; i++) {
                        int at = t.random.nextInt(64);
                        int x = at % 8;
                        int z = at / 8;
                        if (x == 0 || x == 7 || z == 0 || z == 7) {
                            this.circle(t, p.add(x - 3, 0, z - 3));
                        }
                    }
                }
            }

            private void circle(Place t, Pos p) {
                for (int dx = -2; dx <= 2; dx++) {
                    for (int dz = -2; dz <= 2; dz++) {
                        if (Math.abs(dx) != 2 || Math.abs(dz) != 2) {
                            this.column(t, p.add(dx, 0, dz));
                        }
                    }
                }
            }

            private void column(Place t, Pos p) {
                for (int dy = 2; dy >= -3; dy--) {
                    Pos q = p.up(dy);
                    State s = ground.find(t.r, t.random, q);
                    if (s != null) {
                        t.set(q, s);
                        return;
                    }
                    if (dy < 0 && !t.air(q)) {
                        return;
                    }
                }
            }
        };
    }

    /** Leaves and the like strewn around the trunk. */
    private static Decoration litter(JsonObject o, Features f) {
        final int tries = Tree.number(o, "tries", 128);
        final int radius = Tree.number(o, "radius", 2);
        final int height = Tree.number(o, "height", 1);
        final Chooser block = Chooser.read(o.get("block_state_provider"), f);
        return new Decoration() {
            @Override
            void place(Place t) {
                List<Pos> foot = t.foot();
                if (foot.isEmpty()) {
                    return;
                }
                int y = foot.get(0).y;
                int x0 = foot.get(0).x;
                int x1 = x0;
                int z0 = foot.get(0).z;
                int z1 = z0;
                for (Pos p : foot) {
                    if (p.y == y) {
                        x0 = Math.min(x0, p.x);
                        x1 = Math.max(x1, p.x);
                        z0 = Math.min(z0, p.z);
                        z1 = Math.max(z1, p.z);
                    }
                }
                for (int i = 0; i < tries; i++) {
                    int x = t.random.between(x0 - radius, x1 + radius);
                    int up = t.random.between(y - height, y + height);
                    this.put(t, new Pos(x, up, t.random.between(z0 - radius, z1 + radius)));
                }
            }

            private void put(Place t, Pos p) {
                Pos up = p.up();
                State s = t.r.get(up);
                if ((s.air || s.is("minecraft:vine")) && t.r.get(p).opaque() && t.r.top(Heightmap.MOTION_BLOCKING_NO_LEAVES, p.x, p.z) <= up.y) {
                    t.set(up, block.get(t.r, t.random, up));
                }
            }
        };
    }

    /** A bee nest right below the leaves, with two or three bees at home. */
    private static Decoration nest(final float chance) {
        return new Decoration() {
            @Override
            void place(Place t) {
                if (t.logs.isEmpty() || t.random.nextFloat() >= chance) {
                    return;
                }
                int low = t.logs.get(0).y + 1;
                int y = t.leaves.isEmpty() ? Math.min(low + t.random.nextInt(3), t.logs.get(t.logs.size() - 1).y) : Math.max(t.leaves.get(0).y - 1, low);
                List<Pos> places = new ArrayList<Pos>();
                for (Pos log : t.logs) {
                    if (log.y == y) {
                        places.add(log.to(Dir.EAST));
                        places.add(log.to(Dir.SOUTH));
                        places.add(log.to(Dir.WEST));
                    }
                }
                for (Pos p : shuffled(places, t.random)) {
                    if (t.air(p) && t.air(p.to(Dir.SOUTH))) {
                        t.set(p, NEST);
                        if (t.r.get(p) == NEST) {
                            t.r.data(p, bees(t.random));
                        }
                        return;
                    }
                }
            }
        };
    }

    private static JsonObject bees(Rng random) {
        JsonArray bees = new JsonArray();
        int n = 2 + random.nextInt(2);
        for (int i = 0; i < n; i++) {
            JsonObject entity = new JsonObject();
            entity.addProperty("id", "minecraft:bee");
            JsonObject bee = new JsonObject();
            bee.add("entity_data", entity);
            bee.addProperty("ticks_in_hive", random.nextInt(599));
            bee.addProperty("min_ticks_in_hive", 600);
            bees.add(bee);
        }
        JsonObject out = new JsonObject();
        out.add("bees", bees);
        return out;
    }

    private static Decoration cocoa(final float chance) {
        return new Decoration() {
            @Override
            void place(Place t) {
                if (t.random.nextFloat() >= chance) {
                    return;
                }
                for (Pos log : t.logs) {
                    if (log.y - t.logs.get(0).y > 2) {
                        continue;
                    }
                    for (int dir : Dir.AROUND) {
                        if (t.random.nextFloat() <= 0.25F && t.air(log.to(Dir.back(dir)))) {
                            t.set(log.to(Dir.back(dir)), COCOA.with("age", String.valueOf(t.random.nextInt(3))).with("facing", Dir.name(dir)));
                        }
                    }
                }
            }
        };
    }

    /** A creaking's heart in place of a log with logs on every side. */
    private static Decoration heart(final float chance) {
        return new Decoration() {
            @Override
            void place(Place t) {
                if (t.logs.isEmpty() || t.random.nextFloat() >= chance) {
                    return;
                }
                for (Pos p : shuffled(t.logs, t.random)) {
                    int around = 0;
                    while (around < 6 && t.r.in(t.r.get(p.to(around)), "logs")) {
                        around++;
                    }
                    if (around == 6) {
                        t.set(p, HEART);
                        return;
                    }
                }
            }
        };
    }

    /** Shelf mushrooms: low on two sides of a trunk, or along both sides of a lying one. */
    private static final class Shelves extends Decoration {
        private final float chance;

        Shelves(float chance) {
            this.chance = chance;
        }

        @Override
        void place(Place t) {
            if (t.random.nextFloat() >= this.chance || t.logs.isEmpty()) {
                return;
            }
            Pos first = t.logs.get(0);
            Pos last = t.logs.get(t.logs.size() - 1);
            if (first.y == last.y) {
                int[] sides = first.x != last.x ? new int[] {Dir.NORTH, Dir.SOUTH} : new int[] {Dir.EAST, Dir.WEST};
                for (Pos log : t.logs) {
                    for (int side : sides) {
                        Pos p = log.to(side);
                        if (t.random.nextFloat() <= 0.25F && fits(t, p) && !beside(t, p) && !beside(t, log)) {
                            put(t, p, side);
                        }
                    }
                }
                return;
            }
            int side = Dir.randomAround(t.random);
            for (Pos log : t.logs) {
                if (log.y > first.y && log.y <= first.y + 4 && !this.grows(t, log, side)) {
                    this.grows(t, log, Dir.right(side));
                }
            }
        }

        private boolean grows(Place t, Pos log, int side) {
            Pos p = log.to(side);
            if (t.random.nextFloat() > 0.25F || !fits(t, p) || t.r.get(p.down()).is(SHELF.block)) {
                return false;
            }
            put(t, p, side);
            return true;
        }

        private static void put(Place t, Pos p, int side) {
            t.set(p, SHELF.with("age", String.valueOf(t.random.nextInt(2))).with("facing", Dir.name(side)));
        }

        private static boolean fits(Place t, Pos p) {
            if (!t.r.get(p).replaceable() || t.r.get(p).water) {
                return false;
            }
            for (int dir : Dir.AROUND) {
                if (t.r.get(p.to(dir)).water) {
                    return false;
                }
            }
            return true;
        }

        private static boolean beside(Place t, Pos p) {
            for (int dir : Dir.AROUND) {
                if (t.r.get(p.to(dir)).is(SHELF.block)) {
                    return true;
                }
            }
            return false;
        }
    }
}
