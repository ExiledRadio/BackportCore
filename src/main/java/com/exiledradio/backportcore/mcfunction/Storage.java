package com.exiledradio.backportcore.mcfunction;

import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.server.MinecraftServer;
import net.minecraft.util.ResourceLocation;
import net.minecraft.world.storage.MapStorage;
import net.minecraft.world.storage.WorldSavedData;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;

/**
 * Today's command storage ({@code /data ... storage <id>}): one compound per id, saved per namespace as
 * {@code data/command_storage_<namespace>.dat}, the file name and layout today's game uses
 * ({@code {contents: {<path>: {...}}}}), so a world taken to a newer version keeps it.
 *
 * @since 1.9.0
 */
public final class Storage extends WorldSavedData {

    private final Map<String, NBTTagCompound> contents = new TreeMap<String, NBTTagCompound>();

    public Storage(String name) {
        super(name);
    }

    private static Storage file(MinecraftServer server, String namespace, boolean create) {
        MapStorage storage = server.getWorld(0).getMapStorage();
        String name = "command_storage_" + namespace;
        Storage s = (Storage) storage.getOrLoadData(Storage.class, name);
        if (s == null && create) {
            s = new Storage(name);
            storage.setData(name, s);
        }
        return s;
    }

    /** @return a copy of the storage's compound (empty when there is none) */
    public static NBTTagCompound get(MinecraftServer server, ResourceLocation id) {
        Storage s = file(server, id.getNamespace(), false);
        NBTTagCompound c = s == null ? null : s.contents.get(id.getPath());
        return c == null ? new NBTTagCompound() : c.copy();
    }

    /** Replaces the storage's compound; an empty one removes it. */
    public static void set(MinecraftServer server, ResourceLocation id, NBTTagCompound value) {
        Storage s = file(server, id.getNamespace(), true);
        if (value.isEmpty()) {
            s.contents.remove(id.getPath());
        } else {
            s.contents.put(id.getPath(), value.copy());
        }
        s.markDirty();
    }

    /** @return every storage id with data, in the namespaces loaded so far */
    public static List<ResourceLocation> ids(MinecraftServer server, String namespace) {
        List<ResourceLocation> out = new ArrayList<ResourceLocation>();
        Storage s = file(server, namespace, false);
        if (s != null) {
            for (String path : s.contents.keySet()) {
                out.add(new ResourceLocation(namespace, path));
            }
        }
        return out;
    }

    @Override
    public void readFromNBT(NBTTagCompound nbt) {
        contents.clear();
        NBTTagCompound c = nbt.getCompoundTag("contents");
        for (String k : c.getKeySet()) {
            contents.put(k, c.getCompoundTag(k));
        }
    }

    @Override
    public NBTTagCompound writeToNBT(NBTTagCompound nbt) {
        NBTTagCompound c = new NBTTagCompound();
        for (Map.Entry<String, NBTTagCompound> e : contents.entrySet()) {
            c.setTag(e.getKey(), e.getValue().copy());
        }
        nbt.setTag("contents", c);
        return nbt;
    }
}
