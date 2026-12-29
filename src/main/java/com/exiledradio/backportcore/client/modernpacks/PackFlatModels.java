package com.exiledradio.backportcore.client.modernpacks;

import java.awt.image.BufferedImage;
import java.io.FileNotFoundException;
import java.io.IOException;
import java.io.InputStream;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

import javax.annotation.Nullable;
import javax.imageio.ImageIO;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonPrimitive;

import net.minecraft.util.ResourceLocation;
import net.minecraftforge.fml.relauncher.Side;
import net.minecraftforge.fml.relauncher.SideOnly;

/**
 * The models 1.12.2 cannot draw as a pack writes them: they are read with their parents merged in, textures that are not square are
 * padded, and a model of several parts becomes one.
 */
@SideOnly(Side.CLIENT)
final class PackFlatModels {

    /** Where an item's model of several parts is asked for: {@code <this><item>/<number>}. */
    static final String COMPOSITE = ModernBlockModels.ref(ModernItemModels.COMPOSITE);
    /** A non-square texture a model draws, padded square: {@code textures/modernpack_square/<ns>/<path>.png}. */
    private static final String SQUARE = "modernpack_square/";
    static final String SQUARE_TEXTURES = "textures/" + SQUARE;

    private final ModernPack pack;
    private final PackModelFiles files;
    /** Texture locations (1.12.2's) -> width and height; 0, 0 when no pack has it; square when animated. */
    private final Map<String, int[]> sizes = new ConcurrentHashMap<>();

    PackFlatModels(ModernPack pack, PackModelFiles files) {
        this.pack = pack;
        this.files = files;
    }

    /**
     * @return model {@code ref} with its parents merged in (today's names): the textures and display entries the nearest
     *         model sets, the nearest elements, a builtin parent kept; null when a parent is nowhere
     */
    @Nullable
    JsonObject flat(String ref) {
        JsonObject out = new JsonObject();
        JsonObject textures = new JsonObject();
        JsonObject display = new JsonObject();
        String m = ref;
        for (int depth = 0; ; depth++) {
            JsonObject j = depth < 16 ? files.raw(m) : null;
            if (j == null) {
                return null;
            }
            for (Map.Entry<String, JsonElement> e : j.entrySet()) {
                String k = e.getKey();
                JsonObject into = "textures".equals(k) ? textures : "display".equals(k) ? display : null;
                if (into != null && e.getValue().isJsonObject()) {
                    for (Map.Entry<String, JsonElement> te : e.getValue().getAsJsonObject().entrySet()) {
                        if (!into.has(te.getKey())) {
                            into.add(te.getKey(), te.getValue());
                        }
                    }
                } else if (into == null && !"parent".equals(k) && !out.has(k)) {
                    out.add(k, e.getValue());
                }
            }
            if (!j.has("parent")) {
                break;
            }
            String p = j.get("parent").getAsString();
            if (p.contains("builtin/")) {
                out.addProperty("parent", p);
                break;
            }
            m = ModernBlockModels.ref(p);
        }
        out.add("textures", textures);
        if (display.entrySet().size() > 0) {
            out.add("display", display);
        }
        return out;
    }

    /**
     * Faces of a {@link #flat} model that draw a texture that is not square (an entity's skin, which today's atlas takes
     * and 1.12.2's refuses, drawing the whole model magenta) draw it padded square instead, their UVs scaled to match.
     *
     * @return whether any face changed
     */
    boolean square(JsonObject flat) {
        if (!flat.has("elements") || !flat.get("elements").isJsonArray()) {
            return false;
        }
        JsonObject textures = flat.getAsJsonObject("textures");
        boolean changed = false;
        for (JsonElement el : flat.getAsJsonArray("elements")) {
            JsonObject faces = el.isJsonObject() && el.getAsJsonObject().has("faces") && el.getAsJsonObject().get("faces").isJsonObject()
                    ? el.getAsJsonObject().getAsJsonObject("faces") : null;
            if (faces == null) {
                continue;
            }
            for (Map.Entry<String, JsonElement> fe : faces.entrySet()) {
                JsonObject f = fe.getValue().isJsonObject() ? fe.getValue().getAsJsonObject() : null;
                String name = f == null || !f.has("texture") ? null : resolve(textures, f.get("texture").getAsString());
                if (name == null) {
                    continue;
                }
                ResourceLocation tex = legacyTexture(name);
                String p = tex.getPath();
                if (p.startsWith("textures/blocks/") || p.startsWith("textures/items/") || p.startsWith(SQUARE_TEXTURES)) {
                    continue;
                }
                int[] s = size(tex);
                if (s[0] == 0 || s[0] == s[1]) {
                    continue;
                }
                float su = s[0] >= s[1] ? 1.0F : (float) s[0] / s[1];
                float sv = s[1] >= s[0] ? 1.0F : (float) s[1] / s[0];
                float[] uv = uv(f, el.getAsJsonObject(), fe.getKey());
                JsonArray a = new JsonArray();
                a.add(uv[0] * su);
                a.add(uv[1] * sv);
                a.add(uv[2] * su);
                a.add(uv[3] * sv);
                f.add("uv", a);
                String key = "square_" + Integer.toHexString(tex.toString().hashCode());
                textures.addProperty(key, "minecraft:" + SQUARE + tex.getNamespace() + "/"
                        + p.substring("textures/".length(), p.length() - ".png".length()));
                f.addProperty("texture", "#" + key);
                changed = true;
            }
        }
        return changed;
    }

