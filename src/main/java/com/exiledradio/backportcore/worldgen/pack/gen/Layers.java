package com.exiledradio.backportcore.worldgen.pack.gen;

import com.exiledradio.backportcore.util.ResourceIds;
import com.exiledradio.backportcore.worldgen.pack.density.Fns;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;

import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/** A world's packs over 26.4's own data. A file's older folder is read as today's. */
public final class Layers implements PackData {
    private final List<Layer> layers = new ArrayList<Layer>();
    private final Map<String, List<String>> packs = new HashMap<String, List<String>>();
    private final Map<String, JsonElement> known = new HashMap<String, JsonElement>();

    /** @param packs the lowest first */
    public Layers(List<? extends Layer> packs) {
        this.layers.add(Vanilla.get());
        this.layers.addAll(packs);
    }

    private static String[] names(String folder) {
        if (folder.equals("worldgen/feature") || folder.equals("worldgen/carver")) {
            return new String[] {folder, "worldgen/configured_" + folder.substring(9)};
        }
        if (folder.equals("tags/block") || folder.equals("tags/fluid") || folder.equals("tags/item") || folder.equals("tags/entity_type")) {
            return new String[] {folder, folder + "s"};
        }
        return new String[] {folder};
    }

    @Override
    public JsonElement json(String folder, String id) {
        return this.other("worldgen/" + folder, id);
    }

    @Override
    public synchronized JsonElement other(String folder, String id) {
        String full = ResourceIds.full(id);
        String key = folder + ' ' + full;
        if (this.known.containsKey(key)) {
            return this.known.get(key);
        }
        JsonElement out = null;
        for (int i = this.layers.size() - 1; i >= 0 && out == null; i--) {
            out = in(this.layers.get(i), folder, full);
            if (out == null && hides(this.layers.get(i), folder, full)) {
                break;
            }
        }
        this.known.put(key, out);
        return out;
    }

    private JsonElement in(Layer layer, String folder, String id) {
        int colon = id.indexOf(':');
        for (String name : names(folder)) {
            JsonElement out = layer.json(id.substring(0, colon), name, id.substring(colon + 1));
            if (out != null) {
                if (layer.format() > 0 && (folder.equals("worldgen/placed_feature") || folder.equals("worldgen/feature"))) {
                    this.meant(out, layer.format());
                }
                return out;
            }
        }
        return null;
    }

    /**
     * What a pack places where it says is what the name meant in the version it was made for: 1.21's
     * {@code minecraft:flower_default} is a patch, today's one flower.
     */
    private void meant(JsonElement json, int format) {
        if (json.isJsonArray()) {
            for (JsonElement e : json.getAsJsonArray()) {
                this.meant(e, format);
            }
        } else if (json.isJsonObject()) {
            JsonObject o = json.getAsJsonObject();
            JsonElement f = o.get("feature");
            if (f != null && f.isJsonPrimitive() && o.has("placement")) {
                String id = ResourceIds.full(f.getAsString());
                String then = id.startsWith("minecraft:") && !this.packed("worldgen/feature").contains(id) ? Vanilla.get().meant(id.substring(10), format)
                        : null;
                if (then != null) {
                    o.addProperty("feature", then);
                }
            }
            for (Map.Entry<String, JsonElement> e : o.entrySet()) {
                this.meant(e.getValue(), format);
            }
        }
    }

    private static boolean hides(Layer layer, String folder, String id) {
        int colon = id.indexOf(':');
        for (String name : names(folder)) {
            if (layer.hides(id.substring(0, colon), name + "/" + id.substring(colon + 1) + ".json")) {
                return true;
            }
        }
        return false;
    }

    @Override
    public List<JsonElement> tags(String kind, String id) {
        List<JsonElement> out = new ArrayList<JsonElement>();
        for (Layer layer : this.layers) {
            if (hides(layer, "tags/" + kind, ResourceIds.full(id))) {
                out.clear();
            }
            JsonElement file = in(layer, "tags/" + kind, ResourceIds.full(id));
            if (file != null) {
                out.add(file);
            }
        }
        return out;
    }

    @Override
    public List<String> ids(String folder) {
        return this.all("worldgen/" + folder, 0);
    }

    /** The ids of a folder outside {@code worldgen} too. */
    public List<String> all(String folder) {
        return this.all(folder, 0);
    }

    /** The ids the packs have files of, 26.4's own left out. */
    public synchronized List<String> packed(String folder) {
        List<String> out = this.packs.get(folder);
        if (out == null) {
            out = Collections.unmodifiableList(this.all(folder, 1));
            this.packs.put(folder, out);
        }
        return out;
    }

    private List<String> all(String folder, int from) {
        Set<String> out = new LinkedHashSet<String>();
        for (Layer layer : this.layers.subList(from, this.layers.size())) {
            out.removeIf(id -> hides(layer, folder, id));
            for (String name : names(folder)) {
                out.addAll(layer.ids(name));
            }
        }
        return new ArrayList<String>(out);
    }
}
