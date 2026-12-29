package com.exiledradio.backportcore.enchantment;

import com.exiledradio.backportcore.datapack.PackFormat;
import com.exiledradio.backportcore.loot.ModernLoot;
import com.exiledradio.backportcore.structure.ModernItems;
import com.exiledradio.backportcore.tag.Tags;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;

import net.minecraft.enchantment.Enchantment;
import net.minecraft.inventory.EntityEquipmentSlot;
import net.minecraft.item.ItemStack;
import net.minecraft.util.ResourceLocation;

import javax.annotation.Nullable;
import java.util.ArrayList;
import java.util.Collections;
import java.util.EnumSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * One enchantment file of 1.21 on (format 48 on, the only enchantment format): its description, items, weight,
 * levels, costs, anvil cost, slots, exclusive set and effects. Plain values read once; item and enchantment sets
 * are read on use, so tags reloads count.
 *
 * @since 1.9.0
 */
public final class EnchantmentDef {

    /** Today's id of the file ({@code minecraft:sharpness}, {@code veinminer-enchantment:veinminer}). */
    public final ResourceLocation id;
    public final JsonObject json;
    /** The pack's format; null for Core's built-in file or a mod jar's. */
    @Nullable
    public final PackFormat format;
    /** Where the file is, for messages. */
    public final String source;

    public final int maxLevel;
    public final int weight;
    public final int anvilCost;
    private final int minBase;
    private final int minPer;
    private final int maxBase;
    private final int maxPer;
    private final Set<EntityEquipmentSlot> slots;
    /** Effect component (without {@code minecraft:}) to its JSON, in file order. */
    public final Map<String, JsonElement> effects;

    public EnchantmentDef(ResourceLocation id, JsonObject json, @Nullable PackFormat format, String source) {
        this.id = id;
        this.json = json;
        this.format = format;
        this.source = source;
        this.maxLevel = Math.max(1, Math.min(255, intOf(json, "max_level", 1)));
        this.weight = Math.max(1, Math.min(1024, intOf(json, "weight", 1)));
        this.anvilCost = Math.max(0, intOf(json, "anvil_cost", 1));
        JsonObject min = obj(json, "min_cost");
        JsonObject max = obj(json, "max_cost");
        this.minBase = intOf(min, "base", 1);
        this.minPer = intOf(min, "per_level_above_first", 0);
        this.maxBase = intOf(max, "base", this.minBase + 20);
        this.maxPer = intOf(max, "per_level_above_first", this.minPer);
        this.slots = slots(json.get("slots"));
        Map<String, JsonElement> fx = new LinkedHashMap<String, JsonElement>();
        JsonObject effects = obj(json, "effects");
        for (Map.Entry<String, JsonElement> e : effects.entrySet()) {
            fx.put(ModernLoot.name(e.getKey()), e.getValue());
        }
        this.effects = Collections.unmodifiableMap(fx);
    }

    public int minCost(int level) {
        return this.minBase + this.minPer * (level - 1);
    }

    public int maxCost(int level) {
        return this.maxBase + this.maxPer * (level - 1);
    }

    /** @return the 1.12.2 slots the enchantment works in */
    public Set<EntityEquipmentSlot> slots() {
        return this.slots;
    }

    public EntityEquipmentSlot[] slotArray() {
        return this.slots.toArray(new EntityEquipmentSlot[0]);
    }

    /** @return true if the stack is one of {@code supported_items} */
    public boolean supports(ItemStack stack) {
        return items(this.json.get("supported_items"), stack, this.format);
    }

    /** @return true if the enchanting table offers it for the stack: {@code primary_items}, else {@code supported_items} */
    public boolean primary(ItemStack stack) {
        JsonElement p = this.json.get("primary_items");
        return p == null || p.isJsonNull() ? supports(stack) : items(p, stack, this.format);
    }

    /** @return true if {@code exclusive_set} has the other enchantment */
    public boolean excludes(Enchantment other) {
        return enchantments(this.json.get("exclusive_set"), other);
    }

    /** @return the tag {@code exclusive_set} names, or null for a list or none */
    @Nullable
    public String exclusiveTag() {
        JsonElement e = this.json.get("exclusive_set");
        return e != null && e.isJsonPrimitive() && e.getAsString().startsWith("#") ? e.getAsString().substring(1) : null;
    }

    @Nullable
    public JsonElement effect(String component) {
        return this.effects.get(component);
    }