    /** {@code textures/modernpack_square/<ns>/<path>.png}: 1.12.2's texture {@code <ns>:<path>} padded square, at the top left. */
    InputStream squared(String path) throws IOException {
        String rest = path.substring(SQUARE_TEXTURES.length());
        int slash = rest.indexOf('/');
        BufferedImage img = slash < 0 ? null : image(new ResourceLocation(rest.substring(0, slash), "textures/" + rest.substring(slash + 1)));
        if (img == null) {
            throw new FileNotFoundException(path);
        }
        return PackImages.toPng(PackImages.paddedSquare(img));
    }

    /**
     * A composite item model (26.x draws several models as one: a minecart and its chest): 1.12.2 draws one model, so
     * the parts' elements are merged, each part's textures renamed apart, with the first part's display.
     */
    InputStream composite(String path) throws IOException {
        String rest = path.substring(ModernPack.MODELS.length() + COMPOSITE.length(), path.length() - ".json".length());
        int slash = rest.lastIndexOf('/');
        String item = slash < 0 ? null : rest.substring(0, slash);
        JsonObject def = item == null ? null : files.itemDefinition(item);
        List<String> parts = def == null ? null : ModernItemModels.compositeParts(def, item, Integer.parseInt(rest.substring(slash + 1)));
        if (parts == null || parts.isEmpty()) {
            throw new FileNotFoundException(path);
        }
        JsonObject out = null;
        JsonObject textures = new JsonObject();
        JsonArray elements = new JsonArray();
        for (int i = 0; i < parts.size(); i++) {
            JsonObject f = flat(ModernBlockModels.ref(parts.get(i)));
            if (f == null || !f.has("elements") || !f.get("elements").isJsonArray()) {
                if (i == 0) {
                    // A sprite (builtin/generated) first: drawn alone, as before.
                    JsonObject alone = new JsonObject();
                    alone.addProperty("parent", "minecraft:" + ModernBlockModels.PREFIX + ModernBlockModels.ref(parts.get(0)));
                    return ModernPack.asStream(alone);
                }
                continue;
            }
            square(f);
            String pre = "p" + i + "_";
            for (Map.Entry<String, JsonElement> te : f.getAsJsonObject("textures").entrySet()) {
                JsonElement v = te.getValue();
                textures.add(pre + te.getKey(), v.isJsonPrimitive() && v.getAsString().startsWith("#")
                        ? new JsonPrimitive("#" + pre + v.getAsString().substring(1)) : v);
            }
            for (JsonElement el : f.getAsJsonArray("elements")) {
                if (el.isJsonObject() && el.getAsJsonObject().has("faces") && el.getAsJsonObject().get("faces").isJsonObject()) {
                    for (Map.Entry<String, JsonElement> fe : el.getAsJsonObject().getAsJsonObject("faces").entrySet()) {
                        JsonObject face = fe.getValue().isJsonObject() ? fe.getValue().getAsJsonObject() : null;
                        if (face != null && face.has("texture") && face.get("texture").getAsString().startsWith("#")) {
                            face.addProperty("texture", "#" + pre + face.get("texture").getAsString().substring(1));
                        }
                    }
                }
                elements.add(el);
            }
            if (out == null) {
                out = f;
            }
        }
        if (textures.has("p0_particle")) {
            textures.addProperty("particle", "#p0_particle");
        }
        out.add("textures", textures);
        out.add("elements", elements);
        return ModernPack.asStream(ModernBlockModels.model(out, pack.textures::modelTexture));
    }

