package com.exiledradio.backportcore.client.modernpacks;

import java.lang.reflect.Type;
import java.util.ArrayList;
import java.util.List;

import javax.annotation.Nullable;

import com.google.gson.JsonArray;
import com.google.gson.JsonDeserializationContext;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParseException;

import net.minecraft.client.resources.data.PackMetadataSection;
import net.minecraft.client.resources.data.PackMetadataSectionSerializer;
import net.minecraft.util.text.ITextComponent;
import net.minecraft.util.text.TextComponentString;
import net.minecraftforge.fml.relauncher.Side;
import net.minecraftforge.fml.relauncher.SideOnly;

/**
 * Reading a {@code pack.mcmeta} written for a later version: {@code pack_format}, 1.20.2's {@code supported_formats}
 * and {@code overlays}, and 1.21.9's {@code min_format} and {@code max_format} (which may stand in for
 * {@code pack_format}).
 */
@SideOnly(Side.CLIENT)
final class PackMeta {

    /** 1.12.2's own pack format. */
    static final int OURS = 3;

    private PackMeta() {
    }

    /** @return the format a pack says it was made for: {@code pack_format}, else the lowest it supports; -1 if none */
    static int format(JsonObject pack) {
        JsonElement f = pack.get("pack_format");
        if (f != null && f.isJsonPrimitive() && f.getAsJsonPrimitive().isNumber()) {
            return f.getAsInt();
        }
        int[] range = range(pack);
        return range == null ? -1 : range[0];
    }

    /** @return the newest format a pack supports, or -1 */
    static int newest(JsonObject pack) {
        int newest = -1;
        JsonElement f = pack.get("pack_format");
        if (f != null && f.isJsonPrimitive() && f.getAsJsonPrimitive().isNumber()) {
            newest = f.getAsInt();
        }
        int[] range = range(pack);
        return range == null ? newest : Math.max(newest, range[1]);
    }

    /** @return [min, max] from {@code min_format}/{@code max_format} or {@code supported_formats}, or null */
    @Nullable
    static int[] range(JsonObject o) {
        if (o.has("min_format") || o.has("max_format")) {
            int min = major(o.get("min_format"));
            int max = major(o.get("max_format"));
            if (min < 0) {
                min = max;
            }
            if (max < 0) {
                max = min;
            }
            return new int[] {min, max};
        }
        JsonElement s = o.has("supported_formats") ? o.get("supported_formats") : o.get("formats");
        return formats(s);
    }

    /** {@code 46}, {@code [46, 75]} or {@code {"min_inclusive": 46, "max_inclusive": 75}}. */
    @Nullable
    private static int[] formats(@Nullable JsonElement s) {
        try {
            if (s == null) {
                return null;
            }
            if (s.isJsonPrimitive()) {
                return new int[] {s.getAsInt(), s.getAsInt()};
            }
            if (s.isJsonArray()) {
                JsonArray a = s.getAsJsonArray();
                if (a.size() == 0) {
                    return null;
                }
                return new int[] {a.get(0).getAsInt(), a.get(a.size() - 1).getAsInt()};
            }
            if (s.isJsonObject()) {
                JsonObject r = s.getAsJsonObject();
                return new int[] {r.get("min_inclusive").getAsInt(), r.get("max_inclusive").getAsInt()};
            }
        } catch (RuntimeException e) {
            // unreadable: no range
        }
        return null;
    }

    /** 1.21.9's {@code 69} or {@code [69, 0]}: the major version. */
    private static int major(@Nullable JsonElement e) {
        try {
            if (e == null) {
                return -1;
            }
            if (e.isJsonArray()) {
                return e.getAsJsonArray().size() == 0 ? -1 : e.getAsJsonArray().get(0).getAsInt();
            }
            return (int) e.getAsDouble();
        } catch (RuntimeException ex) {
            return -1;
        }
    }

    /**
     * @return the overlay directories that apply to a pack read as format {@code format}, in the order they apply
     *         (a later one wins)
     */
    static List<String> overlays(JsonObject root, int format) {
        List<String> out = new ArrayList<>();
        try {
            JsonElement ov = root.get("overlays");
            if (ov == null || !ov.isJsonObject() || !ov.getAsJsonObject().has("entries")) {
                return out;
            }
            for (JsonElement e : ov.getAsJsonObject().getAsJsonArray("entries")) {
                if (!e.isJsonObject()) {
                    continue;
                }
                JsonObject entry = e.getAsJsonObject();
                int[] range = range(entry);
                JsonElement dir = entry.get("directory");
                if (range != null && dir != null && range[0] <= format && format <= range[1]) {
                    out.add(dir.getAsString());
                }
            }
        } catch (RuntimeException e) {
            // a broken overlays section applies none
        }
        return out;
    }

    /**
     * 1.12.2's {@code pack} section reader, made lenient: a pack with no {@code pack_format} (1.21.9's
     * {@code min_format}) still lists, and while modern packs are read through {@link ModernPack}, a pack made for a
     * later version reports 1.12.2's format, so the list neither marks it red nor asks before using it.
     */
    static final class Serializer extends PackMetadataSectionSerializer {

        @Override
        public PackMetadataSection deserialize(JsonElement json, Type type, JsonDeserializationContext context) throws JsonParseException {
            JsonObject o = json.getAsJsonObject();
            ITextComponent description = null;
            try {
                description = context.deserialize(o.get("description"), ITextComponent.class);
            } catch (RuntimeException e) {
                // a component 1.12.2 can't read: its text, if it has any
            }
            if (description == null) {
                JsonElement d = o.get("description");
                description = new TextComponentString(d != null && d.isJsonPrimitive() ? d.getAsString() : "");
            }
            int format = format(o);
            if (format < 0) {
                throw new JsonParseException("pack.mcmeta has no pack_format or min_format");
            }
            if (format > OURS && ModernPacks.enabled()) {
                format = OURS;
            }
            return new PackMetadataSection(description, format);
        }
    }
}
