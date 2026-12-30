package com.exiledradio.backportcore.smithing.client;

import com.exiledradio.backportcore.BackportCore;
import com.exiledradio.backportcore.smithing.ArmorTrims;

import net.minecraft.client.Minecraft;
import net.minecraft.client.model.ModelBase;
import net.minecraft.client.model.ModelBiped;
import net.minecraft.client.model.ModelBox;
import net.minecraft.client.model.ModelRenderer;
import net.minecraft.client.model.PositionTextureVertex;
import net.minecraft.client.model.TexturedQuad;
import net.minecraft.client.renderer.GlStateManager;
import net.minecraft.client.renderer.texture.DynamicTexture;
import net.minecraft.client.renderer.texture.ITextureObject;
import net.minecraft.client.renderer.texture.TextureManager;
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

import org.lwjgl.opengl.GL11;

import javax.annotation.Nullable;
import javax.imageio.ImageIO;
import java.awt.image.BufferedImage;
import java.io.IOException;
import java.io.InputStream;
import java.lang.reflect.Field;
import java.lang.reflect.Modifier;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.WeakHashMap;

/**
 * Trims on Modded Armor, on armor that draws its own model: the trim painted onto that model's own faces. For each
 * texel of a face that takes the trim, a ray from the middle of the body part's vanilla armor box through the texel's
 * point on the face finds the point of vanilla's armor box behind it, and that point's texel of the trim (vanilla's own
 * layout for the head, body, arms and legs) colors it. So the pattern lies where vanilla's would, on the armor's own
 * surfaces, with no shell around them.
 *
 * <p>The texels go into a texture in the armor's own layout (its texture's size), made once per model, trim and armor
 * texture. Each frame the model the armor was drawn with is drawn again with that texture, as vanilla draws leather's
 * overlay, so the trim moves with whatever moves the model: its own animation, or Mo' Bends' bent limbs (Mo' Bends
 * draws the item's model through a wrapper of its own, the limbs cut in two).
 *
 * <p>Which surfaces take it ({@link TrimModelRules}): only where the armor itself is drawn (the armor texture is opaque
 * at that texel: a hat's invisible head box takes nothing), on the boxes of the body parts themselves, not on what
 * hangs from them (horns, teeth, spikes, fins, crests), and never on a flat plane (a tassel, a cape). A model's rules
 * add or remove boxes by name.
 */
@SideOnly(Side.CLIENT)
final class ProjectedTrim {

    /** A box thinner than this (model pixels) on any side is a flat plane. */
    private static final float FLAT = 0.01F;

    private enum Part { HEAD, BODY, RIGHT_ARM, LEFT_ARM, RIGHT_LEG, LEFT_LEG }

    /** Each model's baked trim textures, by trim, palette and armor texture (null: none could be made). */
    private static final Map<ModelBiped, Map<String, ResourceLocation>> BAKED = new WeakHashMap<ModelBiped, Map<String, ResourceLocation>>();
    private static final List<ResourceLocation> MADE = new ArrayList<ResourceLocation>();
    private static int made;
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

    /** Forgets the baked textures, images and rules, for a resource reload. */
    static void reset() {
        for (ResourceLocation id : MADE) {
            Minecraft.getMinecraft().getTextureManager().deleteTexture(id);
        }
        MADE.clear();
        BAKED.clear();
        IMAGES.clear();
        PARENTS.clear();
        NAMES.clear();
        BOUND.clear();
        LOOKED.clear();
        REPORTED.clear();
        TrimModelRules.reset();
        SkirtTrim.reset();
        failed = false;
    }

    /** What one bake needs. */
    private static final class Job {
        /** The trim in its material's colors, in vanilla's armor layout. */
        BufferedImage pattern;
        /** The armor's own texture (its opaque texels are where the armor is drawn), or null when unread. */
        @Nullable
        BufferedImage armor;
        /** The baked texture, the armor texture's size. */
        BufferedImage out;
        boolean leggings;
        TrimModelRules.Rules rules;
        Map<ModelRenderer, String> names;
        int texels;
    }

