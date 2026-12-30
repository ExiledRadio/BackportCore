package com.exiledradio.backportcore.worldgen.pack.world;

import com.exiledradio.backportcore.util.ResourceIds;
import com.exiledradio.backportcore.worldgen.pack.biome.PackBiome;
import com.exiledradio.backportcore.worldgen.pack.block.BlockSet;
import com.exiledradio.backportcore.worldgen.pack.block.State;
import com.exiledradio.backportcore.worldgen.pack.feature.Features;
import com.exiledradio.backportcore.worldgen.pack.gen.PackData;
import com.exiledradio.backportcore.worldgen.pack.gen.Tags;
import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;

import java.util.ArrayList;
import java.util.List;

/** The {@code settings} of a {@code minecraft:flat} generator. */
final class Flat {
    private static final int STEPS = 11;
    private static final int LAKES = 1;
    private static final int UNDERGROUND_STRUCTURES = 3;
    private static final int SURFACE_STRUCTURES = 4;
    private static final int TOP_LAYER = 10;

    final State[] layers;
    final String biome;
    private final boolean lakes;
    private final boolean features;

    Flat(JsonObject o, PackData data) {
        List<State> all = new ArrayList<State>();
        for (JsonElement e : o.getAsJsonArray("layers")) {
            JsonObject layer = e.getAsJsonObject();
            State state = layer.has("block") ? State.of(layer.get("block").getAsString()) : State.AIR;
            for (int i = layer.get("height").getAsInt(); i > 0; i--) {
                all.add(state);
            }
        }
        this.layers = all.toArray(new State[0]);
        this.lakes = flag(o, "lakes");
        this.features = flag(o, "features");
        String biome = o.has("biome") ? o.get("biome").getAsString() : "minecraft:plains";
        this.biome = data.json("biome", ResourceIds.full(biome)) == null ? "minecraft:plains" : biome;
    }

    private static boolean flag(JsonObject o, String name) {
        return o.has(name) && o.get(name).isJsonPrimitive() && o.get(name).getAsBoolean();
    }

    /** Its biome with only what the settings let grow; layers a player could walk through are laid last, as a feature. */
    void adjust(PackBiome biome, Features features, PackData data) {
        JsonArray steps = new JsonArray();
        for (int i = 0; i < STEPS; i++) {
            steps.add(new JsonArray());
        }
        if (this.lakes) {
            steps.get(LAKES).getAsJsonArray().add("minecraft:lake_lava_underground");
            steps.get(LAKES).getAsJsonArray().add("minecraft:lake_lava_surface");
        }
        boolean empty = true;
        for (State s : this.layers) {
            empty &= s.block.equals("minecraft:air");
        }
        if (this.features && (!empty || biome.id.equals("minecraft:the_void")) && biome.json.has("features")) {
            JsonArray own = biome.json.getAsJsonArray("features");
            for (int i = 0; i < own.size(); i++) {
                if (i >= STEPS) {
                    steps.add(new JsonArray());
                }
                if (i != UNDERGROUND_STRUCTURES && i != SURFACE_STRUCTURES && !(this.lakes && i == LAKES)) {
                    JsonElement list = own.get(i);
                    if (list.isJsonArray()) {
                        steps.get(i).getAsJsonArray().addAll(list.getAsJsonArray());
                    } else {
                        for (String id : features.placedIds(list)) {
                            steps.get(i).getAsJsonArray().add(id);
                        }
                    }
                }
            }
        }
        BlockSet body = new Tags(data, "block").blocks("minecraft:blocks_motion_in_heightmap");
        for (int i = 0; i < this.layers.length; i++) {
            State s = this.layers[i];
            if (s.dry() && !body.has(s)) {
                this.layers[i] = null;
                JsonObject fill = new JsonObject();
                fill.addProperty("type", "minecraft:fill_layer");
                fill.addProperty("height", i);
                fill.addProperty("state", s.toString());
                JsonObject placed = new JsonObject();
                placed.add("feature", fill);
                placed.add("placement", new JsonArray());
                steps.get(TOP_LAYER).getAsJsonArray().add(placed);
            }
        }
        features.put(biome, steps);
    }
}
