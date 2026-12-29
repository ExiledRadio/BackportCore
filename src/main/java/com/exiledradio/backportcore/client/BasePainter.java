package com.exiledradio.backportcore.client;

import java.awt.image.BufferedImage;
import java.util.LinkedHashSet;
import java.util.Set;

import javax.annotation.Nullable;

/**
 * The image work behind {@link ModdedBaseTextures}: another mod's texture drawn on one netherrack (1.12.2's, or 1.14's
 * that the family's own blocks use), redrawn on the one in use. Plain {@code java.awt} images, no game classes. The
 * same idea as Caves &amp; Cliffs Backport's modded
 * deepslate ores (its {@code OrePainter}): the pixels that are the old base become the new base at the same place, and
 * the rest (an ore's specks, grass hanging over the side) keep their colors, the base-colored shading among them moved
 * by the new base's brightness minus the old one's.
 */
final class BasePainter {

    /** How far (per channel) a pixel may be from the old base at its place and still count as the base. */
    static final int TOLERANCE = 14;
    /** How far (per channel) a pixel anywhere may be from one of the old base's own shades and still count as it. */
    static final int SHADE = 3;
    /** A texture is drawn on the old base when at least this share of its opaque pixels match it by place. */
    static final double MATCH = 0.25;
    /** A pixel this close (per channel) to one of the old base's shades is the base's shading and moves fully. */
    static final int NEAR = 8;
    /** A pixel this far or farther from every old shade is the mod's own color and keeps it. */
    static final int FAR = 32;

    private BasePainter() {
    }

    static BufferedImage argb(BufferedImage in) {
        BufferedImage out = new BufferedImage(in.getWidth(), in.getHeight(), BufferedImage.TYPE_INT_ARGB);
        out.getGraphics().drawImage(in, 0, 0, null);
        return out;
    }

    /** The side of one animation frame: frames stack downward and are square. */
    static int frame(BufferedImage img) {
        int w = img.getWidth(), h = img.getHeight();
        return h % w == 0 ? w : h;
    }

    /** An image's first frame scaled to w x h by nearest pixel, as Minecraft scales a 16x texture against a 32x one. */
    static int[] scaled(BufferedImage img, int w, int h) {
        int[] out = new int[w * h];
        int sw = img.getWidth(), sh = Math.min(img.getHeight(), img.getWidth());
        for (int y = 0; y < h; y++) {
            for (int x = 0; x < w; x++) {
                out[y * w + x] = img.getRGB(x * sw / w, y * sh / h);
            }
        }
        return out;
    }

    /** The largest per-channel difference of two colors. */
    static int distance(int a, int b) {
        int d = 0;
        for (int shift = 0; shift <= 16; shift += 8) {
            d = Math.max(d, Math.abs(((a >> shift) & 255) - ((b >> shift) & 255)));
        }
        return d;
    }

    static boolean opaque(int c) {
        return (c >>> 24) >= 128;
    }

    /** The mean color of the opaque pixels, per channel (r, g, b). */
    static int[] mean(int[] px) {
        long r = 0, g = 0, b = 0;
        int n = 0;
        for (int c : px) {
            if (opaque(c)) {
                r += (c >> 16) & 255;
                g += (c >> 8) & 255;
                b += c & 255;
                n++;
            }
        }
        return n == 0 ? new int[3] : new int[] {(int) (r / n), (int) (g / n), (int) (b / n)};
    }

    /** @return the share of the frame's opaque pixels that are the old base at their place */
    static double match(int[] px, int[] base) {
        int opaque = 0, n = 0;
        for (int i = 0; i < px.length; i++) {
            if (!opaque(px[i])) {
                continue;
            }
            opaque++;
            if (opaque(base[i]) && distance(px[i], base[i]) <= TOLERANCE) {
                n++;
            }
        }
        return opaque == 0 ? 0 : n / (double) opaque;
    }

    /** A copy of the base shifted this share of a frame (x, y) is not the base: what chance alone matches. */
    private static final double[][] SHIFTS = {{0.5, 0.5}, {0.3125, 0.1875}, {0.1875, 0.6875}};
    /** The match at place must beat the best shifted match by this much: a smooth base (1.14's netherrack) matches any
     * texture of its colors by chance, a copy of it only at place. */
    static final double OVER_CHANCE = 1.5;

