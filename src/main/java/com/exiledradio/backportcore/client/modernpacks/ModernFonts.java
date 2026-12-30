package com.exiledradio.backportcore.client.modernpacks;

import java.awt.image.BufferedImage;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.HashMap;
import java.util.Map;
import java.util.function.IntPredicate;

import javax.annotation.Nullable;

import com.exiledradio.backportcore.BackportCore;
import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;

import net.minecraftforge.fml.relauncher.Side;
import net.minecraftforge.fml.relauncher.SideOnly;

/**
 * A modern pack's bitmap font, drawn as 1.12.2's.
 *
 * <p>1.12.2 draws 256 characters from {@code font/ascii.png} (accented capitals in its first rows, code page 437 after
 * {@code ~}) and the rest from {@code font/unicode_page_XX.png}, with widths from {@code font/glyph_sizes.bin}. Since 1.13
 * {@code font/default.json} lists bitmap providers instead: {@code ascii.png} keeps only ASCII and part of code page
 * 437, the rest moved to {@code accented.png} (12 pixels tall) and {@code nonlatin_european.png}. This reads the pack's
 * providers (its {@code font/default.json}, else vanilla's newest, {@code modernpacks/vanilla/font/}), first provider
 * first, and rebuilds 1.12.2's {@code ascii.png}, the unicode pages that have the pack's glyphs, and the glyph sizes of
 * those, over what the packs below serve. A character keeps the look of the packs below when this pack draws it with
 * no provider of its own. A glyph taller than 1.12.2's 8 pixel cell (accented capitals) is pressed into the cell.
 * Unifont ({@code unihex}) and TrueType providers are not read: 1.12.2's unicode pages are GNU Unifont already.
 */
@SideOnly(Side.CLIENT)
final class ModernFonts {

    private static final String VANILLA = "/assets/" + BackportCore.MOD_ID + "/modernpacks/vanilla/";
    /** 1.12.2's {@code ascii.png}, cell by cell ({@code FontRenderer}). */
    static final String ASCII = "\u00c0\u00c1\u00c2\u00c8\u00ca\u00cb\u00cd\u00d3\u00d4\u00d5\u00da\u00df\u00e3\u00f5\u011f\u0130"
            + "\u0131\u0152\u0153\u015e\u015f\u0174\u0175\u017e\u0207\u0000\u0000\u0000\u0000\u0000\u0000\u0000 !\""
            + "#$%&'()*+,-./0123456789:;<=>?@ABCDEFGHIJKLMNOPQRSTUVWXYZ[\\]^_`abcdefghijklmnopqrstuvwxyz{|}~\u0000"
            + "\u00c7\u00fc\u00e9\u00e2\u00e4\u00e0\u00e5\u00e7\u00ea\u00eb\u00e8\u00ef\u00ee\u00ec\u00c4\u00c5"
            + "\u00c9\u00e6\u00c6\u00f4\u00f6\u00f2\u00fb\u00f9\u00ff\u00d6\u00dc\u00f8\u00a3\u00d8\u00d7\u0192"
            + "\u00e1\u00ed\u00f3\u00fa\u00f1\u00d1\u00aa\u00ba\u00bf\u00ae\u00ac\u00bd\u00bc\u00a1\u00ab\u00bb"
            + "\u2591\u2592\u2593\u2502\u2524\u2561\u2562\u2556\u2555\u2563\u2551\u2557\u255d\u255c\u255b\u2510"
            + "\u2514\u2534\u252c\u251c\u2500\u253c\u255e\u255f\u255a\u2554\u2569\u2566\u2560\u2550\u256c\u2567"
            + "\u2568\u2564\u2565\u2559\u2558\u2552\u2553\u256b\u256a\u2518\u250c\u2588\u2584\u258c\u2590\u2580"
            + "\u03b1\u03b2\u0393\u03c0\u03a3\u03c3\u03bc\u03c4\u03a6\u0398\u03a9\u03b4\u221e\u2205\u2208\u2229"
            + "\u2261\u00b1\u2265\u2264\u2320\u2321\u00f7\u2248\u00b0\u2219\u00b7\u221a\u207f\u00b2\u25a0\u0000";

    /** A glyph: its cell in a provider's image, the provider's height and ascent (pixels). */
    static final class Glyph {
        final BufferedImage img;
        final int x;
        final int y;
        final int w;
        final int h;
        final int height;
        final int ascent;
        /** texels per pixel */
        final double s;
        int top = -1;
        int bottom;
        int right;

        Glyph(BufferedImage img, int x, int y, int w, int h, int height, int ascent) {
            this.img = img;
            this.x = x;
            this.y = y;
            this.w = w;
            this.h = h;
            this.height = height;
            this.ascent = ascent;
            this.s = (double) h / height;
            for (int ty = 0; ty < h; ty++) {
                for (int tx = 0; tx < w; tx++) {
                    if ((img.getRGB(x + tx, y + ty) >>> 24) != 0) {
                        if (top < 0) {
                            top = ty;
                        }
                        bottom = ty;
                        right = Math.max(right, tx);
                    }
                }
            }
        }

