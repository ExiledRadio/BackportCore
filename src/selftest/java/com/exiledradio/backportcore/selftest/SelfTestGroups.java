package com.exiledradio.backportcore.selftest;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * The names for {@code -PselftestOnly=<group>[,<group>...]} and the tests each runs, in order. Without a name, every
 * test of {@link SelfTest} that is not marked otherwise runs.
 *
 * <p>{@code gradlew selftestGroups -Pselftest} prints this table: {@link #main}.
 */
public final class SelfTestGroups {

    private static final Map<String, List<SelfTest>> GROUPS = new LinkedHashMap<String, List<SelfTest>>();

    static {
        group("deepwater", SelfTest.FLUID_READ, SelfTest.DEEP_WATER);
        group("water", SelfTest.WATER, SelfTest.WATER_RULE, SelfTest.VANILLA_WATER);
        group("patches", SelfTest.PATCH);
        group("builtinwater", SelfTest.BUILTIN_WATER);
        group("liquids", SelfTest.LIQUID);
        group("builtinwaterreload", SelfTest.BUILTIN_WATER_RELOAD);
        group("calmwater", SelfTest.CALM_WATER);
        group("waterbench", SelfTest.WATER_BENCH);
        group("poses", SelfTest.POSE, SelfTest.CRAWL, SelfTest.SWIM, SelfTest.MECHANICS);
        group("swim", SelfTest.POSE, SelfTest.CRAWL, SelfTest.SWIM);
        group("requests", SelfTest.OWNERSHIP, SelfTest.MENU_MUSIC, SelfTest.VERSION_GATE, SelfTest.BACKPORT_HOOKS, SelfTest.CAVE_WORLDGEN);
        group("look113", SelfTest.LOOK113_TO115);
        group("lookfeel", SelfTest.LOOK_FEEL, SelfTest.LOOK116_TO118, SelfTest.LOOK119_TO120, SelfTest.LOOK121,
                SelfTest.START_SCREEN);
        group("looksettings", SelfTest.LOOK_SWITCH);
        group("corefeel", SelfTest.OLDER_BACKPORT);
        group("legacyjars", SelfTest.OLDER_BACKPORT_JARS);
        group("textures", SelfTest.TEXTURE_LAYER);
        group("flat", SelfTest.FLAT_WORLD);
        group("suggest", SelfTest.SUGGESTION, SelfTest.SMELTING_BOOK);
        group("gameevents", SelfTest.GAME_EVENT, SelfTest.GAME_EVENT_SOURCE, SelfTest.PISTON);
        group("sleep", SelfTest.SLEEP);
        group("packets", SelfTest.HOST_PACKET);
        group("boatleash", SelfTest.BOAT_LEASH);
        group("pearls", SelfTest.PEARL);
        group("snow", SelfTest.SNOW);
        group("commands", SelfTest.COMMAND, SelfTest.CLICK_ACTION, SelfTest.TOP_LEVEL_COMMAND);
        group("gamerules", SelfTest.GAME_RULES, SelfTest.GAME_RULE_NAMES);
        group("boats", SelfTest.BOAT);
        group("teids", SelfTest.TILE_ENTITY_ID);
        group("poi", SelfTest.POI_LOCATE);
        group("locatebiome", SelfTest.BIOME_LOCATE);
        group("simulation", SelfTest.SIMULATION);
        group("datastructures", SelfTest.DATA_STRUCTURE, SelfTest.DATA_FEATURE, SelfTest.STRUCTURE_ORDER,
                SelfTest.DATA_STRUCTURE_AUTHORS);
        group("worldgenspawn", SelfTest.WORLD_GEN_SPAWN);
        group("mechanics", SelfTest.MECHANICS);
        group("tags", SelfTest.TAG);
        group("jigsaw", SelfTest.JIGSAW_BLOCK);
        group("testblocks", SelfTest.TEST_BLOCK);
        group("structexport", SelfTest.STRUCTURE_EXPORT);
        group("details", SelfTest.DETAILS);
        group("debugstick", SelfTest.DEBUG_STICK);
        group("goat", SelfTest.GOAT);
        group("shared", SelfTest.SHARED_BLOCKS);
        group("dynamictrees", SelfTest.DYNAMIC_TREES);
        group("supplied", SelfTest.SUPPLIED, SelfTest.SUPPLIED_TILE);
        group("suppliedtiles", SelfTest.SUPPLIED_TILE);
        group("freeze", SelfTest.FREEZE);
        group("biomeweights", SelfTest.BIOME_WEIGHTS);
        group("climate", SelfTest.CLIMATE);
        group("rideeffects", SelfTest.RIDE_EFFECTS);
        group("features", SelfTest.FEATURE);
        group("lootmods", SelfTest.LOOT_MODIFIER);
        group("datapacks", SelfTest.DATA_PACK, SelfTest.RECIPE_PACK, SelfTest.ADVANCEMENT_PACK, SelfTest.COMPONENT,
                SelfTest.SONG, SelfTest.EQUIPPABLE, SelfTest.ENCHANTMENT_PACK, SelfTest.WORLD_PACK, SelfTest.EMULATED,
                SelfTest.FUNCTION, SelfTest.ADVANCEMENT_CRITERIA, SelfTest.PACK_ENTRIES, SelfTest.FUNCTION_SYNTAX,
                SelfTest.FUNCTION_FEEDBACK, SelfTest.VEIN_MINER, SelfTest.POST_EFFECT, SelfTest.TRIM_MATERIAL);
        group("components", SelfTest.COMPONENT);
        group("enchantments", SelfTest.ENCHANTMENT_PACK);
        group("packscreen", SelfTest.NEW_WORLD_PACKS);
        group("join", SelfTest.PLAYERS_WITHOUT_CORE);
        // No test: with packscreen before it, that test waits for a client to join (NewWorldPacksTests).
        group("hold");
        group("worldpacks", SelfTest.WORLD_PACK);
        group("emulated", SelfTest.EMULATED);
        group("dump", SelfTest.DATA_PACK_DUMP);
        group("registries", SelfTest.REGISTRY_PACK);
        group("songs", SelfTest.SONG);
        group("equippable", SelfTest.EQUIPPABLE);
        group("playtestregistries", SelfTest.PACK_ENTRIES);
        group("trimmaterials", SelfTest.TRIM_MATERIAL);
        group("overrides", SelfTest.OVERRIDE);
        group("realpacks", SelfTest.REAL_PACK);
        group("functions", SelfTest.FUNCTION, SelfTest.FUNCTION_SYNTAX, SelfTest.FUNCTION_FEEDBACK,
                SelfTest.VEIN_MINER, SelfTest.POST_EFFECT, SelfTest.TOP_LEVEL_COMMAND);
        group("toplevel", SelfTest.TOP_LEVEL_COMMAND);
        group("playtestfixes", SelfTest.FUNCTION_SYNTAX, SelfTest.FUNCTION_FEEDBACK, SelfTest.MODERN_KEY);
        group("modernkeys", SelfTest.MODERN_KEY);
        group("playreport", SelfTest.PLAY_SESSION);
        group("veinminer", SelfTest.VEIN_MINER);
        group("posteffect", SelfTest.POST_EFFECT);
        group("functionpacks", SelfTest.FUNCTION_PACK);
        group("playtestadvancements", SelfTest.ADVANCEMENT_CRITERIA);
        group("packworlds", SelfTest.PACK_WORLD);
        group("shapes", SelfTest.SHAPE);
        group("attributes", SelfTest.ATTRIBUTE);
        group("attachments", SelfTest.ATTACHMENT);
    }

    private SelfTestGroups() {
    }

    private static void group(String name, SelfTest... tests) {
        GROUPS.put(name, Arrays.asList(tests));
    }

    /** @return the group's tests, or null if there is no such group */
    static List<SelfTest> tests(String group) {
        return GROUPS.get(group);
    }

    static List<SelfTest> byDefault() {
        List<SelfTest> tests = new ArrayList<SelfTest>();
        for (SelfTest test : SelfTest.values()) {
            if (test.notByDefault == null) {
                tests.add(test);
            }
        }
        return tests;
    }

    /** Prints the groups, then every test with its class and why it does not run by default, if it does not. */
    public static void main(String[] args) {
        System.out.println("Groups (-PselftestOnly=<group>[,<group>...]):");
        for (Map.Entry<String, List<SelfTest>> group : GROUPS.entrySet()) {
            System.out.printf("  %-22s %s%n", group.getKey(), group.getValue());
        }
        System.out.println("Tests, in the default run's order:");
        for (SelfTest test : SelfTest.values()) {
            String when = test.notByDefault == null ? "" : "  not by default: " + test.notByDefault;
            System.out.printf("  %-26s %s%s%n", test, test.tests.getSimpleName(), when);
        }
    }
}
