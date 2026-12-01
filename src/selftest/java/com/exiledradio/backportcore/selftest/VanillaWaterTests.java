package com.exiledradio.backportcore.selftest;

import com.exiledradio.backportcore.CoreConfig;
import com.exiledradio.backportcore.asm.Asm;
import com.exiledradio.backportcore.waterlog.Waterlogging;
import com.exiledradio.backportcore.waterlog.fluidlogged.WaterRules;

import git.jbredwards.fluidlogged_api.api.util.FluidState;

import net.minecraft.block.BlockLiquid;
import net.minecraft.block.state.IBlockState;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.init.Blocks;
import net.minecraft.init.Items;
import net.minecraft.item.ItemStack;
import net.minecraft.util.EnumFacing;
import net.minecraft.util.EnumHand;
import net.minecraft.util.math.BlockPos;
import net.minecraft.world.World;
import net.minecraft.world.WorldServer;
import net.minecraftforge.common.util.FakePlayerFactory;
import net.minecraftforge.fluids.FluidRegistry;

import static com.exiledradio.backportcore.selftest.SelfTestRunner.check;
import static com.exiledradio.backportcore.selftest.SelfTestRunner.then;

/**
 * Vanilla's blocks under {@code waterlogging.vanillaRules} (current Java's rules over Fluidlogged API's built-in list):
 * a door or fence gate placed in water is dry and the water around it stays, a bucket cannot waterlog them, a
 * trapdoor still waterlogs, a button is washed away; off, Fluidlogged API's own list decides again.
 */
final class VanillaWaterTests {

    private static BlockPos base;

    private VanillaWaterTests() {
    }

    /** A tub (stone floor, glass walls), open on top, with a 5 by 5 pool of water sources three deep; {@code center} is the pool's bottom middle. */
    private static void pool(World world, BlockPos center) {
        for (int dx = -3; dx <= 3; dx++) {
            for (int dz = -3; dz <= 3; dz++) {
                world.setBlockState(center.add(dx, -1, dz), Blocks.STONE.getDefaultState(), 2);
                boolean wall = Math.abs(dx) == 3 || Math.abs(dz) == 3;
                for (int dy = 0; dy <= 2; dy++) {
                    world.setBlockState(center.add(dx, dy, dz), wall ? Blocks.GLASS.getDefaultState() : Blocks.WATER.getDefaultState(), 2);
                }
                world.setBlockToAir(center.add(dx, 3, dz));
            }
        }
    }

    /** A stone floor with a glass wall one high around it, 5 by 5 inside, in the air; {@code center} sits on the floor. */
    private static void tray(World world, BlockPos center) {
        for (int dx = -3; dx <= 3; dx++) {
            for (int dz = -3; dz <= 3; dz++) {
                world.setBlockState(center.add(dx, -1, dz), Blocks.STONE.getDefaultState(), 2);
                boolean wall = Math.abs(dx) == 3 || Math.abs(dz) == 3;
                world.setBlockState(center.add(dx, 0, dz), wall ? Blocks.GLASS.getDefaultState() : Blocks.AIR.getDefaultState(), 2);
                world.setBlockToAir(center.add(dx, 1, dz));
                world.setBlockToAir(center.add(dx, 2, dz));
            }
        }
    }

    private static EntityPlayer player(World world) {
        EntityPlayer player = FakePlayerFactory.getMinecraft((WorldServer) world);
        player.capabilities.isCreativeMode = true;
        player.setLocationAndAngles(0, 0, 0, 0, 0);
        return player;
    }

    /** Uses the item on the top of the floor under {@code pos}, as a player's right click does. */
    private static void placeOnFloor(World world, BlockPos pos, ItemStack stack) {
        EntityPlayer player = player(world);
        player.setHeldItem(EnumHand.MAIN_HAND, stack);
        stack.onItemUse(player, world, pos.down(), EnumHand.MAIN_HAND, EnumFacing.UP, 0.5F, 1.0F, 0.5F);
        player.setHeldItem(EnumHand.MAIN_HAND, ItemStack.EMPTY);
    }

