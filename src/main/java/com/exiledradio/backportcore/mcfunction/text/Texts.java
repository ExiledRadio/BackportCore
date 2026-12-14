package com.exiledradio.backportcore.mcfunction.text;

import com.exiledradio.backportcore.brigadier.StringReader;
import com.exiledradio.backportcore.brigadier.arguments.ArgumentType;
import com.exiledradio.backportcore.brigadier.context.CommandContext;
import com.exiledradio.backportcore.brigadier.exceptions.CommandSyntaxException;
import com.exiledradio.backportcore.mcfunction.Errors;
import com.exiledradio.backportcore.mcfunction.Source;
import com.exiledradio.backportcore.mcfunction.arg.Selector;
import com.exiledradio.backportcore.mcfunction.nbt.DataTarget;
import com.exiledradio.backportcore.mcfunction.nbt.NbtPath;
import com.exiledradio.backportcore.mcfunction.nbt.Snbt;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.google.gson.JsonPrimitive;

import net.minecraft.entity.Entity;
import net.minecraft.nbt.NBTBase;
import net.minecraft.nbt.NBTPrimitive;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.nbt.NBTTagList;
import net.minecraft.nbt.NBTTagString;
import net.minecraft.scoreboard.ScoreObjective;
import net.minecraft.scoreboard.Scoreboard;
import net.minecraft.util.text.ITextComponent;
import net.minecraft.util.text.Style;
import net.minecraft.util.text.TextComponentKeybind;
import net.minecraft.util.text.TextComponentString;
import net.minecraft.util.text.TextComponentTranslation;
import net.minecraft.util.text.TextFormatting;
import net.minecraft.util.text.event.ClickEvent;
import net.minecraft.util.text.event.HoverEvent;

import javax.annotation.Nullable;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * Today's text components (1.13-1.21.4's JSON and 1.21.5's SNBT, read alike) into 1.12.2's, with {@code selector},
 * {@code score} and {@code nbt} parts resolved for a source, hex colors to the nearest of 1.12.2's sixteen, and
 * click and hover events in both today's spellings.
 *
 * @since 1.9.0
 */
public final class Texts {

    private Texts() {
    }

    // ---- reading from a command

    /** {@code component}: one text component, JSON or SNBT, kept as JSON until it runs. */
    public static ArgumentType<JsonElement> component() {
        return Texts::read;
    }

    public static JsonElement component(CommandContext<Source> ctx, String name) {
        return ctx.getArgument(name, JsonElement.class);
    }

    public static JsonElement read(StringReader r) throws CommandSyntaxException {
        if (!r.canRead()) {
            throw Errors.simple("Expected a text component").createWithContext(r);
        }
        int start = r.getCursor();
        char c = r.peek();
        if (c != '{' && c != '[' && c != '"' && c != '\'') {
            String word = r.readUnquotedString();
            if (word.isEmpty()) {
                throw Errors.simple("Invalid chat component").createWithContext(r);
            }
            return new JsonPrimitive(word);
        }
        int end = scanValue(r.getString(), start);
        if (end < 0) {
            throw Errors.simple("Invalid chat component: unterminated").createWithContext(r);
        }
        String text = r.getString().substring(start, end);
        try {
            JsonElement json = new JsonParser().parse(text);
            r.setCursor(end);
            return json;
        } catch (RuntimeException e) {
            r.setCursor(start);
            throw Errors.dynamic("Invalid chat component: %s").createWithContext(r, e.getMessage());
        }
    }

    /** @return where the JSON or SNBT value starting at {@code start} ends, or -1 */
    static int scanValue(String s, int start) {
        int depth = 0;
        char quote = 0;
        for (int i = start; i < s.length(); i++) {
            char c = s.charAt(i);
            if (quote != 0) {
                if (c == '\\') {
                    i++;
                } else if (c == quote) {
                    quote = 0;
                    if (depth == 0) {
                        return i + 1;
                    }
                }
                continue;
            }
            if (c == '"' || c == '\'') {
                quote = c;
            } else if (c == '{' || c == '[') {
                depth++;
            } else if (c == '}' || c == ']') {
                depth--;
                if (depth == 0) {
                    return i + 1;
                }
            }
        }
        return -1;
    }

    // ---- to 1.12.2

