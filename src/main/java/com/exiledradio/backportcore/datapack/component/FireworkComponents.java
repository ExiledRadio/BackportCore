package com.exiledradio.backportcore.datapack.component;

import com.exiledradio.backportcore.datapack.component.Components.Component;
import com.exiledradio.backportcore.datapack.component.Components.Context;
import com.exiledradio.backportcore.loot.ModernLoot;
import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.nbt.NBTTagList;
import net.minecraftforge.common.util.Constants;

import javax.annotation.Nullable;

/** {@code fireworks} and {@code firework_explosion}. */
final class FireworkComponents {

    private FireworkComponents() {
    }

    /** A firework star. */
    static final class Explosion implements Component {

        @Override
        public ItemStack write(ItemStack s, JsonElement v, Context ctx) {
            Components.tag(s).setTag("Explosion", explosion(v.getAsJsonObject()));
            return s;
        }

        @Override
        public void remove(ItemStack s) {
            ComponentValues.removeKey(s, "Explosion");
        }

        @Nullable
        @Override
        public JsonElement read(ItemStack s) {
            NBTTagCompound e = s.getSubCompound("Explosion");
            return e == null ? null : explosion(e);
        }
    }

    /** A rocket: how long it flies, and its explosions. */
    static final class Fireworks implements Component {

        @Override
        public ItemStack write(ItemStack s, JsonElement v, Context ctx) {
            JsonObject o = v.getAsJsonObject();
            NBTTagCompound f = new NBTTagCompound();
            f.setByte("Flight", (byte) (o.has("flight_duration") ? o.get("flight_duration").getAsInt() : 0));
            NBTTagList list = new NBTTagList();
            for (JsonElement e : ComponentValues.array(o.get("explosions"))) {
                list.appendTag(explosion(e.getAsJsonObject()));
            }
            if (list.tagCount() > 0) {
                f.setTag("Explosions", list);
            }
            Components.tag(s).setTag("Fireworks", f);
            return s;
        }

        @Override
        public void remove(ItemStack s) {
            ComponentValues.removeKey(s, "Fireworks");
        }

        @Nullable
        @Override
        public JsonElement read(ItemStack s) {
            NBTTagCompound f = s.getSubCompound("Fireworks");
            if (f == null) {
                return null;
            }
            JsonObject o = new JsonObject();
            o.addProperty("flight_duration", (int) f.getByte("Flight"));
            JsonArray a = new JsonArray();
            NBTTagList l = f.getTagList("Explosions", Constants.NBT.TAG_COMPOUND);
            for (int i = 0; i < l.tagCount(); i++) {
                a.add(explosion(l.getCompoundTagAt(i)));
            }
            o.add("explosions", a);
            return o;
        }
    }

    static NBTTagCompound explosion(JsonObject e) {
        NBTTagCompound n = new NBTTagCompound();
        n.setByte("Type", (byte) shape(ModernLoot.string(e, "shape", "small_ball")));
        n.setIntArray("Colors", ComponentValues.ints(e.get("colors")));
        n.setIntArray("FadeColors", ComponentValues.ints(e.get("fade_colors")));
        n.setBoolean("Trail", e.has("has_trail") && ComponentValues.bool(e.get("has_trail")));
        n.setBoolean("Flicker", e.has("has_twinkle") && ComponentValues.bool(e.get("has_twinkle")));
        return n;
    }

    static JsonObject explosion(NBTTagCompound n) {
        JsonObject o = new JsonObject();
        o.addProperty("shape", new String[] {"small_ball", "large_ball", "star", "creeper", "burst"}[Math.max(0, Math.min(4, n.getByte("Type")))]);
        JsonArray colors = new JsonArray();
        for (int c : n.getIntArray("Colors")) {
            colors.add(c);
        }
        o.add("colors", colors);
        JsonArray fade = new JsonArray();
        for (int c : n.getIntArray("FadeColors")) {
            fade.add(c);
        }
        o.add("fade_colors", fade);
        o.addProperty("has_trail", n.getBoolean("Trail"));
        o.addProperty("has_twinkle", n.getBoolean("Flicker"));
        return o;
    }

    private static int shape(String s) {
        switch (ModernLoot.name(s)) {
            case "large_ball":
                return 1;
            case "star":
                return 2;
            case "creeper":
                return 3;
            case "burst":
                return 4;
            default:
                return 0;
        }
    }
}
