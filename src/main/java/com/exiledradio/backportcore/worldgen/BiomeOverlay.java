package com.exiledradio.backportcore.worldgen;

import java.util.Arrays;

import javax.annotation.Nullable;

import net.minecraft.world.biome.Biome;

/**
 * Biomes laid over a world type's own at chosen places, by block x, z and the world's seed: a pack's set pieces (RLCraft
 * Dregora's blight biomes, {@code compat.dregora}) in Caves &amp; Cliffs' 1.18 terrain, which asks here before its own
 * modded biomes. A source answers fast and from the seed alone (any thread), or null where it lays nothing.
 */
public final class BiomeOverlay {
    /** One overlay. */
    public interface Source {
        @Nullable
        Biome at(long seed, int x, int z);
    }

    private static volatile Source[] sources = new Source[0];

    private BiomeOverlay() {
    }

    public static synchronized void register(Source source) {
        Source[] s = Arrays.copyOf(sources, sources.length + 1);
        s[s.length - 1] = source;
        sources = s;
    }

    /** Whether any overlay is registered. */
    public static boolean any() {
        return sources.length > 0;
    }

    /** The overlaid biome at block x, z, or null. */
    @Nullable
    public static Biome at(long seed, int x, int z) {
        for (Source s : sources) {
            Biome b = s.at(seed, x, z);
            if (b != null) {
                return b;
            }
        }
        return null;
    }
}
