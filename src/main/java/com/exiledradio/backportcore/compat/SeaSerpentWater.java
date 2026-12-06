package com.exiledradio.backportcore.compat;

import com.exiledradio.backportcore.waterlog.Waterlogging;

import net.minecraft.block.Block;
import net.minecraft.block.material.Material;
import net.minecraft.block.state.IBlockState;
import net.minecraft.util.math.BlockPos;
import net.minecraft.world.World;

/**
 * Patch P131: Ice and Fire's sea serpent water test ({@code EntitySeaSerpent.isWaterBlock}). Water material, as
 * before, or an open block that keeps water: kelp, seagrass, a waterlogged sign. A solid waterlogged block (stairs, a
 * fence) stays out, as the mob pathfinding of P115 and of current Java treats it, so the serpent never picks a spot
 * inside one.
 */
public final class SeaSerpentWater {

    private SeaSerpentWater() {
    }

    public static boolean isWater(World world, BlockPos pos) {
        IBlockState state = world.getBlockState(pos);
        if (state.getMaterial() == Material.WATER) {
            return true;
        }
        if (state.getMaterial() == Material.AIR || !Waterlogging.isAvailable()) {
            return false;
        }
        return state.getCollisionBoundingBox(world, pos) == Block.NULL_AABB && Waterlogging.hasWater(world, pos);
    }
}
