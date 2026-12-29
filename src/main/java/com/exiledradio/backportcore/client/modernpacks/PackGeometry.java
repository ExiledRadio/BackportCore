package com.exiledradio.backportcore.client.modernpacks;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

import javax.annotation.Nullable;
import javax.vecmath.Matrix4f;
import javax.vecmath.Point3f;
import javax.vecmath.Vector3f;

import com.exiledradio.backportcore.BackportCore;
import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;

import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.EnumFaceDirection;
import net.minecraft.client.renderer.block.model.BakedQuad;
import net.minecraft.client.renderer.block.model.ItemCameraTransforms;
import net.minecraft.client.renderer.block.model.ItemTransformVec3f;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.client.renderer.vertex.DefaultVertexFormats;
import net.minecraft.item.ItemStack;
import net.minecraft.util.EnumFacing;
import net.minecraftforge.fml.relauncher.Side;
import net.minecraftforge.fml.relauncher.SideOnly;

/**
 * One model an item definition draws ({@link PackItems}), its parents merged across the picked packs and vanilla's, and
 * baked as today's game bakes it: elements turned by any angle about one axis or three, textures of any size, sprites
 * made solid from their pixels, light and shade by element. Baked when first drawn.
 */
@SideOnly(Side.CLIENT)
final class PackGeometry {

    enum Kind {
        /** Elements or a sprite. */
        QUADS,
        /** {@code builtin/entity}: the item's own special drawing, in this model's display. */
        BUILTIN,
        /** A vanilla model Core has no copy or picture of: the 1.12.2 or backport item of that name draws itself. */
        GAME,
        /** No such model. */
        MISSING
    }

    /** A quad and the light it gives off itself (0 to 15). */
    static final class Quad {
        final BakedQuad quad;
        final int light;

        Quad(BakedQuad quad, int light) {
            this.quad = quad;
            this.light = light;
        }
    }

    static final Matrix4f TO_CORNER = move(-0.5F, -0.5F, -0.5F);
    static final Matrix4f TO_MIDDLE = move(0.5F, 0.5F, 0.5F);

    final String name;
    final Kind kind;
    /** {@link Kind#GAME}'s item. */
    final ItemStack game;
    /** {@code gui_light: front}: a menu draws it flat. */
    final boolean front;
    private final JsonObject model;
    /** The model's pictures by name. */
    private final Map<String, PackSprite> sprites;
    private final Map<String, Matrix4f> displays = new HashMap<>();
    @Nullable
    private List<Quad> quads;
    @Nullable
    private ItemCameraTransforms transforms;

    PackGeometry(String name, Kind kind, ItemStack game, @Nullable JsonObject model, Map<String, PackSprite> sprites) {
        this.name = name;
        this.kind = kind;
        this.game = game;
        this.model = model == null ? new JsonObject() : model;
        this.sprites = sprites;
        this.front = this.model.has("gui_light") && "front".equals(this.model.get("gui_light").getAsString());
    }

    // ---- display

    /** @return the model's placing for display context {@code context}, its corner at the origin ({@code ItemTransform.apply}) */
    Matrix4f display(String context) {
        Matrix4f m = displays.get(context);
        if (m == null) {
            m = new Matrix4f();
            m.setIdentity();
            JsonObject d = entry(context);
            if (d != null) {
                float flip = context.endsWith("lefthand") ? -1 : 1;
                float[] r = vec(d, "rotation", 0);
                float[] t = vec(d, "translation", 0);
                float[] s = vec(d, "scale", 1);
                m.mul(move(flip * clamp(t[0] / 16, 5), clamp(t[1] / 16, 5), clamp(t[2] / 16, 5)));
                m.mul(turn(0, r[0]));
                m.mul(turn(1, flip * r[1]));
                m.mul(turn(2, flip * r[2]));
                m.mul(scale(clamp(s[0], 4), clamp(s[1], 4), clamp(s[2], 4)));
            }
            m.mul(TO_CORNER);
            displays.put(context, m);
        }
        return m;
    }

