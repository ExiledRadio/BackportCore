package com.exiledradio.backportcore.datapack.component;

import com.exiledradio.backportcore.mcfunction.nbt.Snbt;
import com.exiledradio.backportcore.mcfunction.text.Texts;
import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonNull;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.google.gson.JsonPrimitive;
import com.google.gson.stream.JsonReader;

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
import net.minecraft.nbt.NBTTagShort;
import net.minecraft.nbt.NBTTagString;
import net.minecraftforge.common.util.Constants;
import net.minecraft.util.text.ITextComponent;
import net.minecraft.util.text.TextComponentTranslation;

import java.io.StringReader;
import java.math.BigDecimal;
import java.util.Map;

import javax.annotation.Nullable;

/**
 * JSON and NBT, both ways, and text components as 1.12.2 item names keep them. Components come as either: JSON in data
 * files, NBT in structure files and SNBT.
 */
public final class Nbt {

    private Nbt() {
    }

    // ---- JSON and NBT

    /** @return the NBT as JSON: numbers as numbers (a byte too: NBT has no booleans), lists and arrays as arrays */
    public static JsonElement toJson(@Nullable NBTBase tag) {
        if (tag == null) {
            return JsonNull.INSTANCE;
        }
        if (tag instanceof NBTTagString) {
            return new JsonPrimitive(((NBTTagString) tag).getString());
        }
        if (tag instanceof NBTPrimitive) {
            return number((NBTPrimitive) tag);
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
                a.add(toJson(Snbt.unwrap(list.get(i))));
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

    /** A number as JSON that keeps its NBT type, so {@link #fromJson} gives the same tag back. */
    public static JsonPrimitive number(NBTPrimitive n) {
        switch (n.getId()) {
            case Constants.NBT.TAG_BYTE:
                return new JsonPrimitive(n.getByte());
            case Constants.NBT.TAG_SHORT:
                return new JsonPrimitive(n.getShort());
            case Constants.NBT.TAG_LONG:
                return new JsonPrimitive(n.getLong());
            case Constants.NBT.TAG_FLOAT:
                return new JsonPrimitive(n.getFloat());
            case Constants.NBT.TAG_DOUBLE:
                return new JsonPrimitive(n.getDouble());
            default:
                return new JsonPrimitive(n.getInt());
        }
    }

    /** A number of a JSON file takes the smallest type that holds it, as today's game reads one; one made from a tag keeps its type. */
    private static NBTBase number(Number n, String text) {
        if (n instanceof Byte) {
            return new NBTTagByte(n.byteValue());
        }
        if (n instanceof Short) {
            return new NBTTagShort(n.shortValue());
        }
        if (n instanceof Integer) {
            return new NBTTagInt(n.intValue());
        }
        if (n instanceof Long) {
            return new NBTTagLong(n.longValue());
        }
        if (n instanceof Float) {
            return new NBTTagFloat(n.floatValue());
        }
        BigDecimal d = new BigDecimal(text);
        try {
            long l = d.longValueExact();
            return l == (byte) l ? new NBTTagByte((byte) l) : l == (short) l ? new NBTTagShort((short) l)
                    : l == (int) l ? new NBTTagInt((int) l) : new NBTTagLong(l);
        } catch (ArithmeticException decimal) {
            return d.floatValue() == d.doubleValue() ? new NBTTagFloat(d.floatValue()) : new NBTTagDouble(d.doubleValue());
        }
    }

    /** Puts a list's numbers in one type: 1.12.2's lists hold one kind. */
    private static NBTBase widen(NBTPrimitive n, int type) {
        switch (type) {
            case Constants.NBT.TAG_BYTE:
                return n.copy();
            case Constants.NBT.TAG_SHORT:
                return new NBTTagShort(n.getShort());
            case Constants.NBT.TAG_INT:
                return new NBTTagInt(n.getInt());
            case Constants.NBT.TAG_LONG:
                return new NBTTagLong(n.getLong());
            case Constants.NBT.TAG_FLOAT:
                return new NBTTagFloat(n.getFloat());
            default:
                return new NBTTagDouble(n.getDouble());
        }
    }

    /**
     * @return the JSON as NBT: true/false as bytes, numbers as {@link #number(Number, String)}; a list of numbers takes
     *         the widest type among them, one of other mixed kinds keeps the first kind's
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
                return number(p.getAsNumber(), p.getAsString());
            }
            return new NBTTagString(p.getAsString());
        }
        if (e.isJsonArray()) {
            NBTTagList list = new NBTTagList();
            int type = 0;
            for (JsonElement c : e.getAsJsonArray()) {
                type = c.isJsonPrimitive() && type >= 0 && !c.getAsJsonPrimitive().isString() ? Math.max(type, fromJson(c).getId()) : -1;
            }
            for (JsonElement c : e.getAsJsonArray()) {
                NBTBase n = fromJson(c);
                n = type > 0 ? widen((NBTPrimitive) n, type) : n;
                if (list.tagCount() == 0 || list.getTagType() == n.getId()) {
                    list.appendTag(n);
                }
            }
            return list;
        }
        NBTTagCompound c = new NBTTagCompound();
        for (Map.Entry<String, JsonElement> en : e.getAsJsonObject().entrySet()) {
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
    public static NBTTagCompound compound(JsonElement e) {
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
        /** A bare translation's style, as section-sign codes. */
        final String codes;

        Text(@Nullable String key, @Nullable String text) {
            this(key, text, "");
        }

        Text(@Nullable String key, @Nullable String text, String codes) {
            this.key = key;
            this.text = text;
            this.codes = codes;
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
                JsonReader r = new JsonReader(new StringReader(s));
                r.setLenient(true);
                c = Texts.build(new JsonParser().parse(r));
            } else {
                // with 1.19.4's fallback for a translation no mod or pack has
                c = Texts.build(e);
            }
        } catch (RuntimeException ex) {
            return e.isJsonPrimitive() ? new Text(null, e.getAsString()) : null;
        }
        if (c instanceof TextComponentTranslation && c.getSiblings().isEmpty() && ((TextComponentTranslation) c).getFormatArgs().length == 0) {
            // A lone translation stays one (1.12.2's LocName), so each client reads it in its own language. Its style
            // (the ominous banner's gold) has no place there.
            return new Text(((TextComponentTranslation) c).getKey(), null, c.getStyle().isEmpty() ? "" : c.getStyle().getFormattingCode());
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
