package com.exiledradio.backportcore.compat.client;

import net.minecraft.block.Block;
import net.minecraft.block.BlockSlab;
import net.minecraft.block.BlockStairs;
import net.minecraft.block.properties.IProperty;
import net.minecraft.block.properties.PropertyDirection;
import net.minecraft.block.state.IBlockState;
import net.minecraft.client.Minecraft;
import net.minecraft.item.ItemBlock;
import net.minecraft.item.ItemStack;
import net.minecraft.util.EnumFacing;
import net.minecraft.util.EnumHand;
import net.minecraft.util.math.BlockPos;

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

    /**
     * @return whether the block state Item My Hold holds for this stack is wrong: it calls {@code
     * block.getStateFromMeta(item.getMetadata(damage))}, which for a backport's block with a subtype per item
     * metadata is not that item's state. Game Drops' wool slab of cyan (dye 9) is its block's metadata 9, a top slab;
     * its stairs of orange (dye 1) are metadata 1, the first color facing east. Placing the item is right by
     * construction, so its state is {@link #heldState}.
     */
    public static boolean heldStateWrong(ItemBlock item, ItemStack stack) {
        return item != null && stack != null && stack.getMetadata() != 0 && item.getHasSubtypes()
                && ours(item.getBlock().getClass());
    }

    /**
     * @return the state placing this item would give, standing for the held block: bottom half, and the block's own
     * default facing (placing turns it to the player, which would swing it as the view turns); the block's default
     * state if placing it fails
     */
    public static IBlockState heldState(ItemBlock item, ItemStack stack) {
        try {
            Minecraft mc = Minecraft.getMinecraft();
            Block block = item.getBlock();
            IBlockState placed = block.getStateForPlacement(mc.world, BlockPos.ORIGIN, EnumFacing.UP, 0.5F, 0.0F, 0.5F,
                    item.getMetadata(stack.getMetadata()), mc.player, EnumHand.MAIN_HAND);
            IBlockState base = block.getDefaultState();
            for (IProperty<?> p : placed.getPropertyKeys()) {
                if (p instanceof PropertyDirection && base.getPropertyKeys().contains(p)) {
                    placed = placed.withProperty((PropertyDirection) p, base.getValue((PropertyDirection) p));
                }
            }
            return placed;
        } catch (Throwable t) {
            return item.getBlock().getDefaultState();
        }
    }
}