    private static final Set<String> REPORTED = new HashSet<String>();

    /**
     * Draws the trim over the armor just drawn: the model it was drawn with, posed and showing only this slot's parts,
     * drawn again with the trim's texture.
     *
     * @param geometry the item's own model, whose boxes and texture layout the trim is painted in
     * @param drawn    the model the armor layer drew: the same, or a wrapper of it (Mo' Bends')
     * @return false when it cannot (the caller then draws the trim on vanilla's shape instead)
     */
    static boolean draw(ModelBiped geometry, ModelBase drawn, Entity entity, ItemStack stack, EntityEquipmentSlot slot,
                        ArmorTrims.Trim trim, float limbSwing, float limbSwingAmount, float ageInTicks, float netHeadYaw,
                        float headPitch, float scale) {
        if (SkirtTrim.is(geometry)) {
            if (SkirtTrim.draw(geometry, entity, stack, trim, limbSwing, limbSwingAmount, ageInTicks, netHeadYaw, headPitch, scale)) {
                return true;
            }
        }
        if (failed) {
            return false;
        }
        ResourceLocation baked;
        try {
            baked = baked(geometry, entity, stack, slot, trim);
        } catch (RuntimeException e) {
            failed = true;
            BackportCore.LOGGER.warn("Armor trims: cannot paint trims onto armor models; they go on vanilla's shape instead.", e);
            return false;
        }
        if (baked == null) {
            return false;
        }
        Minecraft.getMinecraft().getTextureManager().bindTexture(baked);
        GlStateManager.color(1.0F, 1.0F, 1.0F, 1.0F);
        GlStateManager.enablePolygonOffset();
        GlStateManager.doPolygonOffset(-1.0F, -10.0F);
        try {
            drawn.render(entity, limbSwing, limbSwingAmount, ageInTicks, netHeadYaw, headPitch, scale);
        } finally {
            GlStateManager.doPolygonOffset(0.0F, 0.0F);
            GlStateManager.disablePolygonOffset();
        }
        return true;
    }

    /** The model's trim texture for this trim and armor texture, made on first use; null when none can be made. */
    @Nullable
    private static ResourceLocation baked(ModelBiped geometry, Entity entity, ItemStack stack, EntityEquipmentSlot slot,
                                          ArmorTrims.Trim trim) {
        boolean leggings = slot == EntityEquipmentSlot.LEGS;
        ResourceLocation palette = trim.material.paletteFor(stack);
        ResourceLocation patternId = trim.pattern.texture(leggings);
        ResourceLocation armorId = BOUND.get(boundKey(stack, slot));
        if (armorId == null) {
            armorId = armorTexture(entity, stack, slot);
        }
        String key = patternId + "|" + palette + "|" + armorId;
        Map<String, ResourceLocation> byKey = BAKED.get(geometry);
        if (byKey == null) {
            byKey = new HashMap<String, ResourceLocation>();
            BAKED.put(geometry, byKey);
        }
        if (byKey.containsKey(key)) {
            return byKey.get(key);
        }
        ResourceLocation id = null;
        Job job = new Job();
        job.leggings = leggings;
        try {
            job.pattern = Palettes.permute(Minecraft.getMinecraft().getResourceManager(), patternId, palette);
        } catch (IOException e) {
            job.pattern = null;
        }
        if (job.pattern != null) {
            job.armor = armorId == null ? null : image(armorId);
            int w = job.armor != null ? job.armor.getWidth() : geometry.textureWidth;
            int h = job.armor != null ? job.armor.getHeight() : geometry.textureHeight;
            job.out = new BufferedImage(Math.max(1, w), Math.max(1, h), BufferedImage.TYPE_INT_ARGB);
            job.rules = TrimModelRules.forModel(geometry.getClass());
            job.names = names(geometry);
            ModelRenderer[] tops = {geometry.bipedHead, geometry.bipedHeadwear, geometry.bipedBody, geometry.bipedRightArm,
                    geometry.bipedLeftArm, geometry.bipedRightLeg, geometry.bipedLeftLeg};
            Part[] parts = {Part.HEAD, Part.HEAD, Part.BODY, Part.RIGHT_ARM, Part.LEFT_ARM, Part.RIGHT_LEG, Part.LEFT_LEG};
            for (int i = 0; i < tops.length; i++) {
                chains(tops[i]);
                bake(tops[i], parts[i], job, true);
            }
            id = new ResourceLocation(BackportCore.MOD_ID, "trims/baked/" + (made++));
            Minecraft.getMinecraft().getTextureManager().loadTexture(id, new DynamicTexture(job.out));
            MADE.add(id);
            if (REPORTED.add(boundKey(stack, slot))) {
                BackportCore.LOGGER.debug("Armor trims: {} over {} on {}: {} texels{}", boundKey(stack, slot), armorId,
                        geometry.getClass().getSimpleName(), job.texels, job.armor == null ? " (armor texture unread: no mask)" : "");
            }
        }
        byKey.put(key, id);
        return id;
    }

