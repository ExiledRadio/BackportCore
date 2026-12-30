package com.exiledradio.backportcore.worldgen.pack.feature;

import com.exiledradio.backportcore.worldgen.pack.biome.PackBiome;
import com.exiledradio.backportcore.worldgen.pack.block.Dir;
import com.exiledradio.backportcore.worldgen.pack.block.Pos;
import com.exiledradio.backportcore.worldgen.pack.block.State;
import com.exiledradio.backportcore.worldgen.pack.gen.Numbers;
import com.exiledradio.backportcore.worldgen.pack.noise.Noise;
import com.exiledradio.backportcore.worldgen.pack.noise.Octaves;
import com.exiledradio.backportcore.worldgen.pack.noise.Rng;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;

import java.util.ArrayList;
import java.util.List;

/** Picks the block for a place: a {@code block_state_provider} of a pack. */
public abstract class Chooser {

    /** The block for a place; the one already there when this has none for it. */
    public final State get(Region r, Rng random, Pos at) {
        State s = this.find(r, random, at);
        return s == null ? r.get(at) : s;
    }

    /** The same, but null when this has none. */
    public abstract State find(Region r, Rng random, Pos at);

    public static Chooser of(final State state) {
        return new Chooser() {
            @Override
            public State find(Region r, Rng random, Pos at) {
                return state;
            }
        };
    }

    private abstract static class Noisy extends Chooser {
        private final Noise noise;
        private final double scale;

        Noisy(JsonObject o) {
            this.noise = noise(o, "noise");
            this.scale = (double) o.get("scale").getAsFloat();
        }

        final float value(Pos p) {
            return this.noise.get((double) p.x * this.scale, (double) p.y * this.scale, (double) p.z * this.scale);
        }
    }

    private static Noise noise(JsonObject o, String name) {
        return Octaves.read(o.getAsJsonObject(name)).create(new Rng.Decor(new Rng.Legacy(o.get("seed").getAsLong())));
    }

    private static State byNoise(List<State> states, float noise) {
        float at = Math.min(Math.max((1.0F + noise) / 2.0F, 0.0F), 0.9999F);
        return states.get((int) (at * (float) states.size()));
    }

    static <T> T pick(List<T> list, Rng random) {
        return list.get(random.nextInt(list.size()));
    }

    private static List<State> states(JsonObject o, String name) {
        List<State> out = new ArrayList<State>();
        for (JsonElement e : o.getAsJsonArray(name)) {
            out.add(State.read(e));
        }
        return out;
    }

    static Chooser read(JsonElement json, final Features f) {
        if (json.isJsonPrimitive()) {
            return f.chooser(json.getAsString());
        }
        final JsonObject o = json.getAsJsonObject();
        if (!o.has("type")) {
            // Disks of 1.19 to 1.21 have rules without a type.
            return o.has("fallback") ? rules(o, f) : of(State.read(json));
        }
        // The names of before 26.1 end in _state_provider or _provider.
        String type = Features.type(o);
        type = type.endsWith("_provider") ? type.substring(0, type.length() - 9) : type;
        type = type.endsWith("_state") ? type.substring(0, type.length() - 6) : type;
        if (type.equals("simple")) {
            return of(State.read(o.get("state")));
        }
        if (type.equals("weighted")) {
            final Weights<State> list = new Weights<State>();
            for (JsonElement e : o.getAsJsonArray("entries")) {
                list.add(State.read(e.getAsJsonObject().get("data")), e.getAsJsonObject());
            }
            return new Chooser() {
                @Override
                public State find(Region r, Rng random, Pos at) {
                    return list.pick(random);
                }
            };
        }
        if (type.equals("noise")) {
            final List<State> states = states(o, "states");
            return new Noisy(o) {
                @Override
                public State find(Region r, Rng random, Pos at) {
                    return byNoise(states, this.value(at));
                }
            };
        }
        if (type.equals("dual_noise")) {
            return dual(o);
        }
        if (type.equals("noise_threshold")) {
            final List<State> low = states(o, "low_states");
            final List<State> high = states(o, "high_states");
            final State own = State.read(o.get("default_state"));
            final double threshold = (double) o.get("threshold").getAsFloat();
            final float chance = o.get("high_chance").getAsFloat();
            return new Noisy(o) {
                @Override
                public State find(Region r, Rng random, Pos at) {
                    if ((double) this.value(at) < threshold) {
                        return pick(low, random);
                    }
                    return random.nextFloat() < chance ? pick(high, random) : own;
                }
            };
        }
        if (type.equals("rule_based")) {
            return rules(o, f);
        }
        if (type.equals("random_block")) {
            final List<String> blocks = f.blocks.list(o.get("blocks"));
            return new Chooser() {
                @Override
                public State find(Region r, Rng random, Pos at) {
                    return blocks.isEmpty() ? null : State.of(pick(blocks, random));
                }
            };
        }
        return changed(type, o, f);
    }

