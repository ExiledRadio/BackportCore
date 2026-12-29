package com.exiledradio.backportcore.selftest.block;

import com.exiledradio.backportcore.selftest.SelfTestMod;
import com.exiledradio.backportcore.selftest.SelfTestRunner;
import com.exiledradio.backportcore.structure.ModernBlockScan;
import com.exiledradio.backportcore.structure.ModernPalette;
import com.exiledradio.backportcore.BackportCore;
import com.exiledradio.backportcore.supply.SuppliedBlocks;
import com.exiledradio.backportcore.supply.SuppliedRecipes;
import com.exiledradio.backportcore.supply.SuppliedShapes;
import com.exiledradio.backportcore.supply.SuppliedTable;

import net.minecraft.block.Block;
import net.minecraft.block.BlockSlab;
import net.minecraft.block.BlockStairs;
import net.minecraft.block.state.IBlockState;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.init.Items;
import net.minecraft.inventory.Container;
import net.minecraft.inventory.InventoryCrafting;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.item.crafting.FurnaceRecipes;
import net.minecraft.item.crafting.IRecipe;
import net.minecraft.util.EnumFacing;
import net.minecraft.util.ResourceLocation;
import net.minecraft.util.math.BlockPos;
import net.minecraft.world.WorldServer;
import net.minecraftforge.fml.common.Loader;
import net.minecraftforge.fml.common.registry.ForgeRegistries;

import java.io.File;
import java.io.PrintWriter;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Random;

import static com.exiledradio.backportcore.selftest.SelfTestRunner.check;

/**
 * Core 1.5.0's supplied blocks (supply/): the table, registration from {@code supplied_blocks.txt}, structures'
 * palette step, numbers and drops, and the two-way rename. With an owner installed ({@code -PwithMods} Caves &amp;
 * Cliffs) its rows are left to it and resolve to its blocks. The world round trip (a world saved with Core's copies,
 * the owner added, then removed) runs on a real server: docs/PORTING_STRUCTURES.md, "Supplied blocks".
 */
public final class SuppliedTests {

    private SuppliedTests() {
    }

    /**
     * Before the registry events, for {@code -PselftestOnly=supplied}: every row in the list, as a game that once needed
     * them all would have it. The full suite keeps what its own structure files need.
     */
    public static void preInit() {
        if (!System.getProperty("backportcore.selftest.only", "").contains("supplied")) {
            listIronChain();
            return;
        }
        File f = SuppliedBlocks.listFile();
        f.getParentFile().mkdirs();
        try (PrintWriter w = new PrintWriter(f, "UTF-8")) {
            for (String name : SuppliedTable.rows().keySet()) {
                w.println(name);
            }
        } catch (Exception e) {
            throw new RuntimeException(e);
        }
    }

    /** The full suite: iron_chain in the list, so its recipe is checked whatever the structure files use. */
    private static void listIronChain() {
        File f = SuppliedBlocks.listFile();
        try {
            if (f.isFile() && java.nio.file.Files.readAllLines(f.toPath()).contains("iron_chain")) {
                return;
            }
            f.getParentFile().mkdirs();
            try (PrintWriter w = new PrintWriter(new java.io.FileWriter(f, true))) {
                w.println("iron_chain");
            }
        } catch (Exception e) {
            throw new RuntimeException(e);
        }
    }

    public static void schedule() {
        SelfTestRunner.then(1, "supplied: blocks", SuppliedTests::blocks);
    }

