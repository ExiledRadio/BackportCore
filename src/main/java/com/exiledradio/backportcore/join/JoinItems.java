package com.exiledradio.backportcore.join;

import com.exiledradio.backportcore.BackportCore;

import net.minecraft.enchantment.Enchantment;
import net.minecraft.item.EnumRarity;
import net.minecraft.item.Item;
import net.minecraft.item.ItemRecord;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NBTTagByte;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.nbt.NBTTagList;
import net.minecraft.nbt.NBTTagString;
import net.minecraft.util.ChatAllowedCharacters;
import net.minecraft.util.ResourceLocation;
import net.minecraft.util.text.translation.I18n;

import javax.annotation.Nullable;

/**
 * Item stacks for a client that does not know their item or some of their enchantments, and back.
 *
 * <p>The stack sent holds the whole real one in its NBT ({@link #REAL}): what comes back (a click's stack, a creative
 * inventory's) is the real one again, and two stacks stack on the client exactly when the real ones do. The server only
 * ever takes a stack from a client where vanilla does (creative mode); elsewhere it only compares it with its own.
 *
 * @since 1.9.0
 */
public final class JoinItems {

    /** The real stack's {@code id}, {@code Damage} and {@code tag}, in the sent one's NBT. */
    public static final String REAL = "BackportCoreReal";
    /** Begins a name made here: {@code §r}, so that it is not slanted like one given on an anvil. */
    static final String PLAIN = "§r";

    private JoinItems() {
    }

    /** @return the stack to send; {@code stack} itself when the client knows all of it. Never changes {@code stack}. */
    public static ItemStack out(ClientView view, ItemStack stack) {
        if (stack.isEmpty()) {
            return stack;
        }
        Item item = stack.getItem();
        boolean known = view.item(Item.getIdFromItem(item));
        NBTTagCompound tag = stack.getTagCompound();
        if (known && !changes(view, stack)) {
            return stack;
        }
        // What a client with everything would be sent: its share tag.
        NBTTagCompound real = item.isDamageable() || item.getShareTag() ? item.getNBTShareTag(stack) : null;
        NBTTagCompound shown = real == null ? new NBTTagCompound() : real.copy();
        shown.removeTag(REAL);
        NBTTagCompound display = shown.getCompoundTag("display");
        NBTTagList lore = new NBTTagList();
        int hide = shown.getInteger("HideFlags");
        for (String line : JoinLines.of(view, stack)) {
            lore.appendTag(new NBTTagString(line));
        }
        if (item instanceof ItemRecord && JoinLines.song(stack)) {
            // Not the name of the disc's old song as well.
            shown.setInteger("HideFlags", hide | 32);
        }
        enchantments(view, shown, "ench", lore, (hide & 1) == 0);
        enchantments(view, shown, "StoredEnchantments", lore, (hide & 32) == 0);

        ItemStack out;
        if (known) {
            inside(view, shown);
            if (display.hasKey("LocName", 8) && JoinText.lacks(view, display.getString("LocName"))) {
                display.setString("LocName", I18n.translateToLocal(display.getString("LocName")));
            }
            out = new ItemStack(item, stack.getCount(), stack.getItemDamage());
        } else {
            int[] near = view.nearestItem(item, stack.getItemDamage());
            Item as = Item.getItemById(near[0]);
            int damage = near[1];
            if (stack.isItemStackDamageable() && as.isDamageable()) {
                damage = (int) ((long) stack.getItemDamage() * as.getMaxDamage() / Math.max(1, stack.getMaxDamage()));
            }
            out = new ItemStack(as, stack.getCount(), damage);
            // Another block's or item's own data means nothing to the one shown.
            shown.removeTag("BlockEntityTag");
            shown.removeTag("EntityTag");
            if (!display.hasKey("Name", 8)) {
                display.setString("Name", name(stack));
            }
        }
        NBTTagList own = display.getTagList("Lore", 8);
        for (int i = 0; i < own.tagCount(); i++) {
            String words = words(own.getStringTagAt(i));
            if (words != null) {
                own.set(i, new NBTTagString(words));
            }
        }
        if (lore.tagCount() > 0) {
            for (int i = 0; i < own.tagCount(); i++) {
                lore.appendTag(own.get(i).copy());
            }
            display.setTag("Lore", lore);
        }
        if (!display.isEmpty()) {
            shown.setTag("display", display);
        }
        NBTTagCompound whole = new NBTTagCompound();
        whole.setString("id", String.valueOf(item.getRegistryName()));
        whole.setShort("Damage", (short) stack.getItemDamage());
        if (real != null) {
            whole.setTag("tag", real.copy());
        }
        shown.setTag(REAL, whole);
        out.setTagCompound(shown);
        return out;
    }

