package com.exiledradio.backportcore.loot;

import com.exiledradio.backportcore.brigadier.exceptions.CommandSyntaxException;
import com.exiledradio.backportcore.datapack.PackFiles;
import com.exiledradio.backportcore.mcfunction.Storage;
import com.exiledradio.backportcore.mcfunction.nbt.NbtPath;
import com.exiledradio.backportcore.util.ResourceIds;
import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import net.minecraft.entity.Entity;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.nbt.NBTBase;
import net.minecraft.nbt.NBTPrimitive;
import net.minecraft.scoreboard.ScoreObjective;
import net.minecraft.scoreboard.Scoreboard;
import net.minecraft.world.WorldServer;
import javax.annotation.Nullable;
import java.util.List;

/**
 * The number providers past {@code constant}, {@code uniform} and {@code binomial}: {@code storage} (1.20.5), {@code score}
 * (1.17) and 26.3's arithmetic, choices and files ({@code data/<ns>/context_int_provider/}, {@code context_float_provider/}).
 *
 * <p>26.3 split them into whole and decimal numbers; {@code whole} is which one a value is read as, for division,
 * averages and data storage. A whole division by zero is 0 here.
 */
final class ModernNumbers {

    private static final String[] WHOLE_FILES = {"context_int_provider"};
    private static final String[] DECIMAL_FILES = {"context_float_provider"};

    private ModernNumbers() {
    }

    private static double part(@Nullable JsonElement e, ModernLoot.Context ctx, boolean whole) {
        return whole ? ModernLoot.intOf(e, ctx, 0) : ModernLoot.floatOf(e, ctx, 0.0F);
    }

    /** A provider file by its id; 0 when no pack has it. */
    static double file(String id, ModernLoot.Context ctx, boolean whole) {
        PackFiles.Found f = PackFiles.find(whole ? WHOLE_FILES : DECIMAL_FILES, id);
        if (f == null || ctx.depth > 16) {
            ModernLoot.report("number " + id + " (no pack has it)");
            return 0;
        }
        ModernLoot.Context sub = ctx.reading(f.format);
        sub.depth = ctx.depth + 1;
        return part(f.json, sub, whole);
    }

    static double of(JsonObject o, String type, ModernLoot.Context ctx, boolean whole) {
        switch (type) {
            case "storage":
                return storage(o, ctx, whole);
            case "score":
                return score(o, ctx);
            case "from_int":
                return ModernLoot.intOf(o.get("input"), ctx, 0);
            case "from_float":
                return (int) ModernLoot.floatOf(o.get("input"), ctx, 0.0F);
            case "conditional":
                return part(o.get(PackLootConditions.holds(o.get("condition"), ctx) ? "on_true" : "on_false"), ctx, whole);
            case "number_dispatcher":
                if (o.has("cases")) {
                    for (JsonElement c : o.getAsJsonArray("cases")) {
                        if (PackLootConditions.holds(c.getAsJsonObject().get("condition"), ctx)) {
                            return part(c.getAsJsonObject().get("value"), ctx, whole);
                        }
                    }
                }
                return part(o.get("default"), ctx, whole);
            case "weighted_list":
                return weighted(o, ctx, whole);
            case "add":
            case "mul":
            case "min":
            case "max":
            case "avg":
            case "length":
                return many(o, type, ctx, whole);
            case "sub":
            case "div":
            case "mod":
            case "floor_div":
            case "floor_mod":
                return two(type, part(o.get("left"), ctx, whole), part(o.get("right"), ctx, whole), whole);
            case "pow": {
                double p = Math.pow(part(o.get("base"), ctx, whole), part(o.get("exponent"), ctx, whole));
                return whole ? (int) p : p;
            }
            case "abs":
                return Math.abs(part(o.get("input"), ctx, whole));
            case "negate":
                return -part(o.get("input"), ctx, whole);
            case "ceil":
                return Math.ceil(part(o.get("input"), ctx, whole));
            case "floor":
                return Math.floor(part(o.get("input"), ctx, whole));
            case "round":
                return Math.round((float) part(o.get("input"), ctx, whole));
            case "truncate":
                return (long) part(o.get("input"), ctx, whole);
            case "sqrt":
                return Math.sqrt(part(o.get("input"), ctx, whole));
            case "sin":
                return Math.sin(part(o.get("input"), ctx, whole));
            case "cos":
                return Math.cos(part(o.get("input"), ctx, whole));
            default:
                // enchantment_level (only inside an enchantment's effects) and environment_attribute: nothing to read here
                ModernLoot.report("number " + type);
                return 0;
        }
    }

