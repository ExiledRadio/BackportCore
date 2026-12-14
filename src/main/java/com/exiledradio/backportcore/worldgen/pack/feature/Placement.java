package com.exiledradio.backportcore.worldgen.pack.feature;

import com.exiledradio.backportcore.worldgen.pack.biome.PackBiome;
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

/** A step from a chunk's corner to the places a feature goes: spreads, repeats, moves or drops a place. */
public abstract class Placement {

    /** @param top the feature as the biome lists it, or null when it is placed by something else */
    public abstract void run(Region r, Placed top, Rng random, Pos at, List<Pos> out);

    private abstract static class Filter extends Placement {
        abstract boolean keeps(Region r, Placed top, Rng random, Pos at);

        @Override
        public final void run(Region r, Placed top, Rng random, Pos at, List<Pos> out) {
            if (this.keeps(r, top, random, at)) {
                out.add(at);
            }
        }
    }

    private abstract static class Repeat extends Placement {
        abstract int count(Rng random, Pos at);

        @Override
        public final void run(Region r, Placed top, Rng random, Pos at, List<Pos> out) {
            int n = this.count(random, at);
            for (int i = 0; i < n; i++) {
                out.add(at);
            }
        }
    }

    static Placement read(JsonElement json, Features f) {
        JsonObject o = json.getAsJsonObject();
        String type = Features.type(o);
        Placement out = filter(type, o, f);
        out = out == null ? repeat(type, o) : out;
        out = out == null ? move(type, o, f) : out;
        if (out == null) {
            throw new IllegalArgumentException("no such placement: " + type);
        }
        return out;
    }

    private static Placement filter(String type, JsonObject o, final Features f) {
        if (type.equals("biome")) {
            return new Filter() {
                @Override
                boolean keeps(Region r, Placed top, Rng random, Pos at) {
                    if (top == null) {
                        throw new IllegalStateException("a feature asks for its biome, but no biome lists it");
                    }
                    return f.has(r.biome(at), top);
                }
            };
        }
        if (type.equals("block_predicate_filter")) {
            final Test test = Test.read(o.get("predicate"), f);
            return new Filter() {
                @Override
                boolean keeps(Region r, Placed top, Rng random, Pos at) {
                    return test.test(r, at);
                }
            };
        }
        if (type.equals("rarity_filter") || type.equals("random_chance")) {
            final float chance = type.equals("random_chance") ? o.get("chance").getAsFloat() : 1.0F / (float) o.get("chance").getAsInt();
            return new Filter() {
                @Override
                boolean keeps(Region r, Placed top, Rng random, Pos at) {
                    return random.nextFloat() < chance;
                }
            };
        }
        if (type.equals("surface_relative_threshold_filter")) {
            final int map = Heightmap.of(o.get("heightmap").getAsString());
            final long min = o.has("min_inclusive") ? o.get("min_inclusive").getAsInt() : Integer.MIN_VALUE;
            final long max = o.has("max_inclusive") ? o.get("max_inclusive").getAsInt() : Integer.MAX_VALUE;
            return new Filter() {
                @Override
                boolean keeps(Region r, Placed top, Rng random, Pos at) {
                    long surface = (long) r.top(map, at.x, at.z);
                    return surface + min <= (long) at.y && (long) at.y <= surface + max;
                }
            };
        }
        if (type.equals("surface_water_depth_filter")) {
            final int max = o.get("max_water_depth").getAsInt();
            return new Filter() {
                @Override
                boolean keeps(Region r, Placed top, Rng random, Pos at) {
                    return r.top(Heightmap.WORLD_SURFACE, at.x, at.z) - r.top(Heightmap.OCEAN_FLOOR, at.x, at.z) <= max;
                }
            };
        }
        return null;
    }

