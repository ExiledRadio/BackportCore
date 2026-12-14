package com.exiledradio.backportcore.datapack.component;

import com.exiledradio.backportcore.attribute.CoreAttributes;
import com.exiledradio.backportcore.datapack.component.Components.Component;
import com.exiledradio.backportcore.datapack.component.Components.Context;
import com.exiledradio.backportcore.datapack.registry.JukeboxSongs;
import com.exiledradio.backportcore.loot.ModernLoot;
import com.exiledradio.backportcore.smithing.ArmorTrims;
import com.exiledradio.backportcore.structure.ModernPalette;
import com.exiledradio.backportcore.tag.Tags;
import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonPrimitive;

import net.minecraft.block.Block;
import net.minecraft.block.state.IBlockState;
import net.minecraft.enchantment.Enchantment;
import net.minecraft.init.Items;
import net.minecraft.item.EnumDyeColor;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.nbt.NBTTagList;
import net.minecraft.nbt.NBTTagString;
import net.minecraft.potion.Potion;
import net.minecraft.potion.PotionType;
import net.minecraft.potion.PotionUtils;
import net.minecraft.tileentity.BannerPattern;
import net.minecraft.util.ResourceLocation;
import net.minecraft.util.text.ITextComponent;
import net.minecraft.util.text.TextComponentString;
import net.minecraftforge.common.util.Constants;
import net.minecraftforge.fml.common.ObfuscationReflectionHelper;
import net.minecraftforge.fml.common.registry.ForgeRegistries;

import javax.annotation.Nullable;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

/**
 * Core's mappings of the components 1.12.2 (or a family mod) has a place for. Each writes what 1.12.2 reads for the
 * same thing, and reads it back in today's shape (26.x).
 */
public final class StandardComponents {

    static final String BLOCK_ENTITY_TAG = "BlockEntityTag";
    static final String HIDE_FLAGS = "HideFlags";
    /** 1.12.2's HideFlags bits. */
    static final int HIDE_ENCHANTMENTS = 1;
    static final int HIDE_MODIFIERS = 2;
    static final int HIDE_UNBREAKABLE = 4;
    static final int HIDE_CAN_DESTROY = 8;
    static final int HIDE_CAN_PLACE = 16;
    static final int HIDE_OTHER = 32;
    /** 1.16's dye bit and 1.20's upgrade (trim) bit: 1.12.2 keeps them; the family's trims read 128. */
    static final int HIDE_DYE = 64;
    static final int HIDE_UPGRADES = ArmorTrims.HIDE_UPGRADES;

    /** Top-level tag keys a mapped component owns; {@code custom_data} is the rest. */
    static final Set<String> OWNED = new HashSet<String>(Arrays.asList(
            "display", "ench", "StoredEnchantments", "Unbreakable", HIDE_FLAGS, "CustomModelData", "RepairCost", "Potion",
            "CustomPotionColor", "CustomPotionEffects", "AttributeModifiers", BLOCK_ENTITY_TAG, "EntityTag", "SkullOwner",
            "Fireworks", "Explosion", "pages", "title", "author", "generation", "resolved", ArmorTrims.TAG, "instrument",
            "BundleContents", Components.BAG, "CanDestroy", "CanPlaceOn", "Recipes"));
    /** {@code BlockEntityTag} keys a mapped component owns; {@code block_entity_data} is the rest. */
    static final Set<String> OWNED_BE = new HashSet<String>(Arrays.asList(
            "Patterns", "Base", "Items", "LootTable", "LootTableSeed", "sherds"));

    private static final Set<String> VANILLA_TRIMS = new HashSet<String>(Arrays.asList(
            "sentry", "dune", "coast", "wild", "ward", "eye", "vex", "tide", "snout", "rib", "spire", "wayfinder", "shaper",
            "silence", "raiser", "host", "flow", "bolt", "quartz", "iron", "netherite", "redstone", "copper", "gold",
            "emerald", "diamond", "lapis", "amethyst", "resin"));

    private StandardComponents() {
    }

