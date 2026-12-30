package com.exiledradio.backportcore.worldgen.pack.host;

import com.exiledradio.backportcore.tag.EntityTypeTag;
import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import net.minecraft.entity.Entity;
import net.minecraft.entity.EntityLiving;
import net.minecraft.entity.EnumCreatureType;
import net.minecraft.util.math.BlockPos;
import net.minecraft.world.World;
import net.minecraft.world.biome.Biome;
import net.minecraft.world.biome.BiomeDecorator;
import net.minecraftforge.fml.common.registry.EntityEntry;

import javax.annotation.Nullable;
import java.util.ArrayList;
import java.util.EnumMap;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Random;

/** A data pack's biome, registered for as long as its world is open. */
public final class WorldBiome extends Biome {
    public final String id;
    private Looks looks;
    private int grass;
    private int foliage;
    private int sky;
    private int water;
    private String grassModifier = "none";
    private float chance = 0.1F;
    private JsonObject file;
    private boolean others;

    WorldBiome(String id, JsonObject json) {
        super(properties(id, json));
        this.id = id;
        this.read(json);
        this.decorator = new Nothing();
    }

    private static BiomeProperties properties(String id, JsonObject json) {
        float t = json.has("temperature") ? json.get("temperature").getAsFloat() : 0.8F;
        boolean rain = precipitation(json);
        BiomeProperties p = new BiomeProperties(title(id)).setRainfall(json.has("downfall") ? json.get("downfall").getAsFloat() : 0.4F);
        // 1.12.2 refuses a temperature between these two: snow or rain, it could not say.
        p.setTemperature(t > 0.1F && t < 0.2F ? t < 0.15F ? 0.1F : 0.2F : t);
        if (!rain) {
            p.setRainDisabled();
        } else if (t < 0.15F) {
            p.setSnowEnabled();
        }
        return p;
    }

    static boolean precipitation(JsonObject json) {
        return json.has("has_precipitation") ? json.get("has_precipitation").getAsBoolean()
                : !json.has("precipitation") || !"none".equals(json.get("precipitation").getAsString());
    }

    /** {@code terralith:alpha_islands} is Alpha Islands. */
    static String title(String id) {
        StringBuilder out = new StringBuilder();
        String path = id.substring(id.indexOf(':') + 1);
        for (String word : path.substring(path.lastIndexOf('/') + 1).split("_")) {
            if (!word.isEmpty()) {
                out.append(out.length() == 0 ? "" : " ").append(word.substring(0, 1).toUpperCase(Locale.ROOT)).append(word.substring(1));
            }
        }
        return out.toString();
    }

    /** Takes the file's colors and mobs; again when the file changes. */
    void read(JsonObject json) {
        this.looks = new Looks(json);
        this.grass = this.looks.color(null, "grass_color");
        this.foliage = this.looks.color(null, "foliage_color");
        this.water = this.looks.color(null, "water_color");
        this.sky = this.looks.color("visual/sky_color", "sky_color");
        JsonElement modifier = this.looks.effect("grass_color_modifier");
        this.grassModifier = modifier == null ? "none" : modifier.getAsString();
        this.spawnableMonsterList.clear();
        this.spawnableCreatureList.clear();
        this.spawnableWaterCreatureList.clear();
        this.spawnableCaveCreatureList.clear();
        this.modSpawnableLists.clear();
        Map<EnumCreatureType, List<SpawnListEntry>> mobs = mobs(json);
        for (Map.Entry<EnumCreatureType, List<SpawnListEntry>> e : mobs.entrySet()) {
            this.getSpawnableList(e.getKey()).addAll(e.getValue());
        }
        this.chance = chance(json);
        this.file = json;
        this.others = false;
    }

    /** Adds the mobs other mods bring ({@link OtherMobs}), for a new chunk's first animals; once the world's tags are known. */
    void withOthers() {
        if (this.others) {
            return;
        }
        this.others = true;
        for (Map.Entry<EnumCreatureType, List<SpawnListEntry>> e : OtherMobs.added(this.id, this.file, mobs(this.file)).entrySet()) {
            this.getSpawnableList(e.getKey()).addAll(e.getValue());
        }
    }

    Looks looks() {
        return this.looks;
    }

    static float chance(JsonObject json) {
        return json.has("creature_spawn_probability") ? json.get("creature_spawn_probability").getAsFloat() : 0.1F;
    }

    @Override
    public float getSpawningChance() {
        return this.chance;
    }

    @Override
    public int getGrassColorAtPos(BlockPos pos) {
        if (this.grassModifier.equals("swamp")) {
            double patches = GRASS_COLOR_NOISE.getValue((double) pos.getX() * 0.0225D, (double) pos.getZ() * 0.0225D);
            return patches < -0.1D ? 5011004 : 6975545;
        }
        int color = this.grass != Looks.NONE ? this.getModdedBiomeGrassColor(this.grass) : super.getGrassColorAtPos(pos);
        return this.grassModifier.equals("dark_forest") ? (color & 16711422) + 2634762 >> 1 : color;
    }

    @Override
    public int getFoliageColorAtPos(BlockPos pos) {
        return this.foliage != Looks.NONE ? this.getModdedBiomeFoliageColor(this.foliage) : super.getFoliageColorAtPos(pos);
    }

    @Override
    public int getWaterColorMultiplier() {
        return this.water == Looks.NONE ? 0x3F76E4 : this.water;
    }

