package com.exiledradio.backportcore.loot;

import com.exiledradio.backportcore.datapack.PackFiles;
import com.exiledradio.backportcore.datapack.component.Components;
import com.exiledradio.backportcore.mcfunction.nbt.Snbt;
import com.exiledradio.backportcore.util.ResourceIds;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonPrimitive;

import net.minecraft.enchantment.Enchantment;
import net.minecraft.enchantment.EnchantmentData;
import net.minecraft.enchantment.EnchantmentHelper;
import net.minecraft.init.Items;
import net.minecraft.item.ItemEnchantedBook;
import net.minecraft.item.ItemStack;
import net.minecraft.item.crafting.FurnaceRecipes;
import net.minecraft.nbt.NBTBase;
import net.minecraft.nbt.NBTException;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.nbt.NBTTagList;
import net.minecraft.potion.Potion;
import net.minecraft.util.math.MathHelper;

import javax.annotation.Nullable;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Loot functions and item modifiers as data packs write them ({@link ModernLoot#registerFunction} adds a mod's own).
 * What they do to an item's data is in {@link ItemFunctions} and {@link BlockEntityFunctions}.
 */
final class PackLootFunctions {

    /** Functions that change only what 1.12.2 cannot show or keep (components, banners, maps): the item stays as it is. */
    static final Set<String> KEEP = new HashSet<String>(Arrays.asList(
            "explosion_decay", "copy_state", "set_instrument", "set_ominous_bottle_amplifier", "set_random_dyes"));
    /** The functions read here, by name without namespace. */
    static final Set<String> BUILT_IN = new HashSet<String>(Arrays.asList(
            "set_count", "set_damage", "set_name", "set_lore", "set_enchantments", "enchant_randomly", "enchant_with_levels",
            "set_potion", "set_nbt", "set_custom_data", "furnace_smelt", "looting_enchant", "enchanted_count_increase",
            "limit_count", "apply_bonus", "set_item", "sequence", "exploration_map", "reference", "discard", "set_attributes",
            "set_book_cover", "set_written_book_pages", "set_writable_book_pages", "set_fireworks", "set_firework_explosion",
            "set_banner_pattern", "set_loot_table", "fill_player_head", "toggle_tooltips", "set_random_potion", "copy_name",
            "copy_nbt", "copy_custom_data", "copy_components", "set_contents", "modify_contents", "set_components",
            "set_custom_model_data", "set_stew_effect", "filtered"));
    /** Functions a mod adds or reads its own way, by name without namespace; read before the built-in ones. */
    static final Map<String, List<ModernLoot.Function>> FUNCTIONS = new ConcurrentHashMap<String, List<ModernLoot.Function>>();
    static final String[] ITEM_MODIFIERS = {"item_modifier", "item_modifiers"};

    private PackLootFunctions() {
    }

    static List<ItemStack> applyFunctions(JsonObject holder, List<ItemStack> made, ModernLoot.Context ctx) {
        JsonArray list = ModernLoot.list(holder, "functions", "modifier");
        if (list == null || made.isEmpty()) {
            return made;
        }
        List<ItemStack> out = new ArrayList<ItemStack>();
        for (ItemStack stack : made) {
            ItemStack s = functions(list, stack, ctx);
            if (s != null && !s.isEmpty()) {
                out.add(s);
            }
        }
        return out;
    }

    @Nullable
    static ItemStack functions(JsonArray list, ItemStack stack, ModernLoot.Context ctx) {
        for (JsonElement f : list) {
            if (!f.isJsonObject()) {
                // 26.3 writes an item modifier file's id in place of a function
                stack = f.isJsonPrimitive() ? referenceFunction(f.getAsString(), stack, ctx) : stack;
                if (stack == null || stack == ItemStack.EMPTY) {
                    return null;
                }
                continue;
            }
            JsonObject fn = f.getAsJsonObject();
            if (!PackLootConditions.conditions(fn, ctx)) {
                continue;
            }
            stack = stack.isEmpty() && dresses(fn) ? dressed(fn, stack, ctx) : function(fn, stack, ctx);
            if (stack == null || stack == ItemStack.EMPTY) {
                return null;
            }
        }
        return stack;
    }

    /** Whether a function is about what the item is, not how many: a count of none so far is not the end ("0 to 1, and more with Looting"). */
    private static boolean dresses(JsonObject fn) {
        String n = ModernLoot.name(ModernLoot.string(fn, "function", ModernLoot.string(fn, "type", "")));
        return n.startsWith("set_") && !n.equals("set_count") || n.startsWith("enchant_") || n.startsWith("copy_") || n.equals("furnace_smelt")
                || n.equals("exploration_map") || n.equals("fill_player_head") || n.equals("toggle_tooltips");
    }

    /** 1.12.2 takes a stack of none for air: the function sees one of it, and there are none again after. */
    @Nullable
    private static ItemStack dressed(JsonObject fn, ItemStack stack, ModernLoot.Context ctx) {
        stack.setCount(1);
        ItemStack out = function(fn, stack, ctx);
        if (out != null && out != ItemStack.EMPTY) {
            out.setCount(0);
        }
        return out;
    }

    /**
     * {@code set_count}, {@code set_damage}, {@code set_name}, {@code set_lore}, {@code set_enchantments},
     * {@code enchant_randomly} (1.13's {@code enchantments}, 1.20.5's {@code options}), {@code enchant_with_levels},
     * {@code set_potion}, {@code set_nbt}/{@code set_custom_data}, {@code furnace_smelt}, {@code looting_enchant} and
     * 1.21's {@code enchanted_count_increase}, {@code limit_count}, {@code set_item}, {@code sequence},
     * {@code discard}, and the item data ones in {@link ItemFunctions}; those in {@link #KEEP} leave the item as it is.
     */
    @Nullable
    static ItemStack function(JsonObject fn, ItemStack stack, ModernLoot.Context ctx) {
        String type = ModernLoot.name(ModernLoot.string(fn, "function", ModernLoot.string(fn, "type", "")));
        if ("set_components".equals(type) && fn.has("components") && fn.get("components").isJsonObject()) {
            // Core's codec first; a mod's own set_components (Tricky Trials' trims before Core 1.9.0) then sees the
            // result, and writing a trim again changes nothing.
            stack = Components.apply(stack, fn.getAsJsonObject("components"), ctx.format);
            if (stack.isEmpty()) {
                return stack;
            }
        }
        List<ModernLoot.Function> own = FUNCTIONS.get(type);
        if (own != null) {
            for (ModernLoot.Function f : own) {
                ItemStack made = f.apply(fn, stack, ctx);
                if (made != ModernLoot.PASS) {
                    return made;
                }
            }
        }
        return builtIn(type, fn, stack, ctx);
    }

    /** Core's own reading of a function. */
    @Nullable
    private static ItemStack builtIn(String type, JsonObject fn, ItemStack stack, ModernLoot.Context ctx) {
        switch (type) {
            case "reference":
                return referenceFunction(ModernLoot.string(fn, "name", ModernLoot.string(fn, "id", "")), stack, ctx);
            case "exploration_map":
                return ExplorerMaps.explorationMap(fn, stack, ctx);
            case "set_count":
                return setCount(fn, stack, ctx);
            case "set_damage":
                return setDamage(fn, stack, ctx);
            case "set_name":
                return setName(fn, stack);
            case "set_lore":
                return setLore(fn, stack);
            case "set_enchantments":
                return setEnchantments(fn, stack, ctx);
            case "enchant_randomly":
                return enchantRandomly(fn, stack, ctx);
            case "enchant_with_levels":
                return enchantWithLevels(fn, stack, ctx);
            case "set_potion":
                return ModernLoot.withPotion(stack, ModernLoot.string(fn, "id", "minecraft:empty"));
            case "set_nbt":
                // 1.13-1.20.4 item NBT: enchantments by id, JSON names, Damage in the tag... as 1.12.2 keeps them.
                return withOldTag(stack, fn.get("tag"), ctx);
            case "set_custom_data":
                return withTag(stack, fn.get("tag"));
            case "set_components":
                // Applied in function(), before a mod's own.
                return stack;
            case "set_custom_model_data":
                return setCustomModelData(fn, stack, ctx);
            case "set_stew_effect":
                return setStewEffect(fn, stack, ctx);
            case "furnace_smelt":
                return furnaceSmelt(stack);
            case "looting_enchant":
                return looting(fn, stack, ctx);
            case "enchanted_count_increase":
                return PackLootConditions.isLooting(ModernLoot.string(fn, "enchantment", "minecraft:looting")) ? looting(fn, stack, ctx) : stack;
            case "limit_count":
                return limitCount(fn, stack, ctx);
            case "apply_bonus":
                return applyBonus(fn, stack, ctx);
            case "set_item":
                return setItem(fn, stack, ctx);
            case "discard":
                return ItemStack.EMPTY;
            case "set_attributes":
                return ItemFunctions.setAttributes(fn, stack, ctx);
            case "set_book_cover":
                return ItemFunctions.setBookCover(fn, stack);
            case "set_written_book_pages":
                return ItemFunctions.setWrittenPages(fn, stack);
            case "set_writable_book_pages":
                return ItemFunctions.setWritablePages(fn, stack);
            case "set_fireworks":
                return ItemFunctions.setFireworks(fn, stack);
            case "set_firework_explosion":
                return ItemFunctions.setFireworkExplosion(fn, stack);
            case "set_banner_pattern":
                return ItemFunctions.setBannerPattern(fn, stack);
            case "set_loot_table":
                return ItemFunctions.setLootTable(fn, stack);
            case "fill_player_head":
                return ItemFunctions.fillPlayerHead(fn, stack, ctx);
            case "toggle_tooltips":
                return ItemFunctions.toggleTooltips(fn, stack);
            case "set_random_potion":
                return ItemFunctions.setRandomPotion(fn, stack, ctx);
            case "copy_name":
                return BlockEntityFunctions.copyName(fn, stack, ctx);
            case "copy_nbt":
            case "copy_custom_data":
                return BlockEntityFunctions.copyData(fn, stack, ctx);
            case "copy_components":
                return BlockEntityFunctions.copyComponents(fn, stack, ctx);
            case "set_contents":
                return BlockEntityFunctions.setContents(fn, stack, ctx);
            case "modify_contents":
                return BlockEntityFunctions.modifyContents(fn, stack, ctx);
            case "filtered":
                return filtered(fn, stack, ctx);
            case "sequence": {
                JsonArray list = ModernLoot.list(fn, "functions", "modifier");
                return list != null ? functions(list, stack, ctx) : stack;
            }
            default:
                if (!KEEP.contains(type)) {
                    ModernLoot.report("function " + type);
                }
                return stack;
        }
    }

    /**
     * {@code reference}: a data pack's item modifier file ({@code data/<ns>/item_modifier/<path>.json}, 1.17-1.20's
     * {@code item_modifiers/}), one function or a list, read at that file's format. A name no pack has leaves the
     * item as it is. Since 1.9.0.
     */
    @Nullable
    private static ItemStack referenceFunction(String id, ItemStack stack, ModernLoot.Context ctx) {
        PackFiles.Found f = PackFiles.find(ITEM_MODIFIERS, id);
        if (f == null) {
            ModernLoot.report("item modifier " + id + " (no pack has it)");
            return stack;
        }
        if (ctx.depth > 16) {
            return stack;
        }
        ModernLoot.Context sub = ctx.reading(f.format);
        sub.depth = ctx.depth + 1;
        return functions(f.json.isJsonArray() ? f.json.getAsJsonArray() : ModernLoot.single(f.json), stack, sub);
    }

    private static ItemStack setCount(JsonObject fn, ItemStack stack, ModernLoot.Context ctx) {
        int count = ModernLoot.intOf(fn.get("count"), ctx, 1);
        stack.setCount(Math.max(0, fn.has("add") && fn.get("add").getAsBoolean() ? stack.getCount() + count : count));
        return stack;
    }

    private static ItemStack setDamage(JsonObject fn, ItemStack stack, ModernLoot.Context ctx) {
        if (stack.isItemStackDamageable()) {
            float f = ModernLoot.floatOf(fn.get("damage"), ctx, 1.0F);
            if (fn.has("add") && fn.get("add").getAsBoolean()) {
                f += 1.0F - (float) stack.getItemDamage() / stack.getMaxDamage();
            }
            stack.setItemDamage(MathHelper.floor((1.0F - MathHelper.clamp(f, 0.0F, 1.0F)) * stack.getMaxDamage()));
        }
        return stack;
    }

    private static ItemStack setName(JsonObject fn, ItemStack stack) {
        // 1.20.5's target: custom_name (the default) or item_name. The text reads through the components
        // codec, as a loot function's component JSON (a string is plain text unless it is JSON).
        if (fn.has("name")) {
            JsonObject c = new JsonObject();
            c.add("item_name".equals(ModernLoot.name(ModernLoot.string(fn, "target", "custom_name"))) ? "minecraft:item_name" : "minecraft:custom_name",
                    fn.get("name"));
            return Components.apply(stack, c, null);
        }
        return stack;
    }

    private static ItemStack setEnchantments(JsonObject fn, ItemStack stack, ModernLoot.Context ctx) {
        List<EnchantmentData> list = new ArrayList<EnchantmentData>();
        if (fn.has("enchantments") && fn.get("enchantments").isJsonObject()) {
            for (Map.Entry<String, JsonElement> e : fn.getAsJsonObject("enchantments").entrySet()) {
                Enchantment ench = ModernLoot.enchantment(e.getKey());
                int level = ModernLoot.intOf(e.getValue(), ctx, 1);
                if (ench != null && level > 0) {
                    list.add(new EnchantmentData(ench, level));
                }
            }
        }
        return enchant(stack, list);
    }

    private static ItemStack enchantWithLevels(JsonObject fn, ItemStack stack, ModernLoot.Context ctx) {
        // 1.13-1.20: "treasure", false unless set. 1.21: "options", the enchanting table's
        // when unset; #on_random_loot and #treasure take in treasure enchantments too.
        boolean treasure = fn.has("treasure") ? fn.get("treasure").getAsBoolean()
                : fn.has("options") && fn.get("options").toString().matches(".*(on_random_loot|treasure).*");
        return EnchantmentHelper.addRandomEnchantment(ctx.random, stack, ModernLoot.intOf(fn.get("levels"), ctx, 1), treasure);
    }

    private static ItemStack furnaceSmelt(ItemStack stack) {
        ItemStack smelted = FurnaceRecipes.instance().getSmeltingResult(stack);
        if (smelted.isEmpty()) {
            return stack;
        }
        ItemStack out = smelted.copy();
        out.setCount(stack.getCount());
        return out;
    }

    private static ItemStack limitCount(JsonObject fn, ItemStack stack, ModernLoot.Context ctx) {
        JsonElement limit = fn.get("limit");
        if (limit != null && limit.isJsonObject()) {
            JsonObject l = limit.getAsJsonObject();
            int count = stack.getCount();
            if (l.has("min")) {
                count = Math.max(count, ModernLoot.intOf(l.get("min"), ctx, count));
            }
            if (l.has("max")) {
                count = Math.min(count, ModernLoot.intOf(l.get("max"), ctx, count));
            }
            stack.setCount(count);
        } else if (limit != null) {
            stack.setCount(Math.min(stack.getCount(), ModernLoot.intOf(limit, ctx, stack.getCount())));
        }
        return stack;
    }

    private static ItemStack setItem(JsonObject fn, ItemStack stack, ModernLoot.Context ctx) {
        ItemStack other = ModernLoot.item(ModernLoot.string(fn, "item", "minecraft:air"), ctx.format);
        if (other.isEmpty()) {
            return stack;
        }
        other.setCount(stack.getCount());
        return other;
    }

    @Nullable
    private static ItemStack filtered(JsonObject fn, ItemStack stack, ModernLoot.Context ctx) {
        JsonObject filter = fn.has("item_filter") ? fn.getAsJsonObject("item_filter") : new JsonObject();
        boolean pass = ModernLoot.itemMatches(filter, stack, ctx.format);
        JsonArray list = pass && fn.has("modifier") ? ModernLoot.list(fn, "modifiers", "modifier") : ModernLoot.list(fn, "", pass ? "on_pass" : "on_fail");
        return list != null ? functions(list, stack, ctx) : stack;
    }

    /** Fortune's formulas: {@code ore_drops}, {@code uniform_bonus_count}, {@code binomial_with_bonus_count}. */
    private static ItemStack applyBonus(JsonObject fn, ItemStack stack, ModernLoot.Context ctx) {
        int level = ctx.toolLevel(ModernLoot.string(fn, "enchantment", "minecraft:fortune"));
        JsonObject params = fn.has("parameters") ? fn.getAsJsonObject("parameters") : new JsonObject();
        int count = stack.getCount();
        switch (ModernLoot.name(ModernLoot.string(fn, "formula", ""))) {
            case "ore_drops":
                if (level > 0) {
                    count *= Math.max(ctx.random.nextInt(level + 2) - 1, 0) + 1;
                }
                break;
            case "uniform_bonus_count":
                count += ctx.random.nextInt(Math.round(params.has("bonusMultiplier") ? params.get("bonusMultiplier").getAsFloat() : 1.0F) * level + 1);
                break;
            case "binomial_with_bonus_count": {
                int n = level + (params.has("extra") ? params.get("extra").getAsInt() : 0);
                float p = params.has("probability") ? params.get("probability").getAsFloat() : 0.5F;
                for (int i = 0; i < n; i++) {
                    if (ctx.random.nextFloat() < p) {
                        count++;
                    }
                }
                break;
            }
            default:
                ModernLoot.report("apply_bonus formula " + ModernLoot.string(fn, "formula", ""));
                break;
        }
        stack.setCount(count);
        return stack;
    }

    private static ItemStack looting(JsonObject fn, ItemStack stack, ModernLoot.Context ctx) {
        int looting = ctx.looting();
        if (looting <= 0 || !ctx.killedByPlayer() && ctx.legacy != null && ctx.legacy.getKiller() == null) {
            return stack;
        }
        float add = ModernLoot.floatOf(fn.get("count"), ctx, 0.0F) * looting;
        int count = stack.getCount() + Math.round(add);
        int limit = fn.has("limit") ? fn.get("limit").getAsInt() : 0;
        stack.setCount(limit > 0 ? Math.min(count, limit) : count);
        return stack;
    }

    private static ItemStack enchantRandomly(JsonObject fn, ItemStack stack, ModernLoot.Context ctx) {
        boolean book = stack.getItem() == Items.BOOK;
        List<Enchantment> options = new ArrayList<Enchantment>();
        JsonElement listed = fn.has("options") ? fn.get("options") : fn.get("enchantments");
        if (listed != null && listed.isJsonPrimitive() && listed.getAsString().startsWith("#")) {
            // An enchantment tag (1.21's #minecraft:on_random_loot): 1.12.2 has no enchantment tags, so every
            // enchantment, as 1.20's enchant_randomly with no list.
            listed = null;
        }
        if (listed != null) {
            List<String> ids = new ArrayList<String>();
            if (listed.isJsonArray()) {
                for (JsonElement o : listed.getAsJsonArray()) {
                    ids.add(o.getAsString());
                }
            } else {
                ids.add(listed.getAsString());
            }
            for (String id : ids) {
                Enchantment e = ModernLoot.enchantment(id);
                if (e != null && (book || e.canApply(stack))) {
                    options.add(e);
                }
            }
        } else {
            for (Enchantment e : Enchantment.REGISTRY) {
                if (book || e.canApply(stack)) {
                    options.add(e);
                }
            }
        }
        if (options.isEmpty()) {
            return stack;
        }
        Enchantment e = options.get(ctx.random.nextInt(options.size()));
        int level = MathHelper.getInt(ctx.random, e.getMinLevel(), e.getMaxLevel());
        return enchant(stack, Collections.singletonList(new EnchantmentData(e, level)));
    }

    private static ItemStack enchant(ItemStack stack, List<EnchantmentData> list) {
        if (list.isEmpty()) {
            return stack;
        }
        ItemStack out = stack;
        if (stack.getItem() == Items.BOOK) {
            out = new ItemStack(Items.ENCHANTED_BOOK, stack.getCount());
        }
        for (EnchantmentData d : list) {
            if (out.getItem() == Items.ENCHANTED_BOOK) {
                ItemEnchantedBook.addEnchantment(out, d);
            } else {
                out.addEnchantment(d.enchantment, d.enchantmentLevel);
            }
        }
        return out;
    }

    /**
     * {@code set_lore}: lines as the components codec reads text. 1.14-1.20.4 append unless {@code replace} is true;
     * 1.20.5 on apply a list operation ({@code mode}, {@code replace_all} when unset).
     */
    private static ItemStack setLore(JsonObject fn, ItemStack stack) {
        if (!fn.has("lore") || !fn.get("lore").isJsonArray()) {
            return stack;
        }
        JsonObject c = new JsonObject();
        c.add("minecraft:lore", fn.get("lore"));
        ItemStack lines = Components.apply(new ItemStack(Items.STICK), c, null);
        List<NBTBase> values = new ArrayList<NBTBase>();
        NBTTagList made = lines.getSubCompound("display") == null ? new NBTTagList()
                : lines.getSubCompound("display").getTagList("Lore", 8);
        for (int i = 0; i < made.tagCount(); i++) {
            values.add(made.get(i));
        }
        List<NBTBase> old = new ArrayList<NBTBase>();
        NBTTagCompound display = stack.getSubCompound("display");
        NBTTagList had = display == null ? new NBTTagList() : display.getTagList("Lore", 8);
        for (int i = 0; i < had.tagCount(); i++) {
            old.add(had.get(i));
        }
        List<NBTBase> result;
        if (fn.has("mode")) {
            result = ItemFunctions.listOperation(fn, old, values);
        } else if (fn.has("replace") && !fn.get("replace").getAsBoolean()) {
            result = new ArrayList<NBTBase>(old);
            result.addAll(values);
        } else {
            result = values;
        }
        NBTTagList lore = new NBTTagList();
        for (NBTBase b : result) {
            lore.appendTag(b);
        }
        stack.getOrCreateSubCompound("display").setTag("Lore", lore);
        return stack;
    }

    /** 1.20.5's {@code value}, or 1.21.4's {@code floats} list's first value: what a 1.14 model reads. */
    private static ItemStack setCustomModelData(JsonObject fn, ItemStack stack, ModernLoot.Context ctx) {
        JsonElement value = fn.get("value");
        if (value == null && fn.has("floats") && fn.get("floats").isJsonObject()) {
            JsonArray values = fn.getAsJsonObject("floats").getAsJsonArray("values");
            value = values == null || values.size() == 0 ? null : values.get(0);
        }
        if (value == null) {
            return stack;
        }
        JsonObject c = new JsonObject();
        c.addProperty("minecraft:custom_model_data", Math.round(ModernLoot.floatOf(value, ctx, 0.0F)));
        return Components.apply(stack, c, ctx.format);
    }

    /** {@code set_stew_effect}: one of the effects, at random, as today's game picks it. */
    private static ItemStack setStewEffect(JsonObject fn, ItemStack stack, ModernLoot.Context ctx) {
        JsonArray effects = fn.has("effects") && fn.get("effects").isJsonArray() ? fn.getAsJsonArray("effects") : new JsonArray();
        if (effects.size() == 0) {
            return stack;
        }
        JsonObject e = effects.get(ctx.random.nextInt(effects.size())).getAsJsonObject();
        JsonObject effect = new JsonObject();
        String id = ModernLoot.string(e, "type", "");
        Potion p = Potion.getPotionFromResourceLocation(ResourceIds.full(id));
        // Seconds, made ticks unless the effect is instant (saturation), as SetStewEffectFunction does.
        int seconds = ModernLoot.intOf(e.get("duration"), ctx, 8);
        effect.addProperty("id", id);
        effect.addProperty("duration", p != null && p.isInstant() ? seconds : seconds * 20);
        JsonArray list = new JsonArray();
        list.add(effect);
        JsonObject c = new JsonObject();
        c.add("minecraft:suspicious_stew_effects", list);
        return Components.apply(stack, c, ctx.format);
    }

    private static ItemStack withOldTag(ItemStack stack, @Nullable JsonElement tag, ModernLoot.Context ctx) {
        if (tag == null) {
            return stack;
        }
        NBTTagCompound nbt = Components.nbt(tag.isJsonPrimitive() ? tag : new JsonPrimitive(tag.toString()));
        if (nbt == null) {
            ModernLoot.report("bad nbt " + tag);
            return stack;
        }
        return Components.applyOldTag(stack, nbt, ctx.format);
    }

    private static ItemStack withTag(ItemStack stack, @Nullable JsonElement tag) {
        if (tag == null) {
            return stack;
        }
        try {
            NBTTagCompound nbt = Snbt.ofPack(tag.isJsonPrimitive() ? tag.getAsString() : tag.toString());
            NBTTagCompound mine = stack.hasTagCompound() ? stack.getTagCompound() : new NBTTagCompound();
            mine.merge(nbt);
            stack.setTagCompound(mine);
        } catch (NBTException e) {
            ModernLoot.report("bad nbt " + tag);
        }
        return stack;
    }
}
