package com.exiledradio.backportcore.datapack;

import com.exiledradio.backportcore.BackportCore;
import com.exiledradio.backportcore.structure.DataPacks;
import com.exiledradio.backportcore.structure.WorldFiles;

import com.google.gson.JsonElement;
import com.google.gson.JsonParser;

import net.minecraft.util.ResourceLocation;

import javax.annotation.Nullable;
import java.io.File;
import java.io.FileInputStream;
import java.io.IOException;
import java.io.InputStreamReader;
import java.io.Reader;
import java.nio.charset.StandardCharsets;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * A data pack's JSON file by folder and id, the way today's game finds it: the world's packs above the global ones
 * ({@code config/backportcore/datapacks/}), the topmost copy. A mod jar's {@code data/} is not a data pack and is not
 * read here. Each folder is tried in the order given, so {@code {"predicate", "predicates"}} reads 1.21's name before
 * 1.13-1.20's.
 *
 * @since 1.9.0
 */
public final class PackFiles {

    private PackFiles() {
    }

    /** A pack's file: its JSON, the format it is written for, and where it is (for messages). */
    public static final class Found {
        public final JsonElement json;
        @Nullable
        public final PackFormat format;
        public final String path;

        Found(JsonElement json, @Nullable PackFormat format, String path) {
            this.json = json;
            this.format = format;
            this.path = path;
        }
    }

    /** @return the topmost data pack's file of that id under one of the folders, or null (also with data packs off) */
    @Nullable
    public static Found find(String[] folders, ResourceLocation id) {
        if (!PackRepository.active()) {
            return null;
        }
        for (String folder : folders) {
            WorldFiles.Sourced w = WorldFiles.dataSourced(folder, id, ".json");
            if (w != null) {
                JsonElement json = read(w.file);
                if (json != null) {
                    return new Found(json, w.format, w.file.getPath());
                }
            }
        }
        for (String folder : folders) {
            String file = "data/" + id.getNamespace() + "/" + folder + "/" + id.getPath() + ".json";
            List<DataPacks.Sourced> copies = DataPacks.jsonAllSourced(file);
            for (int i = copies.size() - 1; i >= 0; i--) {
                DataPacks.Sourced c = copies.get(i);
                if (c.format != null) {
                    return new Found(c.json, c.format, file);
                }
            }
        }
        return null;
    }

    /** {@link #find(String[], ResourceLocation)} for an id written {@code ns:path} or {@code path}. */
    @Nullable
    public static Found find(String[] folders, String id) {
        try {
            return find(folders, id.indexOf(':') < 0 ? new ResourceLocation("minecraft", id) : new ResourceLocation(id));
        } catch (RuntimeException e) {
            return null;
        }
    }

    /** @return every data pack file under the folders, the topmost copy of each id, in id order of first sight */
    public static Map<ResourceLocation, Found> all(String[] folders) {
        Map<ResourceLocation, Found> out = new LinkedHashMap<ResourceLocation, Found>();
        if (!PackRepository.active()) {
            return out;
        }
        for (String folder : folders) {
            for (ResourceLocation id : DataPacks.list(folder, ".json").keySet()) {
                if (!out.containsKey(id)) {
                    Found f = find(folders, id);
                    if (f != null) {
                        out.put(id, f);
                    }
                }
            }
            for (ResourceLocation id : WorldFiles.list(folder, ".json").keySet()) {
                if (!out.containsKey(id)) {
                    Found f = find(folders, id);
                    if (f != null) {
                        out.put(id, f);
                    }
                }
            }
        }
        return out;
    }

    @Nullable
    private static JsonElement read(File file) {
        try (Reader r = new InputStreamReader(new FileInputStream(file), StandardCharsets.UTF_8)) {
            return new JsonParser().parse(r);
        } catch (IOException | RuntimeException e) {
            BackportCore.LOGGER.error("Could not read data pack file {}.", file, e);
            return null;
        }
    }
}
