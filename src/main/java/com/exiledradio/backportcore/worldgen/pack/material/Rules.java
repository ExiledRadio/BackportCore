package com.exiledradio.backportcore.worldgen.pack.material;

import com.exiledradio.backportcore.util.ResourceIds;
import com.exiledradio.backportcore.worldgen.pack.biome.BiomeSet;
import com.exiledradio.backportcore.worldgen.pack.biome.PackBiome;
import com.exiledradio.backportcore.worldgen.pack.block.State;
import com.exiledradio.backportcore.worldgen.pack.density.Anchor;
import com.exiledradio.backportcore.worldgen.pack.density.Fns;
import com.exiledradio.backportcore.worldgen.pack.gen.PackData;
import com.exiledradio.backportcore.worldgen.pack.noise.ModernMath;
import com.exiledradio.backportcore.worldgen.pack.noise.Rng;
import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;

import java.util.HashMap;
import java.util.HashSet;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * Surface rules: {@code worldgen/material_rule} and {@code material_condition}, and the {@code surface_rule} older
 * versions kept in their noise settings. Read for one {@link Surface}.
 */
public final class Rules {

    /** Decides a block, or leaves it to the next rule with null. */
    public abstract static class Rule {
        public abstract State get();
    }

    abstract static class Test {
        abstract boolean get();
    }

    /** A test asked by several rules of the same block. */
    private abstract class BlockTest extends Test {
        private long at = Long.MIN_VALUE;
        private boolean is;

        abstract boolean find();

        @Override
        final boolean get() {
            if (this.at != Rules.this.s.block) {
                this.at = Rules.this.s.block;
                this.is = this.find();
            }
            return this.is;
        }
    }

    final Surface s;
    private final PackData data;
    private final Fns fns;
    private final BiomeSet biomes;
    private final Map<String, Rule> rules = new HashMap<String, Rule>();
    private final Map<String, Test> tests = new HashMap<String, Test>();
    private final Map<String, Surface.Heard> noises = new HashMap<String, Surface.Heard>();
    private final Set<String> open = new HashSet<String>();

    public Rules(Surface surface, PackData data, Fns fns, BiomeSet biomes) {
        this.s = surface;
        this.data = data;
        this.fns = fns;
        this.biomes = biomes;
    }

    private int y(JsonElement anchor) {
        return this.s.seeds.heights.y(Anchor.read(anchor));
    }

    public Rule rule(JsonElement json) {
        if (json.isJsonPrimitive()) {
            String id = ResourceIds.full(json.getAsString());
            Rule known = this.rules.get(id);
            if (known == null) {
                JsonElement file = this.data.json("material_rule", id);
                if (file == null || !this.open.add(id)) {
                    throw new IllegalArgumentException("no such material rule: " + id);
                }
                known = this.rule(file);
                this.open.remove(id);
                this.rules.put(id, known);
            }
            return known;
        }
        JsonObject o = json.getAsJsonObject();
        String type = ResourceIds.full(o.get("type").getAsString());
        if (type.equals("minecraft:block")) {
            final State state = State.read(o.get("result_state"));
            return new Rule() {
                @Override
                public State get() {
                    return state;
                }
            };
        }
        if (type.equals("minecraft:sequence")) {
            JsonArray list = o.getAsJsonArray("sequence");
            final Rule[] of = new Rule[list.size()];
            for (int i = 0; i < of.length; i++) {
                of[i] = this.rule(list.get(i));
            }
            return of.length == 1 ? of[0] : new Rule() {
                @Override
                public State get() {
                    for (Rule r : of) {
                        State state = r.get();
                        if (state != null) {
                            return state;
                        }
                    }
                    return null;
                }
            };
        }
        if (type.equals("minecraft:condition")) {
            final Test test = this.test(o.get("if_true"));
            final Rule then = this.rule(o.get("then_run"));
            return new Rule() {
                @Override
                public State get() {
                    return test.get() ? then.get() : null;
                }
            };
        }
        if (type.equals("minecraft:bandlands")) {
            return new Rule() {
                @Override
                public State get() {
                    return Rules.this.s.band();
                }
            };
        }
        if (type.equals("minecraft:ore_vein")) {
            return this.vein(o);
        }
        throw new IllegalArgumentException("no such material rule: " + type);
    }

