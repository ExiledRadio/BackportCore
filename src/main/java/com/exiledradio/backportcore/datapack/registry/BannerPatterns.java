package com.exiledradio.backportcore.datapack.registry;

import com.exiledradio.backportcore.BackportCore;
import com.exiledradio.backportcore.datapack.PackFormat;

import com.exiledradio.backportcore.datapack.client.WorldPackSyncClient;
import com.exiledradio.backportcore.util.ResourceIds;
import com.google.gson.JsonObject;

import net.minecraft.tileentity.BannerPattern;
import net.minecraft.util.ResourceLocation;
import net.minecraftforge.common.util.EnumHelper;
import net.minecraftforge.fml.common.FMLCommonHandler;
import net.minecraftforge.fml.common.ObfuscationReflectionHelper;

import javax.annotation.Nullable;
import java.util.ArrayList;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * Banner patterns ({@code banner_pattern/}, 1.20.5+) over 1.12.2's {@link BannerPattern} enum. Every constant the
 * game has (1.12.2's, and those Village &amp; Pillage and Tricky Trials add) is the pattern of id
 * {@code minecraft:<its file name>}, which is today's id for each of them.
 *
 * <p>A data pack's new pattern becomes a new constant ({@link EnumHelper}); a banner saves it by its id as hash, so
 * it is the same pattern on every start with the same pack. Its picture is {@code <ns>:textures/entity/banner/
 * <asset path>.png} (and {@code shield/}), which a resource pack gives ({@code PackBannerPatterns} serves it under
 * the name 1.12.2 asks for, {@link #file}). A file over an existing pattern changes its picture. Loot's
 * {@code set_banner_pattern} and commands name patterns by id; Village &amp; Pillage's loom offers a pack's pattern as
 * the {@code #no_item_required} and {@code #pattern_item/...} tags say. Read at load complete from global packs, and
 * as a world opens from its own.
 *
 * @since 1.9.0
 */
public final class BannerPatterns {

    public static final DataRegistry<JsonObject> REGISTRY = new DataRegistry<JsonObject>("banner_pattern", false,
            BannerPatterns::read, "banner_pattern");

    private static final String FILE_FIELD = "field_191014_N";
    /** What the constants made for packs' patterns start with. */
    private static final String CONSTANT = "BACKPORTCORE_";

    /** The picture each changed pattern had before packs (not an EnumMap: packs add constants). */
    private static final Map<BannerPattern, String> FILES = new IdentityHashMap<BannerPattern, String>();
    private static int appliedAt = -1;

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
        return json;
    }

    /** Adds or changes every pack pattern. Idempotent: a second run finds the constants it added. */
    private static synchronized void apply() {
        if (appliedAt == REGISTRY.generation()) {
            return;
        }
        appliedAt = REGISTRY.generation();
        boolean changed = false;
        // A world's pack that changed a picture is gone or changed: 1.12.2's and the owners' own first.
        for (Map.Entry<BannerPattern, String> f : FILES.entrySet()) {
            if (!f.getValue().equals(fileName(f.getKey()))) {
                ObfuscationReflectionHelper.setPrivateValue(BannerPattern.class, f.getKey(), f.getValue(), FILE_FIELD);
                changed = true;
            }
        }
        for (Map.Entry<String, JsonObject> e : REGISTRY.entries().entrySet()) {
            String id = e.getKey();
            String file = file(new ResourceLocation(e.getValue().get("asset_id").getAsString()));
            BannerPattern own = legacy(id);
            if (own != null) {
                if (!file.equals(fileName(own))) {
                    if (!FILES.containsKey(own)) {
                        FILES.put(own, fileName(own));
                    }
                    changed = true;
                    ObfuscationReflectionHelper.setPrivateValue(BannerPattern.class, own, file, FILE_FIELD);
                }
                continue;
            }
            String constant = CONSTANT + id.replaceAll("[^A-Za-z0-9]", "_").toUpperCase(Locale.ROOT);
            try {
                EnumHelper.addEnum(BannerPattern.class, constant, new Class<?>[] {String.class, String.class}, file, id);
            } catch (RuntimeException ex) {
                BackportCore.LOGGER.error("Data packs: banner pattern {} could not be added.", id, ex);
            }
        }
        if (changed && FMLCommonHandler.instance().getSide().isClient()) {
            WorldPackSyncClient.bannerPicturesChanged();
        }
    }

    /**
     * A pattern stays in 1.12.2's list once added (Java cannot take an enum constant back), so one whose world closed
     * still has its constant; only {@link #REGISTRY} says whether it is in this game now.
     *
     * @param id {@code minecraft:globe}, or a pack's {@code mypack:sun}
     * @return the 1.12.2 constant that is this pattern, or null
     */
    @Nullable
    public static BannerPattern legacy(String id) {
        String key = DataRegistry.normalize(id);
        ResourceLocation rl = ResourceIds.of(key);
        for (BannerPattern p : BannerPattern.values()) {
            if (key.equals(p.getHashname())) {
                return p; // a pack's pattern: its id is its hash
            }
        }
        if (!"minecraft".equals(rl.getNamespace())) {
            return null;
        }
        for (BannerPattern p : BannerPattern.values()) {
            if (rl.getPath().equals(ownFile(p))) {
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
        return "minecraft:" + ownFile(pattern);
    }

    /** @return the pattern's file before a pack changed its picture: the path of its id */
    private static synchronized String ownFile(BannerPattern pattern) {
        String own = FILES.get(pattern);
        return own != null ? own : fileName(pattern);
    }

    /**
     * @param id today's id ({@code minecraft:stripe_bottom}, a pack's {@code mypack:sun}) or 1.12.2's short name
     * @return the name 1.12.2 saves this pattern by ({@code bs}, {@code mypack:sun}), or null when this game has none. Since 1.9.5.
     */
    @Nullable
    public static String hash(String id) {
        BannerPattern p = legacy(id);
        if (p != null) {
            boolean packs = p.name().startsWith(CONSTANT);
            return packs && !REGISTRY.contains(p.getHashname()) ? null : p.getHashname();
        }
        for (BannerPattern old : BannerPattern.values()) {
            if (old.getHashname().equals(id)) {
                return id;
            }
        }
        return null;
    }

    /** @return today's id of the pattern 1.12.2 saves by this name, or null when this game has none. Since 1.9.5. */
    @Nullable
    public static String idOfHash(String hash) {
        if (hash(hash) == null) {
            return null;
        }
        for (BannerPattern p : BannerPattern.values()) {
            if (p.getHashname().equals(hash)) {
                return id(p);
            }
        }
        return null;
    }

    /** @return the 1.12.2 file name of an asset id: its path, under a folder of its namespace's name if not vanilla's */
    public static String file(ResourceLocation asset) {
        return "minecraft".equals(asset.getNamespace()) ? asset.getPath() : asset.getNamespace() + "/" + asset.getPath();
    }

    /** {@code getFileName} is client-only; the field is not. */
    public static String fileName(BannerPattern pattern) {
        return ObfuscationReflectionHelper.getPrivateValue(BannerPattern.class, pattern, FILE_FIELD);
    }

    /** @return the patterns {@code #minecraft:pattern_item/<name>} lists (what a banner pattern item gives at a loom) */
    public static List<BannerPattern> tag(String tag) {
        List<BannerPattern> out = new ArrayList<BannerPattern>();
        for (String id : RegistryTags.members("banner_pattern", tag, true)) {
            BannerPattern p = legacy(id);
            if (p != null) {
                out.add(p);
            }
        }
        return out;
    }
}