    @Nullable
    private JsonObject entry(String context) {
        JsonObject d = model.has("display") && model.get("display").isJsonObject() ? model.getAsJsonObject("display") : null;
        if (d == null) {
            return null;
        }
        String key = d.has(context) ? context : context.replace("lefthand", "righthand");
        return d.has(key) && d.get(key).isJsonObject() ? d.getAsJsonObject(key) : null;
    }

    /** The same as 1.12.2 keeps it, for what asks a model's transforms (a dropped item's height). */
    ItemCameraTransforms transforms() {
        if (transforms == null) {
            ItemTransformVec3f[] t = new ItemTransformVec3f[8];
            String[] names = {"thirdperson_lefthand", "thirdperson_righthand", "firstperson_lefthand", "firstperson_righthand",
                    "head", "gui", "ground", "fixed"};
            for (int i = 0; i < 8; i++) {
                JsonObject d = entry(names[i]);
                if (d == null) {
                    t[i] = ItemTransformVec3f.DEFAULT;
                    continue;
                }
                float[] r = vec(d, "rotation", 0);
                float[] m = vec(d, "translation", 0);
                float[] s = vec(d, "scale", 1);
                t[i] = new ItemTransformVec3f(new org.lwjgl.util.vector.Vector3f(r[0], r[1], r[2]),
                        new org.lwjgl.util.vector.Vector3f(clamp(m[0] / 16, 5), clamp(m[1] / 16, 5), clamp(m[2] / 16, 5)),
                        new org.lwjgl.util.vector.Vector3f(clamp(s[0], 4), clamp(s[1], 4), clamp(s[2], 4)));
            }
            transforms = new ItemCameraTransforms(t[0], t[1], t[2], t[3], t[4], t[5], t[6], t[7]);
        }
        return transforms;
    }

    // ---- matrices

    static Matrix4f move(float x, float y, float z) {
        Matrix4f m = new Matrix4f();
        m.setIdentity();
        m.setTranslation(new Vector3f(x, y, z));
        return m;
    }

    static Matrix4f scale(float x, float y, float z) {
        Matrix4f m = new Matrix4f();
        m.m00 = x;
        m.m11 = y;
        m.m22 = z;
        m.m33 = 1;
        return m;
    }

    /** A turn of {@code degrees} about axis 0 (x), 1 (y) or 2 (z). */
    static Matrix4f turn(int axis, float degrees) {
        Matrix4f m = new Matrix4f();
        float rad = (float) Math.toRadians(degrees);
        if (axis == 0) {
            m.rotX(rad);
        } else if (axis == 1) {
            m.rotY(rad);
        } else {
            m.rotZ(rad);
        }
        return m;
    }

    private static float clamp(float v, float most) {
        return Math.max(-most, Math.min(most, v));
    }

    private static float[] vec(JsonObject o, String key, float or) {
        return o.has(key) ? PackFlatModels.vec(o, key) : new float[] {or, or, or};
    }

    // ---- quads

    List<Quad> quads() {
        if (quads == null) {
            List<Quad> out = new ArrayList<>();
            try {
                if (kind == Kind.QUADS) {
                    if (model.has("elements")) {
                        for (JsonElement e : model.getAsJsonArray("elements")) {
                            element(e.getAsJsonObject(), out);
                        }
                    } else if (model.has("parent")) {
                        generated(out);
                    }
                }
            } catch (RuntimeException e) {
                BackportCore.LOGGER.warn("Modern item models: {} does not read ({})", name, e.toString());
            }
            quads = out;
        }
        return quads;
    }

    @Nullable
    private PackSprite sprite(String ref) {
        String t = PackFlatModels.resolve(model.getAsJsonObject("textures"), ref);
        return t == null ? null : sprites.get(t);
    }

    /** @return the picture its breaking particles are made of, or null */
    @Nullable
    PackSprite particle() {
        PackSprite p = model.has("textures") ? sprite("#particle") : null;
        return p != null ? p : model.has("textures") ? sprite("#layer0") : null;
    }

