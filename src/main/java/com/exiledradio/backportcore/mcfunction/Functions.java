package com.exiledradio.backportcore.mcfunction;

import com.exiledradio.backportcore.BackportCore;
import com.exiledradio.backportcore.brigadier.exceptions.CommandSyntaxException;
import com.exiledradio.backportcore.smithing.TrimRecipes;
import com.exiledradio.backportcore.util.ResourceIds;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;

import net.minecraft.server.MinecraftServer;
import net.minecraft.util.ResourceLocation;

import javax.annotation.Nullable;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collection;
import java.util.Collections;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;

/**
 * Pack functions: every {@code .mcfunction} under {@code function/} (1.21) and {@code functions/} (1.13-1.20.6), the
 * function tags ({@code tags/function/}, {@code tags/functions/}), {@code #minecraft:load} after every load and
 * {@code #minecraft:tick} every tick, as today's {@code ServerFunctionManager} runs them. 1.12.2's own functions
 * ({@code <world>/data/functions/}) stay 1.12.2's.
 *
 * @since 1.9.0
 */
public final class Functions {

    /** Today's {@code function-permission-level} default. */
    public static final int LEVEL = 2;
    public static final ResourceLocation TICK = new ResourceLocation("minecraft", "tick");
    public static final ResourceLocation LOAD = new ResourceLocation("minecraft", "load");

    private static volatile Functions current;

    private final Map<ResourceLocation, McFunction> functions;
    private final Map<ResourceLocation, List<McFunction>> tags;
    /** Function file -> why it did not load. */
    public final Map<ResourceLocation, String> failed;
    private List<McFunction> ticking;
    private boolean loadPending = true;

    private Functions(Map<ResourceLocation, McFunction> functions, Map<ResourceLocation, List<McFunction>> tags,
                      Map<ResourceLocation, String> failed) {
        this.functions = functions;
        this.tags = tags;
        this.failed = failed;
        this.ticking = tag(TICK);
    }

    @Nullable
    public static Functions get() {
        return current;
    }

    public static void stop() {
        current = null;
    }

    /** Reads every pack's functions and tags again; {@code #minecraft:load} runs on the next tick. */
    public static Functions reload(Engine engine) {
        long start = System.nanoTime();
        Map<ResourceLocation, McFunction> functions = new TreeMap<ResourceLocation, McFunction>(Functions::compare);
        Map<ResourceLocation, String> failed = new TreeMap<ResourceLocation, String>(Functions::compare);
        for (Map.Entry<ResourceLocation, List<PackText.Copy>> e : PackText.all(new String[] {"functions", "function"}, ".mcfunction").entrySet()) {
            List<PackText.Copy> copies = e.getValue();
            PackText.Copy top = copies.get(copies.size() - 1);
            try {
                functions.put(e.getKey(), McFunction.parse(e.getKey(), Arrays.asList(top.text.split("\r?\n|\r", -1)), engine));
            } catch (IllegalArgumentException | StackOverflowError ex) {
                failed.put(e.getKey(), ex.getMessage());
                BackportCore.LOGGER.error("Failed to load function {} ({}): {}", e.getKey(), top.pack, ex.getMessage());
            }
        }
        Map<ResourceLocation, List<String>> tagEntries = readTags();
        Map<ResourceLocation, List<McFunction>> tags = new LinkedHashMap<ResourceLocation, List<McFunction>>();
        for (ResourceLocation id : tagEntries.keySet()) {
            tags.put(id, resolveTag(id, tagEntries, functions, new HashSet<ResourceLocation>()));
        }
        Functions f = new Functions(functions, tags, failed);
        current = f;
        // Functions can give items a trim material (provides_trim_material): the recipe viewer's trim pages read them again.
        TrimRecipes.forget();
        BackportCore.LOGGER.info("Loaded {} pack functions ({} failed) and {} function tags in {} ms.", functions.size(), failed.size(),
                tags.size(), (System.nanoTime() - start) / 1000000);
        return f;
    }

    private static int compare(ResourceLocation a, ResourceLocation b) {
        return a.toString().compareTo(b.toString());
    }