    /** Builds the component, resolving selectors, scores and NBT for the source (null: left as they are). */
    public static ITextComponent resolve(JsonElement json, @Nullable Source s, @Nullable Entity self) {
        try {
            return build(json, s, self, 0);
        } catch (RuntimeException e) {
            return new TextComponentString(json.toString());
        }
    }

    private static final java.util.regex.Pattern ARGUMENT = java.util.regex.Pattern.compile("%(?:(\\d+)\\$)?([%s])");

    /** @return the component with its fallback as text, the arguments in their places, where its key has no translation; else itself */
    private static JsonObject withFallback(JsonObject o) {
        if (o.has("text") || !o.has("translate") || !o.has("fallback") || !o.get("translate").isJsonPrimitive() || !o.get("fallback").isJsonPrimitive()
                || net.minecraft.util.text.translation.I18n.canTranslate(o.get("translate").getAsString())) {
            return o;
        }
        JsonArray with = o.has("with") && o.get("with").isJsonArray() ? o.getAsJsonArray("with") : new JsonArray();
        String text = o.get("fallback").getAsString();
        JsonArray parts = new JsonArray();
        StringBuilder plain = new StringBuilder();
        java.util.regex.Matcher m = ARGUMENT.matcher(text);
        int at = 0;
        int next = 0;
        while (m.find()) {
            plain.append(text, at, m.start());
            at = m.end();
            if ("%".equals(m.group(2))) {
                plain.append('%');
                continue;
            }
            int i = m.group(1) == null ? next++ : Integer.parseInt(m.group(1)) - 1;
            if (i >= 0 && i < with.size()) {
                parts.add(new com.google.gson.JsonPrimitive(plain.toString()));
                plain.setLength(0);
                JsonElement a = with.get(i);
                parts.add(a.isJsonPrimitive() ? new com.google.gson.JsonPrimitive(a.getAsString()) : a);
            }
        }
        plain.append(text, at, text.length());
        JsonObject out = new JsonObject();
        for (java.util.Map.Entry<String, JsonElement> e : o.entrySet()) {
            if (!"translate".equals(e.getKey()) && !"fallback".equals(e.getKey()) && !"with".equals(e.getKey()) && !"type".equals(e.getKey())) {
                out.add(e.getKey(), e.getValue());
            }
        }
        if (parts.size() == 0) {
            out.addProperty("text", plain.toString());
            return out;
        }
        out.addProperty("text", "");
        parts.add(new com.google.gson.JsonPrimitive(plain.toString()));
        if (o.has("extra") && o.get("extra").isJsonArray()) {
            parts.addAll(o.getAsJsonArray("extra"));
        }
        out.add("extra", parts);
        return out;
    }

    /** @return a component 1.12.2 itself will read (a book's page, a sign's line), with the fallbacks it does not know as text */
    public static JsonElement fallbacks(JsonElement json) {
        if (json.isJsonArray()) {
            JsonArray out = new JsonArray();
            for (JsonElement e : json.getAsJsonArray()) {
                out.add(fallbacks(e));
            }
            return out;
        }
        if (!json.isJsonObject()) {
            return json;
        }
        JsonObject out = new JsonObject();
        for (java.util.Map.Entry<String, JsonElement> e : withFallback(json.getAsJsonObject()).entrySet()) {
            out.add(e.getKey(), fallbacks(e.getValue()));
        }
        return out;
    }

    /** The same of JSON text; text that is not JSON stays as it is. */
    public static String fallbacks(String json) {
        if (!json.contains("fallback")) {
            return json;
        }
        try {
            return fallbacks(new JsonParser().parse(json)).toString();
        } catch (RuntimeException e) {
            return json;
        }
    }

    /** Without a source: selectors and scores show as written. */
    public static ITextComponent build(JsonElement json) {
        return resolve(json, null, null);
    }

