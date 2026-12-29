package com.exiledradio.backportcore.datapack.registry;

import com.exiledradio.backportcore.BackportCore;
import com.exiledradio.backportcore.datapack.PackFormat;
import com.exiledradio.backportcore.predicate.ModernPredicates;

import com.google.gson.GsonBuilder;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;

import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.util.ResourceLocation;
import net.minecraft.util.math.BlockPos;
import net.minecraft.world.World;
import net.minecraftforge.fml.common.Loader;

import javax.annotation.Nullable;
import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStreamReader;
import java.io.OutputStreamWriter;
import java.io.Reader;
import java.io.Writer;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Collections;
import java.util.EnumMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Random;

/**
 * Mob variants as data: {@code wolf_variant/} (1.20.5+), {@code frog_variant/}, {@code cat_variant/},
 * {@code pig_variant/}, {@code cow_variant/} and {@code chicken_variant/} (1.21.5+).
 *
 * <p>Each kind's owner registers its own variants here ({@link #register}): Trails &amp; Tales the wolves, Wild
 * Update the frogs, Village &amp; Pillage the cats, Tricky Trials the farm animals. Each keeps its object in
 * {@link Variant#owner} and its spawn rules as code ({@link Condition}). A data pack's file of a registered id changes
 * its textures and spawn conditions (the owner's object stays); a new id adds a variant whose textures a resource pack
 * gives. A mob picks its variant as today's game does ({@link #pick}): of the variants whose condition holds where it
 * spawns, the highest priority, one at random. The owner asks only when a pack changed that kind
 * ({@link #packChanged}), so with no pack its own pick, and the world's random numbers, are as before.
 *
 * <p>Ids are saved as strings ({@code minecraft:ashen}). Cats save an int ({@code CatType}); a pack's new cat gets
 * the next free int from {@code config/backportcore/variant_ids.json}, kept for good so nothing renumbers
 * ({@link #intId}).
 *
 * <p>Read at load complete from global packs: the client draws variants, so both sides need the same packs.
 *
 * @since 1.9.0
 */
public final class MobVariants {

    /** The kinds, by folder. */
    public enum Kind {
        WOLF("wolf_variant"),
        FROG("frog_variant"),
        CAT("cat_variant"),
        PIG("pig_variant"),
        COW("cow_variant"),
        CHICKEN("chicken_variant");

        public final String folder;

        Kind(String folder) {
            this.folder = folder;
        }

        @Nullable
        public static Kind byFolder(String folder) {
            for (Kind k : values()) {
                if (k.folder.equals(folder)) {
                    return k;
                }
            }
            return null;
        }
    }

    /** Where a variant may spawn. */
    public interface Condition {
        boolean test(World world, BlockPos pos);
    }

    /** One spawn condition and its priority; a null condition always holds. */
    public static final class Spawn {
        @Nullable
        public final Condition condition;
        public final int priority;

        public Spawn(@Nullable Condition condition, int priority) {
            this.condition = condition;
            this.priority = priority;
        }
    }

    /** One variant. */
    public static final class Variant {
        public final Kind kind;
        /**
         * Its textures by name, as full texture paths ({@code <ns>:textures/entity/wolf/wolf_ashen.png}): {@code wild},
         * {@code tame}, {@code angry} for wolves, {@code adult} for the rest, with {@code baby_} names for the babies.
         */
        public final Map<String, ResourceLocation> textures;
        /** Cows' and chickens' {@code model}: {@code normal}, {@code cold}, {@code warm}. */
        public final String model;
        public final List<Spawn> spawns;
        /** The owner's own object for this variant (its enum constant), or null for a pack's new one. */
        @Nullable
        public final Object owner;

        public Variant(Kind kind, Map<String, ResourceLocation> textures, String model, List<Spawn> spawns, @Nullable Object owner) {
            this.kind = kind;
            this.textures = Collections.unmodifiableMap(new LinkedHashMap<String, ResourceLocation>(textures));
            this.model = model;
            this.spawns = Collections.unmodifiableList(new ArrayList<Spawn>(spawns));
            this.owner = owner;
        }

        /** @return a texture ({@code wild}, {@code adult}, ...), or null when the variant has none of that name */
        @Nullable
        public ResourceLocation texture(String name) {
            return this.textures.get(name);
        }
    }

    private static final Map<Kind, DataRegistry<Variant>> REGISTRIES = new EnumMap<Kind, DataRegistry<Variant>>(Kind.class);

