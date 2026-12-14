package com.exiledradio.backportcore.worldgen.pack.density;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;

import java.util.Map;

/** A height counted from 0, from the bottom, from the top or from the sea. */
public final class Anchor {
    private final int from;
    private final int offset;

    private Anchor(int from, int offset) {
        this.from = from;
        this.offset = offset;
    }

    public static Anchor read(JsonElement json) {
        if (json.isJsonPrimitive()) {
            return new Anchor(0, json.getAsInt());
        }
        JsonObject o = json.getAsJsonObject();
        for (Map.Entry<String, JsonElement> e : o.entrySet()) {
            int from = e.getKey().equals("absolute") ? 0 : e.getKey().equals("above_bottom") ? 1 : e.getKey().equals("below_top") ? 2
                    : e.getKey().equals("relative_to_sea_level") ? 3 : -1;
            if (from >= 0) {
                return new Anchor(from, e.getValue().getAsInt());
            }
        }
        throw new IllegalArgumentException("not a height: " + json);
    }

    public int y(int minY, int height, int seaLevel) {
        switch (this.from) {
            case 1:
                return minY + this.offset;
            case 2:
                return minY + height - 1 - this.offset;
            case 3:
                return seaLevel + this.offset;
            default:
                return this.offset;
        }
    }

    String key() {
        return this.from + "@" + this.offset;
    }
}
