package com.exiledradio.backportcore.datapack.component;

import com.exiledradio.backportcore.attribute.CoreAttributes;
import com.exiledradio.backportcore.datapack.PackFormat;
import com.exiledradio.backportcore.datapack.component.Components.Context;
import com.exiledradio.backportcore.loot.ModernLoot;
import com.exiledradio.backportcore.smithing.ArmorTrims;
import com.exiledradio.backportcore.structure.ModernPalette;
import com.exiledradio.backportcore.tag.EntityTypeTag;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonPrimitive;

import net.minecraft.enchantment.Enchantment;
import net.minecraft.init.Items;
import net.minecraft.item.EnumDyeColor;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NBTBase;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.nbt.NBTTagIntArray;
import net.minecraft.nbt.NBTTagList;
import net.minecraft.nbt.NBTTagString;
import net.minecraftforge.common.util.Constants;
import net.minecraftforge.fml.common.registry.EntityEntry;

import java.util.UUID;

/**
 * 1.13-1.20.4 item NBT (the {@code tag} of a stack) as 1.12.2 keeps it. What 1.13 to 1.20.4 changed and 1.12.2 reads
 * otherwise is converted; everything else is merged as it is, so 1.12.2's own NBT passes through.
 */
final class OldTag {

    /** 1.13 (pack format 4): the first format whose item NBT differs from 1.12.2's. */
    private static final PackFormat FLATTENING = PackFormat.of(4);

    private OldTag() {
    }

    /** @return true for a pack of 1.12.2 or older, whose NBT is 1.12.2's own */
    private static boolean legacy(Context ctx) {
        return ctx.format != null && FLATTENING.isAfter(ctx.format);
    }

    static ItemStack apply(ItemStack stack, NBTTagCompound tag, Context ctx) {
        if (stack.isEmpty()) {
            return stack;
        }
        if (legacy(ctx)) {
            Components.tag(stack).merge(tag);
            return stack;
        }
        if (tag.hasKey("Damage", Constants.NBT.TAG_ANY_NUMERIC)) {
            // 1.13 moved damage into the tag.
            if (stack.getItem().isDamageable()) {
                stack.setItemDamage(Math.max(0, tag.getInteger("Damage")));
            }
            tag.removeTag("Damage");
        }
        if (tag.hasKey("display", Constants.NBT.TAG_COMPOUND)) {
            display(tag.getCompoundTag("display"), ctx);
        }
        enchantments(tag, "Enchantments", "ench");
        enchantments(tag, "StoredEnchantments", "StoredEnchantments");
        if (tag.hasKey("AttributeModifiers", Constants.NBT.TAG_LIST)) {
            NBTTagList l = tag.getTagList("AttributeModifiers", Constants.NBT.TAG_COMPOUND);
            for (int i = 0; i < l.tagCount(); i++) {
                NBTTagCompound m = l.getCompoundTagAt(i);
                m.setString("AttributeName", CoreAttributes.legacyName(m.getString("AttributeName")));
                uuid(m, "UUID");
            }
        }
        String potion = null;
        if (tag.hasKey("Potion", Constants.NBT.TAG_STRING)) {
            potion = tag.getString("Potion");
            tag.removeTag("Potion");
        }
        if (tag.hasKey("custom_potion_effects", Constants.NBT.TAG_LIST)) {
            // 1.20.2's name and shape.
            tag.setTag("CustomPotionEffects", PotionComponents.effects(Nbt.toJson(tag.getTag("custom_potion_effects"))));
            tag.removeTag("custom_potion_effects");
        }
        if (tag.hasKey("effects", Constants.NBT.TAG_LIST)) {
            // 1.20.2's suspicious stew.
            JsonElement list = Nbt.toJson(tag.getTag("effects"));
            tag.removeTag("effects");
            Components.get("minecraft:suspicious_stew_effects").write(stack, list, ctx);
        }
        if (tag.hasKey("SkullOwner", Constants.NBT.TAG_COMPOUND)) {
            NBTTagCompound owner = tag.getCompoundTag("SkullOwner");
            if (owner.getTag("Id") instanceof NBTTagIntArray) {
                // 1.16 writes UUIDs as four ints.
                owner.setString("Id", uuidOf(owner.getIntArray("Id")).toString());
            }
        }
        if (tag.hasKey("BlockEntityTag", Constants.NBT.TAG_COMPOUND)) {
            blockEntity(tag.getCompoundTag("BlockEntityTag"), ctx);
        }
        if (tag.hasKey("EntityTag", Constants.NBT.TAG_COMPOUND)) {
            NBTTagCompound e = tag.getCompoundTag("EntityTag");
            if (e.hasKey("id", Constants.NBT.TAG_STRING)) {
                EntityEntry legacy = EntityTypeTag.legacy(e.getString("id"));
                if (legacy != null) {
                    e.setString("id", legacy.getRegistryName().toString());
                }
            }
        }
        if (tag.hasKey(ArmorTrims.TAG, Constants.NBT.TAG_COMPOUND)) {
            NBTTagCompound t = tag.getCompoundTag(ArmorTrims.TAG);
            tag.removeTag(ArmorTrims.TAG);
            JsonObject trim = new JsonObject();
            trim.addProperty("pattern", t.getString(ArmorTrims.PATTERN));
            trim.addProperty("material", t.getString(ArmorTrims.MATERIAL));
            stack = Components.get("minecraft:trim").write(stack, trim, ctx);
        }
        Components.tag(stack).merge(tag);
        if (potion != null) {
            ItemStack made = ModernLoot.withPotion(stack, potion);
            if (made != null) {
                stack = made;
            }
        }
        return stack;
    }

