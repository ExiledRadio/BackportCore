package com.exiledradio.backportcore.smithing.client;

import com.exiledradio.backportcore.BackportCore;
import com.exiledradio.backportcore.smithing.ArmorTrims;

import net.minecraft.client.Minecraft;
import net.minecraft.client.model.ModelBiped;
import net.minecraft.client.model.ModelRenderer;
import net.minecraft.client.renderer.GlStateManager;
import net.minecraft.client.renderer.BufferBuilder;
import net.minecraft.client.renderer.Tessellator;
import net.minecraft.client.renderer.vertex.DefaultVertexFormats;
import net.minecraft.client.model.ModelBox;
import net.minecraft.client.model.PositionTextureVertex;
import net.minecraft.client.model.TexturedQuad;
import net.minecraft.util.math.Vec3d;
import net.minecraft.client.renderer.texture.DynamicTexture;
import net.minecraft.entity.Entity;
import net.minecraft.item.ItemStack;
import net.minecraft.util.ResourceLocation;
import net.minecraftforge.fml.common.ObfuscationReflectionHelper;
import net.minecraftforge.fml.relauncher.Side;
import net.minecraftforge.fml.relauncher.SideOnly;
import org.lwjgl.opengl.GL11;

import javax.annotation.Nullable;
import java.awt.image.BufferedImage;
import java.io.IOException;
import java.lang.reflect.Field;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * Trims on Varied Commodities' skirts. A skirt is ten pleated segments around the waist, every one drawn with the same
 * 4 by 9 texels of the leggings texture (the leg's front), so a trim painted there would repeat ten times around. Each
 * pattern has a skirt picture of its own instead, the skirt unrolled: 40 by 9 texels, four for each segment, the front
 * in the middle, in the trim palette's key grays like the armor patterns
 * ({@code <pattern namespace>:textures/trims/models/skirt/<pattern>.png}, else the same path under
 * {@code backportcore}). The skirt is drawn again as the skirt's own model draws it, each segment's texture coordinates
 * moved onto its slice of the picture. A pattern with no skirt picture draws nothing on a skirt.
 */
@SideOnly(Side.CLIENT)
final class SkirtTrim {

    static final String MODEL = "noppes.vc.client.ModelSkirtArmor";
    /** Segments around the skirt, and texels of the picture for each. */
    static final int SEGMENTS = 10, SLICE = 4, WIDTH = SEGMENTS * SLICE, HEIGHT = 9;
    /** The leggings texture's texels the segments are drawn with: u 4 to 8, v 20 to 29 of 64 by 32. */
    private static final float U0 = 4.0F, V0 = 20.0F;
    /**
     * Which slice of the picture each segment draws (the skirt model draws segment 0 first). Seen from the front, the
     * segments run right to left as they are drawn and the edge between segments 2 and 3 is the front middle; so
     * segment i takes slice 7 - i: the picture's middle (slices 4 and 5 meeting) is the front, read left to right, and
     * its two ends meet at the back.
     */
    private static final int[] SLICE_OF = new int[SEGMENTS];
    /** Columns the picture is turned by before drawing (see {@link #rolled}). */
    static final int ROLL = 2;

    static {
        for (int i = 0; i < SEGMENTS; i++) {
            SLICE_OF[i] = Math.floorMod(7 - i, SEGMENTS);
        }
    }

    private static final Map<String, ResourceLocation> BAKED = new HashMap<String, ResourceLocation>();
    private static final List<ResourceLocation> MADE = new ArrayList<ResourceLocation>();
    private static int made;
    private static boolean failed;
    @Nullable
    private static Field shape, moBends;

    private SkirtTrim() {
    }

    static void reset() {
        for (ResourceLocation id : MADE) {
            Minecraft.getMinecraft().getTextureManager().deleteTexture(id);
        }
        MADE.clear();
        BAKED.clear();
        failed = false;
    }

    static boolean is(ModelBiped model) {
        for (Class<?> c = model.getClass(); c != null && c != ModelBiped.class; c = c.getSuperclass()) {
            if (MODEL.equals(c.getName())) {
                return true;
            }
        }
        return false;
    }

    /**
     * Draws the trim on a skirt, as {@code ModelSkirtArmor.render} draws the skirt.
     * @return false when it cannot (the caller then goes on as for any other model)
     */
    static boolean draw(ModelBiped skirt, Entity entity, ItemStack stack, ArmorTrims.Trim trim, float limbSwing,
                        float limbSwingAmount, float ageInTicks, float netHeadYaw, float headPitch, float scale) {
        if (failed) {
            return false;
        }
        ModelRenderer pleat;
        boolean bends;
        try {
            if (shape == null) {
                Class<?> c = skirt.getClass();
                while (!MODEL.equals(c.getName())) {
                    c = c.getSuperclass();
                }
                shape = c.getDeclaredField("Shape1");
                shape.setAccessible(true);
                moBends = c.getDeclaredField("moBends");
                moBends.setAccessible(true);
            }
            pleat = (ModelRenderer) shape.get(skirt);
            bends = moBends.getBoolean(skirt);
        } catch (ReflectiveOperationException | RuntimeException e) {
            failed = true;
            BackportCore.LOGGER.warn("Armor trims: cannot read Varied Commodities' skirt model; skirts take trims as other armor does.", e);
            return false;
        }
        ResourceLocation baked = baked(trim, stack);
        if (baked == null) {
            // No skirt picture for this pattern: nothing rather than the leggings pattern cut into strips.
            return true;
        }
        Minecraft.getMinecraft().getTextureManager().bindTexture(baked);
        GlStateManager.color(1.0F, 1.0F, 1.0F, 1.0F);
        GlStateManager.enablePolygonOffset();
        GlStateManager.doPolygonOffset(-1.0F, -10.0F);
        GlStateManager.pushMatrix();
        try {
            skirt.setRotationAngles(limbSwing, limbSwingAmount, ageInTicks, netHeadYaw, headPitch, scale, entity);
            if (entity.isSneaking()) {
                GlStateManager.translate(0.0D, 0.2D, -0.2D);
                if (!bends) {
                    GlStateManager.translate(0.0D, -0.1D, 0.35D);
                }
                GlStateManager.rotate(12.0F, 1.0F, 0.0F, 0.0F);
            }
            GlStateManager.scale(2.1F, 1.04F, 2.1F);
            for (int i = 0; i < SEGMENTS; i++) {
                GlStateManager.rotate(36.0F, 0.0F, 1.0F, 0.0F);
                piece(pleat, scale, SLICE_OF[i], skirt.textureWidth, skirt.textureHeight);
            }
        } catch (ReflectiveOperationException | RuntimeException e) {
            failed = true;
            BackportCore.LOGGER.warn("Armor trims: cannot draw on Varied Commodities' skirt; skirts take trims as other armor does.", e);
        } finally {
            GlStateManager.popMatrix();
            GlStateManager.doPolygonOffset(0.0F, 0.0F);
            GlStateManager.disablePolygonOffset();
        }
        return true;
    }

    /**
     * {@code ModelRenderer.render} for one segment, its quads drawn with their texture coordinates moved from the
     * leggings texels onto one slice of the picture: u' = (u * width - U0 + slice * SLICE) / WIDTH,
     * v' = (v * height - V0) / HEIGHT.
     */
    private static void piece(ModelRenderer r, float scale, int slice, int texWidth, int texHeight)
            throws ReflectiveOperationException {
        if (r.isHidden || !r.showModel) {
            return;
        }
        GlStateManager.pushMatrix();
        GlStateManager.translate(r.offsetX, r.offsetY, r.offsetZ);
        GlStateManager.translate(r.rotationPointX * scale, r.rotationPointY * scale, r.rotationPointZ * scale);
        if (r.rotateAngleZ != 0.0F) {
            GlStateManager.rotate(r.rotateAngleZ * (180F / (float) Math.PI), 0.0F, 0.0F, 1.0F);
        }
        if (r.rotateAngleY != 0.0F) {
            GlStateManager.rotate(r.rotateAngleY * (180F / (float) Math.PI), 0.0F, 1.0F, 0.0F);
        }
        if (r.rotateAngleX != 0.0F) {
            GlStateManager.rotate(r.rotateAngleX * (180F / (float) Math.PI), 1.0F, 0.0F, 0.0F);
        }
        Tessellator tess = Tessellator.getInstance();
        BufferBuilder buf = tess.getBuffer();
        for (ModelBox box : r.cubeList) {
            for (TexturedQuad q : quads(box)) {
                PositionTextureVertex[] v = q.vertexPositions;
                Vec3d a = v[1].vector3D.subtractReverse(v[0].vector3D);
                Vec3d b = v[1].vector3D.subtractReverse(v[2].vector3D);
                Vec3d n = b.crossProduct(a).normalize();
                buf.begin(GL11.GL_QUADS, DefaultVertexFormats.OLDMODEL_POSITION_TEX_NORMAL);
                for (PositionTextureVertex p : v) {
                    double u = (p.texturePositionX * texWidth - U0 + slice * SLICE) / WIDTH;
                    double t = (p.texturePositionY * texHeight - V0) / HEIGHT;
                    buf.pos(p.vector3D.x * scale, p.vector3D.y * scale, p.vector3D.z * scale).tex(u, t)
                            .normal((float) n.x, (float) n.y, (float) n.z).endVertex();
                }
                tess.draw();
            }
        }
        if (r.childModels != null) {
            for (ModelRenderer c : r.childModels) {
                piece(c, scale, slice, texWidth, texHeight);
            }
        }
        GlStateManager.popMatrix();
    }

    private static final Map<Class<?>, Field> QUAD = new HashMap<Class<?>, Field>();

    /** A box's quads: the skirt's planes keep theirs in a field of their own ({@code quad}). */
    private static TexturedQuad[] quads(ModelBox box) throws ReflectiveOperationException {
        Class<?> c = box.getClass();
        Field f = QUAD.get(c);
        if (f == null && !QUAD.containsKey(c)) {
            try {
                f = c.getDeclaredField("quad");
                f.setAccessible(true);
            } catch (NoSuchFieldException e) {
                f = null;
            }
            QUAD.put(c, f);
        }
        if (f != null) {
            TexturedQuad q = (TexturedQuad) f.get(box);
            return q == null ? new TexturedQuad[0] : new TexturedQuad[]{q};
        }
        if (boxQuads == null) {
            boxQuads = ObfuscationReflectionHelper.findField(ModelBox.class, "field_78254_i");
        }
        return (TexturedQuad[]) boxQuads.get(box);
    }

    @Nullable
    private static Field boxQuads;

    /** The pattern's skirt picture in the material's colors, made once; null when the pattern has none. */
    @Nullable
    private static ResourceLocation baked(ArmorTrims.Trim trim, ItemStack stack) {
        ResourceLocation palette = trim.material.paletteFor(stack);
        String key = trim.pattern.assetId + "|" + palette;
        if (BAKED.containsKey(key)) {
            return BAKED.get(key);
        }
        BufferedImage img = null;
        for (ResourceLocation source : sources(trim.pattern)) {
            try {
                img = Palettes.permute(Minecraft.getMinecraft().getResourceManager(), source, palette);
                break;
            } catch (IOException e) {
                // The next place, or none.
            }
        }
        ResourceLocation id = null;
        if (img != null) {
            id = new ResourceLocation(BackportCore.MOD_ID, "trims/skirt/" + (made++));
            Minecraft.getMinecraft().getTextureManager().loadTexture(id, new DynamicTexture(rolled(img)));
            MADE.add(id);
        }
        BAKED.put(key, id);
        return id;
    }

    /**
     * The picture turned {@link #ROLL} columns, so that its middle lands on the skirt's front middle: the segments
     * overlap, and the one seen square from the front shows its slice from about two texels in.
     */
    private static BufferedImage rolled(BufferedImage img) {
        int w = img.getWidth(), h = img.getHeight();
        int roll = ROLL * w / WIDTH;
        BufferedImage out = new BufferedImage(w, h, BufferedImage.TYPE_INT_ARGB);
        for (int x = 0; x < w; x++) {
            for (int y = 0; y < h; y++) {
                out.setRGB(x, y, img.getRGB(Math.floorMod(x + roll, w), y));
            }
        }
        return out;
    }

    static ResourceLocation[] sources(ArmorTrims.Pattern pattern) {
        String path = "textures/trims/models/skirt/" + pattern.assetId.getPath() + ".png";
        return new ResourceLocation[]{new ResourceLocation(pattern.assetId.getNamespace(), path),
                new ResourceLocation(BackportCore.MOD_ID, path)};
    }
}
