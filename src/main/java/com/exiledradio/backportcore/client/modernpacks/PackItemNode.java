package com.exiledradio.backportcore.client.modernpacks;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

import javax.annotation.Nullable;
import javax.vecmath.Matrix4f;
import javax.vecmath.Quat4f;

import com.exiledradio.backportcore.datapack.component.Components;
import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParseException;

import net.minecraft.entity.EntityLivingBase;
import net.minecraft.item.ItemStack;
import net.minecraft.util.ResourceLocation;
import net.minecraft.world.World;
import net.minecraftforge.fml.relauncher.Side;
import net.minecraftforge.fml.relauncher.SideOnly;

/**
 * An item model definition ({@code assets/<ns>/items/<id>.json}, 1.21.4 to 26.4) as today's game evaluates it: a tree
 * that, asked for a stack, its holder and how it is shown, adds the layers to draw. {@link Overrides} is the older form,
 * a model's {@code overrides} (1.14 to 1.21.3).
 */
@SideOnly(Side.CLIENT)
abstract class PackItemNode {

    /** What a definition is asked about. */
    static final class Context {
        final ItemStack stack;
        @Nullable
        final World world;
        @Nullable
        final EntityLivingBase holder;
        /** Today's display context: {@code gui}, {@code thirdperson_righthand} ... */
        final String display;
        final int seed;
        /** Items drawn inside items (a bundle's chosen one). */
        final int depth;

        Context(ItemStack stack, @Nullable World world, @Nullable EntityLivingBase holder, String display, int seed, int depth) {
            this.stack = stack;
            this.world = world;
            this.holder = holder;
            this.display = display;
            this.seed = seed;
            this.depth = depth;
        }
    }

    /** One thing drawn. */
    static final class Layer {
        /** The shape, or for a special model the one that places it. */
        final PackGeometry geometry;
        /** The definition's own {@code transformation}s. */
        @Nullable
        final Matrix4f local;
        /** Colors by tint index, white past the end; null: as 1.12.2 colors the item (packs before 1.21.4). */
        @Nullable
        final int[] tints;
        @Nullable
        final PackItemSpecial special;
        /** The stack a {@link PackGeometry.Kind#GAME} or special layer draws. */
        final ItemStack stack;

        Layer(PackGeometry geometry, @Nullable Matrix4f local, @Nullable int[] tints, @Nullable PackItemSpecial special, ItemStack stack) {
            this.geometry = geometry;
            this.local = local;
            this.tints = tints;
            this.special = special;
            this.stack = stack;
        }
    }

    /** This node's own {@code transformation}, or null. */
    @Nullable
    Matrix4f own;

    abstract void add(Context c, @Nullable Matrix4f under, List<Layer> out);

    @Nullable
    final Matrix4f local(@Nullable Matrix4f under) {
        if (own == null || under == null) {
            return own == null ? under : own;
        }
        Matrix4f m = new Matrix4f(under);
        m.mul(own);
        return m;
    }

    // ---- reading

    static PackItemNode read(@Nullable JsonElement e, int format, int depth) {
        if (e == null || !e.isJsonObject() || depth > 64) {
            throw new JsonParseException("an item model is missing");
        }
        JsonObject o = e.getAsJsonObject();
        PackItemNode n = read(o, type(o), format, depth);
        if (o.has("transformation")) {
            n.own = transformation(o.get("transformation"));
        }
        return n;
    }

    private static String type(JsonObject o) {
        return strip(o.get("type").getAsString());
    }

    static String strip(String id) {
        return id.startsWith("minecraft:") ? id.substring("minecraft:".length()) : id;
    }

    private static PackItemNode read(JsonObject o, String type, int format, int depth) {
        switch (type) {
            case "model": {
                PackGeometry g = PackItems.geometry(o.get("model").getAsString());
                List<PackItemTint> tints = new ArrayList<>();
                if (o.has("tints")) {
                    for (JsonElement t : o.getAsJsonArray("tints")) {
                        tints.add(PackItemTint.read(t.getAsJsonObject()));
                    }
                }
                return new Model(g, tints);
            }
            case "special":
                return new Special(PackItems.geometry(o.get("base").getAsString()), PackItemSpecial.read(o.getAsJsonObject("model"), format));
            case "composite": {
                List<PackItemNode> parts = new ArrayList<>();
                for (JsonElement p : o.getAsJsonArray("models")) {
                    parts.add(read(p, format, depth + 1));
                }
                return new Composite(parts);
            }
            case "condition":
                return new Condition(PackItemProperty.condition(o), read(o.get("on_true"), format, depth + 1), read(o.get("on_false"), format, depth + 1));
            case "select": {
                PackItemProperty.Select p = PackItemProperty.select(o);
                List<JsonElement> when = new ArrayList<>();
                List<PackItemNode> models = new ArrayList<>();
                for (JsonElement ce : o.getAsJsonArray("cases")) {
                    JsonObject co = ce.getAsJsonObject();
                    PackItemNode m = read(co.get("model"), format, depth + 1);
                    JsonElement w = co.get("when");
                    for (JsonElement v : w.isJsonArray() ? w.getAsJsonArray() : array(w)) {
                        when.add(v);
                        models.add(m);
                    }
                }
                return new Select(p, when, models, o.has("fallback") ? read(o.get("fallback"), format, depth + 1) : missing());
            }
            case "range_dispatch": {
                JsonArray entries = o.getAsJsonArray("entries");
                List<Object[]> sorted = new ArrayList<>();
                for (JsonElement ee : entries) {
                    JsonObject eo = ee.getAsJsonObject();
                    sorted.add(new Object[] {eo.get("threshold").getAsFloat(), read(eo.get("model"), format, depth + 1)});
                }
                sorted.sort((a, b) -> Float.compare((Float) a[0], (Float) b[0]));
                float[] at = new float[sorted.size()];
                PackItemNode[] models = new PackItemNode[at.length];
                for (int i = 0; i < at.length; i++) {
                    at[i] = (Float) sorted.get(i)[0];
                    models[i] = (PackItemNode) sorted.get(i)[1];
                }
                return new Range(PackItemProperty.range(o), o.has("scale") ? o.get("scale").getAsFloat() : 1, at, models,
                        o.has("fallback") ? read(o.get("fallback"), format, depth + 1) : missing());
            }
            case "bundle/selected_item":
                return new Selected();
            case "empty":
                return new Composite(new ArrayList<PackItemNode>());
            default:
                throw new JsonParseException("unknown item model type " + type);
        }
    }

