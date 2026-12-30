package com.exiledradio.backportcore.client.modernpacks;

import java.awt.image.BufferedImage;
import java.io.FileNotFoundException;
import java.io.IOException;
import java.io.InputStream;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Collections;
import java.util.List;
import java.util.function.Function;

import javax.annotation.Nullable;
import javax.imageio.ImageIO;

import com.exiledradio.backportcore.BackportCore;
import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;

import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.client.renderer.texture.TextureUtil;
import net.minecraft.client.resources.IResource;
import net.minecraft.client.resources.IResourceManager;
import net.minecraft.client.resources.data.AnimationMetadataSection;
import net.minecraft.util.ResourceLocation;
import net.minecraftforge.fml.relauncher.Side;
import net.minecraftforge.fml.relauncher.SideOnly;

/**
 * A texture an item model of a later pack draws ({@link PackItems}), by today's name. Today's atlas takes an image of
 * any size; 1.12.2's wants a square with sides that are multiples of 16 for its mipmaps, so the image is padded to one, its
 * last row and column repeated, and the sprite's U and V count over the image alone. The picture is the top pack's that
 * has it, else 1.12.2's under its name for it, else a backport's.
 */
@SideOnly(Side.CLIENT)
final class PackSprite extends TextureAtlasSprite {

    final String ns;
    final String path;
    /** The image's size (a frame's, when animated); 0 when no pack nor the game has it. */
    int imageWidth;
    int imageHeight;
    /** Frame number and its ticks, in order; null when it does not move. */
    @Nullable
    private int[][] sequence;
    private boolean interpolate;
    @Nullable
    private int[][] blended;
    private int at;
    private int ticks;

    PackSprite(String ns, String path) {
        super(BackportCore.MOD_ID + ":packitem/" + ns + "/" + path);
        this.ns = ns;
        this.path = path;
    }

    boolean found() {
        return imageWidth > 0;
    }

    @Override
    public boolean hasCustomLoader(IResourceManager manager, ResourceLocation location) {
        return true;
    }

    @Override
    public Collection<ResourceLocation> getDependencies() {
        return Collections.emptyList();
    }

    @Override
    public boolean load(IResourceManager manager, ResourceLocation location, Function<ResourceLocation, TextureAtlasSprite> textures) {
        framesTextureData = new ArrayList<>();
        sequence = null;
        blended = null;
        imageWidth = 0;
        imageHeight = 0;
        at = 0;
        ticks = 0;
        try {
            read(manager);
        } catch (IOException | RuntimeException e) {
            BackportCore.LOGGER.warn("Modern item models: could not read texture {}:{} ({})", ns, path, e.toString());
            imageWidth = 0;
        }
        if (imageWidth == 0) {
            // The missing texture's checkers, as today.
            width = 16;
            height = 16;
            int[] px = new int[256];
            for (int i = 0; i < 256; i++) {
                px[i] = (i % 16 < 8) == (i / 16 < 8) ? 0xFF000000 : 0xFFF800F8;
            }
            framesTextureData.add(frame(px));
        }
        return false;
    }

    /** One place the picture may come from, with its {@code .mcmeta}. */
    private static final class Source {
        BufferedImage image;
        @Nullable
        JsonObject meta;
    }