    /** Empties a water bucket at {@code target} from two blocks south, eyes just above its floor, as a player would. */
    private static void bucketAt(World world, BlockPos target) {
        EntityPlayer player = player(world);
        player.setLocationAndAngles(target.getX() + 0.5, target.getY() + 0.1 - player.getEyeHeight(), target.getZ() + 2.5, 180.0F, 0.0F);
        ItemStack bucket = new ItemStack(Items.WATER_BUCKET);
        player.setHeldItem(EnumHand.MAIN_HAND, bucket);
        bucket.useItemRightClick(world, player, EnumHand.MAIN_HAND);
        player.setHeldItem(EnumHand.MAIN_HAND, ItemStack.EMPTY);
    }

    private static boolean source(World world, BlockPos pos) {
        IBlockState s = world.getBlockState(pos);
        return s.getBlock() == Blocks.WATER && s.getValue(BlockLiquid.LEVEL) == 0;
    }

    /** @return the positions around the door's two halves and above it that are not still water sources */
    private static String drySurroundings(World world, BlockPos pos, int height) {
        StringBuilder bad = new StringBuilder();
        for (int dy = 0; dy < height; dy++) {
            for (EnumFacing f : EnumFacing.HORIZONTALS) {
                BlockPos p = pos.up(dy).offset(f);
                if (!source(world, p)) {
                    bad.append(p).append('=').append(world.getBlockState(p)).append(' ');
                }
            }
        }
        BlockPos above = pos.up(height);
        if (above.getY() <= pos.getY() + 2 && !source(world, above)) {
            bad.append("above=").append(world.getBlockState(above));
        }
        return bad.toString();
    }

