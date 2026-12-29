package com.exiledradio.backportcore.selftest.datapack;

import com.exiledradio.backportcore.datapack.PackRepository;
import com.exiledradio.backportcore.recipe.PackRecipes;
import net.minecraft.init.Blocks;
import net.minecraft.init.Items;
import net.minecraft.inventory.Container;
import net.minecraft.inventory.InventoryCrafting;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.item.crafting.CraftingManager;
import net.minecraft.item.crafting.FurnaceRecipes;
import net.minecraft.item.crafting.IRecipe;
import net.minecraft.util.ResourceLocation;
import net.minecraftforge.fml.common.registry.ForgeRegistries;

import java.io.File;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;

import static com.exiledradio.backportcore.selftest.SelfTestRunner.check;
import static com.exiledradio.backportcore.selftest.SelfTestRunner.then;

/**
 * Data pack recipes (Phase 3): two global packs written in pre-init, as recipes are read once at startup.
 * A 1.20.1 pack (format 15) replaces 1.12.2's wooden door by shape, adds a shapeless recipe with a 1.20 id,
 * removes the bookshelf through a false loader condition and smelts netherrack into a diamond; a 1.21.4 pack
 * (format 61) uses string ingredients and an {@code id} result. Group {@code datapacks}.
 */
public final class RecipePackTests {

    private RecipePackTests() {
    }

    private static File old() {
        return new File(PackRepository.globalFolder(), "bcst_dp_recipes");
    }

    private static File modern() {
        return new File(PackRepository.globalFolder(), "bcst_dp_recipes2");
    }

    private static void write(File f, String text) throws IOException {
        f.getParentFile().mkdirs();
        Files.write(f.toPath(), text.getBytes(StandardCharsets.UTF_8));
    }

    public static void preInit() {
        try {
            File a = old();
            write(new File(a, "pack.mcmeta"), "{\"pack\":{\"pack_format\":15,\"description\":\"recipes\"}}");
            write(new File(a, "data/minecraft/recipes/oak_door.json"), "{\"type\":\"minecraft:crafting_shaped\",\"pattern\":[\"##\",\"##\",\"##\"],"
                    + "\"key\":{\"#\":{\"item\":\"minecraft:oak_planks\"}},\"result\":{\"item\":\"minecraft:oak_door\",\"count\":1}}");
            write(new File(a, "data/bcst/recipes/grass_diamond.json"), "{\"type\":\"minecraft:crafting_shapeless\","
                    + "\"ingredients\":[{\"tag\":\"minecraft:planks\"},{\"item\":\"minecraft:grass\"}],\"result\":{\"item\":\"minecraft:diamond\"}}");
            write(new File(a, "data/minecraft/recipes/bookshelf.json"), "{\"type\":\"minecraft:crafting_shaped\","
                    + "\"forge:conditions\":[{\"type\":\"forge:false\"}],\"pattern\":[\"#\"],\"key\":{\"#\":{\"item\":\"minecraft:dirt\"}},"
                    + "\"result\":{\"item\":\"minecraft:bookshelf\"}}");
            write(new File(a, "data/bcst/recipes/netherrack_diamond.json"), "{\"type\":\"minecraft:smelting\","
                    + "\"ingredient\":{\"item\":\"minecraft:netherrack\"},\"result\":\"minecraft:diamond\",\"experience\":2.0,\"cookingtime\":200}");
            write(new File(a, "data/bcst/recipes/beef_smoke.json"), "{\"type\":\"minecraft:smoking\","
                    + "\"ingredient\":{\"item\":\"minecraft:beef\"},\"result\":\"minecraft:diamond\",\"experience\":0.35,\"cookingtime\":100}");
            // Tags to the Ore Dictionary (post-init): c: and forge: names, a 1.20 id read as 1.20 names it.
            write(new File(a, "data/c/tags/items/ingots/bcst_metal.json"), "{\"values\":[\"minecraft:clay_ball\"]}");
            write(new File(a, "data/forge/tags/items/gems/bcst_gem.json"), "{\"values\":[\"minecraft:flint\",\"minecraft:white_wool\"]}");
            write(new File(a, "data/bcst/recipes/stone_cut.json"), "{\"type\":\"minecraft:stonecutting\","
                    + "\"ingredient\":{\"item\":\"minecraft:stone\"},\"result\":\"minecraft:stone_bricks\",\"count\":3}");
            File b = modern();
            write(new File(b, "pack.mcmeta"), "{\"pack\":{\"pack_format\":61,\"description\":\"recipes 1.21.4\"}}");
            write(new File(b, "data/bcst/recipe/log_emerald.json"), "{\"type\":\"minecraft:crafting_shaped\",\"pattern\":[\"L\",\"S\"],"
                    + "\"key\":{\"L\":\"#minecraft:logs\",\"S\":\"minecraft:stick\"},\"result\":{\"id\":\"minecraft:emerald\",\"count\":2}}");
            write(new File(b, "data/bcst/recipe/gold_smith.json"), "{\"type\":\"minecraft:smithing_transform\",\"template\":\"minecraft:paper\","
                    + "\"base\":\"minecraft:golden_sword\",\"addition\":\"minecraft:emerald\",\"result\":{\"id\":\"minecraft:diamond_sword\"}}");
            // Core may have looked at the packs already in its own pre-init; a real pack is there before startup.
            com.exiledradio.backportcore.structure.DataPacks.scanDropIns();
        } catch (IOException e) {
            throw new RuntimeException(e);
        }
    }

