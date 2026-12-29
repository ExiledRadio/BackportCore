package com.exiledradio.backportcore.structure;

import com.exiledradio.backportcore.util.ResourceIds;

import net.minecraft.block.Block;
import net.minecraft.enchantment.Enchantment;
import net.minecraft.item.EnumDyeColor;
import net.minecraft.item.Item;
import net.minecraft.item.ItemBlock;
import net.minecraft.nbt.NBTBase;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.nbt.NBTTagList;
import net.minecraft.nbt.NBTTagString;
import net.minecraft.util.ResourceLocation;
import net.minecraftforge.common.util.Constants;

import javax.annotation.Nullable;

/** A 1.12.2 stack as today's: its id, its count and its components. */
final class ItemNbt {

    private ItemNbt() {
    }

    /**
     * A 1.12.2 item stack ({@code id}, {@code Count}, {@code Damage}, {@code tag}, maybe {@code Slot}) in today's form
     * ({@code id}, {@code count}, {@code components}, {@code Slot}).
     *
     * @return the stack, or null for an empty stack or an item neither game knows
     */
    @Nullable
    static NBTTagCompound item(NBTTagCompound legacy, ModernExport.Notes notes) {
        String legacyId = legacy.getString("id");
        int count = legacy.getByte("Count");
        if (legacyId.isEmpty() || count <= 0 || "minecraft:air".equals(ResourceIds.full(legacyId))) {
            return null;
        }
        Item item = Item.getByNameOrId(legacyId);
        if (item == null || item.getRegistryName() == null) {
            notes.add("Item " + legacyId + " is not in this game: left out");
            return null;
        }
        int meta = legacy.getShort("Damage");
        NBTTagCompound tag = legacy.hasKey("tag", Constants.NBT.TAG_COMPOUND) ? legacy.getCompoundTag("tag").copy() : new NBTTagCompound();
        NBTTagCompound components = new NBTTagCompound();
        String id = itemId(item, meta, tag, components);
        if (id == null) {
            notes.add("Item " + item.getRegistryName() + ":" + meta + " has no counterpart in " + ModernIds.version() + ": left out");
            return null;
        }
        if (!id.startsWith("minecraft:")) {
            notes.add("Item " + id + " has no counterpart in " + ModernIds.version() + ": kept under its own id");
        }
        components(tag, components, notes);
        NBTTagCompound out = new NBTTagCompound();
        if (legacy.hasKey("Slot")) {
            out.setByte("Slot", legacy.getByte("Slot"));
        }
        out.setString("id", id);
        out.setInteger("count", count);
        if (!components.getKeySet().isEmpty()) {
            out.setTag("components", components);
        }
        return out;
    }

    /** Today's item id; fills {@code components} with what the metadata meant (damage, map id). */
    @Nullable
    private static String itemId(Item item, int meta, NBTTagCompound tag, NBTTagCompound components) {
        ResourceLocation rl = item.getRegistryName();
        String legacy = rl.toString();
        if (!"minecraft".equals(rl.getNamespace())) {
            String mapped = ModernItems.mappedName(item, meta);
            if (mapped != null) {
                return mapped;
            }
            String vanilla = "minecraft:" + rl.getPath();
            if (ModernIds.has("item", vanilla) && ModernItems.stack(vanilla).getItem() == item) {
                if (item.isDamageable() && meta > 0) {
                    components.setInteger("minecraft:damage", meta);
                }
                return vanilla;
            }
            if (item instanceof ItemBlock) {
                Block block = ((ItemBlock) item).getBlock();
                @SuppressWarnings("deprecation")
                ModernExport.State state = ModernExport.state(block.getStateFromMeta(item.getMetadata(meta)),
                        block.getStateFromMeta(item.getMetadata(meta)), null, new ModernExport.Notes());
                if (state.name.startsWith("minecraft:") && ModernIds.has("item", state.name)) {
                    return state.name;
                }
            }
            return legacy;
        }
        String path = rl.getPath();
        if ("spawn_egg".equals(path)) {
            NBTTagCompound entityTag = tag.getCompoundTag("EntityTag");
            String entity = ResourceIds.full(entityTag.getString("id"));
            String renamed = ModernNbt.ENTITY_RENAMES.containsKey(entity) ? ModernNbt.ENTITY_RENAMES.get(entity) : entity;
            entityTag.removeTag("id");
            if (entityTag.getKeySet().isEmpty()) {
                tag.removeTag("EntityTag");
            }
            String egg = renamed + "_spawn_egg";
            return ModernIds.has("item", egg) ? egg : null;
        }
        if ("filled_map".equals(path)) {
            components.setInteger("minecraft:map_id", meta);
            return legacy;
        }
        String id;
        if (item.isDamageable()) {
            if (meta > 0) {
                components.setInteger("minecraft:damage", meta);
            }
            String renamed = ModernItems.modernName(legacy, 0);
            id = renamed == null ? legacy : renamed;
        } else {
            String renamed = ModernItems.modernName(legacy, meta);
            if (renamed == null && !item.getHasSubtypes()) {
                renamed = ModernItems.modernName(legacy, 0);
            }
            id = renamed == null ? legacy : renamed;
        }
        return ModernIds.has("item", id) ? id : null;
    }

