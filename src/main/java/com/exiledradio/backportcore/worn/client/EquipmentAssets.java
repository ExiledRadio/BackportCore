package com.exiledradio.backportcore.worn.client;

import java.io.IOException;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;

import javax.annotation.Nullable;

import com.exiledradio.backportcore.BackportCore;
import com.exiledradio.backportcore.client.modernpacks.PackItems;
import com.exiledradio.backportcore.datapack.component.Components;
import com.exiledradio.backportcore.horse.client.HorseLook;
import com.exiledradio.backportcore.smithing.ArmorTrims;
import com.exiledradio.backportcore.structure.ModernItems;
import com.exiledradio.backportcore.worn.Equippables;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;

import net.minecraft.client.renderer.entity.layers.LayerArmorBase;
import net.minecraft.entity.EntityLivingBase;
import net.minecraft.inventory.EntityEquipmentSlot;
import net.minecraft.item.Item;
import net.minecraft.item.ItemArmor;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.util.ResourceLocation;
import net.minecraftforge.fml.relauncher.Side;
import net.minecraftforge.fml.relauncher.SideOnly;

/**
 * Equipment assets: {@code assets/<ns>/equipment/<path>.json} (1.21.4), {@code models/equipment/} in 1.21.2 and 1.21.3.
 * Vanilla's own are known by name and drawn with 1.12.2's or the backport's armor texture.
 */
@SideOnly(Side.CLIENT)
final class EquipmentAssets {

    static final class Layer {
        final String ns;
        final String path;
        final boolean player;
        private final boolean dyeable;
        /** Drawn in this color when the item has none; 0: not at all. */
        private final int undyed;

        Layer(JsonObject o) {
            String t = o.get("texture").getAsString();
            int c = t.indexOf(':');
            ns = c < 0 ? "minecraft" : t.substring(0, c);
            path = t.substring(c + 1);
            player = o.has("use_player_texture") && o.get("use_player_texture").getAsBoolean();
            dyeable = o.has("dyeable");
            JsonObject d = dyeable ? o.getAsJsonObject("dyeable") : null;
            undyed = d != null && d.has("color_when_undyed") ? rgb(d.get("color_when_undyed")) | 0xFF000000 : 0;
        }

        /** @return what to draw it in, 0 for nothing at all; {@code dye}: the item's color, or 0 */
        int color(int dye) {
            return dyeable ? dye != 0 ? dye : undyed : -1;
        }
    }

    /** One of an asset's {@code trim_overrides}. */
    private static final class TrimOverride {
        @Nullable
        final String material;
        @Nullable
        final String pattern;
        @Nullable
        final ResourceLocation texture;
        @Nullable
        final ResourceLocation palette;

        TrimOverride(JsonObject o) {
            JsonObject when = o.getAsJsonObject("when");
            material = when.has("material") ? Components.full(when.get("material").getAsString()) : null;
            pattern = when.has("pattern") ? Components.full(when.get("pattern").getAsString()) : null;
            texture = o.has("texture") ? location(o.get("texture").getAsString()) : null;
            palette = o.has("palette") ? location(o.get("palette").getAsString()) : null;
        }

        private static ResourceLocation location(String id) {
            String full = Components.full(id);
            int c = full.indexOf(':');
            return new ResourceLocation(full.substring(0, c), full.substring(c + 1));
        }
    }

    /** Formats up to 1.21.11's knew no {@code humanoid_baby}, up to 26.2's no {@code trim_overrides}. */
    private static final int BEFORE_BABIES = 75;
    private static final int BEFORE_OVERRIDES = 88;

    private static final Map<String, List<TrimOverride>> OVERRIDES = new HashMap<>();
    private static final Map<String, Integer> FORMATS = new HashMap<>();
    private static final Map<String, Map<String, List<Layer>>> ASSETS = new HashMap<>();
    private static final Map<Item, String> ORDINARY = new IdentityHashMap<>();
    private static final Map<String, Map<String, List<Layer>>> VANILLA = new HashMap<>();
    private static int generation = -1;