    private static void blocks(WorldServer world) throws Exception {
        check("supplied: the table covers today's decorative blocks", SuppliedTable.rows().size() >= 400, SuppliedTable.rows().size());
        int ours = 0;
        int owners = 0;
        for (SuppliedTable.Row row : SuppliedTable.rows().values()) {
            boolean ownerHas = row.owner != null && Loader.isModLoaded(row.owner)
                    && ForgeRegistries.BLOCKS.containsKey(new ResourceLocation(row.owner, row.ownerName));
            Block mine = SuppliedBlocks.block(row.name);
            ModernPalette.Resolved r = ModernPalette.resolveUpToDate("minecraft:" + row.name, java.util.Collections.<String, String>emptyMap());
            if (com.exiledradio.backportcore.shared.SharedBlocks.registers(row.name)) {
                // Core's real block under the same name (shared/SharedBlocks), never a copy beside it.
                owners++;
                check("supplied: " + row.name + " is Core's shared block, not a copy", mine == null && r.state != null
                        && r.state.getBlock().getRegistryName().equals(new ResourceLocation("backportcore", row.name)), r.via);
            } else if (ownerHas) {
                owners++;
                check("supplied: " + row.name + " is left to " + row.owner, mine == null && r.state != null
                        && row.owner.equals(r.state.getBlock().getRegistryName().getNamespace()), r.via);
            } else if (ForgeRegistries.BLOCKS.containsKey(new ResourceLocation(SelfTestMod.MOD_ID, row.name))) {
                // The self-test mod's own stand-in (OwnershipTests' honey_block), a palette source: it wins.
                check("supplied: " + row.name + " is the self-test mod's", r.state != null
                        && SelfTestMod.MOD_ID.equals(r.state.getBlock().getRegistryName().getNamespace()), r.via);
            } else if (!ModernBlockScan.uses().containsKey("minecraft:" + row.name) && !listed(row.name)
                    && !SuppliedBlocks.forWorld().contains(row.name)) {
                check("supplied: " + row.name + " is not registered when nothing uses it", mine == null);
            } else {
                ours++;
                check("supplied: " + row.name + " is Core's", mine != null && r.state != null && r.state.getBlock() == mine
                        && "supplied".equals(r.via), r.via);
                check("supplied: " + row.name + " has an item", "slab".equals(row.shape) || SuppliedBlocks.itemOf(mine) != net.minecraft.init.Items.AIR);
            }
        }
        // Forge takes a blockstate's "inventory" variant over models/item/<name>.json: pots and copper chests had no icon.
        for (String file : org.apache.commons.io.IOUtils.readLines(SuppliedTests.class.getResourceAsStream("/assets/backportcore/supplied/generated.txt"),
                java.nio.charset.StandardCharsets.UTF_8)) {
            if (file.startsWith("blockstates/")) {
                String json = org.apache.commons.io.IOUtils.toString(SuppliedTests.class.getResourceAsStream("/assets/backportcore/" + file),
                        java.nio.charset.StandardCharsets.UTF_8);
                check("supplied: " + file + " leaves the icon to the item model", !json.contains("\"inventory\""));
            }
        }
        check("supplied: some rows are Core's or an owner's", ours + owners > 0, ours + "/" + owners);
        shapes(world);
        // The report lists names the structure files use; the suite's own files may not use deepslate.
        String deepslateOutcome = ModernBlockScan.report().get("minecraft:deepslate");
        check("supplied: the report counts them", deepslateOutcome == null || "supplied".equals(deepslateOutcome)
                || SuppliedBlocks.block("deepslate") == null, deepslateOutcome);

        Block deepslate = SuppliedBlocks.block("deepslate");
        if (deepslate != null) {
            IBlockState x = ModernPalette.resolve("minecraft:deepslate[axis=x]").state;
            check("supplied: deepslate axis=x", x != null && x.getBlock() == deepslate && deepslate.getMetaFromState(x) == 4,
                    x == null ? null : deepslate.getMetaFromState(x));
            check("supplied: deepslate's default state is axis=y, as vanilla's", deepslate.getMetaFromState(deepslate.getDefaultState()) == 0,
                    deepslate.getDefaultState());
            IBlockState bare = ModernPalette.resolve("minecraft:deepslate").state;
            check("supplied: deepslate with no axis stands upright", bare != null && deepslate.getMetaFromState(bare) == 0, bare);
            check("supplied: deepslate's numbers are today's", deepslate.getBlockHardness(deepslate.getDefaultState(), world, BlockPos.ORIGIN) == 3.0F
                    && Math.abs(deepslate.getExplosionResistance(null) - 6.0F) < 0.01F && "pickaxe".equals(deepslate.getHarvestTool(deepslate.getDefaultState())),
                    deepslate.getExplosionResistance(null));
            Block cobbled = SuppliedBlocks.block("cobbled_deepslate");
            check("supplied: deepslate drops cobbled deepslate", deepslate.getItemDropped(deepslate.getDefaultState(), new Random(1), 0)
                    == Item.getItemFromBlock(cobbled));
            check("supplied: Core's deepslate becomes Caves & Cliffs'", new ResourceLocation("cavesandcliffsbackport", "deepslate")
                    .equals(targetOf(new ResourceLocation("backportcore", "deepslate"))));
            check("supplied: Caves & Cliffs' deepslate becomes Core's", new ResourceLocation("backportcore", "deepslate")
                    .equals(targetOf(new ResourceLocation("cavesandcliffsbackport", "deepslate"))));
        }
        Block stairs = SuppliedBlocks.block("deepslate_tile_stairs");
        if (stairs != null) {
            IBlockState s = ModernPalette.resolve("minecraft:deepslate_tile_stairs[facing=east,half=top,shape=straight,waterlogged=false]").state;
            check("supplied: stairs keep facing and half", s != null && s.getBlock() == stairs && s.getValue(BlockStairs.FACING) == EnumFacing.EAST
                    && s.getValue(BlockStairs.HALF) == BlockStairs.EnumHalf.TOP, s);
        }
        Block slab = SuppliedBlocks.block("polished_tuff_slab");
        if (slab != null) {
            IBlockState top = ModernPalette.resolve("minecraft:polished_tuff_slab[type=top]").state;
            IBlockState dbl = ModernPalette.resolve("minecraft:polished_tuff_slab[type=double]").state;
            check("supplied: a top slab", top != null && top.getBlock() == slab && top.getValue(BlockSlab.HALF) == BlockSlab.EnumBlockHalf.TOP
                    && slab.getMetaFromState(top) == 8, top);
            check("supplied: a double slab", dbl != null && dbl.getBlock() == SuppliedBlocks.block("polished_tuff_double_slab"), dbl);
            check("supplied: a double drops two halves", dbl != null && dbl.getBlock().quantityDropped(new Random(1)) == 2
                    && dbl.getBlock().getItemDropped(dbl, new Random(1), 0) == Item.getItemFromBlock(slab));
            check("supplied: the double slab's name follows its owner", new ResourceLocation("trickytrialsbackport", "polished_tuff_double_slab")
                    .equals(targetOf(new ResourceLocation("backportcore", "polished_tuff_double_slab"))));
        }
        Block chain = SuppliedBlocks.block("iron_chain");
        if (chain != null) {
            check("supplied: iron_chain becomes Nether Update's chain", new ResourceLocation("netherupdatebackport", "chain")
                    .equals(targetOf(new ResourceLocation("backportcore", "iron_chain"))));
            check("supplied: a chain is thin", chain instanceof SuppliedShapes.Chain && !chain.getDefaultState().isOpaqueCube());
        }
        recipes();
        check("supplied: other mods' names are left alone", targetOf(new ResourceLocation("somemod", "deepslate")) == null);
        // Placed and read back: Core's copies are real blocks in a world.
        if (deepslate != null) {
            BlockPos at = world.getSpawnPoint().up(40);
            world.setBlockState(at, ModernPalette.resolve("minecraft:deepslate[axis=z]").state, 2);
            check("supplied: placed in the world", world.getBlockState(at).getBlock() == deepslate, world.getBlockState(at));
            world.setBlockToAir(at);
        }
    }

