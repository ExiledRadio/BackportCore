package com.exiledradio.backportcore.selftest.block;

import com.exiledradio.backportcore.ownership.BlockOwnership;
import com.exiledradio.backportcore.ownership.CopyRemapping;
import com.exiledradio.backportcore.selftest.structure.JigsawBlockTests;
import com.exiledradio.backportcore.shared.BlockSeaPickle;
import com.exiledradio.backportcore.shared.SharedBlocks;
import com.exiledradio.backportcore.shared.Wood;
import com.exiledradio.backportcore.structure.ModernPalette;
import com.exiledradio.backportcore.supply.SuppliedBlocks;
import com.exiledradio.backportcore.supply.SuppliedTable;

import net.minecraft.block.Block;
import net.minecraft.block.BlockLog;
import net.minecraft.block.BlockNewLog;
import net.minecraft.block.BlockOldLog;
import net.minecraft.block.BlockPlanks;
import net.minecraft.block.state.IBlockState;
import net.minecraft.init.Blocks;
import net.minecraft.init.Items;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.item.crafting.FurnaceRecipes;
import net.minecraft.item.crafting.IRecipe;
import net.minecraft.item.crafting.Ingredient;
import net.minecraft.item.crafting.ShapedRecipes;
import net.minecraft.util.EnumFacing;
import net.minecraft.util.EnumHand;
import net.minecraft.util.ResourceLocation;
import net.minecraft.util.math.BlockPos;
import net.minecraft.world.WorldServer;
import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.event.entity.player.PlayerInteractEvent;
import net.minecraftforge.fml.common.registry.ForgeRegistries;
import net.minecraftforge.oredict.OreDictionary;

import static com.exiledradio.backportcore.selftest.SelfTestRunner.check;
import static com.exiledradio.backportcore.selftest.SelfTestRunner.then;

/**
 * Blocks more than one backport needs, owned by Core since 1.5.1 ({@code shared/SharedBlocks}, docs/SHARED_BLOCKS.md):
 * one registration each under {@code backportcore:}, Core the owner in the table, every older family name a rename
 * onto Core's, the same metadata as Core's decorative copies of the same names, and the behavior V&amp;P and Update
 * Aquatic gave them. Worlds saved by V&amp;P 2.8.0 and Update Aquatic 1.3.0 are checked by the upgrade rig
 * (docs/SHARED_BLOCKS.md, "Tests").
 */
public final class SharedBlocksTests {

    private static final String[] FAMILY = {"villagerbackport", "updateaquaticbackport", "trailsandtalesbackport", "buzzybeesbackport"};

    private SharedBlocksTests() {
    }

    public static void schedule() {
        then(1, "shared blocks", SharedBlocksTests::registry);
        then(1, "shared blocks: stripping", SharedBlocksTests::stripping);
    }

