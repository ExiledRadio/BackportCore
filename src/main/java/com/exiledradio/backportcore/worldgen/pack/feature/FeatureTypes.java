package com.exiledradio.backportcore.worldgen.pack.feature;

import com.exiledradio.backportcore.worldgen.pack.block.Pos;
import com.exiledradio.backportcore.worldgen.pack.noise.Rng;
import com.google.gson.JsonObject;

/** Reads a feature by its type, today's or that of any version since 1.16.2. */
final class FeatureTypes {

    private FeatureTypes() {
    }

    static Feature read(JsonObject json, Features f) {
        String type = Features.type(json);
        // Before 26.3 a feature kept its settings one level down.
        JsonObject o = json.has("config") && json.get("config").isJsonObject() ? json.getAsJsonObject("config") : json;
        // First the forms only older versions had, some under a name today's has too.
        Feature out = Former.read(type, o, f);
        out = out == null ? Basics.read(type, o, f) : out;
        out = out == null ? Ores.read(type, o, f) : out;
        out = out == null ? Growing.read(type, o, f) : out;
        out = out == null ? Caves.read(type, o, f) : out;
        out = out == null ? Ends.read(type, o, f) : out;
        out = out == null ? Ice.read(type, o, f) : out;
        out = out == null ? Crevasse.read(type, o, f) : out;
        out = out == null ? Corals.read(type, o, f) : out;
        out = out == null ? Builds.read(type, o, f) : out;
        return out == null ? unknown(type) : out;
    }

    /** Another mod's, or a newer version's: the pack works without it. */
    private static Feature unknown(final String type) {
        return new Feature() {
            @Override
            public boolean place(Region r, Rng random, Pos at) {
                throw new IllegalArgumentException("no such feature: " + type);
            }
        };
    }
}
