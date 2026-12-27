package com.exiledradio.backportcore.client;

import java.awt.Color;
import java.awt.image.BufferedImage;
import java.util.List;

import javax.annotation.Nullable;

/**
 * The image work behind {@link EatingStages}: an item's eating or drinking stage, drawn from vanilla's picture of the
 * item, redrawn from a resource pack's picture of it. What the stage takes away from vanilla's picture is taken away
 * from the pack's, and what it adds in another color (an apple's flesh, a bottle's open rim) is added.
 */
public final class StagePainter {

    /** Hues further apart than this (of 1) are different materials: an apple's skin and its flesh. */
    private static final float HUE = 0.07F;
    /** Below this saturation a color has no hue to speak of. */
    private static final float GRAY = 0.12F;
    /** And brightnesses further apart than this: milk and the inside of its bucket. */
    private static final float LIGHT = 0.3F;

    private StagePainter() {
    }

    /** @return the look the stage was drawn from: the one of its size with the most pixels in common, or null */
    @Nullable
    public static BufferedImage drawnFrom(BufferedImage stage, List<BufferedImage> looks) {
        BufferedImage best = null;
        int most = 0;
        for (BufferedImage look : looks) {
            if (look.getWidth() != stage.getWidth() || look.getHeight() != stage.getHeight()) {
                continue;
            }
            int same = 0;
            for (int y = 0; y < stage.getHeight(); y++) {
                for (int x = 0; x < stage.getWidth(); x++) {
                    if (opaque(stage.getRGB(x, y)) && stage.getRGB(x, y) == look.getRGB(x, y)) {
                        same++;
                    }
                }
            }
            if (same > most) {
                most = same;
                best = look;
            }
        }
        return best;
    }

    /**
     * @param look  vanilla's picture of the whole item, which the stage was drawn from
     * @param stage the stage, of the same size
     * @param pack  the resource pack's picture of the whole item
     * @return the stage in the pack's look, of the pack's size; null when the sizes do not divide
     */
    @Nullable
    public static BufferedImage redraw(BufferedImage look, BufferedImage stage, BufferedImage pack) {
        int w = look.getWidth();
        int h = look.getHeight();
        if (stage.getWidth() != w || stage.getHeight() != h || pack.getWidth() % w != 0
                || pack.getHeight() != pack.getWidth() / w * h) {
            return null;
        }
        int scale = pack.getWidth() / w;
        BufferedImage out = new BufferedImage(pack.getWidth(), pack.getHeight(), BufferedImage.TYPE_INT_ARGB);
        for (int y = 0; y < h; y++) {
            for (int x = 0; x < w; x++) {
                int was = look.getRGB(x, y);
                int now = stage.getRGB(x, y);
                // A pack's item can reach past vanilla's outline: such a part goes with the nearest part of the item.
                boolean kept = opaque(now) || !opaque(was) && nearestKept(look, stage, x, y);
                if (!kept) {
                    continue;
                }
                boolean other = opaque(now) && opaque(was) && otherMaterial(was, now);
                for (int py = y * scale; py < (y + 1) * scale; py++) {
                    for (int px = x * scale; px < (x + 1) * scale; px++) {
                        int p = pack.getRGB(px, py);
                        out.setRGB(px, py, other && opaque(p) ? now : p);
                    }
                }
            }
        }
        return out;
    }

    private static boolean nearestKept(BufferedImage look, BufferedImage stage, int x, int y) {
        int best = Integer.MAX_VALUE;
        boolean kept = false;
        for (int ly = 0; ly < look.getHeight(); ly++) {
            for (int lx = 0; lx < look.getWidth(); lx++) {
                int d = (lx - x) * (lx - x) + (ly - y) * (ly - y);
                if (d <= best && opaque(look.getRGB(lx, ly))) {
                    boolean k = opaque(stage.getRGB(lx, ly));
                    // Between a part that stays and one that goes, it goes: nothing is left floating.
                    kept = d < best ? k : kept && k;
                    best = d;
                }
            }
        }
        return kept;
    }

    private static boolean otherMaterial(int a, int b) {
        if (a == b) {
            return false;
        }
        float[] ha = Color.RGBtoHSB(a >> 16 & 255, a >> 8 & 255, a & 255, null);
        float[] hb = Color.RGBtoHSB(b >> 16 & 255, b >> 8 & 255, b & 255, null);
        if (Math.abs(ha[2] - hb[2]) > LIGHT) {
            return true;
        }
        boolean ga = ha[1] < GRAY;
        boolean gb = hb[1] < GRAY;
        if (ga || gb) {
            return ga != gb;
        }
        float d = Math.abs(ha[0] - hb[0]);
        return Math.min(d, 1 - d) > HUE;
    }

    private static boolean opaque(int argb) {
        return argb >>> 24 > 25;
    }
}
