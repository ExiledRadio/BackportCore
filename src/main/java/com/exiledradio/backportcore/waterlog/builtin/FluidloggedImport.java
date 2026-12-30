package com.exiledradio.backportcore.waterlog.builtin;

import com.exiledradio.backportcore.structure.DataPacks;
import com.exiledradio.backportcore.tag.Tags;
import com.google.gson.GsonBuilder;
import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.google.gson.JsonPrimitive;
import com.google.gson.stream.JsonReader;

import net.minecraft.block.Block;
import net.minecraft.util.ResourceLocation;
import net.minecraftforge.fml.common.registry.ForgeRegistries;

import java.io.File;
import java.io.IOException;
import java.io.StringReader;
import java.io.Writer;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashSet;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * Moves a pack's Fluidlogged API lists ({@code config/fluidlogged_api/whitelist.jsonc}, and {@code blacklist.jsonc} beside
 * it) to Core's tags and rules, for a pack that drops Fluidlogged API. Written from the file format a pack author sees (a JSON array with comments, each
 * entry naming {@code blockId} or {@code classId}, with optional {@code states}), not from Fluidlogged API's code.
 * <p>
 * Each block becomes an entry of {@code backportcore:waterloggable} in the drop-in pack
 * {@code config/backportcore/structures/fluidlogged_import/}, with its states as {@code id[key=value]}, and
 * {@code "required": false} so a block that is gone later does no harm. A {@code classId} is worked out now, as every
 * registered block of that class. Each entry also becomes a rule of {@link LiquidRules} in the same drop-in pack, with its
 * fluids and open sides ({@code canFluidFlow}). What Core has no use for ({@code boxes}) is reported.
 */
public final class FluidloggedImport {

    /** Keys of an entry this import reads. */
    private static final Set<String> READ = new HashSet<String>(Arrays.asList("blockId", "classId", "states", "canFluidFlow",
            "allowMissing", "replace"));
    /** Keys that name fluids. */
    private static final Set<String> FLUID_KEYS = new HashSet<String>(Arrays.asList("fluid", "fluids", "fluidId", "fluidIds", "fluidTags"));

    public static final class Result {
        /** Tag entries, as written. */
        public final Set<String> entries = new LinkedHashSet<String>();
        /** Rules of {@link LiquidRules}, as written. */
        public final JsonArray rules = new JsonArray();
        /** One line per thing not moved. */
        public final List<String> skipped = new ArrayList<String>();
        public int read;
    }

    private FluidloggedImport() {
    }

    public static File defaultSource() {
        return new File("config/fluidlogged_api/whitelist.jsonc");
    }

    public static File target() {
        return new File(DataPacks.dropInFolder(),
                "fluidlogged_import/data/backportcore/tags/block/waterloggable.json");
    }

    static File rulesTarget() {
        return new File(DataPacks.dropInFolder(), "fluidlogged_import/data/backportcore/" + LiquidRules.FOLDER + "/imported.json");
    }

    /** Reads a whitelist file's text (comments and trailing commas allowed). */
    public static Result read(String text) throws IOException {
        Result result = new Result();
        read(result, text, true);
        return result;
    }

    private static void read(Result result, String text, boolean allow) throws IOException {
        JsonReader reader = new JsonReader(new StringReader(text));
        reader.setLenient(true);
        JsonElement root = new JsonParser().parse(reader);
        if (root.isJsonObject()) {
            JsonArray one = new JsonArray();
            one.add(root);
            root = one;
        }
        if (!root.isJsonArray()) {
            throw new IOException("not a JSON array of entries");
        }
        int index = 0;
        for (JsonElement element : root.getAsJsonArray()) {
            index++;
            if (element == null || element.isJsonNull()) {
                continue;
            }
            if (!element.isJsonObject()) {
                result.skipped.add("entry " + index + ": not an object");
                continue;
            }
            result.read++;
            result.rules.add(rule(element.getAsJsonObject(), allow));
            if (allow) {
                entry(result, index, element.getAsJsonObject());
            }
        }
    }

    /** One entry as a rule: which blocks, states and fluids, and the sides a fluid runs through. */
    private static JsonObject rule(JsonObject entry, boolean allow) {
        JsonObject rule = new JsonObject();
        move(entry, "blockId", rule, "blocks");
        move(entry, "classId", rule, "classes");
        move(entry, "states", rule, "states");
        move(entry, "canFluidFlow", rule, "open_sides");
        List<String> fluids = fluids(entry);
        if (!fluids.isEmpty()) {
            JsonArray liquids = new JsonArray();
            for (String fluid : fluids) {
                liquids.add(new JsonPrimitive(fluid));
            }
            rule.add("liquids", liquids);
        }
        if (!allow) {
            rule.addProperty("allow", false);
        }
        return rule;
    }

    private static void move(JsonObject entry, String key, JsonObject rule, String name) {
        if (entry.has(key)) {
            rule.add(name, entry.get(key));
        }
    }

    /** @return the fluids an entry is for, as rules name them; empty for every fluid */
    private static List<String> fluids(JsonObject entry) {
        List<String> out = new ArrayList<String>();
        for (String key : FLUID_KEYS) {
            for (String fluid : strings(entry.get(key))) {
                String name = fluid.equals("builtin:material_lava") ? "lava" : fluid.equals("builtin:material_water") ? "water" : fluid;
                out.add(name.indexOf(':') < 0 ? "minecraft:" + name : name);
            }
        }
        return out;
    }

