package com.exiledradio.backportcore.client.posteffect;

import com.exiledradio.backportcore.util.ResourceIds;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParseException;

import net.minecraft.util.ResourceLocation;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * A resource pack's {@code post_effect/*.json} ({@code PostChainConfig}), in each form it has had: 1.21.2 to 1.21.4 (a
 * pass names a {@code program}, its file lists samplers and uniforms), 1.21.5 (two shaders and a list of uniforms) and
 * 1.21.6 to 26.4 (uniform blocks).
 *
 * @since 1.9.0
 */
final class ChainFile {

    /** The shaders of a version that packs of it lean on ({@code assets/backportcore/shaders/vanilla/<folder>}). */
    enum Era {
        V1201("1.20.1", 0), V1211("1.21.1", 16), V1214("1.21.4", 35), V1215("1.21.5", 47), V1218("1.21.8", 56), V12110("1.21.10", 65), V12111("1.21.11", 70),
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
            Era out = V1201;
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
    }

    static final String MAIN = "minecraft:main";

    final Map<String, Target> targets = new LinkedHashMap<String, Target>();
    final List<Pass> passes = new ArrayList<Pass>();
    Era era;
    /** 26.2 and later draw depth from 1 (near) to 0 (far). */
    boolean reversedDepth;

    /** Reads another file of the pack's: a 1.21.2 program. */
    interface Json {
        JsonObject read(String kind, ResourceLocation id, Era era);
    }

    /**
     * @param format the pack's resource format, or -1 when it says none of today's
     * @throws JsonParseException as 26.4's codec
     */
    static ChainFile read(JsonObject root, int format, Json files) {
        ChainFile out = new ChainFile();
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

    private static Pass pass(JsonObject o, Era era, Json files) {
        Pass p = new Pass();
        if (o.has("program")) {
            ResourceLocation program = ResourceIds.of(o.get("program").getAsString());
            JsonObject def = files.read("program", program, era);
            if (def == null) {
                throw new JsonParseException("no program " + program);
            }
            p.vertex = ResourceIds.of(def.get("vertex").getAsString());
            p.fragment = ResourceIds.of(def.get("fragment").getAsString());
            uniforms(def, p);
        } else {
            p.vertex = ResourceIds.of(o.get("vertex_shader").getAsString());
            p.fragment = ResourceIds.of(o.get("fragment_shader").getAsString());
        }
        Set<String> names = new LinkedHashSet<String>();
        for (JsonElement e : array(o, "inputs")) {
            JsonObject in = e.getAsJsonObject();
            Input i = new Input();
            i.sampler = in.get("sampler_name").getAsString();
            i.bilinear = in.has("bilinear") && in.get("bilinear").getAsBoolean();
            if (in.has("location") == in.has("target")) {
                throw new JsonParseException("an input has either a target or a location");
            }
            if (in.has("location")) {
                ResourceLocation l = ResourceIds.of(in.get("location").getAsString());
                i.texture = new ResourceLocation(l.getNamespace(), "textures/effect/" + l.getPath() + ".png");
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
        return o.has(key) ? o.getAsJsonArray(key) : new com.google.gson.JsonArray();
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
