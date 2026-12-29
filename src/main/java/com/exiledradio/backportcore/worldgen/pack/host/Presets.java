package com.exiledradio.backportcore.worldgen.pack.host;

import com.exiledradio.backportcore.util.ResourceIds;
import com.exiledradio.backportcore.worldgen.pack.density.Fns;
import com.exiledradio.backportcore.worldgen.pack.gen.Layers;
import com.exiledradio.backportcore.worldgen.pack.gen.Tags;
import com.exiledradio.backportcore.worldgen.pack.gen.Vanilla;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;

import javax.annotation.Nullable;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

/**
 * Today's world presets. 1.12.2's world types stand for three of them; those of data packs share one type
 * ({@link #TYPE}), whose generator options are the preset's id, or {@code flat} and the id of a superflat preset.
 * A dedicated server can have a preset's id as its {@code level-type}.
 */
public final class Presets {
    public static final PackWorldType TYPE = new PackWorldType();
    private static final String FLAT = "flat ";

    private Presets() {
    }

    /** Makes the world type there. */
    static void init() {
    }

    /** @param type a world type's name, in any case; a preset's id stays as it is */
    @Nullable
    static String of(String type) {
        if (type.indexOf(':') > 0) {
            return type.toLowerCase(Locale.ROOT);
        }
        switch (type.toLowerCase(Locale.ROOT)) {
            case "":
            case "default":
            case "default_1_1":
            case "cavesandcliffs":
                return "minecraft:normal";
            case "largebiomes":
                return "minecraft:large_biomes";
            case "amplified":
                return "minecraft:amplified";
            default:
                return null;
        }
    }

    /**
     * {@link #of(String)} with the world type's own options: Caves &amp; Cliffs' one world type makes Large Biomes and
     * Amplified worlds too, named alone or as the {@code preset} of its JSON options.
     */
    @Nullable
    static String of(String type, @Nullable String options) {
        if ("cavesandcliffs".equalsIgnoreCase(type) && options != null) {
            String preset = options.trim();
            if (preset.startsWith("{")) {
                try {
                    JsonElement e = new JsonParser().parse(preset).getAsJsonObject().get("preset");
                    preset = e != null && e.isJsonPrimitive() ? e.getAsString() : "";
                } catch (RuntimeException e) {
                    preset = "";
                }
            }
            preset = preset.toLowerCase(Locale.ROOT);
            if (preset.equals("large_biomes") || preset.equals("amplified")) {
                return "minecraft:" + preset;
            }
        }
        return of(type);
    }

    /** The options of a world made from a superflat preset. */
    public static String flat(String id) {
        return FLAT + id;
    }

    /** The translation key today's game has for a choice. */
    static String key(String options) {
        boolean flat = options.startsWith(FLAT);
        return (flat ? "flat_world_preset." : "generator.") + (flat ? options.substring(FLAT.length()) : options).replace(':', '.').replace('/', '.');
    }

    /** The dimensions of a choice: a preset's id, or {@link #flat}; empty for null and for one that isn't there. */
    static JsonObject dimensions(Layers data, @Nullable String choice) {
        if (choice == null || choice.isEmpty()) {
            return new JsonObject();
        }
        if (!choice.startsWith(FLAT)) {
            JsonElement p = data.json("world_preset", choice);
            return p != null && p.isJsonObject() && p.getAsJsonObject().has("dimensions") ? p.getAsJsonObject().getAsJsonObject("dimensions")
                    : new JsonObject();
        }
        JsonElement p = data.json("flat_level_generator_preset", choice.substring(FLAT.length()));
        JsonObject out = new JsonObject();
        if (p == null || !p.isJsonObject()) {
            return out;
        }
        for (Map.Entry<String, JsonElement> e : dimensions(data, "minecraft:normal").entrySet()) {
            out.add(e.getKey(), e.getValue());
        }
        JsonObject generator = new JsonObject();
        generator.addProperty("type", "minecraft:flat");
        generator.add("settings", p.getAsJsonObject().get("settings"));
        JsonObject overworld = new JsonObject();
        overworld.addProperty("type", "minecraft:overworld");
        overworld.add("generator", generator);
        out.add("minecraft:overworld", overworld);
        return out;
    }

    /** Whether a pack has the choice's file. */
    static boolean packed(Layers data, @Nullable String choice) {
        return choice != null && !choice.isEmpty() && (choice.startsWith(FLAT)
                ? data.packed("worldgen/flat_level_generator_preset").contains(choice.substring(FLAT.length()))
                : data.packed("worldgen/world_preset").contains(ResourceIds.full(choice)));
    }

    /** What 26.4's own normal world has for a dimension, or null. */
    @Nullable
    static JsonElement own(String dimension) {
        return Vanilla.get().json("minecraft", "worldgen/world_preset", "normal").getAsJsonObject().getAsJsonObject("dimensions").get(dimension);
    }

    /**
     * The packs' presets Create New World offers, in the order of today's tags.
     *
     * @param folder {@code world_preset} or {@code flat_level_generator_preset}
     * @param tags the tags that list them
     */
    public static List<String> offered(Layers data, String folder, String... tags) {
        Set<String> packed = new HashSet<String>(data.packed("worldgen/" + folder));
        Set<String> own = new HashSet<String>(Vanilla.get().ids("worldgen/" + folder));
        List<String> out = new ArrayList<String>();
        for (String tag : tags) {
            for (String id : new Tags(data, "worldgen/" + folder).get(tag)) {
                if (packed.contains(id) && !own.contains(id) && !out.contains(id)) {
                    out.add(id);
                }
            }
        }
        return out;
    }
}
