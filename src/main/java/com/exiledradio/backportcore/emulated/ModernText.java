package com.exiledradio.backportcore.emulated;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.google.gson.JsonPrimitive;

import net.minecraft.nbt.NBTBase;
import net.minecraft.nbt.NBTPrimitive;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.nbt.NBTTagList;
import net.minecraft.nbt.NBTTagString;
import net.minecraft.util.text.ITextComponent;
import net.minecraft.util.text.Style;
import net.minecraft.util.text.TextComponentKeybind;
import net.minecraft.util.text.TextComponentString;
import net.minecraft.util.text.TextComponentTranslation;
import net.minecraft.util.text.TextFormatting;
import net.minecraft.util.text.event.ClickEvent;
import net.minecraft.util.text.event.HoverEvent;

import javax.annotation.Nullable;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/**
 * Today's text components (1.13-26.x JSON, and 1.21.5's NBT form) as 1.12.2's {@link ITextComponent}, for what
 * Phase 8 shows: text displays and dialogs. Text, translate (with {@code with} and {@code fallback}), keybind; score,
 * selector and nbt show as their plain text (no resolver here); {@code extra}; colors (named, and {@code #rrggbb} to the
 * nearest of the 16), bold, italic, underlined, strikethrough, obfuscated, insertion; click events (1.21.5's
 * {@code click_event} and the older {@code clickEvent}) and {@code show_text} hovers. Never throws: what does not read
 * is plain text.
 *
 * @since 1.9.0
 */
public final class ModernText {

    private ModernText() {
    }

    /** @return the component of a JSON string as stored in NBT ({@code '"hi"'}, {@code '{"text":"hi"}'}), or of plain text */
    public static ITextComponent parse(@Nullable String json) {
        if (json == null || json.isEmpty()) {
            return new TextComponentString("");
        }
        try {
            return of(new JsonParser().parse(json));
        } catch (RuntimeException e) {
            return new TextComponentString(json);
        }
    }

    /** @return the component of an NBT tag: a string (JSON before 1.21.5, plain after), a compound or a list */
    public static ITextComponent ofNbt(@Nullable NBTBase tag) {
        if (tag == null) {
            return new TextComponentString("");
        }
        if (tag instanceof NBTTagString) {
            String s = ((NBTTagString) tag).getString();
            String t = s.trim();
            return t.startsWith("{") || t.startsWith("[") || t.startsWith("\"") ? parse(s) : new TextComponentString(s);
        }
        return of(json(tag));
    }

    /** @return an NBT tag as JSON (numbers, strings, lists, compounds) */
    public static JsonElement json(NBTBase tag) {
        if (tag instanceof NBTTagCompound) {
            JsonObject o = new JsonObject();
            NBTTagCompound c = (NBTTagCompound) tag;
            for (String key : c.getKeySet()) {
                o.add(key, json(c.getTag(key)));
            }
            return o;
        }
        if (tag instanceof NBTTagList) {
            JsonArray a = new JsonArray();
            NBTTagList l = (NBTTagList) tag;
            for (int i = 0; i < l.tagCount(); i++) {
                a.add(json(l.get(i)));
            }
            return a;
        }
        if (tag instanceof NBTTagString) {
            return new JsonPrimitive(((NBTTagString) tag).getString());
        }
        if (tag instanceof NBTPrimitive) {
            if (tag.getId() == 1) {
                // A byte: also how SNBT writes true and false.
                byte b = ((NBTPrimitive) tag).getByte();
                return b == 0 || b == 1 ? new JsonPrimitive(b == 1) : new JsonPrimitive(b);
            }
            return new JsonPrimitive(((NBTPrimitive) tag).getDouble());
        }
        return new JsonPrimitive(tag.toString());
    }

    public static ITextComponent of(@Nullable JsonElement e) {
        if (e == null || e.isJsonNull()) {
            return new TextComponentString("");
        }
        if (e.isJsonPrimitive()) {
            JsonPrimitive p = e.getAsJsonPrimitive();
            if (p.isNumber()) {
                double d = p.getAsDouble();
                return new TextComponentString(d == Math.rint(d) ? Long.toString((long) d) : Double.toString(d));
            }
            return new TextComponentString(p.getAsString());
        }
        if (e.isJsonArray()) {
            JsonArray a = e.getAsJsonArray();
            if (a.size() == 0) {
                return new TextComponentString("");
            }
            ITextComponent first = of(a.get(0));
            for (int i = 1; i < a.size(); i++) {
                first.appendSibling(of(a.get(i)));
            }
            return first;
        }
        JsonObject o = e.getAsJsonObject();
        ITextComponent out;
        if (o.has("text")) {
            out = new TextComponentString(string(o.get("text")));
        } else if (o.has("translate")) {
            List<Object> args = new ArrayList<Object>();
            JsonElement with = o.has("with") ? o.get("with") : null;
            if (with != null && with.isJsonArray()) {
                for (JsonElement w : with.getAsJsonArray()) {
                    args.add(of(w));
                }
            }
            String key = string(o.get("translate"));
            boolean known = net.minecraft.util.text.translation.I18n.canTranslate(key);
            if (!known && o.has("fallback")) {
                out = new TextComponentString(string(o.get("fallback")));
            } else {
                out = new TextComponentTranslation(key, args.toArray());
            }
        } else if (o.has("keybind")) {
            out = new TextComponentKeybind(string(o.get("keybind")));
        } else if (o.has("score") && o.get("score").isJsonObject()) {
            JsonObject s = o.getAsJsonObject("score");
            out = new TextComponentString(s.has("value") ? string(s.get("value")) : "");
        } else if (o.has("selector")) {
            out = new TextComponentString(string(o.get("selector")));
        } else {
            out = new TextComponentString("");
        }
        style(o, out.getStyle());
        JsonElement extra = o.get("extra");
        if (extra != null && extra.isJsonArray()) {
            for (JsonElement x : extra.getAsJsonArray()) {
                out.appendSibling(of(x));
            }
        }
        return out;
    }

