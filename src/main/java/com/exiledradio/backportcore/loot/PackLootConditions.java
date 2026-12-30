package com.exiledradio.backportcore.loot;

import com.exiledradio.backportcore.datapack.PackFiles;
import com.exiledradio.backportcore.predicate.ModernPredicates;
import com.exiledradio.backportcore.util.ResourceIds;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;

import net.minecraft.entity.Entity;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.scoreboard.ScoreObjective;
import net.minecraft.scoreboard.Scoreboard;
import net.minecraft.util.DamageSource;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Vec3d;
import net.minecraft.world.WorldServer;

import javax.annotation.Nullable;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/** Loot conditions as data packs write them ({@link ModernLoot#registerCondition} adds a mod's own). */
final class PackLootConditions {

    private static final String[] PREDICATES = {"predicate", "predicates"};
    static final Map<String, ModernLoot.Condition> CONDITIONS = new ConcurrentHashMap<String, ModernLoot.Condition>();

    private PackLootConditions() {
    }

    static boolean conditions(JsonObject holder, ModernLoot.Context ctx) {
        JsonArray list = ModernLoot.list(holder, "conditions", "condition");
        if (list == null) {
            return true;
        }
        for (JsonElement c : list) {
            if (!holds(c, ctx)) {
                return false;
            }
        }
        return true;
    }

    /** One condition, 26.3's id of a predicate file, or a list that must all hold; nothing holds. */
    static boolean holds(@Nullable JsonElement c, ModernLoot.Context ctx) {
        if (c == null || c.isJsonNull()) {
            return true;
        }
        if (c.isJsonArray()) {
            return ModernLoot.test(c, ctx);
        }
        return c.isJsonPrimitive() ? reference(c.getAsString(), ctx) : condition(c.getAsJsonObject(), ctx);
    }

    /**
     * {@code random_chance}, {@code random_chance_with_looting}, {@code random_chance_with_enchanted_bonus},
     * {@code killed_by_player}, {@code inverted}, {@code any_of}/{@code alternative}, {@code all_of},
     * {@code survives_explosion} (no explosion rolls these tables), {@code table_bonus} (no tool: its first chance),
     * {@code entity_properties} and {@code location_check} (through ModernPredicates), {@code value_check}
     * (26.3's {@code int_value_check}, {@code float_value_check}), {@code time_check}, {@code weather_check},
     * {@code block_state_property} and 26.3's {@code match_block} (the broken block); {@code match_tool}
     * and {@code damage_source_properties} are false (no tool or source to test here).
     */
    static boolean condition(JsonObject c, ModernLoot.Context ctx) {
        String type = ModernLoot.name(ModernLoot.string(c, "condition", ModernLoot.string(c, "type", "")));
        ModernLoot.Condition own = CONDITIONS.get(type);
        if (own != null) {
            return own.test(c, ctx);
        }
        switch (type) {
            case "random_chance":
                return ctx.random.nextFloat() < ModernLoot.floatOf(c.get("chance"), ctx, 1.0F);
            case "random_chance_with_looting":
                return ctx.random.nextFloat() < ModernLoot.floatOf(c.get("chance"), ctx, 0.0F)
                        + ctx.looting() * ModernLoot.floatOf(c.get("looting_multiplier"), ctx, 0.0F);
            case "random_chance_with_enchanted_bonus": {
                int level = isLooting(ModernLoot.string(c, "enchantment", "minecraft:looting")) ? ctx.looting() : 0;
                float chance = level > 0 ? ModernLoot.levelBased(c.get("enchanted_chance"), level, 0.0F)
                        : ModernLoot.floatOf(c.get("unenchanted_chance"), ctx, 0.0F);
                return ctx.random.nextFloat() < chance;
            }
            case "killed_by_player": {
                boolean inverse = c.has("inverse") && c.get("inverse").getAsBoolean();
                return ctx.killedByPlayer() != inverse;
            }
            case "inverted":
                return c.has("term") && !holds(c.get("term"), ctx);
            case "alternative":
            case "any_of":
                for (JsonElement t : terms(c)) {
                    if (holds(t, ctx)) {
                        return true;
                    }
                }
                return false;
            case "all_of":
                for (JsonElement t : terms(c)) {
                    if (!holds(t, ctx)) {
                        return false;
                    }
                }
                return true;
            case "survives_explosion":
                return true;
            case "table_bonus":
                return tableBonus(c, ctx);
            case "entity_properties":
                return entityProperties(c, ctx);
            case "weather_check":
                return weatherCheck(c, ctx);
            case "match_tool":
                return ItemPredicate.matchTool(c.has("predicate") && c.get("predicate").isJsonObject() ? c.getAsJsonObject("predicate") : new JsonObject(),
                        ctx);
            case "damage_source_properties":
                return damageSourceProperties(c, ctx);
            case "entity_scores":
                return entityScores(c, ctx);
            case "reference":
                return reference(ModernLoot.string(c, "name", ModernLoot.string(c, "id", "")), ctx);
            case "block_state_property":
                return ctx.state != null && (!c.has("block") || ModernPredicates.isBlock(
                        c.get("block").getAsString(), ctx.state, ctx.format))
                        && (!c.has("properties") || ModernPredicates.state(c.getAsJsonObject("properties"), ctx.state));
            case "match_block":
                return ctx.state != null && ModernPredicates.matchBlock(
                        c.has("predicate") ? c.getAsJsonObject("predicate") : c, ctx.state, ctx.format);
            case "int_value_check":
                return valueCheck(c, true, ctx);
            case "float_value_check":
                return valueCheck(c, false, ctx);
            case "location_check":
                return locationCheck(c, ctx);
            case "value_check":
                return ModernPredicates.within(range(c.get("range"), ctx), ModernLoot.floatOf(c.get("value"), ctx, 0.0F));
            case "time_check":
                return timeCheck(c, ctx);
            default:
                ModernLoot.report("condition " + type);
                return false;
        }
    }