    /** @return whether the frame (w x f) was drawn on the base (w x f): enough of it, and not by chance */
    static boolean drawnOn(int[] frame, int[] base, int w, int f) {
        double at = match(frame, base);
        if (at < MATCH) {
            return false;
        }
        double chance = 0;
        for (double[] s : SHIFTS) {
            chance = Math.max(chance, match(frame, shifted(base, w, f, (int) (s[0] * w), (int) (s[1] * f))));
        }
        return at >= OVER_CHANCE * chance;
    }

    static int[] shifted(int[] px, int w, int f, int dx, int dy) {
        int[] out = new int[px.length];
        for (int y = 0; y < f; y++) {
            for (int x = 0; x < w; x++) {
                out[y * w + x] = px[((y + dy) % f) * w + (x + dx) % w];
            }
        }
        return out;
    }

    /**
     * @param img     the mod's texture (any size; animation frames stacked downward)
     * @param oldBase a base texture not in use now (1.12.2's, or the modern one)
     * @param newBase the base texture in use now
     * @return the texture on the new base, or null when it isn't drawn on the old one
     */
    @Nullable
    static BufferedImage repaint(BufferedImage img, BufferedImage oldBase, BufferedImage newBase) {
        int w = img.getWidth(), h = img.getHeight(), f = frame(img);
        if (w < 1 || f < 1 || w > 512) {
            return null;
        }
        int[] was = scaled(oldBase, w, f);
        int[] now = scaled(newBase, w, f);
        int[] first = img.getRGB(0, 0, w, Math.min(f, h), null, 0, w);
        if (first.length != was.length || !drawnOn(first, was, w, f)) {
            return null;
        }
        Set<Integer> shades = new LinkedHashSet<Integer>();
        for (int c : was) {
            if (opaque(c)) {
                shades.add(c & 0xFFFFFF);
            }
        }
        int[] oldMean = mean(was), newMean = mean(now);
        int[] shift = {newMean[0] - oldMean[0], newMean[1] - oldMean[1], newMean[2] - oldMean[2]};
        // A base at a higher resolution (a 32x resource pack's netherrack under a 16x mod texture) shows at its own:
        // the texture is enlarged by whole pixels, nearest, and the base's own pixels fill in where it shows.
        int k = scale(w, newBase.getWidth());
        int[] fine = k == 1 ? now : scaled(newBase, w * k, f * k);
        BufferedImage out = new BufferedImage(w * k, h * k, BufferedImage.TYPE_INT_ARGB);
        for (int y = 0; y < h * k; y++) {
            for (int x = 0; x < w * k; x++) {
                int local = (y / k % f) * w + x / k;
                int p = img.getRGB(x / k, y / k);
                int q = opaque(p) ? pixel(p, was[local], now[local], shades, shift) : p;
                if (k > 1 && opaque(p) && (q & 0xFFFFFF) == (now[local] & 0xFFFFFF)) {
                    q = (q & 0xFF000000) | (fine[(y % (f * k)) * w * k + x] & 0xFFFFFF);
                }
                out.setRGB(x, y, q);
            }
        }
        return out;
    }

    /** @return how many times a texture w wide is enlarged to show a base this wide at its own resolution (at most 512 wide) */
    static int scale(int w, int baseWidth) {
        if (baseWidth <= w || baseWidth % w != 0) {
            return 1;
        }
        return Math.min(baseWidth / w, Math.max(1, 512 / w));
    }

    private static int pixel(int p, int was, int now, Set<Integer> shades, int[] shift) {
        int alpha = p & 0xFF000000;
        int nearest = 255;
        for (int s : shades) {
            nearest = Math.min(nearest, distance(p, s));
        }
        if ((opaque(was) && distance(p, was) <= TOLERANCE) || nearest <= SHADE) {
            return alpha | (now & 0xFFFFFF);
        }
        if (nearest >= FAR) {
            return p;
        }
        double weight = nearest <= NEAR ? 1 : (FAR - nearest) / (double) (FAR - NEAR);
        int r = channel((p >> 16) & 255, shift[0] * weight);
        int g = channel((p >> 8) & 255, shift[1] * weight);
        int b = channel(p & 255, shift[2] * weight);
        return alpha | r << 16 | g << 8 | b;
    }

    private static int channel(int c, double d) {
        return Math.min(255, Math.max(0, (int) Math.round(c + d)));
    }
}