    private EquipmentAssets() {
    }

    private static int rgb(JsonElement e) {
        if (e.isJsonArray()) {
            int c = 0;
            for (JsonElement v : e.getAsJsonArray()) {
                c = c << 8 | (int) (v.getAsFloat() * 255) & 255;
            }
            return c;
        }
        return e.getAsInt();
    }

    /** @return the color a stack is dyed ({@code dyed_color}), or 0 */
    static int dye(ItemStack stack) {
        JsonElement e = Components.value(stack, "minecraft:dyed_color");
        if (e != null && e.isJsonObject()) {
            e = e.getAsJsonObject().get("rgb");
        }
        return e == null ? 0 : rgb(e) | 0xFF000000;
    }

    /** @return the picked packs' asset's layers by type, or null when no pack has it */
    @Nullable
    static Map<String, List<Layer>> pack(String id) {
        if (generation != PackItems.generation()) {
            generation = PackItems.generation();
            ASSETS.clear();
            OVERRIDES.clear();
            FORMATS.clear();
        }
        if (!ASSETS.containsKey(id)) {
            Map<String, List<Layer>> out = null;
            try {
                JsonObject o = PackItems.equipment(id);
                if (o != null) {
                    out = new HashMap<>();
                    List<TrimOverride> overrides = new ArrayList<>();
                    if (o.has("trim_overrides")) {
                        for (JsonElement x : o.getAsJsonArray("trim_overrides")) {
                            overrides.add(new TrimOverride(x.getAsJsonObject()));
                        }
                    }
                    OVERRIDES.put(id, overrides);
                    FORMATS.put(id, PackItems.equipmentFormat(id));
                    for (Map.Entry<String, JsonElement> e : o.getAsJsonObject("layers").entrySet()) {
                        List<Layer> l = new ArrayList<>();
                        for (JsonElement x : e.getValue().getAsJsonArray()) {
                            l.add(new Layer(x.getAsJsonObject()));
                        }
                        out.put(Components.full(e.getKey()).substring("minecraft:".length()), l);
                    }
                }
            } catch (IOException | RuntimeException e) {
                BackportCore.LOGGER.warn("Equipment asset {} does not read ({})", id, e.toString());
                out = Collections.emptyMap();
            }
            ASSETS.put(id, out);
        }
        return ASSETS.get(id);
    }

    /** @return the layers of {@code type} of asset {@code id}, a pack's or vanilla's; empty for an asset nobody has */
    static List<Layer> layers(String id, String type) {
        Map<String, List<Layer>> a = pack(id);
        List<Layer> l = (a == null ? vanilla(id) : a).get(type);
        return l == null ? Collections.<Layer>emptyList() : l;
    }

    /**
     * @return whether a baby in this asset is drawn with {@code humanoid_baby}; else with the grown one's layers: its
     *         pack is older than babies' own, or (vanilla's asset) no pack has the picture
     */
    static boolean babies(String id) {
        Map<String, List<Layer>> a = pack(id);
        if (a != null) {
            return a.containsKey("humanoid_baby") || FORMATS.getOrDefault(id, 0) > BEFORE_BABIES;
        }
        return id.startsWith("minecraft:") && PackItems.picture("minecraft", "entity/equipment/humanoid_baby/" + id.substring(10)) != null;
    }

