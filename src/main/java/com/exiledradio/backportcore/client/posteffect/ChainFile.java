package com.exiledradio.backportcore.client.posteffect;

import com.exiledradio.backportcore.util.ResourceIds;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParseException;

import net.minecraft.util.ResourceLocation;

import org.lwjgl.opengl.GL11;
import org.lwjgl.opengl.GL14;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

/**
 * A resource pack's {@code post_effect/*.json} ({@code PostChainConfig}), in each form it has had: to 1.21.1
 * {@code shaders/post/*.json} (a pass has a {@code name}, {@code intarget} and {@code outtarget}), 1.21.2 to 1.21.4 (it
 * names a {@code program}, whose file lists samplers and uniforms), 1.21.5 (two shaders and a list of uniforms) and 1.21.6
 * to 26.4 (uniform blocks).
 *
 * @since 1.9.0
 */
final class ChainFile {

    /** The versions packs' shaders are written for, each standing for those up to the next ({@link OwnShaderFiles}). */
    enum Era {
        V1165("1.16.5", 0), V117("1.17", 7), V1201("1.20.1", 8), V1211("1.21.1", 24), V1214("1.21.4", 35), V1215("1.21.5", 47), V1218("1.21.8", 56),
        V12110("1.21.10", 65), V12111("1.21.11", 70),
        V261("26.1", 76), V262("26.2", 85), V263("26.3", 89), V264("26.4", 98);

        final String folder;
        /** The first resource format it stands for. */
        final int from;

        Era(String folder, int from) {
            this.folder = folder;
            this.from = from;
        }

        /** By a resource pack's format. */
        static Era of(int format) {
            Era out = V1165;
            for (Era e : values()) {
                out = format >= e.from ? e : out;
            }
            return out;
        }
    }

    static final class Target {
        /** 0: the screen's. */
        int width;
        int height;
        boolean persistent;
        int clearColor;
    }

    static final class Input {
        String sampler;
        /** The uniforms it is read by. */
        String uniform;
        String size;
        /** A target's id, or null for a texture. */
        String target;
        ResourceLocation texture;
        boolean depth;
        boolean bilinear;
        int width;
        int height;
    }

    static final class Pass {
        ResourceLocation vertex;
        ResourceLocation fragment;
        final List<Input> inputs = new ArrayList<Input>();
        String output;
        final Map<String, List<ShaderValue>> blocks = new LinkedHashMap<String, List<ShaderValue>>();
        final Map<String, double[]> uniforms = new LinkedHashMap<String, double[]>();
        /** To 1.21.1 a pass wipes its target and blends as its program's file says. */
        boolean clears;
        Blend blend;
    }

    /** {@code BlendMode}: a program file's {@code blend}, in GL's numbers. */
    static final class Blend {
        final int equation;
        final int[] factors;

        Blend(JsonObject o) {
            String f = o.has("func") ? o.get("func").getAsString().trim().toLowerCase(Locale.ROOT) : "add";
            this.equation = "subtract".equals(f) ? GL14.GL_FUNC_SUBTRACT : "reversesubtract".equals(f) || "reverse_subtract".equals(f)
                    ? GL14.GL_FUNC_REVERSE_SUBTRACT
                    : "min".equals(f) ? GL14.GL_MIN : "max".equals(f) ? GL14.GL_MAX : GL14.GL_FUNC_ADD;
            int src = factor(o, "srcrgb", GL11.GL_ONE);
            int dst = factor(o, "dstrgb", GL11.GL_ZERO);
            boolean apart = o.has("srcalpha") || o.has("dstalpha");
            this.factors = new int[] {src, dst, apart ? factor(o, "srcalpha", GL11.GL_ONE) : src, apart ? factor(o, "dstalpha", GL11.GL_ZERO) : dst};
        }

        private static int factor(JsonObject o, String key, int or) {
            if (!o.has(key)) {
                return or;
            }
            String s = o.get(key).getAsString().trim().toLowerCase(Locale.ROOT).replace("_", "").replace("one", "1").replace("zero", "0").replace("minus", "-");
            switch (s) {
                case "0": return GL11.GL_ZERO;
                case "1": return GL11.GL_ONE;
                case "srccolor": return GL11.GL_SRC_COLOR;
                case "1-srccolor": return GL11.GL_ONE_MINUS_SRC_COLOR;
                case "dstcolor": return GL11.GL_DST_COLOR;
                case "1-dstcolor": return GL11.GL_ONE_MINUS_DST_COLOR;
                case "srcalpha": return GL11.GL_SRC_ALPHA;
                case "1-srcalpha": return GL11.GL_ONE_MINUS_SRC_ALPHA;
                case "dstalpha": return GL11.GL_DST_ALPHA;
                case "1-dstalpha": return GL11.GL_ONE_MINUS_DST_ALPHA;
                default: return or;
            }
        }
    }

    static final String MAIN = "minecraft:main";

