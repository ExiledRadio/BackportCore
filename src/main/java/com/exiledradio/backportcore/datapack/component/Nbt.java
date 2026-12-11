package com.exiledradio.backportcore.datapack.component;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonNull;
import com.google.gson.JsonObject;
import com.google.gson.JsonPrimitive;

import net.minecraft.nbt.NBTBase;
import net.minecraft.nbt.NBTPrimitive;
import net.minecraft.nbt.NBTTagByte;
import net.minecraft.nbt.NBTTagByteArray;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.nbt.NBTTagDouble;
import net.minecraft.nbt.NBTTagFloat;
import net.minecraft.nbt.NBTTagInt;
import net.minecraft.nbt.NBTTagIntArray;
import net.minecraft.nbt.NBTTagList;
import net.minecraft.nbt.NBTTagLong;
import net.minecraft.nbt.NBTTagLongArray;
import net.minecraft.nbt.NBTTagString;
import net.minecraft.util.text.ITextComponent;
import net.minecraft.util.text.TextComponentTranslation;

import javax.annotation.Nullable;

/**
 * JSON and NBT, both ways, and text components as 1.12.2 item names keep them. Components come as either: JSON in data
 * files, NBT in structure files and SNBT.
 */
final class Nbt {

    private Nbt() {
    }

    // ---- JSON and NBT

    /** @return the NBT as JSON: numbers as numbers (a byte too: NBT has no booleans), lists and arrays as arrays */
    static JsonElement toJson(@Nullable NBTBase tag) {
        if (tag == null) {
            return JsonNull.INSTANCE;
        }
        if (tag instanceof NBTTagString) {
            return new JsonPrimitive(((NBTTagString) tag).getString());
        }
        if (tag instanceof NBTTagDouble || tag instanceof NBTTagFloat) {
            return new JsonPrimitive(((NBTPrimitive) tag).getDouble());
        }
        if (tag instanceof NBTTagLong) {
            return new JsonPrimitive(((NBTTagLong) tag).getLong());
        }
        if (tag instanceof NBTPrimitive) {
            return new JsonPrimitive(((NBTPrimitive) tag).getInt());
        }
        if (tag instanceof NBTTagIntArray) {
            JsonArray a = new JsonArray();
            for (int i : ((NBTTagIntArray) tag).getIntArray()) {
                a.add(i);
            }
            return a;
        }
        if (tag instanceof NBTTagByteArray) {
            JsonArray a = new JsonArray();
            for (byte b : ((NBTTagByteArray) tag).getByteArray()) {
                a.add(b);
            }
            return a;
        }
        if (tag instanceof NBTTagList) {
            JsonArray a = new JsonArray();
            NBTTagList list = (NBTTagList) tag;
            for (int i = 0; i < list.tagCount(); i++) {
                a.add(toJson(list.get(i)));
            }
            return a;
        }
        JsonObject o = new JsonObject();
        if (tag instanceof NBTTagCompound) {
            NBTTagCompound c = (NBTTagCompound) tag;
            for (String key : c.getKeySet()) {
                o.add(key, toJson(c.getTag(key)));
            }
        } else if (tag instanceof NBTTagLongArray) {
            // 1.12.2 keeps no getter for it; never a component value.
            return new JsonArray();
        }
        return o;
    }