    /** 1.5.1: vanilla's recipes for Core's copies, only for copies Core registered and only with every ingredient. */
    private static void recipes() {
        Map<String, String> added = SuppliedRecipes.added();
        check("supplied: recipes are added", SuppliedBlocks.blocks().isEmpty() || !added.isEmpty(), added.size());
        for (Map.Entry<String, String> e : added.entrySet()) {
            check("supplied: recipe " + e.getKey() + " makes a copy Core registered", SuppliedBlocks.block(e.getValue()) != null, e.getValue());
        }
        int ownerRows = 0;
        for (SuppliedTable.Row row : SuppliedTable.rows().values()) {
            if (row.owner == null || !Loader.isModLoaded(row.owner) || !ForgeRegistries.BLOCKS.containsKey(new ResourceLocation(row.owner, row.ownerName))) {
                continue;
            }
            ownerRows++;
            check("supplied: no recipe for " + row.name + ", which " + row.owner + " has", !added.containsValue(row.name)
                    && makers(new ResourceLocation(BackportCore.MOD_ID, row.name)).isEmpty());
        }
        Block chain = SuppliedBlocks.block("iron_chain");
        boolean netherUpdate = Loader.isModLoaded("netherupdatebackport");
        check("supplied: iron_chain is Core's exactly when Nether Update is absent", (chain != null) != netherUpdate, chain);
        if (chain != null) {
            List<IRecipe> makers = makers(chain.getRegistryName());
            check("supplied: iron_chain has its recipe", makers.size() == 1, makers.size());
            if (makers.size() == 1) {
                IRecipe r = makers.get(0);
                InventoryCrafting grid = new InventoryCrafting(new Container() {
                    @Override
                    public boolean canInteractWith(EntityPlayer player) {
                        return false;
                    }
                }, 3, 3);
                grid.setInventorySlotContents(1, new ItemStack(Items.IRON_NUGGET));
                grid.setInventorySlotContents(4, new ItemStack(Items.IRON_INGOT));
                grid.setInventorySlotContents(7, new ItemStack(Items.IRON_NUGGET));
                ItemStack out = r.matches(grid, null) ? r.getCraftingResult(grid) : ItemStack.EMPTY;
                check("supplied: nugget, ingot, nugget makes one iron chain", out.getCount() == 1 && out.getItem() == SuppliedBlocks.itemOf(chain), out);
                IRecipe found = net.minecraft.item.crafting.CraftingManager.findMatchingRecipe(grid, null);
                check("supplied: the chain grid crafts Core's chain", found == r, found == null ? null : found.getRegistryName());
                grid.setInventorySlotContents(4, new ItemStack(Items.GOLD_INGOT));
                check("supplied: a gold ingot does not", !r.matches(grid, null));
            }
        } else {
            check("supplied: no Core recipe makes a chain while Nether Update has it", !SuppliedRecipes.added().containsValue("iron_chain"));
        }
        Block deepslate = SuppliedBlocks.block("deepslate");
        Block cobbled = SuppliedBlocks.block("cobbled_deepslate");
        if (deepslate != null && cobbled != null) {
            ItemStack smelted = FurnaceRecipes.instance().getSmeltingResult(new ItemStack(SuppliedBlocks.itemOf(cobbled)));
            check("supplied: cobbled deepslate smelts to deepslate", smelted.getItem() == SuppliedBlocks.itemOf(deepslate), smelted);
        }
        check("supplied: recipe counts", true, SuppliedRecipes.addedForTests() + " added, " + SuppliedRecipes.decorativeForTests() + " decorative, "
                + ownerRows + " owner rows, missing " + SuppliedRecipes.missing());
        // One line per supplied recipe, to compare one build's recipes with another's.
        for (String name : added.keySet()) {
            IRecipe r = ForgeRegistries.RECIPES.getValue(new ResourceLocation(BackportCore.MOD_ID, "supplied/" + name));
            StringBuilder b = new StringBuilder("SUPPLIED DUMP ").append(name).append(" | ");
            if (r == null) {
                b.append("smelting");
            } else {
                b.append(stackName(r.getRecipeOutput())).append(" | ").append(r.getClass().getSimpleName()).append(" ")
                        .append(r instanceof net.minecraftforge.common.crafting.IShapedRecipe ? ((net.minecraftforge.common.crafting.IShapedRecipe) r).getRecipeWidth()
                                + "x" + ((net.minecraftforge.common.crafting.IShapedRecipe) r).getRecipeHeight() : "").append(" g=").append(r.getGroup());
                for (net.minecraft.item.crafting.Ingredient in : r.getIngredients()) {
                    java.util.TreeSet<String> names = new java.util.TreeSet<String>();
                    for (ItemStack st : in.getMatchingStacks()) {
                        names.add(stackName(st));
                    }
                    b.append(" | ").append(names);
                }
            }
            BackportCore.LOGGER.info(b.toString());
        }
        for (Map.Entry<ItemStack, ItemStack> f : FurnaceRecipes.instance().getSmeltingList().entrySet()) {
            if (f.getValue().getItem().getRegistryName() != null && BackportCore.MOD_ID.equals(f.getValue().getItem().getRegistryName().getNamespace())) {
                BackportCore.LOGGER.info("SUPPLIED DUMP smelt " + stackName(f.getKey()) + " -> " + stackName(f.getValue()) + " xp="
                        + FurnaceRecipes.instance().getSmeltingExperience(f.getValue()));
            }
        }
    }

