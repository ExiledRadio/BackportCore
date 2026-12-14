package com.exiledradio.backportcore.worldgen.pack.host;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;

import javax.annotation.Nullable;

/** How 26.x joins an environment attribute's value to the one under it ({@code AttributeModifier}). */
final class Attributes {
    private Attributes() {
    }

    /** A color as red, green, blue and alpha, 0 to 1. */
    static float[] rgba(int argb) {
        return new float[] {(argb >> 16 & 255) / 255.0F, (argb >> 8 & 255) / 255.0F, (argb & 255) / 255.0F, (argb >>> 24) / 255.0F};
    }

    static int rgb(float[] color) {
        int out = 0;
        for (int i = 0; i < 3; i++) {
            out = out << 8 | Math.max(0, Math.min(255, Math.round(color[i] * 255.0F)));
        }
        return out;
    }

    /**
     * An argument as numbers: one, a number and its alpha, a color's four, or a blend to gray's two. Null for what has no
     * in between.
     */
    @Nullable
    static float[] argument(JsonElement e, String modifier) {
        if (e.isJsonObject()) {
            JsonObject o = e.getAsJsonObject();
            if (o.has("brightness") && o.has("factor")) {
                return new float[] {o.get("brightness").getAsFloat(), o.get("factor").getAsFloat()};
            }
            if (o.has("value") && o.get("value").isJsonPrimitive() && o.get("value").getAsJsonPrimitive().isNumber()) {
                return new float[] {o.get("value").getAsFloat(), o.has("alpha") ? o.get("alpha").getAsFloat() : 1.0F};
            }
            return null;
        }
        if (e.isJsonArray()) {
            JsonArray a = e.getAsJsonArray();
            if (a.size() != 3 && a.size() != 4) {
                return null;
            }
            float[] out = {0.0F, 0.0F, 0.0F, 1.0F};
            for (int i = 0; i < a.size(); i++) {
                if (!a.get(i).isJsonPrimitive() || !a.get(i).getAsJsonPrimitive().isNumber()) {
                    return null;
                }
                out[i] = a.get(i).getAsFloat();
            }
            return out;
        }
        if (e.getAsJsonPrimitive().isNumber()) {
            return modifier.equals("alpha_blend") ? new float[] {e.getAsFloat(), 1.0F} : new float[] {e.getAsFloat()};
        }
        String s = e.getAsString();
        if (!e.getAsJsonPrimitive().isString() || !s.startsWith("#") || s.length() != 7 && s.length() != 9) {
            return null;
        }
        try {
            long v = Long.parseLong(s.substring(1), 16);
            return rgba((int) (s.length() == 7 ? v | 0xFF000000L : v));
        } catch (NumberFormatException ex) {
            return null;
        }
    }

    static float[] join(String modifier, float[] base, float[] by) {
        if (base.length == 1) {
            float a = base[0];
            float b = by[0];
            switch (modifier) {
                case "add":
                    return new float[] {a + b};
                case "subtract":
                    return new float[] {a - b};
                case "multiply":
                    return new float[] {a * b};
                case "minimum":
                    return new float[] {Math.min(a, b)};
                case "maximum":
                    return new float[] {Math.max(a, b)};
                case "alpha_blend":
                    return new float[] {a + (by.length > 1 ? by[1] : 1.0F) * (b - a)};
                default:
                    return by;
            }
        }
        float[] out = base.clone();
        if (modifier.equals("blend_to_gray")) {
            float gray = (base[0] * 0.3F + base[1] * 0.59F + base[2] * 0.11F) * by[0];
            for (int i = 0; i < 3; i++) {
                out[i] = base[i] + by[1] * (Math.max(0.0F, Math.min(1.0F, gray)) - base[i]);
            }
            return out;
        }
        if (by.length != 4) {
            // A number where a color goes: the color it spells.
            by = by.length == 1 ? rgba((int) by[0] | 0xFF000000) : base;
        }
        switch (modifier) {
            case "add":
            case "subtract":
                for (int i = 0; i < 3; i++) {
                    out[i] = Math.max(0.0F, Math.min(1.0F, modifier.equals("add") ? base[i] + by[i] : base[i] - by[i]));
                }
                return out;
            case "multiply":
                for (int i = 0; i < 4; i++) {
                    out[i] = base[i] * by[i];
                }
                return out;
            case "alpha_blend":
                float alpha = by[3] + base[3] * (1.0F - by[3]);
                for (int i = 0; i < 3; i++) {
                    out[i] = alpha <= 0.0F ? 0.0F : (by[i] * by[3] + base[i] * base[3] * (1.0F - by[3])) / alpha;
                }
                out[3] = alpha;
                return out;
            default:
                return by;
        }
    }

    static boolean join(String modifier, boolean a, boolean b) {
        switch (modifier) {
            case "and":
                return a && b;
            case "nand":
                return !(a && b);
            case "or":
                return a || b;
            case "nor":
                return !(a || b);
            case "xor":
                return a ^ b;
            case "xnor":
                return a == b;
            default:
                return b;
        }
    }
}
