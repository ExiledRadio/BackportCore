package com.exiledradio.backportcore.render.client;

import com.exiledradio.backportcore.BackportCore;
import com.exiledradio.backportcore.asm.Asm;
import com.exiledradio.backportcore.presentation.Presentation;

import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.client.renderer.texture.TextureMap;
import net.minecraft.client.renderer.texture.TextureUtil;
import net.minecraftforge.fml.client.FMLClientHandler;
import net.minecraftforge.fml.relauncher.Side;
import net.minecraftforge.fml.relauncher.SideOnly;
import org.lwjgl.opengl.GLContext;

import java.util.Map;
import java.util.WeakHashMap;

/**
 * What patch P120 (docs/PATCHES.md) calls from {@code TextureMap}, {@code Stitcher} and {@code TextureAtlasSprite}:
 * with Anisotropic texture filtering on, each block atlas sprite gets a border of copies of its own edge texels, so
 * anisotropic samples that reach past a sprite's edge find the sprite's own colors, not its neighbor's. 1.12.2's
 * atlas packs sprites edge to edge; anisotropic filtering samples along the view direction, several texels each way,
 * at any mipmap level (0 included), and drew lines of the next sprite's colors along block edges.
 *
 * <p>The border is half the anisotropy (2x: 1, 4x: 2, 8x: 4 texels), then widened to fill the slot the stitcher
 * rounds every sprite up to anyway (a multiple of {@code 2^mipmap levels}), so mipmapping costs no extra space for
 * it. The sprite's own size, pixels and mipmaps stay as they are; only its place moves in by the border, and its
 * uploads (at stitching and every animation frame) send the bordered image, its mipmaps made from it. Off (filtering
 * None, OptiFine, no anisotropic extension, any of the four patch points missing): the atlas is 1.12.2's, byte for
 * byte. Changing the option rebuilds the atlas.
 */
@SideOnly(Side.CLIENT)
public final class AtlasPadding {

    /** The patch's four parts: all must be in place, or no sprite is padded. */
    private static final String[] PARTS = {"P120", "P120-holder", "P120-slots", "P120-anim"};

    /** The least border for the atlas being stitched, texels each side; 0 while stitching any other atlas, or off. */
    private static int border;
    /** The mipmap levels the stitcher rounds to. */
    private static int unit = 1;
    /** The border the block atlas was last stitched with: a change of option rebuilds it when this no longer fits. */
    private static int atlasBorder;
    private static boolean stitched;
    private static boolean logged;
    private static Boolean ready;

    /** Sprite to {left border, top border, padded width, padded height}: worked out by the stitcher's holder. */
    private static final Map<TextureAtlasSprite, int[]> PENDING = new WeakHashMap<TextureAtlasSprite, int[]>();
    /** The same, for sprites placed in by their border: these upload padded. */
    private static final Map<TextureAtlasSprite, int[]> PADDED = new WeakHashMap<TextureAtlasSprite, int[]>();

    private AtlasPadding() {
    }

    /** @return the border Anisotropic filtering needs now, texels each side; 0 when off */
    private static int wanted() {
        if (!Presentation.TEXTURE_FILTERING.isShown() || !"anisotropic".equals(Presentation.TEXTURE_FILTERING.get())
                || FMLClientHandler.instance().hasOptifine()) {
            return 0;
        }
        try {
            if (!GLContext.getCapabilities().GL_EXT_texture_filter_anisotropic) {
                return 0;
            }
        } catch (RuntimeException e) {
            return 0;
        }
        return Math.max(1, (1 << (int) Math.round(Presentation.MAX_ANISOTROPY.get())) / 2);
    }

    private static boolean ready() {
        if (ready == null) {
            boolean all = true;
            try {
                // The stitcher's classes load only once the first atlas is stitched; their patches must be known now.
                Class.forName("net.minecraft.client.renderer.texture.Stitcher", true, AtlasPadding.class.getClassLoader());
                Class.forName("net.minecraft.client.renderer.texture.Stitcher$Holder", true, AtlasPadding.class.getClassLoader());
            } catch (Throwable t) {
                all = false; // a stitcher that does not load is not patched
            }
            for (String part : PARTS) {
                all &= "applied".equals(Asm.state(part));
            }
            ready = all;
        }
        return ready;
    }

