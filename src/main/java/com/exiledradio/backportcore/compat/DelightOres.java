package com.exiledradio.backportcore.compat;

import com.exiledradio.backportcore.BackportCore;
import com.exiledradio.backportcore.util.ModIds;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.item.crafting.IRecipe;
import net.minecraft.util.ResourceLocation;
import net.minecraftforge.event.RegistryEvent;
import net.minecraftforge.fml.common.eventhandler.EventPriority;
import net.minecraftforge.fml.common.eventhandler.SubscribeEvent;
import net.minecraftforge.fml.common.registry.ForgeRegistries;
import net.minecraftforge.oredict.OreDictionary;

import java.util.Arrays;
import java.util.LinkedHashMap;
import java.util.Map;

/**
 * The backports' modern items under the ore names the Farmer's Delight Legacy family reads (Farmer's Delight,
 * Brewin' And Chewin', Extra Delight, End's Delight, Fruits Delight and the add-ons on them).
 *
 * <p>Those mods find modern items by Future MC's, Farmer's Future Delight's and Oceanic Expanse's ids, then use ore
 * names as tags: Farmer's Delight counts a block as cooking-pot and skillet heat when its item is in
 * {@code fdCampfires} (honoring the block's {@code lit} property), its stove recipe needs {@code campfire}, its cabinet
 * recipes need {@code crimsonPlank}/{@code crimsonTrapdoor}, and so on. Without these names a backports player's
 * campfire does not heat a pot, sweet berries and honey are not ingredients, and Brewin' And Chewin' recipes only take
 * that mod's own fallback copies.
 *
 * <p>Only ore names are added, so nothing here needs any of those mods; with none installed the names are unused.
 * Every item is looked up by id under the family's mod ids, so whichever backport owns it (or Backport Core when it
 * supplies it) is found. Runs at the start of the recipe registry event, when every item exists and before any
 * recipe (theirs included) is built or its conditions read.
 */
public final class DelightOres {

    private static final String[] FAMILY = {
            BackportCore.MOD_ID, ModIds.CAVES_AND_CLIFFS, ModIds.TRAILS_AND_TALES, ModIds.TRICKY_TRIALS,
            ModIds.UPDATE_AQUATIC, ModIds.BUZZY_BEES, ModIds.GAME_DROPS, ModIds.NETHER_UPDATE,
            ModIds.WILD_UPDATE, ModIds.VILLAGE_AND_PILLAGE};

    /** Item path to the ore names it joins. */
    private static final Map<String, String[]> ORES = new LinkedHashMap<String, String[]>();