    private static ITextComponent build(JsonElement json, @Nullable Source s, @Nullable Entity self, int depth) {
        if (depth > 32) {
            return new TextComponentString("");
        }
        if (json == null || json.isJsonNull()) {
            return new TextComponentString("");
        }
        if (json.isJsonPrimitive()) {
            return new TextComponentString(json.getAsString());
        }
        if (json.isJsonArray()) {
            JsonArray a = json.getAsJsonArray();
            if (a.size() == 0) {
                return new TextComponentString("");
            }
            ITextComponent first = build(a.get(0), s, self, depth + 1);
            for (int i = 1; i < a.size(); i++) {
                first.appendSibling(build(a.get(i), s, self, depth + 1));
            }
            return first;
        }
        // A key neither the game, a mod nor a resource pack has shows its fallback (1.19.4) if there is one.
        JsonObject o = withFallback(json.getAsJsonObject());
        ITextComponent out;
        if (o.has("text")) {
            out = new TextComponentString(o.get("text").getAsString());
        } else if (o.has("translate")) {
            String key = o.get("translate").getAsString();
            Object[] args = new Object[0];
            if (o.has("with")) {
                JsonArray with = o.get("with").getAsJsonArray();
                args = new Object[with.size()];
                for (int i = 0; i < with.size(); i++) {
                    JsonElement w = with.get(i);
                    args[i] = w.isJsonPrimitive() && !w.getAsJsonPrimitive().isString() ? w.getAsString() : build(w, s, self, depth + 1);
                }
            }
            out = new TextComponentTranslation(key, args);
        } else if (o.has("score")) {
            out = new TextComponentString(score(o.getAsJsonObject("score"), s, self));
        } else if (o.has("selector")) {
            out = selector(o.get("selector").getAsString(), o.has("separator") ? build(o.get("separator"), s, self, depth + 1) : null, s);
        } else if (o.has("keybind")) {
            out = new TextComponentKeybind(o.get("keybind").getAsString());
        } else if (o.has("nbt")) {
            out = nbt(o, s, self, depth);
        } else if (o.has("object") || o.has("atlas") || o.has("player")) {
            // 1.21.9's object (sprite) components: nothing 1.12.2 can draw.
            out = new TextComponentString("");
        } else {
            out = new TextComponentString("");
        }
        style(o, out.getStyle(), s, self, depth);
        JsonArray extra = o.has("extra") ? o.getAsJsonArray("extra") : null;
        if (extra != null) {
            for (JsonElement e : extra) {
                out.appendSibling(build(e, s, self, depth + 1));
            }
        }
        return out;
    }

    private static void style(JsonObject o, Style st, @Nullable Source s, @Nullable Entity self, int depth) {
        if (o.has("color")) {
            TextFormatting c = color(o.get("color").getAsString());
            if (c != null) {
                st.setColor(c);
            }
        }
        if (o.has("bold")) {
            st.setBold(bool(o.get("bold")));
        }
        if (o.has("italic")) {
            st.setItalic(bool(o.get("italic")));
        }
        if (o.has("underlined")) {
            st.setUnderlined(bool(o.get("underlined")));
        }
        if (o.has("strikethrough")) {
            st.setStrikethrough(bool(o.get("strikethrough")));
        }
        if (o.has("obfuscated")) {
            st.setObfuscated(bool(o.get("obfuscated")));
        }
        if (o.has("insertion")) {
            st.setInsertion(o.get("insertion").getAsString());
        }
        JsonObject click = o.has("click_event") ? o.getAsJsonObject("click_event") : o.has("clickEvent") ? o.getAsJsonObject("clickEvent") : null;
        if (click != null) {
            ClickEvent ce = click(click);
            if (ce != null) {
                st.setClickEvent(ce);
            }
        }
        JsonObject hover = o.has("hover_event") ? o.getAsJsonObject("hover_event") : o.has("hoverEvent") ? o.getAsJsonObject("hoverEvent") : null;
        if (hover != null) {
            HoverEvent he = hover(hover, s, self, depth);
            if (he != null) {
                st.setHoverEvent(he);
            }
        }
    }

    static boolean bool(JsonElement e) {
        if (e.isJsonPrimitive() && e.getAsJsonPrimitive().isBoolean()) {
            return e.getAsBoolean();
        }
        String v = e.getAsString();
        return v.equals("true") || v.equals("1b") || v.equals("1");
    }

