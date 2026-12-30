package com.exiledradio.backportcore.tag;

import com.exiledradio.backportcore.BackportCore;
import com.exiledradio.backportcore.datapack.PackFolders;
import com.exiledradio.backportcore.datapack.PackFormat;
import com.exiledradio.backportcore.structure.DataPacks;
import com.exiledradio.backportcore.structure.DataTags;
import com.exiledradio.backportcore.structure.WorldFiles;

import com.google.gson.JsonElement;
import com.google.gson.JsonParser;

import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.nbt.NBTTagList;
import net.minecraft.util.ResourceLocation;

import javax.annotation.Nullable;
import java.io.File;
import java.io.IOException;
import java.io.InputStreamReader;
import java.io.Reader;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Tags from a world's own data packs ({@code <world>/datapacks/<pack>/data/<ns>/tags/...}), as today's game reads them
 * when the world loads and on {@code /reload}: merged on top of the jars' and the global packs' copies
 * ({@link TagFiles#setWorld}). A server reads them from the world; a client with Core 1.9.0 or later gets the same
 * files from the server ({@code datapack.WorldPackSync}), so both sides agree on what each tag holds. Item tags reach the
 * Ore Dictionary too ({@link PackTagOres}).
 *
 * @since 1.9.0
 */
public final class WorldTags {

    /** For the report and the self-test: tag files read from the world's packs at the last load. */
    private static volatile int files;

    private WorldTags() {
    }

    /** Server: reads the world's packs' tag files and puts them on top of the others. */
    public static void load() {
        Map<String, List<DataPacks.Sourced>> out = new LinkedHashMap<String, List<DataPacks.Sourced>>();
        int n = 0;
        for (TagRegistry registry : TagRegistry.values()) {
            for (String folder : registry.folders()) {
                for (ResourceLocation id : WorldFiles.list("tags/" + folder, ".json").keySet()) {
                    String path = TagFiles.path(folder, id.toString());
                    List<DataPacks.Sourced> copies = new ArrayList<DataPacks.Sourced>();
                    for (WorldFiles.Sourced s : WorldFiles.copies(path)) {
                        JsonElement json = read(s.file);
                        if (json != null) {
                            copies.add(DataPacks.Sourced.of(json, s.format));
                        }
                    }
                    if (!copies.isEmpty()) {
                        out.put(path, copies);
                        n += copies.size();
                    }
                }
            }
        }
        files = n;
        set(out);
        if (n > 0) {
            BackportCore.LOGGER.info("World data pack tags: {} files.", n);
        }
    }

    /** Drops the world's tags (the world closed, or a client left its server). */
    public static void clear() {
        files = 0;
        if (!TagFiles.world().isEmpty()) {
            set(null);
        }
    }

    private static void set(@Nullable Map<String, List<DataPacks.Sourced>> copies) {
        TagFiles.setWorld(copies);
        Tags.filesChanged();
        // Biome tags are read by structure.DataTags, which keeps its own cache.
        DataTags.clear();
    }

    // ---- sync

    /** @return the world's tag files for the sync packet: {@code files: [{path, json, major, minor}]} */
    public static NBTTagCompound write() {
        NBTTagCompound out = new NBTTagCompound();
        NBTTagList list = new NBTTagList();
        for (Map.Entry<String, List<DataPacks.Sourced>> e : TagFiles.world().entrySet()) {
            for (DataPacks.Sourced s : e.getValue()) {
                NBTTagCompound f = new NBTTagCompound();
                f.setString("path", e.getKey());
                f.setString("json", s.json.toString());
                if (s.format != null) {
                    f.setInteger("major", s.format.major);
                    f.setInteger("minor", s.format.minor);
                }
                list.appendTag(f);
            }
        }
        out.setTag("files", list);
        return out;
    }

    /** Client: the server's world tags in place of any before. */
    public static void read(NBTTagCompound tag) {
        Map<String, List<DataPacks.Sourced>> out = new LinkedHashMap<String, List<DataPacks.Sourced>>();
        NBTTagList list = tag.getTagList("files", 10);
        for (int i = 0; i < list.tagCount(); i++) {
            NBTTagCompound f = list.getCompoundTagAt(i);
            JsonElement json;
            try {
                json = new JsonParser().parse(f.getString("json"));
            } catch (RuntimeException e) {
                continue;
            }
            PackFormat format = f.hasKey("major") ? new PackFormat(f.getInteger("major"), f.getInteger("minor")) : null;
            List<DataPacks.Sourced> copies = out.get(f.getString("path"));
            if (copies == null) {
                copies = new ArrayList<DataPacks.Sourced>();
                out.put(f.getString("path"), copies);
            }
            copies.add(DataPacks.Sourced.of(json, format));
        }
        files = list.tagCount();
        set(out.isEmpty() ? null : out);
    }

    @Nullable
    private static JsonElement read(File file) {
        try (Reader r = new InputStreamReader(PackFolders.open(file), StandardCharsets.UTF_8)) {
            return new JsonParser().parse(r);
        } catch (IOException | RuntimeException e) {
            BackportCore.LOGGER.error("Could not read world data pack tag file {}.", file, e);
            return null;
        }
    }

    public static int files() {
        return files;
    }
}