    /** Moves what today's game keeps as components out of a 1.12.2 {@code tag}; the rest becomes {@code custom_data}. */
    private static void components(NBTTagCompound tag, NBTTagCompound c, ModernExport.Notes notes) {
        if (tag.hasKey("display", Constants.NBT.TAG_COMPOUND)) {
            NBTTagCompound display = tag.getCompoundTag("display");
            if (display.hasKey("Name", Constants.NBT.TAG_STRING)) {
                c.setString("minecraft:custom_name", display.getString("Name"));
                display.removeTag("Name");
            }
            if (display.hasKey("Lore", Constants.NBT.TAG_LIST)) {
                c.setTag("minecraft:lore", display.getTagList("Lore", Constants.NBT.TAG_STRING).copy());
                display.removeTag("Lore");
            }
            if (display.hasKey("color", Constants.NBT.TAG_ANY_NUMERIC)) {
                c.setInteger("minecraft:dyed_color", display.getInteger("color"));
                display.removeTag("color");
            }
            if (display.getKeySet().isEmpty()) {
                tag.removeTag("display");
            }
        }
        enchantments(tag, "ench", c, "minecraft:enchantments", notes);
        enchantments(tag, "StoredEnchantments", c, "minecraft:stored_enchantments", notes);
        if (tag.getBoolean("Unbreakable")) {
            c.setTag("minecraft:unbreakable", new NBTTagCompound());
        }
        tag.removeTag("Unbreakable");
        if (tag.hasKey("RepairCost", Constants.NBT.TAG_ANY_NUMERIC)) {
            if (tag.getInteger("RepairCost") > 0) {
                c.setInteger("minecraft:repair_cost", tag.getInteger("RepairCost"));
            }
            tag.removeTag("RepairCost");
        }
        if (tag.hasKey("Potion", Constants.NBT.TAG_STRING) || tag.hasKey("CustomPotionColor")) {
            NBTTagCompound potion = new NBTTagCompound();
            if (tag.hasKey("Potion", Constants.NBT.TAG_STRING)) {
                String name = ResourceIds.full(tag.getString("Potion"));
                if (ModernIds.has("potion", name)) {
                    potion.setString("potion", name);
                }
                tag.removeTag("Potion");
            }
            if (tag.hasKey("CustomPotionColor")) {
                potion.setInteger("custom_color", tag.getInteger("CustomPotionColor"));
                tag.removeTag("CustomPotionColor");
            }
            c.setTag("minecraft:potion_contents", potion);
        }
        if (tag.hasKey("pages", Constants.NBT.TAG_LIST)) {
            NBTTagList pages = tag.getTagList("pages", Constants.NBT.TAG_STRING);
            NBTTagList out = new NBTTagList();
            boolean written = tag.hasKey("title", Constants.NBT.TAG_STRING);
            for (int i = 0; i < pages.tagCount(); i++) {
                NBTTagCompound page = new NBTTagCompound();
                page.setTag("raw", written ? TextNbt.asCompound(TextNbt.text(pages.getStringTagAt(i))) : new NBTTagString(pages.getStringTagAt(i)));
                out.appendTag(page);
            }
            NBTTagCompound book = new NBTTagCompound();
            book.setTag("pages", out);
            if (written) {
                NBTTagCompound title = new NBTTagCompound();
                title.setString("raw", tag.getString("title"));
                book.setTag("title", title);
                book.setString("author", tag.getString("author"));
                book.setInteger("generation", tag.getInteger("generation"));
                book.setByte("resolved", (byte) (tag.getBoolean("resolved") ? 1 : 0));
                c.setTag("minecraft:written_book_content", book);
            } else {
                c.setTag("minecraft:writable_book_content", book);
            }
            for (String key : new String[] {"pages", "title", "author", "generation", "resolved"}) {
                tag.removeTag(key);
            }
        }
        if (tag.hasKey("SkullOwner")) {
            NBTBase profile = tag.hasKey("SkullOwner", Constants.NBT.TAG_STRING) ? new NBTTagString(tag.getString("SkullOwner"))
                    : ModernNbt.profile(tag.getCompoundTag("SkullOwner"), "");
            if (profile != null) {
                c.setTag("minecraft:profile", profile);
            }
            tag.removeTag("SkullOwner");
        }
        if (tag.hasKey("BlockEntityTag", Constants.NBT.TAG_COMPOUND)) {
            NBTTagCompound be = tag.getCompoundTag("BlockEntityTag");
            if (be.hasKey("Patterns", Constants.NBT.TAG_LIST)) {
                c.setTag("minecraft:banner_patterns", ModernNbt.patterns(be.getTagList("Patterns", Constants.NBT.TAG_COMPOUND)));
                be.removeTag("Patterns");
            }
            if (be.hasKey("Base", Constants.NBT.TAG_ANY_NUMERIC)) {
                // A shield's color; a banner's is in its id.
                c.setString("minecraft:base_color", ModernNbt.color(EnumDyeColor.byDyeDamage(be.getInteger("Base"))));
                be.removeTag("Base");
            }
            if (be.getKeySet().isEmpty()) {
                tag.removeTag("BlockEntityTag");
            }
        }
        if (!tag.getKeySet().isEmpty()) {
            c.setTag("minecraft:custom_data", tag);
        }
    }