    /**
     * @return whether every texture the item's models draw is somewhere (the pack, a pack below, 1.12.2): a 26.x
     *         model drawing a texture 1.12.2 never had (a fish's skin) would draw magenta, so the item keeps its old look
     */
    boolean texturesFound(JsonObject def, String id) {
        for (String m : ModernItemModels.models(def, id)) {
            JsonObject f = flat(m);
            if (f == null) {
                return false;
            }
            JsonObject textures = f.getAsJsonObject("textures");
            for (Map.Entry<String, JsonElement> te : textures.entrySet()) {
                String name = resolve(textures, "#" + te.getKey());
                if (name != null && !textureExists(legacyTexture(name))) {
                    return false;
                }
            }
        }
        return true;
    }

    /** @return the texture a model's texture reference ({@code #name} or a name) comes to, or null */
    @Nullable
    static String resolve(JsonObject textures, String t) {
        for (int i = 0; i < 16 && t != null && t.startsWith("#"); i++) {
            JsonElement v = textures.get(t.substring(1));
            t = v == null ? null : v.isJsonObject() && v.getAsJsonObject().has("sprite") ? v.getAsJsonObject().get("sprite").getAsString()
                    : v.isJsonPrimitive() ? v.getAsString() : null;
        }
        return t == null || t.startsWith("#") ? null : t;
    }

    /** A face's UVs: its own, else 1.12.2's default from the element's bounds (BlockPart's). */
    static float[] uv(JsonObject face, JsonObject el, String side) {
        if (face.has("uv") && face.get("uv").isJsonArray() && face.getAsJsonArray("uv").size() == 4) {
            JsonArray a = face.getAsJsonArray("uv");
            return new float[] {a.get(0).getAsFloat(), a.get(1).getAsFloat(), a.get(2).getAsFloat(), a.get(3).getAsFloat()};
        }
        float[] from = vec(el, "from");
        float[] to = vec(el, "to");
        switch (side) {
            case "down":
                return new float[] {from[0], 16 - to[2], to[0], 16 - from[2]};
            case "up":
                return new float[] {from[0], from[2], to[0], to[2]};
            case "south":
                return new float[] {from[0], 16 - to[1], to[0], 16 - from[1]};
            case "west":
                return new float[] {from[2], 16 - to[1], to[2], 16 - from[1]};
            case "east":
                return new float[] {16 - to[2], 16 - to[1], 16 - from[2], 16 - from[1]};
            default:
                return new float[] {16 - to[0], 16 - to[1], 16 - from[0], 16 - from[1]};
        }
    }

    /** The three numbers of {@code key}, or zeros when it is not a list of three. */
    static float[] vec(JsonObject el, String key) {
        JsonArray a = el.has(key) && el.get(key).isJsonArray() ? el.getAsJsonArray(key) : null;
        return a == null || a.size() != 3 ? new float[3] : new float[] {a.get(0).getAsFloat(), a.get(1).getAsFloat(), a.get(2).getAsFloat()};
    }

    /** @return the 1.12.2 location a model's texture (today's name) is read from */
    private ResourceLocation legacyTexture(String name) {
        int c = name.indexOf(':');
        String l = pack.textures.modelTexture(c < 0 ? "minecraft" : name.substring(0, c), c < 0 ? name : name.substring(c + 1));
        int lc = l.indexOf(':');
        return new ResourceLocation(l.substring(0, lc), "textures/" + l.substring(lc + 1) + ".png");
    }

    @Nullable
    private BufferedImage image(ResourceLocation location) {
        try {
            if (pack.resourceExists(location)) {
                try (InputStream in = pack.getInputStream(location)) {
                    return ImageIO.read(in);
                }
            }
        } catch (IOException | RuntimeException e) {
            return null;
        }
        return ModernPacks.below(pack, location);
    }

    private boolean textureExists(ResourceLocation location) {
        int[] known = sizes.get(location.toString());
        return known != null ? known[0] > 0 : pack.resourceExists(location) || ModernPacks.belowExists(pack, location);
    }

    private int[] size(ResourceLocation location) {
        int[] s = sizes.get(location.toString());
        if (s == null) {
            BufferedImage img = image(location);
            ResourceLocation meta = new ResourceLocation(location.getNamespace(), location.getPath() + ".mcmeta");
            s = img == null ? new int[] {0, 0}
                    : pack.resourceExists(meta) || ModernPacks.belowExists(pack, meta) ? new int[] {img.getWidth(), img.getWidth()}
                    : new int[] {img.getWidth(), img.getHeight()};
            sizes.put(location.toString(), s);
        }
        return s;
    }
}