    private static double two(String type, double l, double r, boolean whole) {
        if (whole && r == 0 && !"sub".equals(type)) {
            return 0;
        }
        switch (type) {
            case "sub":
                return l - r;
            case "div":
                return whole ? (int) (l / r) : l / r;
            case "mod":
                return l % r;
            case "floor_div":
                return Math.floor(l / r);
            default:
                return l - Math.floor(l / r) * r;
        }
    }

    private static double many(JsonObject o, String type, ModernLoot.Context ctx, boolean whole) {
        JsonArray in = ModernLoot.list(o, "inputs", "input");
        if (in == null || in.size() == 0) {
            return 0;
        }
        boolean first = true;
        double out = 0;
        for (JsonElement e : in) {
            double v = part(e, ctx, whole);
            if ("length".equals(type)) {
                out += v * v;
            } else if (first) {
                out = v;
            } else if ("mul".equals(type)) {
                out *= v;
            } else if ("min".equals(type)) {
                out = Math.min(out, v);
            } else if ("max".equals(type)) {
                out = Math.max(out, v);
            } else {
                out += v;
            }
            first = false;
        }
        if ("length".equals(type)) {
            return Math.sqrt(out);
        }
        return "avg".equals(type) ? two("div", out, in.size(), whole) : out;
    }

    private static double weighted(JsonObject o, ModernLoot.Context ctx, boolean whole) {
        if (!o.has("distribution")) {
            return 0;
        }
        int total = 0;
        for (JsonElement e : o.getAsJsonArray("distribution")) {
            total += e.getAsJsonObject().get("weight").getAsInt();
        }
        int at = total <= 0 ? 0 : ctx.random.nextInt(total);
        for (JsonElement e : o.getAsJsonArray("distribution")) {
            at -= e.getAsJsonObject().get("weight").getAsInt();
            if (at < 0) {
                return part(e.getAsJsonObject().get("data"), ctx, whole);
            }
        }
        return 0;
    }

    /** {@code /data storage}'s number at a path; with none there, the {@code fallback} (0 without one). */
    private static double storage(JsonObject o, ModernLoot.Context ctx, boolean whole) {
        WorldServer w = ctx.world();
        if (w != null && w.getMinecraftServer() != null) {
            try {
                List<NBTBase> at = NbtPath.parse(ModernLoot.string(o, "path", ""))
                        .get(Storage.get(w.getMinecraftServer(), ResourceIds.of(ModernLoot.string(o, "storage", ""))));
                if (at.size() == 1 && at.get(0) instanceof NBTPrimitive) {
                    NBTPrimitive n = (NBTPrimitive) at.get(0);
                    return whole ? n.getInt() : n.getFloat();
                }
            } catch (CommandSyntaxException e) {
                // nothing at the path
            }
        }
        return part(o.get("fallback"), ctx, whole);
    }

    /** A scoreboard score of a name ({@code fixed}) or of an entity of the roll; before 26.3 also times its {@code scale}. */
    private static double score(JsonObject o, ModernLoot.Context ctx) {
        WorldServer w = ctx.world();
        JsonElement target = o.get("target");
        String name = null;
        if (target != null && target.isJsonObject() && "fixed".equals(ModernLoot.name(ModernLoot.string(target.getAsJsonObject(), "type", "")))) {
            name = ModernLoot.string(target.getAsJsonObject(), "name", "");
        } else if (target != null) {
            Entity e = ctx.entity(target.isJsonObject() ? ModernLoot.string(target.getAsJsonObject(), "target", "this") : target.getAsString());
            name = e == null ? null : e instanceof EntityPlayer ? e.getName() : e.getCachedUniqueIdString();
        }
        if (w != null && name != null) {
            Scoreboard board = w.getScoreboard();
            ScoreObjective objective = board.getObjective(ModernLoot.string(o, "score", ""));
            if (objective != null && board.entityHasObjective(name, objective)) {
                return board.getOrCreateScore(name, objective).getScorePoints() * (double) ModernLoot.floatOf(o.get("scale"), ctx, 1.0F);
            }
        }
        return ModernLoot.intOf(o.get("fallback"), ctx, 0);
    }
}
