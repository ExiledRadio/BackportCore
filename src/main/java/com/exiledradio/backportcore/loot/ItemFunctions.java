package com.exiledradio.backportcore.loot;

import com.exiledradio.backportcore.attribute.CoreAttributes;
import com.exiledradio.backportcore.datapack.PackFormat;
import com.exiledradio.backportcore.mcfunction.text.Texts;
import com.exiledradio.backportcore.structure.ModernPalette;
import com.exiledradio.backportcore.util.ResourceIds;
import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;

import net.minecraft.entity.Entity;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.init.Items;
import net.minecraft.item.EnumDyeColor;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NBTBase;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.nbt.NBTTagList;
import net.minecraft.nbt.NBTTagString;
import net.minecraft.nbt.NBTUtil;
import net.minecraft.potion.PotionType;
import net.minecraft.potion.PotionUtils;
import net.minecraft.tileentity.BannerPattern;
import net.minecraft.util.ResourceLocation;
import net.minecraft.util.text.ITextComponent;
import net.minecraft.util.text.TextComponentString;
import net.minecraftforge.fml.common.ObfuscationReflectionHelper;

import javax.annotation.Nullable;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * Loot functions whose result is item data 1.12.2 keeps in NBT: {@code set_attributes}, {@code set_book_cover},
 * {@code set_written_book_pages}, {@code set_writable_book_pages}, {@code set_fireworks},
 * {@code set_firework_explosion}, {@code set_banner_pattern}, {@code set_loot_table}, {@code fill_player_head},
 * {@code toggle_tooltips}, {@code set_random_potion}. Each writes what 1.12.2 reads for the same thing.
 *
 * @since 1.9.0
 */
final class ItemFunctions {

    /** 1.20.5, where attribute functions replace by default. */
    private static final PackFormat COMPONENTS = PackFormat.of(41);

    private ItemFunctions() {
    }

    // ---- attributes

    /**
     * {@code set_attributes}: 1.13-1.20.4 add to the item's modifiers and pick one slot of a list; 1.20.5 on replace
     * them unless {@code replace} is false, and name a slot group ({@code any}, {@code hand}, {@code armor}).
     */
    static ItemStack setAttributes(JsonObject fn, ItemStack stack, ModernLoot.Context ctx) {
        boolean replace = fn.has("replace") ? fn.get("replace").getAsBoolean()
                : ctx.format == null || !COMPONENTS.isAfter(ctx.format);
        NBTTagCompound tag = tag(stack);
        NBTTagList list = replace || !tag.hasKey("AttributeModifiers", 9) ? new NBTTagList() : tag.getTagList("AttributeModifiers", 10);
        JsonArray modifiers = fn.has("modifiers") && fn.get("modifiers").isJsonArray() ? fn.getAsJsonArray("modifiers") : new JsonArray();
        for (JsonElement e : modifiers) {
            if (!e.isJsonObject()) {
                continue;
            }
            JsonObject m = e.getAsJsonObject();
            String attribute = CoreAttributes.legacyName(ModernLoot.string(m, "attribute", ""));
            int operation = operation(ModernLoot.string(m, "operation", "add_value"));
            if (attribute.isEmpty() || operation < 0) {
                ModernLoot.report("attribute modifier " + m);
                continue;
            }
            double amount = ModernLoot.floatOf(m.get("amount"), ctx, 0.0F);
            String name = ModernLoot.string(m, "id", ModernLoot.string(m, "name", attribute));
            UUID uuid = m.has("uuid") ? uuid(m.get("uuid")) : m.has("id")
                    ? UUID.nameUUIDFromBytes(name.getBytes(StandardCharsets.UTF_8)) : new UUID(ctx.random.nextLong(), ctx.random.nextLong());
            for (String slot : slots(m.get("slot"), ctx)) {
                NBTTagCompound mod = new NBTTagCompound();
                mod.setString("AttributeName", attribute);
                mod.setString("Name", name);
                mod.setDouble("Amount", amount);
                mod.setInteger("Operation", operation);
                mod.setUniqueId("UUID", uuid);
                if (slot != null) {
                    mod.setString("Slot", slot);
                }
                list.appendTag(mod);
            }
        }
        tag.setTag("AttributeModifiers", list);
        return stack;
    }

    private static int operation(String op) {
        switch (op) {
            case "addition":
            case "add_value":
                return 0;
            case "multiply_base":
            case "add_multiplied_base":
                return 1;
            case "multiply_total":
            case "add_multiplied_total":
                return 2;
            default:
                return -1;
        }
    }

