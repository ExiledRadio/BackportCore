package com.exiledradio.backportcore.creative.client;

import com.exiledradio.backportcore.BackportCore;
import com.exiledradio.backportcore.creative.MushroomStem;

import net.minecraft.client.renderer.block.model.ModelResourceLocation;
import net.minecraft.client.resources.I18n;
import net.minecraft.init.Blocks;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraftforge.client.event.ModelRegistryEvent;
import net.minecraftforge.client.model.ModelLoader;
import net.minecraftforge.event.entity.player.ItemTooltipEvent;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.fml.common.eventhandler.EventPriority;
import net.minecraftforge.fml.common.eventhandler.SubscribeEvent;
import net.minecraftforge.fml.relauncher.Side;
import net.minecraftforge.fml.relauncher.SideOnly;

import java.util.List;

/** The mushroom stem stack's item model and name. Since Core 1.7.0. */
@SideOnly(Side.CLIENT)
@Mod.EventBusSubscriber(modid = BackportCore.MOD_ID, value = Side.CLIENT)
public final class MushroomStemClient {

    private static final String NAME = "tile.backportcore.mushroom_stem.name";

    private MushroomStemClient() {
    }

    @SubscribeEvent
    public static void models(ModelRegistryEvent event) {
        ModelResourceLocation stem = new ModelResourceLocation(BackportCore.MOD_ID + ":mushroom_stem", "inventory");
        ModelLoader.setCustomModelResourceLocation(Item.getItemFromBlock(Blocks.BROWN_MUSHROOM_BLOCK), MushroomStem.META, stem);
        ModelLoader.setCustomModelResourceLocation(Item.getItemFromBlock(Blocks.RED_MUSHROOM_BLOCK), MushroomStem.META, stem);
    }

    /** 1.12.2 names every huge mushroom block "Mushroom": the stem's tooltip says "Mushroom Stem". */
    @SubscribeEvent(priority = EventPriority.HIGH)
    public static void tooltip(ItemTooltipEvent event) {
        ItemStack stack = event.getItemStack();
        List<String> lines = event.getToolTip();
        if (lines.isEmpty() || stack.hasDisplayName() || !MushroomStem.isStem(stack) || !I18n.hasKey(NAME)) {
            return;
        }
        lines.set(0, lines.get(0).replace(stack.getDisplayName(), I18n.format(NAME)));
    }
}
