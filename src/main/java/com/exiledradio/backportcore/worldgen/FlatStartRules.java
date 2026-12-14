package com.exiledradio.backportcore.worldgen;

import com.exiledradio.backportcore.locate.BiomeLocate;
import com.exiledradio.backportcore.structure.DataPlacement;
import com.exiledradio.backportcore.structure.DataStructures;
import com.exiledradio.backportcore.structure.DataTags;
import com.exiledradio.backportcore.structure.ScatteredPlacement;
import com.exiledradio.backportcore.structure.StartRule;
import com.exiledradio.backportcore.structure.Structures;

import net.minecraft.util.math.BlockPos;
import net.minecraft.world.World;

import javax.annotation.Nullable;
import java.util.HashMap;
import java.util.Map;

/**
 * Where structures start in a superflat world made for today's rules ({@link FlatWorlds#MODERN}): 26.4's structure sets
 * (grid, frequency, exclusion zone) and the {@code has_structure} biome tags, on the preset's one biome. The mods that
 * build the structures ask through {@link com.exiledradio.backportcore.structure.StartRules}.
 */
public final class FlatStartRules {

    /** Kinds that ask for a rule, and their vanilla set. */
    private static final Map<String, String> RULED = new HashMap<String, String>();
    /** Every other set whose kind has another name. */
    private static final Map<String, String> KINDS = new HashMap<String, String>();

    static {
        RULED.put(Structures.VILLAGE, "villages");
        RULED.put(Structures.PILLAGER_OUTPOST, "pillager_outposts");
        RULED.put(Structures.SHIPWRECK, "shipwrecks");
        RULED.put(Structures.OCEAN_RUIN, "ocean_ruins");
        RULED.put(Structures.RUINED_PORTAL, "ruined_portals");
        RULED.put(Structures.BURIED_TREASURE, "buried_treasures");
        for (Map.Entry<String, String> e : RULED.entrySet()) {
            KINDS.put(e.getValue(), e.getKey());
        }
        KINDS.put("ancient_cities", Structures.ANCIENT_CITY);
        KINDS.put("trail_ruins", Structures.TRAIL_RUINS);
        KINDS.put("trial_chambers", Structures.TRIAL_CHAMBERS);
        KINDS.put("abandoned_camp", "abandoned_camp");
        KINDS.put("strongholds", "stronghold");
        KINDS.put("mineshafts", "mineshaft");
        KINDS.put("ocean_monuments", "monument");
        KINDS.put("woodland_mansions", "mansion");
        KINDS.put("desert_pyramids", "desert_pyramid");
        KINDS.put("jungle_temples", "jungle_pyramid");
        KINDS.put("swamp_huts", "swamp_hut");
        KINDS.put("igloos", "igloo");
    }

    private FlatStartRules() {
    }

    /** @return the kind a vanilla structure set ("villages") is, or null */
    @Nullable
    static String kindOf(String set) {
        return KINDS.get(set);
    }

    /** @return today's rule for the kind in this world, or null where the kind keeps its own */
    @Nullable
    public static StartRule of(World world, String kind) {
        String set = RULED.get(kind);
        if (set == null || !FlatWorlds.modern(world)) {
            return null;
        }
        DataPlacement placement = DataStructures.vanillaPlacement(set);
        if (placement == null) {
            return null;
        }
        String biome = BiomeLocate.id(world.getBiomeProvider().getBiome(BlockPos.ORIGIN));
        String start = null;
        for (String id : DataStructures.vanillaMembers(set)) {
            // Only a ruined portal's tag has another name than its structure. One biome is in one member's tag at most.
            String tag = id.equals("ruined_portal") ? "ruined_portal_standard" : id;
            if (DataTags.members("worldgen/biome", "minecraft:has_structure/" + tag).contains(biome)) {
                start = id;
                break;
            }
        }
        return new Rule(world.getSeed(), placement, start);
    }

    private static final class Rule implements StartRule {
        private final long seed;
        private final DataPlacement placement;
        @Nullable
        private final String start;

        Rule(long seed, DataPlacement placement, @Nullable String start) {
            this.seed = seed;
            this.placement = placement;
            this.start = start;
        }

        @Override
        public ScatteredPlacement grid() {
            return this.placement.grid();
        }

        @Nullable
        @Override
        public String startAt(int chunkX, int chunkZ) {
            return this.start != null && this.placement.isStructureChunk(this.seed, chunkX, chunkZ, DataStructures::placementOf)
                    ? this.start : null;
        }
    }
}
