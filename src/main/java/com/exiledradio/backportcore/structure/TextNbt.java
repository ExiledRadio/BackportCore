package com.exiledradio.backportcore.structure;

import com.exiledradio.backportcore.mcfunction.nbt.Snbt;
import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.google.gson.JsonPrimitive;
import com.google.gson.stream.JsonReader;

import net.minecraft.nbt.NBTBase;
import net.minecraft.nbt.NBTPrimitive;
import net.minecraft.nbt.NBTTagByte;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.nbt.NBTTagDouble;
import net.minecraft.nbt.NBTTagList;
import net.minecraft.nbt.NBTTagString;
import net.minecraftforge.common.util.Constants;

import javax.annotation.Nullable;
import java.io.StringReader;
import java.util.Map;

/** Text components between 1.12.2's JSON strings and today's NBT. */
final class TextNbt {

    private TextNbt() {
    }

    /**
     * 1.12.2's JSON text to today's NBT text: a plain string where there is only text, else a compound. Text that is
     * not JSON is taken as it is.
     */
    static NBTBase text(String json) {
        if (json == null || json.isEmpty()) {
            return new NBTTagString("");
        }
        JsonElement element;
        try {
            JsonReader reader = new JsonReader(new StringReader(json));
            reader.setLenient(true);
            element = new JsonParser().parse(reader);
        } catch (RuntimeException e) {
            return new NBTTagString(json);
        }
        NBTBase out = component(element);
        return out == null ? new NBTTagString(json) : out;
    }

    @Nullable
    private static NBTBase component(JsonElement e) {
        if (e == null || e.isJsonNull()) {
            return null;
        }
        if (e.isJsonPrimitive()) {
            return new NBTTagString(e.getAsString());
        }
        if (e.isJsonArray()) {
            // An array is its first element with the rest as extra.
            JsonArray array = e.getAsJsonArray();
            if (array.size() == 0) {
                return new NBTTagString("");
            }
            NBTTagCompound first = asCompound(component(array.get(0)));
            NBTTagList extra = new NBTTagList();
            for (int i = 1; i < array.size(); i++) {
                extra.appendTag(asCompound(component(array.get(i))));
            }
            if (extra.tagCount() > 0) {
                first.setTag("extra", extra);
            }
            return first;
        }
        JsonObject o = e.getAsJsonObject();
        NBTTagCompound out = new NBTTagCompound();
        for (Map.Entry<String, JsonElement> kv : o.entrySet()) {
            String key = kv.getKey();
            JsonElement v = kv.getValue();
            switch (key) {
                case "extra":
                case "with": {
                    NBTTagList list = new NBTTagList();
                    if (v.isJsonArray()) {
                        for (JsonElement x : v.getAsJsonArray()) {
                            list.appendTag(asCompound(component(x)));
                        }
                    }
                    out.setTag(key, list);
                    break;
                }
                case "clickEvent": {
                    NBTTagCompound click = click(v);
                    if (click != null) {
                        out.setTag("click_event", click);
                    }
                    break;
                }
                case "hoverEvent": {
                    if (v.isJsonObject() && "show_text".equals(string(v.getAsJsonObject().get("action")))) {
                        NBTBase value = component(v.getAsJsonObject().get("value"));
                        if (value != null) {
                            NBTTagCompound hover = new NBTTagCompound();
                            hover.setString("action", "show_text");
                            hover.setTag("value", value);
                            out.setTag("hover_event", hover);
                        }
                    }
                    break;
                }
                default:
                    if (v.isJsonPrimitive()) {
                        JsonPrimitive p = v.getAsJsonPrimitive();
                        if (p.isBoolean()) {
                            out.setByte(key, (byte) (p.getAsBoolean() ? 1 : 0));
                        } else if (p.isNumber()) {
                            out.setTag(key, new NBTTagDouble(p.getAsDouble()));
                        } else {
                            out.setString(key, p.getAsString());
                        }
                    } else if (v.isJsonObject()) {
                        NBTBase inner = component(v);
                        if (inner != null) {
                            out.setTag(key, inner);
                        }
                    }
                    break;
            }
        }
        if (out.getKeySet().size() == 1 && out.hasKey("text", Constants.NBT.TAG_STRING)) {
            return new NBTTagString(out.getString("text"));
        }
        return out;
    }

    @Nullable
    private static NBTTagCompound click(JsonElement v) {
        if (!v.isJsonObject()) {
            return null;
        }
        String action = string(v.getAsJsonObject().get("action"));
        String value = string(v.getAsJsonObject().get("value"));
        if (action == null || value == null) {
            return null;
        }
        NBTTagCompound out = new NBTTagCompound();
        out.setString("action", action);
        switch (action) {
            case "run_command":
            case "suggest_command":
                out.setString("command", value.startsWith("/") ? value.substring(1) : value);
                return out;
            case "open_url":
                out.setString("url", value);
                return out;
            case "change_page":
                try {
                    out.setInteger("page", Integer.parseInt(value.trim()));
                    return out;
                } catch (NumberFormatException e) {
                    return null;
                }
            default:
                return null;
        }
    }

    @Nullable
    private static String string(@Nullable JsonElement e) {
        return e != null && e.isJsonPrimitive() ? e.getAsString() : null;
    }

    /** A text as a compound: lists of text are written as compounds, since an NBT list holds one type. */
    static NBTTagCompound asCompound(@Nullable NBTBase text) {
        if (text instanceof NBTTagCompound) {
            return (NBTTagCompound) text;
        }
        NBTTagCompound c = new NBTTagCompound();
        c.setString("text", text instanceof NBTTagString ? ((NBTTagString) text).getString() : "");
        return c;
    }

    /** Today's NBT text (or a 1.20 to 1.21.4 JSON string) as 1.12.2's JSON. */
    static String json(NBTBase text) {
        if (text instanceof NBTTagString) {
            String s = ((NBTTagString) text).getString();
            String trimmed = s.trim();
            if (trimmed.startsWith("{") || trimmed.startsWith("[") || trimmed.startsWith("\"")) {
                return s;
            }
            return new JsonPrimitive(s).toString();
        }
        return jsonOf(text).toString();
    }

    private static JsonElement jsonOf(NBTBase tag) {
        if (tag instanceof NBTTagString) {
            return new JsonPrimitive(((NBTTagString) tag).getString());
        }
        if (tag instanceof NBTTagByte) {
            return new JsonPrimitive(((NBTTagByte) tag).getByte() != 0);
        }
        if (tag instanceof NBTPrimitive) {
            return new JsonPrimitive(((NBTPrimitive) tag).getDouble());
        }
        if (tag instanceof NBTTagList) {
            JsonArray a = new JsonArray();
            NBTTagList list = (NBTTagList) tag;
            for (int i = 0; i < list.tagCount(); i++) {
                a.add(jsonOf(Snbt.unwrap(list.get(i))));
            }
            return a;
        }
        JsonObject o = new JsonObject();
        if (tag instanceof NBTTagCompound) {
            NBTTagCompound c = (NBTTagCompound) tag;
            for (String key : c.getKeySet()) {
                String k = "click_event".equals(key) ? "clickEvent" : "hover_event".equals(key) ? "hoverEvent" : key;
                o.add(k, jsonOf(c.getTag(key)));
            }
        }
        return o;
    }
}
