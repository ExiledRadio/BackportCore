package com.exiledradio.backportcore.supply;

import com.exiledradio.backportcore.BackportCore;
import com.exiledradio.backportcore.recipe.RecipeUnlocks;
import com.exiledradio.backportcore.settings.Family;
import com.exiledradio.backportcore.structure.ModernItems;

import net.minecraft.block.Block;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.init.Items;
import net.minecraft.inventory.Container;
import net.minecraft.inventory.InventoryCrafting;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.item.crafting.FurnaceRecipes;
import net.minecraft.item.crafting.IRecipe;
import net.minecraft.item.crafting.Ingredient;
import net.minecraft.util.NonNullList;
import net.minecraft.util.ResourceLocation;
import net.minecraftforge.common.crafting.CompoundIngredient;
import net.minecraftforge.common.crafting.CraftingHelper;
import net.minecraftforge.event.RegistryEvent;
import net.minecraftforge.fml.common.Loader;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.fml.common.eventhandler.EventPriority;
import net.minecraftforge.fml.common.eventhandler.SubscribeEvent;
import net.minecraftforge.fml.common.registry.ForgeRegistries;
import net.minecraftforge.fml.common.registry.GameRegistry;
import net.minecraftforge.oredict.OreDictionary;
import net.minecraftforge.oredict.OreIngredient;
import net.minecraftforge.oredict.ShapedOreRecipe;
import net.minecraftforge.oredict.ShapelessOreRecipe;

import javax.annotation.Nullable;
import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;

/**
 * Vanilla's recipes for Core's supplied blocks ({@link SuppliedBlocks}): {@code assets/backportcore/supplied/recipes.txt},
 * today's crafting and smelting recipes of every table row, written by {@code tools/supplied-blocks/recipes.py}.
 *
 * <p>A recipe is added only for a copy Core registered in this game (a row whose owner is installed has the owner's
 * block and the owner's recipe), and only when every ingredient is in the game. An ingredient is today's item name,
 * resolved as:
 * <ol>
 * <li>another supplied row: Core's copy, or its owner's block when the owner has it;</li>
 * <li>{@link ModernItems}: 1.12.2's item, renamed or not;</li>
 * <li>a family mod's item of the same name ({@code cavesandcliffsbackport:copper_ingot});</li>
 * <li>a tag: every item of it that resolves, and the ore name 1.12.2 mods use for it ({@code planks} is
 * {@code plankWood}).</li>
 * </ol>
 * A recipe whose grid another recipe already takes (1.12.2's trapdoor takes any six planks) is left out: it would
 * never be the one crafted. Copies with none of their recipes stay decorative. Village &amp; Pillage Backport's
 * stonecutter derives its cuts from crafting recipes, so it cuts the stairs, slabs and walls these give.
 *
 * @since 1.5.1
 */
@Mod.EventBusSubscriber(modid = BackportCore.MOD_ID)
public final class SuppliedRecipes {

    private static final String TABLE = "/assets/backportcore/supplied/recipes.txt";

    /** Today's tags and the ore names 1.12.2 mods register the same things under. */
    private static final Map<String, String> ORE_NAMES = new HashMap<String, String>();

    static {
        ORE_NAMES.put("planks", "plankWood");
        ORE_NAMES.put("logs", "logWood");
        ORE_NAMES.put("wooden_slabs", "slabWood");
    }

    /** Added this game: recipe name to the copy it makes. For the self-tests. */
    private static final Map<String, String> ADDED = new LinkedHashMap<String, String>();
    /** Today's ids an ingredient named that nothing in this game gives, and how many recipes wanted each. */
    private static final Map<String, Integer> MISSING = new TreeMap<String, Integer>();

    public static volatile int added;
    public static volatile int smelting;
    public static volatile int decorative;

    private SuppliedRecipes() {
    }

    /** @return the recipes added this game, recipe name to the copy's path */
    public static synchronized Map<String, String> added() {
        return Collections.unmodifiableMap(new LinkedHashMap<String, String>(ADDED));
    }