    /** At the head of {@code TextureMap.loadTextureAtlas}. */
    public static void atlasBegin(TextureMap map) {
        border = 0;
        Minecraft mc = Minecraft.getMinecraft();
        if (map != mc.getTextureMapBlocks()) {
            return;
        }
        PENDING.clear();
        PADDED.clear();
        stitched = true;
        logged = false;
        int want = wanted();
        border = want > 0 && ready() ? want : 0;
        atlasBorder = border;
        unit = 1 << Math.max(0, Math.min(mc.gameSettings.mipmapLevels, 4));
    }

    /** The width {@code Stitcher.Holder} places: the sprite's own, or with its border. */
    public static int paddedWidth(TextureAtlasSprite sprite) {
        int[] p = pad(sprite);
        return p == null ? sprite.getIconWidth() : p[2];
    }

    /** The height {@code Stitcher.Holder} places: the sprite's own, or with its border. */
    public static int paddedHeight(TextureAtlasSprite sprite) {
        int[] p = pad(sprite);
        return p == null ? sprite.getIconHeight() : p[3];
    }

    private static int[] pad(TextureAtlasSprite sprite) {
        if (border <= 0) {
            return null;
        }
        int[] p = PENDING.get(sprite);
        if (p == null) {
            int w = sprite.getIconWidth();
            int h = sprite.getIconHeight();
            if (w <= 0 || h <= 0) {
                return null;
            }
            int pw = roundUp(w + 2 * border);
            int ph = roundUp(h + 2 * border);
            p = new int[] {(pw - w) / 2, (ph - h) / 2, pw, ph};
            PENDING.put(sprite, p);
        }
        return p;
    }

    private static int roundUp(int size) {
        return (size + unit - 1) / unit * unit;
    }

    /** In place of {@code sprite.initSprite(...)} in {@code Stitcher.getStichSlots}: a padded sprite sits in by its border. */
    public static void slotSprite(TextureAtlasSprite sprite, int atlasWidth, int atlasHeight, int x, int y, boolean rotated) {
        int[] p = border > 0 ? PENDING.get(sprite) : null;
        if (p == null) {
            sprite.initSprite(atlasWidth, atlasHeight, x, y, rotated);
            return;
        }
        sprite.initSprite(atlasWidth, atlasHeight, x + p[0], y + p[1], rotated);
        PADDED.put(sprite, p);
        if (!logged) {
            logged = true;
            BackportCore.LOGGER.info("Anisotropic filtering: block atlas sprites padded {} texels each side (mipmap unit {}): atlas {}x{}",
                    border, unit, atlasWidth, atlasHeight);
        }
    }

    /**
     * In place of {@code TextureUtil.uploadTextureMipmap(data, width, height, x, y, blur, clamp)} where a sprite uploads
     * itself (stitching, animation frames): a padded sprite sends its image with the border, mipmaps made from it.
     */
    public static void atlasUpload(int[][] data, int width, int height, int x, int y, boolean blur, boolean clamp, TextureAtlasSprite sprite) {
        int[] p = sprite == null ? null : PADDED.get(sprite);
        if (p == null || data == null || data.length == 0 || data[0] == null || data[0].length != width * height
                || x < p[0] || y < p[1]) {
            TextureUtil.uploadTextureMipmap(data, width, height, x, y, blur, clamp);
            return;
        }
        int bx = p[0];
        int by = p[1];
        int pw = p[2];
        int ph = p[3];
        int[] src = data[0];
        int[] base = new int[pw * ph];
        for (int py = 0; py < ph; py++) {
            int sy = Math.min(Math.max(py - by, 0), height - 1) * width;
            int row = py * pw;
            for (int px = 0; px < pw; px++) {
                base[row + px] = src[sy + Math.min(Math.max(px - bx, 0), width - 1)];
            }
        }
        int levels = data.length - 1;
        int[][] mips;
        if (levels > 0) {
            int[][] in = new int[levels + 1][];
            in[0] = base;
            mips = TextureUtil.generateMipmapData(levels, pw, in);
        } else {
            mips = new int[][] {base};
        }
        TextureUtil.uploadTextureMipmap(mips, pw, ph, x - bx, y - by, blur, clamp);
    }

    /** Texture Filtering or Anisotropic Filtering changed: rebuild the block atlas when its border no longer fits. */
    public static void optionChanged() {
        Minecraft mc = Minecraft.getMinecraft();
        if (!stitched || mc.getTextureMapBlocks() == null || !ready()) {
            return;
        }
        int want = wanted();
        if (want != atlasBorder) {
            atlasBorder = want;
            mc.scheduleResourcesRefresh();
        }
    }
}