    static void registerAll() {
        reg("custom_name", new Simple() {
            public ItemStack write(ItemStack s, JsonElement v, Context ctx) {
                Nbt.Text t = Nbt.text(v, ctx);
                if (t == null) {
                    return s;
                }
                if (t.key != null) {
                    // A bare translation stays one, so each client reads it in its own language.
                    s.setTranslatableName(t.key);
                } else {
                    s.setStackDisplayName(t.text);
                }
                return s;
            }

            public void remove(ItemStack s) {
                removeDisplay(s, "Name");
            }

            public JsonElement read(ItemStack s) {
                NBTTagCompound d = s.getSubCompound("display");
                return d != null && d.hasKey("Name", Constants.NBT.TAG_STRING) ? new JsonPrimitive(d.getString("Name")) : null;
            }
        });
        reg("item_name", new Simple() {
            public ItemStack write(ItemStack s, JsonElement v, Context ctx) {
                Nbt.Text t = Nbt.text(v, ctx);
                if (t != null) {
                    // 1.12.2 shows LocName unless the stack has a custom name, and not in italics: as item_name.
                    s.getOrCreateSubCompound("display").setString("LocName", t.key != null ? t.key : t.text);
                }
                return s;
            }

            public void remove(ItemStack s) {
                removeDisplay(s, "LocName");
            }

            public JsonElement read(ItemStack s) {
                NBTTagCompound d = s.getSubCompound("display");
                if (d == null || !d.hasKey("LocName", Constants.NBT.TAG_STRING)) {
                    return null;
                }
                JsonObject o = new JsonObject();
                o.addProperty("translate", d.getString("LocName"));
                return o;
            }
        });
        reg("lore", new Simple() {
            public ItemStack write(ItemStack s, JsonElement v, Context ctx) {
                NBTTagList lore = new NBTTagList();
                for (JsonElement line : array(v)) {
                    Nbt.Text t = Nbt.text(line, ctx);
                    lore.appendTag(new NBTTagString(t == null ? "" : t.key != null ? t.codes + t.key : t.text)); // LoreText translates a key
                }
                if (lore.tagCount() > 0) {
                    s.getOrCreateSubCompound("display").setTag("Lore", lore);
                } else {
                    remove(s);
                }
                return s;
            }

            public void remove(ItemStack s) {
                removeDisplay(s, "Lore");
            }

            public JsonElement read(ItemStack s) {
                NBTTagCompound d = s.getSubCompound("display");
                if (d == null || !d.hasKey("Lore", Constants.NBT.TAG_LIST)) {
                    return null;
                }
                NBTTagList l = d.getTagList("Lore", Constants.NBT.TAG_STRING);
                JsonArray a = new JsonArray();
                for (int i = 0; i < l.tagCount(); i++) {
                    a.add(l.getStringTagAt(i));
                }
                return a.size() == 0 ? null : a;
            }
        });
        reg("enchantments", new Enchantments("ench", HIDE_ENCHANTMENTS));
        reg("stored_enchantments", new Enchantments("StoredEnchantments", HIDE_OTHER));
        reg("damage", new Simple() {
            public ItemStack write(ItemStack s, JsonElement v, Context ctx) {
                if (s.getItem().isDamageable()) {
                    s.setItemDamage(Math.max(0, v.getAsInt()));
                }
                return s;
            }

            public void remove(ItemStack s) {
                if (s.getItem().isDamageable()) {
                    s.setItemDamage(0);
                }
            }

            public JsonElement read(ItemStack s) {
                return s.getItem().isDamageable() && s.getItemDamage() > 0 ? new JsonPrimitive(s.getItemDamage()) : null;
            }
        });
        reg("unbreakable", new Simple() {
            public ItemStack write(ItemStack s, JsonElement v, Context ctx) {
                Components.tag(s).setBoolean("Unbreakable", true);
                hide(s, HIDE_UNBREAKABLE, v);
                return s;
            }

            public void remove(ItemStack s) {
                removeKey(s, "Unbreakable");
            }

            public JsonElement read(ItemStack s) {
                return s.hasTagCompound() && s.getTagCompound().getBoolean("Unbreakable") ? new JsonObject() : null;
            }
        });
        reg("custom_model_data", new Simple() {
            public ItemStack write(ItemStack s, JsonElement v, Context ctx) {
                if (v.isJsonPrimitive()) {
                    Components.tag(s).setInteger("CustomModelData", v.getAsInt());
                    return s;
                }
                // 1.21.4: lists of floats, flags, strings and colors. The first float is what a 1.14 model reads.
                JsonObject o = v.getAsJsonObject();
                JsonArray floats = o.has("floats") ? o.getAsJsonArray("floats") : new JsonArray();
                if (floats.size() > 0) {
                    Components.tag(s).setInteger("CustomModelData", Math.round(floats.get(0).getAsFloat()));
                }
                boolean whole = floats.size() == 0 || floats.get(0).getAsFloat() == Math.round(floats.get(0).getAsFloat());
                if (floats.size() > 1 || !whole || o.has("flags") || o.has("strings") || o.has("colors")) {
                    Components.bag(s, "minecraft:custom_model_data", v);
                }
                return s;
            }

            public void remove(ItemStack s) {
                removeKey(s, "CustomModelData");
                Components.unbag(s, "minecraft:custom_model_data");
            }

            public JsonElement read(ItemStack s) {
                NBTTagCompound bag = Components.bagOf(s);
                if (bag != null && bag.hasKey("minecraft:custom_model_data")) {
                    return Nbt.toJson(bag.getTag("minecraft:custom_model_data"));
                }
                if (!s.hasTagCompound() || !s.getTagCompound().hasKey("CustomModelData", Constants.NBT.TAG_ANY_NUMERIC)) {
                    return null;
                }
                JsonObject o = new JsonObject();
                JsonArray floats = new JsonArray();
                floats.add((float) s.getTagCompound().getInteger("CustomModelData"));
                o.add("floats", floats);
                return o;
            }
        });
        reg("dyed_color", new Simple() {
            public ItemStack write(ItemStack s, JsonElement v, Context ctx) {
                int rgb = v.isJsonObject() ? v.getAsJsonObject().get("rgb").getAsInt() : color(v);
                s.getOrCreateSubCompound("display").setInteger("color", rgb);
                hide(s, HIDE_DYE, v);
                return s;
            }

            public void remove(ItemStack s) {
                removeDisplay(s, "color");
            }

            public JsonElement read(ItemStack s) {
                NBTTagCompound d = s.getSubCompound("display");
                return d != null && d.hasKey("color", Constants.NBT.TAG_ANY_NUMERIC) ? new JsonPrimitive(d.getInteger("color")) : null;
            }
        });
        reg("repair_cost", new Simple() {
            public ItemStack write(ItemStack s, JsonElement v, Context ctx) {
                if (v.getAsInt() > 0) {
                    s.setRepairCost(v.getAsInt());
                } else {
                    remove(s);
                }
                return s;
            }

            public void remove(ItemStack s) {
                removeKey(s, "RepairCost");
            }

            public JsonElement read(ItemStack s) {
                return s.getRepairCost() > 0 ? new JsonPrimitive(s.getRepairCost()) : null;
            }
        });
        reg("potion_contents", new PotionContents());
        reg("suspicious_stew_effects", new StewEffects());
        reg("attribute_modifiers", new AttributeModifiers());
        reg("jukebox_playable", new Simple() {
            public ItemStack write(ItemStack s, JsonElement v, Context ctx) {
                // 26.x: the song's id; 1.21-1.21.4: {song, show_in_tooltip}.
                hide(s, HIDE_OTHER, v);
                String song = Components.full((v.isJsonObject() ? v.getAsJsonObject().get("song") : v).getAsString());
                Components.unbag(s, "!" + JukeboxSongs.COMPONENT);
                if (song.equals(JukeboxSongs.songId(s.getItem()))) {
                    Components.unbag(s, JukeboxSongs.COMPONENT);
                } else {
                    Components.bag(s, JukeboxSongs.COMPONENT, new JsonPrimitive(song));
                }
                return s;
            }

            public void remove(ItemStack s) {
                Components.unbag(s, JukeboxSongs.COMPONENT);
                if (JukeboxSongs.playable(s)) {
                    Components.bag(s, "!" + JukeboxSongs.COMPONENT, new JsonObject());
                }
            }

            public JsonElement read(ItemStack s) {
                String song = JukeboxSongs.songId(s);
                return song == null || song.equals(JukeboxSongs.songId(s.getItem())) ? null : new JsonPrimitive(song);
            }
        });
        reg("custom_data", new Simple() {
            public ItemStack write(ItemStack s, JsonElement v, Context ctx) {
                NBTTagCompound data = Nbt.compound(v);
                if (data == null) {
                    Components.report("custom_data that does not read: " + v);
                    return s;
                }
                Components.tag(s).merge(data);
                return s;
            }

            public void remove(ItemStack s) {
                NBTTagCompound tag = s.getTagCompound();
                if (tag != null) {
                    for (String key : new ArrayList<String>(tag.getKeySet())) {
                        if (!OWNED.contains(key)) {
                            tag.removeTag(key);
                        }
                    }
                }
            }

            public JsonElement read(ItemStack s) {
                if (!s.hasTagCompound()) {
                    return null;
                }
                NBTTagCompound rest = new NBTTagCompound();
                NBTTagCompound tag = s.getTagCompound();
                for (String key : tag.getKeySet()) {
                    if (!OWNED.contains(key)) {
                        rest.setTag(key, tag.getTag(key).copy());
                    }
                }
                return rest.getKeySet().isEmpty() ? null : new JsonPrimitive(rest.toString());
            }
        });
        reg("container", new Simple() {
            public ItemStack write(ItemStack s, JsonElement v, Context ctx) {
                NBTTagList items = new NBTTagList();
                JsonArray a = array(v);
                for (int i = 0; i < a.size(); i++) {
                    JsonObject slot = a.get(i).getAsJsonObject();
                    ItemStack in = Components.stack(slot.get("item"), ctx.format);
                    if (in.isEmpty()) {
                        continue;
                    }
                    NBTTagCompound n = in.writeToNBT(new NBTTagCompound());
                    n.setByte("Slot", (byte) (slot.has("slot") ? slot.get("slot").getAsInt() : i));
                    items.appendTag(n);
                }
                s.getOrCreateSubCompound(BLOCK_ENTITY_TAG).setTag("Items", items);
                return s;
            }

            public void remove(ItemStack s) {
                removeBlockEntity(s, "Items");
            }

            public JsonElement read(ItemStack s) {
                NBTTagCompound be = s.getSubCompound(BLOCK_ENTITY_TAG);
                if (be == null || !be.hasKey("Items", Constants.NBT.TAG_LIST)) {
                    return null;
                }
                NBTTagList items = be.getTagList("Items", Constants.NBT.TAG_COMPOUND);
                JsonArray a = new JsonArray();
                for (int i = 0; i < items.tagCount(); i++) {
                    ItemStack in = new ItemStack(items.getCompoundTagAt(i));
                    if (in.isEmpty()) {
                        continue;
                    }
                    JsonObject slot = new JsonObject();
                    slot.addProperty("slot", items.getCompoundTagAt(i).getByte("Slot") & 255);
                    slot.add("item", Components.encodeStack(in));
                    a.add(slot);
                }
                return a.size() == 0 ? null : a;
            }
        });
        reg("bundle_contents", new Simple() {
            public ItemStack write(ItemStack s, JsonElement v, Context ctx) {
                NBTTagList items = new NBTTagList();
                for (JsonElement e : array(v)) {
                    ItemStack in = Components.stack(e, ctx.format);
                    if (!in.isEmpty()) {
                        items.appendTag(in.writeToNBT(new NBTTagCompound()));
                    }
                }
                // Tricky Trials' bundle.
                Components.tag(s).setTag("BundleContents", items);
                return s;
            }

            public void remove(ItemStack s) {
                removeKey(s, "BundleContents");
            }

            public JsonElement read(ItemStack s) {
                if (!s.hasTagCompound() || !s.getTagCompound().hasKey("BundleContents", Constants.NBT.TAG_LIST)) {
                    return null;
                }
                NBTTagList items = s.getTagCompound().getTagList("BundleContents", Constants.NBT.TAG_COMPOUND);
                JsonArray a = new JsonArray();
                for (int i = 0; i < items.tagCount(); i++) {
                    ItemStack in = new ItemStack(items.getCompoundTagAt(i));
                    if (!in.isEmpty()) {
                        a.add(Components.encodeStack(in));
                    }
                }
                return a.size() == 0 ? null : a;
            }
        });
        reg("container_loot", new Simple() {
            public ItemStack write(ItemStack s, JsonElement v, Context ctx) {
                JsonObject o = v.getAsJsonObject();
                String id = Components.full(ModernLoot.string(o, "loot_table", ""));
                String legacy = ModernPalette.lootTable(id);
                NBTTagCompound be = s.getOrCreateSubCompound(BLOCK_ENTITY_TAG);
                be.setString("LootTable", legacy == null ? id : legacy);
                if (o.has("seed") && o.get("seed").getAsLong() != 0L) {
                    be.setLong("LootTableSeed", o.get("seed").getAsLong());
                }
                return s;
            }

            public void remove(ItemStack s) {
                removeBlockEntity(s, "LootTable");
                removeBlockEntity(s, "LootTableSeed");
            }

            public JsonElement read(ItemStack s) {
                NBTTagCompound be = s.getSubCompound(BLOCK_ENTITY_TAG);
                if (be == null || !be.hasKey("LootTable", Constants.NBT.TAG_STRING)) {
                    return null;
                }
                JsonObject o = new JsonObject();
                String modern = ModernPalette.modernLootTable(be.getString("LootTable"));
                o.addProperty("loot_table", modern == null ? be.getString("LootTable") : modern);
                if (be.getLong("LootTableSeed") != 0L) {
                    o.addProperty("seed", be.getLong("LootTableSeed"));
                }
                return o;
            }
        });
        reg("block_entity_data", new Simple() {
            public ItemStack write(ItemStack s, JsonElement v, Context ctx) {
                NBTTagCompound data = Nbt.compound(v);
                if (data == null) {
                    return s;
                }
                data.removeTag("id");
                OldTag.blockEntity(data, ctx);
                s.getOrCreateSubCompound(BLOCK_ENTITY_TAG).merge(data);
                return s;
            }

            public void remove(ItemStack s) {
                NBTTagCompound be = s.getSubCompound(BLOCK_ENTITY_TAG);
                if (be != null) {
                    for (String key : new ArrayList<String>(be.getKeySet())) {
                        if (!OWNED_BE.contains(key)) {
                            be.removeTag(key);
                        }
                    }
                    tidy(s, BLOCK_ENTITY_TAG);
                }
            }

            public JsonElement read(ItemStack s) {
                NBTTagCompound be = s.getSubCompound(BLOCK_ENTITY_TAG);
                if (be == null) {
                    return null;
                }
                NBTTagCompound rest = new NBTTagCompound();
                for (String key : be.getKeySet()) {
                    if (!OWNED_BE.contains(key)) {
                        rest.setTag(key, be.getTag(key).copy());
                    }
                }
                return rest.getKeySet().isEmpty() ? null : new JsonPrimitive(rest.toString());
            }
        });
        reg("entity_data", new Simple() {
            public ItemStack write(ItemStack s, JsonElement v, Context ctx) {
                NBTTagCompound data = Nbt.compound(v);
                if (data == null) {
                    return s;
                }
                if (s.getItem() == Items.SPAWN_EGG) {
                    // The egg's mob is its item today; the id the pack names is today's.
                    String id = data.getString("id");
                    data.removeTag("id");
                    if (!id.isEmpty()) {
                        net.minecraftforge.fml.common.registry.EntityEntry legacy = com.exiledradio.backportcore.tag.EntityTypeTag.legacy(id);
                        s.getOrCreateSubCompound("EntityTag").setString("id", legacy == null ? Components.full(id) : legacy.getRegistryName().toString());
                    }
                }
                s.getOrCreateSubCompound("EntityTag").merge(data);
                return s;
            }

            public void remove(ItemStack s) {
                if (s.getItem() == Items.SPAWN_EGG) {
                    NBTTagCompound e = s.getSubCompound("EntityTag");
                    if (e != null) {
                        for (String key : new ArrayList<String>(e.getKeySet())) {
                            if (!"id".equals(key)) {
                                e.removeTag(key);
                            }
                        }
                    }
                } else {
                    removeKey(s, "EntityTag");
                }
            }

            public JsonElement read(ItemStack s) {
                NBTTagCompound e = s.getSubCompound("EntityTag");
                if (e == null) {
                    return null;
                }
                NBTTagCompound copy = e.copy();
                if (s.getItem() == Items.SPAWN_EGG) {
                    copy.removeTag("id");
                }
                return copy.getKeySet().isEmpty() ? null : new JsonPrimitive(copy.toString());
            }
        });
        reg("profile", new Simple() {
            public ItemStack write(ItemStack s, JsonElement v, Context ctx) {
                if (v.isJsonPrimitive()) {
                    Components.tag(s).setString("SkullOwner", v.getAsString());
                    return s;
                }
                JsonObject o = v.getAsJsonObject();
                NBTTagCompound owner = new NBTTagCompound();
                if (o.has("name")) {
                    owner.setString("Name", o.get("name").getAsString());
                }
                if (o.has("id")) {
                    owner.setString("Id", uuid(o.get("id")).toString());
                }
                if (o.has("properties")) {
                    NBTTagCompound props = new NBTTagCompound();
                    JsonElement p = o.get("properties");
                    if (p.isJsonArray()) {
                        for (JsonElement e : p.getAsJsonArray()) {
                            JsonObject po = e.getAsJsonObject();
                            property(props, ModernLoot.string(po, "name", ""), ModernLoot.string(po, "value", ""),
                                    po.has("signature") ? po.get("signature").getAsString() : null);
                        }
                    } else {
                        // The 1.20.5 map form: {name: [value, ...]}.
                        for (Map.Entry<String, JsonElement> e : p.getAsJsonObject().entrySet()) {
                            for (JsonElement val : array(e.getValue())) {
                                property(props, e.getKey(), val.getAsString(), null);
                            }
                        }
                    }
                    owner.setTag("Properties", props);
                }
                Components.tag(s).setTag("SkullOwner", owner);
                return s;
            }

            public void remove(ItemStack s) {
                removeKey(s, "SkullOwner");
            }

            public JsonElement read(ItemStack s) {
                if (!s.hasTagCompound() || !s.getTagCompound().hasKey("SkullOwner")) {
                    return null;
                }
                JsonObject o = new JsonObject();
                if (s.getTagCompound().hasKey("SkullOwner", Constants.NBT.TAG_STRING)) {
                    o.addProperty("name", s.getTagCompound().getString("SkullOwner"));
                    return o;
                }
                NBTTagCompound owner = s.getTagCompound().getCompoundTag("SkullOwner");
                if (owner.hasKey("Name", Constants.NBT.TAG_STRING)) {
                    o.addProperty("name", owner.getString("Name"));
                }
                if (owner.hasKey("Id", Constants.NBT.TAG_STRING)) {
                    try {
                        o.add("id", uuidInts(UUID.fromString(owner.getString("Id"))));
                    } catch (IllegalArgumentException ignored) {
                        // Not a UUID: left out.
                    }
                }
                NBTTagCompound props = owner.getCompoundTag("Properties");
                JsonArray out = new JsonArray();
                for (String name : props.getKeySet()) {
                    NBTTagList l = props.getTagList(name, Constants.NBT.TAG_COMPOUND);
                    for (int i = 0; i < l.tagCount(); i++) {
                        JsonObject p = new JsonObject();
                        p.addProperty("name", name);
                        p.addProperty("value", l.getCompoundTagAt(i).getString("Value"));
                        if (l.getCompoundTagAt(i).hasKey("Signature", Constants.NBT.TAG_STRING)) {
                            p.addProperty("signature", l.getCompoundTagAt(i).getString("Signature"));
                        }
                        out.add(p);
                    }
                }
                if (out.size() > 0) {
                    o.add("properties", out);
                }
                return o;
            }
        });
        reg("banner_patterns", new Simple() {
            public ItemStack write(ItemStack s, JsonElement v, Context ctx) {
                NBTTagList list = new NBTTagList();
                for (JsonElement e : array(v)) {
                    JsonObject p = e.getAsJsonObject();
                    JsonElement id = p.get("pattern");
                    String hash = id != null && id.isJsonPrimitive() ? bannerHash(id.getAsString()) : null;
                    EnumDyeColor color = dye(ModernLoot.string(p, "color", "white"));
                    if (hash == null || color == null) {
                        Components.report("banner pattern " + p);
                        continue;
                    }
                    NBTTagCompound layer = new NBTTagCompound();
                    layer.setString("Pattern", hash);
                    layer.setInteger("Color", color.getDyeDamage());
                    list.appendTag(layer);
                }
                s.getOrCreateSubCompound(BLOCK_ENTITY_TAG).setTag("Patterns", list);
                return s;
            }

            public void remove(ItemStack s) {
                removeBlockEntity(s, "Patterns");
            }

            public JsonElement read(ItemStack s) {
                NBTTagCompound be = s.getSubCompound(BLOCK_ENTITY_TAG);
                if (be == null || !be.hasKey("Patterns", Constants.NBT.TAG_LIST)) {
                    return null;
                }
                NBTTagList l = be.getTagList("Patterns", Constants.NBT.TAG_COMPOUND);
                JsonArray a = new JsonArray();
                for (int i = 0; i < l.tagCount(); i++) {
                    String file = bannerFile(l.getCompoundTagAt(i).getString("Pattern"));
                    if (file == null) {
                        continue;
                    }
                    JsonObject p = new JsonObject();
                    p.addProperty("pattern", "minecraft:" + file);
                    p.addProperty("color", colorName(EnumDyeColor.byDyeDamage(l.getCompoundTagAt(i).getInteger("Color") & 15)));
                    a.add(p);
                }
                return a.size() == 0 ? null : a;
            }
        });
        reg("base_color", new Simple() {
            public ItemStack write(ItemStack s, JsonElement v, Context ctx) {
                EnumDyeColor c = dye(v.getAsString());
                if (c != null) {
                    s.getOrCreateSubCompound(BLOCK_ENTITY_TAG).setInteger("Base", c.getDyeDamage());
                }
                return s;
            }

            public void remove(ItemStack s) {
                removeBlockEntity(s, "Base");
            }

            public JsonElement read(ItemStack s) {
                NBTTagCompound be = s.getSubCompound(BLOCK_ENTITY_TAG);
                return be != null && be.hasKey("Base", Constants.NBT.TAG_ANY_NUMERIC)
                        ? new JsonPrimitive(colorName(EnumDyeColor.byDyeDamage(be.getInteger("Base") & 15))) : null;
            }
        });
        reg("pot_decorations", new Simple() {
            public ItemStack write(ItemStack s, JsonElement v, Context ctx) {
                // Trails & Tales' pots: back, left, right, front by 1.12.2 item name; bricks when unknown. Today's
                // packs write a list of ids or an object by side ({"front": {"id": ...}}), a side left out is bricks.
                NBTTagList list = new NBTTagList();
                String[] sides = {"back", "left", "right", "front"};
                JsonArray a = v.isJsonObject() ? null : array(v);
                for (int i = 0; i < 4; i++) {
                    JsonElement e = a != null ? (i < a.size() ? a.get(i) : null) : v.getAsJsonObject().get(sides[i]);
                    if (e != null && e.isJsonObject()) {
                        e = e.getAsJsonObject().get("id");
                    }
                    ItemStack sherd = e != null && e.isJsonPrimitive() ? ModernLoot.item(e.getAsString(), ctx.format) : ItemStack.EMPTY;
                    Item item = sherd.isEmpty() ? Items.BRICK : sherd.getItem();
                    list.appendTag(new NBTTagString(String.valueOf(item.getRegistryName())));
                }
                s.getOrCreateSubCompound(BLOCK_ENTITY_TAG).setTag("sherds", list);
                return s;
            }

            public void remove(ItemStack s) {
                removeBlockEntity(s, "sherds");
            }

            public JsonElement read(ItemStack s) {
                NBTTagCompound be = s.getSubCompound(BLOCK_ENTITY_TAG);
                if (be == null || !be.hasKey("sherds", Constants.NBT.TAG_LIST)) {
                    return null;
                }
                NBTTagList l = be.getTagList("sherds", Constants.NBT.TAG_STRING);
                JsonArray a = new JsonArray();
                for (int i = 0; i < l.tagCount(); i++) {
                    Item item = Item.getByNameOrId(l.getStringTagAt(i));
                    a.add(item == null ? "minecraft:brick" : modernId(new ItemStack(item)));
                }
                return a;
            }
        });
        reg("trim", new Simple() {
            public ItemStack write(ItemStack s, JsonElement v, Context ctx) {
                JsonObject o = v.getAsJsonObject();
                ArmorTrims.Pattern pattern = trimPart(ArmorTrims.patterns(), ModernLoot.string(o, "pattern", ""));
                ArmorTrims.Material material = trimPart(ArmorTrims.materials(), ModernLoot.string(o, "material", ""));
                if (pattern == null || material == null) {
                    Components.report("trim " + o + " (no such pattern or material here)");
                    return s;
                }
                NBTTagCompound trim = new NBTTagCompound();
                trim.setString(ArmorTrims.PATTERN, pattern.id.toString());
                trim.setString(ArmorTrims.MATERIAL, material.id.toString());
                Components.tag(s).setTag(ArmorTrims.TAG, trim);
                hide(s, HIDE_UPGRADES, v);
                return s;
            }

            public void remove(ItemStack s) {
                removeKey(s, ArmorTrims.TAG);
            }

            public JsonElement read(ItemStack s) {
                NBTTagCompound t = s.getSubCompound(ArmorTrims.TAG);
                if (t == null) {
                    return null;
                }
                JsonObject o = new JsonObject();
                o.addProperty("pattern", vanillaTrim(t.getString(ArmorTrims.PATTERN)));
                o.addProperty("material", vanillaTrim(t.getString(ArmorTrims.MATERIAL)));
                return o;
            }
        });
        reg("provides_trim_material", new Simple() {
            public ItemStack write(ItemStack s, JsonElement v, Context ctx) {
                // A material id ("colorsplash:blaze"), kept as given so a material a pack adds later still reads;
                // an inline material (1.21.5's direct form) is kept but trims nothing (ArmorTrims reads ids only).
                Components.bag(s, ArmorTrims.PROVIDES_MATERIAL,
                        v.isJsonPrimitive() ? new JsonPrimitive(Components.full(v.getAsString())) : v);
                return s;
            }

            public void remove(ItemStack s) {
                Components.unbag(s, ArmorTrims.PROVIDES_MATERIAL);
            }

            public JsonElement read(ItemStack s) {
                NBTTagCompound bag = Components.bagOf(s);
                return bag != null && bag.hasKey(ArmorTrims.PROVIDES_MATERIAL)
                        ? Nbt.toJson(bag.getTag(ArmorTrims.PROVIDES_MATERIAL)) : null;
            }
        });
        reg("instrument", new Simple() {
            public ItemStack write(ItemStack s, JsonElement v, Context ctx) {
                if (!v.isJsonPrimitive()) {
                    // An inline instrument (1.21.2): nothing plays it here.
                    Components.bag(s, "minecraft:instrument", v);
                    return s;
                }
                // Wild Update's goat horns.
                Components.tag(s).setString("instrument", Components.full(v.getAsString()));
                return s;
            }

            public void remove(ItemStack s) {
                removeKey(s, "instrument");
                Components.unbag(s, "minecraft:instrument");
            }

            public JsonElement read(ItemStack s) {
                NBTTagCompound bag = Components.bagOf(s);
                if (bag != null && bag.hasKey("minecraft:instrument")) {
                    return Nbt.toJson(bag.getTag("minecraft:instrument"));
                }
                return s.hasTagCompound() && s.getTagCompound().hasKey("instrument", Constants.NBT.TAG_STRING)
                        ? new JsonPrimitive(s.getTagCompound().getString("instrument")) : null;
            }
        });
        reg("ominous_bottle_amplifier", new Simple() {
            public ItemStack write(ItemStack s, JsonElement v, Context ctx) {
                if (isOminousBottle(s)) {
                    // Tricky Trials keeps the amplifier as the bottle's metadata, 0 to 4.
                    s.setItemDamage(Math.max(0, Math.min(4, v.getAsInt())));
                } else {
                    Components.bag(s, "minecraft:ominous_bottle_amplifier", v);
                }
                return s;
            }

            public void remove(ItemStack s) {
                if (isOminousBottle(s)) {
                    s.setItemDamage(0);
                }
                Components.unbag(s, "minecraft:ominous_bottle_amplifier");
            }

            public JsonElement read(ItemStack s) {
                if (isOminousBottle(s)) {
                    return s.getMetadata() > 0 ? new JsonPrimitive(s.getMetadata()) : null;
                }
                NBTTagCompound bag = Components.bagOf(s);
                return bag != null && bag.hasKey("minecraft:ominous_bottle_amplifier") ? Nbt.toJson(bag.getTag("minecraft:ominous_bottle_amplifier")) : null;
            }
        });
        reg("map_id", new Simple() {
            public ItemStack write(ItemStack s, JsonElement v, Context ctx) {
                if (s.getItem() == Items.FILLED_MAP) {
                    s.setItemDamage(v.getAsInt());
                } else {
                    Components.bag(s, "minecraft:map_id", v);
                }
                return s;
            }

            public void remove(ItemStack s) {
                Components.unbag(s, "minecraft:map_id");
            }

            public JsonElement read(ItemStack s) {
                if (s.getItem() == Items.FILLED_MAP) {
                    return new JsonPrimitive(s.getMetadata());
                }
                NBTTagCompound bag = Components.bagOf(s);
                return bag != null && bag.hasKey("minecraft:map_id") ? Nbt.toJson(bag.getTag("minecraft:map_id")) : null;
            }
        });
        reg("firework_explosion", new Simple() {
            public ItemStack write(ItemStack s, JsonElement v, Context ctx) {
                Components.tag(s).setTag("Explosion", explosion(v.getAsJsonObject()));
                return s;
            }

            public void remove(ItemStack s) {
                removeKey(s, "Explosion");
            }

            public JsonElement read(ItemStack s) {
                NBTTagCompound e = s.getSubCompound("Explosion");
                return e == null ? null : explosion(e);
            }
        });
        reg("fireworks", new Simple() {
            public ItemStack write(ItemStack s, JsonElement v, Context ctx) {
                JsonObject o = v.getAsJsonObject();
                NBTTagCompound f = new NBTTagCompound();
                f.setByte("Flight", (byte) (o.has("flight_duration") ? o.get("flight_duration").getAsInt() : 0));
                NBTTagList list = new NBTTagList();
                for (JsonElement e : array(o.get("explosions"))) {
                    list.appendTag(explosion(e.getAsJsonObject()));
                }
                if (list.tagCount() > 0) {
                    f.setTag("Explosions", list);
                }
                Components.tag(s).setTag("Fireworks", f);
                return s;
            }

            public void remove(ItemStack s) {
                removeKey(s, "Fireworks");
            }

            public JsonElement read(ItemStack s) {
                NBTTagCompound f = s.getSubCompound("Fireworks");
                if (f == null) {
                    return null;
                }
                JsonObject o = new JsonObject();
                o.addProperty("flight_duration", (int) f.getByte("Flight"));
                JsonArray a = new JsonArray();
                NBTTagList l = f.getTagList("Explosions", Constants.NBT.TAG_COMPOUND);
                for (int i = 0; i < l.tagCount(); i++) {
                    a.add(explosion(l.getCompoundTagAt(i)));
                }
                o.add("explosions", a);
                return o;
            }
        });
        reg("written_book_content", new Simple() {
            public ItemStack write(ItemStack s, JsonElement v, Context ctx) {
                JsonObject o = v.getAsJsonObject();
                NBTTagCompound tag = Components.tag(s);
                if (o.has("title")) {
                    tag.setString("title", filterable(o.get("title")).getAsString());
                }
                if (o.has("author")) {
                    tag.setString("author", o.get("author").getAsString());
                }
                tag.setInteger("generation", o.has("generation") ? o.get("generation").getAsInt() : 0);
                if (o.has("resolved") && o.get("resolved").getAsBoolean()) {
                    tag.setBoolean("resolved", true);
                }
                NBTTagList pages = new NBTTagList();
                for (JsonElement p : array(o.get("pages"))) {
                    pages.appendTag(new NBTTagString(pageJson(filterable(p), ctx)));
                }
                tag.setTag("pages", pages);
                return s;
            }

            public void remove(ItemStack s) {
                for (String key : new String[] {"title", "author", "generation", "resolved", "pages"}) {
                    removeKey(s, key);
                }
            }

            public JsonElement read(ItemStack s) {
                NBTTagCompound tag = s.getTagCompound();
                if (tag == null || !tag.hasKey("title", Constants.NBT.TAG_STRING)) {
                    return null;
                }
                JsonObject o = new JsonObject();
                JsonObject title = new JsonObject();
                title.addProperty("raw", tag.getString("title"));
                o.add("title", title);
                o.addProperty("author", tag.getString("author"));
                if (tag.getInteger("generation") != 0) {
                    o.addProperty("generation", tag.getInteger("generation"));
                }
                if (tag.getBoolean("resolved")) {
                    o.addProperty("resolved", true);
                }
                JsonArray pages = new JsonArray();
                NBTTagList l = tag.getTagList("pages", Constants.NBT.TAG_STRING);
                for (int i = 0; i < l.tagCount(); i++) {
                    JsonObject page = new JsonObject();
                    JsonElement text;
                    try {
                        text = Components.parse(l.getStringTagAt(i));
                    } catch (RuntimeException e) {
                        text = new JsonPrimitive(l.getStringTagAt(i));
                    }
                    page.add("raw", text);
                    pages.add(page);
                }
                o.add("pages", pages);
                return o;
            }
        });
        reg("writable_book_content", new Simple() {
            public ItemStack write(ItemStack s, JsonElement v, Context ctx) {
                NBTTagList pages = new NBTTagList();
                for (JsonElement p : array(v.getAsJsonObject().get("pages"))) {
                    pages.appendTag(new NBTTagString(filterable(p).getAsString()));
                }
                Components.tag(s).setTag("pages", pages);
                return s;
            }

            public void remove(ItemStack s) {
                removeKey(s, "pages");
            }

            public JsonElement read(ItemStack s) {
                NBTTagCompound tag = s.getTagCompound();
                if (tag == null || tag.hasKey("title", Constants.NBT.TAG_STRING) || !tag.hasKey("pages", Constants.NBT.TAG_LIST)) {
                    return null;
                }
                JsonArray pages = new JsonArray();
                NBTTagList l = tag.getTagList("pages", Constants.NBT.TAG_STRING);
                for (int i = 0; i < l.tagCount(); i++) {
                    JsonObject page = new JsonObject();
                    page.addProperty("raw", l.getStringTagAt(i));
                    pages.add(page);
                }
                JsonObject o = new JsonObject();
                o.add("pages", pages);
                return o;
            }
        });
        reg("can_break", new CanUse("CanDestroy", HIDE_CAN_DESTROY));
        reg("can_place_on", new CanUse("CanPlaceOn", HIDE_CAN_PLACE));
        reg("recipes", new Simple() {
            public ItemStack write(ItemStack s, JsonElement v, Context ctx) {
                // The knowledge book's recipes, by id.
                NBTTagList list = new NBTTagList();
                for (JsonElement e : array(v)) {
                    list.appendTag(new NBTTagString(Components.full(e.getAsString())));
                }
                Components.tag(s).setTag("Recipes", list);
                return s;
            }

            public void remove(ItemStack s) {
                removeKey(s, "Recipes");
            }

            public JsonElement read(ItemStack s) {
                if (!s.hasTagCompound() || !s.getTagCompound().hasKey("Recipes", Constants.NBT.TAG_LIST)) {
                    return null;
                }
                NBTTagList l = s.getTagCompound().getTagList("Recipes", Constants.NBT.TAG_STRING);
                JsonArray a = new JsonArray();
                for (int i = 0; i < l.tagCount(); i++) {
                    a.add(l.getStringTagAt(i));
                }
                return a;
            }
        });
        reg("hide_additional_tooltip", new Simple() {
            public ItemStack write(ItemStack s, JsonElement v, Context ctx) {
                Components.tag(s).setInteger(HIDE_FLAGS, s.getTagCompound().getInteger(HIDE_FLAGS) | HIDE_OTHER);
                return s;
            }

            public void remove(ItemStack s) {
                clearHide(s, HIDE_OTHER);
            }

            public JsonElement read(ItemStack s) {
                // Today's shape is tooltip_display's.
                return null;
            }
        });
        reg("hide_tooltip", new Simple() {
            public ItemStack write(ItemStack s, JsonElement v, Context ctx) {
                Components.tag(s).setInteger(HIDE_FLAGS, s.getTagCompound().getInteger(HIDE_FLAGS) | 63);
                return s;
            }

            public void remove(ItemStack s) {
                clearHide(s, 63);
            }

            public JsonElement read(ItemStack s) {
                return null;
            }
        });
        reg("tooltip_display", new TooltipDisplay());
    }

