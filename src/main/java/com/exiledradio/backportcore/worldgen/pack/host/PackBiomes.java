package com.exiledradio.backportcore.worldgen.pack.host;

import com.exiledradio.backportcore.BackportCore;
import com.exiledradio.backportcore.datapack.WorldEntries;
import com.exiledradio.backportcore.locate.BiomeLocate;
import com.exiledradio.backportcore.worldgen.WideBiomes;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import net.minecraft.init.Biomes;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.util.ResourceLocation;
import net.minecraft.world.biome.Biome;
import net.minecraftforge.fml.common.ObfuscationReflectionHelper;
import net.minecraftforge.fml.common.registry.ForgeRegistries;
import net.minecraftforge.registries.IForgeRegistryEntry;

import javax.annotation.Nullable;
import java.lang.reflect.Field;
import java.util.ArrayList;
import java.util.Collection;
import java.util.HashMap;
import java.util.IdentityHashMap;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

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
    /** The biomes this game had no number left for, and what is there instead ({@link LikeBiome}). */
    private static final Map<String, String> MISSED = new LinkedHashMap<String, String>();
    private static final Map<Integer, Integer> NARROW = new HashMap<Integer, Integer>();
    private static Map<String, JsonObject> choices = new HashMap<String, JsonObject>();
    /** Goes up when a biome's answer changes after the world's generators may have asked. */
    static volatile int changes;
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
        MISSED.clear();
        NARROW.clear();
        choices = new HashMap<String, JsonObject>();
    }

    /**
     * Before the world loads: gives every biome its number.
     *
     * @param files the biomes the world's dimensions can have, and those its save knows, with their files
     * @param changed whether a pack has the file
     * @param known the biomes the save knows: they have their numbers first
     * @param dimensions the biomes of each dimension: the overworld's, the nether's, the End's, then the others'
     * @param own 26.4's own biomes' files
     * @param unusable those whose number this game has no room for: a similar one shows, and they keep it for a game that has
     */
    static synchronized void open(Map<String, JsonObject> files, Collection<String> changed, Collection<String> known,
                                  List<? extends Collection<String>> dimensions, Map<String, JsonObject> own, Set<String> unusable) {
        Map<String, Biome> there = new HashMap<String, Biome>();
        for (String id : files.keySet()) {
            Biome b = counterpart(id);
            if (b != null) {
                there.put(id, b);
            }
        }
        if (WideBiomes.on()) {
            WorldEntries.wide(ForgeRegistries.BIOMES);
        }
        int room = WorldEntries.room(ForgeRegistries.BIOMES, Chunk112.most());
        for (String id : files.keySet()) {
            WorldBiome before = there.containsKey(id) ? null : MADE.get(id);
            // A server that starts again in the same game.
            room += before != null && ForgeRegistries.BIOMES.getValue(before.getRegistryName()) == before ? 1 : 0;
        }
        Set<String> in = fit(room, there.keySet(), known, dimensions);
        in.removeAll(unusable);
        for (Map.Entry<String, JsonObject> e : files.entrySet()) {
            String id = e.getKey();
            Biome here = there.get(id);
            if (here == null && !in.contains(id)) {
                MISSED.put(id, "");
                continue;
            }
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
        for (Map.Entry<String, JsonObject> e : own.entrySet()) {
            if (counterpart(e.getKey()) != null) {
                choices.put(e.getKey(), e.getValue());
            }
        }
        for (Map.Entry<String, JsonObject> e : files.entrySet()) {
            choices.put(e.getKey(), e.getValue());
        }
        for (String id : new ArrayList<String>(MISSED.keySet())) {
            replace(id);
        }
    }

    /**
     * Which new biomes get a number: the save's, then all of every dimension that fits whole, then of the others as many
     * as there is room for. The same again for the same packs, as the save's go first.
     */
    static Set<String> fit(int room, Collection<String> there, Collection<String> known, List<? extends Collection<String>> dimensions) {
        Set<String> in = new LinkedHashSet<String>();
        some(in, room, there, known);
        List<Collection<String>> large = new ArrayList<Collection<String>>();
        for (Collection<String> d : dimensions) {
            Set<String> more = new LinkedHashSet<String>(d);
            more.removeAll(there);
            more.removeAll(in);
            if (in.size() + more.size() <= room) {
                in.addAll(more);
            } else {
                large.add(d);
            }
        }
        for (Collection<String> d : large) {
            some(in, room, there, d);
        }
        return in;
    }

    private static void some(Set<String> in, int room, Collection<String> there, Collection<String> ids) {
        for (String id : ids) {
            if (in.size() < room && !there.contains(id)) {
                in.add(id);
            }
        }
    }

    /** @return the number of the biome that stands in a chunk's bytes for one whose number they can't hold */
    public static synchronized int narrow(int number) {
        Integer known = NARROW.get(number);
        if (known != null) {
            return known;
        }
        Map<String, JsonObject> from = new HashMap<String, JsonObject>();
        for (Map.Entry<String, JsonObject> e : choices.entrySet()) {
            if (low(e.getKey()) >= 0) {
                from.put(e.getKey(), e.getValue());
            }
        }
        String id = IDS.get(Biome.getBiome(number));
        JsonObject file = id == null ? null : choices.get(id);
        String like = file == null ? null : LikeBiome.find(file, from);
        int out = like == null ? Biome.getIdForBiome(Biomes.PLAINS) : low(like);
        NARROW.put(number, out);
        return out;
    }

    /** @return a biome's number if a byte holds it, else -1 */
    private static int low(String id) {
        Biome b = BY_ID.get(id);
        b = b == null ? counterpart(id) : b;
        int n = b == null ? -1 : Biome.getIdForBiome(b);
        return n < 255 ? n : -1;
    }

    private static void replace(String id) {
        JsonObject file = choices.get(id);
        Map<String, JsonObject> from = new HashMap<String, JsonObject>(choices);
        from.keySet().removeAll(MISSED.keySet());
        String like = file == null ? null : LikeBiome.find(file, from);
        Biome b = like == null ? null : BY_ID.get(like);
        b = b == null && like != null ? counterpart(like) : b;
        MISSED.put(id, like == null ? "minecraft:plains" : like);
        BY_ID.put(id, b == null ? Biomes.PLAINS : b);
    }

    /** A biome that had a number until the save's own came in. */
    public static synchronized void unfit(Biome biome) {
        String id = IDS.remove(biome);
        if (id == null) {
            return;
        }
        LOOKS.remove(biome);
        TOLD.remove(id);
        MISSED.put(id, "");
        for (Map.Entry<String, String> e : new ArrayList<Map.Entry<String, String>>(MISSED.entrySet())) {
            if (e.getValue().isEmpty() || e.getValue().equals(id)) {
                replace(e.getKey());
            }
        }
        changes++;
    }

    /** The biomes there was no number for, and today's id of what is there instead. */
    static synchronized Map<String, String> missed() {
        return new LinkedHashMap<String, String>(MISSED);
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
            Field f = IForgeRegistryEntry.Impl.class.getDeclaredField("registryName");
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

    /** This game's own biome, or a backport's, most like a pack's; null without any. */
    @Nullable
    static synchronized Biome like(JsonObject file) {
        Map<String, JsonObject> from = new HashMap<String, JsonObject>();
        for (Map.Entry<String, JsonObject> e : choices.entrySet()) {
            // Lush caves have an ocean's climate: water is told by its tag, never by likeness.
            if (counterpart(e.getKey()) != null && !PackWorlds.tag("worldgen/biome", "minecraft:is_ocean").contains(e.getKey())
                    && !PackWorlds.tag("worldgen/biome", "minecraft:is_river").contains(e.getKey())) {
                from.put(e.getKey(), e.getValue());
            }
        }
        String like = LikeBiome.find(file, from);
        return like == null ? null : counterpart(like);
    }

    private static Object[] climate(JsonObject file) {
        Looks looks = new Looks(file);
        float t = file.get("temperature").getAsFloat();
        boolean rain = WorldBiome.precipitation(file);
        int water = looks.color(null, "water_color");
        return new Object[] {t, file.has("downfall") ? file.get("downfall").getAsFloat() : 0.0F, water == Looks.NONE ? null : (Object) water, rain
                && t < 0.15F, rain};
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
                    if (one.getInteger("number") > 255 && WideBiomes.on()) {
                        WorldEntries.wide(ForgeRegistries.BIOMES);
                    }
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
