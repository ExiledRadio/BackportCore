package com.exiledradio.backportcore.structure;

import com.exiledradio.backportcore.BackportCore;

import com.exiledradio.backportcore.util.ResourceIds;
import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;

import net.minecraft.util.ResourceLocation;
import net.minecraft.util.math.BlockPos;
import net.minecraft.world.World;

import javax.annotation.Nullable;
import java.io.File;
import java.io.FileInputStream;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.io.Reader;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.Set;

/**
 * Template pools and processor lists, read from Mojang's own data files: today's
 * {@code StructureTemplatePool} registry.
 *
 * <h2>Files</h2>
 * <ul>
 * <li>{@code assets/<namespace>/worldgen/template_pool/<path>.json}: a pool ({@code name},
 * {@code fallback}, weighted {@code elements}).</li>
 * <li>{@code assets/<namespace>/worldgen/processor_list/<path>.json}: a processor list an element
 * names by id.</li>
 * <li>{@code assets/<namespace>/structures/<path>.nbt} (or {@code structure/}): the templates, read
 * by {@link ModernTemplate}.</li>
 * </ul>
 * Each is also found where today's game keeps it, {@code data/<namespace>/worldgen/...} and
 * {@code data/<namespace>/structure/<path>.nbt} (or {@code structures/}), in any mod jar or a structure pack in
 * {@code config/backportcore/structures/} ({@link DataPacks}); {@code assets/} is looked in first.
 * Mojang's files name everything {@code minecraft:...} (pools, the templates in them, the pools their
 * jigsaw blocks point at). A mod ships them unchanged under its own namespace and lists it with
 * {@link #source}: a name that is not found under its own namespace is looked for in each source in
 * turn, so {@code minecraft:bastion/starts} is read from {@code assets/yourmod/worldgen/template_pool/bastion/starts.json}.
 * {@code minecraft:empty} is built in.
 */
public final class JigsawPools {

    /** Today's {@code Pools.EMPTY}. */
    public static final ResourceLocation EMPTY = new ResourceLocation("minecraft", "empty");

    private static final List<String> SOURCES = new ArrayList<String>();
    private static final Map<ResourceLocation, Pool> POOLS = new HashMap<ResourceLocation, Pool>();
    private static final Set<ResourceLocation> MISSING = new HashSet<ResourceLocation>();
    private static final Map<ResourceLocation, ModernProcessors.ProcessorList> LISTS = new HashMap<ResourceLocation, ModernProcessors.ProcessorList>();
    private static final Map<ResourceLocation, ResourceLocation> TEMPLATES = new HashMap<ResourceLocation, ResourceLocation>();
    private static final Map<String, FeaturePlacer> FEATURES = new HashMap<String, FeaturePlacer>();
    private static final Set<String> REPORTED = Collections.synchronizedSet(new HashSet<String>());

    /** Places a {@code feature_pool_element}'s feature in code, where no file can say it ({@link DataFeatures}). */
    @FunctionalInterface
    public interface FeaturePlacer {
        /**
         * @param feature the element's {@code feature}: a configured feature's id, or the feature
         *                written out ({@code type} and {@code config})
         */
        void place(World world, BlockPos pos, Random random, JsonElement feature);
    }

    /**
     * Assets with today's own village and pillager outpost pieces, their pools and their processor lists, which data
     * packs' structures name and no backport has in today's form (Village &amp; Pillage keeps its own in another). Read last.
     */
    private static final String VANILLA = "backportcore_vanilla";

    private JigsawPools() {
    }

    @Nullable
    private static JsonObject readVanilla(String folder, ResourceLocation id) {
        return "minecraft".equals(id.getNamespace()) ? read(folder, new ResourceLocation(VANILLA, id.getPath()), ".json") : null;
    }

    /** Lists a mod whose assets hold Mojang's files under their {@code minecraft:} names. Pre-init or init. */
    public static synchronized void source(String modId) {
        if (!SOURCES.contains(modId)) {
            SOURCES.add(modId);
            POOLS.clear();
            MISSING.clear();
            LISTS.clear();
            TEMPLATES.clear();
        }
    }

    /**
     * Registers the placer for a feature element: by the configured feature's id
     * ({@code minecraft:oak}) where the file names one, or by the feature's {@code type}
     * ({@code minecraft:tree}) where the file writes it out. An element with no placer is placed by the files
     * ({@link DataFeatures}); one that has neither is left empty.
     */
    public static synchronized void feature(String idOrType, FeaturePlacer placer) {
        FEATURES.put(ModernPalette.full(idOrType), placer);
    }

    /**
     * @return the placer registered for a configured feature's id or a feature type, or null; for a backport that
     *         wraps another's placer (Game Drops' bee nests on Trails &amp; Tales' {@code cherry_bees_005}). Post-init.
     */
    @Nullable
    public static synchronized FeaturePlacer placer(String idOrType) {
        return FEATURES.get(ModernPalette.full(idOrType));
    }

