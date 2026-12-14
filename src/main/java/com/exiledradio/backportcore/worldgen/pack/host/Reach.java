package com.exiledradio.backportcore.worldgen.pack.host;

import com.exiledradio.backportcore.worldgen.pack.block.BlockTable;
import com.exiledradio.backportcore.worldgen.pack.density.Fns;
import com.exiledradio.backportcore.worldgen.pack.gen.Layers;
import com.google.gson.JsonElement;

import java.util.ArrayDeque;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashSet;
import java.util.Map;
import java.util.Set;

/** Every file a dimension's generator leads to, by the names in each: whether a pack has any of them, and the blocks they name. */
final class Reach {
    private static final String[] FOLDERS = {"worldgen/noise_settings", "worldgen/density_function", "worldgen/noise", "worldgen/material_rule",
            "worldgen/material_condition", "worldgen/biome", "worldgen/placed_feature", "worldgen/feature", "worldgen/carver",
            "worldgen/block_state_provider", "worldgen/multi_noise_biome_source_parameter_list"};

    private final Layers data;
    private final Map<String, Set<String>> packed = new HashMap<String, Set<String>>();
    private final Set<String> seen = new HashSet<String>();
    private final ArrayDeque<JsonElement> open = new ArrayDeque<JsonElement>();
    /** Today's names of the blocks. */
    final Set<String> blocks = new LinkedHashSet<String>();
    /** The first file of a pack it came to, or null. */
    String pack;

    Reach(Layers data) {
        this.data = data;
        for (String folder : FOLDERS) {
            this.packed.put(folder, new HashSet<String>(data.packed(folder)));
        }
    }

    Reach from(JsonElement json) {
        this.open.add(json);
        while (!this.open.isEmpty()) {
            this.look(this.open.poll());
        }
        return this;
    }

    /** A file by its own name. */
    Reach file(String folder, String id) {
        this.name(folder, id);
        while (!this.open.isEmpty()) {
            this.look(this.open.poll());
        }
        return this;
    }

    private void look(JsonElement e) {
        if (e.isJsonObject()) {
            for (Map.Entry<String, JsonElement> m : e.getAsJsonObject().entrySet()) {
                this.look(m.getValue());
            }
        } else if (e.isJsonArray()) {
            for (JsonElement m : e.getAsJsonArray()) {
                this.look(m);
            }
        } else if (e.isJsonPrimitive() && e.getAsJsonPrimitive().isString()) {
            String s = e.getAsString();
            if (s.isEmpty() || s.length() > 200 || s.charAt(0) == '#' || s.indexOf(' ') >= 0) {
                return;
            }
            String id = Fns.id(s);
            if (!this.seen.add(id)) {
                return;
            }
            if (BlockTable.knows(id)) {
                this.blocks.add(id);
            }
            for (String folder : FOLDERS) {
                this.name(folder, id);
            }
        }
    }

    private void name(String folder, String id) {
        if (!this.seen.add(folder + ' ' + id)) {
            return;
        }
        JsonElement file = this.data.other(folder, id);
        if (file == null) {
            return;
        }
        if (this.pack == null && this.packed.get(folder).contains(id)) {
            this.pack = folder + '/' + id;
        }
        this.open.add(file);
    }
}
