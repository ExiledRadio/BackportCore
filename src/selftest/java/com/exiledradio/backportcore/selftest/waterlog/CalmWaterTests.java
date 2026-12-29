package com.exiledradio.backportcore.selftest.waterlog;

import com.exiledradio.backportcore.asm.Asm;
import com.exiledradio.backportcore.waterlog.Waterlogging;

import net.minecraft.block.BlockLiquid;
import net.minecraft.init.Blocks;
import net.minecraft.util.EnumFacing;
import net.minecraft.util.math.BlockPos;
import net.minecraft.world.World;

import static com.exiledradio.backportcore.selftest.SelfTestRunner.check;
import static com.exiledradio.backportcore.selftest.SelfTestRunner.then;

/** P272: a water source with nowhere to flow stays still when a neighbor changes; with somewhere, it still flows. */
public final class CalmWaterTests {

    private static BlockPos base;

    private CalmWaterTests() {
    }

    private static boolean still(World world, BlockPos pos) {
        return world.getBlockState(pos).getBlock() == Blocks.WATER;
    }

    public static void schedule() {
        then(1, "calm water", world -> {
            check("P272 applied (ocean water stays still)", "applied".equals(Asm.state("P272")), Asm.state("P272"));
            BlockPos spawn = world.getSpawnPoint();
            base = new BlockPos(spawn.getX() + 40, 200, spawn.getZ() + 40);
            // 9 by 9 of stone, a pool of sources 7 by 7 and 4 deep in it.
            for (BlockPos p : BlockPos.getAllInBox(base.add(-4, -1, -4), base.add(4, 3, 4))) {
                boolean wall = p.getY() < base.getY() || Math.abs(p.getX() - base.getX()) == 4 || Math.abs(p.getZ() - base.getZ()) == 4;
                world.setBlockState(p, (wall ? Blocks.STONE : Blocks.WATER).getDefaultState(), 2);
            }
        });
        then(20, "calm water: closed", world -> {
            BlockPos middle = base.up();
            world.neighborChanged(middle, Blocks.STONE, middle.up());
            check("calm water: a source among sources stays still", still(world, middle));
            BlockPos corner = base.add(3, 0, 3);
            world.neighborChanged(corner, Blocks.STONE, corner.up());
            check("calm water: a source at stone and sources stays still", still(world, corner));
            world.setBlockState(middle, Blocks.STONE.getDefaultState(), 3);
            boolean all = true;
            for (EnumFacing side : EnumFacing.values()) {
                all &= still(world, middle.offset(side));
            }
            check("calm water: a block placed in deep water leaves the water around it still", all);
            // A waterlogged stair between sources, when something can hold water here.
            if (Waterlogging.canHoldWater(Blocks.OAK_STAIRS.getDefaultState(), world, middle)) {
                Waterlogging.placeWithWater(world, middle, Blocks.OAK_STAIRS.getDefaultState(), 2);
                BlockPos beside = middle.offset(EnumFacing.EAST);
                world.neighborChanged(beside, Blocks.STONE, middle);
                check("calm water: a source beside a waterlogged stair stays still", still(world, beside));
            }
            // Open: the block goes, so its place is air and the water around it must fill it.
            world.setBlockState(middle, Blocks.STONE.getDefaultState(), 2);
            Waterlogging.placeDry(world, middle, Blocks.STONE.getDefaultState(), 2);
            world.setBlockState(middle, Blocks.AIR.getDefaultState(), 3);
            check("calm water: a source beside air looks for somewhere to flow", !still(world, middle.offset(EnumFacing.EAST)));
            // The wall opens at the bottom: water must run out of it.
            world.setBlockState(base.add(4, 0, 0), Blocks.AIR.getDefaultState(), 3);
        });
        then(60, "calm water: open", world -> {
            BlockPos middle = base.up();
            check("calm water: the hole fills with a source", still(world, middle)
                    && world.getBlockState(middle).getValue(BlockLiquid.LEVEL) == 0, world.getBlockState(middle));
            check("calm water: water runs out of a hole in the wall",
                    world.getBlockState(base.add(4, 0, 0)).getBlock() instanceof BlockLiquid, world.getBlockState(base.add(4, 0, 0)));
            for (BlockPos p : BlockPos.getAllInBox(base.add(-5, -1, -5), base.add(5, 4, 5))) {
                world.setBlockState(p, Blocks.AIR.getDefaultState(), 2);
            }
        });
    }
}