    private Rule vein(JsonObject o) {
        final State ore = State.read(o.get("ore_block"));
        final State raw = State.read(o.get("raw_ore_block"));
        final State filler = State.read(o.get("filler_block"));
        final float rawChance = o.get("raw_ore_chance").getAsFloat();
        final Surface.Density density = this.s.density(this.fns.read(o.get("density")), true);
        final Surface.Density richness = this.s.density(this.fns.read(o.get("richness")), true);
        final Surface.Density gap = this.s.density(this.fns.read(o.get("filler_gap")), false);
        final Rng.Positional random = this.s.seeds.blocks("minecraft:ore");
        return new Rule() {
            @Override
            public State get() {
                float d = density.get();
                if (d <= 0.0F) {
                    return null;
                }
                Surface s = Rules.this.s;
                Rng r = random.at(s.x, s.y, s.z);
                if (r.nextFloat() > d) {
                    return null;
                }
                float rich = richness.get();
                if (r.nextFloat() < rich && gap.get() < 0.0F) {
                    return r.nextFloat() < rawChance ? raw : ore;
                }
                return filler;
            }
        };
    }

    private Test test(JsonElement json) {
        if (json.isJsonPrimitive()) {
            String id = ResourceIds.full(json.getAsString());
            Test known = this.tests.get(id);
            if (known == null) {
                JsonElement file = this.data.json("material_condition", id);
                if (file == null || !this.open.add("if " + id)) {
                    throw new IllegalArgumentException("no such material condition: " + id);
                }
                known = this.test(file);
                this.open.remove("if " + id);
                this.tests.put(id, known);
            }
            return known;
        }
        // The same test written out in many places is asked once.
        String key = json.toString();
        Test known = this.tests.get(key);
        if (known == null) {
            known = this.make(json.getAsJsonObject());
            this.tests.put(key, known);
        }
        return known;
    }

    private static boolean flag(JsonObject o, String name) {
        return o.has(name) && o.get(name).getAsBoolean();
    }

    private static int whole(JsonObject o, String name) {
        return o.has(name) ? o.get(name).getAsInt() : 0;
    }

    private Test make(final JsonObject o) {
        final Surface s = this.s;
        String type = ResourceIds.full(o.get("type").getAsString());
        if (type.equals("minecraft:biome")) {
            return this.inBiomes(o);
        }
        if (type.equals("minecraft:noise_threshold")) {
            return this.noiseThreshold(o);
        }
        if (type.equals("minecraft:vertical_gradient")) {
            return this.gradient(o);
        }
        if (type.equals("minecraft:y_above")) {
            return this.yAbove(o);
        }
        if (type.equals("minecraft:water")) {
            return this.aboveWater(o);
        }
        if (type.equals("minecraft:stone_depth")) {
            final int offset = whole(o, "offset");
            final boolean depth = flag(o, "add_surface_depth");
            final int range = whole(o, "secondary_depth_range");
            final boolean ceiling = "ceiling".equals(o.get("surface_type").getAsString());
            return new Test() {
                @Override
                boolean get() {
                    int more = range == 0 ? 0 : (int) ModernMath.map(s.secondary(), -1.0D, 1.0D, 0.0D, (double) range);
                    return (ceiling ? s.below : s.above) <= 1 + offset + (depth ? s.depth : 0) + more;
                }
            };
        }
        if (type.equals("minecraft:not")) {
            final Test of = this.test(o.get("invert"));
            return new Test() {
                @Override
                boolean get() {
                    return !of.get();
                }
            };
        }
        if (type.equals("minecraft:above_preliminary_surface")) {
            return new Test() {
                @Override
                boolean get() {
                    return s.y >= s.lowest();
                }
            };
        }
        if (type.equals("minecraft:hole")) {
            return new Test() {
                @Override
                boolean get() {
                    return s.depth <= 0;
                }
            };
        }
        if (type.equals("minecraft:steep")) {
            return new Test() {
                @Override
                boolean get() {
                    return s.gradientX <= -4 || s.gradientZ >= 4;
                }
            };
        }
        if (type.equals("minecraft:temperature")) {
            return new BlockTest() {
                @Override
                boolean find() {
                    return s.biome().cold(s.x, s.y, s.z, s.seeds.seaLevel());
                }
            };
        }
        throw new IllegalArgumentException("no such material condition: " + type);
    }

