package com.exiledradio.backportcore.enchantment;

import com.exiledradio.backportcore.tag.Tags;

import com.google.gson.JsonElement;

import net.minecraft.enchantment.Enchantment;
import net.minecraft.entity.Entity;
import net.minecraft.entity.EntityLivingBase;
import net.minecraft.entity.EnumCreatureAttribute;
import net.minecraft.inventory.EntityEquipmentSlot;
import net.minecraft.item.ItemStack;
import net.minecraft.util.DamageSource;

import java.util.ArrayList;
import java.util.List;
import java.util.Random;

/**
 * Where data pack values reach 1.12.2's enchantment code. Each hook gets the value the code worked out and returns it
 * unchanged unless a data pack changed that field of that enchantment ({@link ModernEnchantments}): with no pack, every
 * hook is one map lookup that finds nothing.
 *
 * <ul>
 * <li>P150: the return of each getter in {@code Enchantment} and every subclass (max level, costs, rarity, items,
 *     exclusive set, treasure, curse, protection, damage, slots).</li>
 * <li>P151: {@code EnchantmentData}'s weight (the enchanting table's pick).</li>
 * <li>P152: the attacker and target around {@code EnchantmentHelper.getModifierForCreature} in a player's and a
 *     mob's melee attack, for {@code damage} effects that test them.</li>
 * <li>P153: {@code ItemStack.attemptDamageItem}'s amount, for {@code item_damage} effects.</li>
 * </ul>
 *
 * @since 1.9.0
 */
public final class EnchantmentHooks {

    private EnchantmentHooks() {
    }

    // ---- P150

    public static int maxLevel(int code, Enchantment e) {
        ModernEnchantments.Change c = ModernEnchantments.change(e);
        return c != null && c.maxLevel ? c.def.maxLevel : code;
    }

    public static int minCost(int code, Enchantment e, int level) {
        ModernEnchantments.Change c = ModernEnchantments.change(e);
        return c != null && c.cost ? c.def.minCost(level) : code;
    }

    public static int maxCost(int code, Enchantment e, int level) {
        ModernEnchantments.Change c = ModernEnchantments.change(e);
        return c != null && c.cost ? c.def.maxCost(level) : code;
    }

    public static Enchantment.Rarity rarity(Enchantment.Rarity code, Enchantment e) {
        ModernEnchantments.Change c = ModernEnchantments.change(e);
        return c != null && c.anvil ? DataEnchantment.rarityFor(c.def.anvilCost) : code;
    }

    /** {@code canApplyTogether(other)}: with a pack's exclusive set, any other enchantment not in it. */
    public static boolean compatible(boolean code, Enchantment e, Enchantment other) {
        ModernEnchantments.Change c = ModernEnchantments.change(e);
        return c != null && c.exclusive ? other != e && !c.def.excludes(other) : code;
    }

    /** {@code canApply(stack)} (anvils, commands, loot): a pack's {@code supported_items}. */
    public static boolean canApply(boolean code, Enchantment e, ItemStack stack) {
        ModernEnchantments.Change c = ModernEnchantments.change(e);
        return c != null && c.supported ? c.def.supports(stack) : code;
    }

    /** {@code canApplyAtEnchantingTable(stack)}: a pack's {@code primary_items}, else its {@code supported_items}. */
    public static boolean tableApply(boolean code, Enchantment e, ItemStack stack) {
        ModernEnchantments.Change c = ModernEnchantments.change(e);
        return c != null && c.primary ? c.def.primary(stack) : code;
    }

    /**
     * {@code isTreasureEnchantment()}: when a pack changes {@code #in_enchanting_table}, an enchantment that has today's
     * file is treasure (off the table) unless the tag has it; when a pack changes {@code #treasure}, the tag decides.
     */
    public static boolean treasure(boolean code, Enchantment e) {
        if (e instanceof DataEnchantment || !touchedFor(e)) {
            return code;
        }
        if (ModernEnchantments.tagTouched("in_enchanting_table")) {
            return !Tags.enchantment("minecraft:in_enchanting_table").contains(e);
        }
        if (ModernEnchantments.tagTouched("treasure")) {
            return Tags.enchantment("minecraft:treasure").contains(e);
        }
        return code;
    }