    private static boolean has(String ore, ItemStack want) {
        for (ItemStack s : net.minecraftforge.oredict.OreDictionary.getOres(ore, false)) {
            if (net.minecraftforge.oredict.OreDictionary.itemMatches(s, want, false)) {
                return true;
            }
        }
        return false;
    }

    private static String name(IRecipe r) {
        return r == null ? "none" : String.valueOf(r.getRegistryName());
    }

    private static IRecipe first(java.util.List<IRecipe> recipes, InventoryCrafting inv, net.minecraft.world.World world) {
        for (IRecipe r : recipes) {
            if (r.matches(inv, world)) {
                return r;
            }
        }
        return null;
    }

    /** @return a 3x3 grid filled with each ingredient's first item, or null when an ingredient has none */
    private static InventoryCrafting gridOf(IRecipe recipe) {
        InventoryCrafting inv = new InventoryCrafting(new Container() {
            @Override
            public boolean canInteractWith(EntityPlayer player) {
                return false;
            }
        }, 3, 3);
        java.util.List<net.minecraft.item.crafting.Ingredient> in = recipe.getIngredients();
        if (in.isEmpty() || in.size() > 9) {
            return null;
        }
        int width = recipe instanceof net.minecraftforge.common.crafting.IShapedRecipe ? ((net.minecraftforge.common.crafting.IShapedRecipe) recipe).getRecipeWidth() : 3;
        for (int i = 0; i < in.size(); i++) {
            ItemStack[] options = in.get(i).getMatchingStacks();
            if (in.get(i) == net.minecraft.item.crafting.Ingredient.EMPTY || options.length == 0) {
                continue;
            }
            ItemStack s = options[0].copy();
            if (s.getMetadata() == net.minecraftforge.oredict.OreDictionary.WILDCARD_VALUE) {
                s.setItemDamage(0);
            }
            s.setCount(1);
            inv.setInventorySlotContents((i / width) * 3 + i % width, s);
        }
        return inv;
    }

    private static ItemStack craft(net.minecraft.world.World world, int w, int h, ItemStack... grid) {
        InventoryCrafting inv = new InventoryCrafting(new Container() {
            @Override
            public boolean canInteractWith(EntityPlayer player) {
                return false;
            }
        }, w, h);
        for (int i = 0; i < grid.length; i++) {
            inv.setInventorySlotContents(i, grid[i]);
        }
        return CraftingManager.findMatchingResult(inv, world);
    }

