package com.exiledradio.backportcore.smithing.client;

import com.exiledradio.backportcore.BackportCore;

import net.minecraft.client.renderer.texture.TextureUtil;
import net.minecraft.client.resources.IResource;
import net.minecraft.client.resources.IResourceManager;
import net.minecraft.util.ResourceLocation;
import net.minecraftforge.fml.relauncher.Side;
import net.minecraftforge.fml.relauncher.SideOnly;
import org.apache.commons.io.IOUtils;

import java.awt.image.BufferedImage;
import java.io.IOException;

/**
 * 1.20's {@code paletted_permutations}: a grayscale texture whose colors are the key palette's is redrawn in a
 * material's palette, color for color, keeping each pixel's alpha. Colors not in the key stay as they are.
 */
@SideOnly(Side.CLIENT)
final class Palettes {

    /** The key: 1.20's {@code trims/color_palettes/trim_palette}. */
    static final ResourceLocation KEY = new ResourceLocation(BackportCore.MOD_ID, "textures/trims/color_palettes/trim_palette.png");

    private Palettes() {
    }

    /**
     * Not a material's palette: the key's grays brightened so the lightest is white, for an overlay drawn in a
     * material's color by vertex tint (a palette the item atlas did not stitch, see {@code TrimmedItemModel}).
     */
    static final ResourceLocation WHITE = new ResourceLocation(BackportCore.MOD_ID, "tint_white");

    /**
     * The packs' palettes and their materials' colors as read for the last item atlas stitch
     * ({@code PackTrims.packPalettes}): the atlas is stitched before load complete registers those materials.
     */
    static volatile java.util.Map<ResourceLocation, Integer> packColors = java.util.Collections.emptyMap();

    static ResourceLocation paletteTexture(ResourceLocation palette) {
        return new ResourceLocation(palette.getNamespace(), "textures/trims/color_palettes/" + palette.getPath() + ".png");
    }

    /** 26.x's place for a {@code palette_id} of {@code <ns>:trim/<path>}: {@code <ns>:textures/palettes/trim/<path>.png}. */
    static ResourceLocation modernPaletteTexture(ResourceLocation palette) {
        if (palette.getPath().startsWith("palettes/")) { // an id outside trim/
            return new ResourceLocation(palette.getNamespace(), "textures/" + palette.getPath() + ".png");
        }
        return new ResourceLocation(palette.getNamespace(), "textures/palettes/trim/" + palette.getPath() + ".png");
    }

    /**
     * The palette's colors: its texture where 1.20-1.21.11 keep it, else where 26.x does, else (a data pack's material
     * whose resource pack is not installed) the key's grays tinted with the material's tooltip color.
     */
    private static int[] paletteColors(IResourceManager manager, ResourceLocation palette, int[] key) throws IOException {
        if (WHITE.equals(palette)) {
            return tinted(key, 0xFFFFFF);
        }
        try {
            return colors(read(manager, paletteTexture(palette)));
        } catch (IOException first) {
            try {
                BufferedImage own = com.exiledradio.backportcore.client.modernpacks.PackItems.image(modernPaletteTexture(palette));
                return colors(own != null ? own : read(manager, modernPaletteTexture(palette)));
            } catch (IOException second) {
                Integer color = null;
                for (com.exiledradio.backportcore.smithing.ArmorTrims.Material m : com.exiledradio.backportcore.smithing.ArmorTrims.materials()) {
                    if (m.palette.equals(palette)) {
                        color = m.color;
                        break;
                    }
                }
                if (color == null) {
                    // Stitched before load complete registers the packs' materials: their files give the color.
                    color = packColors.get(palette);
                }
                if (color == null) {
                    throw first;
                }
                return tinted(key, color);
            }
        }
    }

    /** @return the key's colors as shades of {@code rgb}: its brightest gray is the color, darker grays darker */
    static int[] tinted(int[] key, int rgb) {
        int brightest = 1;
        for (int k : key) {
            brightest = Math.max(brightest, gray(k));
        }
        int[] out = new int[key.length];
        for (int i = 0; i < key.length; i++) {
            float f = gray(key[i]) / (float) brightest;
            int r = Math.round((rgb >> 16 & 0xFF) * f), g = Math.round((rgb >> 8 & 0xFF) * f), b = Math.round((rgb & 0xFF) * f);
            out[i] = 0xFF000000 | r << 16 | g << 8 | b;
        }
        return out;
    }

    private static int gray(int argb) {
        return ((argb >> 16 & 0xFF) + (argb >> 8 & 0xFF) + (argb & 0xFF)) / 3;
    }

    /** A trim's picture: where 1.20-1.21.1 keep it, else where 1.21.2 does ({@code trims/entity/<layer>/}). */
    private static BufferedImage pattern(IResourceManager manager, ResourceLocation source) throws IOException {
        try {
            return read(manager, source);
        } catch (IOException first) {
            String p = source.getPath();
            String old = "textures/trims/models/armor/";
            if (p.startsWith(old)) {
                p = "textures/trims/entity/" + (p.endsWith("_leggings.png") ? "humanoid_leggings/" + p.substring(old.length(), p.length() - 13) + ".png"
                        : "humanoid/" + p.substring(old.length()));
            }
            ResourceLocation now = new ResourceLocation(source.getNamespace(), p);
            BufferedImage own = com.exiledradio.backportcore.client.modernpacks.PackItems.image(now);
            if (own != null) {
                return own;
            }
            try {
                return read(manager, now);
            } catch (IOException second) {
                throw first;
            }
        }
    }

    /** @return the source redrawn in the palette, as ARGB pixels, row by row */
    static BufferedImage permute(IResourceManager manager, ResourceLocation source, ResourceLocation palette) throws IOException {
        BufferedImage image = pattern(manager, source);
        if (palette == null) {
            return image;
        }
        int[] key = colors(read(manager, KEY));
        int[] to = paletteColors(manager, palette, key);
        int n = Math.min(key.length, to.length);
        BufferedImage out = new BufferedImage(image.getWidth(), image.getHeight(), BufferedImage.TYPE_INT_ARGB);
        for (int y = 0; y < image.getHeight(); y++) {
            for (int x = 0; x < image.getWidth(); x++) {
                int argb = image.getRGB(x, y);
                int alpha = argb >>> 24;
                if (alpha != 0) {
                    int rgb = argb & 0xFFFFFF;
                    for (int i = 0; i < n; i++) {
                        if ((key[i] & 0xFFFFFF) == rgb) {
                            argb = alpha << 24 | to[i] & 0xFFFFFF;
                            break;
                        }
                    }
                }
                out.setRGB(x, y, argb);
            }
        }
        return out;
    }

    private static BufferedImage read(IResourceManager manager, ResourceLocation location) throws IOException {
        IResource resource = null;
        try {
            resource = manager.getResource(location);
            return TextureUtil.readBufferedImage(resource.getInputStream());
        } finally {
            IOUtils.closeQuietly(resource);
        }
    }

    /** A palette's colors, left to right along its top row. */
    private static int[] colors(BufferedImage palette) {
        int[] c = new int[palette.getWidth()];
        for (int x = 0; x < c.length; x++) {
            c[x] = palette.getRGB(x, 0);
        }
        return c;
    }
}