    /** @return true when the client would see another stack than this one */
    static boolean changes(ClientView view, ItemStack stack) {
        if (stack.isEmpty()) {
            return false;
        }
        NBTTagCompound tag = stack.getTagCompound();
        return !view.item(Item.getIdFromItem(stack.getItem()))
                || tag != null && (lacks(view, tag, "ench") || lacks(view, tag, "StoredEnchantments") || holds(view, tag))
                || tag != null && tag.hasKey("display", 10) && texts(view, tag.getCompoundTag("display"))
                || JoinLines.any(view, stack);
    }

    /** @return true for a name or a lore line that is a translation key the client shows as it stands */
    private static boolean texts(ClientView view, NBTTagCompound display) {
        if (display.hasKey("LocName", 8) && JoinText.lacks(view, display.getString("LocName"))) {
            return true;
        }
        NBTTagList lore = display.getTagList("Lore", 8);
        for (int i = 0; i < lore.tagCount(); i++) {
            if (words(lore.getStringTagAt(i)) != null) {
                return true;
            }
        }
        return false;
    }

    /** @return a lore line that is a translation key in the server's words, or null for any other (Core's clients read it themselves, {@code LoreText}) */
    @Nullable
    private static String words(String line) {
        int at = LoreKey.at(line);
        return at < 0 || !I18n.canTranslate(line.substring(at)) ? null : line.substring(0, at) + I18n.translateToLocal(line.substring(at));
    }

    /** @return true for a shulker box (or a chest picked whole) with something in it the client lacks */
    private static boolean holds(ClientView view, NBTTagCompound tag) {
        if (!tag.hasKey("BlockEntityTag", 10)) {
            return false;
        }
        NBTTagList items = tag.getCompoundTag("BlockEntityTag").getTagList("Items", 10);
        for (int i = 0; i < items.tagCount(); i++) {
            if (changes(view, new ItemStack(items.getCompoundTagAt(i)))) {
                return true;
            }
        }
        return false;
    }

    /** The stacks in a shulker box, which its tooltip lists: each as it is sent by itself. */
    private static void inside(ClientView view, NBTTagCompound shown) {
        if (!holds(view, shown)) {
            return;
        }
        NBTTagList items = shown.getCompoundTag("BlockEntityTag").getTagList("Items", 10);
        for (int i = 0; i < items.tagCount(); i++) {
            NBTTagCompound one = items.getCompoundTagAt(i);
            ItemStack real = new ItemStack(one);
            ItemStack out = out(view, real);
            if (out != real) {
                NBTTagCompound sent = out.writeToNBT(new NBTTagCompound());
                // The box's own copy has the real ones.
                sent.getCompoundTag("tag").removeTag(REAL);
                sent.setTag("Slot", one.getTag("Slot") == null ? new NBTTagByte((byte) i) : one.getTag("Slot"));
                items.set(i, sent);
            }
        }
    }

    /** @return the stack's name in the server's words, as a client that knows it would show it */
    private static String name(ItemStack stack) {
        EnumRarity rarity = EnumRarity.COMMON;
        String name;
        try {
            name = stack.getDisplayName();
            rarity = stack.getRarity();
        } catch (RuntimeException e) {
            name = String.valueOf(stack.getItem().getRegistryName());
        }
        return PLAIN + (rarity == EnumRarity.COMMON ? "" : rarity.color) + name;
    }

