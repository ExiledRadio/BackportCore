package com.exiledradio.backportcore.datapack.registry;

import com.exiledradio.backportcore.BackportCore;
import com.exiledradio.backportcore.datapack.PackFormat;
import com.exiledradio.backportcore.datapack.WorldPackSync;
import com.exiledradio.backportcore.util.ResourceIds;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;

import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.nbt.NBTTagList;
import net.minecraft.nbt.NBTTagString;

import javax.annotation.Nullable;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * The data-driven registries a client draws (trims, banner patterns, paintings, mob variants, songs) from the server's
 * packs: {@link WorldPackSync}'s part {@code registries}. The client reads the server's pack files in place of its own
 * packs', and goes back to its own when it leaves.
 *
 * @since 1.9.0
 */
public final class RegistrySync {

    /** The tag folders these registries ask on a client. */
    private static final List<String> TAGS = Arrays.asList("painting_variant", "banner_pattern");

    /** Client, on a server: the server's pack files by folder, and its tags ({@code <folder> <id>}); else null. */
    @Nullable
    private static volatile Map<String, List<RegistryFiles.Entry>> files;
    @Nullable
    private static volatile Map<String, Set<String>> tags;

    private RegistrySync() {
    }

    /** Core's pre-init. */
    public static void init() {
        WorldPackSync.register("registries", new WorldPackSync.Part() {
            @Override
            public NBTTagCompound write() {
                return RegistrySync.write();
            }

            @Override
            public void read(NBTTagCompound tag) {
                RegistrySync.read(tag);
            }

            @Override
            public void clear() {
                RegistrySync.clear();
            }
        });
    }

    /** @return the server's pack files of this folder, or null when this side reads its own */
    @Nullable
    static List<RegistryFiles.Entry> remote(String folder) {
        Map<String, List<RegistryFiles.Entry>> f = files;
        return f == null ? null : f.get(folder);
    }

    /** @return the server's members of a tag ({@code "painting_variant minecraft:placeable"}), or null */
    @Nullable
    static Set<String> remoteTag(String key) {
        Map<String, Set<String>> t = tags;
        return t == null ? null : t.get(key);
    }

    /** @return the part as a server would send it now */
    public static NBTTagCompound write() {
        NBTTagCompound out = new NBTTagCompound();
        NBTTagCompound folders = new NBTTagCompound();
        for (DataRegistry<?> r : DataRegistries.all()) {
            if (r.serverOnly()) {
                continue;
            }
            for (String folder : r.folders()) {
                NBTTagList list = new NBTTagList();
                for (RegistryFiles.Entry e : RegistryFiles.all(true, folder).values()) {
                    if (!e.fromPack()) {
                        continue;
                    }
                    NBTTagCompound f = new NBTTagCompound();
                    f.setString("id", e.id.toString());
                    f.setString("json", ("trim_pattern".equals(folder) ? PackTrims.withTemplate(e.id, e.json) : e.json).toString());
                    f.setInteger("major", e.format.major);
                    f.setInteger("minor", e.format.minor);
                    list.appendTag(f);
                }
                folders.setTag(folder, list);
            }
        }
        out.setTag("folders", folders);
        NBTTagCompound tagList = new NBTTagCompound();
        for (String folder : TAGS) {
            for (String id : RegistryTags.ids(folder)) {
                NBTTagList members = new NBTTagList();
                for (String m : RegistryTags.members(folder, id, true)) {
                    members.appendTag(new NBTTagString(m));
                }
                tagList.setTag(folder + " " + id, members);
            }
        }
        out.setTag("tags", tagList);
        out.setTag("ints", MobVariants.writeInts());
        return out;
    }

    /** Client: the server's. */
    public static void read(NBTTagCompound tag) {
        if (files == null && tag.equals(write())) {
            return; // this client's own packs say the same
        }
        Map<String, List<RegistryFiles.Entry>> f = new HashMap<String, List<RegistryFiles.Entry>>();
        NBTTagCompound folders = tag.getCompoundTag("folders");
        for (String folder : folders.getKeySet()) {
            List<RegistryFiles.Entry> list = new ArrayList<RegistryFiles.Entry>();
            NBTTagList in = folders.getTagList(folder, 10);
            for (int i = 0; i < in.tagCount(); i++) {
                NBTTagCompound e = in.getCompoundTagAt(i);
                try {
                    JsonObject json = new JsonParser().parse(e.getString("json")).getAsJsonObject();
                    list.add(new RegistryFiles.Entry(ResourceIds.of(e.getString("id")), json, new PackFormat(e.getInteger("major"), e.getInteger("minor")),
                            "the server's " + folder + " " + e.getString("id")));
                } catch (RuntimeException ex) {
                    BackportCore.LOGGER.warn("Data packs: {} {} from the server does not read here: {}", folder, e.getString("id"), ex.toString());
                }
            }
            f.put(folder, list);
        }
        Map<String, Set<String>> t = new HashMap<String, Set<String>>();
        NBTTagCompound tagList = tag.getCompoundTag("tags");
        for (String key : tagList.getKeySet()) {
            NBTTagList members = tagList.getTagList(key, 8);
            Set<String> set = new LinkedHashSet<String>();
            for (int i = 0; i < members.tagCount(); i++) {
                set.add(members.getStringTagAt(i));
            }
            t.put(key, set);
        }
        files = f;
        tags = t;
        MobVariants.readInts(tag.getCompoundTag("ints"));
        DataRegistries.reloadShared();
    }

    /** Client: left the server; its own packs again. */
    public static void clear() {
        if (files != null) {
            files = null;
            tags = null;
            MobVariants.readInts(null);
            DataRegistries.reloadShared();
        }
    }
}