    private static void registry(WorldServer world) {
        int registered = 0;
        int owned = 0;
        int remaps = 0;
        int itemRemaps = 0;
        int layoutRows = 0;
        int layoutStates = 0;
        int layoutBad = 0;
        for (String path : SharedBlocks.names()) {
            ResourceLocation id = new ResourceLocation("backportcore", path);
            Block block = ForgeRegistries.BLOCKS.getValue(id);
            Item item = ForgeRegistries.ITEMS.getValue(id);
            if (block != null && id.equals(block.getRegistryName()) && item != null && Item.getItemFromBlock(block) == item) {
                registered++;
            } else {
                check("shared blocks: " + path + " registered with its item", false, block);
                continue;
            }
            if ("backportcore".equals(BlockOwnership.owner(path)) && BlockOwnership.block(path) == block
                    && !BlockOwnership.shouldRegister("trailsandtalesbackport", path)) {
                owned++;
            } else {
                check("shared blocks: Core owns " + path, false, BlockOwnership.owner(path));
            }
            for (String mod : FAMILY) {
                ResourceLocation old = new ResourceLocation(mod, path);
                if (CopyRemapping.target(ForgeRegistries.BLOCKS, old, "backportcore") == block) {
                    remaps++;
                } else {
                    check("shared blocks: " + old + " is renamed to Core's", false);
                }
                if (CopyRemapping.target(ForgeRegistries.ITEMS, old, "backportcore") == item) {
                    itemRemaps++;
                } else {
                    check("shared blocks: item " + old + " is renamed to Core's", false);
                }
            }
            SuppliedTable.Row row = SuppliedTable.rows().get(path);
            if (row != null) {
                layoutRows++;
                int[] r = SuppliedBlocks.checkLayout(row, block);
                layoutStates += r[0];
                layoutBad += r[1];
                check("shared blocks: no supplied copy of " + path + " beside the real one", SuppliedBlocks.block(path) == null);
            }
        }
        int n = SharedBlocks.names().size();
        check("shared blocks: all 30 registered under backportcore, each with its item", n == 30 && registered == n, registered + "/" + n);
        check("shared blocks: Core owns them all; Trails & Tales copies none", owned == n, owned);
        check("shared blocks: every V&P, Update Aquatic, Trails & Tales and Buzzy Bees block name becomes Core's", remaps == FAMILY.length * n, remaps);
        check("shared blocks: and every item name", itemRemaps == FAMILY.length * n, itemRemaps);

        // The campfire: one tile entity, older ids loading as Core's and saving under Core's id.
        ResourceLocation te = net.minecraft.tileentity.TileEntity.getKey(com.exiledradio.backportcore.shared.campfire.TileEntityCampfire.class);
        ResourceLocation vp = net.minecraft.tileentity.TileEntity.getKey(com.exiledradio.backportcore.shared.campfire.CampfireContent.LegacyVillagerBackport.class);
        ResourceLocation bb = net.minecraft.tileentity.TileEntity.getKey(com.exiledradio.backportcore.shared.campfire.CampfireContent.LegacyBuzzyBees.class);
        check("shared blocks: campfire tile entity, and both older ids registered to load as it",
                new ResourceLocation("backportcore", "campfire").equals(te) && new ResourceLocation("villagerbackport", "campfire").equals(vp)
                        && new ResourceLocation("buzzybeesbackport", "campfire").equals(bb), te + " " + vp + " " + bb);
        net.minecraft.nbt.NBTTagCompound old = new net.minecraft.nbt.NBTTagCompound();
        old.setString("id", "buzzybeesbackport:campfire");
        old.setInteger("x", 0);
        old.setInteger("y", 0);
        old.setInteger("z", 0);
        net.minecraft.tileentity.TileEntity loaded = net.minecraft.tileentity.TileEntity.create(world, old);
        String savedId = loaded == null ? null : loaded.writeToNBT(new net.minecraft.nbt.NBTTagCompound()).getString("id");
        check("shared blocks: a Buzzy Bees campfire tile entity loads and saves as Core's",
                loaded instanceof com.exiledradio.backportcore.shared.campfire.TileEntityCampfire && "backportcore:campfire".equals(savedId), savedId);
        IRecipe campfire = ForgeRegistries.RECIPES.getValue(new ResourceLocation("backportcore", "campfire"));
        check("shared blocks: campfire recipe", campfire != null && campfire.getRecipeOutput().getItem()
                == Item.getItemFromBlock(com.exiledradio.backportcore.shared.campfire.CampfireContent.campfire));
        check("shared blocks: Core's supplied copies had the same metadata (a world's copies become the real blocks)",
                layoutRows == 28 && layoutStates > 100 && layoutBad == 0, layoutRows + " rows, " + layoutStates + " states, " + layoutBad + " differ");
        check("shared blocks: smithing table stays Village & Pillage's", "villagerbackport".equals(BlockOwnership.owner("smithing_table")));

        // Structures place them by their vanilla names.
        ModernPalette.Resolved log = ModernPalette.resolve("minecraft:stripped_birch_log[axis=z]");
        check("shared blocks: a structure's stripped birch log is Core's, axis kept",
                log.state != null && log.state.getBlock() == SharedBlocks.strippedLog(Wood.BIRCH)
                        && log.state.getValue(BlockLog.LOG_AXIS) == BlockLog.EnumAxis.Z, log.state);
        ModernPalette.Resolved pickle = ModernPalette.resolve("minecraft:sea_pickle[pickles=3,waterlogged=true]");
        check("shared blocks: a structure's sea pickle is Core's, count kept",
                pickle.state != null && pickle.state.getBlock() == SharedBlocks.seaPickle() && pickle.state.getValue(BlockSeaPickle.PICKLES) == 3,
                pickle.state);

        // Recipes, smelting, fuel, ore dictionary.
        IRecipe trapdoor = ForgeRegistries.RECIPES.getValue(new ResourceLocation("backportcore", "shared/spruce_trapdoor"));
        check("shared blocks: spruce trapdoor recipe", trapdoor != null && trapdoor.getRecipeOutput().getItem() == Item.getItemFromBlock(SharedBlocks.trapdoor(Wood.SPRUCE))
                && trapdoor.getRecipeOutput().getCount() == 2);
        IRecipe vanilla = ForgeRegistries.RECIPES.getValue(new ResourceLocation("minecraft", "trapdoor"));
        boolean narrowed = vanilla instanceof ShapedRecipes;
        if (narrowed) {
            for (Ingredient i : ((ShapedRecipes) vanilla).recipeItems) {
                if (i != Ingredient.EMPTY && i.apply(new ItemStack(Blocks.PLANKS, 1, BlockPlanks.EnumType.SPRUCE.getMetadata()))) {
                    narrowed = false;
                }
            }
        }
        check("shared blocks: vanilla's trapdoor takes oak planks only (1.14)", narrowed);
        check("shared blocks: blue ice from nine packed ice",
                ForgeRegistries.RECIPES.getValue(new ResourceLocation("backportcore", "shared/blue_ice")) != null);
        ItemStack charcoal = FurnaceRecipes.instance().getSmeltingResult(new ItemStack(SharedBlocks.strippedWood(Wood.ACACIA)));
        check("shared blocks: stripped wood smelts to charcoal", charcoal.getItem() == Items.COAL && charcoal.getMetadata() == 1, charcoal);
        ItemStack lime = FurnaceRecipes.instance().getSmeltingResult(new ItemStack(SharedBlocks.seaPickle()));
        check("shared blocks: sea pickle smelts to lime dye", lime.getItem() == Items.DYE && lime.getMetadata() == 10, lime);
        check("shared blocks: wooden buttons burn 100 ticks",
                net.minecraftforge.event.ForgeEventFactory.getItemBurnTime(new ItemStack(SharedBlocks.button(Wood.JUNGLE))) == 100);
        boolean logWood = false;
        for (ItemStack s : OreDictionary.getOres("logWood")) {
            logWood |= s.getItem() == Item.getItemFromBlock(SharedBlocks.strippedLog(Wood.DARK_OAK));
        }
        check("shared blocks: stripped logs are logWood", logWood);
        check("shared blocks: axe strip sound", SharedBlocks.axeStrip != null
                && ForgeRegistries.SOUND_EVENTS.getValue(new ResourceLocation("backportcore", "item.axe.strip")) == SharedBlocks.axeStrip);

        // Sea pickle metadata: count in bits 0-1, the stored flag in bit 2 (V&P 2.3.0's layout, Update Aquatic's).
        Block p = SharedBlocks.seaPickle();
        IBlockState four = p.getDefaultState().withProperty(BlockSeaPickle.PICKLES, 4);
        check("shared blocks: sea pickle metadata", p.getMetaFromState(four) == 3 && p.getStateFromMeta(3) == four
                && p.getStateFromMeta(5).getValue(BlockSeaPickle.WATERLOGGED), p.getMetaFromState(four));
    }

