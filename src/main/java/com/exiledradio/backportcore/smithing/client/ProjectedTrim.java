package com.exiledradio.backportcore.smithing.client;

import com.exiledradio.backportcore.BackportCore;
import com.exiledradio.backportcore.smithing.ArmorTrims;

import net.minecraft.client.Minecraft;
import net.minecraft.client.model.ModelBiped;
import net.minecraft.client.model.ModelBox;
import net.minecraft.client.model.ModelRenderer;
import net.minecraft.client.model.PositionTextureVertex;
import net.minecraft.client.model.TexturedQuad;
import net.minecraft.client.renderer.BufferBuilder;
import net.minecraft.client.renderer.GlStateManager;
import net.minecraft.client.renderer.Tessellator;
import net.minecraft.client.renderer.vertex.DefaultVertexFormats;
import net.minecraft.client.resources.IResource;
import net.minecraft.entity.Entity;
import net.minecraft.inventory.EntityEquipmentSlot;
import net.minecraft.item.ItemArmor;
import net.minecraft.item.ItemStack;
import net.minecraft.util.ResourceLocation;
import net.minecraft.util.math.Vec3d;
import net.minecraftforge.client.ForgeHooksClient;
import net.minecraftforge.fml.common.ObfuscationReflectionHelper;
import net.minecraftforge.fml.relauncher.Side;
import net.minecraftforge.fml.relauncher.SideOnly;

import javax.annotation.Nullable;
import javax.imageio.ImageIO;
import java.awt.image.BufferedImage;
import java.io.InputStream;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.WeakHashMap;

/**
 * Trims on Modded Armor, on armor that draws its own model: the trim painted onto that model's own faces. Each face of
 * a box that takes the trim is cut into cells; a ray from the middle of the body part's vanilla armor box through a
 * cell's middle finds the point of vanilla's armor box behind it, and that point's texel of the trim (vanilla's own
 * layout for the head, body, arms and legs) colors the cell. So the pattern lies where vanilla's would, on the armor's
 * own surfaces, with no shell around them.
 *
 * <p>Which surfaces take it ({@link TrimModelRules}): only where the armor itself is drawn (the armor texture is opaque
 * under the cell: a hat's invisible head box takes nothing), on the boxes of the body parts themselves, not on what
 * hangs from them (horns, teeth, spikes, fins, crests), and never on a flat plane (a tassel, a cape). A model's rules
 * add or remove boxes by name.
 *
 * <p>Cells are built once per renderer, pattern and armor texture and kept (they do not depend on the pose); each
 * frame they are drawn with the model's own part transforms, as {@code ModelBiped.render} draws its parts.
 */
@SideOnly(Side.CLIENT)
final class ProjectedTrim {

    /** A cell's side, in model pixels: half a texel of vanilla's armor. */
    private static final float CELL = 0.5F;
    /** How far a cell sits off its face, in model pixels, against z-fighting with the face. */
    private static final float LIFT = 0.02F;
    /** A box thinner than this (model pixels) on any side is a flat plane. */
    private static final float FLAT = 0.01F;

    private enum Part { HEAD, BODY, RIGHT_ARM, LEFT_ARM, RIGHT_LEG, LEFT_LEG }

    /** Each renderer's cells: by pattern, armor texture and part, {x, y, z, u, v, nx, ny, nz} per vertex, 4 per cell. */
    private static final Map<ModelRenderer, Map<String, float[]>> CELLS = new WeakHashMap<ModelRenderer, Map<String, float[]>>();
    private static final Map<ResourceLocation, BufferedImage> IMAGES = new HashMap<ResourceLocation, BufferedImage>();
    /** Each child renderer's chain from its top part (the top part first). */
    private static final Map<ModelRenderer, List<ModelRenderer>> PARENTS = new WeakHashMap<ModelRenderer, List<ModelRenderer>>();
    /** Each model's renderers by name: its fields, and the body parts by their rule names. */
    private static final Map<ModelBiped, Map<ModelRenderer, String>> NAMES = new WeakHashMap<ModelBiped, Map<ModelRenderer, String>>();
    /** Vanilla's armor boxes: index 0 at 1.0 (helmet, chestplate, boots), 1 at 0.5 (leggings), by part. */
    private static ModelBox[][] vanilla;
    private static boolean failed;

