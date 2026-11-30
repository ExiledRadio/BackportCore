package com.exiledradio.backportcore.util;

import net.minecraft.world.WorldServer;
import net.minecraft.world.gen.ChunkProviderServer;
import net.minecraftforge.common.DimensionManager;
import net.minecraftforge.fml.common.Loader;
import org.apache.logging.log4j.Level;

/**
 * Who generates the overworld, the nether and the end: the dimension's provider, its biome source and its terrain
 * generator, each with its mod when it is not vanilla's. A backport's biomes or structures missing in a dimension
 * is most often another mod generating it (Biomes O' Plenty's nether, OTG, RTG). Logged when a server has started,
 * one line per dimension, again only when it changes.
 */
public final class WorldGenCheck {

    private static final int[] DIMENSIONS = {0, -1, 1};
    private static final String[] NAMES = {"overworld", "nether", "end"};

    private WorldGenCheck() {
    }

    public static void check() {
        BackportCheck.run("world generation", () -> {
            for (int i = 0; i < DIMENSIONS.length; i++) {
                WorldServer world = DimensionManager.getWorld(DIMENSIONS[i]);
                if (world == null) {
                    continue;
                }
                Object generator = world.getChunkProvider() instanceof ChunkProviderServer
                        ? ((ChunkProviderServer) world.getChunkProvider()).chunkGenerator : null;
                Object[] parts = {world.provider, world.getBiomeProvider(), generator};
                String[] labels = {"provider", "biomes", "terrain"};
                boolean foreign = false;
                StringBuilder line = new StringBuilder(NAMES[i]).append(" generation (world type ")
                        .append(world.getWorldType().getName()).append("): ");
                for (int p = 0; p < parts.length; p++) {
                    if (p > 0) {
                        line.append(", ");
                    }
                    line.append(labels[p]).append(' ');
                    if (parts[p] == null) {
                        line.append("unknown");
                        continue;
                    }
                    Class<?> c = parts[p].getClass();
                    if (ModOwner.isPlatform(c.getName())) {
                        line.append("vanilla ").append(c.getSimpleName());
                    } else {
                        foreign |= !c.getName().startsWith("com.exiledradio.");
                        line.append(c.getName()).append(" (").append(ModOwner.ofClass(c)).append(')');
                    }
                }
                if (!foreign) {
                    line.append(". Nothing to do.");
                } else if (DIMENSIONS[i] == -1 && Loader.isModLoaded("netherupdatebackport")) {
                    line.append(". Another mod generates the nether; Nether Update Backport's biomes.otherMods setting "
                            + "decides whose biomes appear. If the backports' nether biomes or structures are missing, "
                            + "send us this line.");
                } else {
                    line.append(". Another mod generates this dimension. If the backports' biomes or structures are "
                            + "missing there, send us this line.");
                }
                BackportCheck.log(Level.INFO, "worldgen:" + DIMENSIONS[i], line.toString());
            }
        });
    }
}
