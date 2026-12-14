package com.exiledradio.backportcore.worldgen.pack.biome;

import com.exiledradio.backportcore.worldgen.pack.density.Ctx;
import com.exiledradio.backportcore.worldgen.pack.density.Fn;
import com.exiledradio.backportcore.worldgen.pack.density.Sampler;
import com.exiledradio.backportcore.worldgen.pack.density.Volume;
import com.exiledradio.backportcore.worldgen.pack.gen.Seeds;

/** The six numbers biomes are chosen by: temperature, vegetation, continents, erosion, depth, ridges. */
public final class Climate {
    static final int EROSION = 3;
    private final Sampler[] samplers = new Sampler[6];

    public Climate(Seeds seeds, Fn[] router) {
        for (int i = 0; i < 6; i++) {
            this.samplers[i] = seeds.sampler(router[i]);
        }
    }

    static long quantize(float v) {
        return (long) (v * 10000.0F);
    }

    float at(int which, Ctx c, int x, int y, int z) {
        return this.samplers[which].at(c, x, y, z);
    }

    void at(Ctx c, int x, int y, int z, long[] out) {
        for (int i = 0; i < 6; i++) {
            out[i] = quantize(this.samplers[i].at(c, x, y, z));
        }
        out[6] = 0L;
    }

    float[][] fill(Ctx c, Volume v) {
        float[][] out = new float[6][v.size];
        for (int i = 0; i < 6; i++) {
            this.samplers[i].fill(c, out[i], v);
        }
        return out;
    }
}