    @Nullable
    static synchronized FeaturePlacer featurePlacer(JsonElement feature) {
        String key = feature.isJsonPrimitive() ? feature.getAsString()
                : feature.isJsonObject() && feature.getAsJsonObject().has("type") ? feature.getAsJsonObject().get("type").getAsString() : "";
        return FEATURES.get(ModernPalette.full(key));
    }

    /** Places an element's feature: the one registered for it, else the one the files write ({@link DataFeatures}). */
    static void placeFeature(World world, BlockPos pos, Random random, JsonElement feature) {
        FeaturePlacer placer = featurePlacer(feature);
        if (placer != null) {
            placer.place(world, pos, random, feature);
        } else if (DataFeatures.place(world, pos, random, feature) == null && REPORTED.add(feature.toString())) {
            BackportCore.LOGGER.warn("Nothing places jigsaw feature {}; those elements are left empty.", feature);
        }
    }

    /** A feature file ({@code worldgen/placed_feature}, {@code worldgen/feature}), a world's data pack's included; or null. */
    @Nullable
    static JsonObject featureFile(String folder, String id) {
        ResourceLocation rl = ResourceIds.of(id);
        JsonObject json = read(folder, rl, ".json");
        return json == null ? readWorld(folder, rl, ".json") : json;
    }

    // ---- pools

    /** A template pool: today's {@code StructureTemplatePool}. */
    public static final class Pool {
        final ResourceLocation name;
        final ResourceLocation fallback;
        /** Every element repeated by its weight, in file order, as today's {@code templates}. */
        final List<JigsawElement> templates;
        private int maxSize = Integer.MIN_VALUE;

        Pool(ResourceLocation name, ResourceLocation fallback, List<JigsawElement> templates) {
            this.name = name;
            this.fallback = fallback;
            this.templates = templates;
        }

        public ResourceLocation name() {
            return this.name;
        }

        public ResourceLocation fallback() {
            return this.fallback;
        }

        /** @return how many entries, each element counted by its weight */
        public int size() {
            return this.templates.size();
        }

        /** @return every element, each once per weight, in the file's order */
        public List<JigsawElement> elements() {
            return Collections.unmodifiableList(this.templates);
        }

        /** Today's {@code getRandomTemplate}. */
        public JigsawElement random(Random random) {
            return this.templates.get(random.nextInt(this.templates.size()));
        }

        /** Today's {@code getShuffledTemplates}: fastutil's {@code ObjectArrays.shuffle}, draw for draw. */
        public List<JigsawElement> shuffled(Random random) {
            JigsawElement[] a = this.templates.toArray(new JigsawElement[0]);
            for (int i = a.length; i-- != 0; ) {
                int p = random.nextInt(i + 1);
                JigsawElement t = a[i];
                a[i] = a[p];
                a[p] = t;
            }
            List<JigsawElement> out = new ArrayList<JigsawElement>(a.length);
            Collections.addAll(out, a);
            return out;
        }

        /** Today's {@code getMaxSize}: the tallest element. */
        public int maxSize() {
            if (this.maxSize == Integer.MIN_VALUE) {
                int max = 0;
                for (JigsawElement e : this.templates) {
                    max = Math.max(max, e.ySpan());
                }
                this.maxSize = max;
            }
            return this.maxSize;
        }
    }

    /** @return the pool, or null if no file has it */
    @Nullable
    public static Pool pool(ResourceLocation id) {
        synchronized (JigsawPools.class) {
            Pool known = POOLS.get(id);
            if (known != null || MISSING.contains(id)) {
                return known;
            }
        }
        Pool pool;
        if (EMPTY.equals(id)) {
            pool = new Pool(EMPTY, EMPTY, Collections.<JigsawElement>emptyList());
        } else {
            JsonObject json = read("worldgen/template_pool", id, ".json");
            if (json == null) {
                // A world data pack's pool, for a jigsaw block's Generate (since 1.4.5).
                json = readWorld("worldgen/template_pool", id, ".json");
            }
            if (json == null) {
                json = readVanilla("worldgen/template_pool", id);
            }
            pool = json == null ? null : parsePool(id, json);
        }
        synchronized (JigsawPools.class) {
            if (pool == null) {
                MISSING.add(id);
            } else {
                POOLS.put(id, pool);
            }
        }
        return pool;
    }

