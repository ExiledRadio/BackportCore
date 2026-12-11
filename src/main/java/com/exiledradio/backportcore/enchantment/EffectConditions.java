package com.exiledradio.backportcore.enchantment;

import com.exiledradio.backportcore.loot.ModernLoot;
import com.exiledradio.backportcore.predicate.ModernPredicates;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;

import net.minecraft.entity.Entity;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Vec3d;
import net.minecraft.world.WorldServer;

import javax.annotation.Nullable;

/**
 * An enchantment effect's {@code requirements}: loot conditions in an enchantment's context. Read here:
 * {@code all_of}, {@code any_of}, {@code inverted}, {@code random_chance} (with {@code enchantment_level}),
 * {@code enchantment_active_check}, {@code entity_properties} ({@code this}, {@code attacker},
 * {@code direct_attacker}), {@code damage_source_properties}, {@code location_check}, {@code match_tool},
 * {@code weather_check} and {@code time_check}; any other goes to {@link ModernLoot#test} about {@code this} entity.
 *
 * @since 1.9.0
 */
public final class EffectConditions {

    /** Item tests that read today's components (Phase 5); loot's item predicate until that lands. */
    public interface ItemTest {
        boolean matches(JsonObject predicate, net.minecraft.item.ItemStack stack, @Nullable com.exiledradio.backportcore.datapack.PackFormat format);
    }

    private static volatile ItemTest itemTest = new ItemTest() {
        @Override
        public boolean matches(JsonObject predicate, net.minecraft.item.ItemStack stack, @Nullable com.exiledradio.backportcore.datapack.PackFormat format) {
            return ModernLoot.itemMatches(predicate, stack, format);
        }
    };

    private EffectConditions() {
    }

    /** Phase 5's components codec takes over item tests here when it lands. */
    public static void setItemTest(ItemTest test) {
        itemTest = test;
    }

    /** @return true if there is nothing to test or every condition holds */
    public static boolean test(@Nullable JsonElement requirements, EffectContext ctx) {
        if (requirements == null || requirements.isJsonNull()) {
            return true;
        }
        if (requirements.isJsonArray()) {
            for (JsonElement c : requirements.getAsJsonArray()) {
                if (!test(c, ctx)) {
                    return false;
                }
            }
            return true;
        }
        if (!requirements.isJsonObject()) {
            return false;
        }
        JsonObject c = requirements.getAsJsonObject();
        String type = ModernLoot.name(ModernLoot.string(c, "condition", ModernLoot.string(c, "type", "")));
        switch (type) {
            case "all_of":
                return all(c.get("terms"), ctx);
            case "any_of":
            case "alternative": {
                JsonElement terms = c.get("terms");
                if (terms == null || !terms.isJsonArray()) {
                    return false;
                }
                for (JsonElement t : terms.getAsJsonArray()) {
                    if (test(t, ctx)) {
                        return true;
                    }
                }
                return false;
            }
            case "inverted":
                return !test(c.get("term"), ctx);
            case "random_chance":
                return ctx.random.nextFloat() < LevelBased.number(c.get("chance"), ctx.level, ctx.random, 0.0F);
            case "enchantment_active_check":
                return !c.has("active") || c.get("active").getAsBoolean() == ctx.active;
            case "entity_properties": {
                Entity e = ctx.entity(ModernLoot.string(c, "entity", "this"));
                if (!c.has("predicate")) {
                    return e != null;
                }
                return e != null && ModernPredicates.entity(c.get("predicate"), e, ctx.origin(), ctx.format);
            }
            case "damage_source_properties": {
                if (ctx.damage == null) {
                    return false;
                }
                return !c.has("predicate") || ModernPredicates.damageSource(c.getAsJsonObject("predicate"), ctx.damage, ctx.origin(), ctx.format);
            }
            case "location_check": {
                Vec3d at = ctx.origin();
                if (at == null || ctx.world == null) {
                    return false;
                }
                BlockPos pos = new BlockPos(at).add(c.has("offsetX") ? c.get("offsetX").getAsInt() : 0,
                        c.has("offsetY") ? c.get("offsetY").getAsInt() : 0, c.has("offsetZ") ? c.get("offsetZ").getAsInt() : 0);
                return !c.has("predicate") || ModernPredicates.location(c.getAsJsonObject("predicate"), ctx.world, pos, ctx.format);
            }
            case "match_tool":
                return !ctx.item.isEmpty() && (!c.has("predicate") || itemTest.matches(c.getAsJsonObject("predicate"), ctx.item, ctx.format));
            case "weather_check":
                if (ctx.world == null) {
                    return false;
                }
                return (!c.has("raining") || c.get("raining").getAsBoolean() == ctx.world.isRaining())
                        && (!c.has("thundering") || c.get("thundering").getAsBoolean() == ctx.world.isThundering());
            case "time_check": {
                if (ctx.world == null) {
                    return false;
                }
                long time = ctx.world.getWorldTime();
                if (c.has("period")) {
                    time %= c.get("period").getAsLong();
                }
                return ModernPredicates.within(range(c.get("value"), ctx), time);
            }
            default: {
                if (!(ctx.world instanceof WorldServer) || ctx.self == null) {
                    return false;
                }
                ModernLoot.Context loot = new ModernLoot.Context(ctx.random, null, ctx.format)
                        .about(ctx.self, (WorldServer) ctx.world, ctx.origin());
                return ModernLoot.test(c, loot);
            }
        }
    }

    private static boolean all(@Nullable JsonElement terms, EffectContext ctx) {
        if (terms == null || !terms.isJsonArray()) {
            return true;
        }
        for (JsonElement t : terms.getAsJsonArray()) {
            if (!test(t, ctx)) {
                return false;
            }
        }
        return true;
    }

    /** A range of numbers ({@code {"min": .., "max": ..}} or one number) with number providers at the level. */
    @Nullable
    private static JsonElement range(@Nullable JsonElement value, EffectContext ctx) {
        if (value == null || !value.isJsonObject()) {
            return value;
        }
        JsonObject o = value.getAsJsonObject();
        JsonObject out = new JsonObject();
        if (o.has("min")) {
            out.addProperty("min", LevelBased.number(o.get("min"), ctx.level, ctx.random, 0.0F));
        }
        if (o.has("max")) {
            out.addProperty("max", LevelBased.number(o.get("max"), ctx.level, ctx.random, 0.0F));
        }
        return out;
    }
}
