package com.exiledradio.backportcore.light;

import net.minecraft.block.Block;
import net.minecraft.block.state.IBlockState;
import net.minecraft.init.Blocks;
import net.minecraft.util.math.BlockPos;
import net.minecraft.world.IBlockAccess;

/**
 * Blocks whose class has its own position-aware light value or opacity (Forge's {@code getLightValue} and {@code
 * getLightOpacity} with a world and a position): they may read the world, so the light thread leaves them to the
 * server thread. For every other block the plain state values are the same.
 */
final class WorldReadingBlocks {

    private static final ClassValue<Boolean> READS_WORLD = new ClassValue<Boolean>() {
        @Override
        protected Boolean computeValue(Class<?> type) {
            try {
                return type.getMethod("getLightOpacity", IBlockState.class, IBlockAccess.class, BlockPos.class)
                        .getDeclaringClass() != Block.class
                        || type.getMethod("getLightValue", IBlockState.class, IBlockAccess.class, BlockPos.class)
                        .getDeclaringClass() != Block.class;
            } catch (NoSuchMethodException | LinkageError e) {
                // LinkageError: a mod block with a client-only type in a method signature, on a dedicated server
                // (NoClassDefFoundError: ITooltipFlag). Reflection can't tell, so the server thread does its checks.
                return true;
            }
        }
    };

    private WorldReadingBlocks() {
    }

    static boolean contains(Block block) {
        return READS_WORLD.get(block.getClass());
    }
}