    private static Pool parsePool(ResourceLocation id, JsonObject json) {
        ResourceLocation fallback = json.has("fallback") ? new ResourceLocation(json.get("fallback").getAsString()) : EMPTY;
        List<JigsawElement> templates = new ArrayList<JigsawElement>();
        JsonArray elements = json.has("elements") ? json.getAsJsonArray("elements") : new JsonArray();
        for (JsonElement e : elements) {
            JsonObject entry = e.getAsJsonObject();
            int weight = entry.has("weight") ? entry.get("weight").getAsInt() : 1;
            JigsawElement element;
            try {
                element = element(entry.getAsJsonObject("element"));
            } catch (RuntimeException ex) {
                BackportCore.LOGGER.error("Pool {} has an element that could not be read: {}", id, entry, ex);
                continue;
            }
            for (int i = 0; i < weight; i++) {
                templates.add(element);
            }
        }
        return new Pool(id, fallback, templates);
    }

    /** Reads a pool element as a pool file (or a saved piece) writes it. */
    public static JigsawElement element(JsonObject json) {
        String type = ModernPalette.full(json.has("element_type") ? json.get("element_type").getAsString() : "minecraft:single_pool_element");
        String projection = json.has("projection") ? json.get("projection").getAsString() : "rigid";
        switch (type) {
            case "minecraft:single_pool_element":
            case "minecraft:legacy_single_pool_element":
                return new JigsawElement.Single(json, projection, new ResourceLocation(json.get("location").getAsString()),
                        ModernProcessors.parse(json.get("processors")), type.equals("minecraft:legacy_single_pool_element"));
            case "minecraft:list_pool_element": {
                List<JigsawElement> list = new ArrayList<JigsawElement>();
                for (JsonElement e : json.getAsJsonArray("elements")) {
                    JsonObject o = e.getAsJsonObject();
                    // Today's ListPoolElement gives its projection to every element.
                    o.addProperty("projection", projection);
                    list.add(element(o));
                }
                if (list.isEmpty()) {
                    throw new IllegalArgumentException("Elements are empty");
                }
                return new JigsawElement.ListElement(json, projection, list);
            }
            case "minecraft:feature_pool_element":
                return new JigsawElement.Feature(json, projection, json.get("feature"));
            case "minecraft:empty_pool_element":
                return new JigsawElement.Empty(json);
            default:
                throw new IllegalArgumentException("Unknown pool element type " + type);
        }
    }

    /**
     * Elements read back from saved pieces, by their text. 1.12 keeps every structure start of a world in memory and reads
     * them all on load, and a village or a trial chamber saves the same few pool elements in hundreds of pieces: parsed
     * one by one, each piece held its own JSON tree and processor list (4 fliers, 2 hours: 1 GB more heap after a
     * restart). Elements and processor lists are not changed once read, so pieces share them; at most 4096 are kept, the
     * least recently read going first.
     */
    private static final Map<String, JigsawElement> SAVED = new LinkedHashMap<String, JigsawElement>(256, 0.75F, true) {
        private static final long serialVersionUID = 1L;

        @Override
        protected boolean removeEldestEntry(Map.Entry<String, JigsawElement> eldest) {
            return size() > 4096;
        }
    };

    /** Reads an element saved with a piece: {@link JigsawElement#json()} as text. */
    static JigsawElement element(String text) {
        synchronized (SAVED) {
            JigsawElement known = SAVED.get(text);
            if (known != null) {
                return known;
            }
        }
        JigsawElement e = element(new JsonParser().parse(text).getAsJsonObject());
        synchronized (SAVED) {
            SAVED.put(text, e);
        }
        return e;
    }

    // ---- processor lists

    /** @return the processor list of this id; empty (and logged) if no file has it */
    public static ModernProcessors.ProcessorList processorList(ResourceLocation id) {
        synchronized (JigsawPools.class) {
            ModernProcessors.ProcessorList known = LISTS.get(id);
            if (known != null) {
                return known;
            }
        }
        ModernProcessors.ProcessorList list;
        if ("minecraft".equals(id.getNamespace()) && "empty".equals(id.getPath())) {
            list = ModernProcessors.EMPTY;
        } else {
            JsonObject json = read("worldgen/processor_list", id, ".json");
            if (json == null) {
                json = readWorld("worldgen/processor_list", id, ".json");
            }
            if (json == null) {
                json = readVanilla("worldgen/processor_list", id);
            }
            if (json == null) {
                BackportCore.LOGGER.error("Processor list {} is missing; its elements place without processors.", id);
                list = ModernProcessors.EMPTY;
            } else {
                list = ModernProcessors.parse(json);
            }
        }
        synchronized (JigsawPools.class) {
            LISTS.put(id, list);
        }
        return list;
    }

    // ---- templates