        boolean empty() {
            return top < 0;
        }

        /** @return the rightmost drawn pixel column */
        int rightPixel() {
            return (int) (right / s);
        }
    }

    private final ModernPack view;
    private Map<Integer, Glyph> glyphs;

    ModernFonts(ModernPack view) {
        this.view = view;
    }

    /** @return the pack's glyphs by code point, first provider first; empty when it draws no bitmap font */
    synchronized Map<Integer, Glyph> glyphs() {
        if (glyphs == null) {
            glyphs = new HashMap<>();
            Map<String, BufferedImage> images = new HashMap<>();
            try {
                read("minecraft:default", 0, images);
            } catch (RuntimeException e) {
                BackportCore.LOGGER.warn("Modern resource packs: could not read {}'s font ({}); 1.12.2's font stays.", view.getPackName(), e.toString());
                glyphs.clear();
            }
        }
        return glyphs;
    }

    /** @return whether the pack draws any of 1.12.2's {@code ascii.png} characters */
    boolean drawsAscii() {
        for (int i = 0; i < ASCII.length(); i++) {
            if (ASCII.charAt(i) != 0 && glyphs().containsKey((int) ASCII.charAt(i))) {
                return true;
            }
        }
        return false;
    }

    /** @return whether the pack draws a character of unicode page {@code page} */
    boolean drawsPage(int page) {
        for (Integer cp : glyphs().keySet()) {
            if (cp >> 8 == page) {
                return true;
            }
        }
        return false;
    }

    private void read(String id, int depth, Map<String, BufferedImage> images) {
        if (depth > 8) {
            return;
        }
        JsonObject font = font(id);
        if (font == null || !font.has("providers")) {
            return;
        }
        for (JsonElement e : font.getAsJsonArray("providers")) {
            JsonObject p = e.getAsJsonObject();
            String type = p.has("type") ? p.get("type").getAsString() : "";
            if (type.endsWith("reference")) {
                read(p.get("id").getAsString(), depth + 1, images);
            } else if (type.endsWith("bitmap")) {
                bitmap(p, images);
            }
        }
    }

    /** @return the pack's font {@code ns:path}, else vanilla's newest, or null */
    @Nullable
    private JsonObject font(String id) {
        int colon = id.indexOf(':');
        String ns = colon < 0 ? "minecraft" : id.substring(0, colon);
        String path = "font/" + id.substring(colon + 1) + ".json";
        String f = view.find(ns, path);
        try {
            if (f != null) {
                return view.json(f).getAsJsonObject();
            }
            if ("minecraft".equals(ns)) {
                try (InputStream in = ModernFonts.class.getResourceAsStream(VANILLA + path)) {
                    if (in != null) {
                        return new JsonParser().parse(new InputStreamReader(in, StandardCharsets.UTF_8)).getAsJsonObject();
                    }
                }
            }
        } catch (IOException | RuntimeException e) {
            BackportCore.LOGGER.warn("Modern resource packs: {} has a font 1.12.2 cannot read ({}): {}", view.getPackName(), path, e.toString());
        }
        return null;
    }

    private void bitmap(JsonObject p, Map<String, BufferedImage> images) {
        String file = p.get("file").getAsString();
        int colon = file.indexOf(':');
        String ns = colon < 0 ? "minecraft" : file.substring(0, colon);
        String f = view.find(ns, "textures/" + file.substring(colon + 1));
        if (f == null) {
            return; // the pack lacks the image: the packs below draw these
        }
        BufferedImage img = images.get(f);
        if (img == null) {
            try {
                img = view.image(f);
            } catch (IOException e) {
                return;
            }
            images.put(f, img);
        }
        JsonArray rows = p.getAsJsonArray("chars");
        if (rows == null || rows.size() == 0) {
            return;
        }
        int[][] cps = new int[rows.size()][];
        int cols = 0;
        for (int r = 0; r < rows.size(); r++) {
            cps[r] = rows.get(r).getAsString().codePoints().toArray();
            cols = Math.max(cols, cps[r].length);
        }
        int cw = img.getWidth() / cols;
        int ch = img.getHeight() / rows.size();
        int height = p.has("height") ? p.get("height").getAsInt() : 8;
        int ascent = p.get("ascent").getAsInt();
        if (cw <= 0 || ch <= 0 || height <= 0) {
            return;
        }
        for (int r = 0; r < cps.length; r++) {
            for (int c = 0; c < cps[r].length; c++) {
                int cp = cps[r][c];
                if (cp != 0 && cp != ' ' && !glyphs.containsKey(cp)) {
                    glyphs.put(cp, new Glyph(img, c * cw, r * ch, cw, ch, height, ascent));
                }
            }
        }
    }

