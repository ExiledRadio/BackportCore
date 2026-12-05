package com.exiledradio.backportcore.creative;

import com.exiledradio.backportcore.BackportCore;

import net.minecraft.block.BlockHugeMushroom;
import net.minecraft.block.state.IBlockState;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.init.Blocks;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraftforge.event.world.BlockEvent;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.fml.common.eventhandler.SubscribeEvent;

/**
 * The mushroom stem (1.13's mushroom_stem, Natural Blocks since 22w42a): 1.12.2 has the block state (a huge mushroom
 * block's all_stem variant) but no item. Core's creative tabs list it as the brown mushroom block at meta 15; 1.12.2's
 * huge mushroom item places the all-outside cap whatever its meta, so a meta-15 stack is made a stem here once placed.
 * Since Core 1.7.0.
 */
@Mod.EventBusSubscriber(modid = BackportCore.MOD_ID)
public final class MushroomStem {

    /** The stem stack's meta: 1.12.2's all_stem. */
    public static final int META = BlockHugeMushroom.EnumType.ALL_STEM.getMetadata();

    private MushroomStem() {
    }

    /** @return true for a stem stack: a huge mushroom block at meta 15 */
    public static boolean isStem(ItemStack stack) {
        if (stack.isEmpty() || stack.getMetadata() != META) {
            return false;
        }
        Item item = stack.getItem();
        return item == Item.getItemFromBlock(Blocks.BROWN_MUSHROOM_BLOCK) || item == Item.getItemFromBlock(Blocks.RED_MUSHROOM_BLOCK);
    }

    @SubscribeEvent
    public static void placed(BlockEvent.PlaceEvent event) {
        IBlockState state = event.getPlacedBlock();
        if (!(state.getBlock() instanceof BlockHugeMushroom)) {
            return;
        }
        EntityPlayer player = event.getPlayer();
        if (player == null || !isStem(player.getHeldItem(event.getHand()))) {
            return;
        }
        event.getWorld().setBlockState(event.getPos(), state.withProperty(BlockHugeMushroom.VARIANT, BlockHugeMushroom.EnumType.ALL_STEM), 3);
    }
}