    /** @return the texture and palette (null: the texture as it is) of a worn stack's trim, after the asset's {@code trim_overrides} */
    static ResourceLocation[] trim(ArmorTrims.Trim trim, ItemStack stack) {
        NBTTagCompound own = Equippables.own(stack);
        String id = own != null ? Equippables.asset(own) : PackItems.hasEquipment() ? ordinary(stack) : null;
        if (id != null && pack(id) != null && FORMATS.getOrDefault(id, 0) > BEFORE_OVERRIDES) {
            for (TrimOverride o : OVERRIDES.get(id)) {
                if ((o.material == null || o.material.equals(Components.trimId(trim.material.id)))
                        && (o.pattern == null || o.pattern.equals(Components.trimId(trim.pattern.id)))) {
                    return new ResourceLocation[] {o.texture == null ? trim.pattern.assetId : o.texture, o.palette == null ? null : known(o.palette)};
                }
            }
            return new ResourceLocation[] {trim.pattern.assetId, trim.material.palette};
        }
        if (own != null) {
            // An asset of vanilla's darkens as the armor that wears it, any other does not.
            ItemStack like = id != null && id.startsWith("minecraft:") ? piece(id.substring(10), EntityEquipmentSlot.HEAD) : ItemStack.EMPTY;
            return new ResourceLocation[] {trim.pattern.assetId, like.isEmpty() ? trim.material.palette : trim.material.paletteFor(like)};
        }
        return new ResourceLocation[] {trim.pattern.assetId, trim.material.paletteFor(stack)};
    }

    /** {@code <ns>:trim/<path>} as {@code ArmorTrims} names palettes: without the folder, by the mod that has it. */
    private static ResourceLocation known(ResourceLocation palette) {
        if (!palette.getPath().startsWith("trim/")) {
            return new ResourceLocation(palette.getNamespace(), "palettes/" + palette.getPath());
        }
        String path = palette.getPath().substring(5);
        if (palette.getNamespace().equals("minecraft") && PackItems.picture("minecraft", "palettes/trim/" + path) == null) {
            for (ResourceLocation p : ArmorTrims.palettes()) {
                if (p.getPath().equals(path)) {
                    return p;
                }
            }
        }
        return new ResourceLocation(palette.getNamespace(), path);
    }

    /** Vanilla's layer textures and the start of the names of the armor that wears them. */
    private static final String[][] PIECES = {{"leather", "leather"}, {"leather_overlay", "leather"}, {"chainmail", "chainmail"}, {"iron", "iron"},
            {"gold", "golden"}, {"diamond", "diamond"}, {"netherite", "netherite"}, {"copper", "copper"}, {"turtle_scute", "turtle"}};

    private static Layer layer(String texture, @Nullable Integer undyed, boolean player) {
        JsonObject o = new JsonObject();
        o.addProperty("texture", texture);
        o.addProperty("use_player_texture", player);
        if (undyed != null) {
            JsonObject d = new JsonObject();
            d.addProperty("color_when_undyed", undyed);
            o.add("dyeable", d);
        }
        return new Layer(o);
    }

    private static Map<String, List<Layer>> vanilla(String id) {
        if (VANILLA.containsKey(id)) {
            return VANILLA.get(id);
        }
        String name = id.startsWith("minecraft:") ? id.substring(10) : "";
        Map<String, List<Layer>> out = new HashMap<>();
        for (String[] p : PIECES) {
            if (p[0].equals(name) && !name.endsWith("_overlay")) {
                List<Layer> l = new ArrayList<>();
                l.add(layer(name, name.equals("leather") ? -6265536 : null, false));
                if (name.equals("leather")) {
                    l.add(layer("leather_overlay", null, false));
                }
                out.put("humanoid", l);
                out.put("humanoid_baby", l);
                out.put("horse_body", l);
                if (!name.equals("turtle_scute")) {
                    out.put("humanoid_leggings", l);
                }
            }
        }
        if (name.equals("saddle")) {
            for (String on : new String[] {"pig", "horse", "donkey", "mule", "zombie_horse", "skeleton_horse"}) {
                out.put(on + "_saddle", Collections.singletonList(layer(name, null, false)));
            }
        }
        if (name.endsWith("_carpet")) {
            out.put("llama_body", Collections.singletonList(layer(name.substring(0, name.length() - 7), null, false)));
        }
        if (name.equals("armadillo_scute")) {
            List<Layer> l = new ArrayList<>();
            l.add(layer(name, null, false));
            JsonObject overlay = new JsonObject();
            overlay.addProperty("texture", name + "_overlay");
            overlay.add("dyeable", new JsonObject());
            l.add(new Layer(overlay));
            out.put("wolf_body", l);
        }
        if (name.equals("elytra")) {
            out.put("wings", Collections.singletonList(layer(name, null, true)));
        }
        VANILLA.put(id, out);
        return out;
    }

