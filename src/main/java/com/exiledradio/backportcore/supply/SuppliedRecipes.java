package com.exiledradio.backportcore.supply;

import com.exiledradio.backportcore.BackportCore;
import com.exiledradio.backportcore.datapack.PackFormat;
import com.exiledradio.backportcore.recipe.PackRecipes;
import com.exiledradio.backportcore.recipe.RecipeUnlocks;
import com.exiledradio.backportcore.shared.SharedBlocks;
import com.exiledradio.backportcore.tag.ItemTag;
import com.exiledradio.backportcore.settings.Family;
import com.exiledradio.backportcore.structure.ModernItems;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonPrimitive;

import net.minecraft.block.Block;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.init.Items;
import net.minecraft.inventory.Container;
import net.minecraft.inventory.IInventory;
import net.minecraft.inventory.InventoryCrafting;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.item.crafting.FurnaceRecipes;
import net.minecraft.item.crafting.IRecipe;
import net.minecraft.item.crafting.Ingredient;
import net.minecraft.util.ResourceLocation;
import net.minecraftforge.event.RegistryEvent;
import net.minecraftforge.fml.common.Loader;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.fml.common.eventhandler.EventPriority;
import net.minecraftforge.fml.common.eventhandler.SubscribeEvent;
import net.minecraftforge.fml.common.registry.ForgeRegistries;
import net.minecraftforge.fml.common.registry.GameRegistry;
import net.minecraftforge.oredict.OreDictionary;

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
 * block and the owner's recipe; one whose owner has the feature switched off gets none), and only when every
 * ingredient is in the game. An ingredient is today's item name,
 * resolved as:
 * <ol>
 * <li>another supplied row: Core's copy, or its owner's block when the owner has it;</li>
 * <li>{@link ModernItems}: 1.12.2's item, renamed or not;</li>
 * <li>a family mod's item of the same name ({@code cavesandcliffsbackport:copper_ingot});</li>
 * <li>a tag: every item of it that resolves, and the ore name 1.12.2 mods use for it ({@code planks} is
 * {@code plankWood}).</li>
 * </ol>
 * A recipe whose grid another recipe already takes (1.12.2's trapdoor takes any six planks) is left out: it would
 * never be the one crafted. Copies with none of their recipes stay decorative. Since 1.9.0 each row is built as
 * today's recipe JSON by the data pack reader ({@link PackRecipes}), with this table's names. Village &amp; Pillage Backport's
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

    private static volatile int added;
    private static volatile int smelting;
    private static volatile int decorative;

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
        ADDED.clear();
        MISSING.clear();
        make(copies, new Sink() {
            @Override
            public void craft(ResourceLocation id, IRecipe recipe, JsonObject json) {
                recipe.setRegistryName(id);
                event.getRegistry().register(recipe);
            }

            @Override
            public void smelt(ItemStack in, ItemStack out, float xp) {
                GameRegistry.addSmelting(in, out, xp);
            }
        });
    }

    /** Where {@link #make} puts what it makes. Since 1.9.0. */
    public interface Sink {
        void craft(ResourceLocation id, IRecipe recipe, JsonObject json);

        void smelt(ItemStack in, ItemStack out, float xp);
    }

    /** The recipes of the open world's own copies ({@link SuppliedBlocks#forWorld}). Since 1.9.0. */
    public static synchronized void makeForWorld(Sink sink) {
        Map<String, Block> copies = SuppliedBlocks.blocks();
        copies = new LinkedHashMap<String, Block>(copies);
        copies.keySet().retainAll(SuppliedBlocks.forWorld());
        if (!copies.isEmpty()) {
            make(copies, sink);
        }
    }

    /** A client's copy of a world's recipe ({@link Sink#craft}'s JSON), or null. Since 1.9.0. */
    @Nullable
    public static IRecipe read(JsonObject json) {
        Map<String, Set<String>> tags = new HashMap<String, Set<String>>();
        read(tags, new ArrayList<String[]>());
        return PackRecipes.crafting(json, null, new TableNames(tags));
    }

    private static void make(Map<String, Block> copies, Sink sink) {
        long start = System.nanoTime();
        Map<String, Set<String>> tags = new HashMap<String, Set<String>>();
        List<String[]> recipes = new ArrayList<String[]>();
        read(tags, recipes);
        PackRecipes.Resolver names = new TableNames(tags);

        Set<String> crafted = new LinkedHashSet<String>();
        Set<String> wanted = new LinkedHashSet<String>();
        Set<String> takenResults = new LinkedHashSet<String>();
        List<String> takenNames = new ArrayList<String>();
        int taken = 0;
        int smelted = 0;
        for (String[] r : recipes) {
            String result = r[2];
            Block copy = copies.get(result);
            if (copy == null || SuppliedBlocks.row(copy) == null || SuppliedBlocks.switchedOff(SuppliedBlocks.row(copy))) {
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
                JsonObject json = json(r);
                if ("smelting".equals(r[0])) {
                    Ingredient in = PackRecipes.ingredient(json.get("ingredient"), null, names);
                    if (in == null || in.getMatchingStacks().length == 0) {
                        missing.add(r[5]);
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
                        sink.smelt(s.copy(), out, Float.parseFloat(r[4]));
                    }
                    smelted++;
                } else {
                    IRecipe recipe = PackRecipes.crafting(json, null, names);
                    if (recipe == null) {
                        missing(r, json, names, missing);
                        miss(missing);
                        continue;
                    }
                    if (takenBy(recipe, "shaped".equals(r[0]) ? r[5].split("\\|") : null)) {
                        taken++;
                        takenResults.add(result);
                        takenNames.add(r[1]);
                        continue;
                    }
                    sink.craft(new ResourceLocation(BackportCore.MOD_ID, "supplied/" + r[1]), recipe, json);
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

    /**
     * A table row as today's recipe JSON, built by the data pack reader ({@link PackRecipes#crafting}) with this
     * table's names. Since 1.9.0.
     */
    static JsonObject json(String[] r) {
        JsonObject json = new JsonObject();
        if (!"-".equals(r[4])) {
            json.addProperty("group", r[4]);
        }
        JsonObject result = new JsonObject();
        result.addProperty("id", "minecraft:" + r[2]);
        result.addProperty("count", Integer.parseInt(r[3]));
        json.add("result", result);
        if ("smelting".equals(r[0])) {
            json.addProperty("type", "minecraft:smelting");
            json.add("ingredient", cell(r[5]));
            json.addProperty("experience", Float.parseFloat(r[4]));
            json.remove("group");
        } else if ("shaped".equals(r[0])) {
            json.addProperty("type", "minecraft:crafting_shaped");
            JsonArray pattern = new JsonArray();
            for (String row : r[5].split("\\|")) {
                pattern.add(row.replace('_', ' '));
            }
            json.add("pattern", pattern);
            JsonObject key = new JsonObject();
            for (int i = 6; i < r.length; i++) {
                key.add(r[i].substring(0, 1), cell(r[i].substring(2)));
            }
            json.add("key", key);
        } else {
            json.addProperty("type", "minecraft:crafting_shapeless");
            JsonArray in = new JsonArray();
            for (int i = 5; i < r.length; i++) {
                in.add(cell(r[i]));
            }
            json.add("ingredients", in);
        }
        return json;
    }

    /** One cell ({@code a,b,#tag}) as today's ingredient: an id, a {@code #tag}, or a list of them. */
    private static JsonElement cell(String spec) {
        String[] parts = spec.split(",");
        if (parts.length == 1) {
            return new JsonPrimitive(name(parts[0]));
        }
        JsonArray list = new JsonArray();
        for (String part : parts) {
            list.add(name(part));
        }
        return list;
    }

    private static String name(String part) {
        return part.startsWith("#") ? "#minecraft:" + part.substring(1) : "minecraft:" + part;
    }

    /** This table's names: {@link #stack}, and its own tags with the ore names 1.12.2 mods use for them. */
    private static final class TableNames implements PackRecipes.Resolver {
        private final Map<String, Set<String>> tags;

        TableNames(Map<String, Set<String>> tags) {
            this.tags = tags;
        }

        @Override
        public ItemStack item(String id, @Nullable PackFormat format) {
            return stack(id.substring(id.indexOf(':') + 1));
        }

        @Override
        public void tag(String tag, List<ItemStack> items, List<ItemTag> itemTags, List<String> ores) {
            String path = tag.substring(tag.indexOf(':') + 1);
            Set<String> members = this.tags.get(path);
            if (members != null) {
                for (String id : members) {
                    ItemStack s = stack(id);
                    if (!s.isEmpty()) {
                        items.add(s);
                    }
                }
            }
            String ore = ORE_NAMES.get(path);
            if (ore != null && !OreDictionary.getOres(ore, false).isEmpty()) {
                ores.add(ore);
            }
        }

        @Override
        public boolean oresFirst() {
            return true;
        }
    }

    /** Adds to {@code missing} each cell of the row that names nothing in this game. */
    private static void missing(String[] r, JsonObject json, PackRecipes.Resolver names, Set<String> missing) {
        List<String> cells = new ArrayList<String>();
        if ("shaped".equals(r[0])) {
            for (int i = 6; i < r.length; i++) {
                cells.add(r[i].substring(2));
            }
        } else {
            for (int i = 5; i < r.length; i++) {
                cells.add(r[i]);
            }
        }
        for (String c : cells) {
            if (PackRecipes.ingredient(cell(c), null, names) == null) {
                missing.add(c);
            }
        }
    }

    /** @return this game's stack for today's item id (no namespace), or EMPTY */
    static ItemStack stack(String id) {
        if (SharedBlocks.registers(id)) {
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
        public void onCraftMatrixChanged(IInventory inventory) {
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

    /** For Core's self-tests: {@link #added}. */
    public static int addedForTests() {
        return added;
    }

    /** For Core's self-tests: {@link #decorative}. */
    public static int decorativeForTests() {
        return decorative;
    }
}
