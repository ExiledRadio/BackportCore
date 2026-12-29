package com.exiledradio.backportcore.client.modernpacks;

import org.apache.commons.io.IOUtils;

import java.awt.Graphics2D;
import java.awt.color.ColorSpace;
import java.awt.image.BufferedImage;
import java.awt.image.Raster;
import java.io.BufferedInputStream;
import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.nio.ByteBuffer;
import java.nio.charset.StandardCharsets;

import javax.imageio.ImageIO;

import net.minecraftforge.fml.relauncher.Side;
import net.minecraftforge.fml.relauncher.SideOnly;

/**
 * Reads and writes a pack's images the way today's game does, where Java 8 and 1.12.2 read them differently.
 */
@SideOnly(Side.CLIENT)
final class PackImages {

    /** Where a PNG keeps its color type, in the IHDR chunk every PNG starts with, and how much has to be read to see it. */
    private static final int COLOR_TYPE = 25;
    private static final int HEADER_LENGTH = 26;
    /** PNG color types. */
    private static final int GRAY = 0, RGB = 2, GRAY_ALPHA = 4;

    private PackImages() {
    }

    /**
     * An image as today's game reads it: gray as stored ({@link #grayAsArgb}), and the one gray or color a PNG without
     * alpha names as clear ({@code tRNS}) clear. Java 8 and 1.12.2 draw that color; vanilla's armor since 1.21.2 is
     * saved so.
     */
    static BufferedImage read(byte[] png, String file) throws IOException {
        BufferedImage img = ImageIO.read(new ByteArrayInputStream(png));
        if (img == null) {
            throw new IOException("not an image: " + file);
        }
        BufferedImage out = grayAsArgb(img);
        int key = clearColorAt(png);
        Raster r = img.getRaster();
        int bands = png.length > COLOR_TYPE && png[COLOR_TYPE] == RGB ? 3 : 1;
        if (key < 0 || img.getColorModel().hasAlpha() || r.getNumBands() != bands) {
            return out;
        }
        BufferedImage clear = new BufferedImage(img.getWidth(), img.getHeight(), BufferedImage.TYPE_INT_ARGB);
        for (int y = 0; y < img.getHeight(); y++) {
            for (int x = 0; x < img.getWidth(); x++) {
                boolean same = true;
                for (int b = 0; b < bands; b++) {
                    same &= r.getSample(x, y, b) == ((png[key + b * 2] & 255) << 8 | png[key + b * 2 + 1] & 255);
                }
                clear.setRGB(x, y, same ? 0 : out.getRGB(x, y));
            }
        }
        return clear;
    }

    /**
     * A grayscale image (PNG color type 0 or 4, as Faithful's stone) as ARGB with its stored gray values. ImageIO reads
     * such a PNG into a linear gray color space, and every conversion to RGB (getRGB, drawImage, 1.12.2's own
     * TextureUtil) brightens it as if linear light: gray 124 comes out about 185. Today's game takes the stored value,
     * so the pack's stone matched its ores there and was far whiter here. Any other image is returned as it is.
     */
    static BufferedImage grayAsArgb(BufferedImage img) {
        if (img.getColorModel().getColorSpace().getType() != ColorSpace.TYPE_GRAY) {
            return img;
        }
        Raster r = img.getRaster();
        int bands = r.getNumBands();
        int max0 = (1 << r.getSampleModel().getSampleSize(0)) - 1;
        int max1 = bands > 1 ? (1 << r.getSampleModel().getSampleSize(1)) - 1 : 1;
        BufferedImage out = new BufferedImage(img.getWidth(), img.getHeight(), BufferedImage.TYPE_INT_ARGB);
        for (int y = 0; y < img.getHeight(); y++) {
            for (int x = 0; x < img.getWidth(); x++) {
                int g = r.getSample(x, y, 0) * 255 / max0;
                int a = bands > 1 ? r.getSample(x, y, 1) * 255 / max1 : 255;
                out.setRGB(x, y, a << 24 | g << 16 | g << 8 | g);
            }
        }
        return out;
    }

    /** A PNG as it is stored, or as ARGB when it is grayscale or names a clear color ({@link #read}). */
    static InputStream readable(InputStream stored, String file) throws IOException {
        BufferedInputStream in = new BufferedInputStream(stored);
        byte[] head = new byte[HEADER_LENGTH];
        in.mark(head.length);
        int n = IOUtils.read(in, head);
        in.reset();
        if (!isPng(head, n) || head[COLOR_TYPE] != GRAY && head[COLOR_TYPE] != RGB && head[COLOR_TYPE] != GRAY_ALPHA) {
            return in;
        }
        try {
            byte[] all = IOUtils.toByteArray(in);
            return head[COLOR_TYPE] == RGB && clearColorAt(all) < 0 ? new ByteArrayInputStream(all) : toPng(read(all, file));
        } finally {
            in.close();
        }
    }

    /** A pattern mask made white with its opacity in alpha (1.15 on), as 1.12.2's gray one reading it from red. */
    static BufferedImage patternMask(BufferedImage in) {
        BufferedImage out = new BufferedImage(in.getWidth(), in.getHeight(), BufferedImage.TYPE_INT_ARGB);
        for (int y = 0; y < in.getHeight(); y++) {
            for (int x = 0; x < in.getWidth(); x++) {
                int a = in.getRGB(x, y) >>> 24;
                out.setRGB(x, y, a == 0 ? 0 : 0xFF000000 | a << 16 | a << 8 | a);
            }
        }
        return out;
    }

    /** The image drawn into one of type ARGB. */
    static BufferedImage asArgb(BufferedImage in) {
        BufferedImage out = new BufferedImage(in.getWidth(), in.getHeight(), BufferedImage.TYPE_INT_ARGB);
        out.getGraphics().drawImage(in, 0, 0, null);
        return out;
    }

    /** The image at the top left of a square one. */
    static BufferedImage paddedSquare(BufferedImage img) {
        int n = Math.max(img.getWidth(), img.getHeight());
        BufferedImage out = new BufferedImage(n, n, BufferedImage.TYPE_INT_ARGB);
        Graphics2D g = out.createGraphics();
        g.drawImage(img, 0, 0, null);
        g.dispose();
        return out;
    }

    static InputStream toPng(BufferedImage img) throws IOException {
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        ImageIO.write(img, "png", out);
        return new ByteArrayInputStream(out.toByteArray());
    }

    /** @return where the clear color of a PNG of color type 0 or 2 is, or -1 */
    private static int clearColorAt(byte[] png) {
        if (!isPng(png, png.length) || png[COLOR_TYPE] != GRAY && png[COLOR_TYPE] != RGB) {
            return -1;
        }
        for (int i = 8; i + 12 <= png.length;) {
            int length = ByteBuffer.wrap(png, i, 4).getInt();
            String type = new String(png, i + 4, 4, StandardCharsets.ISO_8859_1);
            if (type.equals("tRNS")) {
                return length >= (png[COLOR_TYPE] == RGB ? 6 : 2) && i + 8 + length <= png.length ? i + 8 : -1;
            }
            if (length < 0 || length > png.length || type.equals("IDAT")) {
                return -1;
            }
            i += 12 + length;
        }
        return -1;
    }

    /** @return whether the first {@code n} bytes are the start of a PNG, up to its color type */
    private static boolean isPng(byte[] head, int n) {
        return n >= HEADER_LENGTH && head[1] == 'P' && head[2] == 'N' && head[3] == 'G' && head[12] == 'I' && head[13] == 'H'
                && head[14] == 'D' && head[15] == 'R';
    }
}
