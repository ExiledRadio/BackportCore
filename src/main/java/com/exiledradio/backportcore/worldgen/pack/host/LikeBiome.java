package com.exiledradio.backportcore.worldgen.pack.host;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;

import javax.annotation.Nullable;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;

/** The biome most like another, by their files: for one this game has no number left for. */
final class LikeBiome {
    /** An attribute, its older name under {@code effects}, and how much it counts. */
    private static final Object[][] COLORS = {
            {"visual/fog_color", "fog_color", 1.5D},
            {"visual/sky_color", "sky_color", 1.0D},
            {"visual/water_color", "water_color", 0.5D},
            {null, "grass_color", 0.7D},
            {null, "foliage_color", 0.3D}};
    /** What a color only one of two has counts for. */
    private static final double ONE_ONLY = 0.25D;
    private static final double RAIN = 0.5D;
    private static final double MOB = 0.1D;

    private LikeBiome() {
    }

    /** @param from each biome's file by its id; of equally near ones the first by name */
    @Nullable
    static String find(JsonObject file, Map<String, JsonObject> from) {
        String best = null;
        double least = Double.MAX_VALUE;
        for (Map.Entry<String, JsonObject> e : new TreeMap<String, JsonObject>(from).entrySet()) {
            double d = distance(file, e.getValue());
            if (d < least) {
                least = d;
                best = e.getKey();
            }
        }
        return best;
    }

    static double distance(JsonObject a, JsonObject b) {
        double d = Math.abs(number(a, "temperature", 0.8D) - number(b, "temperature", 0.8D))
                + Math.abs(number(a, "downfall", 0.4D) - number(b, "downfall", 0.4D)) / 2.0D;
        d += WorldBiome.precipitation(a) == WorldBiome.precipitation(b) ? 0.0D : RAIN;
        Looks la = new Looks(a);
        Looks lb = new Looks(b);
        for (Object[] c : COLORS) {
            int ca = la.color((String) c[0], (String) c[1]);
            int cb = lb.color((String) c[0], (String) c[1]);
            double apart = ca == cb ? 0.0D : ca == Looks.NONE || cb == Looks.NONE ? ONE_ONLY : apart(ca, cb);
            d += apart * (Double) c[2];
        }
        Set<String> ma = mobs(a);
        Set<String> mb = mobs(b);
        Set<String> both = new HashSet<String>(ma);
        both.retainAll(mb);
        return d + MOB * (ma.size() + mb.size() - 2 * both.size());
    }

    /** 0 to 1. */
    private static double apart(int a, int b) {
        double r = (a >> 16 & 255) - (b >> 16 & 255);
        double g = (a >> 8 & 255) - (b >> 8 & 255);
        double l = (a & 255) - (b & 255);
        return Math.sqrt((r * r + g * g + l * l) / 3.0D) / 255.0D;
    }

    private static double number(JsonObject o, String key, double other) {
        return o.has(key) ? o.get(key).getAsDouble() : other;
    }

    private static Set<String> mobs(JsonObject file) {
        Set<String> out = new HashSet<String>();
        JsonElement spawners = file.get("spawners");
        if (spawners != null && spawners.isJsonObject()) {
            for (Map.Entry<String, JsonElement> e : spawners.getAsJsonObject().entrySet()) {
                JsonArray list = e.getValue().isJsonArray() ? e.getValue().getAsJsonArray() : new JsonArray();
                for (JsonElement one : list) {
                    JsonElement data = one.getAsJsonObject().has("data") ? one.getAsJsonObject().get("data") : one;
                    if (data.isJsonObject() && data.getAsJsonObject().has("type")) {
                        out.add(data.getAsJsonObject().get("type").getAsString());
                    }
                }
            }
        }
        return out;
    }
}