    static {
        for (final Kind kind : Kind.values()) {
            REGISTRIES.put(kind, new DataRegistry<Variant>(kind.folder, false,
                    (id, json, format, existing, notes) -> read(kind, id, json, format, existing, notes), kind.folder));
        }
    }

    private MobVariants() {
    }

    /** Vanilla's cats, in {@code CatType} order (Village &amp; Pillage binds the same ints). */
    private static final String[] CATS = {"tabby", "black", "red", "siamese", "british_shorthair", "calico", "persian",
            "ragdoll", "white", "jellie", "all_black"};

    static void init() {
        defaults();
    }

    /**
     * Vanilla's wolves and cats, as Core's stand-ins until their owner (Trails &amp; Tales, Village &amp; Pillage)
     * registers its own: a pack's file of a vanilla id changes the vanilla variant rather than making a new one, and
     * the totals count vanilla's. Spawn rules are today's.
     */
    private static void defaults() {
        DataRegistry.Notes none = new DataRegistry.Notes();
        String[][] wolves = {{"pale", "minecraft:taiga"}, {"spotted", "#minecraft:is_savanna"}, {"snowy", "minecraft:grove"},
                {"black", "minecraft:old_growth_pine_taiga"}, {"ashen", "minecraft:snowy_taiga"}, {"rusty", "#minecraft:is_jungle"},
                {"woods", "minecraft:forest"}, {"chestnut", "minecraft:old_growth_spruce_taiga"}, {"striped", "#minecraft:is_badlands"}};
        for (String[] w : wolves) {
            String stem = "minecraft:entity/wolf/wolf" + ("pale".equals(w[0]) ? "" : "_" + w[0]);
            Map<String, ResourceLocation> tex = new LinkedHashMap<String, ResourceLocation>();
            tex.put("wild", texture(stem));
            tex.put("tame", texture(stem + "_tame"));
            tex.put("angry", texture(stem + "_angry"));
            tex.put("baby_wild", texture(stem + "_baby"));
            tex.put("baby_tame", texture(stem + "_tame_baby"));
            tex.put("baby_angry", texture(stem + "_angry_baby"));
            List<Spawn> spawns = new ArrayList<Spawn>();
            JsonObject c = new JsonObject();
            c.addProperty("type", "minecraft:biome");
            c.addProperty("biomes", w[1]);
            spawns.add(new Spawn(condition(c, null, none), 1));
            if ("pale".equals(w[0])) {
                spawns.add(new Spawn(null, 0));
            }
            REGISTRIES.get(Kind.WOLF).registerDefault(new ResourceLocation("minecraft", w[0]), new Variant(Kind.WOLF, tex, "normal", spawns, null));
        }
        for (int i = 0; i < CATS.length; i++) {
            Map<String, ResourceLocation> tex = new LinkedHashMap<String, ResourceLocation>();
            tex.put("adult", texture("minecraft:entity/cat/cat_" + CATS[i]));
            tex.put("baby_adult", texture("minecraft:entity/cat/cat_" + CATS[i] + "_baby"));
            List<Spawn> spawns = new ArrayList<Spawn>();
            if ("all_black".equals(CATS[i])) {
                JsonObject hut = new JsonObject();
                hut.addProperty("type", "minecraft:structure");
                hut.addProperty("structures", "#minecraft:cats_spawn_as_black");
                spawns.add(new Spawn(condition(hut, null, none), 1));
                JsonObject moon = new JsonObject();
                moon.addProperty("type", "minecraft:moon_brightness");
                JsonObject range = new JsonObject();
                range.addProperty("min", 0.9);
                moon.add("range", range);
                spawns.add(new Spawn(condition(moon, null, none), 0));
            } else {
                spawns.add(new Spawn(null, 0));
            }
            ResourceLocation id = new ResourceLocation("minecraft", CATS[i]);
            REGISTRIES.get(Kind.CAT).registerDefault(id, new Variant(Kind.CAT, tex, "normal", spawns, null));
            if (REGISTRIES.get(Kind.CAT).isDefault(id.toString())) {
                bindInt(Kind.CAT, id.toString(), i);
            }
        }
    }

    public static DataRegistry<Variant> registry(Kind kind) {
        return REGISTRIES.get(kind);
    }

