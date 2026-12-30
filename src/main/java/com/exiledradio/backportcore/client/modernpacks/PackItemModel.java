package com.exiledradio.backportcore.client.modernpacks;

import java.lang.reflect.Method;
import java.nio.FloatBuffer;
import java.nio.IntBuffer;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

import javax.annotation.Nullable;
import javax.vecmath.Matrix4f;
import javax.vecmath.Point3f;

import org.apache.commons.lang3.tuple.Pair;
import org.lwjgl.BufferUtils;
import org.lwjgl.opengl.GL11;

import com.exiledradio.backportcore.BackportCore;
import com.exiledradio.backportcore.client.posteffect.CoreShaders;

import net.minecraft.block.state.IBlockState;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.BufferBuilder;
import net.minecraft.client.renderer.GlStateManager;
import net.minecraft.client.renderer.OpenGlHelper;
import net.minecraft.client.renderer.RenderItem;
import net.minecraft.client.renderer.Tessellator;
import net.minecraft.client.renderer.block.model.BakedQuad;
import net.minecraft.client.renderer.block.model.IBakedModel;
import net.minecraft.client.renderer.block.model.ItemCameraTransforms;
import net.minecraft.client.renderer.block.model.ItemCameraTransforms.TransformType;
import net.minecraft.client.renderer.block.model.ItemOverrideList;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.client.renderer.texture.TextureMap;
import net.minecraft.client.renderer.vertex.DefaultVertexFormats;
import net.minecraft.entity.EntityLivingBase;
import net.minecraft.init.Blocks;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.util.EnumFacing;
import net.minecraft.world.World;
import net.minecraftforge.client.ForgeHooksClient;
import net.minecraftforge.client.model.pipeline.LightUtil;
import net.minecraftforge.fml.relauncher.ReflectionHelper;
import net.minecraftforge.fml.relauncher.Side;
import net.minecraftforge.fml.relauncher.SideOnly;

/**
 * One stack's model, evaluated when it is known how it is shown (1.12.2 says so in {@code handlePerspective}), and what
 * draws it ({@link #draw}, from {@code RenderItem.renderItem}). It says it is a built-in renderer, so that a mod with a
 * faster way of its own for plain models (JEI's list) hands it to {@code RenderItem} as it does a chest.
 */
@SideOnly(Side.CLIENT)
public final class PackItemModel implements IBakedModel {

    private final PackItems.Definition definition;
    private final ItemStack stack;
    @Nullable
    private final World world;
    @Nullable
    private final EntityLivingBase holder;
    @Nullable
    private final TransformType type;
    @Nullable
    private List<PackItemNode.Layer> layers;
    @Nullable
    private Map<TransformType, PackItemModel> placed;

    PackItemModel(PackItems.Definition definition, ItemStack stack, @Nullable World world, @Nullable EntityLivingBase holder) {
        this(definition, stack, world, holder, null);
    }

    private PackItemModel(PackItems.Definition definition, ItemStack stack, @Nullable World world, @Nullable EntityLivingBase holder,
                          @Nullable TransformType type) {
        this.definition = definition;
        this.stack = stack;
        this.world = world;
        this.holder = holder;
        this.type = type;
    }

    private static String name(TransformType t) {
        switch (t) {
            case THIRD_PERSON_LEFT_HAND:
                return "thirdperson_lefthand";
            case THIRD_PERSON_RIGHT_HAND:
                return "thirdperson_righthand";
            case FIRST_PERSON_LEFT_HAND:
                return "firstperson_lefthand";
            case FIRST_PERSON_RIGHT_HAND:
                return "firstperson_righthand";
            case HEAD:
                return "head";
            case GUI:
                return "gui";
            case GROUND:
                return "ground";
            case FIXED:
                return "fixed";
            default:
                return "none";
        }
    }

    /** How it is shown: as asked, else as 1.12.2's callers ask: a menu gives no world, a dropped item no holder. */
    private TransformType shown() {
        return type != null ? type : world != null && holder == null ? TransformType.GROUND : TransformType.GUI;
    }