    /** Every function tag's entries, merged over every pack as today's tags merge ({@code replace} starts over). */
    private static Map<ResourceLocation, List<String>> readTags() {
        Map<ResourceLocation, List<String>> out = new LinkedHashMap<ResourceLocation, List<String>>();
        for (Map.Entry<ResourceLocation, List<PackText.Copy>> e : PackText.all(new String[] {"tags/functions", "tags/function"}, ".json").entrySet()) {
            List<String> entries = new ArrayList<String>();
            for (PackText.Copy c : e.getValue()) {
                try {
                    JsonElement json = new JsonParser().parse(c.text);
                    if (!json.isJsonObject()) {
                        continue;
                    }
                    JsonObject o = json.getAsJsonObject();
                    if (o.has("replace") && o.get("replace").getAsBoolean()) {
                        entries.clear();
                    }
                    JsonArray values = o.has("values") ? o.getAsJsonArray("values") : new JsonArray();
                    for (JsonElement v : values) {
                        if (v.isJsonObject()) {
                            JsonObject vo = v.getAsJsonObject();
                            boolean required = !vo.has("required") || vo.get("required").getAsBoolean();
                            entries.add((required ? "" : "?") + vo.get("id").getAsString());
                        } else {
                            entries.add(v.getAsString());
                        }
                    }
                } catch (RuntimeException ex) {
                    BackportCore.LOGGER.error("Function tag {} in {} cannot be read: {}", e.getKey(), c.pack, ex.toString());
                }
            }
            out.put(e.getKey(), entries);
        }
        return out;
    }

    private static List<McFunction> resolveTag(ResourceLocation id, Map<ResourceLocation, List<String>> entries,
                                               Map<ResourceLocation, McFunction> functions, Set<ResourceLocation> visiting) {
        Set<McFunction> out = new LinkedHashSet<McFunction>();
        if (!visiting.add(id)) {
            BackportCore.LOGGER.error("Function tag #{} includes itself.", id);
            return new ArrayList<McFunction>();
        }
        for (String raw : entries.getOrDefault(id, Collections.<String>emptyList())) {
            boolean optional = raw.startsWith("?");
            String e = optional ? raw.substring(1) : raw;
            if (e.startsWith("#")) {
                ResourceLocation tag = id(e.substring(1));
                if (entries.containsKey(tag)) {
                    out.addAll(resolveTag(tag, entries, functions, visiting));
                } else if (!optional) {
                    BackportCore.LOGGER.error("Function tag #{} names tag #{}, which no pack has.", id, tag);
                }
            } else {
                McFunction f = functions.get(id(e));
                if (f != null) {
                    out.add(f);
                } else if (!optional) {
                    BackportCore.LOGGER.error("Function tag #{} names function {}, which did not load.", id, e);
                }
            }
        }
        visiting.remove(id);
        return new ArrayList<McFunction>(out);
    }

    public static ResourceLocation id(String s) {
        return ResourceIds.of(s);
    }

    @Nullable
    public McFunction function(ResourceLocation id) {
        return functions.get(id);
    }

    public List<McFunction> tag(ResourceLocation id) {
        List<McFunction> t = tags.get(id);
        return t == null ? Collections.<McFunction>emptyList() : t;
    }

    public boolean hasTag(ResourceLocation id) {
        return tags.containsKey(id);
    }

    public Collection<ResourceLocation> functionIds() {
        return functions.keySet();
    }

    public Collection<ResourceLocation> tagIds() {
        return tags.keySet();
    }

    // ---- the game loop

    /** Runs {@code #minecraft:load} once after a (re)load, then {@code #minecraft:tick}; called at the start of each server tick. */
    public void tick(Engine engine, MinecraftServer server) {
        if (loadPending) {
            loadPending = false;
            runAll(engine, server, tag(LOAD), "load");
        }
        Schedule.tick(engine, server);
        if (!ticking.isEmpty()) {
            runAll(engine, server, ticking, "tick");
        }
    }

    private static void runAll(Engine engine, MinecraftServer server, List<McFunction> list, String what) {
        Source source = Source.gameLoop(server);
        for (McFunction f : list) {
            try {
                Exec.call(engine, f, source, null);
            } catch (CommandSyntaxException e) {
                BackportCore.LOGGER.error("Function {} ({}) failed: {}", f.id, what, e.getMessage());
            } catch (RuntimeException e) {
                BackportCore.LOGGER.error("Function {} ({}) threw an error.", f.id, what, e);
            }
        }
    }
}