    private void element(JsonObject el, List<Quad> out) {
        float[] from = PackFlatModels.vec(el, "from");
        float[] to = PackFlatModels.vec(el, "to");
        Matrix4f turn = null;
        float[] origin = new float[3];
        if (el.has("rotation") && el.get("rotation").isJsonObject()) {
            JsonObject r = el.getAsJsonObject("rotation");
            origin = r.has("origin") ? PackFlatModels.vec(r, "origin") : new float[] {8, 8, 8};
            turn = rotation(r);
        }
        int light = el.has("light_emission") ? Math.max(0, Math.min(15, el.get("light_emission").getAsInt())) : 0;
        EnumFacing shade = el.has("shade_direction_override") ? EnumFacing.byName(el.get("shade_direction_override").getAsString()) : null;
        float[] bounds = {from[1], to[1], from[2], to[2], from[0], to[0]};
        for (Map.Entry<String, JsonElement> fe : el.getAsJsonObject("faces").entrySet()) {
            EnumFacing side = EnumFacing.byName(fe.getKey());
            JsonObject f = fe.getValue().getAsJsonObject();
            if (side == null || !f.has("texture")) {
                continue;
            }
            PackSprite sprite = sprite(f.get("texture").getAsString());
            float[] uv = PackFlatModels.uv(f, el, fe.getKey());
            int rot = f.has("rotation") ? Math.floorMod(f.get("rotation").getAsInt() / 90, 4) : 0;
            float[][] pos = new float[4][];
            float[][] uvs = new float[4][];
            for (int i = 0; i < 4; i++) {
                EnumFaceDirection.VertexInformation v = EnumFaceDirection.getFacing(side).getVertexInformation(i);
                float[] p = {bounds[v.xIndex] / 16, bounds[v.yIndex] / 16, bounds[v.zIndex] / 16};
                if (turn != null) {
                    Point3f q = new Point3f(p[0] - origin[0] / 16, p[1] - origin[1] / 16, p[2] - origin[2] / 16);
                    turn.transform(q);
                    p = new float[] {q.x + origin[0] / 16, q.y + origin[1] / 16, q.z + origin[2] / 16};
                }
                pos[i] = p;
                int c = (i + rot) % 4;
                uvs[i] = new float[] {c == 0 || c == 1 ? uv[0] : uv[2], c == 0 || c == 3 ? uv[1] : uv[3]};
            }
            EnumFacing facing = facing(pos);
            if (turn == null && facing != null) {
                rewind(pos, uvs, facing);
            }
            out.add(quad(pos, uvs, facing == null ? EnumFacing.UP : facing, shade, f.has("tintindex") ? f.get("tintindex").getAsInt() : -1,
                    sprite, light));
        }
    }

    /** {@code rotation}: one axis and an angle, or x, y and z (applied x first); {@code rescale} stretches back to the block. */
    private static Matrix4f rotation(JsonObject r) {
        Matrix4f m = new Matrix4f();
        m.setIdentity();
        if (r.has("axis") || r.has("angle")) {
            String axis = r.get("axis").getAsString().toLowerCase(Locale.ROOT);
            m = turn("x".equals(axis) ? 0 : "y".equals(axis) ? 1 : 2, r.get("angle").getAsFloat());
        } else {
            m.mul(turn(2, number(r, "z")));
            m.mul(turn(1, number(r, "y")));
            m.mul(turn(0, number(r, "x")));
        }
        if (r.has("rescale") && r.get("rescale").getAsBoolean()) {
            float[] s = new float[3];
            for (int i = 0; i < 3; i++) {
                Vector3f v = new Vector3f(i == 0 ? 1 : 0, i == 1 ? 1 : 0, i == 2 ? 1 : 0);
                m.transform(v);
                s[i] = 1 / Math.max(Math.max(Math.abs(v.x), Math.abs(v.y)), Math.abs(v.z));
            }
            m.mul(scale(s[0], s[1], s[2]));
        }
        return m;
    }

    private static float number(JsonObject o, String key) {
        return o.has(key) ? o.get(key).getAsFloat() : 0;
    }

