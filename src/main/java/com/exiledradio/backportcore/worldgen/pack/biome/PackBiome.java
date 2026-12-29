package com.exiledradio.backportcore.worldgen.pack.biome;

import com.exiledradio.backportcore.worldgen.pack.noise.ModernMath;
import com.exiledradio.backportcore.worldgen.pack.noise.Noise;
import com.exiledradio.backportcore.worldgen.pack.noise.Rng;
import com.exiledradio.backportcore.worldgen.pack.noise.Simplex;
import com.exiledradio.backportcore.worldgen.pack.noise.Stack;
import com.google.gson.JsonObject;

/** A file of {@code worldgen/biome}, as terrain and features need it. */
public final class PackBiome {
    private static final Noise HEAT = new Simplex(new Rng.Decor(new Rng.Legacy(1234L)), true);
    private static final Noise INFO = new Simplex(new Rng.Decor(new Rng.Legacy(2345L)), true);
    private static final Noise FROZEN;

    static {
        Rng r = new Rng.Decor(new Rng.Legacy(3456L));
        FROZEN = new Stack.Builder().add(new Simplex(r, true), 1.0D, 0.14285715F).add(new Simplex(r, true), 0.5D, 0.2857143F)
                .add(new Simplex(r, true), 0.25D, 0.5714286F).build();
    }

    public final String id;
    public final JsonObject json;
    public final float temperature;
    public final float downfall;
    public final boolean precipitation;
    private final boolean frozen;
    /** Its place among the biomes of its world; for sets and arrays. */
    public final int index;

    public PackBiome(String id, JsonObject json, int index) {
        this.id = id;
        this.json = json;
        this.index = index;
        this.temperature = json.get("temperature").getAsFloat();
        this.downfall = json.has("downfall") ? json.get("downfall").getAsFloat() : 0.0F;
        // Versions before 1.19.4 named the kind instead.
        this.precipitation = json.has("has_precipitation") ? json.get("has_precipitation").getAsBoolean()
                : !json.has("precipitation") || !"none".equals(json.get("precipitation").getAsString());
        this.frozen = json.has("temperature_modifier") && "frozen".equals(json.get("temperature_modifier").getAsString());
    }

    /** The noise the older random patches of plants listen to. */
    public static Noise info() {
        return INFO;
    }

    public float temperatureAt(int x, int y, int z, int seaLevel) {
        float t = this.temperature;
        if (this.frozen) {
            double patches = (double) (FROZEN.get((double) x * 0.05D, (double) z * 0.05D) * 7.0F) + (double) INFO.get((double) x * 0.2D, (double) z * 0.2D);
            if (patches < 0.3D && (double) INFO.get((double) x * 0.09D, (double) z * 0.09D) < 0.8D) {
                t = 0.2F;
            }
        }
        int snow = seaLevel + 17;
        if (y > snow) {
            float v = HEAT.get((double) ((float) x / 8.0F), (double) ((float) z / 8.0F)) * 8.0F;
            return t - (v + (float) y - (float) snow) * 0.05F / 40.0F;
        }
        return t;
    }

    public boolean cold(int x, int y, int z, int seaLevel) {
        return !(this.temperatureAt(x, y, z, seaLevel) >= 0.15F);
    }

    /** Whether snow falls here, light and ground aside. */
    public boolean snowy(int x, int y, int z, int seaLevel) {
        return this.precipitation && this.cold(x, y, z, seaLevel);
    }

    static int clampQuart(int y, int min, int size) {
        return ModernMath.clamp(y - min, 0, size - 1);
    }

    @Override
    public String toString() {
        return this.id;
    }
}