    /** In one of the biomes, or biomes of a tag. */
    private Test inBiomes(final JsonObject o) {
        final Surface s = this.s;
        final List<String> ids = this.biomes.tags.list(o.get("biome_is"));
        // A chunk whose biomes are all in the list, or none of them, is settled without asking block by block.
        final Map<PackBiome, Boolean> known = new IdentityHashMap<PackBiome, Boolean>();
        return new BlockTest() {
            private int chunk = -1;
            private boolean settled;
            private boolean answer;

            private boolean listed(PackBiome b) {
                Boolean is = known.get(b);
                if (is == null) {
                    is = ids.contains(b.id);
                    known.put(b, is);
                }
                return is;
            }

            @Override
            boolean find() {
                if (this.chunk != s.chunk) {
                    this.chunk = s.chunk;
                    boolean any = false;
                    boolean every = true;
                    for (PackBiome b : s.here) {
                        boolean is = this.listed(b);
                        any |= is;
                        every &= is;
                    }
                    this.settled = any == every;
                    this.answer = any;
                }
                return this.settled ? this.answer : this.listed(s.biome());
            }
        };
    }

    /** Where a noise is between two values. */
    private Test noiseThreshold(final JsonObject o) {
        final Surface s = this.s;
        String noise = ResourceIds.full(o.get("noise").getAsString());
        boolean deep = flag(o, "is_3d");
        Surface.Heard heard = this.noises.get(noise + deep);
        if (heard == null) {
            heard = s.new Heard(noise, deep);
            this.noises.put(noise + deep, heard);
        }
        final Surface.Heard h = heard;
        final double min = o.get("min_threshold").getAsDouble();
        final double max = o.get("max_threshold").getAsDouble();
        return new Test() {
            @Override
            boolean get() {
                double v = h.get();
                return v >= min && v <= max;
            }
        };
    }

    /** Always below one height, never above another, and by chance between. */
    private Test gradient(final JsonObject o) {
        final Surface s = this.s;
        final int low = this.y(o.get("true_at_and_below"));
        final int high = this.y(o.get("false_at_and_above"));
        final Rng.Positional random = s.seeds.blocks(ResourceIds.full(o.get("random_name").getAsString()));
        return new BlockTest() {
            @Override
            boolean find() {
                if (s.y <= low) {
                    return true;
                }
                if (s.y >= high) {
                    return false;
                }
                return (double) random.floatAt(s.x, s.y, s.z) < ModernMath.map((double) s.y, (double) low, (double) high, 1.0D, 0.0D);
            }
        };
    }

    /** Above a height, with the depth of the surface added. */
    private Test yAbove(final JsonObject o) {
        final Surface s = this.s;
        final int y = this.y(o.get("anchor"));
        final int times = whole(o, "surface_depth_multiplier");
        final boolean stone = flag(o, "add_stone_depth");
        return new Test() {
            @Override
            boolean get() {
                return s.y + (stone ? s.above : 0) >= y + s.depth * times;
            }
        };
    }

    /** Above the water, or where there is none. */
    private Test aboveWater(final JsonObject o) {
        final Surface s = this.s;
        final int offset = whole(o, "offset");
        final int times = whole(o, "surface_depth_multiplier");
        final boolean stone = flag(o, "add_stone_depth");
        return new Test() {
            @Override
            boolean get() {
                return s.fluid == Integer.MIN_VALUE || s.y + (stone ? s.above : 0) >= s.fluid + offset + s.depth * times;
            }
        };
    }
}
