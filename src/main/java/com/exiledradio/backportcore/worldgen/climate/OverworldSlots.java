package com.exiledradio.backportcore.worldgen.climate;

/**
 * The bands {@code OverworldBiomeBuilder} (1.18 to 26.x) cuts each climate value into, for reading which of its slots
 * a {@link ModernClimate} sample falls in. Every method takes a quantized value ({@link ModernClimate#quantize}).
 *
 * <p>Vanilla searches a tree of parameter boxes for the nearest one. Inside the builder's ranges the boxes tile the
 * space, so the nearest box is the one holding the value, and a value outside every range (past 1 or -1) gets the
 * nearest band at that end, as here. A value exactly on a shared border is in both ranges; vanilla's tree then answers
 * by its search order, which depends on the whole table, and this class takes the lower band. Against Caves &amp;
 * Cliffs' port of the search, {@link #plateau} agreed on all but 30 of 800,000 samples over four seeds, every one of
 * them on a border.
 */
public final class OverworldSlots {

    private OverworldSlots() {
    }

    /** The temperature bands' upper bounds (5 bands, 0 frozen to 4 hot). */
    private static final long[] TEMPERATURES = bounds(-0.45F, -0.15F, 0.2F, 0.55F);
    /** The humidity bands' upper bounds (5 bands, 0 driest to 4 most humid). */
    private static final long[] HUMIDITIES = bounds(-0.35F, -0.1F, 0.1F, 0.3F);
    /** The erosion bands' upper bounds (7 bands, 0 least eroded: peaks; 6 most: swamps). */
    private static final long[] EROSIONS = bounds(-0.78F, -0.375F, -0.2225F, 0.05F, 0.45F, 0.55F);
    /** The continentalness bands' upper bounds: see {@link #MUSHROOM_FIELDS} to {@link #FAR_INLAND}. */
    private static final long[] CONTINENTALNESS = bounds(-1.05F, -0.455F, -0.19F, -0.11F, 0.03F, 0.3F);
    /** The weirdness slices' upper bounds (13 slices, {@code addInlandBiomes}' order). */
    private static final long[] WEIRDNESS = bounds(-0.93333334F, -0.7666667F, -0.56666666F, -0.4F, -0.26666668F,
            -0.05F, 0.05F, 0.26666668F, 0.4F, 0.56666666F, 0.7666667F, 0.93333334F);

    /** Continentalness bands, ocean-most first. */
    public static final int MUSHROOM_FIELDS = 0, DEEP_OCEAN = 1, OCEAN = 2, COAST = 3, NEAR_INLAND = 4, MID_INLAND = 5,
            FAR_INLAND = 6;

    /** The kind of weirdness slice {@code addInlandBiomes} adds there. */
    public enum Slice {
        MID, HIGH, PEAKS, LOW, VALLEY
    }

    /** The slices in order: mid, high, peaks, high, mid, low, valleys, low, mid, high, peaks, high, mid. */
    private static final Slice[] SLICES = {Slice.MID, Slice.HIGH, Slice.PEAKS, Slice.HIGH, Slice.MID, Slice.LOW,
            Slice.VALLEY, Slice.LOW, Slice.MID, Slice.HIGH, Slice.PEAKS, Slice.HIGH, Slice.MID};

    private static long[] bounds(float... upper) {
        long[] out = new long[upper.length];
        for (int i = 0; i < upper.length; i++) {
            out[i] = (long) (upper[i] * 10000.0F);
        }
        return out;
    }

    private static int band(long[] upper, long v) {
        for (int i = 0; i < upper.length; i++) {
            if (v <= upper[i]) {
                return i;
            }
        }
        return upper.length;
    }

    /** @return the temperature band, 0 (frozen) to 4 (hot): the row of the builder's biome tables */
    public static int temperature(long t) {
        return band(TEMPERATURES, t);
    }

    /** @return the humidity band, 0 (driest) to 4 (most humid): the column of the builder's biome tables */
    public static int humidity(long h) {
        return band(HUMIDITIES, h);
    }

    /** @return the erosion band, 0 to 6 */
    public static int erosion(long e) {
        return band(EROSIONS, e);
    }

    /** @return the continentalness band, {@link #MUSHROOM_FIELDS} to {@link #FAR_INLAND} */
    public static int continentalness(long c) {
        return band(CONTINENTALNESS, c);
    }

    /** @return the weirdness slice's index, 0 to 12 */
    public static int sliceIndex(long w) {
        return band(WEIRDNESS, w);
    }

    /** @return the kind of weirdness slice */
    public static Slice slice(long w) {
        return SLICES[sliceIndex(w)];
    }

    /**
     * @return true where the slice's range ends below 0 ({@code weirdness.max() < 0}): the builder then picks the
     *         biome tables' plain biome, elsewhere the variant
     */
    public static boolean negative(long w) {
        return sliceIndex(w) < 6;
    }

    /**
     * Whether a surface sample falls in a plateau slot ({@code pickPlateauBiome}) for its temperature and humidity:
     * high, inland ground that is not peaks or slopes. For temperature bands 1 to 4 (the hot band's plateau biomes are
     * badlands); the frozen band's mid slice puts slopes at far inland, erosion 1, where the others put plateaus.
     */
    public static boolean plateau(long continentalness, long erosion, long weirdness) {
        int c = continentalness(continentalness);
        int e = erosion(erosion);
        switch (slice(weirdness)) {
            case PEAKS:
            case HIGH:
                // addPeaks / addHighSlice: mid to far inland at erosion 2, far inland at erosion 3.
                return (c >= MID_INLAND && e == 2) || (c == FAR_INLAND && e == 3);
            case MID:
                // addMidSlice: far inland at erosion 1 and 2.
                return c == FAR_INLAND && (e == 1 || e == 2);
            default:
                return false;
        }
    }
}
