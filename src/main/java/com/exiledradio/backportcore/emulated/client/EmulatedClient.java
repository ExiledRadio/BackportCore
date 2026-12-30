package com.exiledradio.backportcore.emulated.client;

import com.exiledradio.backportcore.BackportCore;
import com.exiledradio.backportcore.emulated.BlockModernLight;
import com.exiledradio.backportcore.emulated.EmulatedContent;
import com.exiledradio.backportcore.emulated.EntityDisplay;

import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.block.model.ModelResourceLocation;
import net.minecraft.client.renderer.block.statemap.StateMapperBase;
import net.minecraft.block.state.IBlockState;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.item.Item;
import net.minecraft.util.ResourceLocation;
import net.minecraftforge.client.event.ModelRegistryEvent;
import net.minecraftforge.client.model.ModelLoader;
import net.minecraftforge.fml.client.registry.RenderingRegistry;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.fml.common.eventhandler.SubscribeEvent;
import net.minecraftforge.fml.relauncher.Side;
import net.minecraftforge.fml.relauncher.SideOnly;

/**
 * The client side of {@link com.exiledradio.backportcore.emulated.EmulatedContent}: the display entities' renderer, the
 * light item's model (one per level), and the light block targetable while the player holds a light item.
 *
 * @since 1.9.0
 */
@SideOnly(Side.CLIENT)
@Mod.EventBusSubscriber(modid = BackportCore.MOD_ID, value = Side.CLIENT)
public final class EmulatedClient {

    private EmulatedClient() {
    }

    /** From pre-init, on a client. */
    public static void preInit() {
        RenderingRegistry.registerEntityRenderingHandler(EntityDisplay.BlockDisplay.class, RenderDisplay::new);
        RenderingRegistry.registerEntityRenderingHandler(EntityDisplay.ItemDisplay.class, RenderDisplay::new);
        RenderingRegistry.registerEntityRenderingHandler(EntityDisplay.TextDisplay.class, RenderDisplay::new);
        BlockModernLight.setTargetable(() -> {
            EntityPlayer p = Minecraft.getMinecraft().player;
            Item light = EmulatedContent.lightItem();
            return p != null && light != null && (p.getHeldItemMainhand().getItem() == light || p.getHeldItemOffhand().getItem() == light);
        });
    }

    @SubscribeEvent
    public static void registerModels(ModelRegistryEvent event) {
        Item item = EmulatedContent.lightItem();
        if (item == null || EmulatedContent.light() == null) {
            return;
        }
        for (int level = 0; level < 16; level++) {
            ModelLoader.setCustomModelResourceLocation(item, level, new ModelResourceLocation(
                    new ResourceLocation(BackportCore.MOD_ID, String.format("light_%02d", level)), "inventory"));
        }
        // Never drawn: one blockstate variant for every level.
        ModelLoader.setCustomStateMapper(EmulatedContent.light(), new StateMapperBase() {
            @Override
            protected ModelResourceLocation getModelResourceLocation(IBlockState state) {
                return new ModelResourceLocation(EmulatedContent.LIGHT, "normal");
            }
        });
    }
}