    private static Placement repeat(String type, JsonObject o) {
        if (type.equals("count")) {
            final Numbers.Whole count = Numbers.whole(o.get("count"));
            return new Repeat() {
                @Override
                int count(Rng random, Pos at) {
                    return count.pick(random);
                }
            };
        }
        if (type.equals("noise_based_count")) {
            final double ratio = (double) o.get("noise_to_count_ratio").getAsInt();
            final double factor = o.get("noise_factor").getAsDouble();
            final double offset = o.has("noise_offset") ? o.get("noise_offset").getAsDouble() : 0.0;
            return new Repeat() {
                @Override
                int count(Rng random, Pos at) {
                    double noise = (double) PackBiome.info().get((double) at.x / factor, (double) at.z / factor);
                    return (int) Math.ceil((noise + offset) * ratio);
                }
            };
        }
        if (type.equals("noise_threshold_count")) {
            final double level = o.get("noise_level").getAsDouble();
            final int below = o.get("below_noise").getAsInt();
            final int above = o.get("above_noise").getAsInt();
            return new Repeat() {
                @Override
                int count(Rng random, Pos at) {
                    return (double) PackBiome.info().get((double) at.x / 200.0, (double) at.z / 200.0) < level ? below : above;
                }
            };
        }
        if (type.equals("carving_mask") && o.get("step").getAsString().equals("liquid")) {
            // Where underwater caves were carved before 1.21.5; there have been none of those since 1.18.
            return new Repeat() {
                @Override
                int count(Rng random, Pos at) {
                    return 0;
                }
            };
        }
        return type.equals("count_on_every_layer") ? layers(Numbers.whole(o.get("count"))) : null;
    }

    private static Placement move(String type, JsonObject o, Features f) {
        if (type.equals("in_square")) {
            return new Placement() {
                @Override
                public void run(Region r, Placed top, Rng random, Pos at, List<Pos> out) {
                    int x = random.nextInt(16) + at.x;
                    int z = random.nextInt(16) + at.z;
                    out.add(new Pos(x, at.y, z));
                }
            };
        }
        if (type.equals("heightmap")) {
            final int map = Heightmap.of(o.get("heightmap").getAsString());
            return new Placement() {
                @Override
                public void run(Region r, Placed top, Rng random, Pos at, List<Pos> out) {
                    int y = r.top(map, at.x, at.z);
                    if (y > r.minY) {
                        out.add(new Pos(at.x, y, at.z));
                    }
                }
            };
        }
        if (type.equals("height_range")) {
            final Numbers.Height height = Numbers.height(o.get("height"));
            return new Placement() {
                @Override
                public void run(Region r, Placed top, Rng random, Pos at, List<Pos> out) {
                    out.add(at.at(height.pick(random, r.heights)));
                }
            };
        }
        if (type.equals("offset") || type.equals("random_offset")) {
            boolean three = o.has("x");
            final Numbers.Whole x = Numbers.whole(o.get(three ? "x" : "xz_spread"));
            final Numbers.Whole y = Numbers.whole(o.get(three ? "y" : "y_spread"));
            final Numbers.Whole z = Numbers.whole(o.get(three ? "z" : "xz_spread"));
            return new Placement() {
                @Override
                public void run(Region r, Placed top, Rng random, Pos at, List<Pos> out) {
                    int dx = x.pick(random);
                    int dy = y.pick(random);
                    int dz = z.pick(random);
                    out.add(at.add(dx, dy, dz));
                }
            };
        }
        if (type.equals("fixed_placement")) {
            final List<Pos> places = new ArrayList<Pos>();
            for (JsonElement e : o.getAsJsonArray("positions")) {
                JsonArray a = e.getAsJsonArray();
                places.add(new Pos(a.get(0).getAsInt(), a.get(1).getAsInt(), a.get(2).getAsInt()));
            }
            return new Placement() {
                @Override
                public void run(Region r, Placed top, Rng random, Pos at, List<Pos> out) {
                    for (Pos p : places) {
                        if (p.x >> 4 == at.x >> 4 && p.z >> 4 == at.z >> 4) {
                            out.add(p);
                        }
                    }
                }
            };
        }
        if (type.equals("randomly_selected")) {
            final List<Placement> list = new ArrayList<Placement>();
            for (JsonElement e : o.getAsJsonArray("placements")) {
                list.add(read(e, f));
            }
            return new Placement() {
                @Override
                public void run(Region r, Placed top, Rng random, Pos at, List<Pos> out) {
                    Chooser.pick(list, random).run(r, top, random, at, out);
                }
            };
        }
        return type.equals("cuboid") ? cuboid(o) : type.equals("environment_scan") ? scan(o, f) : null;
    }

