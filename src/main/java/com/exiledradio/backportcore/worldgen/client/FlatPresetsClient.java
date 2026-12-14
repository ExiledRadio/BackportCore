package com.exiledradio.backportcore.worldgen.client;

import com.exiledradio.backportcore.BackportCore;
import com.exiledradio.backportcore.worldgen.FlatPresets;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiCreateFlatWorld;
import net.minecraft.client.gui.GuiCreateWorld;
import net.minecraft.client.gui.GuiFlatPresets;
import net.minecraft.client.gui.GuiScreen;
import net.minecraft.client.resources.I18n;
import net.minecraftforge.client.event.GuiOpenEvent;
import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.fml.common.eventhandler.SubscribeEvent;
import net.minecraftforge.fml.relauncher.Side;
import net.minecraftforge.fml.relauncher.SideOnly;

import java.lang.reflect.Field;
import java.lang.reflect.Modifier;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

/**
 * Today's presets ({@link FlatPresets}) in the Create World screens: the superflat customize screen starts on today's
 * default, and vanilla's nine entries of the preset list give today's codes. Other mods' entries stay.
 */
@SideOnly(Side.CLIENT)
public final class FlatPresetsClient {

    private static boolean listed;

    private FlatPresetsClient() {
    }

    public static void init() {
        MinecraftForge.EVENT_BUS.register(FlatPresetsClient.class);
    }

    @SubscribeEvent
    public static void onOpen(GuiOpenEvent event) {
        GuiScreen gui = event.getGui();
        if (gui instanceof GuiCreateFlatWorld) {
            GuiScreen from = Minecraft.getMinecraft().currentScreen;
            if (from instanceof GuiCreateWorld && ((GuiCreateWorld) from).chunkProviderSettingsJson.isEmpty()) {
                ((GuiCreateFlatWorld) gui).setPreset(FlatPresets.DEFAULT);
            }
        } else if (gui instanceof GuiFlatPresets && !listed) {
            listed = true;
            try {
                BackportCore.LOGGER.debug("{} superflat presets are today's.", update());
            } catch (ReflectiveOperationException | RuntimeException e) {
                BackportCore.LOGGER.warn("The superflat preset list could not be read, so it stays 1.12.2's.", e);
            }
        }
    }

    /** @return how many entries of the list were given today's code */
    public static int update() throws ReflectiveOperationException {
        List<?> presets = null;
        for (Field f : GuiFlatPresets.class.getDeclaredFields()) {
            if (Modifier.isStatic(f.getModifiers()) && List.class.isAssignableFrom(f.getType())) {
                f.setAccessible(true);
                presets = (List<?>) f.get(null);
            }
        }
        if (presets == null) {
            throw new NoSuchFieldException("the preset list");
        }
        int n = 0;
        for (Object preset : presets) {
            // LayerItem's two texts, in this order: its name, its code.
            List<Field> texts = new ArrayList<Field>();
            for (Field f : preset.getClass().getDeclaredFields()) {
                if (f.getType() == String.class && !Modifier.isStatic(f.getModifiers())) {
                    f.setAccessible(true);
                    texts.add(f);
                }
            }
            for (Map.Entry<String, String> e : FlatPresets.LIST.entrySet()) {
                if (I18n.format("createWorld.customize.preset." + e.getKey()).equals(texts.get(0).get(preset))) {
                    texts.get(1).set(preset, e.getValue());
                    n++;
                }
            }
        }
        return n;
    }
}