    final Map<String, Target> targets = new LinkedHashMap<String, Target>();
    final List<Pass> passes = new ArrayList<Pass>();
    Era era;
    /** 26.2 and later draw depth from 1 (near) to 0 (far). */
    boolean reversedDepth;

    /** @return whether this is a chain of 1.21.1 or before */
    static boolean old(JsonObject root) {
        for (JsonElement e : array(root, "passes")) {
            return e.getAsJsonObject().has("intarget");
        }
        return false;
    }

    /** Reads another file of the pack's: a program to 1.21.4. */
    interface Json {
        JsonObject read(String kind, ResourceLocation id, Era era);
    }

    /**
     * @param format the pack's resource format, or -1 when it says none of today's
     * @throws JsonParseException as 26.4's codec
     */
    static ChainFile read(String id, JsonObject root, int format, Json files) {
        ChainFile out = new ChainFile();
        if (old(root)) {
            out.readOld(id, root, format, files);
            return out;
        }
        boolean old = false;
        boolean list = false;
        for (JsonElement e : array(root, "passes")) {
            old |= e.getAsJsonObject().has("program");
            list |= e.getAsJsonObject().has("uniforms") && e.getAsJsonObject().get("uniforms").isJsonArray();
        }
        out.era = old ? Era.V1214 : format > 34 ? Era.of(format) : list ? Era.V1215 : Era.V264;
        if (!old && out.era == Era.V1214) {
            out.era = list ? Era.V1215 : Era.V264;
        }
        out.reversedDepth = !old && (format < 0 || format >= 85 || out.era == Era.V264);
        if (root.has("targets")) {
            for (Map.Entry<String, JsonElement> e : root.getAsJsonObject("targets").entrySet()) {
                JsonObject o = e.getValue().getAsJsonObject();
                Target t = new Target();
                t.width = positive(o, "width");
                t.height = positive(o, "height");
                t.persistent = o.has("persistent") && o.get("persistent").getAsBoolean();
                t.clearColor = o.has("clear_color") ? color(o.get("clear_color")) : 0;
                out.targets.put(id(e.getKey()), t);
            }
        }
        for (JsonElement e : array(root, "passes")) {
            out.passes.add(pass(e.getAsJsonObject(), out.era, files));
        }
        return out;
    }

    /** {@code PostChain} to 1.21.1. Glowing mobs are drawn into its target {@code final}, which is {@code entity_outline} here. */
    private void readOld(String id, JsonObject root, int format, Json files) {
        this.era = format < 0 || format > 34 ? Era.V1211 : Era.of(format);
        String given = "minecraft:entity_outline".equals(id) ? id("final") : null;
        for (JsonElement e : array(root, "targets")) {
            JsonObject o = e.isJsonObject() ? e.getAsJsonObject() : new JsonObject();
            String name = id(e.isJsonObject() ? o.get("name").getAsString() : e.getAsString());
            if (!name.equals(given)) {
                Target t = new Target();
                t.width = positive(o, "width");
                t.height = positive(o, "height");
                t.persistent = true; // wiped only when drawn on
                this.targets.put(name, t);
            }
        }
        for (JsonElement e : array(root, "passes")) {
            JsonObject o = e.getAsJsonObject();
            Pass p = new Pass();
            JsonObject def = program(p, o.get("name").getAsString(), "program/", this.era, files);
            p.clears = true;
            p.blend = def.has("blend") ? new Blend(def.getAsJsonObject("blend")) : null;
            Input in = new Input();
            in.sampler = "In";
            in.uniform = "DiffuseSampler";
            in.size = "InSize";
            in.target = given(id(o.get("intarget").getAsString()), given, id);
            in.bilinear = o.has("use_linear_filter") && o.get("use_linear_filter").getAsBoolean();
            p.inputs.add(in);
            for (JsonElement a : array(o, "auxtargets")) {
                JsonObject x = a.getAsJsonObject();
                Input i = new Input();
                i.sampler = x.get("name").getAsString();
                i.uniform = i.sampler;
                i.size = "AuxSize" + (p.inputs.size() - 1);
                String from = x.get("id").getAsString();
                i.depth = from.endsWith(":depth");
                String target = given(id(i.depth ? from.substring(0, from.lastIndexOf(':')) : from), given, id);
                if (MAIN.equals(target) || target.equals(id) || this.targets.containsKey(target)) {
                    i.target = target;
                } else {
                    texture(i, from);
                    i.width = x.get("width").getAsInt();
                    i.height = x.get("height").getAsInt();
                    i.bilinear = x.has("bilinear") && x.get("bilinear").getAsBoolean();
                }
                p.inputs.add(i);
            }
            p.output = given(id(o.get("outtarget").getAsString()), given, id);
            uniforms(o, p);
            this.passes.add(p);
        }
    }

    private static String given(String target, String given, String id) {
        return target.equals(given) ? id : target;
    }

