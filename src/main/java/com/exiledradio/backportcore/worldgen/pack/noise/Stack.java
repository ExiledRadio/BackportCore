package com.exiledradio.backportcore.worldgen.pack.noise;

import com.exiledradio.backportcore.worldgen.pack.density.Range;
import com.exiledradio.backportcore.worldgen.pack.density.Volume;

import java.util.ArrayList;
import java.util.List;
import java.util.Random;

/** Noises added up, each at its own frequency and strength. */
public final class Stack extends Noise {

    private Noise[] noise;
    private double[] frequency;
    private float[] amplitude;
    private Range range;

    /** Collects the layers. */
    public static final class Builder {
        private final List<Noise> noises = new ArrayList<Noise>();
        private final List<Double> frequencies = new ArrayList<Double>();
        private final List<Float> amplitudes = new ArrayList<Float>();

        public Builder add(Noise noise, double frequency, float amplitude) {
            this.noises.add(noise);
            this.frequencies.add(frequency);
            this.amplitudes.add(amplitude);
            return this;
        }

        Builder addAll(Stack stack, double frequency, float amplitude) {
            for (int i = 0; i < stack.noise.length; i++) {
                this.add(stack.noise[i], stack.frequency[i] * frequency, stack.amplitude[i] * amplitude);
            }
            return this;
        }

        public Stack build() {
            Stack s = new Stack();
            int n = this.noises.size();
            s.noise = this.noises.toArray(new Noise[n]);
            s.frequency = new double[n];
            s.amplitude = new float[n];
            float min = 0.0F;
            float max = 0.0F;
            for (int i = 0; i < n; i++) {
                s.frequency[i] = this.frequencies.get(i);
                s.amplitude[i] = this.amplitudes.get(i);
                Range r = s.noise[i].range();
                float a = s.amplitude[i];
                float p = a == 0.0F ? 0.0F : r.min * a;
                float q = a == 0.0F ? 0.0F : r.max * a;
                min += Math.min(p, q);
                max += Math.max(p, q);
            }
            s.range = Range.of(min, max);
            return s;
        }
    }

    @Override
    public Range range() {
        return this.range;
    }

    @Override
    public float get(double x, double y, double z) {
        float v = 0.0F;
        for (int i = 0; i < this.noise.length; i++) {
            double f = this.frequency[i];
            v += this.amplitude[i] * this.noise[i].get(x * f, y * f, z * f);
        }
        return v;
    }

    @Override
    public float get(double x, double z) {
        float v = 0.0F;
        for (int i = 0; i < this.noise.length; i++) {
            double f = this.frequency[i];
            v += this.amplitude[i] * this.noise[i].get(x * f, z * f);
        }
        return v;
    }

    @Override
    public void addTo(float[] out, Volume v, double xzScale, double yScale, float strength) {
        for (int i = 0; i < this.noise.length; i++) {
            double f = this.frequency[i];
            this.noise[i].addTo(out, v, xzScale * f, yScale * f, strength * this.amplitude[i]);
        }
    }

    /** One of the old terrain noise's three stacks. */
    public static Stack old(Random random, int firstOctave, double smear, double value) {
        int octaves = -firstOctave + 1;
        double factor = 1.0D;
        value /= Math.pow(2.0D, (double) octaves) - 1.0D;
        Builder b = new Builder();
        for (int i = octaves - 1; i >= 0; i--) {
            b.add(new Perlin(random, smear * factor), factor, (float) value);
            factor /= 2.0D;
            value *= 2.0D;
        }
        return b.build();
    }

    /** The range {@link #old} will have. */
    public static Range oldRange(int firstOctave, double smear, double value) {
        int octaves = -firstOctave + 1;
        double factor = 1.0D;
        value /= Math.pow(2.0D, (double) octaves) - 1.0D;
        float min = 0.0F;
        float max = 0.0F;
        for (int i = octaves - 1; i >= 0; i--) {
            Range r = Perlin.range(smear * factor);
            min += r.min * (float) value;
            max += r.max * (float) value;
            factor /= 2.0D;
            value *= 2.0D;
        }
        return Range.of(min, max);
    }

    /** The nether's two biome noises draw all their octaves from one 48-bit source. */
    static Stack nether(Random random, int firstOctave, double[] amplitudes) {
        int octaves = amplitudes.length;
        int zero = -firstOctave;
        if (zero < octaves - 1) {
            throw new IllegalArgumentException("a nether biome noise can't have octaves above 0");
        }
        Perlin[] levels = new Perlin[octaves];
        Perlin first = new Perlin(random);
        if (zero < octaves && amplitudes[zero] != 0.0D) {
            levels[zero] = first;
        }
        for (int i = zero - 1; i >= 0; i--) {
            if (i < octaves && amplitudes[i] != 0.0D) {
                levels[i] = new Perlin(random);
            } else {
                for (int n = 0; n < 262; n++) {
                    random.nextInt();
                }
            }
        }
        double factor = Math.pow(2.0D, (double) -zero);
        double value = Math.pow(2.0D, (double) (octaves - 1)) / (Math.pow(2.0D, (double) octaves) - 1.0D);
        Builder b = new Builder();
        for (int i = 0; i < octaves; i++) {
            if (levels[i] != null) {
                b.add(levels[i], factor, (float) (value * amplitudes[i]));
            }
            factor *= 2.0D;
            value /= 2.0D;
        }
        return b.build();
    }
}