    static void schedule() {
        then(1, "vanilla water rules", world -> {
            check("vanilla rules: on by default", CoreConfig.waterlogging.vanillaRules);
            check("P95 applied (water stops at a dry door, as 1.12.2's isBlocked)", "applied".equals(Asm.state("P95")), Asm.state("P95"));
            FluidState water = FluidState.of(FluidRegistry.WATER);
            FluidState lava = FluidState.of(FluidRegistry.LAVA);
            FluidState flowing = FluidState.of(Blocks.FLOWING_WATER.getDefaultState().withProperty(BlockLiquid.LEVEL, 3));
            IBlockState[] dry = {
                    Blocks.OAK_DOOR.getDefaultState(), Blocks.IRON_DOOR.getDefaultState(), Blocks.OAK_FENCE_GATE.getDefaultState(),
                    Blocks.STONE_BUTTON.getDefaultState(), Blocks.WOODEN_PRESSURE_PLATE.getDefaultState(),
                    Blocks.LIGHT_WEIGHTED_PRESSURE_PLATE.getDefaultState(), Blocks.LEVER.getDefaultState(),
                    Blocks.REDSTONE_TORCH.getDefaultState(), Blocks.REDSTONE_WIRE.getDefaultState(), Blocks.UNPOWERED_REPEATER.getDefaultState(),
                    Blocks.SKULL.getDefaultState(), Blocks.FLOWER_POT.getDefaultState(), Blocks.ANVIL.getDefaultState(),
                    Blocks.HOPPER.getDefaultState(), Blocks.END_ROD.getDefaultState(), Blocks.TRIPWIRE_HOOK.getDefaultState(),
            };
            for (IBlockState s : dry) {
                check("vanilla rules: " + s.getBlock().getRegistryName() + " holds no water (current Java)", WaterRules.decide(s, water) == Boolean.FALSE);
            }
            IBlockState[] wet = {
                    Blocks.TRAPDOOR.getDefaultState(), Blocks.OAK_STAIRS.getDefaultState(), Blocks.STONE_SLAB.getDefaultState(),
                    Blocks.OAK_FENCE.getDefaultState(), Blocks.COBBLESTONE_WALL.getDefaultState(), Blocks.GLASS_PANE.getDefaultState(),
                    Blocks.IRON_BARS.getDefaultState(), Blocks.STANDING_SIGN.getDefaultState(), Blocks.CHEST.getDefaultState(),
                    Blocks.LADDER.getDefaultState(), Blocks.RAIL.getDefaultState(), Blocks.LEAVES.getDefaultState(),
            };
            for (IBlockState s : wet) {
                String n = String.valueOf(s.getBlock().getRegistryName());
                check("vanilla rules: " + n + " takes a water source", WaterRules.decide(s, water) == null);
                check("vanilla rules: " + n + " refuses lava", WaterRules.decide(s, lava) == Boolean.FALSE);
                check("vanilla rules: " + n + " refuses flowing water", WaterRules.decide(s, flowing) == Boolean.FALSE);
            }
            check("vanilla rules: a double slab holds no water", WaterRules.decide(Blocks.DOUBLE_STONE_SLAB.getDefaultState(), water) == Boolean.FALSE);
            check("vanilla rules: a block off Fluidlogged API's list is left to it", WaterRules.decide(Blocks.STONE.getDefaultState(), water) == null
                    && WaterRules.decide(Blocks.TORCH.getDefaultState(), water) == null);
            CoreConfig.waterlogging.vanillaRules = false;
            try {
                check("vanilla rules off: a door is left to Fluidlogged API", WaterRules.decide(Blocks.OAK_DOOR.getDefaultState(), water) == null);
                check("vanilla rules off: a stair takes lava again (Fluidlogged API's list)", WaterRules.decide(Blocks.OAK_STAIRS.getDefaultState(), lava) == null);
                check("vanilla rules off: a family block still follows the family rule",
                        WaterRules.decide(TestBlocks.dryStairs.getDefaultState(), water) == Boolean.FALSE);
            } finally {
                CoreConfig.waterlogging.vanillaRules = true;
            }

            BlockPos spawn = world.getSpawnPoint();
            base = new BlockPos(spawn.getX(), 210, spawn.getZ() + 70);
            pool(world, base);
            pool(world, base.add(8, 0, 0));
            pool(world, base.add(16, 0, 0));
            pool(world, base.add(24, 0, 0));
            pool(world, base.add(32, 0, 0));
            tray(world, base.add(0, 0, 8));
            tray(world, base.add(8, 0, 8));
            tray(world, base.add(16, 0, 8));
        });
        then(5, "vanilla water placing", world -> {
            BlockPos door = base;
            placeOnFloor(world, door, new ItemStack(Items.OAK_DOOR));
            check("placed: a door goes into the water", world.getBlockState(door).getBlock() == Blocks.OAK_DOOR
                    && world.getBlockState(door.up()).getBlock() == Blocks.OAK_DOOR, world.getBlockState(door));
            check("placed: the door is dry (both halves)", !Waterlogging.hasWater(world, door) && !Waterlogging.hasWater(world, door.up()));

            BlockPos gate = base.add(8, 0, 0);
            placeOnFloor(world, gate, new ItemStack(Blocks.OAK_FENCE_GATE));
            check("placed: a fence gate goes into the water", world.getBlockState(gate).getBlock() == Blocks.OAK_FENCE_GATE, world.getBlockState(gate));
            check("placed: the fence gate is dry", !Waterlogging.hasWater(world, gate));

            BlockPos trap = base.add(16, 0, 0);
            placeOnFloor(world, trap, new ItemStack(Blocks.TRAPDOOR));
            check("placed: a trapdoor goes into the water", world.getBlockState(trap).getBlock() == Blocks.TRAPDOOR, world.getBlockState(trap));
            check("placed: the trapdoor keeps the water (waterlogged, as in current Java)", Waterlogging.hasWaterSource(world, trap));

            BlockPos button = base.add(24, 0, 0);
            placeOnFloor(world, button, new ItemStack(Blocks.STONE_BUTTON));
            check("placed: a button goes into the water", world.getBlockState(button).getBlock() == Blocks.STONE_BUTTON, world.getBlockState(button));

            BlockPos off = base.add(32, 0, 0);
            CoreConfig.waterlogging.vanillaRules = false;
            try {
                placeOnFloor(world, off, new ItemStack(Items.OAK_DOOR));
                check("setting off: a door placed in water keeps it (Fluidlogged API's list)",
                        world.getBlockState(off).getBlock() == Blocks.OAK_DOOR && Waterlogging.hasWater(world, off), world.getBlockState(off));
            } finally {
                CoreConfig.waterlogging.vanillaRules = true;
            }
            // Back on: the door it waterlogged is told its neighbors changed; the check below sees what it keeps.
            world.notifyNeighborsOfStateChange(off, Blocks.OAK_DOOR, false);
        });
        then(40, "vanilla water after", world -> {
            BlockPos door = base;
            check("after 2 s: the door is still there and dry", world.getBlockState(door).getBlock() == Blocks.OAK_DOOR
                    && !Waterlogging.hasWater(world, door) && !Waterlogging.hasWater(world, door.up()), world.getBlockState(door));
            String around = drySurroundings(world, door, 2);
            check("after 2 s: the water around and above the door is unchanged (all still sources)", around.isEmpty(), around);

            BlockPos gate = base.add(8, 0, 0);
            check("after 2 s: the fence gate is still there and dry", world.getBlockState(gate).getBlock() == Blocks.OAK_FENCE_GATE
                    && !Waterlogging.hasWater(world, gate), world.getBlockState(gate));
            around = drySurroundings(world, gate, 1);
            check("after 2 s: the water around and above the fence gate is unchanged", around.isEmpty(), around);

            BlockPos trap = base.add(16, 0, 0);
            check("after 2 s: the trapdoor is still waterlogged", world.getBlockState(trap).getBlock() == Blocks.TRAPDOOR
                    && Waterlogging.hasWaterSource(world, trap), world.getBlockState(trap));

            BlockPos button = base.add(24, 0, 0);
            check("after 2 s: the water washed the button away (1.12.2 and current Java)", world.getBlockState(button).getBlock() != Blocks.STONE_BUTTON
                    && Waterlogging.hasWater(world, button), world.getBlockState(button));

            BlockPos off = base.add(32, 0, 0);
            check("setting back on: a door already holding water keeps it (nothing in a world is changed)",
                    world.getBlockState(off).getBlock() == Blocks.OAK_DOOR && Waterlogging.hasWater(world, off), world.getBlockState(off));

            // Buckets, in dry trays.
            CoreConfig.waterlogging.vanillaRules = true;
            placeOnFloor(world, base.add(0, 0, 8), new ItemStack(Items.OAK_DOOR));
            placeOnFloor(world, base.add(8, 0, 8), new ItemStack(Blocks.OAK_FENCE_GATE));
            placeOnFloor(world, base.add(16, 0, 8), new ItemStack(Blocks.TRAPDOOR));
        });
        then(2, "vanilla water buckets", world -> {
            BlockPos door = base.add(0, 0, 8);
            BlockPos gate = base.add(8, 0, 8);
            BlockPos trap = base.add(16, 0, 8);
            check("bucket setup: door, gate and trapdoor on dry floors", world.getBlockState(door).getBlock() == Blocks.OAK_DOOR
                    && world.getBlockState(gate).getBlock() == Blocks.OAK_FENCE_GATE && world.getBlockState(trap).getBlock() == Blocks.TRAPDOOR,
                    world.getBlockState(door) + " " + world.getBlockState(gate) + " " + world.getBlockState(trap));
            bucketAt(world, trap);
            check("bucket: a trapdoor is waterlogged by a water bucket", Waterlogging.hasWaterSource(world, trap) && world.getBlockState(trap).getBlock() == Blocks.TRAPDOOR,
                    world.getBlockState(trap));
            bucketAt(world, door);
            check("bucket: a door is not waterlogged by a water bucket", !Waterlogging.hasWater(world, door) && !Waterlogging.hasWater(world, door.up())
                    && world.getBlockState(door).getBlock() == Blocks.OAK_DOOR, world.getBlockState(door));
            check("bucket: the water went in front of the door, as in vanilla", Waterlogging.hasWater(world, door.south()), world.getBlockState(door.south()));
            bucketAt(world, gate);
            check("bucket: a fence gate is not waterlogged by a water bucket", !Waterlogging.hasWater(world, gate)
                    && world.getBlockState(gate).getBlock() == Blocks.OAK_FENCE_GATE, world.getBlockState(gate));
        });
        then(40, "vanilla water buckets after", world -> {
            BlockPos door = base.add(0, 0, 8);
            BlockPos gate = base.add(8, 0, 8);
            check("bucket, 2 s on: the door is dry with water spread around it", world.getBlockState(door).getBlock() == Blocks.OAK_DOOR
                    && !Waterlogging.hasWater(world, door) && Waterlogging.hasWater(world, door.east()), world.getBlockState(door.east()));
            check("bucket, 2 s on: the fence gate is dry", world.getBlockState(gate).getBlock() == Blocks.OAK_FENCE_GATE && !Waterlogging.hasWater(world, gate));
        });
    }
}
