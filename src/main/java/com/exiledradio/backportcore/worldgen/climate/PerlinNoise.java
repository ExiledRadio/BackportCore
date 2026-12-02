package com.exiledradio.backportcore.worldgen.climate;

/** 1.18's PerlinNoise over a Xoroshiro source: a stack of octaves, each seeded by its name. */
final class PerlinNoise {
    private static final double ROUND_OFF = 3.3554432E7D;
    /** Below this, wrap() is the identity (the floor it takes is 0), with a wide safety margin. */
    private static final double NO_WRAP = 1.0E7D;

    private final double maxValue;
    // The non-null octaves, packed.
    private final ImprovedNoise[] used;
    private final double[] usedAmplitude;
    private final double[] usedInputFactor;
    private final double[] usedValueFactor;

    /** PerlinNoise.create(random, firstOctave, amplitudes). */
    PerlinNoise(Xoroshiro random, int firstOctave, double[] amplitudes) {
        int count = amplitudes.length;
        ImprovedNoise[] levels = new ImprovedNoise[count];
        Xoroshiro.Positional positional = random.forkPositional();
        int n = 0;
        for (int k = 0; k < count; k++) {
            if (amplitudes[k] != 0.0D) {
                levels[k] = new ImprovedNoise(positional.fromHashOf("octave_" + (firstOctave + k)));
                n++;
            }
        }
        double lowestFreqInputFactor = Math.pow(2.0D, (double) firstOctave);
        double lowestFreqValueFactor = Math.pow(2.0D, (double) (count - 1)) / (Math.pow(2.0D, (double) count) - 1.0D);
        this.used = new ImprovedNoise[n];
        this.usedAmplitude = new double[n];
        this.usedInputFactor = new double[n];
        this.usedValueFactor = new double[n];
        double d1 = lowestFreqInputFactor;
        double d2 = lowestFreqValueFactor;
        double edge = 0.0D;
        n = 0;
        for (int i = 0; i < count; i++) {
            if (levels[i] != null) {
                this.used[n] = levels[i];
                this.usedAmplitude[n] = amplitudes[i];
                this.usedInputFactor[n] = d1;
                this.usedValueFactor[n] = d2;
                edge += amplitudes[i] * 2.0D * d2;
                n++;
            }
            d1 *= 2.0D;
            d2 /= 2.0D;
        }
        this.maxValue = edge;
    }

    static double wrap(double v) {
        if (v < NO_WRAP && v > -NO_WRAP) {
            return v;
        }
        double d = v / ROUND_OFF + 0.5D;
        long i = (long) d;
        long floor = d < (double) i ? i - 1L : i;
        return v - (double) floor * ROUND_OFF;
    }

    double getValue(double x, double y, double z) {
        double sum = 0.0D;
        ImprovedNoise[] used = this.used;
        for (int i = 0; i < used.length; i++) {
            double f = this.usedInputFactor[i];
            double v = used[i].noise(wrap(x * f), wrap(y * f), wrap(z * f));
            sum += this.usedAmplitude[i] * v * this.usedValueFactor[i];
        }
        return sum;
    }

    double maxValue() {
        return this.maxValue;
    }
}
