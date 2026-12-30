package com.exiledradio.backportcore.enchantment;

import com.exiledradio.backportcore.tag.Tags;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;

import net.minecraft.enchantment.EnumEnchantmentType;
import net.minecraft.enchantment.Enchantment;
import net.minecraft.entity.EntityLivingBase;
import net.minecraft.entity.EnumCreatureAttribute;
import net.minecraft.inventory.EntityEquipmentSlot;
import net.minecraft.item.ItemStack;
import net.minecraft.util.DamageSource;
import net.minecraft.util.ResourceLocation;
import net.minecraft.util.text.TextFormatting;
import net.minecraft.util.text.translation.I18n;
import net.minecraftforge.registries.IForgeRegistryEntry;

import java.lang.reflect.Field;
import java.util.ArrayList;
import java.util.List;

import javax.annotation.Nullable;

/**
 * An enchantment a data pack adds: every value from its file ({@link EnchantmentDef}), its effects run by
 * {@link EnchantmentEffects}. Registered under the file's id at startup ({@link ModernEnchantments}). A placeholder
 * (no file: its pack is gone) does nothing, is never offered, and keeps the id's numeric id for the worlds that have it.
 *
 * @since 1.9.0
 */
@SuppressWarnings("deprecation")
public final class DataEnchantment extends Enchantment {

    @Nullable
    private volatile EnchantmentDef def;
    /** The max level a placeholder shows its books with. */
    int placeholderLevel = 1;

    DataEnchantment(ResourceLocation id, @Nullable EnchantmentDef def) {
        super(rarity(def), EnumEnchantmentType.ALL, def == null ? new EntityEquipmentSlot[0] : def.slotArray());
        this.def = def;
        name(this, id);
        setName(id.getNamespace() + "." + id.getPath());
    }

    /** @return the file in force (a world's pack may change it), or null for a placeholder */
    @Nullable
    public EnchantmentDef def() {
        return this.def;
    }

    /**
     * The registry name, set without {@code setRegistryName}: that warns ("Potentially Dangerous alternative prefix")
     * for every pack enchantment, as Core registers them under the pack's namespace.
     */
    private static void name(DataEnchantment e, ResourceLocation id) {
        try {
            Field f = IForgeRegistryEntry.Impl.class.getDeclaredField("registryName");
            f.setAccessible(true);
            f.set(e, id);
        } catch (ReflectiveOperationException | RuntimeException ex) {
            e.setRegistryName(id);
        }
    }

    public boolean isPlaceholder() {
        return this.def == null;
    }

    /** After a load: the values of the topmost file now; none, and it is a placeholder until a world's packs have one. */
    void refresh() {
        EnchantmentDef now = ModernEnchantments.definition(this);
        if (now == null && this.def != null) {
            this.placeholderLevel = this.def.maxLevel;
        }
        this.def = now;
    }

    /** The file's slots: the constructor's are those of the file then, and a placeholder has none. */
    @Override
    public List<ItemStack> getEntityEquipment(EntityLivingBase entity) {
        List<ItemStack> out = new ArrayList<ItemStack>();
        EnchantmentDef d = this.def;
        for (EntityEquipmentSlot slot : d == null ? new EntityEquipmentSlot[0] : d.slotArray()) {
            ItemStack stack = entity.getItemStackFromSlot(slot);
            if (!stack.isEmpty()) {
                out.add(stack);
            }
        }
        return out;
    }

    /** 1.21's anvil cost as 1.12.2's rarity: 1 common, 2 uncommon, 4 rare, 8 very rare (the nearest). */
    static Rarity rarity(@Nullable EnchantmentDef def) {
        return def == null ? Rarity.VERY_RARE : rarityFor(def.anvilCost);
    }

    static Rarity rarityFor(int anvilCost) {
        if (anvilCost <= 1) {
            return Rarity.COMMON;
        }
        if (anvilCost <= 2) {
            return Rarity.UNCOMMON;
        }
        if (anvilCost <= 5) {
            return Rarity.RARE;
        }
        return Rarity.VERY_RARE;
    }

