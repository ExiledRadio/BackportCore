package com.exiledradio.backportcore.structure;

import com.exiledradio.backportcore.mcfunction.nbt.Snbt;
import com.exiledradio.backportcore.util.ResourceIds;

import net.minecraft.enchantment.Enchantment;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NBTBase;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.nbt.NBTTagList;
import net.minecraft.nbt.NBTTagString;
import net.minecraftforge.common.util.Constants;

/** The way back: today's stacks and signs as 1.12.2 reads them. */
final class LegacyNbt {

    private LegacyNbt() {
    }

    /**
     * Today's item stack ({@code id}, {@code count}, {@code components}) in 1.12.2's form, as far as {@link ItemNbt#item}
     * writes it: the id and metadata through {@link ModernItems}, damage, name, lore, enchantments and the rest of
     * {@code custom_data}. A 1.12.2 stack is left as it is.
     */
    static void toLegacyStack(NBTTagCompound stack) {
        if (stack.hasKey("Count") || !stack.hasKey("id", Constants.NBT.TAG_STRING)) {
            return;
        }
        String modern = ResourceIds.full(stack.getString("id"));
        ItemStack s = ModernItems.stack(modern);
        int count = stack.hasKey("count") ? stack.getInteger("count") : 1;
        stack.setByte("Count", (byte) count);
        NBTTagCompound c = stack.getCompoundTag("components");
        int meta = s.isEmpty() ? 0 : s.getMetadata();
        if (c.hasKey("minecraft:damage")) {
            meta = c.getInteger("minecraft:damage");
        }
        if (!s.isEmpty() && s.getItem().getRegistryName() != null) {
            stack.setString("id", s.getItem().getRegistryName().toString());
        }
        stack.setShort("Damage", (short) meta);
        NBTTagCompound tag = c.hasKey("minecraft:custom_data", Constants.NBT.TAG_COMPOUND)
                ? c.getCompoundTag("minecraft:custom_data").copy() : new NBTTagCompound();
        NBTTagCompound display = tag.getCompoundTag("display");
        if (c.hasKey("minecraft:custom_name", Constants.NBT.TAG_STRING)) {
            display.setString("Name", c.getString("minecraft:custom_name"));
        }
        if (c.hasKey("minecraft:lore", Constants.NBT.TAG_LIST)) {
            NBTTagList lore = c.getTagList("minecraft:lore", Constants.NBT.TAG_STRING);
            if (lore.tagCount() > 0) {
                display.setTag("Lore", lore.copy());
            }
        }
        if (c.hasKey("minecraft:dyed_color", Constants.NBT.TAG_ANY_NUMERIC)) {
            display.setInteger("color", c.getInteger("minecraft:dyed_color"));
        }
        if (!display.getKeySet().isEmpty()) {
            tag.setTag("display", display);
        }
        legacyEnchantments(c, "minecraft:enchantments", tag, "ench");
        legacyEnchantments(c, "minecraft:stored_enchantments", tag, "StoredEnchantments");
        if (c.hasKey("minecraft:unbreakable")) {
            tag.setBoolean("Unbreakable", true);
        }
        if (c.hasKey("minecraft:repair_cost", Constants.NBT.TAG_ANY_NUMERIC)) {
            tag.setInteger("RepairCost", c.getInteger("minecraft:repair_cost"));
        }
        if (c.hasKey("minecraft:potion_contents", Constants.NBT.TAG_COMPOUND)) {
            NBTTagCompound p = c.getCompoundTag("minecraft:potion_contents");
            if (p.hasKey("potion", Constants.NBT.TAG_STRING)) {
                tag.setString("Potion", p.getString("potion"));
            }
        } else if (c.hasKey("minecraft:potion_contents", Constants.NBT.TAG_STRING)) {
            tag.setString("Potion", c.getString("minecraft:potion_contents"));
        }
        stack.removeTag("count");
        stack.removeTag("components");
        if (!tag.getKeySet().isEmpty()) {
            stack.setTag("tag", tag);
        }
    }

    private static void legacyEnchantments(NBTTagCompound c, String component, NBTTagCompound tag, String key) {
        if (!c.hasKey(component, Constants.NBT.TAG_COMPOUND)) {
            return;
        }
        NBTTagCompound map = c.getCompoundTag(component);
        // 1.20.5 to 1.21.4 wrote {levels:{...}}.
        if (map.hasKey("levels", Constants.NBT.TAG_COMPOUND)) {
            map = map.getCompoundTag("levels");
        }
        NBTTagList list = new NBTTagList();
        for (String name : map.getKeySet()) {
            String legacy = "minecraft:sweeping_edge".equals(name) ? "minecraft:sweeping" : name;
            Enchantment ench = Enchantment.getEnchantmentByLocation(legacy);
            if (ench == null) {
                continue;
            }
            NBTTagCompound e = new NBTTagCompound();
            e.setShort("id", (short) Enchantment.getEnchantmentID(ench));
            e.setShort("lvl", (short) map.getInteger(name));
            list.appendTag(e);
        }
        if (list.tagCount() > 0) {
            tag.setTag(key, list);
        }
    }

    /** Today's {@code front_text} (or 1.13's JSON lines, which 1.12.2 reads as they are) to {@code Text1}..{@code Text4}. */
    static void toLegacySign(NBTTagCompound tile) {
        if (!tile.hasKey("front_text", Constants.NBT.TAG_COMPOUND) || tile.hasKey("Text1")) {
            return;
        }
        NBTTagList messages = (NBTTagList) tile.getCompoundTag("front_text").getTag("messages");
        for (int i = 0; i < 4; i++) {
            NBTBase line = messages != null && i < messages.tagCount() ? Snbt.unwrap(messages.get(i)) : new NBTTagString("");
            tile.setString("Text" + (i + 1), TextNbt.json(line));
        }
        tile.removeTag("front_text");
        tile.removeTag("back_text");
        tile.removeTag("is_waxed");
    }
}