    /** The ones that change what another picked. */
    private static Chooser changed(String type, JsonObject o, Features f) {
        if (type.equals("randomized_int")) {
            final Chooser source = read(o.get("source"), f);
            final String property = o.get("property").getAsString();
            final Numbers.Whole values = Numbers.whole(o.get("values"));
            return new Chooser() {
                @Override
                public State find(Region r, Rng random, Pos at) {
                    State s = source.get(r, random, at);
                    return s.has(property) ? s.with(property, String.valueOf(values.pick(random))) : s;
                }
            };
        }
        if (type.equals("rotated_block") || type.equals("rotated")) {
            final Chooser source = read(o.get("state"), f);
            final int given = o.has("direction") ? Dir.of(o.get("direction").getAsString()) : -1;
            return new Chooser() {
                @Override
                public State find(Region r, Rng random, Pos at) {
                    int dir = given >= 0 ? given : Dir.random(random);
                    return source.get(r, random, at).with("axis", Dir.axis(dir)).with("facing", Dir.name(dir));
                }
            };
        }
        if (type.equals("copy_properties")) {
            final Chooser source = read(o.get("source"), f);
            return new Chooser() {
                @Override
                public State find(Region r, Rng random, Pos at) {
                    return source.get(r, random, at).like(r.get(at));
                }
            };
        }
        if (type.equals("plain_flower") || type.equals("forest_flower")) {
            return flowers(type.equals("forest_flower"));
        }
        throw new IllegalArgumentException("no such block state provider: " + type);
    }

    /** The flowers of plains and of flower forests before 1.18, which had them in its code. */
    private static Chooser flowers(final boolean forest) {
        final List<State> low = named("orange_tulip", "red_tulip", "pink_tulip", "white_tulip");
        final List<State> high = named("poppy", "azure_bluet", "oxeye_daisy", "cornflower");
        final List<State> all = named("dandelion", "poppy", "allium", "azure_bluet", "red_tulip", "orange_tulip", "white_tulip", "pink_tulip",
                "oxeye_daisy", "cornflower", "lily_of_the_valley");
        return new Chooser() {
            @Override
            public State find(Region r, Rng random, Pos at) {
                double scale = forest ? 48.0 : 200.0;
                double noise = (double) PackBiome.info().get((double) at.x / scale, (double) at.z / scale);
                if (forest) {
                    return all.get((int) (Math.max(0.0, Math.min((1.0 + noise) / 2.0, 0.9999)) * (double) all.size()));
                }
                return noise < -0.8 ? pick(low, random) : random.nextInt(3) > 0 ? pick(high, random) : all.get(0);
            }
        };
    }

    private static List<State> named(String... names) {
        List<State> out = new ArrayList<State>();
        for (String n : names) {
            out.add(State.of("minecraft:" + n));
        }
        return out;
    }

    private static Chooser dual(JsonObject o) {
        JsonElement variety = o.get("variety");
        final double min;
        final double max;
        if (variety.isJsonPrimitive()) {
            min = variety.getAsInt();
            max = min + 1.0;
        } else if (variety.isJsonArray()) {
            min = variety.getAsJsonArray().get(0).getAsInt();
            max = variety.getAsJsonArray().get(1).getAsInt() + 1;
        } else {
            min = variety.getAsJsonObject().get("min_inclusive").getAsInt();
            max = variety.getAsJsonObject().get("max_inclusive").getAsInt() + 1;
        }
        final List<State> states = states(o, "states");
        final float scale = o.get("slow_scale").getAsFloat();
        final Noise slow = noise(o, "slow_noise");
        return new Noisy(o) {
            private float slow(int x, int y, int z) {
                return slow.get((double) ((float) x * scale), (double) ((float) y * scale), (double) ((float) z * scale));
            }

            @Override
            public State find(Region r, Rng random, Pos at) {
                double part = ((double) this.slow(at.x, at.y, at.z) + 1.0) / 2.0;
                int n = (int) (part < 0.0 ? min : part > 1.0 ? max : min + part * (max - min));
                List<State> some = new ArrayList<State>(n);
                for (int i = 0; i < n; i++) {
                    some.add(byNoise(states, this.slow(at.x + i * 54545, at.y, at.z + i * 34234)));
                }
                return byNoise(some, this.value(at));
            }
        };
    }

    private static Chooser rules(JsonObject o, Features f) {
        final Chooser fallback = o.has("fallback") ? read(o.get("fallback"), f) : null;
        final List<Test> tests = new ArrayList<Test>();
        final List<Chooser> then = new ArrayList<Chooser>();
        for (JsonElement e : o.getAsJsonArray("rules")) {
            tests.add(Test.read(e.getAsJsonObject().get("if_true"), f));
            then.add(read(e.getAsJsonObject().get("then"), f));
        }
        return new Chooser() {
            @Override
            public State find(Region r, Rng random, Pos at) {
                for (int i = 0; i < tests.size(); i++) {
                    if (tests.get(i).test(r, at)) {
                        State s = then.get(i).find(r, random, at);
                        if (s != null) {
                            return s;
                        }
                    }
                }
                return fallback == null ? null : fallback.find(r, random, at);
            }
        };
    }
}
