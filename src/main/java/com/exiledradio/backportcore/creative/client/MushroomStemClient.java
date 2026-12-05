package com.exiledradio.backportcore.creative.client;

import com.exiledradio.backportcore.BackportCore;
import com.exiledradio.backportcore.creative.MushroomStem;

import net.minecraft.client.renderer.block.model.ModelResourceLocation;
import net.minecraft.init.Blocks;
import net.minecraft.item.Item;
import net.minecraftforge.client.event.ModelRegistryEvent;
import net.minecraftforge.client.model.ModelLoader;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.fml.common.eventhandler.SubscribeEvent;
import net.minecraftforge.fml.relauncher.Side;
import net.minecraftforge.fml.relauncher.SideOnly;

/**
 * The mushroom block stacks' item models, as 1.13's items look: the brown and red blocks at meta 0 (the stack
 * creative, silk touch and {@code /give} make) the cap skin on every side, the stem (meta 15) the stem skin on every
 * side. 1.12.2 gives a model to meta 14 only, so meta 0 drew the missing model. Names: {@code creative.MushroomBlocks}.
 * Since Core 1.7.0.
 */
@SideOnly(Side.CLIENT)
@Mod.EventBusSubscriber(modid = BackportCore.MOD_ID, value = Side.CLIENT)
public final class MushroomStemClient {

    private MushroomStemClient() {
    }

    @SubscribeEvent
    public static void models(ModelRegistryEvent event) {
        Item brown = Item.getItemFromBlock(Blocks.BROWN_MUSHROOM_BLOCK);
        Item red = Item.getItemFromBlock(Blocks.RED_MUSHROOM_BLOCK);
        ModelLoader.setCustomModelResourceLocation(brown, 0, new ModelResourceLocation(BackportCore.MOD_ID + ":brown_mushroom_block", "inventory"));
        ModelLoader.setCustomModelResourceLocation(red, 0, new ModelResourceLocation(BackportCore.MOD_ID + ":red_mushroom_block", "inventory"));
        ModelResourceLocation stem = new ModelResourceLocation(BackportCore.MOD_ID + ":mushroom_stem", "inventory");
        ModelLoader.setCustomModelResourceLocation(brown, MushroomStem.META, stem);
        ModelLoader.setCustomModelResourceLocation(red, MushroomStem.META, stem);
    }
}