    @Override
    public int getSkyColorByTemp(float temperature) {
        return this.sky != Looks.NONE ? this.sky : super.getSkyColorByTemp(temperature);
    }

    // ---- mobs

    /** The mobs of a biome's file, by this game's kinds; those nothing installed has are left out. */
    static Map<EnumCreatureType, List<SpawnListEntry>> mobs(JsonObject json) {
        Map<EnumCreatureType, List<SpawnListEntry>> out = new EnumMap<EnumCreatureType, List<SpawnListEntry>>(EnumCreatureType.class);
        JsonObject kinds = null;
        JsonElement today = new Looks(json).attribute("gameplay/natural_mob_spawns");
        if (today != null && today.isJsonObject() && today.getAsJsonObject().has("spawns_by_category")) {
            kinds = today.getAsJsonObject().getAsJsonObject("spawns_by_category");
        } else if (json.has("spawners")) {
            kinds = json.getAsJsonObject("spawners");
        }
        if (kinds == null) {
            return out;
        }
        for (Map.Entry<String, JsonElement> kind : kinds.entrySet()) {
            JsonElement list = kind.getValue();
            if (!list.isJsonArray()) {
                continue;
            }
            for (JsonElement e : (JsonArray) list) {
                SpawnListEntry entry = entry(e.getAsJsonObject());
                EnumCreatureType type = entry == null ? null : type(kind.getKey(), entry.entityClass);
                if (type != null) {
                    List<SpawnListEntry> into = out.get(type);
                    if (into == null) {
                        into = new ArrayList<SpawnListEntry>();
                        out.put(type, into);
                    }
                    into.add(entry);
                }
            }
        }
        return out;
    }

    /**
     * This game's kind for a mob a file lists under one of today's. The kinds 1.12.2 lacks ({@code water_ambient},
     * {@code underground_water_creature}, {@code axolotls}) are the backports' own, named with their mod's id in front
     * ({@code UPDATEAQUATICBACKPORT_WATER_AMBIENT}).
     *
     * <p>A mob must count toward the cap of the kind it spawns in, or the cap never fills and it spawns without end: fish
     * and glow squid did, listed with the squid. So for those three a mob its kind does not count goes with the water
     * creatures if they count it, and is left out if not (axolotls: Caves &amp; Cliffs spawns them itself).
     *
     * @return the kind, or null to leave the mob out
     */
    @Nullable
    static EnumCreatureType type(String kind, Class<? extends EntityLiving> mob) {
        String k = kind.substring(kind.indexOf(':') + 1);
        for (EnumCreatureType t : EnumCreatureType.values()) {
            if (t.name().equalsIgnoreCase(k)) {
                return t;
            }
        }
        if (!k.equals("water_ambient") && !k.equals("underground_water_creature") && !k.equals("axolotls")) {
            return null;
        }
        String end = "_" + k.toUpperCase(Locale.ROOT);
        for (EnumCreatureType t : EnumCreatureType.values()) {
            if (t.name().endsWith(end) && t.getCreatureClass().isAssignableFrom(mob)) {
                return t;
            }
        }
        return EnumCreatureType.WATER_CREATURE.getCreatureClass().isAssignableFrom(mob) ? EnumCreatureType.WATER_CREATURE : null;
    }

    private static final Map<String, Class<? extends EntityLiving>> KNOWN = new HashMap<String, Class<? extends EntityLiving>>();

    /** Another world: another set of mobs, perhaps. */
    static void forgetMobs() {
        KNOWN.clear();
    }

    @SuppressWarnings("unchecked")
    private static SpawnListEntry entry(JsonObject o) {
        if (!o.has("type")) {
            return null;
        }
        String name = o.get("type").getAsString();
        Class<? extends EntityLiving> mob;
        synchronized (KNOWN) {
            if (!KNOWN.containsKey(name)) {
                EntityEntry e = EntityTypeTag.legacy(name);
                Class<? extends Entity> c = e == null ? null : e.getEntityClass();
                KNOWN.put(name, c != null && EntityLiving.class.isAssignableFrom(c) ? (Class<? extends EntityLiving>) c : null);
            }
            mob = KNOWN.get(name);
        }
        if (mob == null) {
            return null;
        }
        int min = 1;
        int max = 1;
        JsonElement count = o.get("count");
        if (count != null && count.isJsonObject()) {
            JsonObject c = count.getAsJsonObject();
            JsonObject v = c.has("value") && c.get("value").isJsonObject() ? c.getAsJsonObject("value") : c;
            min = v.has("min_inclusive") ? v.get("min_inclusive").getAsInt() : v.has("value") && v.get("value").isJsonPrimitive() ? v.get("value").getAsInt()
                    : 1;
            max = v.has("max_inclusive") ? v.get("max_inclusive").getAsInt() : min;
        } else if (count != null) {
            min = max = count.getAsInt();
        } else {
            min = o.has("minCount") ? o.get("minCount").getAsInt() : 1;
            max = o.has("maxCount") ? o.get("maxCount").getAsInt() : min;
        }
        int weight = o.has("weight") ? o.get("weight").getAsInt() : 1;
        return weight <= 0 ? null : new SpawnListEntry(mob, weight, Math.max(1, min), Math.max(Math.max(1, min), max));
    }

    /** The pack's features grow from its own files. */
    private static final class Nothing extends BiomeDecorator {
        @Override
        public void decorate(World world, Random random, Biome biome, BlockPos pos) {
        }
    }
}