    private ProjectedTrim() {
    }

    /** Forgets the cells, images and rules, for a resource reload. */
    static void reset() {
        CELLS.clear();
        IMAGES.clear();
        PARENTS.clear();
        NAMES.clear();
        BOUND.clear();
        LOOKED.clear();
        REPORTED.clear();
        TrimModelRules.reset();
        failed = false;
    }

    /** What one draw needs while it builds cells. */
    private static final class Job {
        BufferedImage pattern;
        BufferedImage armor;
        boolean leggings;
        TrimModelRules.Rules rules;
        Map<ModelRenderer, String> names;
        String key;
        /** Set on a piece's first draw: what to log once its cells are counted. */
        @Nullable
        String report;
        int cells;
    }

    private static final java.util.Set<String> REPORTED = new java.util.HashSet<String>();

    /**
     * Draws the trim on the model the armor just drew with: its pose is still set. @return false when it cannot (the
     * caller then draws the trim on vanilla's shape instead)
     */
    static boolean draw(ModelBiped model, Entity entity, ItemStack stack, EntityEquipmentSlot slot, ArmorTrims.Trim trim,
                        ResourceLocation texture, float scale) {
        if (failed) {
            return false;
        }
        Job job = new Job();
        job.leggings = slot == EntityEquipmentSlot.LEGS;
        ResourceLocation patternId = trim.pattern.texture(job.leggings);
        job.pattern = image(patternId);
        if (job.pattern == null) {
            return false;
        }
        ResourceLocation armorId = BOUND.get(boundKey(stack, slot));
        if (armorId == null) {
            armorId = armorTexture(entity, stack, slot);
        }
        job.armor = armorId == null ? null : image(armorId);
        job.rules = TrimModelRules.forModel(model.getClass());
        job.names = names(model);
        job.key = patternId + "|" + armorId + (job.leggings ? "|1" : "|0");
        job.report = REPORTED.add(boundKey(stack, slot)) ? boundKey(stack, slot) + " over " + armorId
                + (job.armor == null ? " (unread: no mask)" : "") : null;
        try {
            Minecraft.getMinecraft().getTextureManager().bindTexture(texture);
            GlStateManager.color(1.0F, 1.0F, 1.0F, 1.0F);
            GlStateManager.enablePolygonOffset();
            GlStateManager.doPolygonOffset(-1.0F, -10.0F);
            GlStateManager.pushMatrix();
            for (ModelRenderer top : new ModelRenderer[] {model.bipedHead, model.bipedHeadwear, model.bipedBody,
                    model.bipedRightArm, model.bipedLeftArm, model.bipedRightLeg, model.bipedLeftLeg}) {
                chains(top);
            }
            if (model.isChild) {
                GlStateManager.scale(0.75F, 0.75F, 0.75F);
                GlStateManager.translate(0.0F, 16.0F * scale, 0.0F);
                part(model.bipedHead, Part.HEAD, job, scale, true);
                GlStateManager.popMatrix();
                GlStateManager.pushMatrix();
                GlStateManager.scale(0.5F, 0.5F, 0.5F);
                GlStateManager.translate(0.0F, 24.0F * scale, 0.0F);
            } else {
                if (entity.isSneaking()) {
                    GlStateManager.translate(0.0F, 0.2F, 0.0F);
                }
                part(model.bipedHead, Part.HEAD, job, scale, true);
            }
            part(model.bipedBody, Part.BODY, job, scale, true);
            part(model.bipedRightArm, Part.RIGHT_ARM, job, scale, true);
            part(model.bipedLeftArm, Part.LEFT_ARM, job, scale, true);
            part(model.bipedRightLeg, Part.RIGHT_LEG, job, scale, true);
            part(model.bipedLeftLeg, Part.LEFT_LEG, job, scale, true);
            part(model.bipedHeadwear, Part.HEAD, job, scale, true);
            GlStateManager.popMatrix();
            if (job.report != null) {
                BackportCore.LOGGER.debug("Armor trims: {} on {}: {} cells; parts shown: head {} body {} arms {}/{} legs {}/{}", job.report,
                        model.getClass().getSimpleName(), job.cells / 32, model.bipedHead.showModel, model.bipedBody.showModel,
                        model.bipedRightArm.showModel, model.bipedLeftArm.showModel, model.bipedRightLeg.showModel, model.bipedLeftLeg.showModel);
            }
            return true;
        } catch (RuntimeException e) {
            failed = true;
            BackportCore.LOGGER.warn("Armor trims: cannot paint trims onto armor models; they go on vanilla's shape instead.", e);
            GlStateManager.popMatrix();
            return false;
        } finally {
            GlStateManager.doPolygonOffset(0.0F, 0.0F);
            GlStateManager.disablePolygonOffset();
        }
    }

