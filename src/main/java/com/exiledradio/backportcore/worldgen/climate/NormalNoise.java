package com.exiledradio.backportcore.worldgen.climate;

/** 1.18's NormalNoise: two octave stacks, the second sampled slightly scaled. */
final class NormalNoise {
    private static final double INPUT_FACTOR = 1.0181268882175227D;

    private final PerlinNoise first;
    private final PerlinNoise second;
    private final double valueFactor;

    NormalNoise(Xoroshiro random, int firstOctave, double... amplitudes) {
        this.first = new PerlinNoise(random, firstOctave, amplitudes);
        this.second = new PerlinNoise(random, firstOctave, amplitudes);
        int min = Integer.MAX_VALUE;
        int max = Integer.MIN_VALUE;
        for (int i = 0; i < amplitudes.length; i++) {
            if (amplitudes[i] != 0.0D) {
                min = Math.min(min, i);
                max = Math.max(max, i);
            }
        }
        this.valueFactor = 0.16666666666666666D / (0.1D * (1.0D + 1.0D / (double) (max - min + 1)));
    }

    double getValue(double x, double y, double z) {
        double x2 = x * INPUT_FACTOR;
        double y2 = y * INPUT_FACTOR;
        double z2 = z * INPUT_FACTOR;
        return (this.first.getValue(x, y, z) + this.second.getValue(x2, y2, z2)) * this.valueFactor;
    }
}