    /**
     * @return the id {@link ModernTemplate#load} finds a pool's template under: its own, or the first
     * source mod that has a file of that path
     */
    public static ResourceLocation templateId(ResourceLocation location) {
        synchronized (JigsawPools.class) {
            ResourceLocation known = TEMPLATES.get(location);
            if (known != null) {
                return known;
            }
        }
        ResourceLocation found = location;
        if (!exists(location.getNamespace(), "structures", location.getPath(), ".nbt")
                && !exists(location.getNamespace(), "structure", location.getPath(), ".nbt")) {
            List<String> sources;
            synchronized (JigsawPools.class) {
                sources = new ArrayList<String>(SOURCES);
            }
            for (String source : sources) {
                if (exists(source, "structures", location.getPath(), ".nbt") || exists(source, "structure", location.getPath(), ".nbt")) {
                    found = new ResourceLocation(source, location.getPath());
                    break;
                }
            }
            if (found == location && "minecraft".equals(location.getNamespace()) && WorldFiles.template(location) == null
                    && exists(VANILLA, "structure", location.getPath(), ".nbt")) {
                found = new ResourceLocation(VANILLA, location.getPath());
            } else if (found == location && "minecraft".equals(location.getNamespace()) && WorldFiles.template(location) == null) {
                ResourceLocation then = new ResourceLocation("minecraft", formerPath(location.getPath()));
                found = !then.equals(location) && exists("minecraft", "structures", then.getPath(), ".nbt") ? then : location;
            }
        }
        synchronized (JigsawPools.class) {
            TEMPLATES.put(location, found);
        }
        return found;
    }

    /** @return what 1.12.2 calls one of its own templates that 1.13 gave another name */
    private static String formerPath(String path) {
        if (path.startsWith("igloo/")) {
            return "igloo/igloo_" + path.substring(6);
        }
        if (path.startsWith("fossil/")) {
            // fossil/spine_1_coal was fossils/fossil_spine_01_coal.
            return "fossils/fossil_" + path.substring(7).replace("_", "_0").replace("_0coal", "_coal");
        }
        if (path.startsWith("end_city/")) {
            String name = path.substring(9);
            return "endcity/" + (name.equals("third_floor_2") ? "third_floor_c" : name.endsWith("_floor_1") ? name.substring(0, name.length() - 2) : name);
        }
        if (path.startsWith("woodland_mansion/")) {
            String name = path.substring(17);
            boolean first = name.endsWith("_1") && (name.startsWith("carpet_") || name.startsWith("indoors_"));
            return "mansion/" + (first ? name.substring(0, name.length() - 2) : name);
        }
        return path;
    }

    /** Where each template was found is looked up again ({@code /reload}). */
    static synchronized void forgetTemplates() {
        TEMPLATES.clear();
    }

    /** Drops every pool and list read, so a test or a resource reload reads files again. */
    public static synchronized void clearCache() {
        DataFeatures.clearCache();
        POOLS.clear();
        MISSING.clear();
        LISTS.clear();
        TEMPLATES.clear();
    }

    // ---- files

    private static boolean exists(String namespace, String folder, String path, String ext) {
        InputStream in = JigsawPools.class.getResourceAsStream("/assets/" + namespace + "/" + folder + "/" + path + ext);
        if (in == null) {
            // Today's datapack layout, in a jar or a structure pack (DataPacks).
            return DataPacks.exists("data/" + namespace + "/" + folder + "/" + path + ext);
        }
        try {
            in.close();
        } catch (Exception ignored) {
            // nothing to do
        }
        return true;
    }

    /** A world data pack's file ({@link WorldFiles}), or null. */
    @Nullable
    private static JsonObject readWorld(String folder, ResourceLocation id, String ext) {
        File file = WorldFiles.data(folder, id, ext);
        if (file == null) {
            return null;
        }
        try (Reader reader = new InputStreamReader(new FileInputStream(file), StandardCharsets.UTF_8)) {
            return new JsonParser().parse(reader).getAsJsonObject();
        } catch (Exception e) {
            BackportCore.LOGGER.error("Could not read {}.", file, e);
            return null;
        }
    }

    @Nullable
    private static JsonObject read(String folder, ResourceLocation id, String ext) {
        List<String> namespaces = new ArrayList<String>();
        namespaces.add(id.getNamespace());
        synchronized (JigsawPools.class) {
            namespaces.addAll(SOURCES);
        }
        for (String namespace : namespaces) {
            String path = "/assets/" + namespace + "/" + folder + "/" + id.getPath() + ext;
            InputStream in = JigsawPools.class.getResourceAsStream(path);
            if (in == null) {
                // Today's datapack layout, in a jar or a structure pack (DataPacks).
                path = "data/" + namespace + "/" + folder + "/" + id.getPath() + ext;
                in = DataPacks.open(path);
            }
            if (in == null) {
                continue;
            }
            try (Reader reader = new InputStreamReader(in, StandardCharsets.UTF_8)) {
                return new JsonParser().parse(reader).getAsJsonObject();
            } catch (Exception e) {
                BackportCore.LOGGER.error("Could not read {}.", path, e);
                return null;
            }
        }
        return null;
    }
}