    private List<PackItemNode.Layer> layers() {
        if (layers == null) {
            List<PackItemNode.Layer> out = new ArrayList<>();
            TransformType t = shown();
            int seed = holder == null ? 0 : holder.getEntityId() + t.ordinal();
            try {
                definition.root.add(new PackItemNode.Context(stack, world != null ? world : holder != null ? holder.world : null, holder, name(t),
                        seed, 0), null, out);
            } catch (RuntimeException e) {
                complain("choose", e);
            }
            layers = out;
        }
        return layers;
    }

    List<String> describe() {
        List<String> out = new ArrayList<>();
        for (PackItemNode.Layer l : layers()) {
            StringBuilder b = new StringBuilder(l.geometry.name);
            if (l.tints != null) {
                for (int t : l.tints) {
                    b.append('*').append(Integer.toHexString(t & 0xFFFFFF));
                }
            }
            out.add(b.append(l.special != null ? "@" : "").toString());
        }
        return out;
    }

    private static final Set<String> SAID = new HashSet<>();

    private void complain(String what, RuntimeException e) {
        if (SAID.add(what + stack.getItem().getRegistryName())) {
            BackportCore.LOGGER.warn("Modern item models: could not {} the model of {}", what, stack, e);
        }
    }

    @Nullable
    private PackItemNode.Layer first() {
        List<PackItemNode.Layer> l = layers();
        return l.isEmpty() ? null : l.get(0);
    }

    // ---- IBakedModel

    @Override
    public Pair<? extends IBakedModel, Matrix4f> handlePerspective(TransformType t) {
        if (t == type) {
            return Pair.of(this, null);
        }
        if (placed == null) {
            placed = new HashMap<>();
        }
        PackItemModel m = placed.get(t);
        if (m == null) {
            m = new PackItemModel(definition, stack, world, holder, t);
            placed.put(t, m);
        }
        return Pair.of(m, null);
    }

    @Override
    public List<BakedQuad> getQuads(@Nullable IBlockState state, @Nullable EnumFacing side, long rand) {
        if (side != null) {
            return Collections.emptyList();
        }
        List<BakedQuad> out = new ArrayList<>();
        for (PackItemNode.Layer l : layers()) {
            if (l.geometry.kind == PackGeometry.Kind.QUADS && l.special == null) {
                for (PackGeometry.Quad q : l.geometry.quads()) {
                    out.add(q.quad);
                }
            }
        }
        return out;
    }

    @Override
    public boolean isAmbientOcclusion() {
        return false;
    }

    @Override
    public boolean isGui3d() {
        TransformType t = shown();
        if (t == type || type != null) {
            PackItemNode.Layer l = first();
            return l != null && (l.geometry.kind == PackGeometry.Kind.GAME ? game(l).isGui3d() : !l.geometry.front);
        }
        return ((PackItemModel) handlePerspective(t).getLeft()).isGui3d();
    }

    @Override
    public boolean isBuiltInRenderer() {
        return true;
    }

    @Override
    public TextureAtlasSprite getParticleTexture() {
        return particle(first());
    }

    private TextureAtlasSprite particle(@Nullable PackItemNode.Layer l) {
        if (l != null && l.geometry.kind == PackGeometry.Kind.GAME) {
            return game(l).getParticleTexture();
        }
        TextureAtlasSprite s = l == null ? null : l.geometry.particle();
        return s != null ? s : Minecraft.getMinecraft().getTextureMapBlocks().getMissingSprite();
    }

    /** Any of its parts' particle picture, as it lies on the ground. */
    TextureAtlasSprite crumb() {
        List<PackItemNode.Layer> l = ((PackItemModel) handlePerspective(TransformType.GROUND).getLeft()).layers();
        return particle(l.isEmpty() ? null : l.get((int) (Math.random() * l.size())));
    }