    /** A chance for each level of the tool's enchantment. */
    private static boolean tableBonus(JsonObject c, ModernLoot.Context ctx) {
        JsonArray chances = c.getAsJsonArray("chances");
        if (chances == null || chances.size() == 0) {
            return false;
        }
        int level = ctx.toolLevel(ModernLoot.string(c, "enchantment", "minecraft:fortune"));
        return ctx.random.nextFloat() < chances.get(Math.min(level, chances.size() - 1)).getAsFloat();
    }

    private static boolean weatherCheck(JsonObject c, ModernLoot.Context ctx) {
        WorldServer w = ctx.world();
        if (w == null) {
            return false;
        }
        return (!c.has("raining") || c.get("raining").getAsBoolean() == w.isRaining())
                && (!c.has("thundering") || c.get("thundering").getAsBoolean() == w.isThundering());
    }

    private static boolean damageSourceProperties(JsonObject c, ModernLoot.Context ctx) {
        DamageSource source = ctx.damageSource();
        BlockPos at = ctx.origin();
        return source != null && (!c.has("predicate") || ModernPredicates.damageSource(
                c.getAsJsonObject("predicate"), source, at == null ? null : new Vec3d(at), ctx.format));
    }

    private static boolean locationCheck(JsonObject c, ModernLoot.Context ctx) {
        WorldServer w = ctx.world();
        BlockPos at = ctx.origin();
        if (w == null || at == null) {
            return false;
        }
        at = at.add(c.has("offsetX") ? c.get("offsetX").getAsInt() : 0, c.has("offsetY") ? c.get("offsetY").getAsInt() : 0,
                c.has("offsetZ") ? c.get("offsetZ").getAsInt() : 0);
        return !c.has("predicate") || ModernPredicates.location(c.getAsJsonObject("predicate"), w, at, ctx.format);
    }

    private static boolean timeCheck(JsonObject c, ModernLoot.Context ctx) {
        WorldServer w = ctx.world();
        if (w == null) {
            return false;
        }
        long time = w.getWorldTime();
        if (c.has("period")) {
            time %= c.get("period").getAsLong();
        }
        return ModernPredicates.within(range(c.get("value"), ctx), time);
    }