    /** @return 1.12.2's click event of today's (1.21.5: {@code url}, {@code command}, {@code page}; before: {@code value}) */
    @Nullable
    public static ClickEvent click(JsonObject c) {
        String action = c.has("action") ? c.get("action").getAsString() : "";
        String value;
        if (c.has("value")) {
            value = c.get("value").getAsString();
        } else if (c.has("url")) {
            value = c.get("url").getAsString();
        } else if (c.has("command")) {
            value = c.get("command").getAsString();
        } else if (c.has("page")) {
            value = c.get("page").getAsString();
        } else if (c.has("path")) {
            value = c.get("path").getAsString();
        } else {
            value = "";
        }
        switch (action) {
            case "open_url":
                return new ClickEvent(ClickEvent.Action.OPEN_URL, value);
            case "open_file":
                return new ClickEvent(ClickEvent.Action.OPEN_FILE, value);
            case "run_command":
                // 1.21.5 dropped the leading slash; 1.12.2's client sends chat without one as a message.
                return new ClickEvent(ClickEvent.Action.RUN_COMMAND, value.startsWith("/") ? value : "/" + value);
            case "suggest_command":
                return new ClickEvent(ClickEvent.Action.SUGGEST_COMMAND, value);
            case "change_page":
                return new ClickEvent(ClickEvent.Action.CHANGE_PAGE, value);
            case "copy_to_clipboard":
                return new ClickEvent(ClickEvent.Action.SUGGEST_COMMAND, value);
            default:
                return null;
        }
    }

    @Nullable
    private static HoverEvent hover(JsonObject h, @Nullable Source s, @Nullable Entity self, int depth) {
        String action = h.has("action") ? h.get("action").getAsString() : "";
        JsonElement v = h.has("contents") ? h.get("contents") : h.has("value") ? h.get("value") : h.has("text") ? h.get("text") : null;
        switch (action) {
            case "show_text":
                return v == null ? null : new HoverEvent(HoverEvent.Action.SHOW_TEXT, build(v, s, self, depth + 1));
            case "show_item": {
                JsonObject item = v != null && v.isJsonObject() ? v.getAsJsonObject() : h;
                String id = item.has("id") ? item.get("id").getAsString() : v != null && v.isJsonPrimitive() ? v.getAsString() : "minecraft:air";
                NBTTagCompound modern = new NBTTagCompound();
                modern.setString("id", id);
                modern.setInteger("count", item.has("count") ? item.get("count").getAsInt() : 1);
                net.minecraft.item.ItemStack stack = com.exiledradio.backportcore.mcfunction.nbt.EntityNbt.stack(modern);
                return new HoverEvent(HoverEvent.Action.SHOW_ITEM, new TextComponentString(stack.writeToNBT(new NBTTagCompound()).toString()));
            }
            default:
                return null;
        }
    }

    private static final int[][] RGB = {
            {0, 0, 0}, {0, 0, 170}, {0, 170, 0}, {0, 170, 170}, {170, 0, 0}, {170, 0, 170}, {255, 170, 0}, {170, 170, 170},
            {85, 85, 85}, {85, 85, 255}, {85, 255, 85}, {85, 255, 255}, {255, 85, 85}, {255, 85, 255}, {255, 255, 85}, {255, 255, 255}};

    /** A named color, or a {@code #RRGGBB} as the nearest of 1.12.2's. */
    @Nullable
    public static TextFormatting color(String name) {
        if (name.startsWith("#") && name.length() == 7) {
            try {
                int rgb = Integer.parseInt(name.substring(1), 16);
                int r = rgb >> 16 & 255;
                int g = rgb >> 8 & 255;
                int b = rgb & 255;
                int best = 15;
                long bestD = Long.MAX_VALUE;
                for (int i = 0; i < 16; i++) {
                    long d = (long) (RGB[i][0] - r) * (RGB[i][0] - r) + (long) (RGB[i][1] - g) * (RGB[i][1] - g) + (long) (RGB[i][2] - b) * (RGB[i][2] - b);
                    if (d < bestD) {
                        bestD = d;
                        best = i;
                    }
                }
                return TextFormatting.fromColorIndex(best);
            } catch (NumberFormatException e) {
                return null;
            }
        }
        TextFormatting f = TextFormatting.getValueByName(name.toLowerCase(Locale.ROOT));
        return f != null && f.isColor() ? f : name.equals("reset") ? TextFormatting.RESET : null;
    }

    private static String score(JsonObject sc, @Nullable Source s, @Nullable Entity self) {
        if (sc.has("value")) {
            return sc.get("value").getAsString();
        }
        if (s == null) {
            return "";
        }
        String name = sc.get("name").getAsString();
        String objective = sc.get("objective").getAsString();
        Scoreboard board = s.server.getWorld(0).getScoreboard();
        ScoreObjective o = com.exiledradio.backportcore.mcfunction.arg.Objectives.find(board, s.server, objective);
        if (o == null) {
            return "";
        }
        String holder = name;
        if (name.equals("*")) {
            if (self == null) {
                return "";
            }
            holder = Selector.holderName(self);
        } else if (name.startsWith("@")) {
            try {
                List<Entity> found = Selector.read(new StringReader(name)).find(s);
                if (found.size() != 1) {
                    return "";
                }
                holder = Selector.holderName(found.get(0));
            } catch (CommandSyntaxException e) {
                return "";
            }
        }
        if (!board.entityHasObjective(holder, o)) {
            return "";
        }
        return Integer.toString(board.getOrCreateScore(holder, o).getScorePoints());
    }