    /**
     * Registers an owner's variant.
     *
     * @param id       as saved: {@code minecraft:ashen}
     * @param textures see {@link Variant#textures}
     * @param spawns   its spawn rules, as code
     * @param owner    the owner's object (an enum constant), handed back by {@link #owner}
     */
    public static Variant register(Kind kind, ResourceLocation id, Map<String, ResourceLocation> textures, String model,
                                   List<Spawn> spawns, Object owner) {
        return REGISTRIES.get(kind).register(id, new Variant(kind, textures, model, spawns, owner));
    }

    @Nullable
    public static Variant get(Kind kind, String id) {
        return REGISTRIES.get(kind).get(id);
    }

    /** @return the id of a variant of this kind, or null */
    @Nullable
    public static String idOf(Variant variant) {
        return REGISTRIES.get(variant.kind).idOf(variant);
    }

    /** @return the owner's object a variant carries, or null for a pack's new variant */
    @Nullable
    public static Object owner(Kind kind, String id) {
        Variant v = get(kind, id);
        return v == null ? null : v.owner;
    }

    /** @return true when some data pack added or changed a variant of this kind */
    public static boolean packChanged(Kind kind) {
        return !REGISTRIES.get(kind).packIds().isEmpty();
    }

    /**
     * Today's {@code VariantUtils.selectVariantToSpawn}: the variants whose condition holds here, the highest
     * priority, one at random (no random number is drawn when only one is left).
     *
     * @return its id, or null when none holds
     */
    @Nullable
    public static String pick(Kind kind, World world, BlockPos pos, Random random) {
        List<String> best = new ArrayList<String>();
        int top = Integer.MIN_VALUE;
        for (Map.Entry<String, Variant> e : REGISTRIES.get(kind).entries().entrySet()) {
            int p = Integer.MIN_VALUE;
            for (Spawn s : e.getValue().spawns) {
                if (s.priority > p && (s.condition == null || test(s.condition, world, pos))) {
                    p = s.priority;
                }
            }
            if (p == Integer.MIN_VALUE) {
                continue;
            }
            if (p > top) {
                top = p;
                best.clear();
            }
            if (p == top) {
                best.add(e.getKey());
            }
        }
        if (best.isEmpty()) {
            return null;
        }
        return best.size() == 1 ? best.get(0) : best.get(random.nextInt(best.size()));
    }

    private static boolean test(Condition c, World world, BlockPos pos) {
        try {
            return c.test(world, pos);
        } catch (RuntimeException e) {
            BackportCore.LOGGER.debug("A variant spawn condition failed: {}", e.toString());
            return false;
        }
    }

    // ---- reading

    private static Variant read(Kind kind, ResourceLocation id, JsonObject json, @Nullable PackFormat format,
                                @Nullable Variant existing, DataRegistry.Notes notes) {
        if (format == null) {
            return null; // a jar's copy: the owners register theirs in code
        }
        Map<String, ResourceLocation> tex = new LinkedHashMap<String, ResourceLocation>();
        if (kind == Kind.WOLF) {
            if (!json.has("assets") && !json.has("wild_texture")) {
                notes.skip("no assets");
                return null;
            }
            if (json.has("assets")) {
                JsonObject a = json.getAsJsonObject("assets");
                for (String k : new String[] {"wild", "tame", "angry"}) {
                    if (a.has(k)) {
                        tex.put(k, texture(a.get(k).getAsString()));
                    }
                }
            } else {
                // 1.20.5-1.21.4: wild_texture, tame_texture, angry_texture, biomes
                for (String k : new String[] {"wild", "tame", "angry"}) {
                    if (json.has(k + "_texture")) {
                        tex.put(k, texture(json.get(k + "_texture").getAsString()));
                    }
                }
            }
            if (json.has("baby_assets")) {
                JsonObject a = json.getAsJsonObject("baby_assets");
                for (String k : new String[] {"wild", "tame", "angry"}) {
                    if (a.has(k)) {
                        tex.put("baby_" + k, texture(a.get(k).getAsString()));
                    }
                }
            }
        } else {
            if (!json.has("asset_id") && !json.has("texture")) {
                notes.skip("no asset_id");
                return null;
            }
            tex.put("adult", texture(json.has("asset_id") ? json.get("asset_id").getAsString() : json.get("texture").getAsString()));
            if (json.has("baby_asset_id")) {
                tex.put("baby_adult", texture(json.get("baby_asset_id").getAsString()));
            }
        }
        List<Spawn> spawns = new ArrayList<Spawn>();
        final PackFormat f = format;
        if (json.has("spawn_conditions")) {
            for (JsonElement e : json.getAsJsonArray("spawn_conditions")) {
                JsonObject s = e.getAsJsonObject();
                int priority = s.has("priority") ? s.get("priority").getAsInt() : 0;
                Condition c = s.has("condition") ? condition(s.getAsJsonObject("condition"), f, notes) : null;
                if (s.has("condition") && c == null) {
                    continue;
                }
                spawns.add(new Spawn(c, priority));
            }
        } else if (json.has("biomes")) {
            // 1.20.5-1.21.4 wolves: the biomes a variant spawns in, else pale
            final JsonObject test = new JsonObject();
            test.add("biomes", json.get("biomes"));
            spawns.add(new Spawn(biomes(test, f), 1));
        } else if (existing != null) {
            spawns.addAll(existing.spawns);
        }
        String model = json.has("model") ? json.get("model").getAsString() : existing != null ? existing.model : "normal";
        if (existing != null) {
            for (Map.Entry<String, ResourceLocation> t : existing.textures.entrySet()) {
                if (!tex.containsKey(t.getKey())) {
                    tex.put(t.getKey(), t.getValue());
                }
            }
        }
        if (kind == Kind.CAT && existing == null) {
            intId(Kind.CAT, id.toString());
        }
        return new Variant(kind, tex, model, spawns, existing == null ? null : existing.owner);
    }

