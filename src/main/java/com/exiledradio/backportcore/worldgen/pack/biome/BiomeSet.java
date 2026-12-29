package com.exiledradio.backportcore.worldgen.pack.biome;

import com.exiledradio.backportcore.util.ResourceIds;
import com.exiledradio.backportcore.worldgen.pack.density.Fns;
import com.exiledradio.backportcore.worldgen.pack.gen.PackData;
import com.exiledradio.backportcore.worldgen.pack.gen.Tags;
import com.google.gson.JsonElement;
import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/** The biomes of a world's packs, read when first asked for. */
public final class BiomeSet {
    private static final Logger LOGGER = LogManager.getLogger("Backport Core");
    /** The biomes of 1.16 and 1.17 that 1.18 gave another name or made part of one. */
    private static final Map<String, String> RENAMED = new HashMap<String, String>();

    static {
        for (String s : new String[] {"badlands_plateau=badlands", "bamboo_jungle_hills=bamboo_jungle", "birch_forest_hills=birch_forest",
                "dark_forest_hills=dark_forest", "deep_warm_ocean=warm_ocean", "desert_hills=desert", "desert_lakes=desert",
                "giant_spruce_taiga=old_growth_spruce_taiga", "giant_spruce_taiga_hills=old_growth_spruce_taiga",
                "giant_tree_taiga=old_growth_pine_taiga", "giant_tree_taiga_hills=old_growth_pine_taiga",
                "gravelly_mountains=windswept_gravelly_hills", "jungle_edge=sparse_jungle", "jungle_hills=jungle",
                "modified_badlands_plateau=badlands", "modified_gravelly_mountains=windswept_gravelly_hills", "modified_jungle=jungle",
                "modified_jungle_edge=sparse_jungle", "modified_wooded_badlands_plateau=wooded_badlands", "mountain_edge=windswept_hills",
                "mountains=windswept_hills", "mushroom_field_shore=mushroom_fields", "shattered_savanna=windswept_savanna",
                "shattered_savanna_plateau=windswept_savanna", "snowy_mountains=snowy_plains", "snowy_taiga_hills=snowy_taiga",
                "snowy_taiga_mountains=snowy_taiga", "snowy_tundra=snowy_plains", "stone_shore=stony_shore", "swamp_hills=swamp",
                "taiga_hills=taiga", "taiga_mountains=taiga", "tall_birch_forest=old_growth_birch_forest",
                "tall_birch_hills=old_growth_birch_forest", "wooded_badlands_plateau=wooded_badlands", "wooded_hills=forest",
                "wooded_mountains=windswept_forest"}) {
            RENAMED.put(s.substring(0, s.indexOf('=')), s.substring(s.indexOf('=') + 1));
        }
    }

    private final PackData data;
    public final Tags tags;
    private final Map<String, PackBiome> known = new HashMap<String, PackBiome>();
    private final List<PackBiome> list = new ArrayList<PackBiome>();

    public BiomeSet(PackData data) {
        this.data = data;
        this.tags = new Tags(data, "worldgen/biome");
    }

    public synchronized PackBiome get(String name) {
        String id = ResourceIds.full(name);
        PackBiome b = this.known.get(id);
        if (b == null) {
            JsonElement json = this.data.json("biome", id);
            if (json == null) {
                // Named before 1.18, or nowhere: the pack's dimension goes on with what comes nearest.
                String now = id.startsWith("minecraft:") ? RENAMED.get(id.substring(10)) : null;
                if (now == null) {
                    LOGGER.error("Data packs: there is no biome {}, so plains is in its place.", id);
                }
                b = this.get(now == null ? "minecraft:plains" : now);
                this.known.put(id, b);
                return b;
            }
            b = new PackBiome(id, json.getAsJsonObject(), this.list.size());
            this.known.put(id, b);
            this.list.add(b);
        }
        return b;
    }

    public synchronized List<PackBiome> all() {
        return new ArrayList<PackBiome>(this.list);
    }
}
