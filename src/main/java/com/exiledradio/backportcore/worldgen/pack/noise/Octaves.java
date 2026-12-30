package com.exiledradio.backportcore.worldgen.pack.noise;

import com.exiledradio.backportcore.worldgen.pack.density.Range;
import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;

import java.util.Arrays;

/**
 * A file of {@code worldgen/noise}: how many octaves, how strong. Read in today's form ({@code base_octave},
 * {@code octave_count}) and in the one of 1.16 to 26.2 ({@code firstOctave}, {@code amplitudes}), which is turned into
 * today's the way the game turned its own.
 */
public final class Octaves {

    /** What the second of the two layers of an octave is squeezed by. */
    private static final double SECOND = 1.0181268882175227D;
    private static final double THIRD = 0.3333333333333333D;

    private final double baseAmplitude;
    private final int baseOctave;
    private final double[] modifiers;
    private final double[] amplitudes;
    private final double factor;
    private final Range range;

    private Octaves(double baseAmplitude, int baseOctave, double[] modifiers, boolean normalize, boolean legacy) {
        this.baseAmplitude = baseAmplitude;
        this.baseOctave = baseOctave;
        this.modifiers = modifiers;
        this.amplitudes = amplitudes(baseAmplitude, modifiers, normalize);
        double target = sum(this.amplitudes);
        double factor = factor(target, this.amplitudes);
        if (legacy && factor != 0.0D) {
            double old = oldFactor(baseAmplitude, modifiers);
            target *= old / factor;
            factor = old;
        }
        this.factor = factor;
        this.range = Range.symmetric((float) (target * THIRD * 6.0D));
    }

    public static Octaves read(JsonObject json) {
        if (json.has("firstOctave")) {
            JsonArray list = json.getAsJsonArray("amplitudes");
            double[] modifiers = doubles(list);
            double[] alone = amplitudes(1.0D, modifiers, true);
            double factor = factor(sum(alone), alone);
            double base = factor == 0.0D ? 1.0D : oldFactor(1.0D, modifiers) / factor;
            return new Octaves(base, json.get("firstOctave").getAsInt(), modifiers, true, false);
        }
        int count = json.has("octave_count") ? json.get("octave_count").getAsInt() : 1;
        double[] modifiers = json.has("amplitude_modifiers") ? doubles(json.getAsJsonArray("amplitude_modifiers")) : new double[0];
        if (modifiers.length == 0) {
            modifiers = new double[count];
            Arrays.fill(modifiers, 1.0D);
        } else if (modifiers.length != count) {
            throw new IllegalArgumentException("amplitude_modifiers had size " + modifiers.length + ", but octave_count was " + count);
        }
        JsonElement normalize = json.get("normalize");
        boolean legacy = normalize != null && "legacy".equals(normalize.getAsString());
        return new Octaves(json.has("base_amplitude") ? json.get("base_amplitude").getAsDouble() : 1.0D, json.get("base_octave").getAsInt(),
                modifiers, legacy || normalize == null || normalize.getAsBoolean(), legacy);
    }

    private static double[] doubles(JsonArray list) {
        double[] out = new double[list.size()];
        for (int i = 0; i < out.length; i++) {
            out[i] = list.get(i).getAsDouble();
        }
        return out;
    }

    /** The strength of each octave; 0 for one that is left out. */
    private static double[] amplitudes(double base, double[] modifiers, boolean normalize) {
        int n = modifiers.length;
        double amplitude = base;
        if (normalize) {
            amplitude = base * (Math.pow(0.5D, (double) -(n - 1)) / (Math.pow(0.5D, (double) -n) - 1.0D));
        }
        double[] out = new double[n];
        for (int i = 0; i < n; i++) {
            out[i] = amplitude * modifiers[i];
            amplitude *= 0.5D;
        }
        return out;
    }

    /** The sum as a stream of doubles adds it: with the error carried along. */
    private static double sum(double[] values) {
        return Arrays.stream(values).filter(v -> v != 0.0D).map(Math::abs).sum();
    }

    private static double factor(double target, double[] amplitudes) {
        double variance = 0.0D;
        for (double a : amplitudes) {
            if (a != 0.0D) {
                double d = Perlin.DEVIATION * Math.abs(a);
                variance += d * d;
            }
        }
        double deviation = Math.sqrt(variance);
        return deviation == 0.0D ? 0.0D : target * THIRD / (deviation * Math.sqrt(2.0D));
    }

    private static double oldFactor(double base, double[] modifiers) {
        int min = Integer.MAX_VALUE;
        int max = Integer.MIN_VALUE;
        for (int i = 0; i < modifiers.length; i++) {
            if (modifiers[i] != 0.0D) {
                min = Math.min(min, i);
                max = Math.max(max, i);
            }
        }
        return base * 0.5D * THIRD / (0.1D * (1.0D + 1.0D / (double) (max - min + 1)));
    }

    public Range range() {
        return this.range;
    }

    public Noise create(Rng random) {
        Rng.Positional first = random.positional();
        Rng.Positional second = random.positional();
        Stack.Builder b = new Stack.Builder();
        double frequency = Math.pow(2.0D, (double) this.baseOctave);
        for (int i = 0; i < this.modifiers.length; i++) {
            if (this.modifiers[i] != 0.0D) {
                String seed = "octave_" + (this.baseOctave + i);
                float value = (float) (this.factor * this.amplitudes[i]);
                b.add(new Perlin(first.named(seed)), frequency, value);
                b.add(new Perlin(second.named(seed)), frequency * SECOND, value);
            }
            frequency *= 2.0D;
        }
        return b.build();
    }

    /** The nether's temperature and vegetation, which kept the way they were made before 1.18. */
    public Noise createNether(Rng random) {
        Stack first = Stack.nether(random, this.baseOctave, this.modifiers);
        Stack second = Stack.nether(random, this.baseOctave, this.modifiers);
        float value = (float) (this.factor * this.baseAmplitude);
        return new Stack.Builder().addAll(first, 1.0D, value).addAll(second, SECOND, value).build();
    }
}
