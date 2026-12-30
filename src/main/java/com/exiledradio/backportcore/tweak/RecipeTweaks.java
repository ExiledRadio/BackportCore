package com.exiledradio.backportcore.tweak;

import net.minecraft.init.Items;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.util.ResourceLocation;
import net.minecraftforge.fml.common.registry.ForgeRegistries;

import javax.annotation.Nullable;
import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * Script changes to the family's own recipe and value lists, and the mods that apply them.
 *
 * <p>CraftTweaker's {@code mods.backport.*} handlers ({@code compat.crafttweaker}, loaded only with CraftTweaker)
 * fill the lists below; the mod that owns each system reads them. A system's owner calls {@link #register} from
 * pre-init, so a script that changes a system nothing installed has gets a warning in {@code crafttweaker.log},
 * and so {@code /backporttweaks} can show what the system does now.
 *
 * <p>Changes arrive as CraftTweaker's late actions (its post-init), before recipe books and JEI read anything. A
 * system that caches its list compares {@link TweakList#changes()} with the count it built at.
 *
 * <p>Trades are in {@link TradeTweaks}.
 */
public final class RecipeTweaks {

    public static final String STONECUTTER = "Stonecutter";
    public static final String FLETCHING = "Fletching";
    public static final String FLETCHING_ARROWS = "FletchingArrows";
    public static final String SMOKER = "Smoker";
    public static final String BLAST_FURNACE = "BlastFurnace";
    public static final String CAMPFIRE = "Campfire";
    public static final String COMPOSTER = "Composter";
    public static final String SMITHING = "Smithing";
    public static final String VILLAGER_TRADES = "VillagerTrades";
    public static final String WANDERING_TRADER = "WanderingTrader";
    public static final String ARMOR_TRIMS = "ArmorTrims";
    public static final String LOOM = "Loom";
    public static final String COPPER_WAX = "CopperWax";
    public static final String RAW_ORE_MACHINES = "RawOreMachines";

    /** Stonecutter: input block to each shape it cuts into (one input can have many). */
    public static final TweakList<TweakRecipe> STONECUTTER_RECIPES = new TweakList<TweakRecipe>();
    /** Village &amp; Pillage Backport's wood saw, the fletching table: as the stonecutter. */
    public static final TweakList<TweakRecipe> FLETCHING_RECIPES = new TweakList<TweakRecipe>();
    /** The fletching table's Arrows tab: tip, shaft and feather to an arrow. */
    public static final TweakList<TweakArrowRecipe> FLETCHING_ARROW_RECIPES = new TweakList<TweakArrowRecipe>();
    public static final TweakList<TweakRecipe> SMOKER_RECIPES = new TweakList<TweakRecipe>();
    public static final TweakList<TweakRecipe> BLAST_FURNACE_RECIPES = new TweakList<TweakRecipe>();
    /** Every campfire, soul campfire too, as in vanilla's {@code campfire_cooking}. */
    public static final TweakList<TweakRecipe> CAMPFIRE_RECIPES = new TweakList<TweakRecipe>();
    /** {@link TweakRecipe#value} is the chance. */
    public static final TweakList<TweakRecipe> COMPOSTABLES = new TweakList<TweakRecipe>();
    /** Two-slot upgrades ({@code smithing.SmithingUpgrades}); 1.20's table adds the upgrade template. */
    public static final TweakList<TweakRecipe> SMITHING_UPGRADES = new TweakList<TweakRecipe>();
    /** Village &amp; Pillage Backport's loom: the patterns it offers, free or for a pattern item. */
    public static final TweakList<TweakLoomPattern> LOOM_PATTERNS = new TweakList<TweakLoomPattern>();
    /** What waxes copper, besides {@code copper.waxItems} and the ore name honeycomb. Only {@link TweakRecipe#input}. */
    public static final TweakList<TweakRecipe> COPPER_WAX_ITEMS = new TweakList<TweakRecipe>();
    /** Caves &amp; Cliffs Backport's raw ore recipes in other mods' machines; only removes mean anything. */
    public static final TweakList<TweakRawOreRecipe> RAW_ORE_MACHINE_RECIPES = new TweakList<TweakRawOreRecipe>();

    /** What {@code /backporttweaks <system> [args]} prints for one mod's part of a system. */
    public interface Probe {

        /** @return one line per thing worth showing; an empty list when the arguments name nothing */
        List<String> describe(String[] args);
    }

    private static final Map<String, Map<String, Probe>> HANDLERS = new LinkedHashMap<String, Map<String, Probe>>();

    private RecipeTweaks() {
    }

    /**
     * Says this mod applies a system's script changes. From pre-init.
     *
     * @param system one of this class's system names, such as {@link #STONECUTTER}
     * @param modid  the mod applying them
     * @param probe  for {@code /backporttweaks}, or null
     */
    public static synchronized void register(String system, String modid, @Nullable Probe probe) {
        Map<String, Probe> mods = HANDLERS.get(system);
        if (mods == null) {
            mods = new LinkedHashMap<String, Probe>();
            HANDLERS.put(system, mods);
        }
        mods.put(modid, probe);
    }

    /** @return the mods that apply this system's changes, empty if none is installed */
    public static synchronized List<String> handlers(String system) {
        Map<String, Probe> mods = HANDLERS.get(system);
        return mods == null ? Collections.<String>emptyList() : new ArrayList<String>(mods.keySet());
    }

    /** @return every registered system name */
    public static synchronized List<String> systems() {
        return new ArrayList<String>(HANDLERS.keySet());
    }

    /** @return the registered name matching this one ignoring case, or null */
    @Nullable
    public static synchronized String systemNamed(String name) {
        for (String system : HANDLERS.keySet()) {
            if (system.toLowerCase(Locale.ROOT).equals(name.toLowerCase(Locale.ROOT))) {
                return system;
            }
        }
        return null;
    }

    /** @return modid to probe for one system, in registration order */
    static synchronized Map<String, Probe> probes(String system) {
        Map<String, Probe> mods = HANDLERS.get(system);
        return mods == null ? Collections.<String, Probe>emptyMap() : new LinkedHashMap<String, Probe>(mods);
    }

    // ---------------------------------------------------------------------------------------------
    // For probes
    // ---------------------------------------------------------------------------------------------

    /** @return {@code modid:name[:meta]} as a stack, or empty when it names no item */
    public static ItemStack stack(String spec) {
        String[] parts = spec.split(":");
        if (parts.length < 2) {
            return ItemStack.EMPTY;
        }
        Item item = ForgeRegistries.ITEMS.getValue(
                new ResourceLocation(parts[0], parts[1]));
        if (item == null || item == Items.AIR) {
            return ItemStack.EMPTY;
        }
        int meta = 0;
        if (parts.length > 2) {
            try {
                meta = Integer.parseInt(parts[2]);
            } catch (NumberFormatException e) {
                return ItemStack.EMPTY;
            }
        }
        return new ItemStack(item, 1, meta);
    }

    /** @return {@code 2 x modid:name:meta}, as the probes print a stack */
    public static String describe(ItemStack stack) {
        if (stack.isEmpty()) {
            return "nothing";
        }
        return (stack.getCount() != 1 ? stack.getCount() + " x " : "") + stack.getItem().getRegistryName()
                + (stack.getMetadata() != 0 ? ":" + stack.getMetadata() : "");
    }

    // ---------------------------------------------------------------------------------------------
    // Lookups for systems that answer one input at a time
    // ---------------------------------------------------------------------------------------------

    /** @return the first added recipe that takes this input, or null */
    @Nullable
    public static TweakRecipe addedFor(TweakList<TweakRecipe> list, ItemStack input) {
        if (input.isEmpty() || list.isEmpty()) {
            return null;
        }
        for (TweakRecipe recipe : list.added()) {
            if (recipe.takes(input)) {
                return recipe;
            }
        }
        return null;
    }

    /**
     * @param own what the system would make of the input by itself, or empty
     * @return what it makes with the scripts' changes: an added recipe for the input wins, as a CraftTweaker
     * furnace recipe replaces the old one; otherwise the system's own result unless a remove took it out
     */
    public static ItemStack result(TweakList<TweakRecipe> list, ItemStack input, ItemStack own) {
        if (list.isEmpty() || input.isEmpty()) {
            return own;
        }
        TweakRecipe added = addedFor(list, input);
        if (added != null) {
            return added.output.copy();
        }
        if (own.isEmpty() || !list.keeps(TweakRecipe.of(input, own))) {
            return ItemStack.EMPTY;
        }
        return own;
    }

    /** As {@link #result}, for a number: the composter's chance (0 means it does not take the item). */
    public static float value(TweakList<TweakRecipe> list, ItemStack input, float own) {
        if (list.isEmpty() || input.isEmpty()) {
            return own;
        }
        TweakRecipe added = addedFor(list, input);
        if (added != null) {
            return added.value;
        }
        if (own <= 0.0F || !list.keeps(TweakRecipe.ofValue(input, own))) {
            return 0.0F;
        }
        return own;
    }
}
