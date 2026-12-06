package com.exiledradio.backportcore.block;

import net.minecraft.block.Block;
import net.minecraft.item.ItemStack;

/**
 * The test block's item: an operator-only block item ({@link ItemJigsaw}'s rules) with one variant per mode, its
 * damage the mode (1.21.5 keeps the mode in the stack's block state component). Since Core 1.8.0.
 */
public class ItemTestBlock extends ItemJigsaw {

    public ItemTestBlock(Block block) {
        super(block);
        setHasSubtypes(true);
        setMaxDamage(0);
    }

    @Override
    public int getMetadata(int damage) {
        return TestBlockMode.byId(damage).ordinal();
    }

    /** @return the item of this mode, as 1.21.5's {@code setModeOnStack} */
    public static ItemStack stack(TestBlockMode mode) {
        return new ItemStack(CoreBlocks.testBlockItem, 1, mode.ordinal());
    }
}