    /** @return 1.12.2's slot names for a modifier, null in the list for every slot */
    private static List<String> slots(@Nullable JsonElement slot, ModernLoot.Context ctx) {
        List<String> out = new ArrayList<String>();
        if (slot == null || slot.isJsonNull()) {
            out.add(null);
            return out;
        }
        String one;
        if (slot.isJsonArray()) {
            // 1.13-1.20.4: one slot of the list, at random.
            JsonArray a = slot.getAsJsonArray();
            if (a.size() == 0) {
                out.add(null);
                return out;
            }
            one = a.get(ctx.random.nextInt(a.size())).getAsString();
        } else {
            one = slot.getAsString();
        }
        switch (one) {
            case "any":
                out.add(null);
                break;
            case "hand":
                out.add("mainhand");
                out.add("offhand");
                break;
            case "armor":
                out.add("head");
                out.add("chest");
                out.add("legs");
                out.add("feet");
                break;
            case "body":
                out.add("chest");
                break;
            default:
                out.add(one);
        }
        return out;
    }

    private static UUID uuid(JsonElement e) {
        if (e.isJsonArray() && e.getAsJsonArray().size() == 4) {
            JsonArray a = e.getAsJsonArray();
            long most = (long) a.get(0).getAsInt() << 32 | a.get(1).getAsInt() & 0xFFFFFFFFL;
            long least = (long) a.get(2).getAsInt() << 32 | a.get(3).getAsInt() & 0xFFFFFFFFL;
            return new UUID(most, least);
        }
        return UUID.fromString(e.getAsString());
    }

    // ---- books

    /** {@code set_book_cover}: title, author and generation of a written book. */
    static ItemStack setBookCover(JsonObject fn, ItemStack stack) {
        NBTTagCompound tag = tag(stack);
        if (fn.has("title")) {
            tag.setString("title", raw(fn.get("title")));
        }
        if (fn.has("author")) {
            tag.setString("author", fn.get("author").getAsString());
        }
        if (fn.has("generation")) {
            tag.setInteger("generation", fn.get("generation").getAsInt());
        }
        return stack;
    }

    /** {@code set_written_book_pages}: pages are text components, kept as 1.12.2's JSON strings. */
    static ItemStack setWrittenPages(JsonObject fn, ItemStack stack) {
        List<NBTBase> pages = new ArrayList<NBTBase>();
        for (JsonElement p : array(fn.get("pages"))) {
            JsonElement page = p.isJsonObject() && p.getAsJsonObject().has("raw") ? p.getAsJsonObject().get("raw") : p;
            pages.add(new NBTTagString(componentJson(page)));
        }
        return pages(fn, stack, pages);
    }

    /** {@code set_writable_book_pages}: plain text pages of a book and quill. */
    static ItemStack setWritablePages(JsonObject fn, ItemStack stack) {
        List<NBTBase> pages = new ArrayList<NBTBase>();
        for (JsonElement p : array(fn.get("pages"))) {
            pages.add(new NBTTagString(raw(p)));
        }
        return pages(fn, stack, pages);
    }

    private static ItemStack pages(JsonObject fn, ItemStack stack, List<NBTBase> values) {
        NBTTagCompound tag = tag(stack);
        List<NBTBase> old = new ArrayList<NBTBase>();
        NBTTagList had = tag.getTagList("pages", 8);
        for (int i = 0; i < had.tagCount(); i++) {
            old.add(had.get(i));
        }
        NBTTagList out = new NBTTagList();
        for (NBTBase b : listOperation(fn, old, values)) {
            out.appendTag(b);
        }
        tag.setTag("pages", out);
        return stack;
    }

    /** 1.20.5's list operation: {@code replace_all}, {@code replace_section}, {@code insert}, {@code append}. */
    static <T> List<T> listOperation(JsonObject fn, List<T> old, List<T> values) {
        String mode = ModernLoot.string(fn, "mode", "replace_all");
        int offset = fn.has("offset") ? Math.max(0, Math.min(fn.get("offset").getAsInt(), old.size())) : 0;
        List<T> out = new ArrayList<T>();
        switch (mode) {
            case "append":
                out.addAll(old);
                out.addAll(values);
                return out;
            case "insert":
                out.addAll(old.subList(0, offset));
                out.addAll(values);
                out.addAll(old.subList(offset, old.size()));
                return out;
            case "replace_section": {
                int size = fn.has("size") ? fn.get("size").getAsInt() : values.size();
                int end = Math.min(old.size(), offset + size);
                out.addAll(old.subList(0, offset));
                out.addAll(values);
                out.addAll(old.subList(end, old.size()));
                return out;
            }
            default:
                out.addAll(values);
                return out;
        }
    }

    // ---- fireworks