    /** Each piece's texture as its layer really bound it (item, damage and slot to the texture), found once. */
    private static final Map<String, ResourceLocation> BOUND = new HashMap<String, ResourceLocation>();
    private static final java.util.Set<String> LOOKED = new java.util.HashSet<String>();
    @Nullable
    private static java.lang.reflect.Field textures;

    private static String boundKey(ItemStack stack, EntityEquipmentSlot slot) {
        return stack.getItem().getRegistryName() + "@" + stack.getMetadata() + "/" + slot.getName();
    }

    /**
     * Right after the armor layer drew this piece, while its texture is still bound: which texture that is, once per
     * piece. Some mods' armor draws with a texture its {@code getArmorTexture} does not name (it answers null, and
     * Forge's default path is not the one drawn), so the texture to leave clear pixels out by is read from GL.
     */
    static void noteBound(ItemStack stack, EntityEquipmentSlot slot) {
        String key = boundKey(stack, slot);
        if (!LOOKED.add(key)) {
            return;
        }
        int id = org.lwjgl.opengl.GL11.glGetInteger(org.lwjgl.opengl.GL11.GL_TEXTURE_BINDING_2D);
        try {
            if (textures == null) {
                textures = ObfuscationReflectionHelper.findField(net.minecraft.client.renderer.texture.TextureManager.class, "field_110585_a");
            }
            @SuppressWarnings("unchecked")
            Map<ResourceLocation, net.minecraft.client.renderer.texture.ITextureObject> map =
                    (Map<ResourceLocation, net.minecraft.client.renderer.texture.ITextureObject>) textures.get(Minecraft.getMinecraft().getTextureManager());
            for (Map.Entry<ResourceLocation, net.minecraft.client.renderer.texture.ITextureObject> e : map.entrySet()) {
                if (e.getValue() != null && e.getValue().getGlTextureId() == id) {
                    BOUND.put(key, e.getKey());
                    return;
                }
            }
        } catch (ReflectiveOperationException | RuntimeException e) {
            // The texture's own path is used instead.
        }
    }

    /** {@code LayerArmorBase.getArmorResource}: the armor's own texture for this piece, as its layer binds it. */
    @Nullable
    private static ResourceLocation armorTexture(Entity entity, ItemStack stack, EntityEquipmentSlot slot) {
        if (!(stack.getItem() instanceof ItemArmor)) {
            return null;
        }
        String name = ((ItemArmor) stack.getItem()).getArmorMaterial().getName();
        String domain = "minecraft";
        int colon = name.indexOf(':');
        if (colon != -1) {
            domain = name.substring(0, colon);
            name = name.substring(colon + 1);
        }
        String def = String.format("%s:textures/models/armor/%s_layer_%d.png", domain, name, slot == EntityEquipmentSlot.LEGS ? 2 : 1);
        try {
            return new ResourceLocation(ForgeHooksClient.getArmorTexture(entity, stack, def, slot, null));
        } catch (RuntimeException e) {
            return new ResourceLocation(def);
        }
    }

