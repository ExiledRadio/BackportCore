package com.exiledradio.backportcore.datapack.component;

import com.exiledradio.backportcore.datapack.component.Components.Component;
import com.exiledradio.backportcore.datapack.component.Components.Context;
import com.exiledradio.backportcore.datapack.registry.BannerPatterns;
import com.exiledradio.backportcore.loot.ModernLoot;
import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonPrimitive;
import net.minecraft.item.EnumDyeColor;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.nbt.NBTTagList;
import net.minecraftforge.common.util.Constants;

import javax.annotation.Nullable;

/** A banner's or shield's patterns and base color, and the names of patterns and dyes then and now. */
public final class BannerComponents {

    private BannerComponents() {
    }

    /** The layers of patterns, in {@code BlockEntityTag.Patterns}. */
    static final class Patterns implements Component {

        @Override
        public ItemStack write(ItemStack s, JsonElement v, Context ctx) {
            NBTTagList list = new NBTTagList();
            for (JsonElement e : ComponentValues.array(v)) {
                JsonObject p = e.getAsJsonObject();
                JsonElement id = p.get("pattern");
                String hash = id != null && id.isJsonPrimitive() ? BannerPatterns.hash(id.getAsString()) : null;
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
            s.getOrCreateSubCompound(StandardComponents.BLOCK_ENTITY_TAG).setTag("Patterns", list);
            return s;
        }

        @Override
        public void remove(ItemStack s) {
            ComponentValues.removeBlockEntity(s, "Patterns");
        }

        @Nullable
        @Override
        public JsonElement read(ItemStack s) {
            NBTTagCompound be = s.getSubCompound(StandardComponents.BLOCK_ENTITY_TAG);
            if (be == null || !be.hasKey("Patterns", Constants.NBT.TAG_LIST)) {
                return null;
            }
            NBTTagList l = be.getTagList("Patterns", Constants.NBT.TAG_COMPOUND);
            JsonArray a = new JsonArray();
            for (int i = 0; i < l.tagCount(); i++) {
                String pattern = BannerPatterns.idOfHash(l.getCompoundTagAt(i).getString("Pattern"));
                if (pattern == null) {
                    continue;
                }
                JsonObject p = new JsonObject();
                p.addProperty("pattern", pattern);
                p.addProperty("color", colorName(EnumDyeColor.byDyeDamage(l.getCompoundTagAt(i).getInteger("Color") & 15)));
                a.add(p);
            }
            return a.size() == 0 ? null : a;
        }
    }

    /** The color under a shield's patterns, in {@code BlockEntityTag.Base}. */
    static final class BaseColor implements Component {

        @Override
        public ItemStack write(ItemStack s, JsonElement v, Context ctx) {
            EnumDyeColor c = dye(v.getAsString());
            if (c != null) {
                s.getOrCreateSubCompound(StandardComponents.BLOCK_ENTITY_TAG).setInteger("Base", c.getDyeDamage());
            }
            return s;
        }

        @Override
        public void remove(ItemStack s) {
            ComponentValues.removeBlockEntity(s, "Base");
        }

        @Nullable
        @Override
        public JsonElement read(ItemStack s) {
            NBTTagCompound be = s.getSubCompound(StandardComponents.BLOCK_ENTITY_TAG);
            return be != null && be.hasKey("Base", Constants.NBT.TAG_ANY_NUMERIC)
                    ? new JsonPrimitive(colorName(EnumDyeColor.byDyeDamage(be.getInteger("Base") & 15))) : null;
        }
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
}