    private static void texture(Input i, String name) {
        ResourceLocation l = ResourceIds.of(name);
        i.texture = new ResourceLocation(l.getNamespace(), "textures/effect/" + l.getPath() + ".png");
    }

    /** A pass's two shaders and settings by its program's file (to 1.21.4). */
    private static JsonObject program(Pass p, String name, String folder, Era era, Json files) {
        ResourceLocation at = in(folder, name);
        JsonObject def = files.read("program", at, era);
        if (def == null) {
            throw new JsonParseException("no program " + at);
        }
        p.vertex = in(folder, def.get("vertex").getAsString());
        p.fragment = in(folder, def.get("fragment").getAsString());
        uniforms(def, p);
        return def;
    }

    private static ResourceLocation in(String folder, String name) {
        ResourceLocation r = ResourceIds.of(name);
        return new ResourceLocation(r.getNamespace(), folder + r.getPath());
    }

    private static Pass pass(JsonObject o, Era era, Json files) {
        Pass p = new Pass();
        if (o.has("program")) {
            program(p, o.get("program").getAsString(), "", era, files);
        } else {
            p.vertex = ResourceIds.of(o.get("vertex_shader").getAsString());
            p.fragment = ResourceIds.of(o.get("fragment_shader").getAsString());
        }
        Set<String> names = new LinkedHashSet<String>();
        for (JsonElement e : array(o, "inputs")) {
            JsonObject in = e.getAsJsonObject();
            Input i = new Input();
            i.sampler = in.get("sampler_name").getAsString();
            i.uniform = i.sampler + "Sampler";
            i.size = i.sampler + "Size";
            i.bilinear = in.has("bilinear") && in.get("bilinear").getAsBoolean();
            if (in.has("location") == in.has("target")) {
                throw new JsonParseException("an input has either a target or a location");
            }
            if (in.has("location")) {
                texture(i, in.get("location").getAsString());
                i.width = in.get("width").getAsInt();
                i.height = in.get("height").getAsInt();
            } else {
                i.target = id(in.get("target").getAsString());
                i.depth = in.has("use_depth_buffer") && in.get("use_depth_buffer").getAsBoolean();
            }
            if (!names.add(i.sampler)) {
                throw new JsonParseException("Encountered repeated sampler name: " + i.sampler);
            }
            p.inputs.add(i);
        }
        p.output = id(o.get("output").getAsString());
        if (o.has("uniforms") && o.get("uniforms").isJsonObject()) {
            for (Map.Entry<String, JsonElement> e : o.getAsJsonObject("uniforms").entrySet()) {
                List<ShaderValue> values = new ArrayList<ShaderValue>();
                for (JsonElement v : e.getValue().getAsJsonArray()) {
                    values.add(ShaderValue.read(v.getAsJsonObject()));
                }
                p.blocks.put(e.getKey(), values);
            }
        } else {
            uniforms(o, p);
        }
        return p;
    }

    /** To 1.21.5: {@code [{name, values}]}. */
    private static void uniforms(JsonObject o, Pass p) {
        for (JsonElement e : array(o, "uniforms")) {
            JsonObject u = e.getAsJsonObject();
            JsonElement v = u.has("values") ? u.get("values") : u.get("value");
            if (v != null) {
                p.uniforms.put(u.get("name").getAsString(), ShaderValue.numbers(v));
            }
        }
    }

    /** @return the targets a pass names that the file does not make ({@code getReferencedExternalTargets}) */
    Set<String> external() {
        Set<String> out = new LinkedHashSet<String>();
        for (Pass p : this.passes) {
            for (Input i : p.inputs) {
                if (i.target != null && !this.targets.containsKey(i.target)) {
                    out.add(i.target);
                }
            }
            if (!this.targets.containsKey(p.output)) {
                out.add(p.output);
            }
        }
        return out;
    }

    private static Iterable<JsonElement> array(JsonObject o, String key) {
        return o.has(key) ? o.getAsJsonArray(key) : new JsonArray();
    }

    private static String id(String s) {
        return ResourceIds.of(s).toString();
    }

    private static int positive(JsonObject o, String key) {
        if (!o.has(key)) {
            return 0;
        }
        int v = o.get(key).getAsInt();
        if (v <= 0) {
            throw new JsonParseException(key + " must be above 0");
        }
        return v;
    }

    /** {@code ARGB_COLOR_CODEC}: a number, {@code #AARRGGBB} or four fractions (r, g, b, a). */
    private static int color(JsonElement e) {
        if (e.isJsonArray()) {
            double[] v = ShaderValue.numbers(e);
            return channel(v[3]) << 24 | channel(v[0]) << 16 | channel(v[1]) << 8 | channel(v[2]);
        }
        String s = e.getAsString();
        return s.startsWith("#") ? (int) Long.parseLong(s.substring(1), 16) : (int) e.getAsLong();
    }

    private static int channel(double v) {
        return (int) Math.max(0, Math.min(255, Math.floor(v * 255.0)));
    }
}
