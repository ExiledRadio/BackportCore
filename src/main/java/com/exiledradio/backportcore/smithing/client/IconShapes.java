package com.exiledradio.backportcore.smithing.client;

import com.exiledradio.backportcore.BackportCore;

import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.block.model.BakedQuad;
import net.minecraft.client.renderer.block.model.IBakedModel;
import net.minecraft.client.resources.IResource;
import net.minecraft.inventory.EntityEquipmentSlot;
import net.minecraft.util.ResourceLocation;
import net.minecraftforge.fml.relauncher.Side;
import net.minecraftforge.fml.relauncher.SideOnly;

import javax.annotation.Nullable;
import javax.imageio.ImageIO;
import java.awt.image.BufferedImage;
import java.io.InputStream;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;

/**
 * Which modded armor icons are drawn in vanilla's shapes, so 1.20's trim overlays fit them: the icon's first layer,
 * brought to 16 by 16, against vanilla's five armor icons for the same slot (leather, chainmail, iron, gold and
 * diamond). An icon fits when nearly all of the overlay's pixels land on it ({@link #MIN_COVER}) and its outline is
 * close to one of vanilla's ({@link #MIN_OVERLAP}). Many mods' armor is vanilla's recolored; an icon of its own shape
 * keeps no overlay.
 */
@SideOnly(Side.CLIENT)
final class IconShapes {

    /** The share of the overlay's pixels that must land on the icon. */
    static final double MIN_COVER = 0.92;
    /** Intersection over union of the icon's outline with the closest vanilla icon's. */
    static final double MIN_OVERLAP = 0.75;

    private static final String[] MATERIALS = {"leather", "chainmail", "iron", "gold", "diamond"};

    /** Vanilla's outlines and the overlay's pixels per slot, read on first use after each resource reload. */
    private static Map<EntityEquipmentSlot, boolean[][]> vanilla;
    private static Map<EntityEquipmentSlot, boolean[]> overlays;

    private IconShapes() {
    }

    /** Forgets the outlines read, for a resource reload. */
    static void reset() {
        vanilla = null;
        overlays = null;
    }

    /** @return the icon's fit, {cover, overlap}, or null when its texture cannot be read */
    @Nullable
    static double[] fit(IBakedModel model, EntityEquipmentSlot slot) {
        boolean[] icon = iconMask(model);
        if (icon == null) {
            return null;
        }
        load();
        boolean[] overlay = overlays.get(slot);
        boolean[][] refs = vanilla.get(slot);
        if (overlay == null || refs == null || refs.length == 0) {
            return null;
        }
        int on = 0;
        int total = 0;
        for (int i = 0; i < 256; i++) {
            if (overlay[i]) {
                total++;
                if (icon[i]) {
                    on++;
                }
            }
        }
        double best = 0;
        for (boolean[] ref : refs) {
            best = Math.max(best, overlap(icon, ref));
        }
        return new double[] {total == 0 ? 0 : on / (double) total, best};
    }

    /** @return true when the trim's overlay fits this icon */
    static boolean fits(IBakedModel model, EntityEquipmentSlot slot) {
        double[] f = fit(model, slot);
        return f != null && f[0] >= MIN_COVER && f[1] >= MIN_OVERLAP;
    }

    private static double overlap(boolean[] a, boolean[] b) {
        int both = 0;
        int either = 0;
        for (int i = 0; i < 256; i++) {
            if (a[i] && b[i]) {
                both++;
            }
            if (a[i] || b[i]) {
                either++;
            }
        }
        return either == 0 ? 0 : both / (double) either;
    }

    private static synchronized void load() {
        if (vanilla != null) {
            return;
        }
        Map<EntityEquipmentSlot, boolean[][]> refs = new EnumMap<EntityEquipmentSlot, boolean[][]>(EntityEquipmentSlot.class);
        Map<EntityEquipmentSlot, boolean[]> over = new EnumMap<EntityEquipmentSlot, boolean[]>(EntityEquipmentSlot.class);
        for (EntityEquipmentSlot slot : TrimLayer.ORDER) {
            String piece = ArmorTrimsClient.slotName(slot);
            java.util.List<boolean[]> list = new java.util.ArrayList<boolean[]>();
            for (String m : MATERIALS) {
                boolean[] mask = mask(new ResourceLocation("minecraft", "textures/items/" + m + "_" + piece + ".png"));
                if (mask != null) {
                    list.add(mask);
                }
            }
            refs.put(slot, list.toArray(new boolean[0][]));
            over.put(slot, mask(new ResourceLocation(BackportCore.MOD_ID, "textures/trims/items/" + piece + "_trim.png")));
        }
        vanilla = refs;
        overlays = over;
    }

    /** @return the outline of the model's first layer (its lowest tint index, or the first quad's sprite) */
    @Nullable
    private static boolean[] iconMask(IBakedModel model) {
        List<BakedQuad> quads;
        try {
            quads = model.getQuads(null, null, 0L);
        } catch (RuntimeException e) {
            return null;
        }
        if (quads.isEmpty() || quads.get(0).getSprite() == null) {
            return null;
        }
        String name = quads.get(0).getSprite().getIconName();
        ResourceLocation sprite = new ResourceLocation(name);
        return mask(new ResourceLocation(sprite.getNamespace(), "textures/" + sprite.getPath() + ".png"));
    }

    /** @return the texture's opaque pixels at 16 by 16 (its first frame), or null when it cannot be read */
    @Nullable
    static boolean[] mask(ResourceLocation file) {
        try (IResource res = Minecraft.getMinecraft().getResourceManager().getResource(file);
             InputStream in = res.getInputStream()) {
            BufferedImage img = ImageIO.read(in);
            if (img == null) {
                return null;
            }
            int w = img.getWidth();
            boolean[] out = new boolean[256];
            for (int y = 0; y < 16; y++) {
                for (int x = 0; x < 16; x++) {
                    // The middle of each sixteenth, on the first (top) frame of an animated strip.
                    int px = (x * w + w / 2) / 16;
                    int py = (y * w + w / 2) / 16;
                    out[y * 16 + x] = ((img.getRGB(px, py) >>> 24) & 0xFF) >= 128;
                }
            }
            return out;
        } catch (Exception e) {
            return null;
        }
    }
}