    static {
        // Heat and the stove: Farmer's Delight's fdCampfires and campfire, End's Delight's endCampfire.
        ORES.put("campfire", new String[] {"campfire", "fdCampfires", "endCampfire"});
        ORES.put("soul_campfire", new String[] {"fdCampfires"});
        // Berries and honey.
        ORES.put("sweet_berries", new String[] {"cropSweetBerry", "cropBerrySweet", "listAllberry", "bncSweetBerries"});
        ORES.put("glow_berries", new String[] {"cropGlowBerry", "cropBerryGlow", "listAllberry", "bncGlowBerries",
                "fdBoneBrothIngredients"});
        ORES.put("honey_bottle", new String[] {"foodHoney", "honeyBottle", "edlSweetener", "bncHoneyItem"});
        ORES.put("honeycomb", new String[] {"fdHoneycomb", "bncBeeswax"});
        // Sea.
        ORES.put("glow_ink_sac", new String[] {"fdGlowInkSac", "bncGlowInkSac"});
        ORES.put("kelp", new String[] {"bncKelp"});
        ORES.put("dried_kelp", new String[] {"mayBeKelp", "bncDriedKelp"});
        ORES.put("sea_pickle", new String[] {"bncSeaPickle"});
        ORES.put("seagrass", new String[] {"bncSeagrass"});
        ORES.put("turtle_egg", new String[] {"bncTurtleEgg"});
        ORES.put("trident", new String[] {"fdTrident", "fdFlatOnCuttingBoard"});
        ORES.put("spyglass", new String[] {"fdFlatOnCuttingBoard"});
        // Nether.
        ORES.put("crimson_fungus", new String[] {"fdCrimsonFungus", "endCrimsonFungus", "bncCrimsonFungus"});
        ORES.put("warped_fungus", new String[] {"fdWarpedFungus", "endWarpedFungus", "bncWarpedFungus"});
        ORES.put("shroomlight", new String[] {"bncShroomlight"});
        ORES.put("crimson_planks", new String[] {"crimsonPlank"});
        ORES.put("warped_planks", new String[] {"warpedPlank"});
        ORES.put("chain", new String[] {"fdIronChain"});
        ORES.put("netherite_upgrade_smithing_template", new String[] {"fdNetheriteUpgradeTemplate"});
        // Caves.
        ORES.put("hanging_roots", new String[] {"fdBoneBrothIngredients"});
        ORES.put("glow_lichen", new String[] {"fdBoneBrothIngredients"});
        // Flowers, plants and the rest.
        ORES.put("cornflower", new String[] {"fdCornflower"});
        ORES.put("lily_of_the_valley", new String[] {"fdLilyOfTheValley"});
        ORES.put("wither_rose", new String[] {"fdWitherRose", "bncWitherRose"});
        ORES.put("bamboo", new String[] {"bamboo", "endBamboo"});
        ORES.put("leather_horse_armor", new String[] {"fdLeatherHorseArmor"});
        ORES.put("ominous_bottle", new String[] {"bncOminousBottle"});
        ORES.put("cherry_planks", new String[] {"cherryPlank"});
        // Cabinet recipes take a wood's trapdoor by these names.
        for (String[] wood : new String[][] {{"spruce", "spruceTrapdoor"}, {"birch", "birchTrapdoor"},
                {"jungle", "jungleTrapdoor"}, {"acacia", "acaciaTrapdoor"}, {"dark_oak", "darkOakTrapdoor"},
                {"crimson", "crimsonTrapdoor"}, {"warped", "warpedTrapdoor"}}) {
            ORES.put(wood[0] + "_trapdoor", new String[] {wood[1]});
        }
        // Farmer's Delight's per-wood furniture groups (cabinets sit with a wood's doors, signs and fences).
        for (String wood : new String[] {"crimson", "warped", "cherry", "bamboo", "mangrove"}) {
            for (String piece : new String[] {"door", "trapdoor", "sign", "hanging_sign", "fence", "fence_gate",
                    "pressure_plate", "button", "boat", "raft"}) {
                String path = wood + "_" + piece;
                String[] had = ORES.get(path);
                String group = "fdFurniture" + wood;
                if (had == null) {
                    ORES.put(path, new String[] {group});
                } else {
                    String[] both = Arrays.copyOf(had, had.length + 1);
                    both[had.length] = group;
                    ORES.put(path, both);
                }
            }
        }
    }

    private DelightOres() {
    }

    /** Adds every family item to its ore names; an item already under a name is left alone. */
    static int register() {
        int added = 0;
        for (Map.Entry<String, String[]> e : ORES.entrySet()) {
            for (String mod : FAMILY) {
                Item item = ForgeRegistries.ITEMS.getValue(new ResourceLocation(mod, e.getKey()));
                if (item == null) {
                    continue;
                }
                ItemStack stack = new ItemStack(item, 1, OreDictionary.WILDCARD_VALUE);
                for (String ore : e.getValue()) {
                    if (!has(ore, item)) {
                        OreDictionary.registerOre(ore, stack);
                        added++;
                    }
                }
            }
        }
        return added;
    }

    private static boolean has(String ore, Item item) {
        for (ItemStack s : OreDictionary.getOres(ore, false)) {
            if (s.getItem() == item) {
                return true;
            }
        }
        return false;
    }

    /** Registered on the event bus from {@code BackportCore.preInit}. */
    public static final class Events {
        @SubscribeEvent(priority = EventPriority.HIGHEST)
        public void onRecipes(RegistryEvent.Register<IRecipe> event) {
            int added = register();
            BackportCore.LOGGER.debug("Delight ore names: {} entries added", added);
        }
    }
}
