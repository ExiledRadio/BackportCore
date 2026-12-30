package com.exiledradio.backportcore.datapack.component;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonPrimitive;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NBTTagCompound;

import javax.annotation.Nullable;

import java.util.UUID;

/** Reads the values components are written in, and takes their 1.12.2 tags off a stack again. */
final class ComponentValues {

    private ComponentValues() {
    }

    static JsonArray array(@Nullable JsonElement e) {
        if (e == null || e.isJsonNull()) {
            return new JsonArray();
        }
        if (e.isJsonArray()) {
            return e.getAsJsonArray();
        }
        JsonArray a = new JsonArray();
        a.add(e);
        return a;
    }

    /** true/false, or NBT's 1b/0b read back as numbers. */
    static boolean bool(JsonElement e) {
        JsonPrimitive p = e.getAsJsonPrimitive();
        return p.isBoolean() ? p.getAsBoolean() : p.isNumber() ? p.getAsInt() != 0 : Boolean.parseBoolean(p.getAsString());
    }

    static int[] ints(@Nullable JsonElement e) {
        JsonArray a = array(e);
        int[] out = new int[a.size()];
        for (int i = 0; i < out.length; i++) {
            out[i] = a.get(i).getAsInt();
        }
        return out;
    }

    /** A color: an int, or 1.21.5's {@code [r, g, b]} of floats 0-1 (or a hex string). */
    static int color(JsonElement e) {
        if (e.isJsonArray()) {
            JsonArray a = e.getAsJsonArray();
            int rgb = 0;
            for (int i = 0; i < 3 && i < a.size(); i++) {
                rgb = rgb << 8 | Math.round(Math.max(0F, Math.min(1F, a.get(i).getAsFloat())) * 255F);
            }
            return rgb;
        }
        String s = e.getAsString();
        if (s.startsWith("#")) {
            return Integer.parseInt(s.substring(1), 16);
        }
        return e.getAsInt();
    }

    static UUID uuid(JsonElement e) {
        if (e.isJsonArray() && e.getAsJsonArray().size() == 4) {
            JsonArray a = e.getAsJsonArray();
            long most = (long) a.get(0).getAsInt() << 32 | a.get(1).getAsInt() & 0xFFFFFFFFL;
            long least = (long) a.get(2).getAsInt() << 32 | a.get(3).getAsInt() & 0xFFFFFFFFL;
            return new UUID(most, least);
        }
        return UUID.fromString(e.getAsString());
    }

    static JsonArray uuidInts(UUID id) {
        JsonArray a = new JsonArray();
        a.add((int) (id.getMostSignificantBits() >> 32));
        a.add((int) id.getMostSignificantBits());
        a.add((int) (id.getLeastSignificantBits() >> 32));
        a.add((int) id.getLeastSignificantBits());
        return a;
    }

    static void removeKey(ItemStack s, String key) {
        NBTTagCompound tag = s.getTagCompound();
        if (tag != null) {
            tag.removeTag(key);
            if (tag.getKeySet().isEmpty()) {
                s.setTagCompound(null);
            }
        }
    }

    static void removeDisplay(ItemStack s, String key) {
        NBTTagCompound d = s.getSubCompound("display");
        if (d != null) {
            d.removeTag(key);
            tidy(s, "display");
        }
    }

    static void removeBlockEntity(ItemStack s, String key) {
        NBTTagCompound be = s.getSubCompound(StandardComponents.BLOCK_ENTITY_TAG);
        if (be != null) {
            be.removeTag(key);
            tidy(s, StandardComponents.BLOCK_ENTITY_TAG);
        }
    }

    static void tidy(ItemStack s, String sub) {
        NBTTagCompound c = s.getSubCompound(sub);
        if (c != null && c.getKeySet().isEmpty()) {
            removeKey(s, sub);
        }
    }
}
