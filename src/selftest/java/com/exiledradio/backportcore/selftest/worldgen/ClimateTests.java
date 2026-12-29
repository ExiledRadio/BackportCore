package com.exiledradio.backportcore.selftest.worldgen;

import com.exiledradio.backportcore.worldgen.climate.ModernClimate;
import com.exiledradio.backportcore.worldgen.climate.OverworldSlots;

import static com.exiledradio.backportcore.selftest.SelfTestRunner.check;
import static com.exiledradio.backportcore.selftest.SelfTestRunner.then;

/**
 * Core 1.6.0's {@link ModernClimate}: seed 12345's climate at five blocks, exactly as Caves &amp; Cliffs Backport's 1.18
 * terrain core (checked bit for bit against vanilla's router) computes it; and {@link OverworldSlots}' bands.
 */
public final class ClimateTests {

    /** x, z, then temperature, humidity, continentalness, erosion, weirdness: Caves &amp; Cliffs 1.3.0's OverworldNoise. */
    private static final double[][] SEED_12345 = {
            {0, 0, -0.021587423463115298, 0.6721376541084151, -0.3991238799624589, -0.7294018107953409, 0.1569162240932916},
            {1000, -2000, -0.39818249033555686, 0.16714243967259526, -0.7340567518197282, -0.19074160456139616, -0.23844194901932747},
            {-31337, 4096, -0.42493473113421676, -0.2960476361975399, 0.3447642005633025, 0.10922188221925329, 0.30402545277117893},
            {123456, -654320, 0.34000259883915973, -0.11969472101572559, -0.060068617728985335, 0.07759643896395087, 0.012666558461542042},
            {-8, 7, -0.022301512605509485, 0.6755640871242332, -0.40958979287970704, -0.7377497161713052, 0.10656467364279396}};

    private ClimateTests() {
    }

    public static void schedule() {
        then(1, "climate: the noises", world -> noises());
        then(1, "climate: the slots", world -> slots());
    }

    private static void noises() {
        ModernClimate c = ModernClimate.of(12345L);
        double[] v = new double[ModernClimate.VALUES];
        double[] t = new double[ModernClimate.VALUES];
        int exact = 0;
        for (double[] p : SEED_12345) {
            c.sample((int) p[0], (int) p[1], v);
            boolean same = true;
            for (int i = 0; i < ModernClimate.VALUES; i++) {
                same &= Double.doubleToLongBits(v[i]) == Double.doubleToLongBits(p[2 + i]);
            }
            exact += same ? 1 : 0;
            if (!same) {
                check("climate: seed 12345 at " + (int) p[0] + ", " + (int) p[1], false, java.util.Arrays.toString(v));
            }
            c.sampleTerrain((int) p[0], (int) p[1], t);
            check("climate: sampleTerrain's three values are sample's", t[ModernClimate.CONTINENTALNESS] == v[ModernClimate.CONTINENTALNESS]
                    && t[ModernClimate.EROSION] == v[ModernClimate.EROSION] && t[ModernClimate.WEIRDNESS] == v[ModernClimate.WEIRDNESS]);
        }
        check("climate: seed 12345 bit for bit at every block (" + exact + "/" + SEED_12345.length + ")", exact == SEED_12345.length);
        check("climate: of() keeps an instance per seed", ModernClimate.of(12345L) == c && ModernClimate.of(42L).seed == 42L);
        check("climate: quantize casts to float first", ModernClimate.quantize(0.26666668D) == 2666L && ModernClimate.quantize(-0.45D) == -4500L);
    }

    private static void slots() {
        check("climate: temperature bands", OverworldSlots.temperature(-10000) == 0 && OverworldSlots.temperature(-4500) == 0
                && OverworldSlots.temperature(-4499) == 1 && OverworldSlots.temperature(250) == 2 && OverworldSlots.temperature(9999) == 4
                && OverworldSlots.temperature(20000) == 4);
        check("climate: humidity bands", OverworldSlots.humidity(-3600) == 0 && OverworldSlots.humidity(0) == 2
                && OverworldSlots.humidity(6500) == 4);
        check("climate: erosion bands", OverworldSlots.erosion(-9000) == 0 && OverworldSlots.erosion(-3000) == 2
                && OverworldSlots.erosion(0) == 3 && OverworldSlots.erosion(5000) == 5 && OverworldSlots.erosion(9000) == 6);
        check("climate: continentalness bands", OverworldSlots.continentalness(-11000) == OverworldSlots.MUSHROOM_FIELDS
                && OverworldSlots.continentalness(-3000) == OverworldSlots.OCEAN
                && OverworldSlots.continentalness(-1500) == OverworldSlots.COAST
                && OverworldSlots.continentalness(1000) == OverworldSlots.MID_INLAND
                && OverworldSlots.continentalness(12000) == OverworldSlots.FAR_INLAND);
        check("climate: weirdness slices", OverworldSlots.slice(0) == OverworldSlots.Slice.VALLEY
                && OverworldSlots.slice(6000) == OverworldSlots.Slice.PEAKS && OverworldSlots.slice(-5000) == OverworldSlots.Slice.HIGH
                && OverworldSlots.slice(3000) == OverworldSlots.Slice.MID && OverworldSlots.slice(-1000) == OverworldSlots.Slice.LOW
                && OverworldSlots.slice(-11000) == OverworldSlots.Slice.MID && OverworldSlots.negative(-3000) && !OverworldSlots.negative(1000));
        check("climate: plateau slots", OverworldSlots.plateau(1000, -3000, 6000) && OverworldSlots.plateau(5000, 0, -5000)
                && OverworldSlots.plateau(5000, -5000, 3000) && !OverworldSlots.plateau(1000, -3000, 3000)
                && !OverworldSlots.plateau(-1500, -3000, 6000) && !OverworldSlots.plateau(5000, -3000, 0)
                && !OverworldSlots.plateau(5000, -9000, 6000));
    }
}