    /** {@code set_fireworks}: flight duration and explosions of a firework rocket. */
    static ItemStack setFireworks(JsonObject fn, ItemStack stack) {
        NBTTagCompound fireworks = stack.getOrCreateSubCompound("Fireworks");
        if (fn.has("flight_duration")) {
            fireworks.setByte("Flight", (byte) fn.get("flight_duration").getAsInt());
        }
        if (fn.has("explosions")) {
            JsonElement ex = fn.get("explosions");
            JsonObject op = ex.isJsonObject() ? ex.getAsJsonObject() : new JsonObject();
            List<NBTBase> values = new ArrayList<NBTBase>();
            for (JsonElement e : ex.isJsonObject() ? array(op.get("values")) : array(ex)) {
                if (e.isJsonObject()) {
                    values.add(explosion(e.getAsJsonObject(), new NBTTagCompound()));
                }
            }
            List<NBTBase> old = new ArrayList<NBTBase>();
            NBTTagList had = fireworks.getTagList("Explosions", 10);
            for (int i = 0; i < had.tagCount(); i++) {
                old.add(had.get(i));
            }
            NBTTagList out = new NBTTagList();
            for (NBTBase b : listOperation(op, old, values)) {
                out.appendTag(b);
            }
            fireworks.setTag("Explosions", out);
        }
        return stack;
    }

    /** {@code set_firework_explosion}: a firework star's explosion; each field left out stays. */
    static ItemStack setFireworkExplosion(JsonObject fn, ItemStack stack) {
        explosion(fn, stack.getOrCreateSubCompound("Explosion"));
        return stack;
    }

