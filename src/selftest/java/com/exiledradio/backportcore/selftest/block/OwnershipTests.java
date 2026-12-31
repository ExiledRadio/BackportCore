package com.exiledradio.backportcore.selftest.block;

import com.exiledradio.backportcore.block.ModernWall;
import com.exiledradio.backportcore.block.WallRules;
import com.exiledradio.backportcore.copper.Oxidation;
import com.exiledradio.backportcore.ownership.BlockOwnership;
import com.exiledradio.backportcore.ownership.CopyRemapping;
import com.exiledradio.backportcore.ownership.ItemOwnership;
import com.exiledradio.backportcore.presentation.Presentation;
import com.exiledradio.backportcore.selftest.SelfTestMod;

import net.minecraft.block.Block;
import net.minecraft.block.BlockWall;
import net.minecraft.block.state.IBlockState;
import net.minecraft.init.Blocks;
import net.minecraft.util.ResourceLocation;
import net.minecraft.util.math.BlockPos;
import net.minecraftforge.fml.common.registry.ForgeRegistries;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

import static com.exiledradio.backportcore.selftest.SelfTestRunner.check;
import static com.exiledradio.backportcore.selftest.SelfTestRunner.then;

/**
 * Who owns what more than one mod adds: blocks, items and effects, the switch per name, and copies renamed when their
 * owner is installed. Also two blocks the backports share: oxidizing copper's table and the modern wall.
 */
public final class OwnershipTests {

    static ModernWall wall;
    /** A honey block's shapes (Buzzy Bees': a full outline, collision a pixel in on each side but the bottom). */
    static Block honey;

    private OwnershipTests() {
    }

    public static void blocks(net.minecraftforge.registries.IForgeRegistry<Block> r) {
        wall = new ModernWall(Blocks.STONE.getDefaultState());
        wall.setRegistryName(SelfTestMod.MOD_ID, "test_modern_wall");
        r.register(wall);
        honey = new Block(net.minecraft.block.material.Material.CLAY) {
            @Override
            @SuppressWarnings("deprecation")
            public net.minecraft.util.math.AxisAlignedBB getCollisionBoundingBox(IBlockState state, net.minecraft.world.IBlockAccess world, BlockPos pos) {
                return new net.minecraft.util.math.AxisAlignedBB(1 / 16.0, 0, 1 / 16.0, 15 / 16.0, 15 / 16.0, 15 / 16.0);
            }

            @Override
            @SuppressWarnings("deprecation")
            public boolean isFullCube(IBlockState state) {
                return false;
            }

            @Override
            @SuppressWarnings("deprecation")
            public boolean isOpaqueCube(IBlockState state) {
                return false;
            }
        };
        honey.setRegistryName(SelfTestMod.MOD_ID, "honey_block");
        r.register(honey);
    }