    /** @return the side the first three corners face, the nearest; null for a face with no area */
    @Nullable
    private static EnumFacing facing(float[][] p) {
        Vector3f a = new Vector3f(p[0][0] - p[1][0], p[0][1] - p[1][1], p[0][2] - p[1][2]);
        Vector3f b = new Vector3f(p[2][0] - p[1][0], p[2][1] - p[1][1], p[2][2] - p[1][2]);
        Vector3f n = new Vector3f();
        n.cross(b, a);
        EnumFacing best = null;
        float most = 0;
        for (EnumFacing f : EnumFacing.values()) {
            float d = n.x * f.getXOffset() + n.y * f.getYOffset() + n.z * f.getZOffset();
            if (d > most) {
                most = d;
                best = f;
            }
        }
        return best;
    }

    /** A box written back to front (from past to) gets its corners in the order the side it then faces has them. */
    private static void rewind(float[][] pos, float[][] uvs, EnumFacing facing) {
        float[] b = {Float.MAX_VALUE, -Float.MAX_VALUE, Float.MAX_VALUE, -Float.MAX_VALUE, Float.MAX_VALUE, -Float.MAX_VALUE};
        for (float[] p : pos) {
            b[0] = Math.min(b[0], p[1]);
            b[1] = Math.max(b[1], p[1]);
            b[2] = Math.min(b[2], p[2]);
            b[3] = Math.max(b[3], p[2]);
            b[4] = Math.min(b[4], p[0]);
            b[5] = Math.max(b[5], p[0]);
        }
        for (int i = 0; i < 4; i++) {
            EnumFaceDirection.VertexInformation v = EnumFaceDirection.getFacing(facing).getVertexInformation(i);
            float[] want = {b[v.xIndex], b[v.yIndex], b[v.zIndex]};
            for (int j = i; j < 4; j++) {
                if (Arrays.equals(pos[j], want)) {
                    float[] p = pos[j];
                    pos[j] = pos[i];
                    pos[i] = p;
                    float[] u = uvs[j];
                    uvs[j] = uvs[i];
                    uvs[i] = u;
                    break;
                }
            }
        }
    }

    private static Quad quad(float[][] pos, float[][] uvs, EnumFacing facing, @Nullable EnumFacing shade, int tint,
                             @Nullable PackSprite sprite, int light) {
        TextureAtlasSprite s = sprite != null ? sprite
                : Minecraft.getMinecraft().getTextureMapBlocks().getMissingSprite();
        EnumFacing n = shade != null ? shade : facing;
        int normal = (n.getXOffset() * 127 & 255) | (n.getYOffset() * 127 & 255) << 8 | (n.getZOffset() * 127 & 255) << 16;
        int[] data = new int[28];
        for (int i = 0; i < 4; i++) {
            int o = i * 7;
            data[o] = Float.floatToRawIntBits(pos[i][0]);
            data[o + 1] = Float.floatToRawIntBits(pos[i][1]);
            data[o + 2] = Float.floatToRawIntBits(pos[i][2]);
            data[o + 3] = -1;
            data[o + 4] = Float.floatToRawIntBits(s.getInterpolatedU(uvs[i][0]));
            data[o + 5] = Float.floatToRawIntBits(s.getInterpolatedV(uvs[i][1]));
            data[o + 6] = normal;
        }
        return new Quad(new BakedQuad(data, tint, facing, s, false, DefaultVertexFormats.ITEM), light);
    }

    // ---- sprites made solid (item/generated)