    private static String stackName(ItemStack s) {
        return s.isEmpty() ? "empty" : s.getItem().getRegistryName() + "@" + s.getMetadata() + "x" + s.getCount();
    }

    private static List<IRecipe> makers(ResourceLocation item) {
        List<IRecipe> out = new ArrayList<IRecipe>();
        for (IRecipe r : ForgeRegistries.RECIPES.getValuesCollection()) {
            ItemStack o = r.getRecipeOutput();
            if (!o.isEmpty() && item.equals(o.getItem().getRegistryName())) {
                out.add(r);
            }
        }
        return out;
    }

    /** Slice 3's shapes, where Core has them in this game (with -PselftestOnly=supplied, every row). */
    private static void shapes(WorldServer world) {
        Block button = SuppliedBlocks.block("polished_blackstone_button");
        if (button != null) {
            IBlockState floor = ModernPalette.resolve("minecraft:polished_blackstone_button[face=floor,facing=east,powered=false]").state;
            IBlockState wall = ModernPalette.resolve("minecraft:polished_blackstone_button[face=wall,facing=east,powered=false]").state;
            check("supplied: a floor button faces up", floor != null && floor.getBlock() == button && "up".equals(String.valueOf(floor.getProperties().get(net.minecraft.block.BlockDirectional.FACING))), floor);
            check("supplied: a wall button keeps its facing", wall != null && "east".equals(String.valueOf(wall.getProperties().get(net.minecraft.block.BlockDirectional.FACING))), wall);
        }
        Block lantern = SuppliedBlocks.block("soul_lantern");
        if (lantern != null) {
            IBlockState hung = ModernPalette.resolve("minecraft:soul_lantern[hanging=true]").state;
            check("supplied: a hanging lantern is meta 1", hung != null && hung.getBlock() == lantern && lantern.getMetaFromState(hung) == 1, hung);
            check("supplied: a soul lantern gives light", lantern.getDefaultState().getLightValue() == 10, lantern.getDefaultState().getLightValue());
        }
        Block chain = SuppliedBlocks.block("copper_chain");
        if (chain != null) {
            IBlockState z = ModernPalette.resolve("minecraft:copper_chain[axis=z]").state;
            check("supplied: copper chains keep Tricky Trials' layout (z is 2)", z != null && chain.getMetaFromState(z) == 2, z);
        }
        Block leaves = SuppliedBlocks.block("cherry_leaves");
        if (leaves != null) {
            check("supplied: leaves are stored as not decaying", leaves.getMetaFromState(leaves.getDefaultState()) == 4);
            BlockPos far = new BlockPos(world.getSpawnPoint().getX(), 220, world.getSpawnPoint().getZ());
            for (String persistent : new String[] {"true", "false"}) {
                IBlockState s = ModernPalette.resolve("minecraft:cherry_leaves[distance=7,persistent=" + persistent + ",waterlogged=false]").state;
                check("supplied: leaves keep persistent=" + persistent, s != null && leaves.getMetaFromState(s) == ("true".equals(persistent) ? 4 : 0), s);
                world.setBlockState(far, s, 2);
                for (int i = 0; i < 50; i++) {
                    leaves.beginLeavesDecay(s, world, far);
                    leaves.randomTick(world, far, world.getBlockState(far), world.rand);
                }
                check("supplied: and do not decay", world.getBlockState(far) == s, world.getBlockState(far));
                world.setBlockToAir(far);
            }
        }
        Block ore = SuppliedBlocks.block("deepslate_redstone_ore");
        if (ore != null) {
            IBlockState lit = ModernPalette.resolve("minecraft:deepslate_redstone_ore[lit=true]").state;
            check("supplied: redstone ore glows only when lit", lit != null && lit.getLightValue() == 9 && ore.getDefaultState().getLightValue() == 0, lit);
        }
        Block core = SuppliedBlocks.block("heavy_core");
        if (core != null) {
            check("supplied: a heavy core is no full block", !core.getDefaultState().isOpaqueCube() && !core.getDefaultState().isFullCube());
        }
        Block door = SuppliedBlocks.block("crimson_door");
        if (door != null) {
            IBlockState upper = ModernPalette.resolve("minecraft:crimson_door[facing=south,half=upper,hinge=right,open=true]").state;
            check("supplied: a door's upper half", upper != null && upper.getBlock() == door
                    && upper.getValue(net.minecraft.block.BlockDoor.HALF) == net.minecraft.block.BlockDoor.EnumDoorHalf.UPPER, upper);
            check("supplied: a door's item has the door's name", SuppliedBlocks.itemOf(door).getTranslationKey().equals(door.getTranslationKey())
                    && door.getLocalizedName().equals("Crimson Door"), SuppliedBlocks.itemOf(door).getTranslationKey() + ", " + door.getLocalizedName());
            check("supplied: a door has its door item", SuppliedBlocks.itemOf(door) instanceof net.minecraft.item.ItemDoor);
            check("supplied: the top half drops nothing", door.getItemDropped(upper, new Random(1), 0) == net.minecraft.init.Items.AIR);
        }
        Block wall = SuppliedBlocks.block("polished_blackstone_wall");
        if (wall != null) {
            IBlockState tall = ModernPalette.resolve("minecraft:polished_blackstone_wall[north=tall,up=true,east=none,south=low,west=none]").state;
            check("supplied: a wall keeps its sides", tall != null && tall.getBlock() == wall && tall.getValue(com.exiledradio.backportcore.block.ModernWall.NORTH) == com.exiledradio.backportcore.block.ModernWall.Side.TALL, tall);
        }
        Block flower = SuppliedBlocks.block("cornflower");
        if (flower != null) {
            check("supplied: a flower has no collision", flower.getDefaultState().getCollisionBoundingBox(world, BlockPos.ORIGIN) == null);
            check("supplied: a flower's outline is today's", Math.abs(flower.getDefaultState().getBoundingBox(world, BlockPos.ORIGIN).maxY - 10 / 16.0) < 1e-6);
        }
        Block deepslate = SuppliedBlocks.block("deepslate_bricks");
        if (deepslate != null) {
            net.minecraft.block.SoundType sound = deepslate.getSoundType();
            check("supplied: deepslate bricks sound like today's", sound.getBreakSound().getRegistryName().equals(new ResourceLocation("backportcore", "block.deepslate_bricks.break"))
                    && ForgeRegistries.SOUND_EVENTS.containsKey(sound.getBreakSound().getRegistryName()), sound.getBreakSound().getRegistryName());
        }
        Block planks = SuppliedBlocks.block("pale_oak_planks");
        if (planks != null) {
            check("supplied: a type 1.12.2 has stays 1.12.2's", planks.getSoundType() == net.minecraft.block.SoundType.WOOD);
        }
    }

    private static boolean listed(String name) throws Exception {
        File f = SuppliedBlocks.listFile();
        return f.isFile() && java.nio.file.Files.readAllLines(f.toPath()).contains(name);
    }

    private static ResourceLocation targetOf(ResourceLocation missing) throws Exception {
        java.lang.reflect.Method m = SuppliedBlocks.class.getDeclaredMethod("target", ResourceLocation.class);
        m.setAccessible(true);
        return (ResourceLocation) m.invoke(null, missing);
    }
}