    private static NBTTagCompound explosion(JsonObject e, NBTTagCompound into) {
        if (e.has("shape")) {
            into.setByte("Type", (byte) shape(e.get("shape").getAsString()));
        }
        if (e.has("colors")) {
            into.setIntArray("Colors", ints(e.get("colors")));
        }
        if (e.has("fade_colors")) {
            into.setIntArray("FadeColors", ints(e.get("fade_colors")));
        }
        for (String key : new String[] {"has_trail", "trail"}) {
            if (e.has(key)) {
                into.setBoolean("Trail", e.get(key).getAsBoolean());
            }
        }
        for (String key : new String[] {"has_twinkle", "twinkle"}) {
            if (e.has(key)) {
                into.setBoolean("Flicker", e.get(key).getAsBoolean());
            }
        }
        return into;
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

    private static int[] ints(JsonElement e) {
        JsonArray a = array(e);
        int[] out = new int[a.size()];
        for (int i = 0; i < out.length; i++) {
            out[i] = a.get(i).getAsInt();
        }
        return out;
    }

    // ---- banners, containers, heads

    /** {@code set_banner_pattern}: a banner's or shield's layers; patterns 1.12.2 lacks are left out. */
    static ItemStack setBannerPattern(JsonObject fn, ItemStack stack) {
        NBTTagCompound be = stack.getOrCreateSubCompound("BlockEntityTag");
        boolean append = fn.has("append") && fn.get("append").getAsBoolean();
        NBTTagList list = append && be.hasKey("Patterns", 9) ? be.getTagList("Patterns", 10) : new NBTTagList();
        for (JsonElement e : array(fn.get("patterns"))) {
            if (!e.isJsonObject()) {
                continue;
            }
            JsonObject p = e.getAsJsonObject();
            JsonElement id = p.get("pattern");
            String hash = id != null && id.isJsonPrimitive() ? bannerHash(id.getAsString()) : null;
            EnumDyeColor color = dye(ModernLoot.string(p, "color", "white"));
            if (hash == null || color == null) {
                ModernLoot.report("banner pattern " + p);
                continue;
            }
            NBTTagCompound layer = new NBTTagCompound();
            layer.setString("Pattern", hash);
            layer.setInteger("Color", color.getDyeDamage());
            list.appendTag(layer);
        }
        be.setTag("Patterns", list);
        return stack;
    }

    /** @return 1.12.2's hash name of today's banner pattern id ({@code minecraft:stripe_bottom} is {@code bs}), or null */
    @Nullable
    static String bannerHash(String id) {
        String path = ModernLoot.name(id);
        for (BannerPattern p : BannerPattern.values()) {
            String file = ObfuscationReflectionHelper.getPrivateValue(BannerPattern.class, p, "field_191014_N");
            if (path.equals(file) || path.equals(p.getHashname())) {
                return p.getHashname();
            }
        }
        return null;
    }

    /** @return the dye of today's color name ({@code light_gray} is 1.12.2's {@code silver}), or null */
    @Nullable
    static EnumDyeColor dye(String name) {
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

    /** {@code set_loot_table}: a container item that rolls a table when placed and opened. */
    static ItemStack setLootTable(JsonObject fn, ItemStack stack) {
        String id = ModernLoot.string(fn, "name", "");
        if (id.isEmpty()) {
            return stack;
        }
        String legacy = ModernPalette.lootTable(id);
        NBTTagCompound be = stack.getOrCreateSubCompound("BlockEntityTag");
        be.setString("LootTable", legacy == null ? ResourceIds.of(id).toString() : legacy);
        long seed = fn.has("seed") ? fn.get("seed").getAsLong() : 0L;
        if (seed != 0L) {
            be.setLong("LootTableSeed", seed);
        }
        return stack;
    }

    /** {@code fill_player_head}: a player head of the context's player. */
    static ItemStack fillPlayerHead(JsonObject fn, ItemStack stack, ModernLoot.Context ctx) {
        Entity e = ctx.entity(ModernLoot.string(fn, "entity", "this"));
        if (e instanceof EntityPlayer && stack.getItem() == Items.SKULL && stack.getMetadata() == 3) {
            tag(stack).setTag("SkullOwner", NBTUtil.writeGameProfile(new NBTTagCompound(), ((EntityPlayer) e).getGameProfile()));
        }
        return stack;
    }

    /** {@code toggle_tooltips}: 1.12.2's {@code HideFlags} for the parts it can hide. */
    static ItemStack toggleTooltips(JsonObject fn, ItemStack stack) {
        if (!fn.has("toggles") || !fn.get("toggles").isJsonObject()) {
            return stack;
        }
        NBTTagCompound tag = tag(stack);
        int flags = tag.getInteger("HideFlags");
        for (Map.Entry<String, JsonElement> e : fn.getAsJsonObject("toggles").entrySet()) {
            int bit = hideBit(ModernLoot.name(e.getKey()));
            if (bit == 0) {
                continue;
            }
            flags = e.getValue().getAsBoolean() ? flags & ~bit : flags | bit;
        }
        tag.setInteger("HideFlags", flags);
        return stack;
    }

    /** @return the bit of 1.12.2's {@code HideFlags} for a part of the tooltip, 0 for one it cannot hide */
    private static int hideBit(String component) {
        switch (component) {
            case "enchantments":
                return 1;
            case "attribute_modifiers":
                return 2;
            case "unbreakable":
                return 4;
            case "can_break":
                return 8;
            case "can_place_on":
                return 16;
            case "stored_enchantments":
                return 32;
            default:
                return 0;
        }
    }

    /** {@code set_random_potion}: one potion of the options (an id or a list), or of every potion. */
    @Nullable
    static ItemStack setRandomPotion(JsonObject fn, ItemStack stack, ModernLoot.Context ctx) {
        List<PotionType> options = new ArrayList<PotionType>();
        JsonElement o = fn.get("options");
        if (o != null && !(o.isJsonPrimitive() && o.getAsString().startsWith("#"))) {
            for (JsonElement e : o.isJsonArray() ? o.getAsJsonArray() : array(o)) {
                PotionType p = ModernLoot.potion(e.getAsString());
                if (p != null) {
                    options.add(p);
                }
            }
        } else {
            if (o != null) {
                ModernLoot.report("potion tag " + o.getAsString());
            }
            for (PotionType p : PotionType.REGISTRY) {
                if (!p.getEffects().isEmpty()) {
                    options.add(p);
                }
            }
        }
        if (options.isEmpty()) {
            return stack;
        }
        if (stack.getItem() == Items.ARROW) {
            stack = new ItemStack(Items.TIPPED_ARROW, stack.getCount());
        }
        return PotionUtils.addPotionToItemStack(stack, options.get(ctx.random.nextInt(options.size())));
    }

    // ---- helpers

    private static NBTTagCompound tag(ItemStack stack) {
        if (!stack.hasTagCompound()) {
            stack.setTagCompound(new NBTTagCompound());
        }
        return stack.getTagCompound();
    }

    private static JsonArray array(@Nullable JsonElement e) {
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

    /** A filterable string: a string, or {@code {"raw": ...}}. */
    private static String raw(JsonElement e) {
        if (e.isJsonObject() && e.getAsJsonObject().has("raw")) {
            return e.getAsJsonObject().get("raw").getAsString();
        }
        return e.getAsString();
    }

    /** A text component as 1.12.2's JSON string; a plain string is literal text. */
    private static String componentJson(JsonElement e) {
        if (e.isJsonPrimitive()) {
            String s = e.getAsString();
            // Before 1.20.5 a page is already a component's JSON string.
            if (s.startsWith("{") || s.startsWith("[") || s.startsWith("\"")) {
                return Texts.fallbacks(s);
            }
            return ITextComponent.Serializer.componentToJson(new TextComponentString(s));
        }
        return Texts.fallbacks(e).toString();
    }

}