    private void generated(List<Quad> out) {
        JsonObject textures = model.getAsJsonObject("textures");
        for (int layer = 0; textures.has("layer" + layer); layer++) {
            PackSprite s = sprite("#layer" + layer);
            if (s == null || !s.found()) {
                flat(out, s, layer, 16, 16);
                continue;
            }
            int w = s.imageWidth;
            int h = s.imageHeight;
            flat(out, s, layer, w, h);
            boolean[][] solid = new boolean[h][w];
            for (int y = 0; y < h; y++) {
                for (int x = 0; x < w; x++) {
                    solid[y][x] = s.opaque(x, y);
                }
            }
            for (int y = 0; y < h; y++) {
                for (int dir = 0; dir < 2; dir++) {
                    int to = dir == 0 ? y - 1 : y + 1;
                    int start = -1;
                    for (int x = 0; x <= w; x++) {
                        boolean edge = x < w && solid[y][x] && (to < 0 || to >= h || !solid[to][x]);
                        if (edge && start < 0) {
                            start = x;
                        } else if (!edge && start >= 0) {
                            row(out, s, layer, w, h, start, x, y, dir == 0);
                            start = -1;
                        }
                    }
                }
            }
            for (int x = 0; x < w; x++) {
                for (int dir = 0; dir < 2; dir++) {
                    int to = dir == 0 ? x - 1 : x + 1;
                    int start = -1;
                    for (int y = 0; y <= h; y++) {
                        boolean edge = y < h && solid[y][x] && (to < 0 || to >= w || !solid[y][to]);
                        if (edge && start < 0) {
                            start = y;
                        } else if (!edge && start >= 0) {
                            column(out, s, layer, w, h, start, y, x, dir == 0);
                            start = -1;
                        }
                    }
                }
            }
        }
    }

    private static final float BACK = 7.5F / 16;
    private static final float FACE = 8.5F / 16;

    private static void flat(List<Quad> out, @Nullable PackSprite s, int tint, int w, int h) {
        out.add(quad(new float[][] {{0, 1, FACE}, {0, 0, FACE}, {1, 0, FACE}, {1, 1, FACE}},
                new float[][] {{0, 0}, {0, 16}, {16, 16}, {16, 0}}, EnumFacing.SOUTH, null, tint, s, 0));
        out.add(quad(new float[][] {{1, 1, BACK}, {1, 0, BACK}, {0, 0, BACK}, {0, 1, BACK}},
                new float[][] {{16, 0}, {16, 16}, {0, 16}, {0, 0}}, EnumFacing.NORTH, null, tint, s, 0));
    }

    /** The edge along the top or bottom of pixels x0 to x1 of row y. */
    private static void row(List<Quad> out, PackSprite s, int tint, int w, int h, int x0, int x1, int y, boolean top) {
        float a = (float) x0 / w;
        float b = (float) x1 / w;
        float e = 1 - (float) (top ? y : y + 1) / h;
        float v0 = 16F * y / h;
        float v1 = 16F * (y + 1) / h;
        float near = top ? BACK : FACE;
        float far = top ? FACE : BACK;
        out.add(quad(new float[][] {{a, e, near}, {a, e, far}, {b, e, far}, {b, e, near}},
                new float[][] {{a * 16, v0}, {a * 16, v1}, {b * 16, v1}, {b * 16, v0}}, top ? EnumFacing.UP : EnumFacing.DOWN, null, tint, s, 0));
    }

    /** The edge along the left or right of pixels y0 to y1 of column x. */
    private static void column(List<Quad> out, PackSprite s, int tint, int w, int h, int y0, int y1, int x, boolean left) {
        float a = 1 - (float) y0 / h;
        float b = 1 - (float) y1 / h;
        float e = (float) (left ? x : x + 1) / w;
        float u0 = 16F * x / w;
        float u1 = 16F * (x + 1) / w;
        float v0 = 16F * y0 / h;
        float v1 = 16F * y1 / h;
        float near = left ? BACK : FACE;
        float far = left ? FACE : BACK;
        out.add(quad(new float[][] {{e, a, near}, {e, b, near}, {e, b, far}, {e, a, far}},
                new float[][] {{u0, v0}, {u0, v1}, {u1, v1}, {u1, v0}}, left ? EnumFacing.WEST : EnumFacing.EAST, null, tint, s, 0));
    }

    static PackGeometry game(String name, ItemStack stack) {
        return new PackGeometry(name, Kind.GAME, stack, null, Collections.<String, PackSprite>emptyMap());
    }
}