    /** @return the 1.12.2 or backport armor that wears vanilla's texture {@code name} in {@code slot}, or empty */
    private static ItemStack piece(String name, EntityEquipmentSlot slot) {
        String end = slot == EntityEquipmentSlot.HEAD ? "_helmet" : slot == EntityEquipmentSlot.CHEST ? "_chestplate"
                : slot == EntityEquipmentSlot.LEGS ? "_leggings" : "_boots";
        for (String[] p : PIECES) {
            if (p[0].equals(name)) {
                ItemStack s = ModernItems.stack("minecraft:" + p[1] + end);
                // Helmet, chestplate and boots share one texture.
                return !s.isEmpty() || slot == EntityEquipmentSlot.LEGS ? s : ModernItems.stack("minecraft:" + p[1] + "_helmet");
            }
        }
        return ItemStack.EMPTY;
    }

    /** @return the texture of an armor layer: the packs', else 1.12.2's or the backport's of vanilla's name */
    static ResourceLocation texture(LayerArmorBase<?> layer, EntityLivingBase entity, String type, Layer l, EntityEquipmentSlot slot) {
        ResourceLocation t = PackItems.picture(l.ns, "entity/equipment/" + type + "/" + l.path);
        if (t != null) {
            return t;
        }
        ItemStack like = l.ns.equals("minecraft") ? piece(l.path, slot) : ItemStack.EMPTY;
        if (like.getItem() instanceof ItemArmor) {
            return layer.getArmorResource(entity, like, slot, l.path.endsWith("_overlay") ? "overlay" : null);
        }
        return new ResourceLocation(l.ns, "textures/entity/equipment/" + type + "/" + l.path + ".png");
    }

    /** @return the texture of an animal's layer, or a baby's: the packs', else 1.12.2's or Core's of vanilla's name, null without one */
    @Nullable
    static ResourceLocation texture(String type, Layer l) {
        ResourceLocation t = PackItems.picture(l.ns, "entity/equipment/" + type + "/" + l.path);
        if (t == null && l.ns.equals("minecraft")) {
            if (type.equals("llama_body")) {
                t = new ResourceLocation("textures/entity/llama/decor/decor_" + (l.path.equals("light_gray") ? "silver" : l.path) + ".png");
            } else if (type.equals("pig_saddle") && l.path.equals("saddle")) {
                t = new ResourceLocation("textures/entity/pig/pig_saddle.png");
            } else if (type.equals("horse_body")) {
                return HorseLook.armor(l.path);
            } else if (type.equals("wolf_body") && l.path.startsWith("armadillo_scute")) {
                return null; // 1.12.2 has no such picture, and Core ships none
            }
        }
        return t != null ? t : new ResourceLocation(l.ns, "textures/entity/equipment/" + type + "/" + l.path + ".png");
    }

    static ResourceLocation wings(Layer l) {
        ResourceLocation t = PackItems.picture(l.ns, "entity/equipment/wings/" + l.path);
        return t != null ? t : l.ns.equals("minecraft") && l.path.equals("elytra") ? new ResourceLocation("textures/entity/elytra.png")
                : new ResourceLocation(l.ns, "textures/entity/equipment/wings/" + l.path + ".png");
    }

    /** @return the asset an ordinary armor item wears today, by its name; null when it is none of vanilla's */
    @Nullable
    static String ordinary(ItemStack stack) {
        Item item = stack.getItem();
        if (!ORDINARY.containsKey(item)) {
            String id = Components.modernId(stack);
            String out = null;
            for (String[] p : PIECES) {
                if (!p[0].endsWith("_overlay") && id.startsWith("minecraft:" + p[1] + "_")) {
                    out = "minecraft:" + p[0];
                    break;
                }
            }
            ORDINARY.put(item, out);
        }
        return ORDINARY.get(item);
    }
}