    /** Each piece's texture as its layer really bound it (item, damage and slot to the texture), found once. */
    private static final Map<String, ResourceLocation> BOUND = new HashMap<String, ResourceLocation>();
    private static final Set<String> LOOKED = new HashSet<String>();
    @Nullable
    private static Field textures;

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
        int id = GL11.glGetInteger(GL11.GL_TEXTURE_BINDING_2D);
        try {
            if (textures == null) {
                textures = ObfuscationReflectionHelper.findField(TextureManager.class, "field_110585_a");
            }
            @SuppressWarnings("unchecked")
            Map<ResourceLocation, ITextureObject> map =
                    (Map<ResourceLocation, ITextureObject>) textures.get(Minecraft.getMinecraft().getTextureManager());
            for (Map.Entry<ResourceLocation, ITextureObject> e : map.entrySet()) {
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
        out = new IdentityHashMap<ModelRenderer, String>();
        out.put(m.bipedHead, "head");
        out.put(m.bipedHeadwear, "headwear");
        out.put(m.bipedBody, "body");
        out.put(m.bipedRightArm, "rightArm");
        out.put(m.bipedLeftArm, "leftArm");
        out.put(m.bipedRightLeg, "rightLeg");
        out.put(m.bipedLeftLeg, "leftLeg");
        for (Class<?> c = m.getClass(); c != null && c != ModelBiped.class && c != Object.class; c = c.getSuperclass()) {
            for (Field f : c.getDeclaredFields()) {
                if (!ModelRenderer.class.isAssignableFrom(f.getType()) || Modifier.isStatic(f.getModifiers())) {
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

    // ---------------------------------------------------------------------------------------------
    // Baking
    // ---------------------------------------------------------------------------------------------

    /** One renderer's boxes that take the trim, then its children's (projected in its top part's frame). */
    private static void bake(ModelRenderer r, Part part, Job job, boolean top) {
        if (r == null) {
            return;
        }
        ModelBox ref = vanilla(part, job.leggings);
        if (ref != null && r.cubeList != null) {
            String name = job.names.get(r);
            float[] toTop = toTop(r);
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
                // What hangs from a body part and takes the trim anyway (a snout, a jaw) can stand well off vanilla's
                // box: seen from the box's middle its faces would take squeezed or edge-on parts of the pattern, so
                // they take the pattern straight across from vanilla's face that looks the same way.
                Vec3d middle = top ? null : middle(quads, toTop);
                for (TexturedQuad q : quads) {
                    face(q, toTop, ref, job, middle);
                }
            }
        }
        if (r.childModels != null) {
            for (ModelRenderer child : r.childModels) {
                bake(child, part, job, false);
            }
        }
    }

    /**
     * One face, texel by texel of the baked texture: a texel takes the trim's color where the armor's own texture is
     * opaque and the trim's texel behind its point is too.
     */
    private static void face(TexturedQuad q, float[] toTop, ModelBox ref, Job job, @Nullable Vec3d middle) {
        PositionTextureVertex va = q.vertexPositions[0];
        PositionTextureVertex vb = q.vertexPositions[1];
        PositionTextureVertex vc = q.vertexPositions[2];
        PositionTextureVertex vd = q.vertexPositions[3];
        int w = job.out.getWidth();
        int h = job.out.getHeight();
        // Texture coordinates across the face: uv = a + s (b - a) + t (d - a).
        double u0 = va.texturePositionX;
        double v0 = va.texturePositionY;
        double su = vb.texturePositionX - u0;
        double sv = vb.texturePositionY - v0;
        double tu = vd.texturePositionX - u0;
        double tv = vd.texturePositionY - v0;
        double det = su * tv - sv * tu;
        if (Math.abs(det) < 1.0E-12) {
            return;
        }
        Vec3d a = va.vector3D;
        Vec3d ab = vb.vector3D.subtract(a);
        Vec3d ad = vd.vector3D.subtract(a);
        int axis = -1;
        boolean positive = false;
        if (middle != null) {
            Vec3d n = rotate(toTop, ab.crossProduct(ad));
            Vec3d out = apply(toTop, a.add(ab.scale(0.5D)).add(ad.scale(0.5D))).subtract(middle);
            if (n.dotProduct(out) < 0) {
                n = n.scale(-1.0D);
            }
            double ax = Math.abs(n.x), ay = Math.abs(n.y), az = Math.abs(n.z);
            axis = ax >= ay && ax >= az ? 0 : ay >= az ? 1 : 2;
            positive = (axis == 0 ? n.x : axis == 1 ? n.y : n.z) > 0;
        }
        double minU = Math.min(Math.min(va.texturePositionX, vb.texturePositionX), Math.min(vc.texturePositionX, vd.texturePositionX));
        double maxU = Math.max(Math.max(va.texturePositionX, vb.texturePositionX), Math.max(vc.texturePositionX, vd.texturePositionX));
        double minV = Math.min(Math.min(va.texturePositionY, vb.texturePositionY), Math.min(vc.texturePositionY, vd.texturePositionY));
        double maxV = Math.max(Math.max(va.texturePositionY, vb.texturePositionY), Math.max(vc.texturePositionY, vd.texturePositionY));
        int x0 = Math.max(0, (int) Math.floor(minU * w));
        int x1 = Math.min(w - 1, (int) Math.ceil(maxU * w) - 1);
        int y0 = Math.max(0, (int) Math.floor(minV * h));
        int y1 = Math.min(h - 1, (int) Math.ceil(maxV * h) - 1);
        BufferedImage pattern = job.pattern;
        for (int x = x0; x <= x1; x++) {
            for (int y = y0; y <= y1; y++) {
                double du = (x + 0.5D) / w - u0;
                double dv = (y + 0.5D) / h - v0;
                double s = (du * tv - dv * tu) / det;
                double t = (su * dv - sv * du) / det;
                if (s < 0 || s > 1 || t < 0 || t > 1) {
                    continue;
                }
                if (job.armor != null && ((job.armor.getRGB(x, y) >>> 24) & 0xFF) < 128) {
                    // Nothing of the armor is drawn there.
                    continue;
                }
                if (job.rules.keeps(x, y, w)) {
                    // Drawn detail that keeps its own look (a dragon helmet's teeth).
                    continue;
                }
                float[] uv = project(apply(toTop, a.add(ab.scale(s)).add(ad.scale(t))), ref, axis, positive);
                if (uv == null) {
                    continue;
                }
                int px = Math.min(pattern.getWidth() - 1, Math.max(0, (int) Math.floor(uv[0] * pattern.getWidth())));
                int py = Math.min(pattern.getHeight() - 1, Math.max(0, (int) Math.floor(uv[1] * pattern.getHeight())));
                int argb = pattern.getRGB(px, py);
                if (((argb >>> 24) & 0xFF) < 128) {
                    continue;
                }
                if (((job.out.getRGB(x, y) >>> 24) & 0xFF) == 0) {
                    job.texels++;
                }
                job.out.setRGB(x, y, argb | 0xFF000000);
            }
        }
    }

    /**
     * The point of vanilla's armor box behind {@code p} (both in the part's frame), seen from the box's middle.
     * @return its texture coordinates (0 to 1), or null for the box's very middle
     */
    @Nullable
    private static float[] project(Vec3d p, ModelBox ref, int across, boolean positive) {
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
        Vec3d hit;
        int axis;
        if (across >= 0) {
            // Straight across onto the face looking the same way, kept inside it.
            axis = across;
            hit = new Vec3d(axis == 0 ? (positive ? x2 : x1) : clamp(p.x, x1, x2),
                    axis == 1 ? (positive ? y2 : y1) : clamp(p.y, y1, y2),
                    axis == 2 ? (positive ? z2 : z1) : clamp(p.z, z1, z2));
        } else {
            Vec3d c = new Vec3d((x1 + x2) / 2, (y1 + y2) / 2, (z1 + z2) / 2);
            Vec3d dir = p.subtract(c);
            double tx = Math.abs(dir.x) < 1.0E-9 ? Double.MAX_VALUE : ((dir.x > 0 ? x2 : x1) - c.x) / dir.x;
            double ty = Math.abs(dir.y) < 1.0E-9 ? Double.MAX_VALUE : ((dir.y > 0 ? y2 : y1) - c.y) / dir.y;
            double tz = Math.abs(dir.z) < 1.0E-9 ? Double.MAX_VALUE : ((dir.z > 0 ? z2 : z1) - c.z) / dir.z;
            double t = Math.min(tx, Math.min(ty, tz));
            if (t == Double.MAX_VALUE) {
                return null;
            }
            hit = c.add(dir.scale(t));
            axis = t == tx ? 0 : t == ty ? 1 : 2;
        }
        // The face whose plane the hit is on: the one with all four corners on that plane.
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
            Vec3d hv = hit.subtract(v0.vector3D);
            double s = clamp(hv.dotProduct(e1) / e1.lengthSquared());
            double r = clamp(hv.dotProduct(e3) / e3.lengthSquared());
            float u = (float) (v0.texturePositionX + s * (v1.texturePositionX - v0.texturePositionX) + r * (v3.texturePositionX - v0.texturePositionX));
            float v = (float) (v0.texturePositionY + s * (v1.texturePositionY - v0.texturePositionY) + r * (v3.texturePositionY - v0.texturePositionY));
            return new float[] {u, v};
        }
        return null;
    }

    private static double clamp(double x, double lo, double hi) {
        return x < lo ? lo : x > hi ? hi : x;
    }

    /** The middle of a box's faces, in its top part's frame. */
    private static Vec3d middle(TexturedQuad[] quads, float[] toTop) {
        double x = 0, y = 0, z = 0;
        int n = 0;
        for (TexturedQuad q : quads) {
            for (PositionTextureVertex v : q.vertexPositions) {
                Vec3d w = apply(toTop, v.vector3D);
                x += w.x;
                y += w.y;
                z += w.z;
                n++;
            }
        }
        return new Vec3d(x / n, y / n, z / n);
    }

    /** A direction turned by the matrix (no move). */
    private static Vec3d rotate(float[] m, Vec3d d) {
        return new Vec3d(m[0] * d.x + m[1] * d.y + m[2] * d.z,
                m[4] * d.x + m[5] * d.y + m[6] * d.z,
                m[8] * d.x + m[9] * d.y + m[10] * d.z);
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

    /** Records every renderer's chain below a top part, before it is baked. */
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
            BackportCore.LOGGER.warn("Armor trims: cannot read {}", texture, e);
        }
        IMAGES.put(texture, img);
        return img;
    }
}