    private static void stripping(WorldServer world) {
        BlockPos spawn = world.getSpawnPoint();
        BlockPos pos = new BlockPos(spawn.getX() + 112, 170, spawn.getZ() - 96);
        world.getChunk(pos);
        JigsawBlockTests.Player player = new JigsawBlockTests.Player(world, "[BCSharedAxe]", false);
        player.capabilities.isCreativeMode = false;
        ItemStack axe = new ItemStack(Items.IRON_AXE);
        player.setHeldItem(EnumHand.MAIN_HAND, axe);

        world.setBlockState(pos, Blocks.LOG.getDefaultState().withProperty(BlockOldLog.VARIANT, BlockPlanks.EnumType.BIRCH)
                .withProperty(BlockLog.LOG_AXIS, BlockLog.EnumAxis.X), 3);
        click(player, pos);
        IBlockState s = world.getBlockState(pos);
        check("shared blocks: an axe strips a birch log, keeping its axis",
                s.getBlock() == SharedBlocks.strippedLog(Wood.BIRCH) && s.getValue(BlockLog.LOG_AXIS) == BlockLog.EnumAxis.X, s);
        check("shared blocks: and takes one point of damage", axe.getItemDamage() == 1, axe.getItemDamage());

        world.setBlockState(pos, Blocks.LOG2.getDefaultState().withProperty(BlockNewLog.VARIANT, BlockPlanks.EnumType.DARK_OAK)
                .withProperty(BlockLog.LOG_AXIS, BlockLog.EnumAxis.NONE), 3);
        click(player, pos);
        s = world.getBlockState(pos);
        check("shared blocks: bark becomes stripped wood", s.getBlock() == SharedBlocks.strippedWood(Wood.DARK_OAK), s);
        world.setBlockToAir(pos);
    }

    private static void click(JigsawBlockTests.Player player, BlockPos pos) {
        MinecraftForge.EVENT_BUS.post(new PlayerInteractEvent.RightClickBlock(player, EnumHand.MAIN_HAND, pos, EnumFacing.UP,
                new net.minecraft.util.math.Vec3d(pos)));
    }
}
