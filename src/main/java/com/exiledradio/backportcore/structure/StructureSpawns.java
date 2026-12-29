package com.exiledradio.backportcore.structure;

import com.exiledradio.backportcore.BackportCore;
import com.exiledradio.backportcore.tag.EntityTypeTag;
import com.exiledradio.backportcore.util.ResourceIds;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;

import net.minecraft.entity.EntityLiving;
import net.minecraft.entity.EnumCreatureType;
import net.minecraft.util.ResourceLocation;
import net.minecraft.world.biome.Biome;
import net.minecraftforge.fml.common.registry.EntityEntry;

import javax.annotation.Nullable;
import java.util.ArrayList;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;

/** Today's {@code spawn_overrides}: which mobs may spawn inside a structure, in place of the biome's. */
final class StructureSpawns {

    private StructureSpawns() {
    }

    /** What {@link DataStructures#spawnOverrides} does. */
    public static Map<EnumCreatureType, List<Biome.SpawnListEntry>> spawnOverrides(ResourceLocation id, @Nullable JsonObject o) {
        Map<EnumCreatureType, List<Biome.SpawnListEntry>> out = new EnumMap<EnumCreatureType, List<Biome.SpawnListEntry>>(EnumCreatureType.class);
        for (Map.Entry<EnumCreatureType, SpawnOverride> e : SpawnOverride.read(id, o).entrySet()) {
            out.put(e.getKey(), e.getValue().spawns);
        }
        return out;
    }

    /** One category of a structure's {@code spawn_overrides}: inside its pieces (or its whole box) only these spawn. */
    static final class SpawnOverride {
        final boolean piece;
        final List<Biome.SpawnListEntry> spawns;

        SpawnOverride(boolean piece, List<Biome.SpawnListEntry> spawns) {
            this.piece = piece;
            this.spawns = spawns;
        }

        @SuppressWarnings("unchecked")
        static Map<EnumCreatureType, SpawnOverride> read(ResourceLocation id, @Nullable JsonObject o) {
            Map<EnumCreatureType, SpawnOverride> out = new EnumMap<EnumCreatureType, SpawnOverride>(EnumCreatureType.class);
            if (o == null) {
                return out;
            }
            for (Map.Entry<String, JsonElement> e : o.entrySet()) {
                EnumCreatureType type;
                switch (e.getKey()) {
                    case "monster": type = EnumCreatureType.MONSTER; break;
                    case "creature": type = EnumCreatureType.CREATURE; break;
                    case "ambient": type = EnumCreatureType.AMBIENT; break;
                    case "water_creature": type = EnumCreatureType.WATER_CREATURE; break;
                    default: continue; // 1.12.2 has no axolotls, water_ambient, underground_water_creature or misc
                }
                JsonObject c = e.getValue().getAsJsonObject();
                boolean piece = !"full".equals(c.has("bounding_box") ? c.get("bounding_box").getAsString() : "piece");
                List<Biome.SpawnListEntry> list = new ArrayList<Biome.SpawnListEntry>();
                for (JsonElement s : c.getAsJsonArray("spawns")) {
                    JsonObject so = s.getAsJsonObject();
                    String mob = ResourceIds.full(so.get("type").getAsString());
                    // Renamed (vindicator), mapped by a backport, or a family mod's own (drowned).
                    EntityEntry entry = EntityTypeTag.legacy(mob);
                    Class<?> cls = entry == null ? null : entry.getEntityClass();
                    if (cls == null || !EntityLiving.class.isAssignableFrom(cls)) {
                        BackportCore.LOGGER.warn("Structure {}: spawn override mob {} is not in this game; it is left out.", id, mob);
                        continue;
                    }
                    int min = so.has("minCount") ? so.get("minCount").getAsInt() : 1;
                    int max = so.has("maxCount") ? so.get("maxCount").getAsInt() : 1;
                    if (so.has("count")) {
                        // 26.x: an int provider (a number, or uniform's min_inclusive/max_inclusive).
                        JsonElement count = so.get("count");
                        if (count.isJsonPrimitive()) {
                            min = count.getAsInt();
                            max = min;
                        } else {
                            JsonObject co = count.getAsJsonObject();
                            min = co.has("min_inclusive") ? co.get("min_inclusive").getAsInt() : min;
                            max = co.has("max_inclusive") ? co.get("max_inclusive").getAsInt() : max;
                        }
                    }
                    list.add(new Biome.SpawnListEntry((Class<? extends EntityLiving>) cls, so.get("weight").getAsInt(), min, Math.max(min, max)));
                }
                out.put(type, new SpawnOverride(piece, list));
            }
            return out;
        }
    }
}
