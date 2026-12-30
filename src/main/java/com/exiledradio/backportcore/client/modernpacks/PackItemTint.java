package com.exiledradio.backportcore.client.modernpacks;

import com.exiledradio.backportcore.datapack.component.Components;
import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParseException;

import net.minecraft.client.Minecraft;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.potion.PotionUtils;
import net.minecraft.scoreboard.Team;
import net.minecraft.util.text.TextFormatting;
import net.minecraft.world.ColorizerGrass;
import net.minecraftforge.fml.relauncher.Side;
import net.minecraftforge.fml.relauncher.SideOnly;

/** A tint source of an item model definition: one color for the faces of one {@code tintindex}. */
@SideOnly(Side.CLIENT)
abstract class PackItemTint {

    abstract int color(PackItemNode.Context c);

    static PackItemTint read(JsonObject o) {
        final String type = PackItemNode.strip(o.get("type").getAsString());
        final int or = o.has("default") ? color(o.get("default")) : -1;
        switch (type) {
            case "constant": {
                final int value = color(o.get("value"));
                return new PackItemTint() {
                    @Override
                    int color(PackItemNode.Context c) {
                        return value;
                    }
                };
            }
            case "grass": {
                final float temperature = o.get("temperature").getAsFloat();
                final float downfall = o.get("downfall").getAsFloat();
                return new PackItemTint() {
                    @Override
                    int color(PackItemNode.Context c) {
                        return 0xFF000000 | ColorizerGrass.getGrassColor(temperature, downfall);
                    }
                };
            }
            case "custom_model_data": {
                final int index = o.has("index") ? o.get("index").getAsInt() : 0;
                return new PackItemTint() {
                    @Override
                    int color(PackItemNode.Context c) {
                        JsonArray a = PackItemProperty.customModelData(c.stack, "colors");
                        return a != null && index < a.size() ? PackItemTint.color(a.get(index)) : or;
                    }
                };
            }
            case "dye":
            case "firework":
            case "potion":
            case "map_color":
            case "team":
                return new PackItemTint() {
                    @Override
                    int color(PackItemNode.Context c) {
                        return find(type, c, or);
                    }
                };
            default:
                throw new JsonParseException("unknown tint source " + type);
        }
    }

    private static int find(String type, PackItemNode.Context c, int or) {
        switch (type) {
            case "dye": {
                JsonElement e = Components.value(c.stack, "minecraft:dyed_color");
                if (e == null) {
                    return or;
                }
                return color(e.isJsonObject() ? e.getAsJsonObject().get("rgb") : e);
            }
            case "map_color": {
                NBTTagCompound d = c.stack.getSubCompound("display");
                return d != null && d.hasKey("MapColor", 99) ? 0xFF000000 | d.getInteger("MapColor") : or;
            }
            case "potion": {
                boolean has = c.stack.hasTagCompound() && (c.stack.getTagCompound().hasKey("Potion")
                        || c.stack.getTagCompound().hasKey("CustomPotionEffects") || c.stack.getTagCompound().hasKey("CustomPotionColor"));
                return has ? 0xFF000000 | PotionUtils.getColor(c.stack) : or;
            }
            case "firework": {
                JsonObject star = PackItemNode.object(c.stack, "minecraft:firework_explosion");
                JsonArray colors = star != null && star.has("colors") ? star.getAsJsonArray("colors") : null;
                if (colors == null || colors.size() == 0) {
                    return or;
                }
                int r = 0;
                int g = 0;
                int b = 0;
                for (JsonElement e : colors) {
                    int v = color(e);
                    r += v >> 16 & 255;
                    g += v >> 8 & 255;
                    b += v & 255;
                }
                int n = colors.size();
                return 0xFF000000 | r / n << 16 | g / n << 8 | b / n;
            }
            default: {
                Team team = c.holder == null ? null : c.holder.getTeam();
                TextFormatting f = team == null ? null : team.getColor();
                if (f == null || !f.isColor()) {
                    return or;
                }
                return 0xFF000000 | Minecraft.getMinecraft().fontRenderer.getColorCode("0123456789abcdef".charAt(f.getColorIndex()));
            }
        }
    }

    /** A color: a number, or red, green and blue from 0 to 1; opaque. */
    static int color(JsonElement e) {
        if (e.isJsonArray()) {
            JsonArray a = e.getAsJsonArray();
            int v = 0;
            for (int i = 0; i < 3; i++) {
                v = v << 8 | Math.max(0, Math.min(255, (int) Math.floor(a.get(i).getAsFloat() * 255)));
            }
            return 0xFF000000 | v;
        }
        if (e.getAsJsonPrimitive().isString()) {
            return 0xFF000000 | (int) Long.parseLong(e.getAsString().replace("#", ""), 16);
        }
        return 0xFF000000 | (int) e.getAsLong();
    }
}
