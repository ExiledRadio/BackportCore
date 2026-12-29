package com.exiledradio.backportcore.datapack.component;

import com.exiledradio.backportcore.datapack.component.Components.Component;
import com.exiledradio.backportcore.datapack.component.Components.Context;
import com.exiledradio.backportcore.loot.ModernLoot;
import com.exiledradio.backportcore.smithing.ArmorTrims;
import com.exiledradio.backportcore.util.ResourceIds;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonPrimitive;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.util.ResourceLocation;

import javax.annotation.Nullable;

import java.util.Arrays;
import java.util.Collection;
import java.util.HashSet;
import java.util.Set;

/** Armor trims: {@code trim} and {@code provides_trim_material}, kept as {@link ArmorTrims} reads them. */
final class TrimComponents {

    private static final Set<String> VANILLA_TRIMS = new HashSet<String>(Arrays.asList(
            "sentry", "dune", "coast", "wild", "ward", "eye", "vex", "tide", "snout", "rib", "spire", "wayfinder", "shaper",
            "silence", "raiser", "host", "flow", "bolt", "quartz", "iron", "netherite", "redstone", "copper", "gold",
            "emerald", "diamond", "lapis", "amethyst", "resin"));

    private TrimComponents() {
    }

    /** The pattern and the material on a piece of armor. */
    static final class Trim implements Component {

        @Override
        public ItemStack write(ItemStack s, JsonElement v, Context ctx) {
            JsonObject o = v.getAsJsonObject();
            ArmorTrims.Pattern pattern = trimPart(ArmorTrims.patterns(), ModernLoot.string(o, "pattern", ""));
            ArmorTrims.Material material = trimPart(ArmorTrims.materials(), ModernLoot.string(o, "material", ""));
            if (pattern == null || material == null) {
                Components.report("trim " + o + " (no such pattern or material here)");
                return s;
            }
            NBTTagCompound trim = new NBTTagCompound();
            trim.setString(ArmorTrims.PATTERN, pattern.id.toString());
            trim.setString(ArmorTrims.MATERIAL, material.id.toString());
            Components.tag(s).setTag(ArmorTrims.TAG, trim);
            TooltipComponents.hide(s, TooltipComponents.HIDE_UPGRADES, v);
            return s;
        }

        @Override
        public void remove(ItemStack s) {
            ComponentValues.removeKey(s, ArmorTrims.TAG);
        }

        @Nullable
        @Override
        public JsonElement read(ItemStack s) {
            NBTTagCompound t = s.getSubCompound(ArmorTrims.TAG);
            if (t == null) {
                return null;
            }
            JsonObject o = new JsonObject();
            o.addProperty("pattern", vanillaTrim(t.getString(ArmorTrims.PATTERN)));
            o.addProperty("material", vanillaTrim(t.getString(ArmorTrims.MATERIAL)));
            return o;
        }
    }

    /** The material an ingredient gives a trim. */
    static final class ProvidesTrimMaterial implements Component {

        @Override
        public ItemStack write(ItemStack s, JsonElement v, Context ctx) {
            // A material id ("colorsplash:blaze"), kept as given so a material a pack adds later still reads;
            // an inline material (1.21.5's direct form) is kept but trims nothing (ArmorTrims reads ids only).
            Components.bag(s, ArmorTrims.PROVIDES_MATERIAL,
                    v.isJsonPrimitive() ? new JsonPrimitive(Components.full(v.getAsString())) : v);
            return s;
        }

        @Override
        public void remove(ItemStack s) {
            Components.unbag(s, ArmorTrims.PROVIDES_MATERIAL);
        }

        @Nullable
        @Override
        public JsonElement read(ItemStack s) {
            NBTTagCompound bag = Components.bagOf(s);
            return bag != null && bag.hasKey(ArmorTrims.PROVIDES_MATERIAL)
                    ? Nbt.toJson(bag.getTag(ArmorTrims.PROVIDES_MATERIAL)) : null;
        }
    }

    @Nullable
    static <T> T trimPart(Collection<T> parts, String vanillaId) {
        String full = Components.full(vanillaId);
        String path = full.substring(full.indexOf(':') + 1);
        T byPath = null;
        for (T part : parts) {
            ResourceLocation id = part instanceof ArmorTrims.Pattern ? ((ArmorTrims.Pattern) part).id : ((ArmorTrims.Material) part).id;
            if (id.toString().equals(full)) {
                return part;
            }
            if (path.equals(id.getPath()) && byPath == null) {
                byPath = part;
            }
        }
        return byPath;
    }

    /** @return today's id of a registered pattern or material: a family copy of a vanilla one under {@code minecraft:} */
    static String vanillaTrim(String registered) {
        ResourceLocation rl = ResourceIds.of(registered);
        return VANILLA_TRIMS.contains(rl.getPath()) ? "minecraft:" + rl.getPath() : rl.toString();
    }
}