    private static void reg(String id, Component c) {
        Components.register(id, c);
    }

    /** A component whose interface methods are all written out (no defaults to remember). */
    private abstract static class Simple implements Component {
    }

    // ---- enchantments

    private static final class Enchantments implements Component {

        private final String key;
        private final int hideBit;

        Enchantments(String key, int hideBit) {
            this.key = key;
            this.hideBit = hideBit;
        }

        @Override
        public ItemStack write(ItemStack s, JsonElement v, Context ctx) {
            JsonObject o = v.getAsJsonObject();
            JsonObject levels = o;
            if (o.has("levels") && o.get("levels").isJsonObject()) {
                // 1.20.5-1.21.4: {levels: {...}, show_in_tooltip}.
                levels = o.getAsJsonObject("levels");
                hide(s, this.hideBit, v);
            }
            if ("StoredEnchantments".equals(this.key) && s.getItem() == Items.BOOK) {
                s = new ItemStack(Items.ENCHANTED_BOOK, s.getCount());
            }
            NBTTagList list = new NBTTagList();
            for (Map.Entry<String, JsonElement> e : levels.entrySet()) {
                Enchantment ench = enchantment(e.getKey());
                int level = e.getValue().getAsInt();
                if (ench == null) {
                    Components.report("enchantment " + e.getKey());
                    continue;
                }
                if (level <= 0) {
                    continue;
                }
                NBTTagCompound n = new NBTTagCompound();
                n.setShort("id", (short) Enchantment.getEnchantmentID(ench));
                n.setShort("lvl", (short) Math.min(255, level));
                list.appendTag(n);
            }
            if (list.tagCount() > 0) {
                Components.tag(s).setTag(this.key, list);
            } else {
                this.remove(s);
            }
            return s;
        }

