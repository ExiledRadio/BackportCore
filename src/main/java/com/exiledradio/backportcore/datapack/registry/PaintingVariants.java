package com.exiledradio.backportcore.datapack.registry;

import com.exiledradio.backportcore.datapack.PackFormat;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;

import net.minecraft.entity.item.EntityPainting;
import net.minecraft.util.ResourceLocation;

import javax.annotation.Nullable;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;

/**
 * Painting variants ({@code painting_variant/}, 1.21+): the paintings 1.12.2's fixed {@code EnumArt} lacks. Tricky
 * Trials registers 1.21's 21 here and draws whatever this registry holds, so a data pack can add paintings (with a
 * resource pack for the pictures, {@code <ns>:textures/painting/<path>.png} of the {@code asset_id}) and change the
 * size or picture of the backport's ones. 1.12.2's own 26 stay 1.12.2's: a file of one of their ids is left out.
 *
 * <p>{@code #minecraft:placeable} ({@code tags/painting_variant/}) is the set a placed painting picks from; Core ships
 * 26.3's tag, so with no pack it is every painting, as before. Read at load complete from global packs: the client
 * draws them, so both sides need the same packs. Without Tricky Trials, nothing draws the new ones.
 *
 * @since 1.9.0
 */
public final class PaintingVariants {

    /** One painting. */
    public static final class Variant {
        /** Where its picture is: {@code <ns>:textures/painting/<path>.png}. */
        public final ResourceLocation assetId;
        /** In blocks, 1 to 16. */
        public final int width;
        public final int height;
        /** Its title and author as text components, or null (1.21's translation keys then). */
        @Nullable
        public final JsonElement title;
        @Nullable
        public final JsonElement author;

        public Variant(ResourceLocation assetId, int width, int height, @Nullable JsonElement title, @Nullable JsonElement author) {
            this.assetId = assetId;
            this.width = width;
            this.height = height;
            this.title = title;
            this.author = author;
        }

        public ResourceLocation texture() {
            return new ResourceLocation(this.assetId.getNamespace(), "textures/painting/" + this.assetId.getPath() + ".png");
        }

        public int area() {
            return this.width * this.height;
        }
    }

    public static final DataRegistry<Variant> REGISTRY = new DataRegistry<Variant>("painting_variant", false,
            PaintingVariants::read, "painting_variant");

    private static final Set<String> LEGACY = new HashSet<String>();

    static {
        for (EntityPainting.EnumArt art : EntityPainting.EnumArt.values()) {
            LEGACY.add("minecraft:" + art.title.replaceAll("(?<=.)([A-Z])", "_$1").toLowerCase(Locale.ROOT));
        }
    }

    private PaintingVariants() {
    }

    static void init() {
    }

    private static Variant read(ResourceLocation id, JsonObject json, @Nullable PackFormat format, @Nullable Variant existing,
                                DataRegistry.Notes notes) {
        if (LEGACY.contains(id.toString())) {
            if (format != null) {
                notes.skip("1.12.2's own painting keeps its picture and size");
            }
            return null;
        }
        int w = json.get("width").getAsInt();
        int h = json.get("height").getAsInt();
        if (w < 1 || h < 1 || w > 16 || h > 16) {
            notes.skip("size " + w + "x" + h + " is outside 1 to 16");
            return null;
        }
        return new Variant(new ResourceLocation(json.get("asset_id").getAsString()), w, h,
                json.has("title") ? json.get("title") : null, json.has("author") ? json.get("author") : null);
    }

    /** @return true for one of 1.12.2's own paintings ({@code minecraft:kebab}) */
    public static boolean legacy(String id) {
        return LEGACY.contains(DataRegistry.normalize(id));
    }

    /** @return whether a placed painting may pick this one: {@code #minecraft:placeable} has it */
    public static boolean placeable(String id) {
        return RegistryTags.contains("painting_variant", "minecraft:placeable", id, false);
    }

    /** @return the paintings this registry holds that a placed painting may pick, in order */
    public static List<String> placeableIds() {
        List<String> out = new ArrayList<String>();
        for (String id : REGISTRY.ids()) {
            if (placeable(id)) {
                out.add(id);
            }
        }
        return out;
    }
}