    @Override
    @SuppressWarnings("deprecation")
    public ItemCameraTransforms getItemCameraTransforms() {
        PackItemNode.Layer l = first();
        return l == null ? ItemCameraTransforms.DEFAULT : l.geometry.kind == PackGeometry.Kind.GAME ? game(l).getItemCameraTransforms()
                : l.geometry.transforms();
    }

    @Override
    public ItemOverrideList getOverrides() {
        return ItemOverrideList.NONE;
    }

    // ---- drawing

    /** The 1.12.2 model of a {@link PackGeometry.Kind#GAME} layer, its overrides asked about the stack in hand. */
    private IBakedModel game(PackItemNode.Layer l) {
        RenderItem r = Minecraft.getMinecraft().getRenderItem();
        IBakedModel m = r.getItemModelMesher().getItemModel(l.stack);
        ItemStack about = l.stack.getItem() == stack.getItem() ? stack : l.stack;
        if (about != stack && holder != null && holder.getActiveItemStack() == stack) {
            about = stack;
        }
        return m.getOverrides().handleItemState(m, about, world, holder);
    }

    /** Draws the stack where {@code RenderItem.renderItem} would: the middle of the item at the origin, not yet placed. */
    void draw() {
        Minecraft mc = Minecraft.getMinecraft();
        TransformType t = shown();
        String context = name(t);
        boolean cut = definition.cut && t == TransformType.GUI && type != null && overflows() && Scissor.push();
        try {
            for (PackItemNode.Layer l : layers()) {
                GlStateManager.pushMatrix();
                try {
                    layer(mc, l, t, context);
                } finally {
                    GlStateManager.popMatrix();
                }
            }
        } catch (RuntimeException e) {
            complain("draw", e);
        } finally {
            if (cut) {
                Scissor.pop();
            }
        }
    }

    private void layer(Minecraft mc, PackItemNode.Layer l, TransformType t, String context) {
        PackGeometry g = l.geometry;
        if (g.kind == PackGeometry.Kind.MISSING && l.special == null) {
            // The missing model is a cube of checkers, placed as any block.
            GlStateManager.translate(-0.5F, -0.5F, -0.5F);
            if (l.local != null) {
                ForgeHooksClient.multiplyCurrentGlMatrix(l.local);
            }
            GlStateManager.translate(0.5F, 0.5F, 0.5F);
            mc.getTextureManager().bindTexture(TextureMap.LOCATION_BLOCKS_TEXTURE);
            mc.getRenderItem().renderItem(new ItemStack(Blocks.STONE),
                    mc.getRenderItem().getItemModelMesher().getModelManager().getMissingModel());
            return;
        }
        if (g.kind == PackGeometry.Kind.GAME && l.special == null) {
            IBakedModel m = ForgeHooksClient.handleCameraTransforms(game(l), t, context.endsWith("lefthand"));
            if (l.local != null) {
                GlStateManager.translate(-0.5F, -0.5F, -0.5F);
                ForgeHooksClient.multiplyCurrentGlMatrix(l.local);
                GlStateManager.translate(0.5F, 0.5F, 0.5F);
            }
            ItemStack s = l.stack;
            if (s.getItem() != stack.getItem() && stack.hasTagCompound()) {
                s = s.copy();
                NBTTagCompound tag = stack.getTagCompound().copy();
                tag.removeTag("BCComponents");
                s.setTagCompound(tag);
            }
            mc.getTextureManager().bindTexture(TextureMap.LOCATION_BLOCKS_TEXTURE);
            mc.getRenderItem().renderItem(s, m);
            return;
        }
        Matrix4f place = g.kind == PackGeometry.Kind.MISSING || g.kind == PackGeometry.Kind.GAME ? PackGeometry.TO_CORNER : g.display(context);
        if (l.local != null) {
            place = new Matrix4f(place);
            place.mul(l.local);
        }
        ForgeHooksClient.multiplyCurrentGlMatrix(place);
        if (l.special != null || g.kind == PackGeometry.Kind.BUILTIN) {
            GlStateManager.color(1.0F, 1.0F, 1.0F, 1.0F);
            GlStateManager.enableRescaleNormal();
            if (l.special != null) {
                l.special.draw(stack);
            } else {
                PackItemSpecial.drawItem(l.stack, stack);
            }
            GlStateManager.color(1.0F, 1.0F, 1.0F, 1.0F);
            GlStateManager.enableBlend();
            mc.getTextureManager().bindTexture(TextureMap.LOCATION_BLOCKS_TEXTURE);
            return;
        }
        List<PackGeometry.Quad> quads = g.quads();
        if (quads.isEmpty()) {
            return;
        }
        // A mirrored model shows its faces' backs to 1.12.2's culling.
        boolean mirrored = place.determinant() < 0;
        if (mirrored) {
            GlStateManager.disableCull();
        }
        GlStateManager.enableNormalize();
        mc.getTextureManager().bindTexture(TextureMap.LOCATION_BLOCKS_TEXTURE);
        GlStateManager.color(1.0F, 1.0F, 1.0F, 1.0F);
        CoreShaders.begin(CoreShaders.ITEM);
        quads(mc, quads, l.tints);
        CoreShaders.end();
        if (stack.hasEffect()) {
            glint(mc, quads);
        }
        GlStateManager.disableNormalize();
        GlStateManager.enableRescaleNormal();
        if (mirrored) {
            GlStateManager.enableCull();
        }
    }