    /** 26.3's value checks: against a number, a number provider or a range. */
    private static boolean valueCheck(JsonObject c, boolean whole, ModernLoot.Context ctx) {
        JsonElement test = c.has("test") ? c.get("test") : c.get("range");
        float value = whole ? ModernLoot.intOf(c.get("value"), ctx, 0) : ModernLoot.floatOf(c.get("value"), ctx, 0.0F);
        if (test != null && (test.isJsonPrimitive() || test.isJsonObject() && test.getAsJsonObject().has("type"))) {
            return value == (whole ? ModernLoot.intOf(test, ctx, 0) : ModernLoot.floatOf(test, ctx, 0.0F));
        }
        return ModernPredicates.within(range(test, ctx), value);
    }

    /** {@code terms}: a list, or 26.3's one condition or predicate id. */
    private static JsonArray terms(JsonObject c) {
        JsonElement t = c.get("terms");
        return t == null ? new JsonArray() : t.isJsonArray() ? t.getAsJsonArray() : ModernLoot.single(t);
    }

    /** {@code entity_scores}: an entity's scoreboard scores, each a number or a range. */
    private static boolean entityScores(JsonObject c, ModernLoot.Context ctx) {
        Entity e = ctx.entity(ModernLoot.string(c, "entity", "this"));
        WorldServer w = ctx.world();
        if (e == null || w == null || !c.has("scores")) {
            return false;
        }
        Scoreboard board = w.getScoreboard();
        String name = e instanceof EntityPlayer ? e.getName() : e.getCachedUniqueIdString();
        for (Map.Entry<String, JsonElement> s : c.getAsJsonObject("scores").entrySet()) {
            ScoreObjective objective = board.getObjective(s.getKey());
            if (objective == null || !board.entityHasObjective(name, objective)) {
                return false;
            }
            int score = board.getOrCreateScore(name, objective).getScorePoints();
            if (!ModernPredicates.within(range(s.getValue(), ctx), score)) {
                return false;
            }
        }
        return true;
    }

    /** {@code entity_properties}: today's entity predicate ({@link com.exiledradio.backportcore.predicate.ModernPredicates#entity}). */
    private static boolean entityProperties(JsonObject c, ModernLoot.Context ctx) {
        Entity entity = ctx.entity(ModernLoot.string(c, "entity", "this"));
        BlockPos o = ctx.origin();
        return ModernPredicates.entity(c.get("predicate"), entity,
                o == null ? null : new Vec3d(o.getX() + 0.5, o.getY(), o.getZ() + 0.5), ctx.format);
    }

    /**
     * {@code reference}: a data pack's predicate file ({@code data/<ns>/predicate/<path>.json}, 1.15-1.20's
     * {@code predicates/}), one condition or a list that must all hold, read at that file's format. A name no pack
     * has is false. Since 1.9.0.
     */
    private static boolean reference(String id, ModernLoot.Context ctx) {
        PackFiles.Found f = PackFiles.find(PREDICATES, id);
        if (f == null) {
            ModernLoot.report("predicate " + id + " (no pack has it)");
            return false;
        }
        if (ctx.depth > 16) {
            return false;
        }
        ModernLoot.Context sub = ctx.reading(f.format);
        sub.depth = ctx.depth + 1;
        for (JsonElement e : f.json.isJsonArray() ? f.json.getAsJsonArray() : ModernLoot.single(f.json)) {
            if (!holds(e, sub)) {
                return false;
            }
        }
        return true;
    }

    static boolean isLooting(String id) {
        return "minecraft:looting".equals(ResourceIds.full(id));
    }

    /** A range whose ends may be number providers, as numbers. */
    private static JsonElement range(@Nullable JsonElement r, ModernLoot.Context ctx) {
        if (r == null || !r.isJsonObject()) {
            return r;
        }
        JsonObject out = new JsonObject();
        if (r.getAsJsonObject().has("min")) {
            out.addProperty("min", ModernLoot.floatOf(r.getAsJsonObject().get("min"), ctx, 0.0F));
        }
        if (r.getAsJsonObject().has("max")) {
            out.addProperty("max", ModernLoot.floatOf(r.getAsJsonObject().get("max"), ctx, 0.0F));
        }
        return out;
    }
}
