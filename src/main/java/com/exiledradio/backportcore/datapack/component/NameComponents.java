package com.exiledradio.backportcore.datapack.component;

import com.exiledradio.backportcore.datapack.component.Components.Component;
import com.exiledradio.backportcore.datapack.component.Components.Context;
import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonPrimitive;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.nbt.NBTTagList;
import net.minecraft.nbt.NBTTagString;
import net.minecraftforge.common.util.Constants;

import javax.annotation.Nullable;

/** An item's name and the lines under it: {@code custom_name}, {@code item_name} and {@code lore} are 1.12.2's {@code display} tag. */
final class NameComponents {

    private NameComponents() {
    }

    /** The name an anvil gives, in {@code display.Name}. */
    static final class CustomName implements Component {

        @Override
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

        @Override
        public void remove(ItemStack s) {
            ComponentValues.removeDisplay(s, "Name");
        }

        @Nullable
        @Override
        public JsonElement read(ItemStack s) {
            NBTTagCompound d = s.getSubCompound("display");
            return d != null && d.hasKey("Name", Constants.NBT.TAG_STRING) ? new JsonPrimitive(d.getString("Name")) : null;
        }
    }

    /** The item's own name, in {@code display.LocName}. */
    static final class ItemName implements Component {

        @Override
        public ItemStack write(ItemStack s, JsonElement v, Context ctx) {
            Nbt.Text t = Nbt.text(v, ctx);
            if (t != null) {
                // 1.12.2 shows LocName unless the stack has a custom name, and not in italics: as item_name.
                s.getOrCreateSubCompound("display").setString("LocName", t.key != null ? t.key : t.text);
            }
            return s;
        }

        @Override
        public void remove(ItemStack s) {
            ComponentValues.removeDisplay(s, "LocName");
        }

        @Nullable
        @Override
        public JsonElement read(ItemStack s) {
            NBTTagCompound d = s.getSubCompound("display");
            if (d == null || !d.hasKey("LocName", Constants.NBT.TAG_STRING)) {
                return null;
            }
            JsonObject o = new JsonObject();
            o.addProperty("translate", d.getString("LocName"));
            return o;
        }
    }

    /** The lines under the name, in {@code display.Lore}. */
    static final class Lore implements Component {

        @Override
        public ItemStack write(ItemStack s, JsonElement v, Context ctx) {
            NBTTagList lore = new NBTTagList();
            for (JsonElement line : ComponentValues.array(v)) {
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

        @Override
        public void remove(ItemStack s) {
            ComponentValues.removeDisplay(s, "Lore");
        }

        @Nullable
        @Override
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
    }
}
