package com.exiledradio.backportcore.worldgen;

import com.exiledradio.backportcore.BackportCore;
import com.exiledradio.backportcore.datapack.WorldEntries;
import com.exiledradio.backportcore.worldgen.pack.host.Chunk112;
import com.google.gson.GsonBuilder;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;

import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.nbt.NBTTagList;
import net.minecraft.world.storage.SaveHandler;
import net.minecraftforge.fml.common.registry.ForgeRegistries;

import java.io.File;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.StandardCopyOption;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;

/**
 * Where a world keeps its biomes' numbers past 255: {@code backportcore/biome_numbers.json}, not the list of every number
 * Forge puts in {@code level.dat} (patch P260). A game whose numbers end at 255 can't read that list with a higher one in
 * it, and then can't open the world: the world without Core has to go on with the similar biomes of its chunks' bytes. The
 * file also outlives a time without Core, so the numbers in chunks mean the same biomes after it.
 */
public final class BiomeNumbers {
    private static final String BIOMES = "minecraft:biomes";
    private static final int HIGHEST = 255;
    /** The file's, of the world last read or saved. */
    private static Map<String, Integer> known = new TreeMap<String, Integer>();
    private static File of;

    private BiomeNumbers() {
    }

    /** P260: Forge is about to read a save's numbers. */
    public static void read(NBTTagCompound fml, SaveHandler save) {
        try {
            read(fml, file(save.getWorldDirectory()));
        } catch (RuntimeException e) {
            BackportCore.LOGGER.error("This world's biome numbers past 255 can't be read.", e);
        }
    }

    /** P260: Forge has put every number in what {@code level.dat} will say. */
    public static void write(NBTTagCompound fml, SaveHandler save) {
        try {
            write(fml, file(save.getWorldDirectory()), WideBiomes.on());
        } catch (RuntimeException e) {
            BackportCore.LOGGER.error("This world's biome numbers past 255 can't be saved.", e);
        }
    }

    /** @return the biomes whose number past 255 this game can't use: it must not give them another. Before the world loads */
    public static Set<String> unusable(File world) {
        return WideBiomes.on() || Chunk112.others() ? new HashSet<String>() : load(file(world)).keySet();
    }

    private static File file(File world) {
        return new File(new File(world, "backportcore"), "biome_numbers.json");
    }

    private static NBTTagCompound biomes(NBTTagCompound fml) {
        return fml.getCompoundTag("Registries").getCompoundTag(BIOMES);
    }

    static synchronized void read(NBTTagCompound fml, File file) {
        known = load(file);
        of = file;
        NBTTagCompound biomes = biomes(fml);
        if (!biomes.hasKey("ids", 9)) {
            return;
        }
        NBTTagList ids = biomes.getTagList("ids", 10);
        int most = 0;
        for (int i = 0; i < ids.tagCount(); i++) {
            most = Math.max(most, ids.getCompoundTagAt(i).getInteger("V"));
        }
        if (WideBiomes.on() && (most > HIGHEST || !known.isEmpty())) {
            WorldEntries.wide(ForgeRegistries.BIOMES);
        }
        Map<String, Integer> before = new TreeMap<String, Integer>(known);
        join(ids, known, WorldEntries.highest(ForgeRegistries.BIOMES));
        if (!known.equals(before)) {
            save(file, known);
        }
    }

    /** Puts the file's numbers in a save's list, and takes out those the game has no room for (they stay in {@code known}). */
    static void join(NBTTagList ids, Map<String, Integer> known, int highest) {
        Set<String> names = new HashSet<String>();
        Set<Integer> numbers = new HashSet<Integer>();
        for (int i = ids.tagCount() - 1; i >= 0; i--) {
            NBTTagCompound one = ids.getCompoundTagAt(i);
            if (one.getInteger("V") > highest) {
                known.put(one.getString("K"), one.getInteger("V"));
                ids.removeTag(i);
            } else {
                names.add(one.getString("K"));
                numbers.add(one.getInteger("V"));
            }
        }
        for (Map.Entry<String, Integer> e : known.entrySet()) {
            if (e.getValue() <= highest && !names.contains(e.getKey()) && numbers.add(e.getValue())) {
                NBTTagCompound one = new NBTTagCompound();
                one.setString("K", e.getKey());
                one.setInteger("V", e.getValue());
                ids.appendTag(one);
            }
        }
    }

    static synchronized void write(NBTTagCompound fml, File file, boolean apart) {
        Map<String, Integer> before = file.equals(of) ? known : load(file);
        Map<String, Integer> now = new TreeMap<String, Integer>();
        NBTTagCompound biomes = biomes(fml);
        NBTTagList ids = biomes.getTagList("ids", 10);
        Set<String> names = new HashSet<String>();
        Set<Integer> numbers = new HashSet<Integer>();
        for (int i = ids.tagCount() - 1; i >= 0; i--) {
            NBTTagCompound one = ids.getCompoundTagAt(i);
            names.add(one.getString("K"));
            if (one.getInteger("V") > HIGHEST) {
                now.put(one.getString("K"), one.getInteger("V"));
                numbers.add(one.getInteger("V"));
                if (apart) {
                    ids.removeTag(i);
                }
            }
        }
        // A biome the game does not have now keeps its number: chunks may still say it.
        for (Map.Entry<String, Integer> e : before.entrySet()) {
            if (!names.contains(e.getKey()) && numbers.add(e.getValue())) {
                now.put(e.getKey(), e.getValue());
            }
        }
        if (!now.equals(before) && save(file, now)) {
            before = now;
        }
        known = before;
        of = file;
    }

    private static Map<String, Integer> load(File file) {
        Map<String, Integer> out = new TreeMap<String, Integer>();
        if (file.isFile()) {
            try {
                for (Map.Entry<String, JsonElement> e : new JsonParser().parse(new String(Files.readAllBytes(file.toPath()), StandardCharsets.UTF_8))
                        .getAsJsonObject().entrySet()) {
                    out.put(e.getKey(), e.getValue().getAsInt());
                }
            } catch (IOException | RuntimeException e) {
                BackportCore.LOGGER.error("{} can't be read.", file, e);
            }
        }
        return out;
    }

    private static boolean save(File file, Map<String, Integer> numbers) {
        JsonObject out = new JsonObject();
        for (Map.Entry<String, Integer> e : numbers.entrySet()) {
            out.addProperty(e.getKey(), e.getValue());
        }
        File part = new File(file.getPath() + ".new");
        try {
            file.getParentFile().mkdirs();
            Files.write(part.toPath(), new GsonBuilder().setPrettyPrinting().create().toJson(out).getBytes(StandardCharsets.UTF_8));
            Files.move(part.toPath(), file.toPath(), StandardCopyOption.REPLACE_EXISTING);
            return true;
        } catch (IOException e) {
            BackportCore.LOGGER.error("{} can't be written.", file, e);
            return false;
        }
    }
}