    public static void schedule() {
        then(1, "recipes: today's recipe order (P144)", world -> {
            check("recipes: P144 applied", "applied".equals(com.exiledradio.backportcore.asm.Asm.state("P144")), com.exiledradio.backportcore.asm.Asm.state("P144"));
            boolean was = com.exiledradio.backportcore.CoreConfig.recipes.modernRecipeOrder;
            java.util.List<IRecipe> registry = new java.util.ArrayList<IRecipe>();
            for (IRecipe r : CraftingManager.REGISTRY) {
                registry.add(r);
            }
            java.util.List<IRecipe> modern = com.exiledradio.backportcore.recipe.RecipeOrder.sort(registry);
            int grids = 0;
            int differ = 0;
            int wrong = 0;
            String firstWrong = "";
            try {
                for (IRecipe source : registry) {
                    if (source.isDynamic() || grids >= 400) {
                        continue;
                    }
                    InventoryCrafting inv = gridOf(source);
                    if (inv == null) {
                        continue;
                    }
                    grids++;
                    IRecipe oldPick = first(registry, inv, world);
                    IRecipe newPick = first(modern, inv, world);
                    if (oldPick != newPick) {
                        differ++;
                    }
                    com.exiledradio.backportcore.CoreConfig.recipes.modernRecipeOrder = false;
                    IRecipe off = CraftingManager.findMatchingRecipe(inv, world);
                    com.exiledradio.backportcore.CoreConfig.recipes.modernRecipeOrder = true;
                    IRecipe on = CraftingManager.findMatchingRecipe(inv, world);
                    if (off != oldPick || on != newPick) {
                        if (wrong++ == 0) {
                            firstWrong = source.getRegistryName() + " off=" + name(off) + "/" + name(oldPick) + " on=" + name(on) + "/" + name(newPick);
                        }
                    }
                }
            } finally {
                com.exiledradio.backportcore.CoreConfig.recipes.modernRecipeOrder = was;
                com.exiledradio.backportcore.recipe.RecipeOrder.reset();
            }
            boolean sorted = true;
            for (int i = 1; i < modern.size(); i++) {
                ResourceLocation a = modern.get(i - 1).getRegistryName();
                ResourceLocation b = modern.get(i).getRegistryName();
                if (a != null && b != null && com.exiledradio.backportcore.recipe.RecipeOrder.MODERN.compare(a, b) > 0) {
                    sorted = false;
                }
            }
            check("recipes: ids sort path first, then namespace", sorted && com.exiledradio.backportcore.recipe.RecipeOrder.MODERN.compare(
                    new ResourceLocation("zzz", "apple"), new ResourceLocation("aaa", "banana")) < 0, "");
            check("recipes: the setting picks 1.12.2's or today's first match", grids > 50 && wrong == 0,
                    grids + " grids, " + differ + " picked differently, " + wrong + " wrong " + firstWrong);
        });
        then(1, "datapacks: tags to the Ore Dictionary", world -> {
            check("recipes: a pack's #c:ingots/<x> gives ingot<X>", has("ingotBcstMetal", new ItemStack(Items.CLAY_BALL)), net.minecraftforge.oredict.OreDictionary.getOres("ingotBcstMetal"));
            check("recipes: a pack's #forge:gems/<x>, 1.20's white_wool is wool 0", has("gemBcstGem", new ItemStack(Items.FLINT))
                    && has("gemBcstGem", new ItemStack(Blocks.WOOL, 1, 0)) && !has("gemBcstGem", new ItemStack(Blocks.WOOL, 1, 14)),
                    net.minecraftforge.oredict.OreDictionary.getOres("gemBcstGem"));
            check("recipes: a mod jar's #forge: tag is not an ore name", net.minecraftforge.oredict.OreDictionary.getOres("seedBcstJar", false).isEmpty(),
                    com.exiledradio.backportcore.tag.PackTagOres.ADDED);
        });
        then(1, "datapacks: recipes", world -> {
            ItemStack plank = new ItemStack(Blocks.PLANKS, 1, 0);
            ItemStack door = craft(world, 2, 3, plank, plank, plank, plank, plank, plank);
            check("recipes: a 1.20 pack's oak_door replaces 1.12.2's wooden_door by shape", door.getItem() == Items.OAK_DOOR && door.getCount() == 1
                    && ForgeRegistries.RECIPES.getValue(new ResourceLocation("minecraft", "wooden_door")) instanceof PackRecipes.Retired, door);
            // the replaced id stays, as a recipe that makes nothing: recipe-unlock advancements still name it
            boolean unlock = false;
            for (net.minecraft.advancements.Advancement adv : net.minecraftforge.fml.common.FMLCommonHandler.instance().getMinecraftServerInstance()
                    .getAdvancementManager().getAdvancements()) {
                unlock |= adv.getId().getPath().startsWith("recipes/") && adv.getId().getPath().endsWith("/wooden_door");
            }
            check("recipes: a replaced recipe's id stays for the advancements that name it", unlock, "");
            ItemStack diamond = craft(world, 2, 1, new ItemStack(Blocks.PLANKS, 1, 2), new ItemStack(Blocks.TALLGRASS, 1, 1));
            check("recipes: shapeless with a tag and a 1.20 id (grass is short grass)", diamond.getItem() == Items.DIAMOND, diamond);
            IRecipe shelf = ForgeRegistries.RECIPES.getValue(new ResourceLocation("minecraft", "bookshelf"));
            check("recipes: forge:false removes the bookshelf", shelf == null || shelf instanceof PackRecipes.Retired && shelf.getRecipeOutput().isEmpty(), shelf);
            // Netherrack, not sand: the smelting book's test (same run) wants sand's glass.
            ItemStack smelt = FurnaceRecipes.instance().getSmeltingResult(new ItemStack(Blocks.NETHERRACK));
            check("recipes: smelting replaces netherrack's nether brick", smelt.getItem() == Items.DIAMOND, smelt);
            ItemStack emerald = craft(world, 1, 2, new ItemStack(Blocks.LOG, 1, 1), new ItemStack(Items.STICK));
            check("recipes: a 1.21.4 pack's string ingredients and id result", emerald.getItem() == Items.EMERALD && emerald.getCount() == 2, emerald);
            java.util.List<com.exiledradio.backportcore.tweak.TweakRecipe> smoke = com.exiledradio.backportcore.tweak.RecipeTweaks.SMOKER_RECIPES.added();
            check("recipes: smoking goes into the smoker's pack layer, replacing beef's own", smoke.stream().anyMatch(r -> r.output.getItem() == Items.DIAMOND
                    && r.takes(new ItemStack(Items.BEEF))) && !com.exiledradio.backportcore.tweak.RecipeTweaks.SMOKER_RECIPES.keeps(
                    com.exiledradio.backportcore.tweak.TweakRecipe.of(new ItemStack(Items.BEEF), new ItemStack(Items.COOKED_BEEF))), smoke.size());
            java.util.List<com.exiledradio.backportcore.tweak.TweakRecipe> cut = com.exiledradio.backportcore.tweak.RecipeTweaks.STONECUTTER_RECIPES.added();
            check("recipes: stonecutting with a 1.20 count", cut.stream().anyMatch(r -> r.output.getItem() == Item.getItemFromBlock(Blocks.STONEBRICK)
                    && r.output.getCount() == 3 && r.takes(new ItemStack(Blocks.STONE))), cut.size());
            com.exiledradio.backportcore.smithing.SmithingTemplates.Result smith = com.exiledradio.backportcore.smithing.SmithingTemplates.find(
                    new ItemStack(Items.PAPER), new ItemStack(Items.GOLDEN_SWORD), new ItemStack(Items.EMERALD));
            check("recipes: smithing_transform into Core's smithing templates", smith != null, smith);
            java.util.List<String> all = com.exiledradio.backportcore.smithing.SmithingUpgrades.probe(new String[0]);
            String line = "minecraft:paper + minecraft:golden_sword + minecraft:emerald -> minecraft:diamond_sword [datapack]";
            check("recipes: /backporttweaks smithing lists it", all.contains(line)
                    && com.exiledradio.backportcore.smithing.SmithingUpgrades.probe(new String[] {"minecraft:golden_sword"}).contains(line)
                    && !com.exiledradio.backportcore.smithing.SmithingUpgrades.probe(new String[] {"minecraft:iron_sword"}).contains(line), all);
            check("recipes: a pack's recipe unlocks in the recipe book", com.exiledradio.backportcore.recipe.RecipeUnlocks.triggersOf(
                    new ResourceLocation("bcst", "grass_diamond")) != null, com.exiledradio.backportcore.recipe.RecipeUnlocks.triggersOf(new ResourceLocation("minecraft", "oak_door")));
            check("recipes: counts", PackRecipes.added() >= 2 && PackRecipes.replaced() >= 1 && PackRecipes.removed() >= 1 && PackRecipes.smelting() >= 1,
                    PackRecipes.added() + " added, " + PackRecipes.replaced() + " replaced, " + PackRecipes.removed() + " removed, " + PackRecipes.smelting()
                    + " smelting, skipped " + PackRecipes.SKIPPED);
            jei();
            deleteTree(old());
            deleteTree(modern());
        });
    }

