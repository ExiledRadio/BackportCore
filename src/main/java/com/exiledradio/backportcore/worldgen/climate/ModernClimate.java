package com.exiledradio.backportcore.worldgen.climate;

import java.util.LinkedHashMap;
import java.util.Map;

/**
 * The overworld's climate from 1.18 on, for a world seed: the five 2D values {@code MultiNoiseBiomeSource} picks a
 * surface biome by (temperature, humidity, continentalness, erosion, weirdness), bit for bit as 1.18.2 to 26.x's noise
 * router computes them ({@code NoiseRouterData}: each is a {@code shifted_noise} of its {@code NormalNoise} at a
 * quarter of the block coordinates, offset by the {@code offset} noise). The sixth value, depth, needs the terrain's
 * offset spline and is not here: at the surface it is near 0, and {@link OverworldSlots} reads the surface slots.
 *
 * <p>For a backport that places a modern biome on 1.12.2's own biome layers and wants vanilla's patches: sample the
 * climate where the layer is and ask {@link OverworldSlots} which of {@code OverworldBiomeBuilder}'s slots it falls in.
 * Caves &amp; Cliffs Backport's 1.18 terrain has its own copy of the same noises (with the rest of the router).
 *
 * <pre>{@code
 * ModernClimate c = ModernClimate.of(world.getSeed());
 * double[] v = new double[ModernClimate.VALUES];
 * c.sample(x, z, v);   // block coordinates; vanilla samples each quart's corner (qx << 2, qz << 2)
 * long e = ModernClimate.quantize(v[ModernClimate.EROSION]);
 * }</pre>
 *
 * <p>Immutable after construction and safe to share between threads. Making one hashes a few names and builds a
 * dozen permutation tables (well under a millisecond); {@link #of} keeps the last few seeds' instances.
 */
public final class ModernClimate {

    /** Indexes into {@link #sample}'s array, in Mojang's {@code Climate.TargetPoint} order without depth. */
    public static final int TEMPERATURE = 0, HUMIDITY = 1, CONTINENTALNESS = 2, EROSION = 3, WEIRDNESS = 4;
    /** The array length {@link #sample} fills. */
    public static final int VALUES = 5;

    public final long seed;
    private final NormalNoise shift;
    private final NormalNoise temperature;
    private final NormalNoise vegetation;
    private final NormalNoise continentalness;
    private final NormalNoise erosion;
    private final NormalNoise ridge;

    /** By seed, the most recently asked last. */
    private static final Map<Long, ModernClimate> RECENT = new LinkedHashMap<Long, ModernClimate>(8, 0.75F, true);
    private static final int KEEP = 4;

    public ModernClimate(long seed) {
        this.seed = seed;
        // RandomState: the noises' random is the world seed's Xoroshiro, forked; each noise from the hash of its id.
        Xoroshiro.Positional positional = Xoroshiro.ofSeed(seed).forkPositional();
        // NoiseData's parameters (1.18 to 26.x; "normal" biomes, not large).
        this.shift = noise(positional, "offset", -3, 1, 1, 1, 0);
        this.temperature = noise(positional, "temperature", -10, 1.5, 0, 1, 0, 0, 0);
        this.vegetation = noise(positional, "vegetation", -8, 1, 1, 0, 0, 0, 0);
        this.continentalness = noise(positional, "continentalness", -9, 1, 1, 2, 2, 2, 1, 1, 1, 1);
        this.erosion = noise(positional, "erosion", -9, 1, 1, 0, 1, 1);
        this.ridge = noise(positional, "ridge", -7, 1, 2, 1, 0, 0, 0);
    }

    /** @return the climate of a seed, kept for the last few seeds asked */
    public static ModernClimate of(long seed) {
        synchronized (RECENT) {
            ModernClimate c = RECENT.get(seed);
            if (c == null) {
                c = new ModernClimate(seed);
                RECENT.put(seed, c);
                if (RECENT.size() > KEEP) {
                    RECENT.remove(RECENT.keySet().iterator().next());
                }
            }
            return c;
        }
    }

    private static NormalNoise noise(Xoroshiro.Positional positional, String name, int firstOctave, double... amplitudes) {
        return new NormalNoise(positional.fromHashOf("minecraft:" + name), firstOctave, amplitudes);
    }

    /**
     * Fills {@code out} ({@link #VALUES} long) with the climate at a block column: what vanilla's {@code Climate.Sampler}
     * reads there, before the cast to float.
     */
    public void sample(int x, int z, double[] out) {
        double sx = shiftX(x, z);
        double sz = shiftZ(x, z);
        out[TEMPERATURE] = shifted(this.temperature, x, z, sx, sz);
        out[HUMIDITY] = shifted(this.vegetation, x, z, sx, sz);
        out[CONTINENTALNESS] = shifted(this.continentalness, x, z, sx, sz);
        out[EROSION] = shifted(this.erosion, x, z, sx, sz);
        out[WEIRDNESS] = shifted(this.ridge, x, z, sx, sz);
    }

    /** Fills {@code out} with continentalness, erosion and weirdness only (the others left as they are): cheaper. */
    public void sampleTerrain(int x, int z, double[] out) {
        double sx = shiftX(x, z);
        double sz = shiftZ(x, z);
        out[CONTINENTALNESS] = shifted(this.continentalness, x, z, sx, sz);
        out[EROSION] = shifted(this.erosion, x, z, sx, sz);
        out[WEIRDNESS] = shifted(this.ridge, x, z, sx, sz);
    }

    /** {@code shift_x}: the offset noise at a quarter of the block coordinates, times 4. */
    private double shiftX(int x, int z) {
        return this.shift.getValue((double) x * 0.25D, 0.0D, (double) z * 0.25D) * 4.0D;
    }

    /** {@code shift_z}: the same noise with its axes turned. */
    private double shiftZ(int x, int z) {
        return this.shift.getValue((double) z * 0.25D, (double) x * 0.25D, 0.0D) * 4.0D;
    }

    /** {@code shifted_noise} with xz scale 0.25 and y scale 0. */
    private static double shifted(NormalNoise noise, int x, int z, double shiftX, double shiftZ) {
        return noise.getValue((double) x * 0.25D + shiftX, 0.0D, (double) z * 0.25D + shiftZ);
    }

    /** {@code Climate.quantizeCoord} after the sampler's cast to float: {@code (long) ((float) v * 10000)}. */
    public static long quantize(double v) {
        return (long) ((float) v * 10000.0F);
    }
}
