package com.exiledradio.backportcore.worldgen.pack.host;

import com.exiledradio.backportcore.BackportCore;
import com.exiledradio.backportcore.datapack.WorldEntries;
import com.exiledradio.backportcore.locate.BiomeLocate;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import net.minecraft.init.Biomes;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.util.ResourceLocation;
import net.minecraft.world.biome.Biome;
import net.minecraftforge.fml.common.ObfuscationReflectionHelper;
import net.minecraftforge.fml.common.registry.ForgeRegistries;

import javax.annotation.Nullable;
import java.lang.reflect.Field;
import java.util.Collection;
import java.util.HashMap;
import java.util.IdentityHashMap;
import java.util.LinkedHashMap;
import java.util.Map;

/**
 * Today's biomes as this game's. One the game or a backport has is that one, with the pack's climate and colors on it
 * for as long as the world is open where a pack changed its file; any other is a {@link WorldBiome} registered for the
 * world, at a number its save keeps and its players' games are told.
 */
public final class PackBiomes {
    /** The fields of a biome a pack's file may change, and what they were. */
    private static final Field TEMPERATURE = field("field_76750_F");
    private static final Field RAINFALL = field("field_76751_G");
    private static final Field WATER = field("field_76759_H");
    private static final Field SNOW = field("field_76766_R");
    private static final Field RAIN = field("field_76765_S");

    private static final Map<String, Biome> BY_ID = new HashMap<String, Biome>();
    private static final Map<Biome, String> IDS = new IdentityHashMap<Biome, String>();
    private static final Map<Biome, Looks> LOOKS = new IdentityHashMap<Biome, Looks>();
    private static final Map<String, WorldBiome> MADE = new HashMap<String, WorldBiome>();
    /** What clients are told: each biome with a file of its own, and the file's part they need. */
    private static final Map<String, JsonObject> TOLD = new LinkedHashMap<String, JsonObject>();
    private static final Map<Biome, Object[]> WAS = new IdentityHashMap<Biome, Object[]>();

    private PackBiomes() {
    }

    private static Field field(String srg) {
        try {
            return ObfuscationReflectionHelper.findField(Biome.class, srg);
        } catch (RuntimeException e) {
            BackportCore.LOGGER.warn("Data pack worlds: a field of Biome is missing ({}); packs' changes to the game's own biomes stay out.", srg);
            return null;
        }
    }

    /** The world closed, or the client left. */
    static synchronized void closed() {
        for (Map.Entry<Biome, Object[]> e : WAS.entrySet()) {
            set(e.getKey(), e.getValue());
        }
        WAS.clear();
        BY_ID.clear();
        IDS.clear();
        LOOKS.clear();
        TOLD.clear();
    }

    /**
     * Before the world loads: gives every biome its number.
     *
     * @param files the biomes the world's dimensions can have, and those its save knows, with their files
     * @param changed whether a pack has the file
     */
    static synchronized void open(Map<String, JsonObject> files, Collection<String> changed) {
        for (Map.Entry<String, JsonObject> e : files.entrySet()) {
            String id = e.getKey();
            Biome here = counterpart(id);
            if (here == null) {
                WorldBiome made = made(id, e.getValue());
                if (ForgeRegistries.BIOMES.getValue(made.getRegistryName()) != made) {
                    WorldEntries.add(ForgeRegistries.BIOMES, made);
                }
                here = made;
                TOLD.put(id, told(e.getValue()));
            } else if (changed.contains(id)) {
                change(here, e.getValue());
                TOLD.put(id, told(e.getValue()));
            }
            join(id, here, TOLD.containsKey(id) ? e.getValue() : null);
        }
    }

    private static void join(String id, Biome biome, @Nullable JsonObject file) {
        BY_ID.put(id, biome);
        IDS.put(biome, id);
        if (file != null) {
            LOOKS.put(biome, new Looks(file));
        }
    }

    /** Forge warns of every name that isn't the running mod's; these are the packs'. */
    private static void name(Biome b, ResourceLocation id) {
        try {
            Field f = net.minecraftforge.registries.IForgeRegistryEntry.Impl.class.getDeclaredField("registryName");
            f.setAccessible(true);
            f.set(b, id);
        } catch (ReflectiveOperationException e) {
            b.setRegistryName(id);
        }
    }

    private static WorldBiome made(String id, JsonObject file) {
        WorldBiome b = MADE.get(id);
        if (b == null) {
            b = new WorldBiome(id, file);
            int colon = id.indexOf(':');
            name(b, new ResourceLocation(id.substring(0, colon), id.substring(colon + 1)));
            MADE.put(id, b);
        } else {
            b.read(file);
            // The same name in another world: its climate may be another.
            set(b, climate(file));
        }
        return b;
    }

