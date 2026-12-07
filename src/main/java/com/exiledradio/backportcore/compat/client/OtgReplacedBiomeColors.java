package com.exiledradio.backportcore.compat.client;

import com.exiledradio.backportcore.BackportCore;

import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.WorldClient;
import net.minecraft.util.ResourceLocation;
import net.minecraft.world.biome.Biome;
import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.event.terraingen.BiomeEvent;
import net.minecraftforge.event.world.WorldEvent;
import net.minecraftforge.fml.common.Loader;
import net.minecraftforge.fml.common.eventhandler.EventPriority;
import net.minecraftforge.fml.common.eventhandler.SubscribeEvent;
import net.minecraftforge.fml.relauncher.Side;
import net.minecraftforge.fml.relauncher.SideOnly;

import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.util.Collections;
import java.util.HashMap;
import java.util.Map;

/**
 * Water color for the biomes an Open Terrain Generator preset places under another mod's name.
 *
 * <p>An OTG biome with {@code ReplaceToBiomeName} (RLCraft Dregora's Dead Forest becomes Biomes O' Plenty's
 * {@code dead_forest}) is saved and sent to the client as that other biome. OTG's own color listener only colors
 * biomes in its own namespace, so the preset's {@code WaterColor} is lost there and the water turns plain blue,
 * right next to a river (an OTG biome) that keeps the preset's color. This gives the replaced biome its preset's
 * water color while the player is in an OTG world. A biome that two presets color differently is left alone.
 * Nothing changes without OTG or outside its worlds.
 */
@SideOnly(Side.CLIENT)
public final class OtgReplacedBiomeColors {

    private static final int NONE = 0xFFFFFF;
    private static final String OTG_NAMESPACE = "openterraingenerator";

    private final Method allWorlds;
    private final Method allBiomes;
    private final Method config;
    private final Field replaceTo;
    private final Field waterColor;

    /** Biome name to water color for the current client world; empty outside OTG worlds. */
    private volatile Map<String, Integer> water;
    private volatile WorldClient builtFor;
    /** When an OTG world's map came out empty (OTG's biomes not loaded yet): try again a second later. */
    private volatile long retryAt;

    private OtgReplacedBiomeColors(Method allWorlds, Method allBiomes, Method config, Field replaceTo, Field waterColor) {
        this.allWorlds = allWorlds;
        this.allBiomes = allBiomes;
        this.config = config;
        this.replaceTo = replaceTo;
        this.waterColor = waterColor;
    }

    public static void init() {
        if (!Loader.isModLoaded("openterraingenerator")) {
            return;
        }
        try {
            ClassLoader loader = OtgReplacedBiomeColors.class.getClassLoader();
            Method allWorlds = Class.forName("com.pg85.otg.OTG", false, loader).getMethod("getAllWorlds");
            Method allBiomes = Class.forName("com.pg85.otg.common.LocalWorld", false, loader).getMethod("getAllBiomes");
            Method config = Class.forName("com.pg85.otg.common.LocalBiome", false, loader).getMethod("getBiomeConfig");
            Class<?> biomeConfig = Class.forName("com.pg85.otg.configuration.biome.BiomeConfig", false, loader);
            MinecraftForge.EVENT_BUS.register(new OtgReplacedBiomeColors(allWorlds, allBiomes, config,
                    biomeConfig.getField("replaceToBiomeName"), biomeConfig.getField("waterColor")));
        } catch (ReflectiveOperationException | LinkageError e) {
            BackportCore.LOGGER.warn("OTG replaced biome colors: this OTG version is not supported ({})", e.toString());
        }
    }

    @SubscribeEvent
    public void onWorldLoad(WorldEvent.Load event) {
        if (event.getWorld().isRemote) {
            this.builtFor = null;
        }
    }

    @SubscribeEvent(priority = EventPriority.LOW)
    public void onWaterColor(BiomeEvent.GetWaterColor event) {
        Biome biome = event.getBiome();
        ResourceLocation name = biome == null ? null : biome.getRegistryName();
        if (name == null || OTG_NAMESPACE.equals(name.getNamespace())) {
            return;
        }
        Integer color = colors().get(name.toString());
        if (color != null) {
            event.setNewColor(color);
        }
    }

    private Map<String, Integer> colors() {
        WorldClient world = Minecraft.getMinecraft().world;
        Map<String, Integer> out = this.water;
        if (out != null && this.builtFor == world && (this.retryAt == 0L || System.currentTimeMillis() < this.retryAt)) {
            return out;
        }
        synchronized (this) {
            long now = System.currentTimeMillis();
            if (this.water == null || this.builtFor != world || (this.retryAt != 0L && now >= this.retryAt)) {
                Map<String, Integer> built = build(world);
                boolean otg = world != null && "OTG".equals(world.getWorldType().getName());
                this.retryAt = otg && built.isEmpty() ? now + 1000L : 0L;
                this.water = built;
                this.builtFor = world;
            }
            return this.water;
        }
    }

    private Map<String, Integer> build(WorldClient world) {
        if (world == null || !"OTG".equals(world.getWorldType().getName())) {
            return Collections.emptyMap();
        }
        Map<String, Integer> out = new HashMap<String, Integer>();
        try {
            for (Object localWorld : (Iterable<?>) this.allWorlds.invoke(null)) {
                for (Object localBiome : (Iterable<?>) this.allBiomes.invoke(localWorld)) {
                    Object cfg = localBiome == null ? null : this.config.invoke(localBiome);
                    if (cfg == null) {
                        continue;
                    }
                    Object target = this.replaceTo.get(cfg);
                    int color = this.waterColor.getInt(cfg);
                    if (!(target instanceof String) || ((String) target).isEmpty() || color == NONE) {
                        continue;
                    }
                    String key = new ResourceLocation((String) target).toString();
                    Integer had = out.get(key);
                    // Two presets that disagree: neither wins (-1 marks the conflict, removed below).
                    out.put(key, had == null || had == color ? color : -1);
                }
            }
        } catch (ReflectiveOperationException | RuntimeException | LinkageError e) {
            BackportCore.LOGGER.warn("OTG replaced biome colors: could not read OTG's biomes ({})", e.toString());
            return Collections.emptyMap();
        }
        out.values().removeIf(c -> c < 0);
        return out.isEmpty() ? Collections.<String, Integer>emptyMap() : out;
    }
}