    @Override
    public Rarity getRarity() {
        EnchantmentDef d = this.def;
        return d == null ? Rarity.VERY_RARE : rarityFor(d.anvilCost);
    }

    @Override
    public int getMaxLevel() {
        EnchantmentDef d = this.def;
        return d == null ? this.placeholderLevel : d.maxLevel;
    }

    @Override
    public int getMinEnchantability(int level) {
        EnchantmentDef d = this.def;
        return d == null ? Integer.MAX_VALUE / 2 : d.minCost(level);
    }

    @Override
    public int getMaxEnchantability(int level) {
        EnchantmentDef d = this.def;
        return d == null ? Integer.MAX_VALUE / 2 : d.maxCost(level);
    }

    @Override
    protected boolean canApplyTogether(Enchantment other) {
        EnchantmentDef d = this.def;
        return other != this && (d == null || !d.excludes(other));
    }

    @Override
    public boolean canApply(ItemStack stack) {
        EnchantmentDef d = this.def;
        return d != null && d.supports(stack);
    }

    @Override
    public boolean canApplyAtEnchantingTable(ItemStack stack) {
        EnchantmentDef d = this.def;
        return d != null && d.primary(stack);
    }

    @Override
    public boolean isAllowedOnBooks() {
        return this.def != null;
    }

    /** Off the enchanting table unless {@code #minecraft:in_enchanting_table} has it, as today's game does. */
    @Override
    public boolean isTreasureEnchantment() {
        return this.def == null || !Tags.enchantment("minecraft:in_enchanting_table").contains(this);
    }

    @Override
    public boolean isCurse() {
        return this.def != null && Tags.enchantment("minecraft:curse").contains(this);
    }

    @Override
    public int calcModifierDamage(int level, DamageSource source) {
        EnchantmentDef d = this.def;
        if (d == null) {
            return 0;
        }
        JsonElement fx = ModernEnchantments.engine(this, "damage_protection");
        return fx == null ? 0 : EnchantmentEffects.protection(fx, this, level, source);
    }

    @Override
    public float calcDamageByCreature(int level, EnumCreatureAttribute creatureType) {
        EnchantmentDef d = this.def;
        if (d == null) {
            return 0.0F;
        }
        JsonElement fx = ModernEnchantments.engine(this, "damage");
        return fx == null ? 0.0F : EnchantmentEffects.meleeDamage(fx, this, level);
    }

    @Override
    public String getTranslatedName(int level) {
        String name = description();
        if (isCurse()) {
            name = TextFormatting.RED + name;
        }
        EnchantmentDef d = this.def;
        if (level != 1 || d == null || d.maxLevel != 1) {
            name = name + " " + I18n.translateToLocal("enchantment.level." + level);
        }
        return name;
    }

    /** The file's {@code description}: a translation (its fallback when the game has no such key) or text. */
    String description() {
        EnchantmentDef d = this.def;
        if (d == null) {
            return "Removed enchantment " + getRegistryName();
        }
        String text = text(d.json.get("description"));
        return text == null || text.isEmpty() ? String.valueOf(getRegistryName()) : text;
    }

    @Nullable
    static String text(@Nullable JsonElement c) {
        if (c == null || c.isJsonNull()) {
            return null;
        }
        if (c.isJsonPrimitive()) {
            return c.getAsString();
        }
        if (c.isJsonArray()) {
            StringBuilder sb = new StringBuilder();
            for (JsonElement e : (JsonArray) c) {
                String t = text(e);
                sb.append(t == null ? "" : t);
            }
            return sb.toString();
        }
        JsonObject o = c.getAsJsonObject();
        String out;
        if (o.has("translate")) {
            String key = o.get("translate").getAsString();
            if (I18n.canTranslate(key)) {
                out = I18n.translateToLocal(key);
            } else if (o.has("fallback")) {
                out = o.get("fallback").getAsString();
            } else {
                out = key;
            }
        } else {
            out = o.has("text") ? o.get("text").getAsString() : "";
        }
        if (o.has("extra") && o.get("extra").isJsonArray()) {
            String extra = text(o.get("extra"));
            out += extra == null ? "" : extra;
        }
        return out;
    }
}