        @Override
        public void remove(ItemStack s) {
            removeKey(s, this.key);
        }

        @Nullable
        @Override
        public JsonElement read(ItemStack s) {
            if (!s.hasTagCompound() || !s.getTagCompound().hasKey(this.key, Constants.NBT.TAG_LIST)) {
                return null;
            }
            NBTTagList l = s.getTagCompound().getTagList(this.key, Constants.NBT.TAG_COMPOUND);
            JsonObject o = new JsonObject();
            for (int i = 0; i < l.tagCount(); i++) {
                Enchantment e = Enchantment.getEnchantmentByID(l.getCompoundTagAt(i).getShort("id"));
                if (e != null) {
                    o.addProperty(enchantmentId(e), l.getCompoundTagAt(i).getShort("lvl"));
                }
            }
            return o.size() == 0 ? null : o;
        }
    }

    /** @return an enchantment by today's id: 1.12.2's, else a family member's of the same name */
    @Nullable
    static Enchantment enchantment(String id) {
        String name = Components.full(id);
        if ("minecraft:sweeping_edge".equals(name)) {
            name = "minecraft:sweeping";
        }
        Enchantment e = Enchantment.getEnchantmentByLocation(name);
        if (e == null && name.startsWith("minecraft:")) {
            e = Tags.familyEnchantment(name);
        }
        return e;
    }

