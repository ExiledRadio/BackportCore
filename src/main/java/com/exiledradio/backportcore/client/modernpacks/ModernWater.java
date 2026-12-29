package com.exiledradio.backportcore.client.modernpacks;

import java.util.Arrays;
import java.util.Collections;
import java.util.HashSet;
import java.util.Set;

import com.exiledradio.backportcore.BackportCore;
import com.exiledradio.backportcore.water.WaterColors;

import net.minecraft.client.resources.IResource;
import net.minecraft.client.resources.IResourceManager;
import net.minecraft.init.Blocks;
import net.minecraft.util.ResourceLocation;
import net.minecraft.world.biome.BiomeColorHelper;
import net.minecraftforge.client.event.ColorHandlerEvent;
import net.minecraftforge.event.terraingen.BiomeEvent;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.fml.common.eventhandler.EventPriority;
import net.minecraftforge.fml.common.eventhandler.SubscribeEvent;
import net.minecraftforge.fml.relauncher.Side;
import net.minecraftforge.fml.relauncher.SideOnly;

/**
 * A modern pack's water: 1.13 made water's texture gray and gave each biome the color ({@link WaterColors}), where
 * 1.12.2's texture is blue and most biomes tint it white. A modern view serves the pack's gray water textures; while
 * one does, water is tinted by today's biome colors, unless another mod already colors it (Update Aquatic Backport's
 * water, which serves 1.13's gray texture itself). The cauldron's water too: the modern view draws it with today's
 * cauldron models ({@link ModernPack}), whose water carries tint 0.
 */
@SideOnly(Side.CLIENT)
@Mod.EventBusSubscriber(modid = BackportCore.MOD_ID, value = Side.CLIENT)
public final class ModernWater {

    /** 1.12.2's water textures, which a modern view serves gray. */
    static final Set<String> TEXTURES = Collections.unmodifiableSet(new HashSet<>(Arrays.asList(
            "blocks/water_still", "blocks/water_flow", "blocks/water_overlay")));

    private static volatile boolean active;

    private ModernWater() {
    }

    /** @return whether a modern view serves water's texture gray, as of the last resource load */
    static boolean active() {
        return active;
    }

    /** At each resource load: whether the water texture 1.12.2 draws is a modern view's. */
    static void reload(IResourceManager manager) {
        boolean was = active;
        try (IResource r = manager.getResource(new ResourceLocation("textures/blocks/water_still.png"))) {
            active = ModernPacks.viewNamed(r.getResourcePackName()) != null;
        } catch (Exception e) {
            active = false; // no water texture at all: not a modern view's
        }
        if (active != was) {
            BackportCore.LOGGER.info("Modern resource packs: water {} by today's biome colors.", active ? "tinted" : "no longer tinted");
        }
    }

    /** After every other handler: a biome's water color today, when no one else changed it. */
    @SubscribeEvent(priority = EventPriority.LOW)
    public static void waterColor(BiomeEvent.GetWaterColor event) {
        if (!active || event.getNewColor() != event.getOriginalColor()) {
            return;
        }
        int[] c = WaterColors.of(event.getBiome());
        int tint = event.getOriginalColor() & 0xFFFFFF;
        if (c != null) {
            event.setNewColor(c[0]);
        } else if (tint == 0xFFFFFF || event.getBiome().getRegistryName() == null
                || "minecraft".equals(event.getBiome().getRegistryName().getNamespace())) {
            event.setNewColor(WaterColors.DEFAULT_WATER);
        } else {
            // Another mod's tint was a filter over the old blue water: over today's default blue.
            int d = WaterColors.DEFAULT_WATER;
            event.setNewColor((((tint >> 16) * (d >> 16 & 0xFF) / 255) << 16) | (((tint >> 8 & 0xFF) * (d >> 8 & 0xFF) / 255) << 8)
                    | ((tint & 0xFF) * (d & 0xFF) / 255));
        }
    }

    /** The cauldron's water, on tint 0 of today's models. First, so a mod that colors cauldrons itself registers over it. */
    @SubscribeEvent(priority = EventPriority.HIGHEST)
    public static void cauldronColor(ColorHandlerEvent.Block event) {
        event.getBlockColors().registerBlockColorHandler((state, world, pos, tint) -> {
            if (tint != 0 || !active) {
                return -1;
            }
            return world != null && pos != null ? BiomeColorHelper.getWaterColorAtPos(world, pos) : WaterColors.DEFAULT_WATER;
        }, Blocks.CAULDRON);
    }
}
