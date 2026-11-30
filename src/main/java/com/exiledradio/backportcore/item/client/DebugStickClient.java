package com.exiledradio.backportcore.item.client;

import com.exiledradio.backportcore.BackportCore;
import com.exiledradio.backportcore.item.DebugStick;

import net.minecraft.client.renderer.block.model.ModelResourceLocation;
import net.minecraftforge.client.event.ModelRegistryEvent;
import net.minecraftforge.client.model.ModelLoader;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.fml.common.eventhandler.SubscribeEvent;
import net.minecraftforge.fml.relauncher.Side;
import net.minecraftforge.fml.relauncher.SideOnly;

/** The debug stick's item model. Since Core 1.5.1. */
@SideOnly(Side.CLIENT)
@Mod.EventBusSubscriber(modid = BackportCore.MOD_ID, value = Side.CLIENT)
public final class DebugStickClient {

    private DebugStickClient() {
    }

    @SubscribeEvent
    public static void models(ModelRegistryEvent event) {
        if (DebugStick.coreItem() != null) {
            ModelLoader.setCustomModelResourceLocation(DebugStick.coreItem(), 0, new ModelResourceLocation(DebugStick.ID, "inventory"));
        }
    }
}
