package com.exiledradio.backportcore.worldgen.pack.feature;

import com.exiledradio.backportcore.worldgen.pack.block.Pos;
import com.exiledradio.backportcore.worldgen.pack.block.State;
import com.exiledradio.backportcore.worldgen.pack.gen.Numbers;
import com.exiledradio.backportcore.worldgen.pack.noise.Rng;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

/**
 * The decorators of 1.16 and 1.17, which were what placements are today. Most are one of today's by another name; the
 * rest are here. Carving masks are the one kind that can't be had: carvers no longer leave one.
 */
final class FormerSteps {

    private FormerSteps() {
    }

    static List<Placement> read(JsonObject decorator) {
        List<Placement> out = new ArrayList<Placement>();
        read(decorator, out);
        return out;
    }

    private static void read(JsonObject decorator, List<Placement> out) {
        String type = Features.type(decorator);
        JsonObject o = decorator.has("config") ? decorator.getAsJsonObject("config") : new JsonObject();
        if (type.equals("decorated")) {
            read(o.getAsJsonObject("outer"), out);
            read(o.getAsJsonObject("inner"), out);
            return;
        }
        Placement p = renamed(type, o);
        p = p == null ? up(type, o) : p;
        p = p == null ? spread(type, o) : p;
        if (p == null) {
            throw new IllegalArgumentException("no such decorator: " + type);
        }
        if (!type.equals("nope")) {
            out.add(p);
        }
    }

    private static Placement renamed(String type, JsonObject o) {
        String now = type.equals("count") || type.equals("heightmap") ? type : type.equals("square") || type.equals("nope") ? "in_square"
                : type.equals("chance") ? "rarity_filter" : type.equals("count_noise") ? "noise_threshold_count" : type.equals("count_noise_biased")
                        ? "noise_based_count"
                : type.equals("count_multilayer") ? "count_on_every_layer" : type.equals("surface_relative_threshold") ? "surface_relative_threshold_filter"
                : type.equals("water_depth_threshold") ? "surface_water_depth_filter" : type.equals("range") && o.has("height") ? "height_range"
                : type.equals("heightmap_world_surface") || type.equals("top_solid_heightmap") ? "heightmap" : null;
        if (now == null) {
            return null;
        }
        JsonObject out = new JsonObject();
        for (Map.Entry<String, JsonElement> e : o.entrySet()) {
            out.add(e.getKey(), e.getValue());
        }
        out.addProperty("type", now);
        if (now.equals("heightmap") && !o.has("heightmap")) {
            out.addProperty("heightmap", type.equals("heightmap") ? "MOTION_BLOCKING" : type.equals("top_solid_heightmap") ? "OCEAN_FLOOR_WG"
                    : "WORLD_SURFACE_WG");
        }
        return Placement.read(out, null);
    }

    private static int number(JsonObject o, String name) {
        return o.has(name) ? o.get(name).getAsInt() : 0;
    }

    /** Those that only choose another height. */
    private abstract static class Up extends Placement {
        /** @return the height, or {@link Integer#MIN_VALUE} to drop the place */
        abstract int y(Region r, Rng random, Pos at);

        @Override
        public final void run(Region r, Placed top, Rng random, Pos at, List<Pos> out) {
            int y = this.y(r, random, at);
            if (y != Integer.MIN_VALUE) {
                out.add(at.at(y));
            }
        }
    }

    private static Placement up(final String type, JsonObject o) {
        if (type.equals("range") || type.equals("range_biased") || type.equals("range_very_biased")) {
            final int low = number(o, "bottom_offset");
            final int size = number(o, "maximum") - number(o, "top_offset");
            return new Up() {
                @Override
                int y(Region r, Rng random, Pos at) {
                    if (type.equals("range")) {
                        return random.nextInt(size) + low;
                    }
                    int y = random.nextInt(size) + low;
                    return random.nextInt(type.equals("range_biased") ? y : random.nextInt(y) + low);
                }
            };
        }
        if (type.equals("depth_average")) {
            final int middle = number(o, "baseline");
            final int spread = number(o, "spread");
            return new Up() {
                @Override
                int y(Region r, Rng random, Pos at) {
                    return random.nextInt(spread) + random.nextInt(spread) - spread + middle;
                }
            };
        }
        if (type.equals("spread_32_above")) {
            return new Up() {
                @Override
                int y(Region r, Rng random, Pos at) {
                    return random.nextInt(Math.max(at.y, 0) + 32);
                }
            };
        }
        if (type.equals("magma")) {
            return new Up() {
                @Override
                int y(Region r, Rng random, Pos at) {
                    return r.seaLevel - 5 + random.nextInt(10);
                }
            };
        }
        if (type.equals("heightmap_spread_double")) {
            final int map = o.has("heightmap") ? Heightmap.of(o.get("heightmap").getAsString()) : Heightmap.MOTION_BLOCKING;
            return new Up() {
                @Override
                int y(Region r, Rng random, Pos at) {
                    int y = r.top(map, at.x, at.z);
                    return y == r.minY ? Integer.MIN_VALUE : r.minY + random.nextInt((y - r.minY) * 2);
                }
            };
        }
        return type.equals("cave_surface") ? caveSurface(o) : null;
    }

