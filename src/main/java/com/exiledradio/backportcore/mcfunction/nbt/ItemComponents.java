package com.exiledradio.backportcore.mcfunction.nbt;

import com.exiledradio.backportcore.mcfunction.text.Texts;

import net.minecraft.enchantment.Enchantment;
import net.minecraft.nbt.NBTBase;
import net.minecraft.nbt.NBTPrimitive;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.nbt.NBTTagList;
import net.minecraft.nbt.NBTTagString;
import net.minecraft.util.ResourceLocation;

import javax.annotation.Nullable;

/**
 * 1.20.5's item data components to 1.12.2's item NBT and back, for the command engine ({@code give @s
 * stick[custom_name='"A"']}, {@code {components:{...}}} in entity NBT, item predicates). The family's full codec is
 * Phase 5's ({@code datapack.component.Components}); until it lands this small interface stands in with the components
 * command packs use most, and Phase 5 replaces it with {@link #use}.
 *
 * @since 1.9.0
 */
public interface ItemComponents {

    /** Writes components ({@code minecraft:damage -> 5}) into a stack's 1.12.2 {@code tag}; the stack's Damage separately. */
    void toLegacy(NBTTagCompound components, NBTTagCompound tag, int[] damage);

    /** Reads a 1.12.2 stack's {@code tag} (and damage) as components. */
    NBTTagCompound fromLegacy(@Nullable NBTTagCompound tag, int damage, boolean damageable);

    /** @return true when the stack has the component with that value (for item predicates {@code [damage=5]}) */
    default boolean has(NBTTagCompound legacyTag, int damage, boolean damageable, String component, @Nullable NBTBase value) {
        NBTTagCompound mine = fromLegacy(legacyTag, damage, damageable);
        String key = component.indexOf(':') < 0 ? "minecraft:" + component : component;
        if (!mine.hasKey(key)) {
            return false;
        }
        return value == null || net.minecraft.nbt.NBTUtil.areNBTEquals(value, mine.getTag(key), true);
    }

    /** A stack with components applied (give, item NBT). The default goes through {@link #toLegacy}. */
    default net.minecraft.item.ItemStack apply(net.minecraft.item.ItemStack stack, NBTTagCompound components) {
        NBTTagCompound tag = stack.hasTagCompound() ? stack.getTagCompound().copy() : new NBTTagCompound();
        int[] damage = {stack.getItemDamage()};
        toLegacy(components, tag, damage);
        net.minecraft.item.ItemStack out = stack.copy();
        out.setItemDamage(damage[0]);
        out.setTagCompound(tag.isEmpty() ? null : tag);
        return out;
    }

    /** A stack's components. The default goes through {@link #fromLegacy}. */
    default NBTTagCompound read(net.minecraft.item.ItemStack stack) {
        return fromLegacy(stack.getTagCompound(), stack.getItemDamage(), stack.isItemStackDamageable());
    }

    /** @return true when the stack has the component with that value */
    default boolean has(net.minecraft.item.ItemStack stack, String component, @Nullable NBTBase value) {
        return has(stack.getTagCompound(), stack.getItemDamage(), stack.isItemStackDamageable(), component, value);
    }

    final class Holder {
        static volatile ItemComponents current = new Basic();

        private Holder() {
        }
    }

    static ItemComponents get() {
        return Holder.current;
    }

    /** Phase 5's codec takes over here. */
    public static void use(ItemComponents codec) {
        Holder.current = codec;
    }

    /** The common components, by hand. Anything else is kept under {@code BCComponents} so it round-trips. */
    final class Basic implements ItemComponents {

        @Override
        public void toLegacy(NBTTagCompound components, NBTTagCompound tag, int[] damage) {
            for (String raw : components.getKeySet()) {
                boolean remove = raw.startsWith("!");
                String key = remove ? raw.substring(1) : raw;
                String k = key.indexOf(':') < 0 ? "minecraft:" + key : key;
                NBTBase v = components.getTag(raw);
                if (remove) {
                    continue;
                }
                switch (k) {
                    case "minecraft:custom_data":
                        if (v instanceof NBTTagCompound) {
                            tag.merge((NBTTagCompound) v);
                        } else if (v instanceof NBTTagString) {
                            try {
                                tag.merge(Snbt.compound(((NBTTagString) v).getString()));
                            } catch (Exception ignored) {
                                // not SNBT: dropped
                            }
                        }
                        break;
                    case "minecraft:damage":
                        if (v instanceof NBTPrimitive) {
                            damage[0] = ((NBTPrimitive) v).getInt();
                        }
                        break;
                    case "minecraft:custom_name":
                    case "minecraft:item_name":
                        display(tag).setString("Name", Texts.plain(v));
                        break;
                    case "minecraft:lore":
                        if (v instanceof NBTTagList) {
                            NBTTagList lore = new NBTTagList();
                            NBTTagList l = (NBTTagList) v;
                            for (int i = 0; i < l.tagCount(); i++) {
                                lore.appendTag(new NBTTagString(Texts.legacyText(l.get(i))));
                            }
                            display(tag).setTag("Lore", lore);
                        }
                        break;
                    case "minecraft:unbreakable":
                        tag.setBoolean("Unbreakable", true);
                        break;
                    case "minecraft:dyed_color":
                        if (v instanceof NBTPrimitive) {
                            display(tag).setInteger("color", ((NBTPrimitive) v).getInt());
                        } else if (v instanceof NBTTagCompound) {
                            display(tag).setInteger("color", ((NBTTagCompound) v).getInteger("rgb"));
                        }
                        break;
                    case "minecraft:enchantments":
                    case "minecraft:stored_enchantments":
                        tag.setTag(k.endsWith("stored_enchantments") ? "StoredEnchantments" : "ench", enchantments(v));
                        break;
                    case "minecraft:potion_contents":
                        if (v instanceof NBTTagString) {
                            tag.setString("Potion", ((NBTTagString) v).getString());
                        } else if (v instanceof NBTTagCompound) {
                            NBTTagCompound p = (NBTTagCompound) v;
                            if (p.hasKey("potion")) {
                                tag.setString("Potion", p.getString("potion"));
                            }
                            if (p.hasKey("custom_color")) {
                                tag.setInteger("CustomPotionColor", p.getInteger("custom_color"));
                            }
                        }
                        break;
                    case "minecraft:enchantment_glint_override":
                        if (!tag.hasKey("ench")) {
                            tag.setTag("ench", new NBTTagList());
                        }
                        break;
                    default:
                        NBTTagCompound bag = tag.getCompoundTag("BCComponents");
                        bag.setTag(k, v.copy());
                        tag.setTag("BCComponents", bag);
                        break;
                }
            }
        }

