package com.exiledradio.backportcore.block;

import com.exiledradio.backportcore.CoreConfig;

import net.minecraft.block.Block;
import net.minecraft.block.BlockLeaves;
import net.minecraft.block.material.Material;
import net.minecraft.init.Blocks;

/**
 * Patch P140 (asm/AttachToFullBlocksTransformer): torches, redstone torches, buttons and levers go on the sides of
 * glass, stained glass, glowstone, ice, sea lanterns, beacons and leaves, as since 1.13, where a wall torch or a button
 * asks only whether the face is sturdy ({@code BlockState.isFaceSturdy}) and those are full blocks. 1.12.2 kept a list
 * of exceptions ({@code Block.isExceptBlockForAttachWithPiston}); shulker boxes and cauldrons stay on it, whose faces
 * are not full in 1.13+ either. Other uses of the list (fences, walls, panes) are not patched.
 */
public final class AttachToFullBlocks {

    private AttachToFullBlocks() {
    }

    /** In place of {@code Block.isExceptBlockForAttachWithPiston(block)} in the attaching blocks' checks. */
    public static boolean except(Block block) {
        if (CoreConfig.features.attachToFullBlocks && (block == Blocks.GLASS || block == Blocks.STAINED_GLASS
                || block == Blocks.GLOWSTONE || block == Blocks.ICE || block == Blocks.SEA_LANTERN
                || block == Blocks.BEACON || block instanceof BlockLeaves)) {
            return false;
        }
        return Vanilla.except(block);
    }

    /** Reaches 1.12.2's list, which is protected in {@code Block}. */
    private static final class Vanilla extends Block {
        private Vanilla() {
            super(Material.ROCK);
        }

        static boolean except(Block block) {
            return isExceptBlockForAttachWithPiston(block);
        }
    }
}
