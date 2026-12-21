package com.exiledradio.backportcore.waterlog;

import net.minecraft.block.Block;
import net.minecraft.block.BlockLiquid;
import net.minecraft.block.state.IBlockState;
import net.minecraft.init.Blocks;
import net.minecraft.util.EnumFacing;
import net.minecraft.util.math.BlockPos;
import net.minecraft.world.World;

/**
 * Patch P272 (asm/CalmWaterTransformer): 1.12.2's still water turns into flowing water whenever a neighbor changes, and
 * back 5 ticks later, to look for somewhere to flow. Both changes go to every client near and each redraws the chunk
 * sections around it. In an ocean there is nowhere to flow, so it was all for nothing: one kelp growing a block made 14
 * such changes, and a kelp forest kept the client redrawing about 25 sections a second. Since 1.13 water keeps its block
 * and only gets a fluid tick.
 *
 * <p>A source with a source or a full solid block below it and on all four sides would tick and change nothing, so it
 * stays as it is. Any other water does as before.
 */
public final class CalmWater {

    private CalmWater() {
    }

    /** @return true if this still water is a source with nowhere to flow */
    public static boolean settled(World world, BlockPos pos, IBlockState state) {
        if (state.getBlock() != Blocks.WATER || state.getValue(BlockLiquid.LEVEL) != 0 || world.provider.doesWaterVaporize()) {
            return false;
        }
        for (EnumFacing side : EnumFacing.values()) {
            if (side != EnumFacing.UP && !closed(world, pos.offset(side))) {
                return false;
            }
        }
        return true;
    }

    private static boolean closed(World world, BlockPos pos) {
        if (!world.isBlockLoaded(pos)) {
            return false;
        }
        IBlockState state = world.getBlockState(pos);
        Block block = state.getBlock();
        if (block == Blocks.WATER || block == Blocks.FLOWING_WATER) {
            return state.getValue(BlockLiquid.LEVEL) == 0;
        }
        return state.getMaterial().blocksMovement() && state.isOpaqueCube() && state.isFullCube()
                || Waterlogging.hasWaterSource(world, pos);
    }
}
