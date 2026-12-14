package com.exiledradio.backportcore.worldgen.pack.host;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;

import javax.annotation.Nullable;
import java.util.Map;

/**
 * What a biome's or a dimension type's file says of how it looks and sounds, whichever version wrote it: 26.x's
 * {@code attributes}, or the {@code effects} of 1.16 to 1.21.10.
 */
public final class Looks {
    /** Not given. */
    public static final int NONE = -1;

    private final JsonObject file;
    private final JsonObject attributes;
    private final JsonObject effects;

    public Looks(JsonObject file) {
        this.file = file;
        this.attributes = object(file, "attributes");
        this.effects = object(file, "effects");
    }

    /** Whether its file is of 1.21.11 or later. */
    public boolean modern() {
        return this.file.has("attributes") || this.file.has("timelines") || this.file.has("has_fixed_time");
    }

    private static JsonObject object(JsonObject in, String key) {
        JsonElement e = in.get(key);
        return e != null && e.isJsonObject() ? e.getAsJsonObject() : new JsonObject();
    }

    /** An attribute's value, its modifier left aside; by its short name, {@code visual/sky_color}. */
    @Nullable
    public JsonElement attribute(String name) {
        for (Map.Entry<String, JsonElement> e : this.attributes.entrySet()) {
            String key = e.getKey();
            if (key.equals(name) || key.equals("minecraft:" + name)) {
                JsonElement v = e.getValue();
                if (v.isJsonObject() && v.getAsJsonObject().has("argument")) {
                    return v.getAsJsonObject().get("argument");
                }
                return v;
            }
        }
        return null;
    }

    /** How an attribute's value joins the one under it: {@code override}, {@code multiply}, {@code add}, ... */
    public String modifier(String name) {
        for (String key : new String[] {name, "minecraft:" + name}) {
            JsonElement v = this.attributes.get(key);
            if (v != null && v.isJsonObject() && v.getAsJsonObject().has("modifier")) {
                return v.getAsJsonObject().get("modifier").getAsString();
            }
        }
        return "override";
    }

    @Nullable
    public JsonElement effect(String name) {
        return this.effects.get(name);
    }

    /** A color by its attribute's name, or by its name under {@code effects}; {@link #NONE} without one. */
    public int color(@Nullable String attribute, String effect) {
        JsonElement e = attribute == null ? null : this.attribute(attribute);
        if (e == null) {
            e = this.effects.get(effect);
        }
        return e == null ? NONE : color(e);
    }

    /** {@code "#rrggbb"}, {@code "#aarrggbb"}, a number, or three or four fractions; alpha dropped. */
    static int color(JsonElement e) {
        if (e.isJsonArray()) {
            int out = 0;
            for (int i = 0; i < 3; i++) {
                out = out << 8 | Math.max(0, Math.min(255, (int) (e.getAsJsonArray().get(i).getAsFloat() * 255.0F)));
            }
            return out;
        }
        if (!e.isJsonPrimitive()) {
            return NONE;
        }
        if (e.getAsJsonPrimitive().isNumber()) {
            return e.getAsInt() & 0xFFFFFF;
        }
        String s = e.getAsString();
        try {
            return (int) Long.parseLong(s.startsWith("#") ? s.substring(1) : s, 16) & 0xFFFFFF;
        } catch (NumberFormatException ex) {
            return NONE;
        }
    }

    /** An attribute's number, joined as its modifier says to {@code other}, the one under it. */
    public float number(String attribute, float other) {
        JsonElement e = this.attribute(attribute);
        String modifier = this.modifier(attribute);
        float[] by = e == null ? null : Attributes.argument(e, modifier);
        return by == null || by.length > 2 ? other : Attributes.join(modifier, new float[] {other}, by)[0];
    }

    /** {@link #color(String, String)} joined to {@code under}, the color under it, where the attribute has a modifier. */
    public int color(String attribute, String effect, int under) {
        String modifier = this.modifier(attribute);
        if (under == NONE || modifier.equals("override")) {
            return this.color(attribute, effect);
        }
        float[] by = Attributes.argument(this.attribute(attribute), modifier);
        return by == null ? NONE : Attributes.rgb(Attributes.join(modifier, Attributes.rgba(under | 0xFF000000), by));
    }

    /** A yes or no: an attribute, else the file's own older field, else {@code other}. */
    public boolean yes(@Nullable String attribute, @Nullable String field, boolean other) {
        JsonElement e = attribute == null ? null : this.attribute(attribute);
        if (e == null && field != null) {
            e = this.file.get(field);
        }
        return e == null || !e.isJsonPrimitive() ? other
                : attribute == null ? e.getAsBoolean() : Attributes.join(this.modifier(attribute), other, e.getAsBoolean());
    }
}