    private void quads(Minecraft mc, List<PackGeometry.Quad> quads, @Nullable int[] tints) {
        Tessellator tess = Tessellator.getInstance();
        BufferBuilder b = tess.getBuffer();
        int light = 0;
        b.begin(GL11.GL_QUADS, DefaultVertexFormats.ITEM);
        for (PackGeometry.Quad q : quads) {
            if (q.light != light) {
                lit(tess, light);
                light = q.light;
                b.begin(GL11.GL_QUADS, DefaultVertexFormats.ITEM);
            }
            int color = -1;
            int tint = q.quad.getTintIndex();
            if (tint >= 0) {
                color = tints == null ? mc.getItemColors().colorMultiplier(stack, tint) : tint < tints.length ? tints[tint] : -1;
            }
            LightUtil.renderQuadColor(b, q.quad, color | 0xFF000000);
        }
        lit(tess, light);
    }

    /** Draws what is collected, lit by at least {@code light} ({@code light_emission}). */
    private static void lit(Tessellator tess, int light) {
        if (light == 0) {
            tess.draw();
            return;
        }
        float x = OpenGlHelper.lastBrightnessX;
        float y = OpenGlHelper.lastBrightnessY;
        OpenGlHelper.setLightmapTextureCoords(OpenGlHelper.lightmapTexUnit, Math.max(x, light * 16F), y);
        tess.draw();
        OpenGlHelper.setLightmapTextureCoords(OpenGlHelper.lightmapTexUnit, x, y);
    }

    private static Method renderEffect;

    private static void glint(Minecraft mc, List<PackGeometry.Quad> quads) {
        try {
            if (renderEffect == null) {
                renderEffect = ReflectionHelper.findMethod(RenderItem.class, "renderEffect", "func_191966_a", IBakedModel.class);
            }
            renderEffect.invoke(mc.getRenderItem(), new Glint(quads));
        } catch (ReflectiveOperationException e) {
            throw new IllegalStateException(e);
        }
    }

    /** One layer's quads, for 1.12.2's glint. */
    private static final class Glint implements IBakedModel {
        private final List<BakedQuad> quads = new ArrayList<>();

        Glint(List<PackGeometry.Quad> from) {
            for (PackGeometry.Quad q : from) {
                quads.add(q.quad);
            }
        }

        @Override
        public List<BakedQuad> getQuads(@Nullable IBlockState state, @Nullable EnumFacing side, long rand) {
            return side == null ? quads : Collections.<BakedQuad>emptyList();
        }

