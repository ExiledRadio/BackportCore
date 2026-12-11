package com.exiledradio.backportcore.datapack.registry;

import com.exiledradio.backportcore.BackportCore;
import com.exiledradio.backportcore.datapack.PackFormat;

import com.google.gson.JsonObject;

import net.minecraft.tileentity.BannerPattern;
import net.minecraft.util.ResourceLocation;
import net.minecraftforge.common.util.EnumHelper;
import net.minecraftforge.fml.common.ObfuscationReflectionHelper;

import javax.annotation.Nullable;
import java.util.Locale;
import java.util.Map;

/**
 * Banner patterns ({@code banner_pattern/}, 1.20.5+) over 1.12.2's {@link BannerPattern} enum. Every constant the
 * game has (1.12.2's, and those Village &amp; Pillage and Tricky Trials add) is the pattern of id
 * {@code minecraft:<its file name>}, which is today's id for each of them.
 *
 * <p>A data pack's new pattern becomes a new constant ({@link EnumHelper}); a banner saves it by its id as hash, so
 * it is the same pattern on every start with the same pack. Its picture is {@code minecraft:textures/entity/banner/
 * <asset path>.png} (and {@code shield/}), which a resource pack gives: 1.12.2 draws patterns from the minecraft
 * namespace only. A file over an existing pattern changes its picture. Loot's {@code set_banner_pattern} and
 * commands name patterns by id; the loom offers a pack's pattern when Village &amp; Pillage's loom reads the
 * {@code #pattern_item/...} tags. Read at load complete from global packs.
 *
 * @since 1.9.0
 */
public final class BannerPatterns {

    public static final DataRegistry<JsonObject> REGISTRY = new DataRegistry<JsonObject>("banner_pattern", false,
            BannerPatterns::read, "banner_pattern");

    private static final String FILE_FIELD = "field_191014_N";

    static {
        DataRegistries.afterLoad(BannerPatterns::apply);
    }

    private BannerPatterns() {
    }

    static void init() {
    }

    private static JsonObject read(ResourceLocation id, JsonObject json, @Nullable PackFormat format,
                                   @Nullable JsonObject existing, DataRegistry.Notes notes) {
        if (format == null) {
            return null;
        }
        if (!json.has("asset_id")) {
            notes.skip("no asset_id");
            return null;
        }
        if (!"minecraft".equals(new ResourceLocation(json.get("asset_id").getAsString()).getNamespace())) {
            notes.note("1.12.2 draws banner patterns from minecraft:textures/entity/banner/ only: the picture is looked "
                    + "for under the minecraft namespace");
        }
        return json;
    }

    /** Adds or changes every pack pattern. Idempotent: a second run finds the constants it added. */
    private static synchronized void apply() {
        for (Map.Entry<String, JsonObject> e : REGISTRY.entries().entrySet()) {
            String id = e.getKey();
            String file = new ResourceLocation(e.getValue().get("asset_id").getAsString()).getPath();
            BannerPattern own = legacy(id);
            if (own != null) {
                if (!file.equals(fileName(own))) {
                    ObfuscationReflectionHelper.setPrivateValue(BannerPattern.class, own, file, FILE_FIELD);
                }
                continue;
            }
            String constant = "BACKPORTCORE_" + id.replaceAll("[^A-Za-z0-9]", "_").toUpperCase(Locale.ROOT);
            try {
                EnumHelper.addEnum(BannerPattern.class, constant, new Class<?>[] {String.class, String.class}, file, id);
            } catch (RuntimeException ex) {
                BackportCore.LOGGER.error("Data packs: banner pattern {} could not be added.", id, ex);
            }
        }
    }

    /**
     * @param id {@code minecraft:globe}, or a pack's {@code mypack:sun}
     * @return the 1.12.2 constant that is this pattern, or null
     */
    @Nullable
    public static BannerPattern legacy(String id) {
        String key = DataRegistry.normalize(id);
        ResourceLocation rl = com.exiledradio.backportcore.util.ResourceIds.of(key);
        for (BannerPattern p : BannerPattern.values()) {
            if (key.equals(p.getHashname())) {
                return p; // a pack's pattern: its id is its hash
            }
        }
        if (!"minecraft".equals(rl.getNamespace())) {
            return null;
        }
        for (BannerPattern p : BannerPattern.values()) {
            if (rl.getPath().equals(fileName(p))) {
                return p;
            }
        }
        return null;
    }

    /** @return today's id of a 1.12.2 constant: a pack's id, or {@code minecraft:<file name>} */
    public static String id(BannerPattern pattern) {
        String hash = pattern.getHashname();
        if (hash.indexOf(':') > 0 && REGISTRY.contains(hash)) {
            return hash;
        }
        return "minecraft:" + fileName(pattern);
    }

    /** {@code getFileName} is client-only; the field is not. */
    public static String fileName(BannerPattern pattern) {
        return ObfuscationReflectionHelper.getPrivateValue(BannerPattern.class, pattern, FILE_FIELD);
    }

    /** @return the patterns {@code #minecraft:pattern_item/<name>} lists (what a banner pattern item gives at a loom) */
    public static java.util.List<BannerPattern> tag(String tag) {
        java.util.List<BannerPattern> out = new java.util.ArrayList<BannerPattern>();
        for (String id : RegistryTags.members("banner_pattern", tag, false)) {
            BannerPattern p = legacy(id);
            if (p != null) {
                out.add(p);
            }
        }
        return out;
    }
}
