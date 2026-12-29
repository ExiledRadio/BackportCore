package com.exiledradio.backportcore.smithing.client;

import com.exiledradio.backportcore.BackportCore;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;

import net.minecraft.client.Minecraft;
import net.minecraft.client.resources.IResource;
import net.minecraft.util.ResourceLocation;
import net.minecraftforge.fml.relauncher.Side;
import net.minecraftforge.fml.relauncher.SideOnly;

import javax.annotation.Nullable;
import java.io.IOException;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.Collection;
import java.util.HashMap;
import java.util.LinkedHashSet;
import java.util.Map;

/**
 * Trim overlays fitted to other mods' armor icons ({@code assets/backportcore/armor_trim_icons.json}, read from Core
 * and every resource pack; a later pack's entry replaces an earlier one): an item id to an overlay in
 * {@code textures/trims/items/fitted/} (the same grey levels as 1.20's {@code trims/items/<slot>_trim}, which the trim's
 * palette colors), {@code "none"}: no overlay on that icon, {@code "untrimmable"}: no trim at all, or {@code "auto"}:
 * checked, and the automatic fit is right. Made for the armor of RLCraft and RLCraft Dregora, each checked by eye; the
 * listed items are what {@code ArmorTrims.ModdedArmor.CHECKED} shows trims on. With {@code ALL}, an item not listed
 * falls back to the automatic fit.
 */
@SideOnly(Side.CLIENT)
public final class TrimIcons {

    static final ResourceLocation FILE = new ResourceLocation("backportcore", "armor_trim_icons.json");
    /** The value for an icon that takes no overlay. */
    static final String NONE = "none";
    /** The value for an item that takes no trim at all; its icon takes none either. */
    static final String UNTRIMMABLE = "untrimmable";
    /** The value for an item checked by eye whose automatic fit is right. */
    static final String AUTO = "auto";

    private static Map<ResourceLocation, String> byItem = new HashMap<ResourceLocation, String>();

    private TrimIcons() {
    }

    /** Reads the file again, at each texture stitch (a resource reload). */
    static void load() {
        Map<ResourceLocation, String> out = new HashMap<ResourceLocation, String>();
        try {
            for (IResource res : Minecraft.getMinecraft().getResourceManager().getAllResources(FILE)) {
                try (InputStreamReader in = new InputStreamReader(res.getInputStream(), StandardCharsets.UTF_8)) {
                    JsonObject root = new JsonParser().parse(in).getAsJsonObject();
                    for (Map.Entry<String, JsonElement> e : root.entrySet()) {
                        if (!e.getKey().startsWith("_")) {
                            out.put(new ResourceLocation(e.getKey()), e.getValue().getAsString());
                        }
                    }
                } catch (Exception e) {
                    BackportCore.LOGGER.warn("Armor trims: cannot read {} from {}", FILE, res.getResourcePackName(), e);
                }
            }
        } catch (IOException e) {
            // None anywhere.
        }
        byItem = out;
    }

    /** @return the item's fitted overlay name, {@link #NONE}, or null when it has no entry */
    @Nullable
    public static String get(@Nullable ResourceLocation item) {
        String v = item == null ? null : byItem.get(item);
        return UNTRIMMABLE.equals(v) ? NONE : AUTO.equals(v) ? null : v;
    }

    /** @return true when the item was checked by eye: listed with any value */
    public static boolean checked(@Nullable ResourceLocation item) {
        return item != null && byItem.containsKey(item);
    }

    /** Every fitted overlay named, once. */
    static Collection<String> overlays() {
        LinkedHashSet<String> out = new LinkedHashSet<String>();
        for (String v : byItem.values()) {
            if (!NONE.equals(v) && !UNTRIMMABLE.equals(v) && !AUTO.equals(v)) {
                out.add(v);
            }
        }
        return out;
    }

    /** The overlay's file, {@code backportcore:textures/trims/items/fitted/<name>.png}. */
    static ResourceLocation source(String name) {
        return new ResourceLocation(BackportCore.MOD_ID, "textures/trims/items/fitted/" + name + ".png");
    }

    /** The item atlas sprite for a fitted overlay in one palette. */
    static ResourceLocation sprite(String name, ResourceLocation palette) {
        return new ResourceLocation(BackportCore.MOD_ID, "trims/items/fitted/" + name + "_" + palette.getNamespace() + "_" + palette.getPath());
    }
}