    /** The model's renderers by name: each ModelRenderer field's own name, and the body parts as the rules name them. */
    private static Map<ModelRenderer, String> names(ModelBiped m) {
        Map<ModelRenderer, String> out = NAMES.get(m);
        if (out != null) {
            return out;
        }
        out = new java.util.IdentityHashMap<ModelRenderer, String>();
        out.put(m.bipedHead, "head");
        out.put(m.bipedHeadwear, "headwear");
        out.put(m.bipedBody, "body");
        out.put(m.bipedRightArm, "rightArm");
        out.put(m.bipedLeftArm, "leftArm");
        out.put(m.bipedRightLeg, "rightLeg");
        out.put(m.bipedLeftLeg, "leftLeg");
        for (Class<?> c = m.getClass(); c != null && c != ModelBiped.class && c != Object.class; c = c.getSuperclass()) {
            for (java.lang.reflect.Field f : c.getDeclaredFields()) {
                if (!ModelRenderer.class.isAssignableFrom(f.getType()) || java.lang.reflect.Modifier.isStatic(f.getModifiers())) {
                    continue;
                }
                try {
                    f.setAccessible(true);
                    Object v = f.get(m);
                    if (v != null && !out.containsKey(v)) {
                        out.put((ModelRenderer) v, f.getName());
                    }
                } catch (Exception e) {
                    // left unnamed
                }
            }
        }
        NAMES.put(m, out);
        return out;
    }