    // ---- holder sets

    /** An item holder set: {@code "#tag"}, one id, or a list of ids. */
    public static boolean items(@Nullable JsonElement set, ItemStack stack, @Nullable PackFormat format) {
        if (set == null || set.isJsonNull() || stack.isEmpty()) {
            return false;
        }
        if (set.isJsonArray()) {
            for (JsonElement e : set.getAsJsonArray()) {
                if (items(e, stack, format)) {
                    return true;
                }
            }
            return false;
        }
        String s = set.getAsString();
        if (s.startsWith("#")) {
            return Tags.item(s.substring(1)).contains(stack);
        }
        ItemStack want = ModernLoot.item(s, format);
        return !want.isEmpty() && want.getItem() == stack.getItem()
                && (!want.getHasSubtypes() || want.getMetadata() == stack.getMetadata())
                && ModernItems.sameEgg(want, stack);
    }

    /** An enchantment holder set: {@code "#tag"}, one id, or a list of ids. */
    public static boolean enchantments(@Nullable JsonElement set, Enchantment e) {
        if (set == null || set.isJsonNull() || e == null) {
            return false;
        }
        if (set.isJsonArray()) {
            for (JsonElement x : set.getAsJsonArray()) {
                if (enchantments(x, e)) {
                    return true;
                }
            }
            return false;
        }
        String s = set.getAsString();
        if (s.startsWith("#")) {
            return Tags.enchantment(s.substring(1)).contains(e);
        }
        return ModernEnchantments.resolve(s) == e;
    }

    /** 1.21's slot groups to 1.12.2's slots ({@code body} and {@code saddle}: none on 1.12.2's equipment). */
    static Set<EntityEquipmentSlot> slots(@Nullable JsonElement e) {
        Set<EntityEquipmentSlot> out = EnumSet.noneOf(EntityEquipmentSlot.class);
        if (e == null || e.isJsonNull()) {
            return out;
        }
        List<String> names = new ArrayList<String>();
        if (e.isJsonArray()) {
            for (JsonElement s : e.getAsJsonArray()) {
                names.add(s.getAsString());
            }
        } else {
            names.add(e.getAsString());
        }
        for (String n : names) {
            switch (n) {
                case "any":
                    Collections.addAll(out, EntityEquipmentSlot.values());
                    break;
                case "hand":
                    out.add(EntityEquipmentSlot.MAINHAND);
                    out.add(EntityEquipmentSlot.OFFHAND);
                    break;
                case "mainhand":
                    out.add(EntityEquipmentSlot.MAINHAND);
                    break;
                case "offhand":
                    out.add(EntityEquipmentSlot.OFFHAND);
                    break;
                case "armor":
                    out.add(EntityEquipmentSlot.HEAD);
                    out.add(EntityEquipmentSlot.CHEST);
                    out.add(EntityEquipmentSlot.LEGS);
                    out.add(EntityEquipmentSlot.FEET);
                    break;
                case "head":
                    out.add(EntityEquipmentSlot.HEAD);
                    break;
                case "chest":
                    out.add(EntityEquipmentSlot.CHEST);
                    break;
                case "legs":
                    out.add(EntityEquipmentSlot.LEGS);
                    break;
                case "feet":
                    out.add(EntityEquipmentSlot.FEET);
                    break;
                default:
                    break;
            }
        }
        return out;
    }

    // ---- json

    static JsonObject obj(@Nullable JsonObject o, String key) {
        return o != null && o.has(key) && o.get(key).isJsonObject() ? o.getAsJsonObject(key) : new JsonObject();
    }

    static int intOf(@Nullable JsonObject o, String key, int fallback) {
        if (o == null || !o.has(key) || !o.get(key).isJsonPrimitive()) {
            return fallback;
        }
        try {
            return o.get(key).getAsInt();
        } catch (NumberFormatException e) {
            return Math.round(o.get(key).getAsFloat());
        }
    }

    /** @return the effects of a component as a list (a component is a list, or one object for {@code attributes}' kin) */
    static JsonArray list(@Nullable JsonElement e) {
        if (e == null || e.isJsonNull()) {
            return new JsonArray();
        }
        if (e.isJsonArray()) {
            return e.getAsJsonArray();
        }
        JsonArray a = new JsonArray();
        a.add(e);
        return a;
    }

    @Override
    public String toString() {
        return this.id + " (" + this.source + ")";
    }
}