    /** {@code minecraft:entity/wolf/wolf_ashen} is {@code minecraft:textures/entity/wolf/wolf_ashen.png}. */
    static ResourceLocation texture(String asset) {
        ResourceLocation rl = new ResourceLocation(asset);
        String path = rl.getPath();
        if (!path.startsWith("textures/")) {
            path = "textures/" + path;
        }
        if (!path.endsWith(".png")) {
            path = path + ".png";
        }
        return new ResourceLocation(rl.getNamespace(), path);
    }

    /** Today's spawn conditions: {@code biome}, {@code structure}, {@code moon_brightness}. */
    @Nullable
    private static Condition condition(JsonObject c, @Nullable PackFormat format, DataRegistry.Notes notes) {
        String type = c.has("type") ? c.get("type").getAsString() : "";
        type = type.indexOf(':') < 0 ? type : type.substring(type.indexOf(':') + 1);
        switch (type) {
            case "biome": {
                JsonObject test = new JsonObject();
                test.add("biomes", c.get("biomes"));
                return biomes(test, format);
            }
            case "structure": {
                final JsonObject test = new JsonObject();
                test.add("structures", c.get("structures"));
                return biomes(test, format);
            }
            case "moon_brightness": {
                final JsonElement range = c.get("range");
                return (world, pos) -> ModernPredicates.within(range, world.getCurrentMoonPhaseFactor());
            }
            default:
                notes.note("spawn condition " + type + " is not known: that condition never holds");
                return null;
        }
    }

    private static Condition biomes(final JsonObject location, @Nullable final PackFormat format) {
        return (world, pos) -> ModernPredicates.location(location, world, pos, format);
    }

    // ---- int ids (cats)

    /** The owners' own, bound in code. */
    private static final Map<String, Integer> BOUND = new LinkedHashMap<String, Integer>();
    /** The packs'. */
    private static Map<String, Integer> ints;
    /** The open world's own numbers file, or null. */
    @Nullable
    private static File worldInts;
    /** The numbers are a server's: nothing here is written. */
    private static boolean remoteInts;

    /**
     * A world opens: its own numbers ({@code <world>/backportcore/variant_ids.json}) go before the game folder's, so its
     * saved animals keep their looks wherever the world is opened. Null: it closed. Since 1.9.0.
     */
    static synchronized void enterWorld(@Nullable File folder) {
        worldInts = null;
        ints = null;
        loadInts();
        if (folder == null) {
            return;
        }
        Map<String, Integer> config = ints;
        worldInts = new File(folder, "backportcore/variant_ids.json");
        ints = new LinkedHashMap<String, Integer>();
        readIntsFile(worldInts);
        for (Map.Entry<String, Integer> e : config.entrySet()) {
            if (!ints.containsKey(e.getKey()) && !ints.containsValue(e.getValue())) {
                ints.put(e.getKey(), e.getValue());
            }
        }
    }

    static synchronized NBTTagCompound writeInts() {
        loadInts();
        NBTTagCompound out = new NBTTagCompound();
        for (Map.Entry<String, Integer> e : ints.entrySet()) {
            out.setInteger(e.getKey(), e.getValue());
        }
        return out;
    }