    private static boolean lacks(ClientView view, NBTTagCompound tag, String key) {
        if (!tag.hasKey(key, 9)) {
            return false;
        }
        NBTTagList list = tag.getTagList(key, 10);
        for (int i = 0; i < list.tagCount(); i++) {
            if (!view.enchantment(list.getCompoundTagAt(i).getShort("id"))) {
                return true;
            }
        }
        return false;
    }

    /** Takes the enchantments the client lacks out of a list and writes them as today's tooltip lines. */
    private static void enchantments(ClientView view, NBTTagCompound shown, String key, NBTTagList lore, boolean listed) {
        if (!lacks(view, shown, key)) {
            return;
        }
        NBTTagList all = shown.getTagList(key, 10);
        NBTTagList kept = new NBTTagList();
        for (int i = 0; i < all.tagCount(); i++) {
            NBTTagCompound e = all.getCompoundTagAt(i);
            short id = e.getShort("id");
            if (view.enchantment(id)) {
                kept.appendTag(e.copy());
            } else if (listed) {
                Enchantment enchantment = Enchantment.getEnchantmentByID(id);
                if (enchantment != null) {
                    String name;
                    try {
                        name = enchantment.getTranslatedName(e.getShort("lvl"));
                    } catch (RuntimeException ex) {
                        name = String.valueOf(enchantment.getRegistryName());
                    }
                    lore.appendTag(new NBTTagString(PLAIN + "§7" + name));
                }
            }
        }
        if (kept.isEmpty() && "ench".equals(key)) {
            // No enchantment has this number, so the client lists nothing and still draws the glint.
            NBTTagCompound none = new NBTTagCompound();
            none.setShort("id", (short) -1);
            none.setShort("lvl", (short) 0);
            kept.appendTag(none);
        }
        shown.setTag(key, kept);
    }

    /** @return the real stack of one a client sent back; {@code stack} itself when it was never changed */
    public static ItemStack in(ItemStack stack) {
        if (stack.isEmpty() || !stack.hasTagCompound() || !stack.getTagCompound().hasKey(REAL, 10)) {
            return stack;
        }
        NBTTagCompound whole = stack.getTagCompound().getCompoundTag(REAL);
        Item item = Item.REGISTRY.getObject(new ResourceLocation(whole.getString("id")));
        if (item == null || !Item.REGISTRY.containsKey(new ResourceLocation(whole.getString("id")))) {
            BackportCore.LOGGER.warn("A client sent back an item this server no longer has: {}", whole.getString("id"));
            return ItemStack.EMPTY;
        }
        ItemStack out = new ItemStack(item, stack.getCount(), whole.getShort("Damage"));
        if (whole.hasKey("tag", 10)) {
            NBTTagCompound tag = whole.getCompoundTag("tag").copy();
            tag.removeTag(REAL);
            out.setTagCompound(tag);
        }
        return out;
    }

    /** The letters an anvil's text box holds. */
    private static final int BOX = 35;

    /**
     * An anvil's text box holds the name the client shows: a name made here is the item's own (no new name), and one a
     * player changed loses the codes it began with (vanilla drops only the section signs).
     */
    static String anvilName(String typed, ItemStack item) {
        String made = item.isEmpty() || item.hasDisplayName() ? null : name(item);
        if (made != null) {
            // The box cuts what it is given.
            String cut = made.length() > BOX ? made.substring(0, BOX) : made;
            if (typed.equals(made) || typed.equals(cut) || typed.equals(letters(cut)) || strip(typed, made).equals(item.getDisplayName())) {
                return "";
            }
        }
        return made == null ? typed : strip(typed, made);
    }

    /** What {@code ChatAllowedCharacters} leaves of a name: no section signs. */
    private static String letters(String name) {
        return ChatAllowedCharacters.filterAllowedCharacters(name);
    }

    private static String strip(String typed, String made) {
        int codes = 0;
        while (codes + 1 < made.length() && made.charAt(codes) == '§') {
            codes += 2;
        }
        String full = made.substring(0, codes);
        if (typed.startsWith(full)) {
            return typed.substring(full.length());
        }
        String bare = letters(full);
        return typed.startsWith(bare) && !bare.isEmpty() ? typed.substring(bare.length()) : typed;
    }
}
