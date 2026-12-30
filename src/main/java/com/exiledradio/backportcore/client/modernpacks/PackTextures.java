package com.exiledradio.backportcore.client.modernpacks;

import java.awt.Graphics2D;
import java.awt.RenderingHints;
import java.awt.image.BufferedImage;
import java.io.IOException;
import java.io.InputStream;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import javax.annotation.Nullable;

import net.minecraft.util.ResourceLocation;
import net.minecraftforge.fml.relauncher.Side;
import net.minecraftforge.fml.relauncher.SideOnly;

/**
 * Which file of a pack made for a later version answers a texture of 1.12.2: the renamed ones, those a backport shares with vanilla,
 * and the sheets a later version laid out another way, which are put together again.
 */
@SideOnly(Side.CLIENT)
final class PackTextures {

    private final ModernPack pack;

    PackTextures(ModernPack pack) {
        this.pack = pack;
    }

    /**
     * @return the pack's later file for 1.12.2 texture {@code name}, served as it is for the later model Core draws
     *         ({@link ModernModels}), or null
     */
    @Nullable
    String later(String name) {
        ModernModels.Later l = ModernModels.claimed(name);
        if (l == null) {
            return null;
        }
        for (int i = 0; i < l.names.length; i++) {
            if (pack.newest >= l.formats[i]) {
                String f = pack.find("minecraft", "textures/" + l.names[i] + ".png");
                if (f != null) {
                    return f;
                }
            }
        }
        return null;
    }

    /** @return the pack's file for a 1.12.2 texture or its {@code .mcmeta}, or null */
    @Nullable
    String texture(String ns, String path) {
        boolean meta = path.endsWith(".png.mcmeta");
        if (!meta && !path.endsWith(".png")) {
            return pack.find(ns, path);
        }
        String name = path.substring("textures/".length(), path.length() - (meta ? ".png.mcmeta".length() : ".png".length()));
        String base = textureBase(ns, name);
        if (base == null) {
            return null;
        }
        return meta ? pack.find(base.substring(0, base.indexOf(':')), "textures/" + base.substring(base.indexOf(':') + 1) + ".png.mcmeta")
                : pack.find(base.substring(0, base.indexOf(':')), "textures/" + base.substring(base.indexOf(':') + 1) + ".png");
    }

    /** A model's texture: the pack's own under today's name, else 1.12.2's name for it (any pack may serve that), else today's. */
    String modelTexture(String ns, String path) {
        if (pack.find(ns, "textures/" + path + ".png") == null && ns.equals("minecraft")) {
            String legacy = PackNames.legacyTexture(path, pack.line);
            if (legacy != null) {
                return "minecraft:" + legacy;
            }
        }
        return ns + ":" + path;
    }

    /** @return an answer rebuilding 1.12.2 texture {@code name} from the pack's re-laid-out files, when it has them all */
    @Nullable
    PackAnswer rebuilt(String name) {
        PackNames.Layout layout = PackNames.layout(name);
        if (layout == null || pack.newest < layout.format) {
            return null;
        }
        String first = null;
        boolean own = false;
        for (PackNames.Copy c : layout.copies) {
            String f = source(c);
            own |= c.sources[0].equals(name);
            if (f == null && !layout.below) {
                return null;
            }
            if (first == null) {
                first = f;
            }
        }
        if (layout.below) {
            // A sheet 1.20.2 split up: rebuilt when the pack has any of its parts, unless the pack keeps the whole
            // sheet under its old name too (for older versions), which then serves as is.
            if (!own && pack.find("minecraft", "textures/" + name + ".png") != null) {
                return null;
            }
            for (PackNames.Copy c : layout.copies) {
                if (first == null) {
                    first = source(c);
                }
            }
            if (first == null) {
                return null;
            }
        }
        return new PackAnswer(first, PackAnswer.How.REBUILT, layout);
    }