    private static void display(NBTTagCompound display, Context ctx) {
        if (display.hasKey("Name", Constants.NBT.TAG_STRING)) {
            Nbt.Text t = Nbt.text(new JsonPrimitive(display.getString("Name")), ctxOld(ctx));
            display.removeTag("Name");
            if (t != null && t.key != null) {
                display.setString("LocName", t.key);
            } else if (t != null) {
                display.setString("Name", t.text);
            }
        }
        if (display.hasKey("Lore", Constants.NBT.TAG_LIST)) {
            NBTTagList lore = display.getTagList("Lore", Constants.NBT.TAG_STRING);
            NBTTagList out = new NBTTagList();
            for (int i = 0; i < lore.tagCount(); i++) {
                Nbt.Text t = Nbt.text(new JsonPrimitive(lore.getStringTagAt(i)), ctxOld(ctx));
                out.appendTag(new NBTTagString(t == null ? "" : t.plain()));
            }
            display.setTag("Lore", out);
        }
    }

    /** Names in 1.13-1.20.4 NBT are always JSON strings, whatever the pack's format. */
    private static Context ctxOld(Context ignored) {
        return OLD_TEXT;
    }

    private static final Context OLD_TEXT = new Context(PackFormat.of(4));

    /** 1.13's enchantments by id ({@code {id: "minecraft:sharpness", lvl: 5s}}) as 1.12.2's numeric ones. */
    private static void enchantments(NBTTagCompound tag, String from, String to) {
        if (!tag.hasKey(from, Constants.NBT.TAG_LIST)) {
            return;
        }
        NBTTagList in = tag.getTagList(from, Constants.NBT.TAG_COMPOUND);
        NBTTagList out = new NBTTagList();
        for (int i = 0; i < in.tagCount(); i++) {
            NBTTagCompound e = in.getCompoundTagAt(i);
            NBTTagCompound n = new NBTTagCompound();
            if (e.hasKey("id", Constants.NBT.TAG_STRING)) {
                Enchantment ench = EnchantmentComponents.enchantment(e.getString("id"));
                if (ench == null) {
                    Components.report("enchantment " + e.getString("id"));
                    continue;
                }
                n.setShort("id", (short) Enchantment.getEnchantmentID(ench));
            } else {
                n.setShort("id", e.getShort("id"));
            }
            n.setShort("lvl", (short) Math.max(1, Math.min(255, e.getInteger("lvl"))));
            out.appendTag(n);
        }
        tag.removeTag(from);
        if (out.tagCount() > 0) {
            tag.setTag(to, out);
        }
    }

