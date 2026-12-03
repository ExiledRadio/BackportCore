package com.exiledradio.backportcore.compat.client;

import net.minecraft.block.Block;
import net.minecraft.block.BlockSlab;
import net.minecraft.block.BlockStairs;
import net.minecraft.block.state.IBlockState;

/**
 * Called from Item My Hold - Reforged's own code by patch P102 ({@code asm/ItemMyHoldTransformer}). Kept free of
 * client classes and of anything that can throw, since it runs inside that mod's renderer.
 */
public final class ItemMyHoldHooks {

    private ItemMyHoldHooks() {
    }

    /**
     * @return true for a backport's slab or stair, so Item My Hold draws it as a small block like every other slab
     * and stair even when it is cloth (Game Drops' wool slabs and stairs); false leaves its own answer
     */
    public static boolean heldAsBlock(IBlockState state) {
        if (state == null) {
            return false;
        }
        Block block = state.getBlock();
        return (block instanceof BlockSlab || block instanceof BlockStairs) && ours(block.getClass());
    }

    /** @return true for a class of the backport family's ({@code com.exiledradio.}) */
    static boolean ours(Class<?> c) {
        return c.getName().startsWith("com.exiledradio.");
    }
}