    private void read(IResourceManager manager) throws IOException {
        Source s = fromPacks();
        if (s == null) {
            s = fromGame(manager);
        }
        if (s == null) {
            return;
        }
        BufferedImage img = s.image;
        int w = img.getWidth();
        int h = img.getHeight();
        JsonObject anim = s.meta != null && s.meta.has("animation") && s.meta.get("animation").isJsonObject()
                ? s.meta.getAsJsonObject("animation") : null;
        int fw = w;
        int fh = h;
        if (anim != null) {
            int side = Math.min(w, h);
            boolean hasW = anim.has("width");
            boolean hasH = anim.has("height");
            fw = hasW ? anim.get("width").getAsInt() : hasH ? w : side;
            fh = hasH ? anim.get("height").getAsInt() : hasW ? h : side;
            if (fw <= 0 || fh <= 0 || fw > w || fh > h) {
                throw new IOException("frame size " + fw + "x" + fh + " in an image of " + w + "x" + h);
            }
        }
        width = up(Math.max(fw, fh));
        height = width; // OptiFine's shaders make their mipmaps of square sprites alone, and crash on others
        int columns = w / fw;
        int frames = anim == null ? 1 : Math.max(1, columns * (h / fh));
        for (int f = 0; f < frames; f++) {
            int ox = f % columns * fw;
            int oy = f / columns * fh;
            int[] px = new int[width * height];
            int[] line = new int[fw];
            for (int y = 0; y < height; y++) {
                if (y < fh) {
                    img.getRGB(ox, oy + y, fw, 1, line, 0, fw);
                }
                for (int x = 0; x < width; x++) {
                    px[y * width + x] = line[Math.min(x, fw - 1)];
                }
            }
            framesTextureData.add(frame(px));
        }
        if (anim != null && frames > 0) {
            int time = anim.has("frametime") ? Math.max(1, anim.get("frametime").getAsInt()) : 1;
            interpolate = anim.has("interpolate") && anim.get("interpolate").getAsBoolean();
            List<int[]> list = new ArrayList<>();
            if (anim.has("frames")) {
                JsonArray a = anim.getAsJsonArray("frames");
                for (JsonElement e : a) {
                    int index = e.isJsonObject() ? e.getAsJsonObject().get("index").getAsInt() : e.getAsInt();
                    int t = e.isJsonObject() && e.getAsJsonObject().has("time") ? Math.max(1, e.getAsJsonObject().get("time").getAsInt()) : time;
                    if (index >= 0 && index < frames) {
                        list.add(new int[] {index, t});
                    }
                }
            } else {
                for (int i = 0; i < frames; i++) {
                    list.add(new int[] {i, time});
                }
            }
            if (list.size() > 1) {
                sequence = list.toArray(new int[0][]);
            } else if (list.size() == 1 && list.get(0)[0] != 0) {
                framesTextureData = new ArrayList<>(framesTextureData.subList(list.get(0)[0], list.get(0)[0] + 1));
            }
        }
        imageWidth = fw;
        imageHeight = fh;
    }

    private static int up(int n) {
        return (n + 15) / 16 * 16;
    }

    @Nullable
    private Source fromPacks() throws IOException {
        for (ModernPack p : ModernPacks.topDown()) {
            String f = p.find(ns, "textures/" + path + ".png");
            if (f != null) {
                Source s = new Source();
                s.image = p.image(f);
                String m = p.find(ns, "textures/" + path + ".png.mcmeta");
                if (m != null) {
                    try {
                        s.meta = p.json(m).getAsJsonObject();
                    } catch (IOException | RuntimeException e) {
                        BackportCore.LOGGER.warn("Modern item models: {} does not read ({})", m, e.toString());
                    }
                }
                return s;
            }
        }
        return null;
    }

    @Nullable
    private Source fromGame(IResourceManager manager) throws IOException {
        for (ResourceLocation l : gameNames(ns, path)) {
            try (IResource r = manager.getResource(l)) {
                Source s = new Source();
                try (InputStream in = r.getInputStream()) {
                    s.image = ImageIO.read(in);
                }
                if (s.image == null) {
                    continue;
                }
                s.image = PackImages.grayAsArgb(s.image);
                AnimationMetadataSection a = r.getMetadata("animation");
                if (a != null) {
                    s.meta = json(a);
                }
                return s;
            } catch (FileNotFoundException e) {
                // the next name
            }
        }
        return null;
    }

    /** @return whether a picked pack or the game has texture {@code ns:path} */
    static boolean exists(IResourceManager manager, String ns, String path) {
        for (ModernPack p : ModernPacks.topDown()) {
            if (p.find(ns, "textures/" + path + ".png") != null) {
                return true;
            }
        }
        for (ResourceLocation l : gameNames(ns, path)) {
            try (IResource r = manager.getResource(l)) {
                return true;
            } catch (IOException e) {
                // the next name
            }
        }
        return false;
    }

