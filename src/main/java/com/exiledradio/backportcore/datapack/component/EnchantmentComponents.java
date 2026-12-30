package com.exiledradio.backportcore.datapack.component;

import com.exiledradio.backportcore.datapack.component.Components.Component;
import com.exiledradio.backportcore.datapack.component.Components.Context;
import com.exiledradio.backportcore.tag.Tags;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import net.minecraft.enchantment.Enchantment;
import net.minecraft.init.Items;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.nbt.NBTTagList;
import net.minecraft.util.ResourceLocation;
import net.minecraftforge.common.util.Constants;

import javax.annotation.Nullable;

import java.util.Map;

/** {@code enchantments} and {@code stored_enchantments}, and the ids of enchantments then and now. */
final class EnchantmentComponents {

    private EnchantmentComponents() {
    }

    static final class Enchantments implements Component {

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
                TooltipComponents.hide(s, this.hideBit, v);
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
            ComponentValues.removeKey(s, this.key);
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
}
