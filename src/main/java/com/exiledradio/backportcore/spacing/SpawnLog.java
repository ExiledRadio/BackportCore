package com.exiledradio.backportcore.spacing;

import com.exiledradio.backportcore.BackportCore;
import com.exiledradio.backportcore.CoreConfig;

import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.nbt.NBTTagList;
import net.minecraft.world.World;
import net.minecraft.world.storage.MapStorage;
import net.minecraft.world.storage.WorldSavedData;
import net.minecraftforge.common.util.Constants;

import javax.annotation.Nullable;
import java.util.LinkedHashMap;
import java.util.Map;

/**
 * The starts of managed sets that really ran in this dimension, and whether they built anything (a mod's own terrain
 * check can refuse a start: a dud). Saved as {@code data/backportcore_structure_spacing.dat} in the dimension's
 * folder. {@code /locate} answers from it where land is generated and from the grid beyond.
 *
 * @since 1.8.0
 */
public final class SpawnLog extends WorldSavedData {

    public static final String NAME = "backportcore_structure_spacing";

    /** "set@x,z" -> true (built) or false (dud). */
    private final Map<String, Boolean> starts = new LinkedHashMap<String, Boolean>();
    /** In the save's own data only: null until decided, then whether spacing runs in this save. */
    @Nullable
    private Boolean enabled;

    public SpawnLog(String name) {
        super(name);
    }

    public static SpawnLog of(World world) {
        MapStorage storage = world.getPerWorldStorage();
        SpawnLog data = (SpawnLog) storage.getOrLoadData(SpawnLog.class, NAME);
        if (data == null) {
            data = new SpawnLog(NAME);
            storage.setData(NAME, data);
        }
        return data;
    }

    /**
     * Whether managed sets place their structures in this save. Decided once per save and kept: on for a save whose
     * first chunk is populated with structure spacing installed (world time 0), off for a save made before, unless
     * {@code existingWorlds} is on in backportcore.cfg. Every dimension follows the overworld's save.
     */
    public boolean enabled(World world) {
        SpawnLog save = this.save(world);
        synchronized (save) {
            if (save.enabled == null) {
                save.enabled = world.getTotalWorldTime() == 0 || CoreConfig.structure.spacingExistingWorlds;
                save.markDirty();
                BackportCore.LOGGER.info("Structure spacing is {} in this save{}.",
                        save.enabled ? "on" : "off", save.enabled ? "" : " (made before it was installed; see spacingExistingWorlds)");
            }
            return save.enabled;
        }
    }

    private SpawnLog save(World world) {
        MapStorage storage = world.getMapStorage();
        if (storage == null) {
            return this;
        }
        SpawnLog data = (SpawnLog) storage.getOrLoadData(SpawnLog.class, NAME + "_save");
        if (data == null) {
            data = new SpawnLog(NAME + "_save");
            storage.setData(NAME + "_save", data);
        }
        return data;
    }

    private static String key(String set, int chunkX, int chunkZ) {
        return set + "@" + chunkX + "," + chunkZ;
    }

    /** @return true where the start built, false where it ran and built nothing, null where it has not run */
    @Nullable
    public synchronized Boolean built(String set, int chunkX, int chunkZ) {
        return this.starts.get(key(set, chunkX, chunkZ));
    }

    public synchronized void record(String set, int chunkX, int chunkZ, boolean built) {
        Boolean old = this.starts.put(key(set, chunkX, chunkZ), built);
        if (old == null || old != built) {
            this.markDirty();
        }
    }

    /** @return {built, duds} for a set, or for every set when {@code set} is null */
    public synchronized int[] counts(@Nullable String set) {
        int[] out = new int[2];
        for (Map.Entry<String, Boolean> e : this.starts.entrySet()) {
            if (set == null || e.getKey().startsWith(set + "@")) {
                out[e.getValue() ? 0 : 1]++;
            }
        }
        return out;
    }

    @Override
    public synchronized void readFromNBT(NBTTagCompound nbt) {
        this.starts.clear();
        this.enabled = nbt.hasKey("enabled") ? nbt.getBoolean("enabled") : null;
        NBTTagList list = nbt.getTagList("starts", Constants.NBT.TAG_COMPOUND);
        for (int i = 0; i < list.tagCount(); i++) {
            NBTTagCompound c = list.getCompoundTagAt(i);
            this.starts.put(key(c.getString("set"), c.getInteger("x"), c.getInteger("z")), c.getBoolean("built"));
        }
    }

    @Override
    public synchronized NBTTagCompound writeToNBT(NBTTagCompound nbt) {
        NBTTagList list = new NBTTagList();
        for (Map.Entry<String, Boolean> e : this.starts.entrySet()) {
            String k = e.getKey();
            int at = k.lastIndexOf('@');
            int comma = k.lastIndexOf(',');
            NBTTagCompound c = new NBTTagCompound();
            c.setString("set", k.substring(0, at));
            c.setInteger("x", Integer.parseInt(k.substring(at + 1, comma)));
            c.setInteger("z", Integer.parseInt(k.substring(comma + 1)));
            c.setBoolean("built", e.getValue());
            list.appendTag(c);
        }
        nbt.setTag("starts", list);
        if (this.enabled != null) {
            nbt.setBoolean("enabled", this.enabled);
        }
        return nbt;
    }
}