    /** @return today's id of an enchantment: {@code sweeping_edge}, and a family member's under {@code minecraft:} */
    static String enchantmentId(Enchantment e) {
        ResourceLocation rl = e.getRegistryName();
        if (rl == null) {
            return "minecraft:unknown";
        }
        if ("minecraft:sweeping".equals(rl.toString())) {
            return "minecraft:sweeping_edge";
        }
        if (!"minecraft".equals(rl.getNamespace()) && Tags.familyEnchantment("minecraft:" + rl.getPath()) == e) {
            return "minecraft:" + rl.getPath();
        }
        return rl.toString();
    }

    // ---- potions

    private static final class PotionContents implements Component {

        @Override
        public ItemStack write(ItemStack s, JsonElement v, Context ctx) {
            JsonObject o;
            if (v.isJsonPrimitive()) {
                o = new JsonObject();
                o.add("potion", v);
            } else {
                o = v.getAsJsonObject();
            }
            if (o.has("potion")) {
                ItemStack made = ModernLoot.withPotion(s, o.get("potion").getAsString());
                if (made != null) {
                    s = made;
                }
            } else if (s.getItem() == Items.ARROW && o.has("custom_effects")) {
                s = new ItemStack(Items.TIPPED_ARROW, s.getCount());
            }
            if (o.has("custom_color")) {
                Components.tag(s).setInteger("CustomPotionColor", color(o.get("custom_color")));
            }
            if (o.has("custom_effects")) {
                NBTTagList list = effects(o.get("custom_effects"));
                if (list.tagCount() > 0) {
                    Components.tag(s).setTag("CustomPotionEffects", list);
                }
            }
            if (o.has("custom_name")) {
                // 1.21.2's name suffix: no 1.12.2 place.
                Components.bag(s, "minecraft:potion_contents", v);
            }
            return s;
        }

        @Override
        public void remove(ItemStack s) {
            removeKey(s, "Potion");
            removeKey(s, "CustomPotionColor");
            removeKey(s, "CustomPotionEffects");
            Components.unbag(s, "minecraft:potion_contents");
        }

        @Nullable
        @Override
        public JsonElement read(ItemStack s) {
            NBTTagCompound tag = s.getTagCompound();
            if (tag == null || !tag.hasKey("Potion") && !tag.hasKey("CustomPotionColor") && !tag.hasKey("CustomPotionEffects")) {
                return null;
            }
            JsonObject o = new JsonObject();
            PotionType type = PotionUtils.getPotionTypeFromNBT(tag);
            ResourceLocation rl = PotionType.REGISTRY.getNameForObject(type);
            if (tag.hasKey("Potion") && rl != null && !"minecraft:empty".equals(rl.toString())) {
                String id = rl.toString();
                if (!"minecraft".equals(rl.getNamespace()) && Tags.familyPotion("minecraft:" + rl.getPath()) == type) {
                    id = "minecraft:" + rl.getPath();
                }
                o.addProperty("potion", id);
            }
            if (tag.hasKey("CustomPotionColor", Constants.NBT.TAG_ANY_NUMERIC)) {
                o.addProperty("custom_color", tag.getInteger("CustomPotionColor"));
            }
            if (tag.hasKey("CustomPotionEffects", Constants.NBT.TAG_LIST)) {
                JsonArray a = new JsonArray();
                NBTTagList l = tag.getTagList("CustomPotionEffects", Constants.NBT.TAG_COMPOUND);
                for (int i = 0; i < l.tagCount(); i++) {
                    NBTTagCompound n = l.getCompoundTagAt(i);
                    Potion p = Potion.getPotionById(n.getByte("Id") & 255);
                    if (p == null || p.getRegistryName() == null) {
                        continue;
                    }
                    JsonObject e = new JsonObject();
                    e.addProperty("id", effectId(p));
                    if (n.getByte("Amplifier") != 0) {
                        e.addProperty("amplifier", (int) n.getByte("Amplifier"));
                    }
                    e.addProperty("duration", n.getInteger("Duration"));
                    if (n.getBoolean("Ambient")) {
                        e.addProperty("ambient", true);
                    }
                    if (n.hasKey("ShowParticles") && !n.getBoolean("ShowParticles")) {
                        e.addProperty("show_particles", false);
                    }
                    a.add(e);
                }
                o.add("custom_effects", a);
            }
            return o.size() == 0 ? null : o;
        }
    }