    /** Client: the server's numbers, or null to go back to this game folder's. */
    static synchronized void readInts(@Nullable NBTTagCompound tag) {
        remoteInts = tag != null;
        ints = null;
        if (tag != null) {
            ints = new LinkedHashMap<String, Integer>();
            for (String key : tag.getKeySet()) {
                ints.put(key, tag.getInteger(key));
            }
        }
    }

    /**
     * An int for a variant whose owner saves ints (cats' {@code CatType}). The owner's own variants register theirs
     * with {@link #bindInt}; a pack's new variant gets the next free int at or above 1000, written to
     * {@code config/backportcore/variant_ids.json} and never given to another.
     */
    public static synchronized int intId(Kind kind, String id) {
        Integer bound = BOUND.get(kind.folder + " " + DataRegistry.normalize(id));
        if (bound != null) {
            return bound;
        }
        loadInts();
        String key = kind.folder + " " + DataRegistry.normalize(id);
        Integer n = ints.get(key);
        if (n != null) {
            return n;
        }
        int next = 1000;
        for (Map.Entry<String, Integer> e : ints.entrySet()) {
            if (e.getKey().startsWith(kind.folder + " ") && e.getValue() >= next) {
                next = e.getValue() + 1;
            }
        }
        ints.put(key, next);
        saveInts();
        return next;
    }

    /** The owner's own variant's int (a cat's {@code CatType}); not written to the file. */
    public static synchronized void bindInt(Kind kind, String id, int value) {
        BOUND.put(kind.folder + " " + DataRegistry.normalize(id), value);
    }

    /** @return the variant id an int names, or null */
    @Nullable
    public static synchronized String byInt(Kind kind, int value) {
        loadInts();
        for (Map.Entry<String, Integer> e : BOUND.entrySet()) {
            if (e.getValue() == value && e.getKey().startsWith(kind.folder + " ")) {
                return e.getKey().substring(kind.folder.length() + 1);
            }
        }
        for (Map.Entry<String, Integer> e : ints.entrySet()) {
            if (e.getValue() == value && e.getKey().startsWith(kind.folder + " ")) {
                return e.getKey().substring(kind.folder.length() + 1);
            }
        }
        return null;
    }

    private static File intsFile() {
        return worldInts != null ? worldInts : new File(Loader.instance().getConfigDir(), "backportcore/variant_ids.json");
    }

    private static void loadInts() {
        if (ints != null) {
            return;
        }
        ints = new LinkedHashMap<String, Integer>();
        readIntsFile(intsFile());
    }

    private static void readIntsFile(File f) {
        if (!f.isFile()) {
            return;
        }
        try (Reader r = new InputStreamReader(new FileInputStream(f), StandardCharsets.UTF_8)) {
            JsonObject o = new JsonParser().parse(r).getAsJsonObject();
            for (Map.Entry<String, JsonElement> kind : o.entrySet()) {
                for (Map.Entry<String, JsonElement> e : kind.getValue().getAsJsonObject().entrySet()) {
                    ints.put(kind.getKey() + " " + e.getKey(), e.getValue().getAsInt());
                }
            }
        } catch (IOException | RuntimeException e) {
            BackportCore.LOGGER.error("Could not read {}; pack variants' numbers start again.", f, e);
        }
    }

    private static void saveInts() {
        if (remoteInts) {
            return;
        }
        JsonObject o = new JsonObject();
        for (Map.Entry<String, Integer> e : ints.entrySet()) {
            int space = e.getKey().indexOf(' ');
            String kind = e.getKey().substring(0, space);
            if (!o.has(kind)) {
                o.add(kind, new JsonObject());
            }
            o.getAsJsonObject(kind).addProperty(e.getKey().substring(space + 1), e.getValue());
        }
        File f = intsFile();
        f.getParentFile().mkdirs();
        try (Writer w = new OutputStreamWriter(new FileOutputStream(f), StandardCharsets.UTF_8)) {
            new GsonBuilder().setPrettyPrinting().create().toJson(o, w);
        } catch (IOException e) {
            BackportCore.LOGGER.error("Could not write {}.", f, e);
        }
    }

    /** For dumps: kind, id, owner or pack. */
    public static List<String> dump() {
        List<String> out = new ArrayList<String>();
        for (Kind k : Kind.values()) {
            for (String line : REGISTRIES.get(k).dump()) {
                out.add(k.folder.toLowerCase(Locale.ROOT) + " " + line);
            }
        }
        return out;
    }
}
