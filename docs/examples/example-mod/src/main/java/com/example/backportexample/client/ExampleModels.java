package com.example.backportexample.client;

import com.example.backportexample.ExampleBlocks;
import com.example.backportexample.ExampleMod;

import net.minecraft.client.renderer.block.model.ModelResourceLocation;
import net.minecraft.item.Item;
import net.minecraftforge.client.event.ModelRegistryEvent;
import net.minecraftforge.client.model.ModelLoader;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.fml.common.eventhandler.SubscribeEvent;
import net.minecraftforge.fml.relauncher.Side;

/** The items' pictures: plain Forge, nothing of Core's. Client only, so a server never loads it. */
@Mod.EventBusSubscriber(modid = ExampleMod.MOD_ID, value = Side.CLIENT)
public final class ExampleModels {

    private ExampleModels() {
    }

    @SubscribeEvent
    public static void models(ModelRegistryEvent event) {
        for (Item item : ExampleBlocks.ITEMS) {
            ModelLoader.setCustomModelResourceLocation(item, 0, new ModelResourceLocation(item.getRegistryName(), "inventory"));
        }
    }
}