    private static JsonArray array(JsonElement e) {
        JsonArray a = new JsonArray();
        a.add(e);
        return a;
    }

    private static PackItemNode missing() {
        return new Model(PackItems.missing(), new ArrayList<PackItemTint>());
    }

    /** {@code transformation}: the four parts, or a matrix of 16 numbers, row by row. */
    static Matrix4f transformation(JsonElement e) {
        if (e.isJsonArray()) {
            JsonArray a = e.getAsJsonArray();
            if (a.size() != 16) {
                throw new JsonParseException("a transformation matrix has 16 numbers");
            }
            float[] f = new float[16];
            for (int i = 0; i < 16; i++) {
                f[i] = a.get(i).getAsFloat();
            }
            return new Matrix4f(f);
        }
        JsonObject o = e.getAsJsonObject();
        float[] t = floats(o, "translation", 0, 0, 0);
        float[] s = floats(o, "scale", 1, 1, 1);
        Matrix4f m = PackGeometry.move(t[0], t[1], t[2]);
        m.mul(rotation(o.get("left_rotation")));
        m.mul(PackGeometry.scale(s[0], s[1], s[2]));
        m.mul(rotation(o.get("right_rotation")));
        return m;
    }

    /** A rotation: x, y, z, w; or an axis and an angle in radians. */
    private static Matrix4f rotation(@Nullable JsonElement e) {
        Quat4f q = new Quat4f(0, 0, 0, 1);
        if (e != null && e.isJsonArray()) {
            JsonArray a = e.getAsJsonArray();
            q = new Quat4f(a.get(0).getAsFloat(), a.get(1).getAsFloat(), a.get(2).getAsFloat(), a.get(3).getAsFloat());
        } else if (e != null) {
            JsonObject o = e.getAsJsonObject();
            float[] axis = floats(o, "axis", 0, 1, 0);
            float half = o.get("angle").getAsFloat() / 2;
            float sin = (float) Math.sin(half);
            q = new Quat4f(axis[0] * sin, axis[1] * sin, axis[2] * sin, (float) Math.cos(half));
        }
        Matrix4f m = new Matrix4f();
        m.set(q);
        return m;
    }

    private static float[] floats(JsonObject o, String key, float... or) {
        if (!o.has(key)) {
            return or;
        }
        JsonArray a = o.getAsJsonArray(key);
        float[] f = new float[or.length];
        for (int i = 0; i < f.length; i++) {
            f[i] = a.get(i).getAsFloat();
        }
        return f;
    }

    // ---- the kinds

    static final class Model extends PackItemNode {
        private final PackGeometry geometry;
        private final List<PackItemTint> tints;

        Model(PackGeometry geometry, List<PackItemTint> tints) {
            this.geometry = geometry;
            this.tints = tints;
        }

        @Override
        void add(Context c, @Nullable Matrix4f under, List<Layer> out) {
            int[] colors = new int[tints.size()];
            for (int i = 0; i < colors.length; i++) {
                colors[i] = tints.get(i).color(c);
            }
            out.add(new Layer(geometry, local(under), colors, null, geometry.kind == PackGeometry.Kind.GAME ? geometry.game : c.stack));
        }
    }

    static final class Special extends PackItemNode {
        private final PackGeometry base;
        private final PackItemSpecial special;

        Special(PackGeometry base, PackItemSpecial special) {
            this.base = base;
            this.special = special;
        }

        @Override
        void add(Context c, @Nullable Matrix4f under, List<Layer> out) {
            out.add(new Layer(base, special.inBlock(local(under)), null, special, c.stack));
        }
    }

    static final class Composite extends PackItemNode {
        private final List<PackItemNode> parts;

        Composite(List<PackItemNode> parts) {
            this.parts = parts;
        }