    /** @return where the game without later packs keeps today's texture: 1.12.2's name, then the backports' */
    private static List<ResourceLocation> gameNames(String ns, String path) {
        List<ResourceLocation> out = new ArrayList<>();
        if (ns.equals("minecraft")) {
            String legacy = PackNames.legacyTexture(path, PackNames.line(Integer.MAX_VALUE));
            if (legacy != null) {
                out.add(new ResourceLocation("minecraft", "textures/" + legacy + ".png"));
            }
        }
        out.add(new ResourceLocation(ns, "textures/" + path + ".png"));
        if (ns.equals("minecraft")) {
            out.addAll(BackportTextures.backportNames(path));
        }
        return out;
    }

    private static JsonObject json(AnimationMetadataSection a) {
        JsonObject anim = new JsonObject();
        anim.addProperty("frametime", a.getFrameTime());
        anim.addProperty("interpolate", a.isInterpolate());
        if (a.getFrameWidth() > 0) {
            anim.addProperty("width", a.getFrameWidth());
        }
        if (a.getFrameHeight() > 0) {
            anim.addProperty("height", a.getFrameHeight());
        }
        if (a.getFrameCount() > 0) {
            JsonArray frames = new JsonArray();
            for (int i = 0; i < a.getFrameCount(); i++) {
                JsonObject f = new JsonObject();
                f.addProperty("index", a.getFrameIndex(i));
                f.addProperty("time", a.getFrameTimeSingle(i));
                frames.add(f);
            }
            anim.add("frames", frames);
        }
        JsonObject out = new JsonObject();
        out.add("animation", anim);
        return out;
    }

    // ---- as the atlas reads it

    @Override
    public float getInterpolatedU(double u) {
        return super.getInterpolatedU(imageWidth == 0 ? u : u * imageWidth / width);
    }

    @Override
    public float getInterpolatedV(double v) {
        return super.getInterpolatedV(imageHeight == 0 ? v : v * imageHeight / height);
    }

    @Override
    public boolean hasAnimationMetadata() {
        return sequence != null;
    }

    @Override
    public void updateAnimation() {
        if (sequence == null) {
            return;
        }
        int was = sequence[at][0];
        if (++ticks >= sequence[at][1]) {
            ticks = 0;
            at = (at + 1) % sequence.length;
            if (sequence[at][0] != was || interpolate) {
                upload(getFrameTextureData(sequence[at][0]));
            }
        } else if (interpolate) {
            blend();
        }
    }

    /** A frame with room for every mipmap level, which 1.12.2 fills in afterwards. */
    private static int[][] frame(int[] px) {
        int[][] f = new int[16][];
        f[0] = px;
        return f;
    }

    private void upload(int[][] data) {
        TextureUtil.uploadTextureMipmap(data, width, height, originX, originY, false, false);
    }

    private void blend() {
        int[][] a = getFrameTextureData(sequence[at][0]);
        int[][] b = getFrameTextureData(sequence[(at + 1) % sequence.length][0]);
        if (a == b || a.length != b.length) {
            return;
        }
        float t = (float) ticks / sequence[at][1];
        if (blended == null || blended.length != a.length) {
            blended = new int[a.length][];
        }
        for (int m = 0; m < a.length; m++) {
            if (a[m] == null) {
                continue;
            }
            if (blended[m] == null || blended[m].length != a[m].length) {
                blended[m] = new int[a[m].length];
            }
            for (int i = 0; i < a[m].length; i++) {
                int p = a[m][i];
                int q = b[m][i];
                blended[m][i] = p & 0xFF000000 | mix(p >> 16 & 255, q >> 16 & 255, t) << 16 | mix(p >> 8 & 255, q >> 8 & 255, t) << 8
                        | mix(p & 255, q & 255, t);
            }
        }
        upload(blended);
    }

    private static int mix(int a, int b, float t) {
        return (int) (a + (b - a) * t);
    }

    /** @return whether texel (x, y) of the image shows in any frame (today's test for an item sprite's edge) */
    boolean opaque(int x, int y) {
        for (int i = 0; i < getFrameCount(); i++) {
            if ((getFrameTextureData(i)[0][y * width + x] >>> 24) != 0) {
                return true;
            }
        }
        return false;
    }
}