    private static void entry(Result result, int index, JsonObject entry) {
        String where = "entry " + index;
        for (Map.Entry<String, JsonElement> e : entry.entrySet()) {
            if (!READ.contains(e.getKey()) && !FLUID_KEYS.contains(e.getKey())) {
                result.skipped.add(where + ": \"" + e.getKey() + "\" ignored (Core works it out from the block)");
            }
        }
        List<String> fluids = fluids(entry);
        if (!fluids.isEmpty() && !fluids.contains("minecraft:water")) {
            // No tag, which would let the block hold water: the rule alone names its fluids.
            return;
        }
        List<String> properties = properties(entry.get("states"), result, where);
        if (properties == null) {
            return;
        }
        Set<String> ids = new LinkedHashSet<String>(strings(entry.get("blockId")));
        for (String className : strings(entry.get("classId"))) {
            int before = ids.size();
            Class<?> type;
            try {
                type = Class.forName(className, false, FluidloggedImport.class.getClassLoader());
            } catch (ClassNotFoundException | LinkageError ex) {
                result.skipped.add(where + ": class " + className + " not loaded");
                continue;
            }
            for (Block block : ForgeRegistries.BLOCKS) {
                if (type.isInstance(block) && block.getRegistryName() != null) {
                    ids.add(block.getRegistryName().toString());
                }
            }
            if (ids.size() == before) {
                result.skipped.add(where + ": no registered block of class " + className);
            }
        }
        if (ids.isEmpty() && !entry.has("classId")) {
            result.skipped.add(where + ": names no block");
        }
        for (String id : ids) {
            String full = new ResourceLocation(id).toString();
            if (properties.isEmpty()) {
                result.entries.add(full);
            } else {
                for (String props : properties) {
                    result.entries.add(full + "[" + props + "]");
                }
            }
        }
    }

    /**
     * {@code {"a": 1, "b": [x, y]}} to {@code a=1,b=x} and {@code a=1,b=y}; empty for none; null (reported) when a
     * property lists no values, which would otherwise whitelist every state.
     */
    private static List<String> properties(JsonElement states, Result result, String where) {
        List<String> out = new ArrayList<String>();
        if (states == null || states.isJsonNull()) {
            return out;
        }
        if (!states.isJsonObject()) {
            result.skipped.add(where + ": \"states\" is not an object, ignored");
            return out;
        }
        out.add("");
        for (Map.Entry<String, JsonElement> e : states.getAsJsonObject().entrySet()) {
            List<String> values = strings(e.getValue());
            if (values.isEmpty()) {
                result.skipped.add(where + ": \"states\" lists no values for \"" + e.getKey() + "\", entry not moved");
                return null;
            }
            List<String> next = new ArrayList<String>();
            for (String base : out) {
                for (String v : values) {
                    next.add((base.isEmpty() ? "" : base + ",") + e.getKey() + "=" + v);
                }
            }
            out = next;
        }
        if (out.size() == 1 && out.get(0).isEmpty()) {
            out.clear();
        }
        return out;
    }

    private static List<String> strings(JsonElement element) {
        List<String> out = new ArrayList<String>();
        if (element == null || element.isJsonNull()) {
            return out;
        }
        if (element.isJsonArray()) {
            for (JsonElement e : element.getAsJsonArray()) {
                out.addAll(strings(e));
            }
        } else if (element.isJsonPrimitive()) {
            out.add(element.getAsString());
        }
        return out;
    }

    /** Writes the tag file the drop-in pack holds (replacing an earlier import). */
    public static void write(Result result, File file) throws IOException {
        JsonObject tag = new JsonObject();
        tag.addProperty("replace", false);
        JsonArray values = new JsonArray();
        for (String id : result.entries) {
            JsonObject value = new JsonObject();
            value.add("id", new JsonPrimitive(id));
            value.addProperty("required", false);
            values.add(value);
        }
        tag.add("values", values);
        writeJson(tag, file);
    }

    private static void writeJson(JsonElement json, File file) throws IOException {
        File parent = file.getParentFile();
        if (parent != null && !parent.isDirectory() && !parent.mkdirs()) {
            throw new IOException("cannot make " + parent);
        }
        try (Writer out = Files.newBufferedWriter(file.toPath(), StandardCharsets.UTF_8)) {
            new GsonBuilder().setPrettyPrinting().create().toJson(json, out);
        }
    }

    /** Reads {@code source}, writes the drop-in pack, and reloads tags. */
    public static Result run(File source) throws IOException {
        Result result = new Result();
        read(result, new String(Files.readAllBytes(source.toPath()), StandardCharsets.UTF_8), true);
        File refused = new File(source.getParentFile(), "blacklist.jsonc");
        if (refused.isFile() && !refused.equals(source)) {
            read(result, new String(Files.readAllBytes(refused.toPath()), StandardCharsets.UTF_8), false);
        }
        write(result, target());
        writeJson(result.rules, rulesTarget());
        Tags.reload();
        return result;
    }

}