    /** The game's own biome, or a backport's, that today's id names; null without one. */
    @Nullable
    static Biome counterpart(String id) {
        Biome found = null;
        for (Biome b : ForgeRegistries.BIOMES) {
            if (b instanceof WorldBiome || !BiomeLocate.id(b).equals(id)) {
                continue;
            }
            String path = b.getRegistryName().getPath();
            // Of 1.12.2's several for one of today's, the plain one: no hills, no variants.
            if (found == null || path.equals(id.substring(id.indexOf(':') + 1))
                    || b.getRegistryName().getNamespace().equals("minecraft") && Biome.getIdForBiome(b) < Biome.getIdForBiome(found)) {
                found = b;
            }
        }
        return found;
    }

    private static Object[] climate(JsonObject file) {
        Looks looks = new Looks(file);
        float t = file.get("temperature").getAsFloat();
        boolean rain = WorldBiome.precipitation(file);
        int water = looks.color(null, "water_color");
        return new Object[] {t, file.has("downfall") ? file.get("downfall").getAsFloat() : 0.0F, water == Looks.NONE ? null : (Object) water, rain && t < 0.15F, rain};
    }

    private static void change(Biome b, JsonObject file) {
        if (TEMPERATURE == null || RAINFALL == null || WATER == null || SNOW == null || RAIN == null || !file.has("temperature")) {
            return;
        }
        try {
            if (!WAS.containsKey(b)) {
                WAS.put(b, new Object[] {TEMPERATURE.get(b), RAINFALL.get(b), WATER.get(b), SNOW.get(b), RAIN.get(b)});
            }
        } catch (IllegalAccessException e) {
            return;
        }
        set(b, climate(file));
    }

    private static void set(Biome b, Object[] to) {
        Field[] fields = {TEMPERATURE, RAINFALL, WATER, SNOW, RAIN};
        for (int i = 0; i < fields.length; i++) {
            if (fields[i] != null && to[i] != null) {
                try {
                    fields[i].set(b, to[i]);
                } catch (IllegalAccessException e) {
                    BackportCore.LOGGER.warn("Data pack worlds: the climate of {} can't be changed.", b.getRegistryName(), e);
                    return;
                }
            }
        }
    }

    /** The part of a biome's file a client looks at. */
    private static JsonObject told(JsonObject file) {
        JsonObject out = new JsonObject();
        for (String key : new String[] {"temperature", "downfall", "has_precipitation", "precipitation", "temperature_modifier", "effects"}) {
            if (file.has(key)) {
                out.add(key, file.get(key));
            }
        }
        if (file.has("attributes")) {
            JsonObject attributes = new JsonObject();
            for (Map.Entry<String, JsonElement> e : file.getAsJsonObject("attributes").entrySet()) {
                if (!e.getKey().contains("gameplay/")) {
                    attributes.add(e.getKey(), e.getValue());
                }
            }
            out.add("attributes", attributes);
        }
        return out;
    }

    // ---- asking

    /** This game's biome for one of today's ids; plains for one no one has. */
    public static synchronized Biome biome(String id) {
        Biome b = BY_ID.get(id);
        if (b == null) {
            b = counterpart(id);
            b = b == null ? Biomes.PLAINS : b;
            BY_ID.put(id, b);
        }
        return b;
    }

    /** Today's id of a biome the open world's packs have, or null. */
    @Nullable
    public static synchronized String id(Biome biome) {
        return IDS.get(biome);
    }

    /** Whether any biome looks as a pack says. */
    public static synchronized boolean looked() {
        return !LOOKS.isEmpty();
    }

    /** How a biome looks by its pack's file; null where no pack has one. */
    @Nullable
    public static synchronized Looks looks(Biome biome) {
        return LOOKS.get(biome);
    }

    // ---- clients

    static synchronized boolean told() {
        return !TOLD.isEmpty();
    }

    static synchronized NBTTagCompound write() {
        NBTTagCompound out = new NBTTagCompound();
        for (Map.Entry<String, JsonObject> e : TOLD.entrySet()) {
            NBTTagCompound one = new NBTTagCompound();
            Biome b = BY_ID.get(e.getKey());
            one.setInteger("number", Biome.getIdForBiome(b));
            one.setBoolean("made", b instanceof WorldBiome);
            one.setString("file", e.getValue().toString());
            out.setTag(e.getKey(), one);
        }
        return out;
    }

    /** Client, before the server's first chunk. */
    static synchronized void read(NBTTagCompound tag) {
        JsonParser parser = new JsonParser();
        for (String id : tag.getKeySet()) {
            NBTTagCompound one = tag.getCompoundTag(id);
            JsonObject file = parser.parse(one.getString("file")).getAsJsonObject();
            Biome here = one.getBoolean("made") ? null : Biome.getBiomeForId(one.getInteger("number"));
            if (one.getBoolean("made")) {
                WorldBiome made = made(id, file);
                if (ForgeRegistries.BIOMES.getValue(made.getRegistryName()) != made) {
                    WorldEntries.addRemote(ForgeRegistries.BIOMES, made, one.getInteger("number"));
                }
                here = made;
            } else if (here != null) {
                change(here, file);
            }
            if (here != null) {
                join(id, here, file);
            }
        }
    }
}
