package com.exiledradio.backportcore.worldgen.pack.feature;

import com.exiledradio.backportcore.worldgen.pack.block.Pos;
import com.exiledradio.backportcore.worldgen.pack.noise.Rng;
import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonPrimitive;

import java.util.Map;

/**
 * Types older versions had and today's game does without. Those that only changed their name or their settings are
 * written anew and read as today's; the others are in {@link FormerPlants} and {@link FormerRocks}.
 */
final class Former {

    private Former() {
    }

    static Feature read(String type, JsonObject o, Features f) {
        if (type.equals("decorated")) {
            return decorated(o, f);
        }
        if (type.equals("emerald_ore")) {
            // Up to 1.16: one block, told by its state.
            JsonObject rule = new JsonObject();
            rule.addProperty("predicate_type", "minecraft:block_match");
            rule.addProperty("block", name(o.get("target")));
            JsonObject target = new JsonObject();
            target.add("target", rule);
            target.add("state", o.get("state"));
            JsonArray list = new JsonArray();
            list.add(target);
            return typed("replace_single_block", "targets", list, new JsonObject(), f);
        }
        if (type.equals("no_surface_ore")) {
            return typed("scattered_ore", "discard_chance_on_air_exposure", new JsonPrimitive(1.0F), o, f);
        }
        if (type.equals("forest_rock")) {
            return typed("block_blob", "can_place_on", matching("#minecraft:forest_rock_can_place_on"), o, f);
        }
        if (type.equals("glow_lichen")) {
            JsonArray on = new JsonArray();
            for (JsonElement e : o.getAsJsonArray("can_be_placed_on")) {
                on.add(new JsonPrimitive(name(e)));
            }
            return typed("multiface_growth", "can_be_placed_on", on, o, f);
        }
        Feature out = FormerPlants.read(type, o, f);
        return out == null ? FormerRocks.read(type, o, f) : out;
    }

    /** Reads a feature as one of another type, with its settings and one more. */
    private static Feature typed(String type, String key, JsonElement value, JsonObject o, Features f) {
        JsonObject out = new JsonObject();
        for (Map.Entry<String, JsonElement> e : o.entrySet()) {
            out.add(e.getKey(), e.getValue());
        }
        out.addProperty("type", type);
        out.add(key, value);
        return FeatureTypes.read(out, f);
    }

    /** The block of a state, or a name as it is. */
    static String name(JsonElement state) {
        if (state.isJsonPrimitive()) {
            return state.getAsString();
        }
        JsonObject o = state.getAsJsonObject();
        return (o.has("id") ? o.get("id") : o.get("Name")).getAsString();
    }

    private static JsonObject matching(String name) {
        JsonObject o = new JsonObject();
        o.addProperty("type", "minecraft:matching_blocks");
        o.addProperty("blocks", name);
        return o;
    }

    /** The test for a block, or with {@code #} a tag of them. */
    static Test blocks(Features f, String name) {
        return Test.read(matching(name), f);
    }

    /** Up to 1.17: a feature and one step to its place, where today's placed features have a list of steps. */
    private static Feature decorated(JsonObject o, Features f) {
        final Placed placed = new Placed(null, f.feature(o.get("feature")), FormerSteps.read(o.getAsJsonObject("decorator")));
        return new Feature() {
            @Override
            public boolean place(Region r, Rng random, Pos at) {
                return placed.place(r, random, at);
            }
        };
    }
}