    /** The floor or ceiling of the cave a place is in. */
    private static Placement caveSurface(JsonObject o) {
        final int step = o.get("surface").getAsString().equals("ceiling") ? 1 : -1;
        final int range = o.get("floor_to_ceiling_search_range").getAsInt();
        return new Up() {
            @Override
            int y(Region r, Rng random, Pos at) {
                if (!r.empty(at)) {
                    return Integer.MIN_VALUE;
                }
                int y = at.y;
                for (int i = 1; i < range && r.empty(at.x, y, at.z); i++) {
                    y += step;
                }
                State end = r.get(at.x, y, at.z);
                return end.solid() ? y - step : Integer.MIN_VALUE;
            }
        };
    }

    private static Pos square(Rng random, Pos at) {
        int x = random.nextInt(16) + at.x;
        return new Pos(x, at.y, random.nextInt(16) + at.z);
    }

    private static Placement spread(final String type, JsonObject o) {
        final int chance = number(o, "chance");
        if (type.equals("count_extra")) {
            final int count = number(o, "count");
            final int extra = number(o, "extra_count");
            final float extraChance = o.get("extra_chance").getAsFloat();
            return new Placement() {
                @Override
                public void run(Region r, Placed top, Rng random, Pos at, List<Pos> out) {
                    int n = count + (random.nextFloat() < extraChance ? extra : 0);
                    for (int i = 0; i < n; i++) {
                        out.add(at);
                    }
                }
            };
        }
        if (type.equals("glowstone") || type.equals("fire")) {
            final Numbers.Whole count = Numbers.whole(o.get("count"));
            return new Placement() {
                @Override
                public void run(Region r, Placed top, Rng random, Pos at, List<Pos> out) {
                    int n = random.nextInt(random.nextInt(count.pick(random)) + 1);
                    for (int i = 0; i < n; i++) {
                        out.add(type.equals("glowstone") ? at : square(random, at).at(random.nextInt(120) + 4));
                    }
                }
            };
        }
        if (type.equals("emerald_ore") || type.equals("dark_oak_tree")) {
            return new Placement() {
                @Override
                public void run(Region r, Placed top, Rng random, Pos at, List<Pos> out) {
                    int n = type.equals("dark_oak_tree") ? 16 : 3 + random.nextInt(6);
                    for (int i = 0; i < n; i++) {
                        if (type.equals("emerald_ore")) {
                            out.add(square(random, at).at(random.nextInt(28) + 4));
                        } else {
                            int x = i / 4 * 4 + 1 + random.nextInt(3) + at.x;
                            int z = i % 4 * 4 + 1 + random.nextInt(3) + at.z;
                            out.add(new Pos(x, r.top(Heightmap.MOTION_BLOCKING, x, z), z));
                        }
                    }
                }
            };
        }
        if (!type.equals("iceberg") && !type.equals("end_gateway") && !type.equals("lava_lake") && !type.equals("water_lake")) {
            return null;
        }
        return new Placement() {
            @Override
            public void run(Region r, Placed top, Rng random, Pos at, List<Pos> out) {
                if (type.equals("iceberg")) {
                    int x = random.nextInt(8) + 4 + at.x;
                    out.add(new Pos(x, at.y, random.nextInt(8) + 4 + at.z));
                } else if (type.equals("end_gateway")) {
                    Pos p = random.nextInt(700) == 0 ? square(random, at) : null;
                    int y = p == null ? r.minY : r.top(Heightmap.MOTION_BLOCKING, p.x, p.z);
                    if (y > r.minY) {
                        out.add(p.at(y + 3 + random.nextInt(7)));
                    }
                } else if (type.equals("water_lake")) {
                    if (random.nextInt(chance) == 0) {
                        out.add(square(random, at).at(random.nextInt(r.height)));
                    }
                } else if (random.nextInt(chance / 10) == 0) {
                    Pos p = square(random, at).at(random.nextInt(random.nextInt(r.height - 8) + 8));
                    if (p.y < r.seaLevel || random.nextInt(chance / 8) == 0) {
                        out.add(p);
                    }
                }
            }
        };
    }
}
