import org.lwjgl.BufferUtils;
import org.lwjgl.stb.STBTTAlignedQuad;
import org.lwjgl.stb.STBTTPackContext;
import org.lwjgl.stb.STBTTPackRange;
import org.lwjgl.stb.STBTTPackedchar;
import org.lwjgl.stb.STBTruetype;

import java.awt.image.BufferedImage;
import java.nio.ByteBuffer;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;

/**
 * Makes assets/backportcore/textures/gui/start/monocraft.png and monocraft.txt from Monocraft.ttf (SIL OFL 1.1), with the
 * same stb_truetype calls as the loading window of Forge 1.20.1 and later, so LWJGL 2 needs no font renderer.
 * Run: java -cp "lwjgl.jar;lwjgl-stb.jar;(their natives)" MonocraftAtlas.java Monocraft.ttf outputFolder
 */
public class MonocraftAtlas {
    public static void main(String[] args) throws Exception {
        byte[] bytes = Files.readAllBytes(Paths.get(args[0]));
        ByteBuffer ttf = BufferUtils.createByteBuffer(bytes.length);
        ttf.put(bytes).flip();
        Path out = Paths.get(args[1]);
        int size = 24, w = 256, h = 128, count = 95;
        float[] ascent = new float[1], descent = new float[1], gap = new float[1];
        STBTruetype.stbtt_GetScaledFontVMetrics(ttf, 0, size, ascent, descent, gap);
        ByteBuffer bitmap = BufferUtils.createByteBuffer(w * h);
        STBTTPackedchar.Buffer chars = STBTTPackedchar.malloc(count);
        STBTTPackRange.Buffer ranges = STBTTPackRange.malloc(1);
        ranges.put(0, STBTTPackRange.malloc().set(size, 32, null, count, chars, (byte) 1, (byte) 1));
        STBTTPackContext pc = STBTTPackContext.malloc();
        STBTruetype.stbtt_PackBegin(pc, bitmap, w, h, 0, 1, 0L);
        STBTruetype.stbtt_PackSetOversampling(pc, 1, 1);
        STBTruetype.stbtt_PackSetSkipMissingCodepoints(pc, true);
        STBTruetype.stbtt_PackFontRanges(pc, ttf, 0, ranges);
        STBTruetype.stbtt_PackEnd(pc);
        BufferedImage img = new BufferedImage(w, h, BufferedImage.TYPE_INT_ARGB);
        for (int i = 0; i < w * h; i++) {
            img.setRGB(i % w, i / w, (bitmap.get(i) & 255) << 24 | 0xFFFFFF);
        }
        javax.imageio.ImageIO.write(img, "png", out.resolve("monocraft.png").toFile());
        StringBuilder text = new StringBuilder();
        text.append((int) (ascent[0] - descent[0] + gap[0])).append(' ').append((int) Math.floor(descent[0])).append('\n');
        STBTTAlignedQuad q = STBTTAlignedQuad.malloc();
        for (int i = 0; i < count; i++) {
            float[] x = {0F}, y = {size};
            STBTruetype.stbtt_GetPackedQuad(chars, w, h, i, x, y, q, true);
            text.append((int) x[0]).append(' ').append((int) q.x0()).append(' ').append((int) q.y0()).append(' ')
                    .append((int) q.x1()).append(' ').append((int) q.y1()).append(' ')
                    .append(Math.round(q.s0() * w)).append(' ').append(Math.round(q.t0() * h)).append(' ')
                    .append(Math.round(q.s1() * w)).append(' ').append(Math.round(q.t1() * h)).append('\n');
        }
        Files.write(out.resolve("monocraft.txt"), text.toString().getBytes("US-ASCII"));
    }
}