    // ---- building ----

    /** @return texels per pixel the pack's glyphs are drawn at (its letter A's), at least {@code min} */
    private int density(int min) {
        Glyph a = glyphs().get((int) 'A');
        double s = a != null ? a.s : 0;
        if (a == null) {
            for (Glyph g : glyphs().values()) {
                s = Math.max(s, g.s);
            }
        }
        return Math.max(min, (int) Math.ceil(s - 1e-6));
    }

    /** 1.12.2's {@code ascii.png}: the pack's glyphs over {@code below}'s (vanilla's when none). */
    BufferedImage ascii(@Nullable BufferedImage below) {
        int k = density(below == null ? 1 : Math.max(1, below.getWidth() / 128));
        BufferedImage out = scaled(below, 128 * k);
        for (int i = 0; i < ASCII.length(); i++) {
            char c = ASCII.charAt(i);
            Glyph g = c == 0 ? null : glyphs().get((int) c);
            if (g != null) {
                draw(out, (i % 16) * 8 * k, (i / 16) * 8 * k, k, g);
            }
        }
        return out;
    }

    /** Unicode page {@code page}: the pack's glyphs over {@code below}'s, 8 pixels to a cell as 1.12.2 draws them. */
    BufferedImage page(int page, @Nullable BufferedImage below) {
        int k = density(Math.max(2, below == null ? 2 : below.getWidth() / 128));
        BufferedImage out = scaled(below, 128 * k);
        for (Map.Entry<Integer, Glyph> e : glyphs().entrySet()) {
            int cp = e.getKey();
            if (cp >> 8 == page) {
                draw(out, (cp & 15) * 8 * k, (cp >> 4 & 15) * 8 * k, k, e.getValue());
            }
        }
        return out;
    }

    /** {@code glyph_sizes.bin}: start 0 and the right edge of each glyph the pack draws on {@code pages}, over {@code below}. */
    byte[] glyphSizes(@Nullable byte[] below, IntPredicate pages) {
        byte[] out = new byte[65536];
        if (below != null) {
            System.arraycopy(below, 0, out, 0, Math.min(below.length, out.length));
        }
        for (Map.Entry<Integer, Glyph> e : glyphs().entrySet()) {
            int cp = e.getKey();
            Glyph g = e.getValue();
            if (cp < 65536 && !g.empty() && pages.test(cp >> 8)) {
                int px = Math.min(7, g.rightPixel());
                out[cp] = (byte) Math.min(15, px * 2 + 1);
            }
        }
        return out;
    }

    private static BufferedImage scaled(@Nullable BufferedImage below, int size) {
        BufferedImage out = new BufferedImage(size, size, BufferedImage.TYPE_INT_ARGB);
        if (below != null) {
            for (int y = 0; y < size; y++) {
                int sy = y * below.getHeight() / size;
                for (int x = 0; x < size; x++) {
                    out.setRGB(x, y, below.getRGB(x * below.getWidth() / size, sy));
                }
            }
        }
        return out;
    }

    /**
     * Draws glyph {@code g} in the 8 pixel cell at {@code ox, oy} ({@code k} texels to a pixel), its baseline on the
     * cell's (row 7), as later versions place it; a glyph reaching out of the cell is moved in, and pressed in when it
     * is taller than the cell.
     */
    static void draw(BufferedImage out, int ox, int oy, int k, Glyph g) {
        int size = 8 * k;
        for (int y = 0; y < size; y++) {
            for (int x = 0; x < size; x++) {
                out.setRGB(ox + x, oy + y, 0);
            }
        }
        if (g.empty()) {
            return;
        }
        double top = g.top / g.s;
        double bottom = (g.bottom + 1) / g.s;
        double band = bottom - top;
        double shift = g.ascent - 7;
        double dstTop = top - shift;
        double dstH = band;
        if (dstTop < 0 || dstTop + band > 8) {
            if (band <= 8) {
                dstTop = Math.max(0, Math.min(8 - band, dstTop));
            } else {
                dstTop = 0;
                dstH = 8;
            }
        }
        double width = g.w / g.s;
        for (int y = 0; y < size; y++) {
            double py = (y + 0.5) / k;
            if (py < dstTop || py >= dstTop + dstH) {
                continue;
            }
            double gp = top + (py - dstTop) * band / dstH;
            int sy = Math.min(g.h - 1, (int) (gp * g.s));
            for (int x = 0; x < size; x++) {
                double px = (x + 0.5) / k;
                if (px >= width) {
                    break;
                }
                int sx = Math.min(g.w - 1, (int) (px * g.s));
                out.setRGB(ox + x, oy + y, g.img.getRGB(g.x + sx, g.y + sy));
            }
        }
    }
}
