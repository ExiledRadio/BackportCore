package com.exiledradio.backportcore.waterlog;

import net.minecraft.block.state.BlockFaceShape;
import net.minecraft.block.state.IBlockState;
import net.minecraft.util.EnumFacing;
import net.minecraft.util.math.AxisAlignedBB;
import net.minecraft.util.math.BlockPos;
import net.minecraft.world.IBlockAccess;

/**
 * Which sides of a block close it to the water inside it or beside it. 1.12.2 answers {@code SOLID} for every block that
 * does not say what its faces are, crystals and plants of other mods too, so the block's own box has to agree.
 */
public final class SolidFaces {

    private SolidFaces() {
    }

    /** @return whether that side of the block is solid all over */
    public static boolean closed(IBlockState state, IBlockAccess world, BlockPos pos, EnumFacing side) {
        return state.getBlockFaceShape(world, pos, side) == BlockFaceShape.SOLID
                && (state.isOpaqueCube() || covers(state.getBoundingBox(world, pos), side));
    }

    private static boolean covers(AxisAlignedBB box, EnumFacing side) {
        boolean x = box.minX <= 0 && box.maxX >= 1;
        boolean y = box.minY <= 0 && box.maxY >= 1;
        boolean z = box.minZ <= 0 && box.maxZ >= 1;
        switch (side) {
            case DOWN:
                return x && z && box.minY <= 0;
            case UP:
                return x && z && box.maxY >= 1;
            case NORTH:
                return x && y && box.minZ <= 0;
            case SOUTH:
                return x && y && box.maxZ >= 1;
            case WEST:
                return y && z && box.minX <= 0;
            default:
                return y && z && box.maxX >= 1;
        }
    }
}