    /** @return 1.12.2's {@code CustomPotionEffects} of today's effect list; unknown effects left out */
    static NBTTagList effects(JsonElement list) {
        NBTTagList out = new NBTTagList();
        for (JsonElement e : array(list)) {
            JsonObject o = e.getAsJsonObject();
            Potion p = effect(ModernLoot.string(o, "id", ""));
            if (p == null) {
                Components.report("effect " + o.get("id"));
                continue;
            }
            NBTTagCompound n = new NBTTagCompound();
            n.setByte("Id", (byte) Potion.getIdFromPotion(p));
            n.setByte("Amplifier", (byte) (o.has("amplifier") ? o.get("amplifier").getAsInt() : 0));
            n.setInteger("Duration", o.has("duration") ? o.get("duration").getAsInt() : 0);
            n.setBoolean("Ambient", o.has("ambient") && o.get("ambient").getAsBoolean());
            n.setBoolean("ShowParticles", !o.has("show_particles") || o.get("show_particles").getAsBoolean());
            out.appendTag(n);
        }
        return out;
    }

    /** @return a mob effect by today's id: 1.12.2's, else a family mod's of the same path */
    @Nullable
    static Potion effect(String id) {
        ResourceLocation rl = com.exiledradio.backportcore.util.ResourceIds.of(Components.full(id));
        Potion p = ForgeRegistries.POTIONS.getValue(rl);
        if (p != null) {
            return p;
        }
        for (Potion other : ForgeRegistries.POTIONS) {
            if (other.getRegistryName() != null && other.getRegistryName().getPath().equals(rl.getPath())) {
                return other;
            }
        }
        return null;
    }

    static String effectId(Potion p) {
        ResourceLocation rl = p.getRegistryName();
        return rl == null ? "minecraft:unknown" : "minecraft:" + rl.getPath();
    }

    /** Suspicious stew, as 1.14 (and Village &amp; Pillage) keep it: {@code Effects: [{EffectId, EffectDuration}]}. */
    private static final class StewEffects implements Component {

        @Override
        public ItemStack write(ItemStack s, JsonElement v, Context ctx) {
            NBTTagList list = new NBTTagList();
            for (JsonElement e : array(v)) {
                JsonObject o = e.getAsJsonObject();
                Potion p = effect(ModernLoot.string(o, "id", ""));
                if (p == null) {
                    Components.report("effect " + o.get("id"));
                    continue;
                }
                NBTTagCompound n = new NBTTagCompound();
                n.setByte("EffectId", (byte) Potion.getIdFromPotion(p));
                // 1.20.5's default: 160 ticks.
                n.setInteger("EffectDuration", o.has("duration") ? o.get("duration").getAsInt() : 160);
                list.appendTag(n);
            }
            Components.tag(s).setTag("Effects", list);
            return s;
        }

        @Override
        public void remove(ItemStack s) {
            removeKey(s, "Effects");
        }

        @Nullable
        @Override
        public JsonElement read(ItemStack s) {
            if (!s.hasTagCompound() || !s.getTagCompound().hasKey("Effects", Constants.NBT.TAG_LIST)) {
                return null;
            }
            NBTTagList l = s.getTagCompound().getTagList("Effects", Constants.NBT.TAG_COMPOUND);
            JsonArray a = new JsonArray();
            for (int i = 0; i < l.tagCount(); i++) {
                Potion p = Potion.getPotionById(l.getCompoundTagAt(i).getByte("EffectId") & 255);
                if (p == null) {
                    continue;
                }
                JsonObject o = new JsonObject();
                o.addProperty("id", effectId(p));
                o.addProperty("duration", l.getCompoundTagAt(i).getInteger("EffectDuration"));
                a.add(o);
            }
            return a.size() == 0 ? null : a;
        }
    }

    // ---- attribute modifiers

    private static final class AttributeModifiers implements Component {

        @Override
        public ItemStack write(ItemStack s, JsonElement v, Context ctx) {
            JsonArray modifiers;
            if (v.isJsonObject()) {
                // 1.20.5-1.21.4: {modifiers: [...], show_in_tooltip}.
                modifiers = array(v.getAsJsonObject().get("modifiers"));
                hide(s, HIDE_MODIFIERS, v);
            } else {
                modifiers = array(v);
            }
            NBTTagList list = new NBTTagList();
            for (JsonElement e : modifiers) {
                JsonObject m = e.getAsJsonObject();
                String attribute = CoreAttributes.legacyName(ModernLoot.string(m, "type", ModernLoot.string(m, "attribute", "")));
                int operation = operation(ModernLoot.string(m, "operation", "add_value"));
                if (attribute.isEmpty() || operation < 0) {
                    Components.report("attribute modifier " + m);
                    continue;
                }
                String id = ModernLoot.string(m, "id", "");
                String name = ModernLoot.string(m, "name", id.isEmpty() ? attribute : id);
                UUID uuid = m.has("uuid") ? uuid(m.get("uuid"))
                        : UUID.nameUUIDFromBytes((id.isEmpty() ? name : id).getBytes(StandardCharsets.UTF_8));
                for (String slot : slots(ModernLoot.string(m, "slot", "any"))) {
                    NBTTagCompound mod = new NBTTagCompound();
                    mod.setString("AttributeName", attribute);
                    mod.setString("Name", name);
                    mod.setDouble("Amount", m.get("amount").getAsDouble());
                    mod.setInteger("Operation", operation);
                    mod.setUniqueId("UUID", uuid);
                    if (slot != null) {
                        mod.setString("Slot", slot);
                    }
                    list.appendTag(mod);
                }
            }
            Components.tag(s).setTag("AttributeModifiers", list);
            return s;
        }

        @Override
        public void remove(ItemStack s) {
            removeKey(s, "AttributeModifiers");
        }

        @Nullable
        @Override
        public JsonElement read(ItemStack s) {
            if (!s.hasTagCompound() || !s.getTagCompound().hasKey("AttributeModifiers", Constants.NBT.TAG_LIST)) {
                return null;
            }
            NBTTagList l = s.getTagCompound().getTagList("AttributeModifiers", Constants.NBT.TAG_COMPOUND);
            JsonArray a = new JsonArray();
            for (int i = 0; i < l.tagCount(); i++) {
                NBTTagCompound n = l.getCompoundTagAt(i);
                JsonObject m = new JsonObject();
                m.addProperty("type", modernAttribute(n.getString("AttributeName")));
                String name = n.getString("Name");
                m.addProperty("id", name.indexOf(':') > 0 ? name : "minecraft:" + name.toLowerCase(Locale.ROOT).replaceAll("[^a-z0-9_./-]", "_"));
                m.addProperty("amount", n.getDouble("Amount"));
                m.addProperty("operation", new String[] {"add_value", "add_multiplied_base", "add_multiplied_total"}[Math.max(0, Math.min(2, n.getInteger("Operation")))]);
                m.addProperty("slot", n.hasKey("Slot", Constants.NBT.TAG_STRING) ? n.getString("Slot") : "any");
                a.add(m);
            }
            return a.size() == 0 ? null : a;
        }
    }

    public static String modernAttribute(String legacy) {
        net.minecraft.entity.ai.attributes.IAttribute known = null;
        for (net.minecraft.entity.ai.attributes.IAttribute a : new net.minecraft.entity.ai.attributes.IAttribute[] {
                net.minecraft.entity.SharedMonsterAttributes.MAX_HEALTH, net.minecraft.entity.SharedMonsterAttributes.FOLLOW_RANGE,
                net.minecraft.entity.SharedMonsterAttributes.KNOCKBACK_RESISTANCE, net.minecraft.entity.SharedMonsterAttributes.MOVEMENT_SPEED,
                net.minecraft.entity.SharedMonsterAttributes.FLYING_SPEED, net.minecraft.entity.SharedMonsterAttributes.ATTACK_DAMAGE,
                net.minecraft.entity.SharedMonsterAttributes.ATTACK_SPEED, net.minecraft.entity.SharedMonsterAttributes.ARMOR,
                net.minecraft.entity.SharedMonsterAttributes.ARMOR_TOUGHNESS, net.minecraft.entity.SharedMonsterAttributes.LUCK}) {
            if (a.getName().equals(legacy)) {
                known = a;
            }
        }
        if (known != null) {
            return CoreAttributes.modernId(known);
        }
        return legacy.indexOf(':') > 0 ? legacy : "minecraft:" + legacy;
    }

    static int operation(String op) {
        switch (ModernLoot.name(op)) {
            case "addition":
            case "add_value":
            case "0":
                return 0;
            case "multiply_base":
            case "add_multiplied_base":
            case "1":
                return 1;
            case "multiply_total":
            case "add_multiplied_total":
            case "2":
                return 2;
            default:
                return -1;
        }
    }

