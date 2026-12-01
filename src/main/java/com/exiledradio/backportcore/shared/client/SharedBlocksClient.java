package com.exiledradio.backportcore.shared.client;

import com.exiledradio.backportcore.BackportCore;
import com.exiledradio.backportcore.shared.SharedBlocks;

import net.minecraft.block.Block;
import net.minecraft.client.renderer.block.model.ModelResourceLocation;
import net.minecraft.item.Item;
import net.minecraftforge.client.event.ModelRegistryEvent;
import net.minecraftforge.client.model.ModelLoader;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.fml.common.eventhandler.SubscribeEvent;
import net.minecraftforge.fml.relauncher.Side;
import net.minecraftforge.fml.relauncher.SideOnly;

/**
 * The shared blocks' item models. Its own class, subscribed on the client only, so a dedicated server verifying
 * {@link SharedBlocks} never meets a client type. Each block gets an explicit item model, never a lookup over the
 * model registry's keys, which VintageFix bakes lazily.
 *
 * @since 1.5.1
 */
@SideOnly(Side.CLIENT)
@Mod.EventBusSubscriber(modid = BackportCore.MOD_ID, value = Side.CLIENT)
public final class SharedBlocksClient {

    private SharedBlocksClient() {
    }

    @SubscribeEvent
    public static void registerModels(ModelRegistryEvent event) {
        for (Block block : SharedBlocks.blocks()) {
            ModelLoader.setCustomModelResourceLocation(Item.getItemFromBlock(block), 0,
                    new ModelResourceLocation(block.getRegistryName(), "inventory"));
        }
    }
}
