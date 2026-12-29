package com.exiledradio.backportcore.worldgen.pack.gen;

import com.exiledradio.backportcore.util.ResourceIds;
import com.exiledradio.backportcore.worldgen.pack.block.BlockSet;
import com.exiledradio.backportcore.worldgen.pack.density.Fns;
import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;

import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/** The tags of one kind of thing, put together from every pack. */
public final class Tags {
    private final PackData data;
    private final String kind;
    private final Map<String, Set<String>> known = new HashMap<String, Set<String>>();
    private final Map<String, BlockSet> sets = new HashMap<String, BlockSet>();

    public Tags(PackData data, String kind) {
        this.data = data;
        this.kind = kind;
    }

    /** What a tag holds, in order. An unknown tag holds nothing. */
    public synchronized Set<String> get(String id) {
        return this.get(ResourceIds.full(id), new HashSet<String>());
    }

    private Set<String> get(String id, Set<String> open) {
        Set<String> out = this.known.get(id);
        if (out != null) {
            return out;
        }
        if (!open.add(id)) {
            return Collections.emptySet();
        }
        out = new LinkedHashSet<String>();
        for (JsonElement file : this.data.tags(this.kind, id)) {
            JsonObject o = file.getAsJsonObject();
            if (o.has("replace") && o.get("replace").getAsBoolean()) {
                out.clear();
            }
            JsonArray values = o.getAsJsonArray("values");
            if (values != null) {
                for (JsonElement v : values) {
                    String name = v.isJsonObject() ? v.getAsJsonObject().get("id").getAsString() : v.getAsString();
                    if (name.startsWith("#")) {
                        out.addAll(this.get(ResourceIds.full(name.substring(1)), open));
                    } else {
                        out.add(ResourceIds.full(name));
                    }
                }
            }
        }
        open.remove(id);
        this.known.put(id, out);
        return out;
    }

    /** A tag of blocks, quick to ask. */
    public synchronized BlockSet blocks(String tag) {
        String id = ResourceIds.full(tag);
        BlockSet out = this.sets.get(id);
        if (out == null) {
            out = new BlockSet(this.get(id));
            this.sets.put(id, out);
        }
        return out;
    }

    /** Reads {@code "a"}, {@code "#tag"} or a list of either into the things it means, in order. */
    public List<String> list(JsonElement json) {
        LinkedHashSet<String> out = new LinkedHashSet<String>();
        if (json != null && !json.isJsonNull()) {
            if (json.isJsonArray()) {
                for (JsonElement e : json.getAsJsonArray()) {
                    this.add(out, e.getAsString());
                }
            } else {
                this.add(out, json.getAsString());
            }
        }
        return new ArrayList<String>(out);
    }

    private void add(Set<String> out, String name) {
        if (name.startsWith("#")) {
            out.addAll(this.get(name.substring(1)));
        } else {
            out.add(ResourceIds.full(name));
        }
    }
}