    /**
     * A block entity's item NBT: container items of any version, banner patterns and shield bases by color id
     * (1.13) or by name (1.20.5), sherds by today's item id, JSON custom names, loot tables by today's id.
     */
    static void blockEntity(NBTTagCompound be, Context ctx) {
        if (legacy(ctx)) {
            return;
        }
        // 1.13 on name the block entity; 1.12.2's item tag never does (the block says what it is).
        be.removeTag("id");
        if (be.hasKey("Items", Constants.NBT.TAG_LIST)) {
            NBTTagList items = be.getTagList("Items", Constants.NBT.TAG_COMPOUND);
            NBTTagList out = new NBTTagList();
            for (int i = 0; i < items.tagCount(); i++) {
                NBTTagCompound n = items.getCompoundTagAt(i);
                ItemStack s = Components.stack(n, ctx.format);
                if (s.isEmpty()) {
                    continue;
                }
                NBTTagCompound w = s.writeToNBT(new NBTTagCompound());
                w.setByte("Slot", n.getByte("Slot"));
                out.appendTag(w);
            }
            be.setTag("Items", out);
        }
        if (be.hasKey("Patterns", Constants.NBT.TAG_LIST)) {
            NBTTagList l = be.getTagList("Patterns", Constants.NBT.TAG_COMPOUND);
            for (int i = 0; i < l.tagCount(); i++) {
                NBTTagCompound p = l.getCompoundTagAt(i);
                p.setInteger("Color", EnumDyeColor.byMetadata(p.getInteger("Color") & 15).getDyeDamage());
            }
        }
        if (be.hasKey("patterns", Constants.NBT.TAG_LIST)) {
            JsonElement modern = Nbt.toJson(be.getTag("patterns"));
            be.removeTag("patterns");
            ItemStack holder = new ItemStack(Items.BANNER);
            Components.get("minecraft:banner_patterns").write(holder, modern, ctx);
            be.setTag("Patterns", holder.getSubCompound(StandardComponents.BLOCK_ENTITY_TAG).getTag("Patterns"));
        }
        if (be.hasKey("Base", Constants.NBT.TAG_ANY_NUMERIC)) {
            be.setInteger("Base", EnumDyeColor.byMetadata(be.getInteger("Base") & 15).getDyeDamage());
        }
        if (be.hasKey("sherds", Constants.NBT.TAG_LIST)) {
            NBTTagList l = be.getTagList("sherds", Constants.NBT.TAG_STRING);
            NBTTagList out = new NBTTagList();
            for (int i = 0; i < l.tagCount(); i++) {
                ItemStack s = ModernLoot.item(l.getStringTagAt(i), ctx.format);
                out.appendTag(new NBTTagString(s.isEmpty() ? "minecraft:brick" : String.valueOf(s.getItem().getRegistryName())));
            }
            be.setTag("sherds", out);
        }
        if (be.hasKey("CustomName", Constants.NBT.TAG_STRING) && Nbt.looksJson(be.getString("CustomName"))) {
            Nbt.Text t = Nbt.text(new JsonPrimitive(be.getString("CustomName")), ctxOld(ctx));
            if (t != null) {
                be.setString("CustomName", t.plain());
            }
        }
        if (be.hasKey("LootTable", Constants.NBT.TAG_STRING)) {
            String legacy = ModernPalette.lootTable(be.getString("LootTable"));
            if (legacy != null) {
                be.setString("LootTable", legacy);
            }
        }
    }

    /** A UUID as four ints (1.16) becomes {@code <key>Most}/{@code <key>Least}, as 1.12.2 reads it. */
    private static void uuid(NBTTagCompound c, String key) {
        NBTBase t = c.getTag(key);
        if (t instanceof NBTTagIntArray && ((NBTTagIntArray) t).getIntArray().length == 4) {
            c.removeTag(key);
            c.setUniqueId(key, uuidOf(((NBTTagIntArray) t).getIntArray()));
        }
    }

    private static UUID uuidOf(int[] a) {
        if (a.length != 4) {
            return new UUID(0L, 0L);
        }
        return new UUID((long) a[0] << 32 | a[1] & 0xFFFFFFFFL, (long) a[2] << 32 | a[3] & 0xFFFFFFFFL);
    }
}
