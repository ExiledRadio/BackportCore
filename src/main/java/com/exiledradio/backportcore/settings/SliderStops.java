package com.exiledradio.backportcore.settings;

import java.util.ArrayList;
import java.util.List;

/**
 * A slider that stops at a list of values spread evenly along it, so its scale can be finer at one end (the Biome
 * Weights page: hundredths below 0.25, quarters above 1). A value between two stops, typed in the config file, sits
 * between them on the slider.
 */
public final class SliderStops {

    private SliderStops() {
    }

    /**
     * @param bounds where each part of the scale starts and ends, ascending
     * @param perUnit for each part, how many stops per 1 (100: steps of 0.01)
     * @return every stop, ascending, each the exact decimal ({@code k / perUnit})
     */
    public static double[] of(double[] bounds, int[] perUnit) {
        List<Double> out = new ArrayList<Double>();
        out.add(bounds[0]);
        for (int part = 0; part < perUnit.length; part++) {
            long from = Math.round(bounds[part] * perUnit[part]);
            long to = Math.round(bounds[part + 1] * perUnit[part]);
            for (long k = from + 1; k <= to; k++) {
                out.add(k / (double) perUnit[part]);
            }
        }
        double[] a = new double[out.size()];
        for (int i = 0; i < a.length; i++) {
            a[i] = out.get(i);
        }
        return a;
    }

    /** @return the stop nearest a place along the slider, 0 to 1 */
    public static double value(double[] stops, double fraction) {
        double f = fraction < 0.0D ? 0.0D : fraction > 1.0D ? 1.0D : fraction;
        return stops[(int) Math.round(f * (stops.length - 1))];
    }

    /** @return where a value sits along the slider, 0 to 1: at its stop, or between the two around it */
    public static double fraction(double[] stops, double v) {
        int last = stops.length - 1;
        if (!(v > stops[0])) {
            return 0.0D;
        }
        if (v >= stops[last]) {
            return 1.0D;
        }
        int i = 0;
        while (stops[i + 1] < v) {
            i++;
        }
        return (i + (v - stops[i]) / (stops[i + 1] - stops[i])) / last;
    }
}