    private static void enchantments(NBTTagCompound tag, String key, NBTTagCompound c, String component, ModernExport.Notes notes) {
        if (!tag.hasKey(key, Constants.NBT.TAG_LIST)) {
            return;
        }
        NBTTagList list = tag.getTagList(key, Constants.NBT.TAG_COMPOUND);
        NBTTagCompound map = new NBTTagCompound();
        for (int i = 0; i < list.tagCount(); i++) {
            NBTTagCompound e = list.getCompoundTagAt(i);
            Enchantment ench = Enchantment.getEnchantmentByID(e.getShort("id"));
            if (ench == null || ench.getRegistryName() == null) {
                continue;
            }
            String name = ench.getRegistryName().toString();
            if ("minecraft:sweeping".equals(name)) {
                name = "minecraft:sweeping_edge";
            }
            if (!ModernIds.has("enchantment", name)) {
                notes.add("Enchantment " + name + " has no counterpart in " + ModernIds.version() + ": left out");
                continue;
            }
            map.setInteger(name, Math.max(1, Math.min(255, e.getShort("lvl"))));
        }
        tag.removeTag(key);
        if (!map.getKeySet().isEmpty()) {
            c.setTag(component, map);
        }
    }

    /** Converts {@code Items}, {@code Item} and {@code RecordItem} stacks in place; unknown items are left out. */
    static void convertItems(NBTTagCompound t, ModernExport.Notes notes) {
        if (t.hasKey("Items", Constants.NBT.TAG_LIST)) {
            t.setTag("Items", stacks(t.getTagList("Items", Constants.NBT.TAG_COMPOUND), notes));
        }
        for (String key : new String[] {"Item", "RecordItem"}) {
            if (t.hasKey(key, Constants.NBT.TAG_COMPOUND)) {
                NBTTagCompound s = item(t.getCompoundTag(key), notes);
                if (s == null) {
                    t.removeTag(key);
                } else {
                    t.setTag(key, s);
                }
            }
        }
    }

    private static NBTTagList stacks(NBTTagList legacy, ModernExport.Notes notes) {
        NBTTagList out = new NBTTagList();
        for (int i = 0; i < legacy.tagCount(); i++) {
            NBTTagCompound s = item(legacy.getCompoundTagAt(i), notes);
            if (s != null) {
                out.appendTag(s);
            }
        }
        return out;
    }
}