    private static void style(JsonObject o, Style s) {
        if (o.has("color")) {
            TextFormatting c = color(string(o.get("color")));
            if (c != null) {
                s.setColor(c);
            }
        }
        if (o.has("bold")) {
            s.setBold(bool(o.get("bold")));
        }
        if (o.has("italic")) {
            s.setItalic(bool(o.get("italic")));
        }
        if (o.has("underlined")) {
            s.setUnderlined(bool(o.get("underlined")));
        }
        if (o.has("strikethrough")) {
            s.setStrikethrough(bool(o.get("strikethrough")));
        }
        if (o.has("obfuscated")) {
            s.setObfuscated(bool(o.get("obfuscated")));
        }
        if (o.has("insertion")) {
            s.setInsertion(string(o.get("insertion")));
        }
        JsonElement click = o.has("click_event") ? o.get("click_event") : o.get("clickEvent");
        if (click != null && click.isJsonObject()) {
            ClickEvent ce = click(click.getAsJsonObject());
            if (ce != null) {
                s.setClickEvent(ce);
            }
        }
        JsonElement hover = o.has("hover_event") ? o.get("hover_event") : o.get("hoverEvent");
        if (hover != null && hover.isJsonObject()) {
            JsonObject h = hover.getAsJsonObject();
            String action = string(h.get("action"));
            JsonElement value = h.has("value") ? h.get("value") : h.has("contents") ? h.get("contents") : null;
            if ("show_text".equals(action) && value != null) {
                s.setHoverEvent(new HoverEvent(HoverEvent.Action.SHOW_TEXT, of(value)));
            }
        }
    }

    /** @return 1.12.2's click event of today's (1.21.5: {@code url}, {@code command}, {@code page}; before: {@code value}) */
    @Nullable
    public static ClickEvent click(JsonObject c) {
        String action = string(c.get("action"));
        String value = c.has("value") ? string(c.get("value")) : c.has("url") ? string(c.get("url")) : c.has("command") ? string(c.get("command"))
                : c.has("page") ? string(c.get("page")) : null;
        if (value == null) {
            return null;
        }
        switch (action) {
            case "open_url":
                return new ClickEvent(ClickEvent.Action.OPEN_URL, value);
            case "run_command":
                return new ClickEvent(ClickEvent.Action.RUN_COMMAND, value.startsWith("/") ? value : "/" + value);
            case "suggest_command":
                return new ClickEvent(ClickEvent.Action.SUGGEST_COMMAND, value);
            case "change_page":
                return new ClickEvent(ClickEvent.Action.CHANGE_PAGE, value);
            default:
                return null;
        }
    }

    /** @return a named color or the nearest of the 16 to {@code #rrggbb}; null when neither */
    @Nullable
    public static TextFormatting color(String name) {
        if (name.startsWith("#") && name.length() == 7) {
            try {
                return nearest(Integer.parseInt(name.substring(1), 16));
            } catch (NumberFormatException e) {
                return null;
            }
        }
        TextFormatting f = TextFormatting.getValueByName(name.toLowerCase(Locale.ROOT));
        return f != null && f.isColor() ? f : null;
    }

    private static final int[] RGB = {0x000000, 0x0000AA, 0x00AA00, 0x00AAAA, 0xAA0000, 0xAA00AA, 0xFFAA00, 0xAAAAAA, 0x555555, 0x5555FF, 0x55FF55,
            0x55FFFF, 0xFF5555, 0xFF55FF, 0xFFFF55, 0xFFFFFF};

    static TextFormatting nearest(int rgb) {
        int best = 0;
        long bestD = Long.MAX_VALUE;
        for (int i = 0; i < RGB.length; i++) {
            long dr = ((rgb >> 16) & 255) - ((RGB[i] >> 16) & 255);
            long dg = ((rgb >> 8) & 255) - ((RGB[i] >> 8) & 255);
            long db = (rgb & 255) - (RGB[i] & 255);
            long d = dr * dr + dg * dg + db * db;
            if (d < bestD) {
                bestD = d;
                best = i;
            }
        }
        return TextFormatting.fromColorIndex(best);
    }

    private static String string(@Nullable JsonElement e) {
        return e == null || e.isJsonNull() ? "" : e.isJsonPrimitive() ? e.getAsString() : e.toString();
    }

    private static boolean bool(JsonElement e) {
        if (e.isJsonPrimitive() && e.getAsJsonPrimitive().isNumber()) {
            return e.getAsInt() != 0;
        }
        return e.isJsonPrimitive() && e.getAsBoolean();
    }
}