    /** @return today's ids that kept a recipe out, with how many recipes each kept out */
    public static synchronized Map<String, Integer> missing() {
        return Collections.unmodifiableMap(new TreeMap<String, Integer>(MISSING));
    }

    /** Late, so every other mod's recipes are in when Core checks a grid is free. */
    @SubscribeEvent(priority = EventPriority.LOWEST)
    public static synchronized void registerRecipes(RegistryEvent.Register<IRecipe> event) {
        Map<String, Block> copies = SuppliedBlocks.blocks();
        if (copies.isEmpty()) {
            return;
        }
        long start = System.nanoTime();
        ADDED.clear();
        MISSING.clear();
        Map<String, Set<String>> tags = new HashMap<String, Set<String>>();
        List<String[]> recipes = new ArrayList<String[]>();
        read(tags, recipes);

        Set<String> crafted = new LinkedHashSet<String>();
        Set<String> wanted = new LinkedHashSet<String>();
        Set<String> takenResults = new LinkedHashSet<String>();
        List<String> takenNames = new ArrayList<String>();
        int taken = 0;
        int smelted = 0;
        for (String[] r : recipes) {
            String result = r[2];
            Block copy = copies.get(result);
            if (copy == null || SuppliedBlocks.row(copy) == null) {
                continue;
            }
            wanted.add(result);
            Item item = SuppliedBlocks.itemOf(copy);
            if (item == Items.AIR) {
                continue;
            }
            ItemStack out = new ItemStack(item, Integer.parseInt(r[3]));
            Set<String> missing = new LinkedHashSet<String>();
            try {
                if ("smelting".equals(r[0])) {
                    Ingredient in = ingredient(r[5], tags, missing);
                    if (!missing.isEmpty()) {
                        miss(missing);
                        continue;
                    }
                    ItemStack input = in.getMatchingStacks()[0];
                    if (!FurnaceRecipes.instance().getSmeltingResult(input).isEmpty()) {
                        taken++;
                        takenResults.add(result);
                        takenNames.add(r[1]);
                        continue;
                    }
                    for (ItemStack s : in.getMatchingStacks()) {
                        GameRegistry.addSmelting(s.copy(), out, Float.parseFloat(r[4]));
                    }
                    smelted++;
                } else {
                    IRecipe recipe = "shaped".equals(r[0]) ? shaped(r, out, tags, missing) : shapeless(r, out, tags, missing);
                    if (recipe == null) {
                        miss(missing);
                        continue;
                    }
                    if (takenBy(recipe, "shaped".equals(r[0]) ? r[5].split("\\|") : null)) {
                        taken++;
                        takenResults.add(result);
                        takenNames.add(r[1]);
                        continue;
                    }
                    recipe.setRegistryName(new ResourceLocation(BackportCore.MOD_ID, "supplied/" + r[1]));
                    event.getRegistry().register(recipe);
                }
                ADDED.put(r[1], result);
                crafted.add(result);
            } catch (RuntimeException e) {
                BackportCore.LOGGER.warn("Supplied blocks: could not add the recipe {}.", r[1], e);
            }
        }
        if (!ADDED.isEmpty()) {
            RecipeUnlocks.addMod(BackportCore.MOD_ID);
        }
        int rows = 0;
        for (String path : copies.keySet()) {
            if (SuppliedTable.rows().containsKey(path)) {
                rows++;
            }
        }
        added = ADDED.size();
        smelting = smelted;
        decorative = rows - crafted.size();
        int noRecipe = rows - wanted.size();
        takenResults.removeAll(crafted);
        BackportCore.LOGGER.info("Supplied blocks: {} recipes added ({} smelting) for {} copies, {} left decorative ({} missing ingredients, {} whose grid"
                + " another recipe has, {} with no vanilla recipe) ({} ms).", added, smelted, crafted.size(), decorative,
                decorative - noRecipe - takenResults.size(), takenResults.size(), noRecipe, (System.nanoTime() - start) / 1000000);
        if (!MISSING.isEmpty()) {
            BackportCore.LOGGER.debug("Supplied blocks: ingredients not in this game: {}", MISSING);
        }
        if (!takenNames.isEmpty()) {
            BackportCore.LOGGER.debug("Supplied blocks: recipes whose grid another recipe has: {}", takenNames);
        }
    }