    /** @return 1.12.2's slots for today's slot group; null in the list for every slot */
    static List<String> slots(String group) {
        switch (ModernLoot.name(group)) {
            case "any":
                return java.util.Collections.singletonList(null);
            case "hand":
                return Arrays.asList("mainhand", "offhand");
            case "armor":
                return Arrays.asList("head", "chest", "legs", "feet");
            case "body":
                return java.util.Collections.singletonList("chest");
            default:
                return java.util.Collections.singletonList(ModernLoot.name(group));
        }
    }

    // ---- adventure mode

    /** {@code can_break}/{@code can_place_on}: block ids into 1.12.2's {@code CanDestroy}/{@code CanPlaceOn}. */
    private static final class CanUse implements Component {

        private final String key;
        private final int hideBit;

        CanUse(String key, int hideBit) {
            this.key = key;
            this.hideBit = hideBit;
        }

        @Override
        public ItemStack write(ItemStack s, JsonElement v, Context ctx) {
            JsonArray predicates;
            if (v.isJsonObject() && v.getAsJsonObject().has("predicates")) {
                predicates = array(v.getAsJsonObject().get("predicates"));
                hide(s, this.hideBit, v);
            } else {
                predicates = array(v);
            }
            NBTTagList list = new NBTTagList();
            Set<String> seen = new HashSet<String>();
            for (JsonElement p : predicates) {
                JsonElement blocks = p.getAsJsonObject().get("blocks");
                for (JsonElement b : blocks == null ? new JsonArray() : array(blocks)) {
                    String id = b.getAsString();
                    if (id.startsWith("#")) {
                        for (Block block : Tags.block(id.substring(1)).values()) {
                            if (block.getRegistryName() != null && seen.add(block.getRegistryName().toString())) {
                                list.appendTag(new NBTTagString(block.getRegistryName().toString()));
                            }
                        }
                        continue;
                    }
                    for (IBlockState state : ModernPalette.legacyStates(Components.full(id))) {
                        ResourceLocation rl = state.getBlock().getRegistryName();
                        if (rl != null && seen.add(rl.toString())) {
                            list.appendTag(new NBTTagString(rl.toString()));
                        }
                    }
                }
            }
            if (list.tagCount() > 0) {
                Components.tag(s).setTag(this.key, list);
            }
            return s;
        }

        @Override
        public void remove(ItemStack s) {
            removeKey(s, this.key);
        }

        @Nullable
        @Override
        public JsonElement read(ItemStack s) {
            if (!s.hasTagCompound() || !s.getTagCompound().hasKey(this.key, Constants.NBT.TAG_LIST)) {
                return null;
            }
            NBTTagList l = s.getTagCompound().getTagList(this.key, Constants.NBT.TAG_STRING);
            JsonArray blocks = new JsonArray();
            for (int i = 0; i < l.tagCount(); i++) {
                blocks.add(Components.full(l.getStringTagAt(i)));
            }
            JsonObject p = new JsonObject();
            p.add("blocks", blocks);
            JsonArray a = new JsonArray();
            a.add(p);
            return a;
        }
    }

    // ---- tooltips

    private static final class TooltipDisplay implements Component {

        @Override
        public ItemStack write(ItemStack s, JsonElement v, Context ctx) {
            JsonObject o = v.getAsJsonObject();
            int flags = Components.tag(s).getInteger(HIDE_FLAGS);
            if (o.has("hide_tooltip") && o.get("hide_tooltip").getAsBoolean()) {
                flags |= 63;
            }
            for (JsonElement c : array(o.get("hidden_components"))) {
                flags |= bit(Components.full(c.getAsString()));
            }
            if (flags != 0) {
                s.getTagCompound().setInteger(HIDE_FLAGS, flags);
            }
            return s;
        }

        @Override
        public void remove(ItemStack s) {
            removeKey(s, HIDE_FLAGS);
        }

        @Nullable
        @Override
        public JsonElement read(ItemStack s) {
            int flags = s.hasTagCompound() ? s.getTagCompound().getInteger(HIDE_FLAGS) : 0;
            if (flags == 0) {
                return null;
            }
            JsonObject o = new JsonObject();
            if ((flags & 63) == 63) {
                o.addProperty("hide_tooltip", true);
                return o;
            }
            JsonArray hidden = new JsonArray();
            String[] names = {"minecraft:enchantments", "minecraft:attribute_modifiers", "minecraft:unbreakable",
                    "minecraft:can_break", "minecraft:can_place_on", null, "minecraft:dyed_color", "minecraft:trim"};
            for (int i = 0; i < names.length; i++) {
                if ((flags & 1 << i) == 0) {
                    continue;
                }
                if (names[i] != null) {
                    hidden.add(names[i]);
                } else {
                    for (String other : otherHidden(s)) {
                        hidden.add(other);
                    }
                }
            }
            if (hidden.size() == 0) {
                return null;
            }
            o.add("hidden_components", hidden);
            return o;
        }
    }

    /** @return 1.12.2's HideFlags bit that hides today's component, 0 for none */
    static int bit(String component) {
        switch (component) {
            case "minecraft:enchantments":
                return HIDE_ENCHANTMENTS;
            case "minecraft:attribute_modifiers":
                return HIDE_MODIFIERS;
            case "minecraft:unbreakable":
                return HIDE_UNBREAKABLE;
            case "minecraft:can_break":
                return HIDE_CAN_DESTROY;
            case "minecraft:can_place_on":
                return HIDE_CAN_PLACE;
            case "minecraft:dyed_color":
                return HIDE_DYE;
            case "minecraft:trim":
                return HIDE_UPGRADES;
            case "minecraft:stored_enchantments":
            case "minecraft:potion_contents":
            case "minecraft:written_book_content":
            case "minecraft:fireworks":
            case "minecraft:firework_explosion":
            case "minecraft:banner_patterns":
            case "minecraft:pot_decorations":
            case "minecraft:container":
            case "minecraft:bundle_contents":
            case "minecraft:instrument":
            case "minecraft:jukebox_playable":
            case "minecraft:suspicious_stew_effects":
            case "minecraft:map_id":
                return HIDE_OTHER;
            default:
                return 0;
        }
    }

    /** @return the components 1.12.2's "other" bit (32) hides on this stack */
    private static List<String> otherHidden(ItemStack s) {
        List<String> out = new ArrayList<String>();
        NBTTagCompound tag = s.getTagCompound();
        if (tag.hasKey("StoredEnchantments")) {
            out.add("minecraft:stored_enchantments");
        }
        if (tag.hasKey("Potion") || tag.hasKey("CustomPotionEffects")) {
            out.add("minecraft:potion_contents");
        }
        if (tag.hasKey("title")) {
            out.add("minecraft:written_book_content");
        }
        if (tag.hasKey("Fireworks")) {
            out.add("minecraft:fireworks");
        }
        if (tag.hasKey("Explosion")) {
            out.add("minecraft:firework_explosion");
        }
        NBTTagCompound be = tag.getCompoundTag(BLOCK_ENTITY_TAG);
        if (be.hasKey("Patterns")) {
            out.add("minecraft:banner_patterns");
        }
        if (out.isEmpty()) {
            out.add("minecraft:stored_enchantments");
        }
        return out;
    }

    /** 1.20.5-1.21.4's {@code show_in_tooltip: false} as a HideFlags bit. */
    static void hide(ItemStack s, int bit, JsonElement v) {
        if (v.isJsonObject() && v.getAsJsonObject().has("show_in_tooltip") && !bool(v.getAsJsonObject().get("show_in_tooltip"))) {
            NBTTagCompound tag = Components.tag(s);
            tag.setInteger(HIDE_FLAGS, tag.getInteger(HIDE_FLAGS) | bit);
        }
    }

    private static void clearHide(ItemStack s, int bits) {
        NBTTagCompound tag = s.getTagCompound();
        if (tag != null && tag.hasKey(HIDE_FLAGS)) {
            int left = tag.getInteger(HIDE_FLAGS) & ~bits;
            if (left == 0) {
                tag.removeTag(HIDE_FLAGS);
            } else {
                tag.setInteger(HIDE_FLAGS, left);
            }
        }
    }

    // ---- fireworks

    static NBTTagCompound explosion(JsonObject e) {
        NBTTagCompound n = new NBTTagCompound();
        n.setByte("Type", (byte) shape(ModernLoot.string(e, "shape", "small_ball")));
        n.setIntArray("Colors", ints(e.get("colors")));
        n.setIntArray("FadeColors", ints(e.get("fade_colors")));
        n.setBoolean("Trail", e.has("has_trail") && bool(e.get("has_trail")));
        n.setBoolean("Flicker", e.has("has_twinkle") && bool(e.get("has_twinkle")));
        return n;
    }

    static JsonObject explosion(NBTTagCompound n) {
        JsonObject o = new JsonObject();
        o.addProperty("shape", new String[] {"small_ball", "large_ball", "star", "creeper", "burst"}[Math.max(0, Math.min(4, n.getByte("Type")))]);
        JsonArray colors = new JsonArray();
        for (int c : n.getIntArray("Colors")) {
            colors.add(c);
        }
        o.add("colors", colors);
        JsonArray fade = new JsonArray();
        for (int c : n.getIntArray("FadeColors")) {
            fade.add(c);
        }
        o.add("fade_colors", fade);
        o.addProperty("has_trail", n.getBoolean("Trail"));
        o.addProperty("has_twinkle", n.getBoolean("Flicker"));
        return o;
    }

