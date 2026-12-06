package com.exiledradio.backportcore.compat.dregora;

import javax.annotation.Nullable;

import com.exiledradio.backportcore.worldgen.BiomeOverlay;

import net.minecraft.world.biome.Biome;

/**
 * Where Dregora's blight biomes lie in a world of another world type: one large patch at most per region, laid over
 * the world type's own biomes ({@link BiomeOverlay}). The preset makes them big (BiomeSize 0 in their groups, Abyssal
 * Rift an isle of size 3 in the Grey Abyss): here an Abyssal Rift is about 500 blocks across and a city biome about
 * 900, with ragged edges, and none near spawn. {@link DregoraSites} builds the Brutal Tower and the cities at their
 * centers. Everything comes from the seed, on any thread.
 */
final class DregoraOverlay {
    /** Region size in chunks; a patch and its site stay inside their region. */
    static final int REGION = 112;
    private static final int SIZE = REGION * 16;
    private static final int ABYSSAL_RADIUS = 256;
    private static final int CITY_RADIUS = 448;
    /** Edge raggedness, of the radius. */
    private static final double EDGE = 0.22D;
    private static final int NEAR_SPAWN = 1200;

    /** The patch of one region. */
    static final class Patch {
        final DregoraBiomes.Blight biome;
        final int x;
        final int z;
        final int radius;

        Patch(DregoraBiomes.Blight biome, int x, int z, int radius) {
            this.biome = biome;
            this.x = x;
            this.z = z;
            this.radius = radius;
        }
    }

    private DregoraOverlay() {
    }

    static void register() {
        BiomeOverlay.register(DregoraOverlay::at);
    }

    private static long mix(long z) {
        z = (z ^ (z >>> 33)) * 0xFF51AFD7ED558CCDL;
        z = (z ^ (z >>> 33)) * 0xC4CEB9FE1A85EC53L;
        return z ^ (z >>> 33);
    }

    private static long hash(long seed, int a, int b, long salt) {
        return mix(seed ^ mix(a * 0x9E3779B97F4A7C15L ^ b * 0xC2B2AE3D27D4EB4FL ^ salt));
    }

    /** The region's patch, or null. */
    @Nullable
    static Patch patch(long seed, int rx, int rz) {
        DregoraBiomes.Blight[] all = DregoraBiomes.all();
        if (all.length == 0) {
            return null;
        }
        long h = hash(seed, rx, rz, 0x6C8E9CF570932BD5L);
        int roll = (int) Math.floorMod(h, 100L);
        DregoraBiomes.Blight b;
        int r;
        if (roll < 30) {
            b = all[0];
            r = ABYSSAL_RADIUS;
        } else if (roll < 50) {
            b = all[1];
            r = CITY_RADIUS;
        } else if (roll < 70) {
            b = all[2];
            r = CITY_RADIUS;
        } else if (roll < 90) {
            b = all[3];
            r = CITY_RADIUS;
        } else {
            return null;
        }
        int margin = (int) (r * (1.0D + EDGE)) + 32;
        int span = SIZE - 2 * margin;
        long h2 = mix(h);
        int x = rx * SIZE + margin + (int) Math.floorMod(h2, (long) span);
        int z = rz * SIZE + margin + (int) Math.floorMod(h2 >>> 20, (long) span);
        if ((long) x * x + (long) z * z < (long) (NEAR_SPAWN + margin) * (NEAR_SPAWN + margin)) {
            return null;
        }
        return new Patch(b, x, z, r);
    }

    /** The patch at block x, z (inside its ragged edge), or null. */
    @Nullable
    static Patch patchAt(long seed, int x, int z) {
        Patch p = patch(seed, Math.floorDiv(x, SIZE), Math.floorDiv(z, SIZE));
        if (p == null) {
            return null;
        }
        long dx = x - p.x;
        long dz = z - p.z;
        double max = p.radius * (1.0D + EDGE);
        if (dx * dx + dz * dz > max * max) {
            return null;
        }
        double edge = p.radius * (1.0D + EDGE * noise(seed, x, z));
        return dx * dx + dz * dz <= edge * edge ? p : null;
    }

    @Nullable
    static Biome at(long seed, int x, int z) {
        Patch p = patchAt(seed, x, z);
        return p == null ? null : p.biome;
    }

    @Nullable
    static DregoraBiomes.Blight blight(long seed, int x, int z) {
        Patch p = patchAt(seed, x, z);
        return p == null ? null : p.biome;
    }

    /** Two octaves of value noise in [-1, 1]. */
    private static double noise(long seed, int x, int z) {
        return 0.65D * value(seed, x / 96.0D, z / 96.0D) + 0.35D * value(seed ^ 0x3C6EF372FE94F82BL, x / 32.0D, z / 32.0D);
    }

    private static double value(long seed, double x, double z) {
        int ix = (int) Math.floor(x);
        int iz = (int) Math.floor(z);
        double fx = x - ix;
        double fz = z - iz;
        fx = fx * fx * (3 - 2 * fx);
        fz = fz * fz * (3 - 2 * fz);
        double a = corner(seed, ix, iz);
        double b = corner(seed, ix + 1, iz);
        double c = corner(seed, ix, iz + 1);
        double d = corner(seed, ix + 1, iz + 1);
        return a + (b - a) * fx + (c - a) * fz + (a - b - c + d) * fx * fz;
    }

    private static double corner(long seed, int x, int z) {
        return (hash(seed, x, z, 0x1B873593L) >>> 11) * 0x1.0p-53 * 2.0D - 1.0D;
    }
}
