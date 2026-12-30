package com.exiledradio.backportcore.worldgen.pack.feature;

import com.exiledradio.backportcore.util.ResourceIds;
import com.exiledradio.backportcore.worldgen.pack.biome.PackBiome;
import com.exiledradio.backportcore.worldgen.pack.block.Pos;
import com.exiledradio.backportcore.worldgen.pack.density.Fns;
import com.exiledradio.backportcore.worldgen.pack.gen.PackData;
import com.exiledradio.backportcore.worldgen.pack.gen.Tags;
import com.exiledradio.backportcore.worldgen.pack.gen.Vanilla;
import com.exiledradio.backportcore.worldgen.pack.noise.Rng;
import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;

import java.util.ArrayList;
import java.util.Collection;
import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

/** Every feature of a world's packs, read when first asked for. */
public final class Features {
    private static final Logger LOGGER = LogManager.getLogger("Backport Core");
    /** In place of one that can't be read. */
    private static final Feature NOTHING = new Feature() {
        @Override
        public boolean place(Region r, Rng random, Pos at) {
            return false;
        }
    };

    public final PackData data;
    public final Tags blocks;
    public final Tags fluids;
    public final Tags biomes;
    private final Tags features;
    private final Tags placed;
    /** The packs' structure templates; without it features made of them place nothing. Set by the host. */
    public volatile Templates templates;

    private final Map<String, Placed> placedById = new HashMap<String, Placed>();
    private final Map<String, Feature> featuresById = new HashMap<String, Feature>();
    private final Map<String, Chooser> choosersById = new HashMap<String, Chooser>();
    private final Map<PackBiome, List<List<Placed>>> byBiome = new IdentityHashMap<PackBiome, List<List<Placed>>>();
    private final Map<PackBiome, Set<Placed>> all = new IdentityHashMap<PackBiome, Set<Placed>>();

    public Features(PackData data) {
        this.data = data;
        this.blocks = new Tags(data, "block");
        this.fluids = new Tags(data, "fluid");
        this.biomes = new Tags(data, "worldgen/biome");
        this.features = new Tags(data, "worldgen/feature");
        this.placed = new Tags(data, "worldgen/placed_feature");
    }

    /** A {@code type} without {@code minecraft:}. */
    static String type(JsonObject o) {
        String id = ResourceIds.full(o.get("type").getAsString());
        return id.startsWith("minecraft:") ? id.substring(10) : id;
    }

    private JsonElement file(String folder, String id) {
        JsonElement json = this.data.json(folder, id);
        if (json == null) {
            throw new IllegalArgumentException("no " + folder + " called " + id);
        }
        return json;
    }

    /** Wraps what goes wrong inside a file with its name. */
    private static RuntimeException in(String folder, String id, RuntimeException e) {
        return new IllegalArgumentException(folder + " " + id + ": " + (e.getMessage() == null ? e.toString() : e.getMessage()), e);
    }

    public synchronized Placed placed(String name) {
        String id = ResourceIds.full(name);
        Placed out = this.placedById.get(id);
        if (out == null) {
            try {
                // Before 1.18 biomes and selectors named the feature itself.
                boolean bare = this.data.json("placed_feature", id) == null && this.data.json("feature", id) != null;
                String then = bare && id.startsWith("minecraft:") ? Vanilla.get().decorated(id.substring(10)) : null;
                out = bare ? new Placed(id, this.feature(then == null ? id : then), new ArrayList<Placement>())
                        : this.placed(this.file("placed_feature", id).getAsJsonObject(), id);
            } catch (RuntimeException e) {
                // The pack's dimension goes on without it.
                LOGGER.error("Data packs: placed feature {} is left out: {}", id, e.getMessage() == null ? e.toString() : e.getMessage());
                out = new Placed(id, NOTHING, new ArrayList<Placement>());
            }
            this.placedById.put(id, out);
        }
        return out;
    }