    private static int shape(String s) {
        switch (ModernLoot.name(s)) {
            case "large_ball":
                return 1;
            case "star":
                return 2;
            case "creeper":
                return 3;
            case "burst":
                return 4;
            default:
                return 0;
        }
    }

    // ---- banners and colors

    /** @return 1.12.2's hash name of today's banner pattern id ({@code minecraft:stripe_bottom} is {@code bs}), or null */
    @Nullable
    public static String bannerHash(String id) {
        String path = ModernLoot.name(id);
        for (BannerPattern p : BannerPattern.values()) {
            String file = ObfuscationReflectionHelper.getPrivateValue(BannerPattern.class, p, "field_191014_N");
            if (path.equals(file) || path.equals(p.getHashname())) {
                return p.getHashname();
            }
        }
        return null;
    }

    /** @return the file name (today's id path) of a 1.12.2 pattern hash name, or null */
    @Nullable
    public static String bannerFile(String hash) {
        for (BannerPattern p : BannerPattern.values()) {
            if (p.getHashname().equals(hash)) {
                return ObfuscationReflectionHelper.getPrivateValue(BannerPattern.class, p, "field_191014_N");
            }
        }
        return null;
    }

    /** @return the dye of today's color name ({@code light_gray} is 1.12.2's {@code silver}), or null */
    @Nullable
    public static EnumDyeColor dye(String name) {
        String n = ModernLoot.name(name);
        if ("light_gray".equals(n)) {
            return EnumDyeColor.SILVER;
        }
        for (EnumDyeColor c : EnumDyeColor.values()) {
            if (c.getName().equals(n)) {
                return c;
            }
        }
        return null;
    }

    static String colorName(EnumDyeColor c) {
        return c == EnumDyeColor.SILVER ? "light_gray" : c.getName();
    }

    /** A color: an int, or 1.21.5's {@code [r, g, b]} of floats 0-1 (or a hex string). */
    static int color(JsonElement e) {
        if (e.isJsonArray()) {
            JsonArray a = e.getAsJsonArray();
            int rgb = 0;
            for (int i = 0; i < 3 && i < a.size(); i++) {
                rgb = rgb << 8 | Math.round(Math.max(0F, Math.min(1F, a.get(i).getAsFloat())) * 255F);
            }
            return rgb;
        }
        String s = e.getAsString();
        if (s.startsWith("#")) {
            return Integer.parseInt(s.substring(1), 16);
        }
        return e.getAsInt();
    }

    // ---- trims

    @Nullable
    static <T> T trimPart(java.util.Collection<T> parts, String vanillaId) {
        String full = Components.full(vanillaId);
        String path = full.substring(full.indexOf(':') + 1);
        T byPath = null;
        for (T part : parts) {
            ResourceLocation id = part instanceof ArmorTrims.Pattern ? ((ArmorTrims.Pattern) part).id : ((ArmorTrims.Material) part).id;
            if (id.toString().equals(full)) {
                return part;
            }
            if (path.equals(id.getPath()) && byPath == null) {
                byPath = part;
            }
        }
        return byPath;
    }

    /**
     * @return the value an item has for a component without carrying it (today's default components on vanilla's
     *         items): {@code provides_trim_material} on a trim material's ingredient. Null for none.
     */
    @Nullable
    static JsonElement prototype(String id, ItemStack s) {
        if (ArmorTrims.PROVIDES_MATERIAL.equals(id) && !s.isEmpty()) {
            ArmorTrims.Material m = ArmorTrims.defaultMaterial(s);
            return m == null ? null : new JsonPrimitive(vanillaTrim(m.id.toString()));
        }
        if (JukeboxSongs.COMPONENT.equals(id)) {
            String song = JukeboxSongs.songId(s);
            return song == null ? null : new JsonPrimitive(song);
        }
        return null;
    }

    /** @return whether the item is worn or glides by itself, so that taking {@code equippable} or {@code glider} off it counts */
    static boolean wornByDefault(String id, ItemStack s) {
        return "minecraft:glider".equals(id) && s.getItem() == net.minecraft.init.Items.ELYTRA
                || com.exiledradio.backportcore.worn.Equippables.ID.equals(id)
                        && (net.minecraft.entity.EntityLiving.getSlotForItemStack(s) != net.minecraft.inventory.EntityEquipmentSlot.MAINHAND
                        || s.getItem() == net.minecraft.init.Items.SADDLE
                        || s.getItem() == net.minecraft.item.Item.getItemFromBlock(net.minecraft.init.Blocks.CARPET)
                        || net.minecraft.entity.passive.HorseArmorType.getByItemStack(s) != net.minecraft.entity.passive.HorseArmorType.NONE);
    }

    /** @return today's id of a registered pattern or material: a family copy of a vanilla one under {@code minecraft:} */
    static String vanillaTrim(String registered) {
        ResourceLocation rl = com.exiledradio.backportcore.util.ResourceIds.of(registered);
        return VANILLA_TRIMS.contains(rl.getPath()) ? "minecraft:" + rl.getPath() : rl.toString();
    }

    // ---- items

    static boolean isOminousBottle(ItemStack s) {
        ResourceLocation rl = s.getItem().getRegistryName();
        return rl != null && "ominous_bottle".equals(rl.getPath());
    }

    /** @return today's id of a 1.12.2 stack: vanilla's renames, a family mod's copy under {@code minecraft:}, else its own name */
    static String modernId(ItemStack s) {
        String vanilla = com.exiledradio.backportcore.creative.VanillaOrder.modernId(s);
        if (vanilla != null) {
            return vanilla;
        }
        ResourceLocation rl = s.getItem().getRegistryName();
        if (rl == null) {
            return "minecraft:air";
        }
        String today = "minecraft:" + rl.getPath();
        ItemStack back = Tags.modernStack(today);
        if (!back.isEmpty() && back.getItem() == s.getItem() && (!back.getHasSubtypes() || back.getMetadata() == s.getMetadata())) {
            return today;
        }
        return rl.toString();
    }

    // ---- small helpers

    static JsonArray array(@Nullable JsonElement e) {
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

    /** true/false, or NBT's 1b/0b read back as numbers. */
    static boolean bool(JsonElement e) {
        JsonPrimitive p = e.getAsJsonPrimitive();
        return p.isBoolean() ? p.getAsBoolean() : p.isNumber() ? p.getAsInt() != 0 : Boolean.parseBoolean(p.getAsString());
    }

    private static int[] ints(@Nullable JsonElement e) {
        JsonArray a = array(e);
        int[] out = new int[a.size()];
        for (int i = 0; i < out.length; i++) {
            out[i] = a.get(i).getAsInt();
        }
        return out;
    }

    /** A filterable value: the value, or {@code {raw, filtered}}'s raw. */
    static JsonElement filterable(JsonElement e) {
        return e.isJsonObject() && e.getAsJsonObject().has("raw") ? e.getAsJsonObject().get("raw") : e;
    }

    /** A written book page as 1.12.2's JSON string. */
    static String pageJson(JsonElement page, Context ctx) {
        if (page.isJsonPrimitive()) {
            String s = page.getAsString();
            if ((ctx.format == null || !ctx.inlineText()) && Nbt.looksJson(s)) {
                return com.exiledradio.backportcore.mcfunction.text.Texts.fallbacks(s);
            }
            return ITextComponent.Serializer.componentToJson(new TextComponentString(s));
        }
        return com.exiledradio.backportcore.mcfunction.text.Texts.fallbacks(page).toString();
    }

    static UUID uuid(JsonElement e) {
        if (e.isJsonArray() && e.getAsJsonArray().size() == 4) {
            JsonArray a = e.getAsJsonArray();
            long most = (long) a.get(0).getAsInt() << 32 | a.get(1).getAsInt() & 0xFFFFFFFFL;
            long least = (long) a.get(2).getAsInt() << 32 | a.get(3).getAsInt() & 0xFFFFFFFFL;
            return new UUID(most, least);
        }
        return UUID.fromString(e.getAsString());
    }

    static JsonArray uuidInts(UUID id) {
        JsonArray a = new JsonArray();
        a.add((int) (id.getMostSignificantBits() >> 32));
        a.add((int) id.getMostSignificantBits());
        a.add((int) (id.getLeastSignificantBits() >> 32));
        a.add((int) id.getLeastSignificantBits());
        return a;
    }

    private static void property(NBTTagCompound props, String name, String value, @Nullable String signature) {
        NBTTagList list = props.getTagList(name, Constants.NBT.TAG_COMPOUND);
        NBTTagCompound p = new NBTTagCompound();
        p.setString("Value", value);
        if (signature != null) {
            p.setString("Signature", signature);
        }
        list.appendTag(p);
        props.setTag(name, list);
    }

    static void removeKey(ItemStack s, String key) {
        NBTTagCompound tag = s.getTagCompound();
        if (tag != null) {
            tag.removeTag(key);
            if (tag.getKeySet().isEmpty()) {
                s.setTagCompound(null);
            }
        }
    }

    private static void removeDisplay(ItemStack s, String key) {
        NBTTagCompound d = s.getSubCompound("display");
        if (d != null) {
            d.removeTag(key);
            tidy(s, "display");
        }
    }

    private static void removeBlockEntity(ItemStack s, String key) {
        NBTTagCompound be = s.getSubCompound(BLOCK_ENTITY_TAG);
        if (be != null) {
            be.removeTag(key);
            tidy(s, BLOCK_ENTITY_TAG);
        }
    }

    private static void tidy(ItemStack s, String sub) {
        NBTTagCompound c = s.getSubCompound(sub);
        if (c != null && c.getKeySet().isEmpty()) {
            removeKey(s, sub);
        }
    }
}