    private static void miss(Set<String> missing) {
        for (String m : missing) {
            Integer n = MISSING.get(m);
            MISSING.put(m, n == null ? 1 : n + 1);
        }
    }

    @Nullable
    private static IRecipe shaped(String[] r, ItemStack out, Map<String, Set<String>> tags, Set<String> missing) {
        String[] rows = r[5].split("\\|");
        Map<Character, Ingredient> keys = new HashMap<Character, Ingredient>();
        for (int i = 6; i < r.length; i++) {
            keys.put(r[i].charAt(0), ingredient(r[i].substring(2), tags, missing));
        }
        if (!missing.isEmpty()) {
            return null;
        }
        CraftingHelper.ShapedPrimer primer = new CraftingHelper.ShapedPrimer();
        primer.width = rows[0].length();
        primer.height = rows.length;
        primer.mirrored = true;
        primer.input = NonNullList.withSize(primer.width * primer.height, Ingredient.EMPTY);
        for (int y = 0; y < rows.length; y++) {
            for (int x = 0; x < primer.width; x++) {
                char c = rows[y].charAt(x);
                if (c != '_') {
                    primer.input.set(y * primer.width + x, keys.get(c));
                }
            }
        }
        return new ShapedOreRecipe(group(r[4]), out, primer);
    }

    @Nullable
    private static IRecipe shapeless(String[] r, ItemStack out, Map<String, Set<String>> tags, Set<String> missing) {
        NonNullList<Ingredient> in = NonNullList.create();
        for (int i = 5; i < r.length; i++) {
            in.add(ingredient(r[i], tags, missing));
        }
        return missing.isEmpty() ? new ShapelessOreRecipe(group(r[4]), in, out) : null;
    }

    @Nullable
    private static ResourceLocation group(String group) {
        return "-".equals(group) ? null : new ResourceLocation(BackportCore.MOD_ID, group);
    }

    // ---- ingredients

    /** @return the ingredient for one cell ({@code a,b,#tag}); adds each id nothing gives to {@code missing} */
    private static Ingredient ingredient(String spec, Map<String, Set<String>> tags, Set<String> missing) {
        List<ItemStack> stacks = new ArrayList<ItemStack>();
        String ore = null;
        for (String part : spec.split(",")) {
            if (part.startsWith("#")) {
                String tag = part.substring(1);
                Set<String> items = tags.get(tag);
                if (items != null) {
                    for (String id : items) {
                        ItemStack s = stack(id);
                        if (!s.isEmpty()) {
                            stacks.add(s);
                        }
                    }
                }
                String name = ORE_NAMES.get(tag);
                if (name != null && !OreDictionary.getOres(name, false).isEmpty()) {
                    ore = name;
                }
            } else {
                ItemStack s = stack(part);
                if (!s.isEmpty()) {
                    stacks.add(s);
                }
            }
        }
        if (stacks.isEmpty() && ore == null) {
            missing.add(spec);
            return Ingredient.EMPTY;
        }
        Ingredient items = Ingredient.fromStacks(stacks.toArray(new ItemStack[0]));
        if (ore == null) {
            return items;
        }
        if (stacks.isEmpty()) {
            return new OreIngredient(ore);
        }
        return new Compound(Arrays.asList(new OreIngredient(ore), items));
    }

    /** CompoundIngredient's constructor is protected. */
    private static final class Compound extends CompoundIngredient {
        Compound(List<Ingredient> children) {
            super(children);
        }
    }

