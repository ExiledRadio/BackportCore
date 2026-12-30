package com.exiledradio.backportcore.datapack.registry;

import com.exiledradio.backportcore.BackportCore;
import com.exiledradio.backportcore.datapack.PackFolders;
import com.exiledradio.backportcore.datapack.PackRepository;
import com.exiledradio.backportcore.structure.WorldFiles;
import com.exiledradio.backportcore.tag.TagEntry;
import com.exiledradio.backportcore.tag.TagFiles;
import com.exiledradio.backportcore.util.ResourceIds;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;

import net.minecraft.util.ResourceLocation;

import java.io.File;
import java.io.InputStreamReader;
import java.io.Reader;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeSet;

/**
 * Tags of the data-driven registries ({@code tags/damage_type/}, {@code tags/painting_variant/},
 * {@code tags/banner_pattern/}, {@code tags/villager_trade/}): ids, {@code #tag} references and optional entries, as
 * today's game merges them. Members are string ids; whether a registry holds each one is the caller's question.
 * Worked out on first ask after each registry load, and cached until the next.
 *
 * @since 1.9.0
 */
public final class RegistryTags {

    private static final Map<String, Set<String>> CACHE = new HashMap<String, Set<String>>();
    private static int generation = -1;

    private RegistryTags() {
    }

    /** Forgets every tag: {@link DataRegistries} loaded again. */
    static synchronized void forget() {
        CACHE.clear();
        TagFiles.forget();
    }

    /**
     * @param folder the registry's tag folder ({@code damage_type})
     * @param tag    {@code minecraft:bypasses_armor}, with or without {@code #}
     * @param world  true to read the world's packs too (a server-only registry)
     * @return every member id, in order; empty for a tag no file has
     */
    public static synchronized Set<String> members(String folder, String tag, boolean world) {
        String id = DataRegistry.normalize(tag);
        Set<String> remote = RegistrySync.remoteTag(folder + " " + id);
        if (remote != null) {
            return remote;
        }
        String key = folder + " " + id + (world ? " w" : "");
        Set<String> out = CACHE.get(key);
        if (out == null) {
            out = new LinkedHashSet<String>();
            resolve(folder, id, world, out, new HashSet<String>());
            out = Collections.unmodifiableSet(out);
            CACHE.put(key, out);
        }
        return out;
    }

    /** @return every tag id under this folder, the open world's packs' too */
    static Set<String> ids(String folder) {
        Set<String> out = new TreeSet<String>(TagFiles.ids(Collections.singletonList(folder)));
        for (ResourceLocation id : WorldFiles.list("tags/" + folder, ".json").keySet()) {
            out.add(id.toString());
        }
        return out;
    }

    /** @return true when the tag has the id */
    public static boolean contains(String folder, String tag, String id, boolean world) {
        return members(folder, tag, world).contains(DataRegistry.normalize(id));
    }

    /** @return the tag ids under this folder that have the id (a reverse lookup, for dumps and reports) */
    public static Set<String> tagsOf(String folder, String id, boolean world) {
        Set<String> out = new TreeSet<String>();
        for (String t : ids(folder)) {
            if (contains(folder, t, id, world)) {
                out.add(t);
            }
        }
        return out;
    }

    private static void resolve(String folder, String id, boolean world, Set<String> out, Set<String> visiting) {
        if (!visiting.add(id)) {
            BackportCore.LOGGER.warn("Data packs: tag #{} of {} refers to itself; the loop is cut.", id, folder);
            return;
        }
        List<TagEntry> entries = new ArrayList<TagEntry>(TagFiles.entries(Collections.singletonList(folder), id,
                Collections.<TagEntry>emptyList()));
        if (world && PackRepository.active()) {
            try {
                WorldFiles.Sourced w = WorldFiles.dataSourced("tags/" + folder, ResourceIds.of(id), ".json");
                if (w != null) {
                    JsonObject o = read(w.file);
                    if (o != null) {
                        if (o.has("replace") && o.get("replace").getAsBoolean()) {
                            entries.clear();
                        }
                        if (o.has("values")) {
                            for (JsonElement v : o.getAsJsonArray("values")) {
                                entries.add(TagEntry.read(v, w.file.getPath(), w.format));
                            }
                        }
                    }
                }
            } catch (RuntimeException e) {
                BackportCore.LOGGER.error("Data packs: world tag #{} of {} cannot be read ({}).", id, folder, e.toString());
            }
        }
        for (TagEntry e : entries) {
            String member = DataRegistry.normalize(e.id);
            if (e.tag) {
                resolve(folder, member, world, out, visiting);
            } else {
                out.add(member);
            }
        }
        visiting.remove(id);
    }

    private static JsonObject read(File file) {
        try (Reader r = new InputStreamReader(PackFolders.open(file), StandardCharsets.UTF_8)) {
            JsonElement e = new JsonParser().parse(r);
            return e.isJsonObject() ? e.getAsJsonObject() : null;
        } catch (Exception e) {
            BackportCore.LOGGER.warn("Data packs: the tag file {} cannot be read; it is left out.", file, e);
            return null;
        }
    }
}