    /** A texture rebuilt in 1.12.2's layout from the pack's files, at the pack's size (its first file's over 16x's). */
    InputStream rebuild(PackNames.Layout layout) throws IOException {
        Map<PackNames.Copy, BufferedImage> sources = new HashMap<>();
        Map<String, BufferedImage> read = new HashMap<>();
        int scale = 0;
        for (PackNames.Copy c : layout.copies) {
            String f = source(c);
            if (f == null) {
                continue;
            }
            BufferedImage img = read.get(f);
            if (img == null) {
                img = pack.image(f);
                read.put(f, img);
            }
            int sw = c.sourceWidth > 0 ? c.sourceWidth : layout.sourceWidth;
            int s = Math.max(1, img.getWidth() / sw);
            // a whole sprite of another shape (nine-sliced or animated in the pack) cannot be copied as a rectangle
            if (c.sourceWidth > 0 && img.getHeight() != c.h * s) {
                continue;
            }
            sources.put(c, img);
            scale = Math.max(scale, s);
        }
        scale = Math.max(1, scale);
        BufferedImage out = new BufferedImage(layout.width * scale, layout.height * scale, BufferedImage.TYPE_INT_ARGB);
        if (layout.below) {
            BufferedImage under = ModernPacks.below(pack, new ResourceLocation("minecraft", "textures/" + layout.name + ".png"));
            if (under != null) {
                Graphics2D g = out.createGraphics();
                g.setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_NEAREST_NEIGHBOR);
                g.drawImage(under, 0, 0, out.getWidth(), out.getHeight(), null);
                g.dispose();
            }
        }
        for (PackNames.Copy c : layout.copies) {
            BufferedImage src = sources.get(c);
            if (src == null) {
                continue;
            }
            int sw = c.sourceWidth > 0 ? c.sourceWidth : layout.sourceWidth;
            int s = Math.max(1, src.getWidth() / sw); // a source of another size than the output is read at its own
            // the sheet's own remaining background goes over what is below; a sprite replaces its whole rectangle
            boolean over = c.sources[0].equals(layout.name);
            int w = c.w * scale, h = c.h * scale;
            for (int y = 0; y < h; y++) {
                for (int x = 0; x < w; x++) {
                    int sx = (c.x * scale + (c.flipH ? w - 1 - x : x)) * s / scale;
                    int sy = (c.y * scale + (c.flipV ? h - 1 - y : y)) * s / scale;
                    if (sx < src.getWidth() && sy < src.getHeight()) {
                        int argb = src.getRGB(sx, sy);
                        if (!over || (argb >>> 24) != 0) {
                            out.setRGB(c.dx * scale + x, c.dy * scale + y, argb);
                        }
                    }
                }
            }
        }
        return PackImages.toPng(out);
    }

    /** @return {@code namespace:name} of the pack's image that serves texture {@code ns:name}, or null */
    @Nullable
    private String textureBase(String ns, String name) {
        if (!ns.equals("minecraft")) {
            if (pack.find(ns, "textures/" + name + ".png") != null) {
                return ns + ":" + name;
            }
            for (String vanilla : BackportTextures.vanillaNames(ns, name)) {
                String b = vanillaBase(vanilla);
                if (b != null) {
                    return b;
                }
            }
            return null;
        }
        List<PackNames.Name> names = PackNames.texture(name);
        if (names == null) {
            return pack.find(ns, "textures/" + name + ".png") != null ? ns + ":" + name : null;
        }
        boolean usedLater = false;
        for (PackNames.Name n : names) {
            usedLater |= n.name.equals(name);
        }
        // A name only 1.12.2 used: the pack has it on purpose, for 1.12.2.
        if (!usedLater && pack.find(ns, "textures/" + name + ".png") != null) {
            return ns + ":" + name;
        }
        // Water's later texture is gray: served, and tinted by today's biome colors (ModernWater).
        boolean water = ModernWater.TEXTURES.contains(name);
        for (PackNames.Name n : names) {
            if ((n.fits(pack.line) || water) && pack.find(ns, "textures/" + n.name + ".png") != null) {
                return ns + ":" + n.name;
            }
        }
        return null;
    }

    /** @return {@code minecraft:name} when the pack has vanilla texture {@code name} (a later version's name) and it fits */
    @Nullable
    private String vanillaBase(String name) {
        if (pack.find("minecraft", "textures/" + name + ".png") == null) {
            return null;
        }
        return "minecraft:" + name;
    }

    /** @return the pack's file for a copy's source, under the first of its names the pack has, or null */
    @Nullable
    private String source(PackNames.Copy c) {
        for (String s : c.sources) {
            String f = pack.find("minecraft", "textures/" + s + ".png");
            if (f != null) {
                return f;
            }
        }
        return null;
    }
}