    private static Placement cuboid(JsonObject o) {
        final Numbers.Whole xz = Numbers.whole(o.get("xz_size"));
        final Numbers.Whole up = Numbers.whole(o.get("y_size"));
        final boolean edges = !o.has("include_edges") || o.get("include_edges").getAsBoolean();
        final boolean inside = !o.has("include_interior") || o.get("include_interior").getAsBoolean();
        return new Placement() {
            @Override
            public void run(Region r, Placed top, Rng random, Pos at, List<Pos> out) {
                int height = up.pick(random);
                int width = xz.pick(random);
                int length = xz.pick(random);
                for (int x = 0; x < width; x++) {
                    int onX = x == 0 || x == width - 1 ? 1 : 0;
                    for (int y = 0; y < height; y++) {
                        int onY = y == 0 || y == height - 1 ? 1 : 0;
                        for (int z = 0; z < length; z++) {
                            int faces = onX + onY + (z == 0 || z == length - 1 ? 1 : 0);
                            if ((edges || faces < 2) && (inside || faces > 0)) {
                                out.add(at.add(x, y, z));
                            }
                        }
                    }
                }
            }
        };
    }

    private static Placement layers(final Numbers.Whole count) {
        return new Placement() {
            @Override
            public void run(Region r, Placed top, Rng random, Pos at, List<Pos> out) {
                boolean any;
                int layer = 0;
                do {
                    any = false;
                    // The count is drawn anew every time around.
                    for (int i = 0; i < count.pick(random); i++) {
                        int x = random.nextInt(16) + at.x;
                        int z = random.nextInt(16) + at.z;
                        int y = ground(r, x, r.top(Heightmap.MOTION_BLOCKING, x, z), z, layer);
                        if (y != Integer.MAX_VALUE) {
                            out.add(new Pos(x, y, z));
                            any = true;
                        }
                    }
                    layer++;
                } while (any);
            }
        };
    }

    private static int ground(Region r, int x, int top, int z, int layer) {
        int n = 0;
        State here = r.get(x, top, z);
        for (int y = top; y >= r.minY + 1; y--) {
            State below = r.get(x, y - 1, z);
            if (!open(below) && open(here) && !below.is("minecraft:bedrock")) {
                if (n == layer) {
                    return y;
                }
                n++;
            }
            here = below;
        }
        return Integer.MAX_VALUE;
    }

    private static boolean open(State s) {
        return s.air || s.water || s.lava;
    }

    private static Placement scan(JsonObject o, Features f) {
        final int step = Dir.y(Dir.of(o.get("direction_of_search").getAsString()));
        final Test target = Test.read(o.get("target_condition"), f);
        final Test through = o.has("allowed_search_condition") ? Test.read(o.get("allowed_search_condition"), f) : Test.ALWAYS;
        final int max = o.get("max_steps").getAsInt();
        return new Placement() {
            @Override
            public void run(Region r, Placed top, Rng random, Pos at, List<Pos> out) {
                int y = at.y;
                if (!through.test(r, at)) {
                    return;
                }
                for (int i = 0; i < max; i++) {
                    if (target.test(r, at.x, y, at.z)) {
                        out.add(at.at(y));
                        return;
                    }
                    y += step;
                    if (r.outside(y)) {
                        return;
                    }
                    if (!through.test(r, at.x, y, at.z)) {
                        break;
                    }
                }
                if (target.test(r, at.x, y, at.z)) {
                    out.add(at.at(y));
                }
            }
        };
    }
}
