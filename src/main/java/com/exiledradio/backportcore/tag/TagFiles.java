package com.exiledradio.backportcore.tag;

import com.exiledradio.backportcore.BackportCore;
import com.exiledradio.backportcore.structure.DataPacks;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;

import net.minecraft.util.ResourceLocation;

import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeSet;

import javax.annotation.Nullable;

/**
 * Reads tag files the way today's game merges them: every copy of {@code data/<ns>/tags/<folder>/<path>.json} in the
 * mod jars and class path folders, then in the drop-in packs ({@link DataPacks}), in that order. Each copy adds its
 * {@code values}; one with {@code "replace": true} first drops everything before it, including what code and the Ore
 * Dictionary bridge added.
 *
 * @since 1.6.0
 */
public final class TagFiles {

    /** Every tag file's path in the jars, class path folders and drop-in packs, per folder; null until listed. */
    private static Map<String, Set<String>> existing;

    /**
     * The world's data packs' copies of each tag file, by path ({@code data/<ns>/tags/<folder>/<path>.json}), lowest
     * pack first: read from the world on a server, from the server's sync packet on a client. Merged after the jars'
     * and the global packs' copies, as today's game puts a world's packs on top. Since 1.9.0.
     */
    private static volatile Map<String, List<DataPacks.Sourced>> world = Collections.emptyMap();

    private TagFiles() {
    }

    /** Sets the world packs' tag files (null: none); call {@link Tags#filesChanged} after. Since 1.9.0. */
    public static void setWorld(@Nullable Map<String, List<DataPacks.Sourced>> copies) {
        world = copies == null ? Collections.<String, List<DataPacks.Sourced>>emptyMap() : copies;
        forget();
    }

    /** @return the world packs' tag files by path (empty with none) */
    public static Map<String, List<DataPacks.Sourced>> world() {
        return world;
    }

    /** Lists the files again on next use: the drop-in packs or the files changed. */
    public static synchronized void forget() {
        existing = null;
    }

    /** @return true if some jar, folder or pack has this file (one listing per load, not a class path search) */
    private static synchronized boolean listed(String folder, String path) {
        if (existing == null) {
            existing = new HashMap<String, Set<String>>();
        }
        Set<String> paths = existing.get(folder);
        if (paths == null) {
            paths = new HashSet<String>(DataPacks.list("tags/" + folder, ".json").values());
            existing.put(folder, paths);
        }
        return paths.contains(path);
    }

    /** @return {@code data/<ns>/tags/<folder>/<path>.json} */
    public static String path(String folder, String id) {
        int colon = id.indexOf(':');
        return "data/" + id.substring(0, colon) + "/tags/" + folder + "/" + id.substring(colon + 1) + ".json";
    }

    /**
     * @param folders the registry's tag folders, older first ({@code blocks} then {@code block})
     * @param id      {@code namespace:path}
     * @param base    what comes before every file (code and the Ore Dictionary bridge)
     * @return the merged entries, in order
     */
    public static List<TagEntry> entries(List<String> folders, String id, List<TagEntry> base) {
        return read(folders, id, base).entries;
    }

    /** What {@link #read} found. */
    public static final class Merged {
        public final List<TagEntry> entries = new ArrayList<TagEntry>();
        /** Some file has the tag (even with no values). */
        public boolean anyFile;
    }

    /** {@link #entries}, and whether any file has the tag. */
    public static Merged read(List<String> folders, String id, List<TagEntry> base) {
        Merged merged = new Merged();
        List<TagEntry> out = merged.entries;
        out.addAll(base);
        for (String folder : folders) {
            String path = path(folder, id);
            List<DataPacks.Sourced> worldCopies = world.get(path);
            if (!listed(folder, path) && worldCopies == null) {
                continue;
            }
            List<DataPacks.Sourced> copies = new ArrayList<DataPacks.Sourced>();
            if (listed(folder, path)) {
                copies.addAll(DataPacks.jsonAllSourced(path));
            }
            if (worldCopies != null) {
                copies.addAll(worldCopies);
            }
            for (DataPacks.Sourced copy : copies) {
                JsonElement file = copy.json;
                merged.anyFile = true;
                if (!file.isJsonObject()) {
                    BackportCore.LOGGER.error("Tag file {} is not a JSON object; it is left out.", path);
                    continue;
                }
                JsonObject o = file.getAsJsonObject();
                if (o.has("replace") && o.get("replace").getAsBoolean()) {
                    out.clear();
                }
                if (!o.has("values")) {
                    continue;
                }
                for (JsonElement v : o.getAsJsonArray("values")) {
                    try {
                        out.add(TagEntry.read(v, path, copy.format));
                    } catch (RuntimeException e) {
                        BackportCore.LOGGER.error("Tag file {}: entry {} cannot be read ({}); it is left out.", path, v, e.getMessage());
                    }
                }
            }
        }
        return merged;
    }

    /** @return every tag id some file has, in these folders, sorted */
    public static Set<String> ids(List<String> folders) {
        Set<String> out = new TreeSet<String>();
        for (String folder : folders) {
            for (ResourceLocation id : DataPacks.list("tags/" + folder, ".json").keySet()) {
                out.add(id.toString());
            }
            String prefix = "/tags/" + folder + "/";
            for (String path : world.keySet()) {
                // data/<ns>/tags/<folder>/<path>.json
                int at = path.indexOf(prefix);
                if (path.startsWith("data/") && at > 5 && path.endsWith(".json")) {
                    out.add(path.substring(5, at) + ":" + path.substring(at + prefix.length(), path.length() - 5));
                }
            }
        }
        return out;
    }
}