        private static NBTTagCompound display(NBTTagCompound tag) {
            NBTTagCompound d = tag.getCompoundTag("display");
            tag.setTag("display", d);
            return d;
        }

        private static NBTTagList enchantments(NBTBase v) {
            NBTTagList out = new NBTTagList();
            NBTTagCompound levels = v instanceof NBTTagCompound ? (NBTTagCompound) v : new NBTTagCompound();
            // 1.20.5-1.21.4: {levels:{...}, show_in_tooltip:false}; 1.21.5: the map itself.
            if (levels.hasKey("levels", 10)) {
                levels = levels.getCompoundTag("levels");
            }
            for (String id : levels.getKeySet()) {
                Enchantment e = Enchantment.REGISTRY.getObject(com.exiledradio.backportcore.util.ResourceIds.of(legacyEnchantment(id)));
                if (e == null) {
                    continue;
                }
                NBTTagCompound c = new NBTTagCompound();
                c.setShort("id", (short) Enchantment.getEnchantmentID(e));
                c.setShort("lvl", (short) levels.getInteger(id));
                out.appendTag(c);
            }
            return out;
        }

        static String legacyEnchantment(String id) {
            String full = id.indexOf(':') < 0 ? "minecraft:" + id : id;
            return "minecraft:sweeping_edge".equals(full) ? "minecraft:sweeping" : full;
        }

        static String modernEnchantment(ResourceLocation id) {
            String full = id.toString();
            return "minecraft:sweeping".equals(full) ? "minecraft:sweeping_edge" : full;
        }

        @Override
        public NBTTagCompound fromLegacy(@Nullable NBTTagCompound tag, int damage, boolean damageable) {
            NBTTagCompound out = new NBTTagCompound();
            if (damageable && damage > 0) {
                out.setInteger("minecraft:damage", damage);
            }
            if (tag == null) {
                return out;
            }
            NBTTagCompound custom = tag.copy();
            for (String k : new String[] {"display", "ench", "StoredEnchantments", "Unbreakable", "Potion", "CustomPotionColor", "BCComponents", "Damage", "RepairCost"}) {
                custom.removeTag(k);
            }
            if (!custom.isEmpty()) {
                out.setTag("minecraft:custom_data", custom);
            }
            NBTTagCompound d = tag.getCompoundTag("display");
            if (d.hasKey("Name", 8)) {
                out.setString("minecraft:custom_name", Texts.toJson(new net.minecraft.util.text.TextComponentString(d.getString("Name"))));
            }
            if (d.hasKey("Lore", 9)) {
                NBTTagList lore = new NBTTagList();
                NBTTagList l = d.getTagList("Lore", 8);
                for (int i = 0; i < l.tagCount(); i++) {
                    lore.appendTag(new NBTTagString(Texts.toJson(new net.minecraft.util.text.TextComponentString(l.getStringTagAt(i)))));
                }
                out.setTag("minecraft:lore", lore);
            }
            if (d.hasKey("color", 99)) {
                out.setInteger("minecraft:dyed_color", d.getInteger("color"));
            }
            if (tag.getBoolean("Unbreakable")) {
                out.setTag("minecraft:unbreakable", new NBTTagCompound());
            }
            for (String[] e : new String[][] {{"ench", "minecraft:enchantments"}, {"StoredEnchantments", "minecraft:stored_enchantments"}}) {
                if (tag.hasKey(e[0], 9)) {
                    NBTTagCompound levels = new NBTTagCompound();
                    NBTTagList l = tag.getTagList(e[0], 10);
                    for (int i = 0; i < l.tagCount(); i++) {
                        Enchantment en = Enchantment.getEnchantmentByID(l.getCompoundTagAt(i).getShort("id"));
                        if (en != null && en.getRegistryName() != null) {
                            levels.setInteger(modernEnchantment(en.getRegistryName()), l.getCompoundTagAt(i).getShort("lvl"));
                        }
                    }
                    out.setTag(e[1], levels);
                }
            }
            if (tag.hasKey("Potion", 8)) {
                NBTTagCompound p = new NBTTagCompound();
                p.setString("potion", tag.getString("Potion"));
                if (tag.hasKey("CustomPotionColor")) {
                    p.setInteger("custom_color", tag.getInteger("CustomPotionColor"));
                }
                out.setTag("minecraft:potion_contents", p);
            }
            NBTTagCompound bag = tag.getCompoundTag("BCComponents");
            for (String k : bag.getKeySet()) {
                out.setTag(k, bag.getTag(k).copy());
            }
            return out;
        }
    }
}
