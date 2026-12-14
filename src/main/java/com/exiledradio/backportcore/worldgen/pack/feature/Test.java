package com.exiledradio.backportcore.worldgen.pack.feature;

import com.exiledradio.backportcore.worldgen.pack.block.BlockSet;
import com.exiledradio.backportcore.worldgen.pack.block.Dir;
import com.exiledradio.backportcore.worldgen.pack.block.Pos;
import com.exiledradio.backportcore.worldgen.pack.block.State;
import com.exiledradio.backportcore.worldgen.pack.density.Anchor;
import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/** A condition on a block's place: a {@code block_predicate} of a pack. */
public abstract class Test {
    public static final Test ALWAYS = new Test() {
        @Override
        public boolean test(Region r, int x, int y, int z) {
            return true;
        }
    };

    public abstract boolean test(Region r, int x, int y, int z);

    public final boolean test(Region r, Pos p) {
        return this.test(r, p.x, p.y, p.z);
    }

    /** One that asks only about the block some steps away. */
    private abstract static class OfState extends Test {
        private final int[] by;

        OfState(JsonObject o) {
            this.by = offset(o, "offset");
        }

        abstract boolean test(State s);

        @Override
        public boolean test(Region r, int x, int y, int z) {
            return this.test(r.get(x + this.by[0], y + this.by[1], z + this.by[2]));
        }
    }

    static int[] offset(JsonObject o, String name) {
        if (!o.has(name)) {
            return new int[3];
        }
        JsonArray a = o.getAsJsonArray(name);
        return new int[] {a.get(0).getAsInt(), a.get(1).getAsInt(), a.get(2).getAsInt()};
    }

    /** Whether the block itself is one of some. */
    static Test blocks(final BlockSet set) {
        return new Test() {
            @Override
            public boolean test(Region r, int x, int y, int z) {
                return set.has(r.get(x, y, z));
            }
        };
    }

    static Test read(JsonElement json, final Features f) {
        JsonObject o = json.getAsJsonObject();
        String type = Features.type(o);
        final int[] at = offset(o, "offset");
        if (type.equals("true") || type.equals("unobstructed")) {
            return ALWAYS;
        }
        if (type.equals("all_of") || type.equals("any_of")) {
            final boolean all = type.equals("all_of");
            List<Test> list = new ArrayList<Test>();
            for (JsonElement e : o.getAsJsonArray("predicates")) {
                list.add(read(e, f));
            }
            final Test[] tests = list.toArray(new Test[0]);
            return new Test() {
                @Override
                public boolean test(Region r, int x, int y, int z) {
                    for (Test t : tests) {
                        if (t.test(r, x, y, z) != all) {
                            return !all;
                        }
                    }
                    return all;
                }
            };
        }
        if (type.equals("not")) {
            final Test inner = read(o.get("predicate"), f);
            return new Test() {
                @Override
                public boolean test(Region r, int x, int y, int z) {
                    return !inner.test(r, x, y, z);
                }
            };
        }
        if (type.equals("matching_blocks") || type.equals("matching_block_tag")) {
            final BlockSet set = type.equals("matching_blocks") ? new BlockSet(f.blocks.list(o.get("blocks"))) : f.blocks.blocks(o.get("tag").getAsString());
            return new OfState(o) {
                @Override
                boolean test(State s) {
                    return set.has(s);
                }
            };
        }
        if (type.equals("matching_fluids")) {
            return fluids(o, f);
        }
        if (type.equals("solid")) {
            return new OfState(o) {
                @Override
                boolean test(State s) {
                    return s.solid();
                }
            };
        }
        if (type.equals("replaceable")) {
            return new OfState(o) {
                @Override
                boolean test(State s) {
                    return s.replaceable();
                }
            };
        }
        if (type.equals("has_sturdy_face")) {
            final int side = Dir.of(o.get("direction").getAsString());
            return new OfState(o) {
                @Override
                boolean test(State s) {
                    return s.sturdy(side);
                }
            };
        }
        if (type.equals("matching_biomes")) {
            final Set<String> biomes = new HashSet<String>(f.biomes.list(o.get("biomes")));
            return new Test() {
                @Override
                public boolean test(Region r, int x, int y, int z) {
                    return biomes.contains(r.biome(x, y, z).id);
                }
            };
        }
        if (type.equals("would_survive")) {
            final State state = State.read(o.get("state"));
            return new Test() {
                @Override
                public boolean test(Region r, int x, int y, int z) {
                    return Survival.can(r, state, x + at[0], y + at[1], z + at[2]);
                }
            };
        }
        if (type.equals("inside_world_bounds")) {
            return new Test() {
                @Override
                public boolean test(Region r, int x, int y, int z) {
                    return !r.outside(y + at[1]);
                }
            };
        }
        return range(type, o, f);
    }

    private static Test range(String type, JsonObject o, Features f) {
        if (type.equals("height_range")) {
            final Anchor min = Anchor.read(o.get("min_inclusive"));
            final Anchor max = Anchor.read(o.get("max_inclusive"));
            return new Test() {
                @Override
                public boolean test(Region r, int x, int y, int z) {
                    return y >= min.y(r.minY, r.height, r.seaLevel) && y <= max.y(r.minY, r.height, r.seaLevel);
                }
            };
        }
        if (type.equals("below_heightmap")) {
            final int map = Heightmap.of(o.get("heightmap").getAsString());
            return new Test() {
                @Override
                public boolean test(Region r, int x, int y, int z) {
                    return y < r.top(map, x, z);
                }
            };
        }
        if (type.equals("volume_match")) {
            final int[] min = offset(o, "min");
            final int[] max = offset(o, "max");
            final Test inner = read(o.get("match"), f);
            return new Test() {
                @Override
                public boolean test(Region r, int x, int y, int z) {
                    for (int dx = min[0]; dx <= max[0]; dx++) {
                        for (int dz = min[2]; dz <= max[2]; dz++) {
                            for (int dy = min[1]; dy <= max[1]; dy++) {
                                if (!inner.test(r, x + dx, y + dy, z + dz)) {
                                    return false;
                                }
                            }
                        }
                    }
                    return true;
                }
            };
        }
        throw new IllegalArgumentException("no such block predicate: " + type);
    }

    private static Test fluids(JsonObject o, Features f) {
        final Set<String> fluids = new HashSet<String>();
        for (String id : f.fluids.list(o.get("fluids"))) {
            fluids.add(id.replace(":flowing_", ":"));
        }
        JsonObject state = o.has("state") ? o.getAsJsonObject("state") : new JsonObject();
        final String source = state.has("source") ? state.get("source").getAsString() : null;
        int low = 0;
        int high = 8;
        JsonElement level = state.get("level");
        if (level != null && level.isJsonPrimitive()) {
            low = level.getAsInt();
            high = low;
        } else if (level != null) {
            for (Map.Entry<String, JsonElement> e : level.getAsJsonObject().entrySet()) {
                if (e.getKey().equals("min")) {
                    low = e.getValue().getAsInt();
                } else if (e.getKey().equals("max")) {
                    high = e.getValue().getAsInt();
                }
            }
        }
        final int min = low;
        final int max = high;
        final boolean asks = source != null || level != null;
        return new OfState(o) {
            @Override
            boolean test(State s) {
                if (!fluids.contains(s.fluid)) {
                    return false;
                }
                return !asks || !s.dry() && (source == null || source.equals(String.valueOf(s.source()))) && s.fluidAmount >= min && s.fluidAmount <= max;
            }
        };
    }
}
