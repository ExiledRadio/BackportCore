package com.exiledradio.backportcore.worldgen.pack.host;

import com.exiledradio.backportcore.locate.BiomeLocate;
import com.exiledradio.backportcore.worldgen.pack.biome.PackBiome;
import com.google.gson.JsonObject;
import net.minecraft.entity.EntityLiving;
import net.minecraft.entity.EnumCreatureType;
import net.minecraft.init.Biomes;
import net.minecraft.util.ResourceLocation;
import net.minecraft.world.biome.Biome;
import net.minecraftforge.fml.common.registry.EntityEntry;
import net.minecraftforge.fml.common.registry.EntityRegistry;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.EnumMap;
import java.util.HashSet;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * The mobs other mods add to the game's biomes, in a data pack's world.
 *
 * <p>A 1.12.2 mod puts its mobs in the spawn lists of the biomes it knows ({@code EntityRegistry.addSpawn}). A pack world
 * takes a biome's mobs from the pack's file, which names none of them, so they spawned nowhere. Today's loaders add a
 * mod's mobs after the packs' files, by biome tag (Forge's and Fabric's biome modifiers), and so does this: a biome gets
 * what mods added to this game's biome of the same id, or, where 1.12.2 has none, to the plain biome of the tag it is in
 * ({@code #is_ocean}: ocean). The game's own mobs and the backports' stay the pack's to choose.
 */
final class OtherMobs {
    /** Today's tags, the narrower first, and this game's biomes a mod would have named. */
    private static final Object[][] KINDS = {
            {"minecraft:is_deep_ocean", Biomes.DEEP_OCEAN, Biomes.OCEAN},
            {"minecraft:is_ocean", Biomes.OCEAN, Biomes.DEEP_OCEAN},
            {"minecraft:is_river", Biomes.RIVER},
            {"minecraft:is_beach", Biomes.BEACH},
            {"minecraft:is_badlands", Biomes.MESA},
            {"minecraft:is_jungle", Biomes.JUNGLE},
            {"minecraft:is_savanna", Biomes.SAVANNA},
            {"minecraft:is_taiga", Biomes.TAIGA},
            {"minecraft:is_forest", Biomes.FOREST},
            {"minecraft:is_mountain", Biomes.EXTREME_HILLS},
            {"minecraft:is_hill", Biomes.EXTREME_HILLS},
            {"minecraft:is_nether", Biomes.HELL},
            {"minecraft:is_end", Biomes.SKY}};
    /** How many of these are water: they count for a backport's biome too (Update Aquatic's oceans have only the squid). */
    private static final int WATER = 3;

    private OtherMobs() {
    }

    /** The mobs of a biome's file, and the other mods'. */
    static Map<EnumCreatureType, List<Biome.SpawnListEntry>> with(PackBiome biome) {
        Map<EnumCreatureType, List<Biome.SpawnListEntry>> out = WorldBiome.mobs(biome.json);
        for (Map.Entry<EnumCreatureType, List<Biome.SpawnListEntry>> e : added(biome.id, biome.json, out).entrySet()) {
            out.computeIfAbsent(e.getKey(), k -> new ArrayList<Biome.SpawnListEntry>()).addAll(e.getValue());
        }
        return out;
    }

    /** @param file the mobs the biome's file has: a pack made for a mod lists its mobs itself */
    static Map<EnumCreatureType, List<Biome.SpawnListEntry>> added(String id, JsonObject json,
                                                                  Map<EnumCreatureType, List<Biome.SpawnListEntry>> file) {
        return added(from(id, json), file);
    }

    static Map<EnumCreatureType, List<Biome.SpawnListEntry>> added(Iterable<Biome> from,
                                                                  Map<EnumCreatureType, List<Biome.SpawnListEntry>> file) {
        Set<Class<? extends EntityLiving>> had = new HashSet<Class<? extends EntityLiving>>();
        for (List<Biome.SpawnListEntry> list : file.values()) {
            for (Biome.SpawnListEntry e : list) {
                had.add(e.entityClass);
            }
        }
        Map<EnumCreatureType, List<Biome.SpawnListEntry>> out =
                new EnumMap<EnumCreatureType, List<Biome.SpawnListEntry>>(EnumCreatureType.class);
        for (EnumCreatureType type : EnumCreatureType.values()) {
            List<Biome.SpawnListEntry> list = new ArrayList<Biome.SpawnListEntry>();
            Set<Class<? extends EntityLiving>> here = new HashSet<Class<? extends EntityLiving>>();
            for (Biome b : from) {
                Set<Class<? extends EntityLiving>> one = new HashSet<Class<? extends EntityLiving>>();
                for (Biome.SpawnListEntry e : b.getSpawnableList(type)) {
                    if (e.itemWeight > 0 && !had.contains(e.entityClass) && !here.contains(e.entityClass) && othersMob(e.entityClass)) {
                        list.add(e);
                        one.add(e.entityClass);
                    }
                }
                // One biome may list a mob twice; the next adds only those it lacked.
                here.addAll(one);
            }
            if (!list.isEmpty()) {
                out.put(type, list);
            }
        }
        return out;
    }

    /** This game's biomes whose added mobs a pack's biome gets, the most fitting first. */
    static Set<Biome> from(String id, JsonObject json) {
        Set<Biome> out = new LinkedHashSet<Biome>();
        Biome same = PackBiomes.counterpart(id);
        if (same != null) {
            out.add(same);
            if ("minecraft".equals(same.getRegistryName().getNamespace())) {
                return out; // mods know this one: what they left out of it, they meant to
            }
        }
        for (int i = 0; i < KINDS.length; i++) {
            if (same != null && i >= WATER) {
                break;
            }
            if (PackWorlds.tag("worldgen/biome", (String) KINDS[i][0]).contains(id)) {
                for (Object b : Arrays.asList(KINDS[i]).subList(1, KINDS[i].length)) {
                    out.add((Biome) b);
                }
                return out;
            }
        }
        if (same == null && PackWorlds.tag("worldgen/biome", "minecraft:is_overworld").contains(id)) {
            Biome like = PackBiomes.like(json);
            return like == null ? Collections.<Biome>emptySet() : Collections.singleton(like);
        }
        return out;
    }

    /** Not the game's own, nor a backport's: 26.4's files and the packs' name those. */
    private static boolean othersMob(Class<? extends EntityLiving> mob) {
        EntityEntry entry = EntityRegistry.getEntry(mob);
        ResourceLocation name = entry == null ? null : entry.getRegistryName();
        return name != null && !name.getNamespace().equals("minecraft") && !BiomeLocate.family(name.getNamespace());
    }
}