    public static boolean curse(boolean code, Enchantment e) {
        if (e instanceof DataEnchantment || !ModernEnchantments.tagTouched("curse") || ModernEnchantments.definition(e) == null) {
            return code;
        }
        return Tags.enchantment("minecraft:curse").contains(e);
    }

    private static boolean touchedFor(Enchantment e) {
        return (ModernEnchantments.tagTouched("in_enchanting_table") || ModernEnchantments.tagTouched("treasure"))
                && ModernEnchantments.definition(e) != null;
    }

    /** {@code calcModifierDamage(level, source)}: a pack's {@code damage_protection} instead of the code's. */
    public static int protection(int code, Enchantment e, int level, DamageSource source) {
        ModernEnchantments.Change c = ModernEnchantments.change(e);
        if (c == null || !c.protection) {
            return code;
        }
        JsonElement fx = c.def.effect("damage_protection");
        return fx == null ? 0 : EnchantmentEffects.protection(fx, e, level, source);
    }

    /** {@code calcDamageByCreature(level, attribute)}: a pack's {@code damage} instead of the code's. */
    public static float damage(float code, Enchantment e, int level, EnumCreatureAttribute attribute) {
        ModernEnchantments.Change c = ModernEnchantments.change(e);
        if (c == null || !c.damage) {
            return code;
        }
        JsonElement fx = c.def.effect("damage");
        return fx == null ? 0.0F : EnchantmentEffects.meleeDamage(fx, e, level);
    }

    /** {@code getEntityEquipment(entity)}: the stacks in a pack's slots, for a pack that changes them. */
    public static List<ItemStack> equipment(List<ItemStack> code, Enchantment e, EntityLivingBase entity) {
        EnchantmentDef def;
        if (e instanceof DataEnchantment) {
            def = ((DataEnchantment) e).def();
            if (def == null) {
                return code;
            }
        } else {
            ModernEnchantments.Change c = ModernEnchantments.change(e);
            if (c == null || !c.slots) {
                return code;
            }
            def = c.def;
        }
        List<ItemStack> out = new ArrayList<ItemStack>();
        for (EntityEquipmentSlot slot : def.slots()) {
            ItemStack s = entity.getItemStackFromSlot(slot);
            if (!s.isEmpty()) {
                out.add(s);
            }
        }
        return out;
    }

    // ---- P151

    /** {@code EnchantmentData}'s weight: a pack's {@code weight}, else the code's rarity's weight. */
    public static int weight(int code, Enchantment e) {
        if (e instanceof DataEnchantment) {
            EnchantmentDef d = ((DataEnchantment) e).def();
            return d == null ? code : d.weight;
        }
        ModernEnchantments.Change c = ModernEnchantments.change(e);
        if (c == null) {
            return code;
        }
        if (c.weight) {
            return c.def.weight;
        }
        return c.anvil && c.codeRarity != null ? c.codeRarity.getWeight() : code;
    }

    // ---- P152

    private static final ThreadLocal<Entity[]> ATTACK = new ThreadLocal<Entity[]>();

    /** Before {@code getModifierForCreature} in a melee attack: who attacks whom. */
    public static void attackStart(EntityLivingBase attacker, Entity target) {
        ATTACK.set(new Entity[] {attacker, target});
    }

    /** After it: passes its result through. */
    public static float attackEnd(float modifier) {
        ATTACK.remove();
        return modifier;
    }

    /** @return {attacker, target} of the melee attack being worked out on this thread, or null */
    static Entity[] attack() {
        return ATTACK.get();
    }

    // ---- P153

    /** {@code attemptDamageItem}'s amount after {@code item_damage} effects (Unbreaking's own code still runs after). */
    public static int itemDamage(int amount, ItemStack stack, Random random) {
        if (amount <= 0 || !ModernEnchantments.hasComponent("item_damage") || !stack.isItemEnchanted()) {
            return amount;
        }
        return EnchantmentEffects.itemDamage(stack, amount, random);
    }
}
