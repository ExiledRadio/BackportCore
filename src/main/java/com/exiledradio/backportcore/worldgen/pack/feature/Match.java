package com.exiledradio.backportcore.worldgen.pack.feature;

import com.exiledradio.backportcore.util.ResourceIds;
import com.exiledradio.backportcore.worldgen.pack.block.BlockSet;
import com.exiledradio.backportcore.worldgen.pack.block.State;
import com.exiledradio.backportcore.worldgen.pack.density.Fns;
import com.exiledradio.backportcore.worldgen.pack.noise.Rng;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/** What an ore may replace: a {@code rule_test} of a pack. */
abstract class Match {
    abstract boolean test(State s, int y, Rng random);

    static Match read(JsonElement json, Features f) {
        JsonObject o = json.getAsJsonObject();
        String type = o.get("predicate_type").getAsString().replace("minecraft:", "");
        final float chance = o.has("probability") ? o.get("probability").getAsFloat() : 2.0F;
        if (type.equals("always_true")) {
            return new Match() {
                @Override
                boolean test(State s, int y, Rng random) {
                    return true;
                }
            };
        }
        if (type.equals("tag_match") || type.equals("block_match") || type.equals("random_block_match")) {
            final BlockSet set = type.equals("tag_match") ? f.blocks.blocks(o.get("tag").getAsString())
                    : new BlockSet(Collections.singleton(ResourceIds.full(o.get("block").getAsString())));
            return new Match() {
                @Override
                boolean test(State s, int y, Rng random) {
                    return set.has(s) && (chance > 1.0F || random.nextFloat() < chance);
                }
            };
        }
        if (type.equals("blockstate_match") || type.equals("random_blockstate_match")) {
            final State state = State.read(o.get("block_state"));
            return new Match() {
                @Override
                boolean test(State s, int y, Rng random) {
                    return s == state && (chance > 1.0F || random.nextFloat() < chance);
                }
            };
        }
        if (type.equals("height_match")) {
            final int min = o.get("min_inclusive").getAsInt();
            final int max = o.get("max_inclusive").getAsInt();
            return new Match() {
                @Override
                boolean test(State s, int y, Rng random) {
                    return min <= y && y <= max;
                }
            };
        }
        if (type.equals("not")) {
            final Match inner = read(o.get("rule"), f);
            return new Match() {
                @Override
                boolean test(State s, int y, Rng random) {
                    return !inner.test(s, y, random);
                }
            };
        }
        if (type.equals("all_of") || type.equals("any_of")) {
            final boolean all = type.equals("all_of");
            final List<Match> rules = new ArrayList<Match>();
            for (JsonElement e : o.getAsJsonArray("rules")) {
                rules.add(read(e, f));
            }
            return new Match() {
                @Override
                boolean test(State s, int y, Rng random) {
                    for (Match m : rules) {
                        if (m.test(s, y, random) != all) {
                            return !all;
                        }
                    }
                    return all;
                }
            };
        }
        throw new IllegalArgumentException("no such rule test: " + type);
    }
}