        @Override
        void add(Context c, @Nullable Matrix4f under, List<Layer> out) {
            Matrix4f m = local(under);
            for (PackItemNode p : parts) {
                p.add(c, m, out);
            }
        }
    }

    static final class Condition extends PackItemNode {
        private final PackItemProperty.Condition property;
        private final PackItemNode yes;
        private final PackItemNode no;

        Condition(PackItemProperty.Condition property, PackItemNode yes, PackItemNode no) {
            this.property = property;
            this.yes = yes;
            this.no = no;
        }

        @Override
        void add(Context c, @Nullable Matrix4f under, List<Layer> out) {
            (property.get(c) ? yes : no).add(c, local(under), out);
        }
    }

    static final class Select extends PackItemNode {
        private final PackItemProperty.Select property;
        private final List<JsonElement> when;
        private final List<PackItemNode> models;
        private final PackItemNode fallback;

        Select(PackItemProperty.Select property, List<JsonElement> when, List<PackItemNode> models, PackItemNode fallback) {
            this.property = property;
            this.when = when;
            this.models = models;
            this.fallback = fallback;
        }

        @Override
        void add(Context c, @Nullable Matrix4f under, List<Layer> out) {
            JsonElement v = property.get(c);
            PackItemNode pick = fallback;
            if (v != null) {
                for (int i = 0; i < when.size(); i++) {
                    if (PackItemProperty.same(v, when.get(i), property.names())) {
                        pick = models.get(i);
                        break;
                    }
                }
            }
            pick.add(c, local(under), out);
        }
    }

    static final class Range extends PackItemNode {
        private final PackItemProperty.Range property;
        private final float scale;
        private final float[] at;
        private final PackItemNode[] models;
        private final PackItemNode fallback;

        Range(PackItemProperty.Range property, float scale, float[] at, PackItemNode[] models, PackItemNode fallback) {
            this.property = property;
            this.scale = scale;
            this.at = at;
            this.models = models;
            this.fallback = fallback;
        }

        @Override
        void add(Context c, @Nullable Matrix4f under, List<Layer> out) {
            float v = property.get(c) * scale;
            PackItemNode pick = fallback;
            if (!Float.isNaN(v)) {
                for (int i = 0; i < at.length && at[i] <= v; i++) {
                    pick = models[i];
                }
            }
            pick.add(c, local(under), out);
        }
    }

    /** A bundle's chosen item, drawn as that item is. */
    static final class Selected extends PackItemNode {
        @Override
        void add(Context c, @Nullable Matrix4f under, List<Layer> out) {
            ItemStack s = PackItemProperty.selected(c.stack);
            if (!s.isEmpty() && c.depth < 8) {
                PackItems.layers(new Context(s, c.world, c.holder, c.display, c.seed, c.depth + 1), local(under), out);
            }
        }
    }

    // ---- overrides

    /** A model before 1.21.4: itself, or the last of its {@code overrides} whose every predicate the stack reaches. */
    static final class Overrides extends PackItemNode {
        private final PackGeometry base;
        private final List<Map<String, Float>> when = new ArrayList<>();
        private final List<PackGeometry> models = new ArrayList<>();

        Overrides(PackGeometry base, @Nullable JsonArray overrides) {
            this.base = base;
            if (overrides != null) {
                for (JsonElement e : overrides) {
                    JsonObject o = e.getAsJsonObject();
                    Map<String, Float> w = new HashMap<>();
                    for (Map.Entry<String, JsonElement> p : o.getAsJsonObject("predicate").entrySet()) {
                        w.put(strip(p.getKey().toLowerCase(Locale.ROOT)), p.getValue().getAsFloat());
                    }
                    when.add(w);
                    models.add(PackItems.geometry(o.get("model").getAsString()));
                }
            }
        }

        @Override
        void add(Context c, @Nullable Matrix4f under, List<Layer> out) {
            PackGeometry pick = base;
            Map<String, Float> values = new HashMap<>();
            for (int i = when.size() - 1; i >= 0; i--) {
                boolean all = true;
                for (Map.Entry<String, Float> w : when.get(i).entrySet()) {
                    Float v = values.get(w.getKey());
                    if (v == null) {
                        v = PackItemProperty.predicate(w.getKey(), c);
                        values.put(w.getKey(), v);
                    }
                    if (!(v >= w.getValue())) {
                        all = false;
                        break;
                    }
                }
                if (all) {
                    pick = models.get(i);
                    break;
                }
            }
            out.add(new Layer(pick, local(under), null, null, pick.kind == PackGeometry.Kind.GAME ? pick.game : c.stack));
        }
    }

    /** @return the component's JSON of {@code stack} as today writes it, or null */
    @Nullable
    static JsonObject object(ItemStack stack, String component) {
        JsonElement e = Components.valueOrDefault(stack, component);
        return e != null && e.isJsonObject() ? e.getAsJsonObject() : null;
    }

    static ResourceLocation location(String id) {
        int c = id.indexOf(':');
        return c < 0 ? new ResourceLocation("minecraft", id) : new ResourceLocation(id.substring(0, c), id.substring(c + 1));
    }
}