    private Placed placed(JsonObject o, String id) {
        List<Placement> steps = new ArrayList<Placement>();
        if (o.has("type") && !o.has("placement")) {
            return new Placed(id, FeatureTypes.read(o, this), steps);
        }
        for (JsonElement e : o.getAsJsonArray("placement")) {
            steps.add(Placement.read(e, this));
        }
        return new Placed(id, this.feature(o.get("feature")), steps);
    }

    /** A placed feature by name, or one written in place. */
    Placed placed(JsonElement json) {
        return json.isJsonPrimitive() ? this.placed(json.getAsString()) : this.placed(json.getAsJsonObject(), null);
    }

    /** A name, a tag or a list of placed features. */
    List<Placed> placedList(JsonElement json) {
        List<Placed> out = new ArrayList<Placed>();
        if (json.isJsonArray()) {
            for (JsonElement e : json.getAsJsonArray()) {
                out.add(this.placed(e));
            }
        } else if (json.isJsonObject()) {
            // A list of one may be written without its brackets.
            out.add(this.placed(json));
        } else {
            for (String id : this.placed.list(json)) {
                out.add(this.placed(id));
            }
        }
        return out;
    }

    List<Feature> featureList(JsonElement json) {
        List<Feature> out = new ArrayList<Feature>();
        if (json.isJsonArray()) {
            for (JsonElement e : json.getAsJsonArray()) {
                out.add(this.feature(e));
            }
        } else if (json.isJsonObject()) {
            out.add(this.feature(json));
        } else {
            for (String id : this.features.list(json)) {
                out.add(this.feature(id));
            }
        }
        return out;
    }

    public synchronized Feature feature(String name) {
        String id = ResourceIds.full(name);
        Feature out = this.featuresById.get(id);
        if (out == null) {
            try {
                out = FeatureTypes.read(this.file("feature", id).getAsJsonObject(), this);
            } catch (RuntimeException e) {
                LOGGER.error("Data packs: feature {} is left out: {}", id, e.getMessage() == null ? e.toString() : e.getMessage());
                out = NOTHING;
            }
            this.featuresById.put(id, out);
        }
        return out;
    }

    Feature feature(JsonElement json) {
        return json.isJsonPrimitive() ? this.feature(json.getAsString()) : FeatureTypes.read(json.getAsJsonObject(), this);
    }

    synchronized Chooser chooser(String name) {
        String id = ResourceIds.full(name);
        Chooser out = this.choosersById.get(id);
        if (out == null) {
            try {
                out = Chooser.read(this.file("block_state_provider", id), this);
            } catch (RuntimeException e) {
                throw in("block_state_provider", id, e);
            }
            this.choosersById.put(id, out);
        }
        return out;
    }

    /** A biome's features, a list a step. */
    public synchronized List<List<Placed>> of(PackBiome biome) {
        List<List<Placed>> out = this.byBiome.get(biome);
        if (out == null) {
            out = new ArrayList<List<Placed>>();
            JsonElement steps = biome.json.get("features");
            if (steps != null) {
                for (JsonElement step : steps.getAsJsonArray()) {
                    out.add(Collections.unmodifiableList(this.placedList(step)));
                }
            }
            this.byBiome.put(biome, out);
        }
        return out;
    }

    /** Gives a biome other features than its file says, as flat worlds do. */
    public synchronized void put(PackBiome biome, JsonArray steps) {
        List<List<Placed>> out = new ArrayList<List<Placed>>();
        for (JsonElement step : steps) {
            out.add(Collections.unmodifiableList(this.placedList(step)));
        }
        this.byBiome.put(biome, out);
        this.all.remove(biome);
    }

    /** The ids a list, a single one or a tag of placed features stands for. */
    public Collection<String> placedIds(JsonElement json) {
        return this.placed.list(json);
    }

    /** Whether a biome lists a feature in any of its steps. */
    synchronized boolean has(PackBiome biome, Placed feature) {
        Set<Placed> set = this.all.get(biome);
        if (set == null) {
            set = new HashSet<Placed>();
            for (List<Placed> step : this.of(biome)) {
                set.addAll(step);
            }
            this.all.put(biome, set);
        }
        return set.contains(feature);
    }
}