    public static void schedule() {
        then(1, "ownership", world -> {
            check("ownership: tuff is Caves & Cliffs'", "cavesandcliffsbackport".equals(BlockOwnership.owner("tuff")));
            check("ownership: waxed oxidized cut copper slab is Caves & Cliffs'",
                    "cavesandcliffsbackport".equals(BlockOwnership.owner("waxed_oxidized_cut_copper_slab")));
            check("ownership: 40 copper blocks plus ore, raw block, tuff and 8 amethyst blocks", countOwned("cavesandcliffsbackport") == 51,
                    countOwned("cavesandcliffsbackport"));
            check("ownership: Caves & Cliffs is not installed, so others copy tuff", BlockOwnership.shouldRegister("trickytrialsbackport", "tuff"));
            BlockOwnership.declare("cavesandcliffsbackport:switched_off", "tuff");
            check("ownership: the owner's pseudo-owner takes its own block", "cavesandcliffsbackport:switched_off".equals(BlockOwnership.owner("tuff")));
            BlockOwnership.declare("trickytrialsbackport", "copper_ore");
            check("ownership: another mod's claim on an owned block is ignored", "cavesandcliffsbackport".equals(BlockOwnership.owner("copper_ore")));
            // The per-name switch, on a block whose owner is installed: this self-test mod.
            BlockOwnership.declare(SelfTestMod.MOD_ID, "test_switchable");
            check("ownership: an installed owner provides", BlockOwnership.ownerProvides("test_switchable"));
            BlockOwnership.provides(SelfTestMod.MOD_ID, () -> false, "test_switchable");
            check("ownership: the per-name switch turns one block off", !BlockOwnership.ownerProvides("test_switchable"));

            check("items: copper ingot is Caves & Cliffs'", "cavesandcliffsbackport".equals(ItemOwnership.itemOwner("copper_ingot")));
            check("items: honeycomb is Buzzy Bees'", "buzzybeesbackport".equals(ItemOwnership.itemOwner("honeycomb")));
            check("items: the ominous bottle is Tricky Trials'", "trickytrialsbackport".equals(ItemOwnership.itemOwner("ominous_bottle")));
            check("effects: Bad Omen is Village & Pillage's", "villagerbackport".equals(ItemOwnership.effectOwner("bad_omen")));
            check("items: absent owner, so a copier registers its own", ItemOwnership.shouldRegisterItem("trickytrialsbackport", "copper_ingot"));
            check("items: no owner and no copy gives null", ItemOwnership.item("copper_ingot", "trickytrialsbackport") == null);
        });
        then(1, "renaming copies", world -> {
            // A family copier's missing name maps onto the owner's registered entry: stone stands in for an owner's block.
            Block stone = Blocks.STONE;
            check("remap: a family copy maps onto the owner's block",
                    CopyRemapping.target(ForgeRegistries.BLOCKS, new ResourceLocation("trickytrialsbackport", "stone"), "minecraft") == stone);
            check("remap: another mod's block of the same name is left alone",
                    CopyRemapping.target(ForgeRegistries.BLOCKS, new ResourceLocation("somemod", "stone"), "minecraft") == null);
            check("remap: nothing without an owner",
                    CopyRemapping.target(ForgeRegistries.BLOCKS, new ResourceLocation("trickytrialsbackport", "stone"), null) == null);
            check("remap: nothing when the owner has no such entry",
                    CopyRemapping.target(ForgeRegistries.BLOCKS, new ResourceLocation("trickytrialsbackport", "no_such_block"), "minecraft") == null);
            // Through Forge's own bus, as a world loads: another family mod's missing copy, an item minecraft owns.
            ItemOwnership.declareItems("minecraft", "stick");
            net.minecraftforge.event.RegistryEvent.MissingMappings.Mapping<net.minecraft.item.Item> copy =
                    new net.minecraftforge.event.RegistryEvent.MissingMappings.Mapping<net.minecraft.item.Item>(
                            ForgeRegistries.ITEMS, ForgeRegistries.ITEMS, new ResourceLocation("trickytrialsbackport", "stick"), 4000);
            net.minecraftforge.common.MinecraftForge.EVENT_BUS.post(new net.minecraftforge.event.RegistryEvent.MissingMappings<net.minecraft.item.Item>(
                    new ResourceLocation("minecraft", "items"), ForgeRegistries.ITEMS, java.util.Collections.singletonList(copy)));
            check("remap: a missing copy under another mod's id becomes the owner's as a world loads",
                    copy.getTarget() == net.minecraft.init.Items.STICK);
        });
        then(1, "oxidation", world -> {
            // Stand-ins for one shape's four stages and two waxed forms.
            Block a = Blocks.HARDENED_CLAY, b = Blocks.CLAY, c = Blocks.BRICK_BLOCK, d = Blocks.NETHER_BRICK;
            Oxidation.chain(a, b, c, d);
            Oxidation.waxed(a, Blocks.QUARTZ_BLOCK);
            check("oxidation: next", Oxidation.next(a) == b && Oxidation.next(d) == null);
            check("oxidation: previous", Oxidation.previous(c) == b && Oxidation.previous(a) == null);
            check("oxidation: stages", Oxidation.stage(a) == 0 && Oxidation.stage(d) == 3 && Oxidation.stage(Blocks.QUARTZ_BLOCK) == -1);
            check("oxidation: waxed and unwaxed", Oxidation.waxedOf(a) == Blocks.QUARTZ_BLOCK && Oxidation.unwaxed(Blocks.QUARTZ_BLOCK) == a);
            check("oxidation: waxed copper is copper", Oxidation.isCopper(Blocks.QUARTZ_BLOCK) && !Oxidation.isCopper(Blocks.DIRT));
            check("oxidation: first", Oxidation.first(d) == a);
            BlockPos p = new BlockPos(8, 220, 8);
            clear(world, p);
            world.setBlockState(p, b.getDefaultState());
            check("oxidation: alone, an exposed block ages at full chance", Math.abs(Oxidation.ageChance(world, p, 1) - 1.0F) < 1e-6,
                    Oxidation.ageChance(world, p, 1));
            check("oxidation: alone, an unaffected block ages at 0.75", Math.abs(Oxidation.ageChance(world, p, 0) - 0.75F) < 1e-6);
            world.setBlockState(p.east(2), a.getDefaultState());
            check("oxidation: a less oxidized block near stops it", Oxidation.ageChance(world, p, 1) == 0.0F);
            world.setBlockState(p.east(2), b.getDefaultState());
            world.setBlockState(p.west(3), c.getDefaultState());
            // One at its stage, one older: ((1 + 1) / (1 + 1 + 1))^2.
            check("oxidation: (2/3)^2 with one same and one older", Math.abs(Oxidation.ageChance(world, p, 1) - 4.0F / 9.0F) < 1e-6,
                    Oxidation.ageChance(world, p, 1));
            world.setBlockState(p.west(3).up(2), a.getDefaultState());
            check("oxidation: beyond a Manhattan distance of 4 nothing counts",
                    Math.abs(Oxidation.ageChance(world, p, 1) - 4.0F / 9.0F) < 1e-6);
            IBlockState stairs = Blocks.STONE_STAIRS.getDefaultState().withProperty(net.minecraft.block.BlockStairs.FACING, net.minecraft.util.EnumFacing.EAST);
            check("oxidation: states carry across by property",
                    Oxidation.copy(stairs, Blocks.OAK_STAIRS).getValue(net.minecraft.block.BlockStairs.FACING) == net.minecraft.util.EnumFacing.EAST);
            clear(world, p);
        });
        then(1, "modern wall", world -> {
            BlockPos p = new BlockPos(40, 220, 8);
            clear(world, p);
            world.setBlockState(p, wall.getDefaultState());
            check("wall: alone it is a post", wall.getActualState(wall.getDefaultState(), world, p).getValue(ModernWall.UP));
            world.setBlockState(p.north(), wall.getDefaultState());
            world.setBlockState(p.south(), wall.getDefaultState());
            IBlockState run = wall.getActualState(wall.getDefaultState(), world, p);
            check("wall: a straight run drops the post", !run.getValue(ModernWall.UP));
            check("wall: low sides on a run", run.getValue(ModernWall.NORTH) == ModernWall.Side.LOW && run.getValue(ModernWall.SOUTH) == ModernWall.Side.LOW);
            world.setBlockState(p.up(), Blocks.STONE.getDefaultState());
            IBlockState tall = wall.getActualState(wall.getDefaultState(), world, p);
            check("wall: a solid block above makes the sides tall", tall.getValue(ModernWall.NORTH) == ModernWall.Side.TALL);
            world.setBlockState(p.east(), Blocks.COBBLESTONE_WALL.getDefaultState());
            check("wall: joins 1.12.2's walls", wall.getActualState(wall.getDefaultState(), world, p).getValue(ModernWall.EAST) != ModernWall.Side.NONE);
            check("wall: metadata is always 0", wall.getMetaFromState(tall) == 0);
            world.setBlockState(p.east(), Blocks.AIR.getDefaultState());
            WallRules.setForTests(true);
            for (IBlockState kind : new IBlockState[] {wall.getDefaultState(), Blocks.COBBLESTONE_WALL.getDefaultState()}) {
                for (int y = 0; y < 2; y++) {
                    for (int z = -1; z <= 1; z++) {
                        world.setBlockState(p.add(0, y, z), kind);
                    }
                }
                String name = "walls: two rows of " + kind.getBlock().getRegistryName();
                IBlockState low = kind.getActualState(world, p);
                boolean modern = kind.getBlock() == wall;
                check(name + ": the post under a straight run is gone", !low.getValue(modern ? ModernWall.UP : BlockWall.UP), low);
                check(name + ": the lower outline reaches the upper row", kind.getBoundingBox(world, p).maxY == 1.0D);
                check(name + ": the upper row stays low", kind.getBoundingBox(world, p.up()).maxY == 14 / 16.0D);
                if (!modern) {
                    check(name + ": both lower sides are tall", WallRules.tall(low, world, p) == 5, WallRules.tall(low, world, p));
                    world.setBlockState(p.up(), Blocks.TORCH.getDefaultState());
                    check(name + ": a torch keeps the post and low sides", kind.getActualState(world, p).getValue(BlockWall.UP)
                            && WallRules.tall(kind.getActualState(world, p), world, p) == 0);
                    world.setBlockState(p.up(), Blocks.WOODEN_PRESSURE_PLATE.getDefaultState());
                    check(name + ": a pressure plate keeps the post", kind.getActualState(world, p).getValue(BlockWall.UP));
                    world.setBlockState(p.up(), kind);
                    WallRules.setForTests(false);
                    check(name + ": below 1.16 it is 1.12.2's wall", kind.getActualState(world, p).getValue(BlockWall.UP)
                            && kind.getBoundingBox(world, p).maxY == 14 / 16.0D);
                }
            }
            WallRules.setForTests(null);
            for (int z = -1; z <= 1; z++) {
                world.setBlockState(p.add(0, 1, z), Blocks.AIR.getDefaultState());
                world.setBlockState(p.add(0, 0, z), wall.getDefaultState());
            }
            // 26.4-pre-2's #wall_side_shape_override: under honey a wall reads its outline from 26.4, its collision before.
            world.setBlockState(p.east(), Blocks.AIR.getDefaultState());
            world.setBlockState(p.up(), honey.getDefaultState());
            check("wall: honey is 26.4's side shape override; stone is not",
                    ModernWall.sideShapeOverride(honey.getDefaultState()) && !ModernWall.sideShapeOverride(Blocks.STONE.getDefaultState()));
            IBlockState old = wall.actualState(wall.getDefaultState(), world, p, false);
            check("wall: before 26.4 a run under honey is low and keeps its post (honey's collision is a pixel in)",
                    old.getValue(ModernWall.NORTH) == ModernWall.Side.LOW && old.getValue(ModernWall.SOUTH) == ModernWall.Side.LOW
                            && old.getValue(ModernWall.UP), old);
            IBlockState now = wall.actualState(wall.getDefaultState(), world, p, true);
            check("wall: from 26.4 a run under honey is tall with no post (its outline)",
                    now.getValue(ModernWall.NORTH) == ModernWall.Side.TALL && now.getValue(ModernWall.SOUTH) == ModernWall.Side.TALL
                            && !now.getValue(ModernWall.UP), now);
            world.setBlockState(p.north(), Blocks.AIR.getDefaultState());
            IBlockState end = wall.actualState(wall.getDefaultState(), world, p, true);
            check("wall: from 26.4 a wall end under honey is tall with its post",
                    end.getValue(ModernWall.SOUTH) == ModernWall.Side.TALL && end.getValue(ModernWall.UP), end);
            check("wall: the honey rule follows the installed version (26.4 or later)",
                    ModernWall.sideShapeOutline() == Presentation.installedNewest().isAtLeast("26.4")
                            && wall.getActualState(wall.getDefaultState(), world, p).equals(wall.actualState(wall.getDefaultState(), world, p, ModernWall.sideShapeOutline())));
            clear(world, p);
        });
    }

    private static int countOwned(String owner) {
        int n = 0;
        for (String o : BlockOwnership.table().values()) {
            n += o.startsWith(owner) ? 1 : 0;
        }
        return n;
    }

    private static void clear(net.minecraft.world.WorldServer world, BlockPos center) {
        for (BlockPos q : BlockPos.getAllInBox(center.add(-5, -5, -5), center.add(5, 5, 5))) {
            world.setBlockToAir(q);
        }
    }
}