    private static ITextComponent selector(String text, @Nullable ITextComponent separator, @Nullable Source s) {
        if (s == null) {
            return new TextComponentString(text);
        }
        try {
            List<Entity> found = Selector.read(new StringReader(text)).find(s);
            return join(found, separator);
        } catch (CommandSyntaxException e) {
            return new TextComponentString(text);
        }
    }

    /** Names joined by ", " (gray) or the separator, as today's selector components are. */
    public static ITextComponent join(List<Entity> found, @Nullable ITextComponent separator) {
        ITextComponent out = new TextComponentString("");
        for (int i = 0; i < found.size(); i++) {
            if (i > 0) {
                if (separator != null) {
                    out.appendSibling(separator.createCopy());
                } else {
                    ITextComponent comma = new TextComponentString(", ");
                    comma.getStyle().setColor(TextFormatting.GRAY);
                    out.appendSibling(comma);
                }
            }
            out.appendSibling(found.get(i).getDisplayName());
        }
        return out;
    }

    private static ITextComponent nbt(JsonObject o, @Nullable Source s, @Nullable Entity self, int depth) {
        if (s == null) {
            return new TextComponentString("");
        }
        try {
            NbtPath path = NbtPath.parse(o.get("nbt").getAsString());
            List<NBTTagCompound> roots = DataTarget.fromComponent(o, s);
            boolean interpret = o.has("interpret") && bool(o.get("interpret"));
            ITextComponent separator = o.has("separator") ? build(o.get("separator"), s, self, depth + 1) : new TextComponentString(", ");
            ITextComponent out = new TextComponentString("");
            boolean first = true;
            for (NBTTagCompound root : roots) {
                List<NBTBase> found;
                try {
                    found = path.get(root);
                } catch (CommandSyntaxException e) {
                    continue;
                }
                for (NBTBase t : found) {
                    if (!first) {
                        out.appendSibling(separator.createCopy());
                    }
                    first = false;
                    if (interpret) {
                        out.appendSibling(build(nbtToJson(t, true), s, self, depth + 1));
                    } else {
                        out.appendSibling(new TextComponentString(t instanceof NBTTagString ? ((NBTTagString) t).getString() : Snbt.write(t)));
                    }
                }
            }
            return out;
        } catch (CommandSyntaxException | RuntimeException e) {
            return new TextComponentString("");
        }
    }

    // ---- NBT and text

    /**
     * A component held in NBT as JSON: a string of JSON (1.13-1.21.4) or the component itself (1.21.5).
     *
     * @param stringIsJson read a string tag as JSON text (else as a plain text component)
     */
    public static JsonElement nbtToJson(NBTBase t, boolean stringIsJson) {
        if (t instanceof NBTTagString) {
            String v = ((NBTTagString) t).getString();
            if (stringIsJson) {
                try {
                    return new JsonParser().parse(v);
                } catch (RuntimeException e) {
                    return new JsonPrimitive(v);
                }
            }
            return new JsonPrimitive(v);
        }
        if (t instanceof NBTTagCompound) {
            JsonObject o = new JsonObject();
            NBTTagCompound c = (NBTTagCompound) t;
            for (String k : c.getKeySet()) {
                NBTBase v = c.getTag(k);
                o.add(k, v instanceof NBTTagCompound || v instanceof NBTTagList ? nbtToJson(v, false) : primitive(v));
            }
            return o;
        }
        if (t instanceof NBTTagList) {
            JsonArray a = new JsonArray();
            NBTTagList l = (NBTTagList) t;
            for (int i = 0; i < l.tagCount(); i++) {
                a.add(nbtToJson(com.exiledradio.backportcore.mcfunction.nbt.Snbt.unwrap(l.get(i)), false));
            }
            return a;
        }
        return primitive(t);
    }

