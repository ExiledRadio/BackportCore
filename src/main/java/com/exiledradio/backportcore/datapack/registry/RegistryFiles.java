package com.exiledradio.backportcore.datapack.registry;

import com.exiledradio.backportcore.BackportCore;
import com.exiledradio.backportcore.datapack.PackFolders;
import com.exiledradio.backportcore.datapack.PackFormat;
import com.exiledradio.backportcore.datapack.PackRepository;
import com.exiledradio.backportcore.structure.DataPacks;
import com.exiledradio.backportcore.structure.WorldFiles;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;

import net.minecraft.util.ResourceLocation;

import javax.annotation.Nullable;
import java.io.File;
import java.io.IOException;
import java.io.InputStreamReader;
import java.io.Reader;
import java.nio.charset.StandardCharsets;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * The files of one data-driven registry ({@code painting_variant/}, {@code damage_type/}, ...): every id's topmost
 * copy. Mod jars come lowest (Core's own copy of today's vanilla files, a backport's), then the global data packs
 * ({@code config/backportcore/datapacks/}), then, for a registry only the server reads, the world's packs.
 *
 * <p>Unlike {@link com.exiledradio.backportcore.datapack.PackFiles}, a jar's copy counts: it is the built-in layer a
 * pack overrides, as vanilla's own files are on today's game.
 *
 * @since 1.9.0
 */
public final class RegistryFiles {

    private RegistryFiles() {
    }

    /** One file: its id, JSON, the format its pack writes for (null for a jar's), and where it is. */
    public static final class Entry {
        public final ResourceLocation id;
        public final JsonObject json;
        @Nullable
        public final PackFormat format;
        public final String path;

        Entry(ResourceLocation id, JsonObject json, @Nullable PackFormat format, String path) {
            this.id = id;
            this.json = json;
            this.format = format;
            this.path = path;
        }

        /** @return true when a data pack has the file (not a mod jar) */
        public boolean fromPack() {
            return this.format != null;
        }
    }

    /**
     * @param folders the registry's folders, each read in turn (a later folder's file of the same id wins)
     * @param world   true to read the open world's packs too
     * @return id to topmost copy, in the order first seen (jars first)
     */
    public static Map<ResourceLocation, Entry> all(boolean world, String... folders) {
        Map<ResourceLocation, Entry> out = new LinkedHashMap<ResourceLocation, Entry>();
        for (String folder : folders) {
            List<Entry> remote = RegistrySync.remote(folder);
            for (Map.Entry<ResourceLocation, String> e : DataPacks.list(folder, ".json").entrySet()) {
                Entry top = global(e.getKey(), e.getValue());
                // On a server with Core, its packs' files take the place of this client's.
                if (top != null && (remote == null || !top.fromPack())) {
                    out.put(e.getKey(), top);
                }
            }
            if (remote != null) {
                for (Entry e : remote) {
                    out.put(e.id, e);
                }
                continue;
            }
            if (world && PackRepository.active()) {
                for (ResourceLocation id : WorldFiles.list(folder, ".json").keySet()) {
                    WorldFiles.Sourced w = WorldFiles.dataSourced(folder, id, ".json");
                    JsonElement json = w == null ? null : read(w.file);
                    if (json != null && json.isJsonObject()) {
                        out.put(id, new Entry(id, json.getAsJsonObject(), w.format, w.file.getPath()));
                    }
                }
            }
        }
        return out;
    }

    /** @return the topmost copy of one id in the jars and global packs, or null */
    @Nullable
    private static Entry global(ResourceLocation id, String path) {
        List<DataPacks.Sourced> copies = DataPacks.jsonAllSourced(path);
        for (int i = copies.size() - 1; i >= 0; i--) {
            DataPacks.Sourced c = copies.get(i);
            if (c.format != null && !PackRepository.active()) {
                continue; // data packs are off: only the jars' copies count
            }
            if (!c.json.isJsonObject()) {
                BackportCore.LOGGER.error("Data pack file {} is not a JSON object; it is left out.", path);
                return null;
            }
            return new Entry(id, c.json.getAsJsonObject(), c.format, path);
        }
        return null;
    }

    @Nullable
    private static JsonElement read(File file) {
        try (Reader r = new InputStreamReader(PackFolders.open(file), StandardCharsets.UTF_8)) {
            return new JsonParser().parse(r);
        } catch (IOException | RuntimeException e) {
            BackportCore.LOGGER.error("Could not read data pack file {}.", file, e);
            return null;
        }
    }
}
