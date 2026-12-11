package com.exiledradio.backportcore.enchantment;

import com.exiledradio.backportcore.loot.ModernLoot;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;

import net.minecraft.util.math.MathHelper;

import javax.annotation.Nullable;
import java.util.Random;

/**
 * 1.21's level-based values ({@code constant}, {@code linear}, {@code clamped}, {@code fraction},
 * {@code levels_squared}, {@code lookup}, {@code exponent}; a bare number is a constant), and the number providers an
 * enchantment's effects use, with {@code enchantment_level} read at the effect's level.
 *
 * @since 1.9.0
 */
public final class LevelBased {

    private LevelBased() {
    }

    /** @return the value at this level; the fallback for a missing value */
    public static float value(@Nullable JsonElement e, int level, float fallback) {
        if (e == null || e.isJsonNull()) {
            return fallback;
        }
        if (e.isJsonPrimitive()) {
            return e.getAsFloat();
        }
        if (!e.isJsonObject()) {
            return fallback;
        }
        JsonObject o = e.getAsJsonObject();
        String type = ModernLoot.name(ModernLoot.string(o, "type", o.has("base") ? "linear" : "constant"));
        switch (type) {
            case "linear":
                return value(o.get("base"), level, 0.0F) + value(o.get("per_level_above_first"), level, 0.0F) * (level - 1);
            case "clamped": {
                float v = value(o.get("value"), level, 0.0F);
                float min = value(o.get("min"), level, -Float.MAX_VALUE);
                float max = value(o.get("max"), level, Float.MAX_VALUE);
                return max < min ? min : MathHelper.clamp(v, min, max);
            }
            case "fraction": {
                float d = value(o.get("denominator"), level, 1.0F);
                return d == 0.0F ? 0.0F : value(o.get("numerator"), level, 0.0F) / d;
            }
            case "levels_squared":
                return level * level + value(o.get("added"), level, 0.0F);
            case "lookup": {
                JsonArray values = o.has("values") && o.get("values").isJsonArray() ? o.getAsJsonArray("values") : new JsonArray();
                return level >= 1 && level <= values.size() ? values.get(level - 1).getAsFloat() : value(o.get("fallback"), level, 0.0F);
            }
            case "exponent":
                return (float) Math.pow(value(o.get("base"), level, 1.0F), value(o.get("power"), level, 1.0F));
            default:
                return value(o.get("value"), level, fallback);
        }
    }

    /**
     * A number provider (a loot table's numbers) at an enchantment's level: {@code enchantment_level} reads its
     * {@code amount} at the level, the rest as loot tables read them.
     */
    public static float number(@Nullable JsonElement e, int level, Random random, float fallback) {
        if (e == null || e.isJsonNull()) {
            return fallback;
        }
        if (e.isJsonPrimitive()) {
            return e.getAsFloat();
        }
        if (!e.isJsonObject()) {
            return fallback;
        }
        JsonObject o = e.getAsJsonObject();
        String type = o.has("type") ? ModernLoot.name(o.get("type").getAsString()) : "";
        switch (type) {
            case "enchantment_level":
                return value(o.get("amount"), level, 0.0F);
            case "uniform": {
                float min = number(o.get("min"), level, random, 0.0F);
                float max = number(o.get("max"), level, random, min);
                return max <= min ? min : min + random.nextFloat() * (max - min);
            }
            case "constant":
                return number(o.get("value"), level, random, fallback);
            case "sum": {
                float sum = 0.0F;
                if (o.has("summands") && o.get("summands").isJsonArray()) {
                    for (JsonElement s : o.getAsJsonArray("summands")) {
                        sum += number(s, level, random, 0.0F);
                    }
                }
                return sum;
            }
            default:
                return ModernLoot.floatOf(e, new ModernLoot.Context(random, null, null), fallback);
        }
    }
}