    /**
     * @return the JSON as NBT: true/false as bytes, whole numbers as ints (longs past int), others as doubles; a list
     *         of mixed kinds keeps the first kind's (NBT lists hold one kind)
     */
    static NBTBase fromJson(JsonElement e) {
        if (e == null || e.isJsonNull()) {
            return new NBTTagCompound();
        }
        if (e.isJsonPrimitive()) {
            JsonPrimitive p = e.getAsJsonPrimitive();
            if (p.isBoolean()) {
                return new NBTTagByte((byte) (p.getAsBoolean() ? 1 : 0));
            }
            if (p.isNumber()) {
                double d = p.getAsDouble();
                if (d == Math.rint(d) && !p.getAsString().contains(".") && !p.getAsString().contains("e")) {
                    long l = p.getAsLong();
                    return l == (int) l ? new NBTTagInt((int) l) : new NBTTagLong(l);
                }
                return new NBTTagDouble(d);
            }
            return new NBTTagString(p.getAsString());
        }
        if (e.isJsonArray()) {
            NBTTagList list = new NBTTagList();
            for (JsonElement c : e.getAsJsonArray()) {
                NBTBase n = fromJson(c);
                if (list.tagCount() == 0 || list.getTagType() == n.getId()) {
                    list.appendTag(n);
                }
            }
            return list;
        }
        NBTTagCompound c = new NBTTagCompound();
        for (java.util.Map.Entry<String, JsonElement> en : e.getAsJsonObject().entrySet()) {
            c.setTag(en.getKey(), fromJson(en.getValue()));
        }
        return c;
    }

    /** @return the value as it reads back from NBT, so JSON and NBT forms of one value compare equal */
    static JsonElement normalize(JsonElement e) {
        return toJson(fromJson(e));
    }

    /** @return a compound from SNBT (a string) or a JSON object; null when it is neither */
    @Nullable
    static NBTTagCompound compound(JsonElement e) {
        if (e.isJsonPrimitive()) {
            return Components.snbt(e.getAsString());
        }
        if (e.isJsonObject()) {
            return (NBTTagCompound) fromJson(e);
        }
        return null;
    }

    // ---- text

    /** A text component as 1.12.2 shows an item name: a translation key alone, or text (with section-sign codes). */
    static final class Text {

        /** A bare translation's key, or null. */
        @Nullable
        final String key;
        /** The text, or null with a key. */
        @Nullable
        final String text;

        Text(@Nullable String key, @Nullable String text) {
            this.key = key;
            this.text = text;
        }

        /** @return the text, or the key when there is only a key */
        String plain() {
            return this.text != null ? this.text : this.key;
        }
    }

    /**
     * A text component of any version: a JSON string holding one (1.14-1.21.4), plain text (1.21.5+, or an older
     * name that is not JSON), or a component object or list.
     *
     * @return null for nothing readable
     */
    @Nullable
    static Text text(@Nullable JsonElement e, Components.Context ctx) {
        if (e == null || e.isJsonNull()) {
            return null;
        }
        ITextComponent c;
        try {
            if (e.isJsonPrimitive()) {
                String s = e.getAsString();
                boolean json = (ctx.format == null || !ctx.inlineText()) && looksJson(s);
                if (!json) {
                    return new Text(null, s);
                }
                c = ITextComponent.Serializer.jsonToComponent(s);
            } else {
                c = ITextComponent.Serializer.fromJsonLenient(e.toString());
            }
        } catch (RuntimeException ex) {
            return e.isJsonPrimitive() ? new Text(null, e.getAsString()) : null;
        }
        if (c == null) {
            return null;
        }
        if (c instanceof TextComponentTranslation && c.getSiblings().isEmpty() && ((TextComponentTranslation) c).getFormatArgs().length == 0) {
            // A lone translation stays one (1.12.2's LocName), so each client reads it in its own language. Its style
            // (the ominous banner's gold) has no place there.
            return new Text(((TextComponentTranslation) c).getKey(), null);
        }
        return new Text(null, legacy(c));
    }

    /** @return the component's text: plain when nothing in it is styled, else with 1.12.2's section-sign codes */
    static String legacy(ITextComponent c) {
        boolean styled = false;
        for (ITextComponent part : c) {
            styled |= !part.getStyle().isEmpty();
        }
        if (!styled) {
            return c.getUnformattedText();
        }
        String s = c.getFormattedText();
        while (s.endsWith("§r")) {
            s = s.substring(0, s.length() - 2);
        }
        return s;
    }

    static boolean looksJson(String s) {
        String t = s.trim();
        return t.startsWith("{") || t.startsWith("[") || t.startsWith("\"");
    }
}