        @Override
        public boolean isAmbientOcclusion() {
            return false;
        }

        @Override
        public boolean isGui3d() {
            return true;
        }

        @Override
        public boolean isBuiltInRenderer() {
            return false;
        }

        @Override
        public TextureAtlasSprite getParticleTexture() {
            return Minecraft.getMinecraft().getTextureMapBlocks().getMissingSprite();
        }

        @Override
        public ItemOverrideList getOverrides() {
            return ItemOverrideList.NONE;
        }
    }

    // ---- menus

    /** @return whether a menu's slot would not hold all of it */
    private boolean overflows() {
        for (PackItemNode.Layer l : layers()) {
            if (l.special != null || l.geometry.kind != PackGeometry.Kind.QUADS) {
                continue;
            }
            Matrix4f m = l.geometry.display("gui");
            if (l.local != null) {
                m = new Matrix4f(m);
                m.mul(l.local);
            }
            for (PackGeometry.Quad q : l.geometry.quads()) {
                int[] d = q.quad.getVertexData();
                for (int i = 0; i < 28; i += 7) {
                    Point3f p = new Point3f(Float.intBitsToFloat(d[i]), Float.intBitsToFloat(d[i + 1]), Float.intBitsToFloat(d[i + 2]));
                    m.transform(p);
                    if (Math.abs(p.x) > 0.501F || Math.abs(p.y) > 0.501F) {
                        return true;
                    }
                }
            }
        }
        return false;
    }

    /** Draws no further than the slot: today's menus draw an item into a square of its own. */
    private static final class Scissor {
        private static final FloatBuffer BUF = BufferUtils.createFloatBuffer(16);
        private static final IntBuffer PORT = BufferUtils.createIntBuffer(16);

        static boolean push() {
            float[] v = matrix(GL11.GL_MODELVIEW_MATRIX);
            float[] p = matrix(GL11.GL_PROJECTION_MATRIX);
            if (GL11.glIsEnabled(GL11.GL_SCISSOR_TEST)) {
                return false;
            }
            PORT.clear();
            GL11.glGetInteger(GL11.GL_VIEWPORT, PORT);
            float[] a = window(v, p, -0.5F, -0.5F);
            float[] b = window(v, p, 0.5F, 0.5F);
            int x0 = (int) Math.floor(Math.min(a[0], b[0]) + 0.01F);
            int y0 = (int) Math.floor(Math.min(a[1], b[1]) + 0.01F);
            int x1 = (int) Math.ceil(Math.max(a[0], b[0]) - 0.01F);
            int y1 = (int) Math.ceil(Math.max(a[1], b[1]) - 0.01F);
            if (x1 <= x0 || y1 <= y0) {
                return false;
            }
            GL11.glEnable(GL11.GL_SCISSOR_TEST);
            GL11.glScissor(x0, y0, x1 - x0, y1 - y0);
            return true;
        }

        static void pop() {
            GL11.glDisable(GL11.GL_SCISSOR_TEST);
        }

        private static float[] matrix(int which) {
            BUF.clear();
            GL11.glGetFloat(which, BUF);
            float[] f = new float[16];
            BUF.get(f);
            return f;
        }

        private static float[] window(float[] v, float[] p, float x, float y) {
            float[] e = new float[4];
            float[] c = new float[4];
            for (int i = 0; i < 4; i++) {
                e[i] = v[i] * x + v[4 + i] * y + v[12 + i];
            }
            for (int i = 0; i < 4; i++) {
                c[i] = p[i] * e[0] + p[4 + i] * e[1] + p[8 + i] * e[2] + p[12 + i] * e[3];
            }
            return new float[] {PORT.get(0) + (c[0] / c[3] + 1) / 2 * PORT.get(2), PORT.get(1) + (c[1] / c[3] + 1) / 2 * PORT.get(3)};
        }
    }
}
