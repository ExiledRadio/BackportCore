package com.exiledradio.backportcore.worldgen;

import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.Map;

/**
 * Today's superflat presets (26.4's {@code flat_level_generator_preset} and {@code world_preset/flat}) as 1.12.2 preset
 * codes, for {@link FlatWorlds}.
 *
 * <p>The ground is at 1.12.2's y 0, not -64, so two presets leave out the 64 blocks of filler 1.18 gave them to keep
 * their surface where it was: Water World's deepslate and 64 of Redstone Ready's sandstone. The water, the monuments
 * and the sandstone's top are then at today's heights.
 *
 * <p>Options a mod is needed for (outposts, shipwrecks) stay in the code without it and do nothing. {@code
 * distance=34} is today's village spacing, which 1.12.2's own village generator reads too.
 */
public final class FlatPresets {

    private static final String VILLAGES = "village(distance=34)";
    private static final String M = FlatWorlds.MODERN + ",";
    /** The two presets that leave the 64 blocks out are where today's are, so heights count from 0 (FlatWorlds.todaysY). */
    private static final String TRIMMED = FlatWorlds.MODERN + "(" + FlatWorlds.FLOOR + "=0)";

    /** The preset a new superflat world gets when none was picked: unlike Classic Flat in the list, with strongholds. */
    public static final String DEFAULT = "3;minecraft:bedrock,2*minecraft:dirt,minecraft:grass;1;" + M + "stronghold," + VILLAGES;

    /** Today's list in its order, by the last part of 1.12.2's name key ({@code createWorld.customize.preset.<key>}). */
    public static final Map<String, String> LIST;

    static {
        Map<String, String> list = new LinkedHashMap<String, String>();
        list.put("classic_flat", "3;minecraft:bedrock,2*minecraft:dirt,minecraft:grass;1;" + M + VILLAGES);
        list.put("tunnelers_dream", "3;minecraft:bedrock,230*minecraft:stone,5*minecraft:dirt,minecraft:grass;3;" + M
                + "decoration,mineshaft,stronghold");
        list.put("water_world", "3;minecraft:bedrock,5*minecraft:stone,5*minecraft:dirt,5*minecraft:gravel,90*minecraft:water;24;" + TRIMMED
                + ",ocean_ruin,shipwreck,oceanmonument");
        list.put("overworld", "3;minecraft:bedrock,59*minecraft:stone,3*minecraft:dirt,minecraft:grass;1;" + M
                + "decoration,lakes," + VILLAGES + ",mineshaft,pillager_outpost,ruined_portal,stronghold");
        list.put("snowy_kingdom", "3;minecraft:bedrock,59*minecraft:stone,3*minecraft:dirt,minecraft:grass,minecraft:snow_layer;12;" + M
                + VILLAGES + ",biome_1");
        list.put("bottomless_pit", "3;2*minecraft:cobblestone,3*minecraft:dirt,minecraft:grass;1;" + M + VILLAGES);
        list.put("desert", "3;minecraft:bedrock,3*minecraft:stone,52*minecraft:sandstone,8*minecraft:sand;2;" + M
                + "decoration," + VILLAGES + ",biome_1,mineshaft,stronghold");
        list.put("redstone_ready", "3;minecraft:bedrock,3*minecraft:stone,52*minecraft:sandstone;2;" + TRIMMED);
        list.put("the_void", "3;minecraft:air;127;" + M + "decoration");
        LIST = Collections.unmodifiableMap(list);
    }

    private FlatPresets() {
    }
}