    private static JsonElement primitive(NBTBase v) {
        if (v instanceof NBTTagString) {
            return new JsonPrimitive(((NBTTagString) v).getString());
        }
        if (v instanceof net.minecraft.nbt.NBTTagByte) {
            byte b = ((NBTPrimitive) v).getByte();
            return b == 0 || b == 1 ? new JsonPrimitive(b == 1) : new JsonPrimitive(b);
        }
        if (v instanceof NBTPrimitive) {
            return new JsonPrimitive(((NBTPrimitive) v).getDouble() % 1 == 0 ? (Number) ((NBTPrimitive) v).getLong() : ((NBTPrimitive) v).getDouble());
        }
        return new JsonPrimitive(v.toString());
    }

    /** @return the component of a JSON string as NBT stores it ({@code '"hi"'}, {@code '{"text":"hi"}'}), or of plain text; never throws */
    public static ITextComponent parse(@Nullable String json) {
        if (json == null || json.isEmpty()) {
            return new TextComponentString("");
        }
        try {
            return build(new JsonParser().parse(json));
        } catch (RuntimeException e) {
            return new TextComponentString(json);
        }
    }

    /** @return the component of an NBT tag: a string (JSON before 1.21.5, plain after), a compound or a list */
    public static ITextComponent ofNbt(@Nullable NBTBase t) {
        if (t == null) {
            return new TextComponentString("");
        }
        return build(nbtToJson(t, t instanceof NBTTagString && looksJson(((NBTTagString) t).getString())));
    }

    /** The plain text of a name held in NBT (JSON string, plain string, or 1.21.5's compound). */
    public static String plain(NBTBase t) {
        return build(nbtToJson(t, t instanceof NBTTagString && looksJson(((NBTTagString) t).getString()))).getUnformattedText();
    }

    /** 1.12.2's item name text: today's component flattened, its formatting kept as section codes. */
    public static String legacyText(NBTBase t) {
        ITextComponent c = build(nbtToJson(t, t instanceof NBTTagString && looksJson(((NBTTagString) t).getString())));
        String f = c.getFormattedText();
        // 1.12.2's getFormattedText ends every part with a reset; drop a trailing one.
        return f.endsWith("§r") ? f.substring(0, f.length() - 2) : f;
    }

    /** 1.12.2's text with its section codes as today's NBT text: a plain string, or texts with color and style. */
    public static NBTBase ofLegacy(String s) {
        if (s.indexOf('\u00a7') < 0) {
            return new net.minecraft.nbt.NBTTagString(s);
        }
        NBTTagList parts = new NBTTagList();
        NBTTagCompound style = new NBTTagCompound();
        StringBuilder text = new StringBuilder();
        for (int i = 0; i <= s.length(); i++) {
            TextFormatting f = null;
            if (i + 1 < s.length() && s.charAt(i) == '\u00a7') {
                for (TextFormatting t : TextFormatting.values()) {
                    if (t.toString().charAt(1) == Character.toLowerCase(s.charAt(i + 1))) {
                        f = t;
                    }
                }
            }
            if (f == null && i < s.length()) {
                text.append(s.charAt(i));
                continue;
            }
            if (text.length() > 0) {
                NBTTagCompound part = style.copy();
                part.setString("text", text.toString());
                parts.appendTag(part);
                text.setLength(0);
            }
            if (f != null) {
                i++;
                if (f.isColor() || f == TextFormatting.RESET) {
                    style = new NBTTagCompound();
                }
                if (f.isColor()) {
                    style.setString("color", f.getFriendlyName());
                } else if (f != TextFormatting.RESET) {
                    style.setBoolean(f == TextFormatting.UNDERLINE ? "underlined" : f.getFriendlyName(), true);
                }
            }
        }
        if (parts.tagCount() == 0) {
            return new net.minecraft.nbt.NBTTagString("");
        }
        if (parts.tagCount() == 1) {
            return parts.get(0);
        }
        NBTTagCompound all = new NBTTagCompound();
        all.setString("text", "");
        all.setTag("extra", parts);
        return all;
    }

    static boolean looksJson(String s) {
        String t = s.trim();
        return t.startsWith("{") || t.startsWith("[") || t.startsWith("\"");
    }

    public static String toJson(ITextComponent c) {
        return ITextComponent.Serializer.componentToJson(c);
    }

    /** Plain text of a JSON component (for logs and names). */
    public static String plain(JsonElement json) {
        return build(json).getUnformattedText();
    }

    @SuppressWarnings("unused")
    private static Map<String, String> none() {
        return null;
    }
}