    /**
     * One renderer and its children, with {@code ModelRenderer.render}'s transforms. A top part's boxes are in the frame
     * vanilla's armor box is in; a child's are carried into it by its own rotation point and angles.
     */
    private static void part(ModelRenderer r, Part part, Job job, float scale, boolean top) {
        if (r == null || r.isHidden || !r.showModel) {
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
        float[] cells = cells(r, part, job, top);
        job.cells += cells.length;
        if (cells.length > 0) {
            BufferBuilder buf = Tessellator.getInstance().getBuffer();
            buf.begin(7, DefaultVertexFormats.OLDMODEL_POSITION_TEX_NORMAL);
            for (int i = 0; i < cells.length; i += 8) {
                buf.pos(cells[i] * scale, cells[i + 1] * scale, cells[i + 2] * scale).tex(cells[i + 3], cells[i + 4])
                        .normal(cells[i + 5], cells[i + 6], cells[i + 7]).endVertex();
            }
            Tessellator.getInstance().draw();
        }
        if (r.childModels != null) {
            for (ModelRenderer child : r.childModels) {
                part(child, part, job, scale, false);
            }
        }
        GlStateManager.popMatrix();
    }

    // ---------------------------------------------------------------------------------------------
    // Building the cells
    // ---------------------------------------------------------------------------------------------

    private static float[] cells(ModelRenderer r, Part part, Job job, boolean top) {
        Map<String, float[]> byKey = CELLS.get(r);
        if (byKey == null) {
            byKey = new HashMap<String, float[]>();
            CELLS.put(r, byKey);
        }
        String k = job.key + "|" + part;
        float[] out = byKey.get(k);
        if (out == null) {
            out = build(r, part, job, top);
            byKey.put(k, out);
        }
        return out;
    }

    /** The renderer's boxes that take the trim, cut into cells in its own frame; projected in the top part's frame. */
    private static float[] build(ModelRenderer r, Part part, Job job, boolean top) {
        ModelBox ref = vanilla(part, job.leggings);
        if (ref == null || r.cubeList == null || r.cubeList.isEmpty()) {
            return new float[0];
        }
        String name = job.names.get(r);
        float[] toTop = toTop(r);
        List<float[]> list = new ArrayList<float[]>();
        for (int b = 0; b < r.cubeList.size(); b++) {
            ModelBox box = r.cubeList.get(b);
            boolean flat = box.posX2 - box.posX1 < FLAT || box.posY2 - box.posY1 < FLAT || box.posZ2 - box.posZ1 < FLAT;
            if (!job.rules.paints(name, b, top, flat)) {
                continue;
            }
            TexturedQuad[] quads = quads(box);
            if (quads == null) {
                continue;
            }
            for (TexturedQuad q : quads) {
                face(q, toTop, ref, job, list);
            }
        }
        float[] out = new float[list.size() * 32];
        int i = 0;
        for (float[] cell : list) {
            System.arraycopy(cell, 0, out, i, 32);
            i += 32;
        }
        return out;
    }

    /**
     * One face cut into cells; each kept cell is four vertices lifted off the face. A cell is kept where the armor's
     * own texture is opaque under it and the trim's texel behind it is too.
     */
    private static void face(TexturedQuad q, float[] toTop, ModelBox ref, Job job, List<float[]> out) {
        PositionTextureVertex va = q.vertexPositions[0];
        PositionTextureVertex vb = q.vertexPositions[1];
        PositionTextureVertex vd = q.vertexPositions[3];
        Vec3d a = va.vector3D;
        Vec3d b = vb.vector3D;
        Vec3d d = vd.vector3D;
        Vec3d ab = b.subtract(a);
        Vec3d ad = d.subtract(a);
        double lu = ab.length();
        double lv = ad.length();
        if (lu < 1.0E-4 || lv < 1.0E-4) {
            return;
        }
        // The face's outward normal, as TexturedQuad.draw takes it.
        Vec3d c = q.vertexPositions[2].vector3D;
        Vec3d n = c.subtract(b).crossProduct(a.subtract(b)).normalize();
        Vec3d lift = n.scale(LIFT);
        int nu = Math.max(1, (int) Math.ceil(lu / CELL));
        int nv = Math.max(1, (int) Math.ceil(lv / CELL));
        Vec3d du = ab.scale(1.0D / nu);
        Vec3d dv = ad.scale(1.0D / nv);
        BufferedImage pattern = job.pattern;
        for (int i = 0; i < nu; i++) {
            for (int j = 0; j < nv; j++) {
                double s = (i + 0.5D) / nu;
                double t = (j + 0.5D) / nv;
                if (job.armor != null) {
                    // The armor's own texel under the cell: clear means nothing is drawn there.
                    double au = va.texturePositionX + s * (vb.texturePositionX - va.texturePositionX) + t * (vd.texturePositionX - va.texturePositionX);
                    double av = va.texturePositionY + s * (vb.texturePositionY - va.texturePositionY) + t * (vd.texturePositionY - va.texturePositionY);
                    int ax = (int) Math.floor(au * job.armor.getWidth());
                    int ay = (int) Math.floor(av * job.armor.getHeight());
                    if (ax < 0 || ay < 0 || ax >= job.armor.getWidth() || ay >= job.armor.getHeight()
                            || ((job.armor.getRGB(ax, ay) >>> 24) & 0xFF) < 128) {
                        continue;
                    }
                }
                Vec3d p0 = a.add(du.scale(i)).add(dv.scale(j)).add(lift);
                Vec3d mid = p0.add(du.scale(0.5D)).add(dv.scale(0.5D));
                float[] uv = project(apply(toTop, mid), ref);
                if (uv == null) {
                    continue;
                }
                int tx = Math.min(pattern.getWidth() - 1, Math.max(0, (int) Math.floor(uv[0] * pattern.getWidth())));
                int ty = Math.min(pattern.getHeight() - 1, Math.max(0, (int) Math.floor(uv[1] * pattern.getHeight())));
                if (((pattern.getRGB(tx, ty) >>> 24) & 0xFF) < 128) {
                    continue;
                }
                // The whole cell in that texel's middle: one solid color, as the trim's pixels are.
                float u = (tx + 0.5F) / pattern.getWidth();
                float v = (ty + 0.5F) / pattern.getHeight();
                Vec3d p1 = p0.add(du);
                Vec3d p2 = p1.add(dv);
                Vec3d p3 = p0.add(dv);
                // The face's own winding (a, b, c, d) for the same facing.
                float[] cell = new float[32];
                put(cell, 0, p0, u, v, n);
                put(cell, 8, p1, u, v, n);
                put(cell, 16, p2, u, v, n);
                put(cell, 24, p3, u, v, n);
                out.add(cell);
            }
        }
    }

    private static void put(float[] cell, int at, Vec3d p, float u, float v, Vec3d n) {
        cell[at] = (float) p.x;
        cell[at + 1] = (float) p.y;
        cell[at + 2] = (float) p.z;
        cell[at + 3] = u;
        cell[at + 4] = v;
        cell[at + 5] = (float) n.x;
        cell[at + 6] = (float) n.y;
        cell[at + 7] = (float) n.z;
    }

    /**
     * The point of vanilla's armor box behind {@code p} (both in the part's frame), seen from the box's middle.
     * @return its texture coordinates (0 to 1), or null for the box's very middle
     */
    @Nullable
    private static float[] project(Vec3d p, ModelBox ref) {
        TexturedQuad[] faces = quads(ref);
        if (faces == null) {
            return null;
        }
        // The inflated box, from its eight corners.
        double x1 = Double.MAX_VALUE, y1 = Double.MAX_VALUE, z1 = Double.MAX_VALUE;
        double x2 = -Double.MAX_VALUE, y2 = -Double.MAX_VALUE, z2 = -Double.MAX_VALUE;
        for (TexturedQuad f : faces) {
            for (PositionTextureVertex v : f.vertexPositions) {
                x1 = Math.min(x1, v.vector3D.x);
                y1 = Math.min(y1, v.vector3D.y);
                z1 = Math.min(z1, v.vector3D.z);
                x2 = Math.max(x2, v.vector3D.x);
                y2 = Math.max(y2, v.vector3D.y);
                z2 = Math.max(z2, v.vector3D.z);
            }
        }
        Vec3d c = new Vec3d((x1 + x2) / 2, (y1 + y2) / 2, (z1 + z2) / 2);
        Vec3d dir = p.subtract(c);
        double tx = Math.abs(dir.x) < 1.0E-9 ? Double.MAX_VALUE : ((dir.x > 0 ? x2 : x1) - c.x) / dir.x;
        double ty = Math.abs(dir.y) < 1.0E-9 ? Double.MAX_VALUE : ((dir.y > 0 ? y2 : y1) - c.y) / dir.y;
        double tz = Math.abs(dir.z) < 1.0E-9 ? Double.MAX_VALUE : ((dir.z > 0 ? z2 : z1) - c.z) / dir.z;
        double t = Math.min(tx, Math.min(ty, tz));
        if (t == Double.MAX_VALUE) {
            return null;
        }
        Vec3d hit = c.add(dir.scale(t));
        // The face whose plane the hit is on: the one with all four corners on that plane.
        int axis = t == tx ? 0 : t == ty ? 1 : 2;
        double plane = axis == 0 ? hit.x : axis == 1 ? hit.y : hit.z;
        for (TexturedQuad f : faces) {
            boolean on = true;
            for (PositionTextureVertex v : f.vertexPositions) {
                double w = axis == 0 ? v.vector3D.x : axis == 1 ? v.vector3D.y : v.vector3D.z;
                on &= Math.abs(w - plane) < 1.0E-3;
            }
            if (!on) {
                continue;
            }
            PositionTextureVertex v0 = f.vertexPositions[0];
            PositionTextureVertex v1 = f.vertexPositions[1];
            PositionTextureVertex v3 = f.vertexPositions[3];
            Vec3d e1 = v1.vector3D.subtract(v0.vector3D);
            Vec3d e3 = v3.vector3D.subtract(v0.vector3D);
            Vec3d h = hit.subtract(v0.vector3D);
            double s = clamp(h.dotProduct(e1) / e1.lengthSquared());
            double r = clamp(h.dotProduct(e3) / e3.lengthSquared());
            float u = (float) (v0.texturePositionX + s * (v1.texturePositionX - v0.texturePositionX) + r * (v3.texturePositionX - v0.texturePositionX));
            float v = (float) (v0.texturePositionY + s * (v1.texturePositionY - v0.texturePositionY) + r * (v3.texturePositionY - v0.texturePositionY));
            return new float[] {u, v};
        }
        return null;
    }

    private static double clamp(double x) {
        return x < 0 ? 0 : x > 0.9999 ? 0.9999 : x;
    }

    /**
     * The transform from a renderer's own frame to its top part's (for a top part, none): the chain of children
     * between them, each moved by its rotation point and offset and turned Z, Y, X, as {@code ModelRenderer.render}.
     * A 3 by 4 matrix, rows.
     */
    private static float[] toTop(ModelRenderer r) {
        List<ModelRenderer> chain = PARENTS.get(r);
        double[] m = {1, 0, 0, 0, 0, 1, 0, 0, 0, 0, 1, 0};
        if (chain != null) {
            // Outermost (just below the top part) first: m = m * T * Rz * Ry * Rx.
            for (int i = 1; i < chain.size(); i++) {
                ModelRenderer c = chain.get(i);
                m = mul(m, translate(c.rotationPointX + c.offsetX * 16.0F, c.rotationPointY + c.offsetY * 16.0F, c.rotationPointZ + c.offsetZ * 16.0F));
                m = mul(m, rot(2, c.rotateAngleZ));
                m = mul(m, rot(1, c.rotateAngleY));
                m = mul(m, rot(0, c.rotateAngleX));
            }
        }
        float[] f = new float[12];
        for (int i = 0; i < 12; i++) {
            f[i] = (float) m[i];
        }
        return f;
    }

    /** Records every renderer's chain below a top part, before its cells are built. */
    static void chains(ModelRenderer top) {
        if (top == null || PARENTS.containsKey(top)) {
            return;
        }
        List<ModelRenderer> start = new ArrayList<ModelRenderer>();
        start.add(top);
        walk(top, start);
    }

    private static void walk(ModelRenderer r, List<ModelRenderer> path) {
        PARENTS.put(r, path);
        if (r.childModels != null) {
            for (ModelRenderer child : r.childModels) {
                List<ModelRenderer> p = new ArrayList<ModelRenderer>(path);
                p.add(child);
                walk(child, p);
            }
        }
    }

    private static Vec3d apply(float[] m, Vec3d p) {
        return new Vec3d(m[0] * p.x + m[1] * p.y + m[2] * p.z + m[3],
                m[4] * p.x + m[5] * p.y + m[6] * p.z + m[7],
                m[8] * p.x + m[9] * p.y + m[10] * p.z + m[11]);
    }

    private static double[] translate(double x, double y, double z) {
        return new double[] {1, 0, 0, x, 0, 1, 0, y, 0, 0, 1, z};
    }

    private static double[] rot(int axis, float angle) {
        double c = Math.cos(angle);
        double s = Math.sin(angle);
        switch (axis) {
            case 0:
                return new double[] {1, 0, 0, 0, 0, c, -s, 0, 0, s, c, 0};
            case 1:
                return new double[] {c, 0, s, 0, 0, 1, 0, 0, -s, 0, c, 0};
            default:
                return new double[] {c, -s, 0, 0, s, c, 0, 0, 0, 0, 1, 0};
        }
    }

    /** a * b for 3 by 4 affine matrices. */
    private static double[] mul(double[] a, double[] b) {
        double[] o = new double[12];
        for (int r = 0; r < 3; r++) {
            for (int c = 0; c < 4; c++) {
                double v = a[r * 4] * b[c] + a[r * 4 + 1] * b[4 + c] + a[r * 4 + 2] * b[8 + c];
                if (c == 3) {
                    v += a[r * 4 + 3];
                }
                o[r * 4 + c] = v;
            }
        }
        return o;
    }

    // ---------------------------------------------------------------------------------------------
    // Vanilla's boxes and the images
    // ---------------------------------------------------------------------------------------------

    @Nullable
    private static ModelBox vanilla(Part part, boolean leggings) {
        if (vanilla == null) {
            ModelBiped armor = new ModelBiped(1.0F);
            ModelBiped legs = new ModelBiped(0.5F);
            vanilla = new ModelBox[][] {boxes(armor), boxes(legs)};
        }
        return vanilla[leggings ? 1 : 0][part.ordinal()];
    }

    private static ModelBox[] boxes(ModelBiped m) {
        ModelRenderer[] parts = {m.bipedHead, m.bipedBody, m.bipedRightArm, m.bipedLeftArm, m.bipedRightLeg, m.bipedLeftLeg};
        ModelBox[] out = new ModelBox[parts.length];
        for (int i = 0; i < parts.length; i++) {
            out[i] = parts[i].cubeList.isEmpty() ? null : parts[i].cubeList.get(0);
        }
        return out;
    }

    @Nullable
    private static TexturedQuad[] quads(ModelBox box) {
        try {
            return ObfuscationReflectionHelper.getPrivateValue(ModelBox.class, box, "field_78254_i");
        } catch (RuntimeException e) {
            return null;
        }
    }

    @Nullable
    private static BufferedImage image(ResourceLocation texture) {
        if (IMAGES.containsKey(texture)) {
            return IMAGES.get(texture);
        }
        BufferedImage img = null;
        try (IResource res = Minecraft.getMinecraft().getResourceManager().getResource(texture);
             InputStream in = res.getInputStream()) {
            img = ImageIO.read(in);
        } catch (Exception e) {
            BackportCore.LOGGER.warn("Armor trims: cannot read {}", texture);
        }
        IMAGES.put(texture, img);
        return img;
    }
}