    /**
     * JEI/HEI 4.16's crafting list, headless: every recipe made of Core's pack ingredients (packs and supplied blocks)
     * passes JEI's own CraftingRecipeChecker rules, so JEI shows it. JEI hands a recipe to a handler by class or
     * superclass (ShapedOreRecipe, ShapelessOreRecipe); it drops one with no output, with an empty ore ingredient,
     * with a non-simple ingredient that lists no stacks, or with no or more than nine inputs. Smelting it reads from
     * the furnace list as is.
     */
    private static void jei() {
        int seen = 0;
        java.util.List<String> hidden = new java.util.ArrayList<String>();
        for (IRecipe r : CraftingManager.REGISTRY) {
            boolean ours = false;
            for (net.minecraft.item.crafting.Ingredient in : r.getIngredients()) {
                ours |= in.getClass().getName().startsWith("com.exiledradio.backportcore.recipe.PackRecipes");
            }
            if (!ours) {
                continue;
            }
            seen++;
            String why = null;
            if (!(r instanceof net.minecraftforge.oredict.ShapedOreRecipe) && !(r instanceof net.minecraftforge.oredict.ShapelessOreRecipe)) {
                why = "no JEI handler for " + r.getClass().getName();
            } else if (r.getRecipeOutput().isEmpty()) {
                why = "no output";
            } else {
                int inputs = 0;
                for (net.minecraft.item.crafting.Ingredient in : r.getIngredients()) {
                    if (in == net.minecraft.item.crafting.Ingredient.EMPTY) {
                        inputs++;
                        continue;
                    }
                    if (in.getMatchingStacks().length == 0 && (!in.isSimple() || in instanceof net.minecraftforge.oredict.OreIngredient)) {
                        why = "an ingredient lists no stacks";
                        break;
                    }
                    inputs++;
                }
                if (why == null && (inputs == 0 || inputs > 9)) {
                    why = inputs + " inputs";
                }
            }
            if (why != null) {
                hidden.add(r.getRegistryName() + ": " + why);
            }
        }
        check("recipes: JEI's crafting list takes every pack and supplied recipe", seen > 0 && hidden.isEmpty(), seen + " seen, hidden " + hidden);
        ResourceLocation id = new ResourceLocation("bcst", "grass_diamond");
        check("recipes: the 1.20 pack's shapeless recipe is one of them", CraftingManager.REGISTRY.containsKey(id)
                && !hidden.toString().contains(id.toString()));
    }

    private static void deleteTree(File f) {
        File[] kids = f.listFiles();
        if (kids != null) {
            for (File k : kids) {
                deleteTree(k);
            }
        }
        f.delete();
    }
}