    /** @return this game's stack for today's item id (no namespace), or EMPTY */
    static ItemStack stack(String id) {
        if (com.exiledradio.backportcore.shared.SharedBlocks.registers(id)) {
            // Core's own real block (shared/SharedBlocks), never a supplied copy.
            ItemStack shared = registered(new ResourceLocation(BackportCore.MOD_ID, id));
            if (!shared.isEmpty()) {
                return shared;
            }
        }
        SuppliedTable.Row row = SuppliedTable.rows().get(id);
        if (row != null) {
            Block copy = SuppliedBlocks.block(id);
            if (copy != null) {
                Item item = SuppliedBlocks.itemOf(copy);
                return item == Items.AIR ? ItemStack.EMPTY : new ItemStack(item);
            }
            if (row.owner != null && Loader.isModLoaded(row.owner)) {
                ItemStack s = registered(new ResourceLocation(row.owner, row.ownerName));
                if (!s.isEmpty()) {
                    return s;
                }
            }
        }
        ItemStack vanilla = ModernItems.stack("minecraft:" + id);
        if (!vanilla.isEmpty()) {
            return vanilla;
        }
        for (Family.Member m : Family.MEMBERS) {
            if (!BackportCore.MOD_ID.equals(m.modid) && Loader.isModLoaded(m.modid)) {
                ItemStack s = registered(new ResourceLocation(m.modid, id));
                if (!s.isEmpty()) {
                    return s;
                }
            }
        }
        return ItemStack.EMPTY;
    }

    private static ItemStack registered(ResourceLocation id) {
        Item item = ForgeRegistries.ITEMS.containsKey(id) ? ForgeRegistries.ITEMS.getValue(id) : null;
        return item == null || item == Items.AIR ? ItemStack.EMPTY : new ItemStack(item);
    }

    // ---- another recipe on the same grid

    private static final class Bench extends Container {
        @Override
        public boolean canInteractWith(EntityPlayer player) {
            return false;
        }

        @Override
        public void onCraftMatrixChanged(net.minecraft.inventory.IInventory inventory) {
        }
    }

    /** @return true when a recipe already in the registry matches this one's grid, filled with each cell's first item */
    private static boolean takenBy(IRecipe mine, @Nullable String[] pattern) {
        InventoryCrafting grid = new InventoryCrafting(new Bench(), 3, 3);
        List<Ingredient> in = mine.getIngredients();
        int width = pattern == null ? 3 : pattern[0].length();
        for (int i = 0; i < in.size(); i++) {
            ItemStack[] options = in.get(i).getMatchingStacks();
            if (options.length == 0) {
                continue;
            }
            ItemStack s = options[0].copy();
            if (s.getMetadata() == OreDictionary.WILDCARD_VALUE) {
                s.setItemDamage(0);
            }
            s.setCount(1);
            int slot = pattern == null ? i : (i / width) * 3 + i % width;
            grid.setInventorySlotContents(slot, s);
        }
        for (IRecipe other : ForgeRegistries.RECIPES.getValuesCollection()) {
            if (other == mine || other.isDynamic()) {
                continue;
            }
            try {
                if (other.matches(grid, null)) {
                    return true;
                }
            } catch (RuntimeException e) {
                // A recipe that needs a world: not a plain grid recipe.
            }
        }
        return false;
    }

    // ---- the table

    private static void read(Map<String, Set<String>> tags, List<String[]> recipes) {
        try (InputStream in = SuppliedRecipes.class.getResourceAsStream(TABLE)) {
            if (in == null) {
                BackportCore.LOGGER.error("The supplied-block recipes {} are missing from the jar.", TABLE);
                return;
            }
            BufferedReader reader = new BufferedReader(new InputStreamReader(in, StandardCharsets.UTF_8));
            String line;
            while ((line = reader.readLine()) != null) {
                if (line.isEmpty() || line.charAt(0) == '#') {
                    continue;
                }
                String[] f = line.split("\t");
                if ("tag".equals(f[0])) {
                    tags.put(f[1], new LinkedHashSet<String>(Arrays.asList(f[2].split(","))));
                } else {
                    recipes.add(f);
                }
            }
        } catch (IOException | RuntimeException e) {
            BackportCore.LOGGER.error("Could not read the supplied-block recipes {}.", TABLE, e);
        }
    }
}
