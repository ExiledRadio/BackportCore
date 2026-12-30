package com.exiledradio.backportcore.loot;

import com.exiledradio.backportcore.datapack.PackFormat;
import com.exiledradio.backportcore.datapack.component.Components;
import com.exiledradio.backportcore.tag.Tags;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;

import net.minecraft.enchantment.EnchantmentHelper;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.nbt.NBTUtil;
import net.minecraft.potion.PotionType;
import net.minecraft.potion.PotionUtils;
import net.minecraft.util.ResourceLocation;

import javax.annotation.Nullable;
import java.util.Map;

/** Today's test for an item: {@code match_tool}, a {@code filtered} function, an advancement's item. */
final class ItemPredicate {

    private ItemPredicate() {
    }

    /**
     * An item predicate on the tool: {@code items} (an id, a list, or 1.20.5's {@code #tag}), 1.13-1.20's {@code tag},
     * {@code enchantments} and 1.20.5's {@code predicates."minecraft:enchantments"} with {@code levels}. Any other
     * test makes it false.
     */
    static boolean matchTool(JsonObject p, ModernLoot.Context ctx) {
        for (Map.Entry<String, JsonElement> e : p.entrySet()) {
            if (!holds(e.getKey(), e.getValue(), ctx)) {
                return false;
            }
        }
        return true;
    }

    private static boolean holds(String test, JsonElement value, ModernLoot.Context ctx) {
        ItemStack tool = ctx.tool;
        switch (test) {
            case "items":
                return isOneOf(value, ctx);
            case "tag":
                return !tool.isEmpty() && Tags.item(value.getAsString()).contains(tool);
            case "item": { // 1.13-1.16's single item
                ItemStack want = tool.isEmpty() ? ItemStack.EMPTY : ModernLoot.item(value.getAsString(), ctx.format);
                return !want.isEmpty() && want.getItem() == tool.getItem() && (!want.getHasSubtypes() || want.getMetadata() == tool.getMetadata());
            }
            case "count":
                return within(value, tool.isEmpty() ? 0 : tool.getCount());
            case "durability":
                return !tool.isEmpty() && tool.isItemStackDamageable() && within(value, tool.getMaxDamage() - tool.getItemDamage());
            case "nbt": {
                NBTTagCompound want = Components.nbt(value);
                if (want == null) {
                    ModernLoot.report("match_tool nbt that does not read");
                    return false;
                }
                return !tool.isEmpty() && oldNbtMatches(want, tool, ctx.format);
            }
            case "potion": {
                ResourceLocation have = tool.isEmpty() ? null : PotionType.REGISTRY.getNameForObject(PotionUtils.getPotionFromItem(tool));
                return have != null && ModernLoot.name(value.getAsString()).equals(ModernLoot.name(have.toString()));
            }
            case "enchantments":
                return enchantmentTests(value, "enchantment", ctx);
            case "predicates":
                // 1.20.5's sub-predicates, through the components codec.
                return !tool.isEmpty() && Components.matchesPredicates(tool, value.getAsJsonObject(), ctx.format);
            case "components":
                return !tool.isEmpty() && Components.matches(tool, value.getAsJsonObject(), ctx.format);
            default:
                ModernLoot.report("match_tool test " + test);
                return false;
        }
    }

    /** {@code items}: an id, a list of ids or a {@code #tag}. */
    private static boolean isOneOf(JsonElement items, ModernLoot.Context ctx) {
        ItemStack tool = ctx.tool;
        boolean tag = items.isJsonPrimitive() && items.getAsString().startsWith("#");
        if (tag) {
            return !tool.isEmpty() && Tags.item(items.getAsString().substring(1)).contains(tool);
        }
        for (JsonElement i : items.isJsonArray() ? items.getAsJsonArray() : ModernLoot.single(items)) {
            String id = i.getAsString();
            if (tool.isEmpty()) {
                // Today's empty stack is air: "items": "minecraft:air" tests for an empty hand.
                if (id.equals("air") || id.equals("minecraft:air")) {
                    return true;
                }
                continue;
            }
            ItemStack want = ModernLoot.item(id, ctx.format);
            if (!want.isEmpty() && want.getItem() == tool.getItem() && (!want.getHasSubtypes() || want.getMetadata() == tool.getMetadata())) {
                return true;
            }
        }
        return false;
    }

    /**
     * 1.13-1.20.4's {@code nbt} test: the NBT as 1.12.2 keeps it ({@link Components#applyOldTag}) is part of the
     * stack's, and its {@code Damage}, if any, is the stack's damage.
     */
    private static boolean oldNbtMatches(NBTTagCompound want, ItemStack tool, @Nullable PackFormat format) {
        ItemStack expect = Components.applyOldTag(new ItemStack(tool.getItem(), 1, tool.getMetadata()), want, format);
        if (want.hasKey("Damage", 99) && expect.getItemDamage() != tool.getItemDamage()) {
            return false;
        }
        return NBTUtil.areNBTEquals(expect.getTagCompound(), tool.getTagCompound(), true);
    }

    /** Each test: the tool's level of {@code key}'s enchantment (any, with none named) within {@code levels}. */
    private static boolean enchantmentTests(JsonElement tests, String key, ModernLoot.Context ctx) {
        for (JsonElement t : tests.isJsonArray() ? tests.getAsJsonArray() : ModernLoot.single(tests)) {
            JsonObject o = t.getAsJsonObject();
            int level;
            if (o.has(key) && o.get(key).isJsonPrimitive()) {
                level = ctx.toolLevel(o.get(key).getAsString());
            } else {
                level = ctx.tool.isEmpty() ? 0 : EnchantmentHelper.getEnchantments(ctx.tool).size() > 0 ? 1 : 0;
            }
            int min = 1;
            int max = Integer.MAX_VALUE;
            if (o.has("levels")) {
                JsonElement l = o.get("levels");
                if (l.isJsonPrimitive()) {
                    min = max = l.getAsInt();
                } else {
                    JsonObject lo = l.getAsJsonObject();
                    min = lo.has("min") ? lo.get("min").getAsInt() : 1;
                    max = lo.has("max") ? lo.get("max").getAsInt() : Integer.MAX_VALUE;
                }
            }
            if (level < min || level > max) {
                return false;
            }
        }
        return true;
    }

    /** A number or a {@code {min, max}} range (an end left out is open). */
    private static boolean within(JsonElement range, float value) {
        if (range.isJsonPrimitive()) {
            return value == range.getAsFloat();
        }
        JsonObject o = range.getAsJsonObject();
        return (!o.has("min") || value >= o.get("min").getAsFloat()) && (!o.has("max") || value <= o.get("max").getAsFloat());
    }
}
