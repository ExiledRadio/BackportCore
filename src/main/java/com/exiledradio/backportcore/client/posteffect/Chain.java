package com.exiledradio.backportcore.client.posteffect;

import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.OpenGlHelper;
import net.minecraft.client.renderer.texture.ITextureObject;
import net.minecraft.client.renderer.texture.SimpleTexture;

import org.lwjgl.BufferUtils;
import org.lwjgl.opengl.GL11;
import org.lwjgl.opengl.GL13;
import org.lwjgl.opengl.GL14;
import org.lwjgl.opengl.GL15;
import org.lwjgl.opengl.GL20;

import java.nio.FloatBuffer;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * A loaded post effect ({@code PostChain} and {@code PostPass}): its linked programs and its targets. 26.4 draws one
 * triangle over the target with no vertex data; the same three corners are here as {@code Position} too, which shaders
 * of 1.21.8 and before read.
 */
final class Chain {

    private static final class Step {
        ChainFile.Pass pass;
        ShaderProgram program;
        /** 1.21.4 and before: {@code Position} in pixels, else 0 to 1. */
        boolean pixels;
    }

    final String id;
    final ChainFile file;
    private final List<Step> steps = new ArrayList<Step>();
    private final Map<String, Target> persistent = new HashMap<String, Target>();
    private final Map<String, Target> frame = new HashMap<String, Target>();

    private static int vertices;

    private Chain(String id, ChainFile file) {
        this.id = id;
        this.file = file;
    }

    /** @throws IllegalStateException with the driver's words when a pass does not link */
    static Chain load(String id, ChainFile file, ShaderFiles files) {
        Chain out = new Chain(id, file);
        for (int i = 0; i < file.passes.size(); i++) {
            ChainFile.Pass p = file.passes.get(i);
            List<String> errors = new ArrayList<String>();
            Step s = new Step();
            s.pass = p;
            s.pixels = file.era.compareTo(ChainFile.Era.V1214) <= 0;
            s.program = files.link(p.vertex, p.fragment, file.era, new String[] {"Position"}, Collections.<String, String>emptyMap(), errors);
            if (s.program == null) {
                out.delete();
                throw new IllegalStateException("pass " + i + " (" + p.vertex + ", " + p.fragment + "): " + errors);
            }
            out.steps.add(s);
        }
        return out;
    }

    boolean usesDepth() {
        for (ChainFile.Pass p : this.file.passes) {
            for (ChainFile.Input i : p.inputs) {
                if (i.depth && !this.file.targets.containsKey(i.target)) {
                    return true;
                }
            }
        }
        return false;
    }

    /**
     * {@code PostChain.addToFrame}. The caller keeps and restores 1.12.2's GL state.
     *
     * @param external the targets the game gives: {@code minecraft:main}, and for outlines {@code minecraft:entity_outline}
     */
    void render(Map<String, Target> external, Frame globals) {
        Target main = external.get(ChainFile.MAIN);
        Map<String, Target> all = new LinkedHashMap<String, Target>(external);
        for (Map.Entry<String, ChainFile.Target> e : this.file.targets.entrySet()) {
            ChainFile.Target t = e.getValue();
            int w = t.width > 0 ? t.width : main.width;
            int h = t.height > 0 ? t.height : main.height;
            Map<String, Target> kept = t.persistent ? this.persistent : this.frame;
            Target have = kept.get(e.getKey());
            boolean fresh = have == null || have.width != w || have.height != h;
            if (fresh) {
                if (have != null) {
                    kept.remove(e.getKey());
                    have.delete();
                }
                have = Target.create(w, h, GL11.GL_RGBA8);
                kept.put(e.getKey(), have);
            }
            if (fresh || !t.persistent) {
                have.clear(t.clearColor);
            }
            all.put(e.getKey(), have);
        }
        for (Step s : this.steps) {
            run(s, all, globals);
        }
    }

    private void run(Step s, Map<String, Target> targets, Frame globals) {
        Target out = targets.get(s.pass.output);
        ShaderProgram p = s.program;
        p.use();
        List<ShaderValue> info = new ArrayList<ShaderValue>();
        info.add(new ShaderValue("vec2", out.width, out.height));
        Map<String, double[]> sizes = new HashMap<String, double[]>();
        sizes.put("OutSize", info.get(0).v);
        List<Target> filtered = new ArrayList<Target>();
        int unit = 0;
        for (ChainFile.Input i : s.pass.inputs) {
            int texture;
            double w;
            double h;
            GL13.glActiveTexture(GL13.GL_TEXTURE0 + unit);
            if (i.texture != null) {
                texture = texture(i);
                w = i.width;
                h = i.height;
                GL11.glBindTexture(GL11.GL_TEXTURE_2D, texture);
                w = GL11.glGetTexLevelParameteri(GL11.GL_TEXTURE_2D, 0, GL11.GL_TEXTURE_WIDTH);
                h = GL11.glGetTexLevelParameteri(GL11.GL_TEXTURE_2D, 0, GL11.GL_TEXTURE_HEIGHT);
            } else {
                Target t = targets.get(i.target);
                w = t.width;
                h = t.height;
                if (i.depth) {
                    texture = this.file.targets.containsKey(i.target) ? globals.farDepth(this.file.reversedDepth) : globals.depth(this.file.reversedDepth);
                } else if (t == out) {
                    texture = globals.copy(t).texture; // GL leaves reading what is drawn on undefined
                } else {
                    texture = t.texture;
                    filtered.add(t);
                }
                GL11.glBindTexture(GL11.GL_TEXTURE_2D, texture);
            }
            GL11.glEnable(GL11.GL_TEXTURE_2D);
            Target.filter(i.bilinear);
            p.sampler(i.uniform, unit);
            double[] size = {w, h};
            sizes.put(i.size, size);
            info.add(new ShaderValue("vec2", size));
            unit++;
        }
        Map<String, double[]> projection = Collections.singletonMap("ProjMat", ortho(out.width, out.height, this.file.reversedDepth));
        p.block("Projection", projection);
        p.block("Globals", globals.values());
        p.block("SamplerInfo", info);
        for (Map.Entry<String, List<ShaderValue>> e : s.pass.blocks.entrySet()) {
            p.block(e.getKey(), e.getValue());
        }
        if (this.file.era.compareTo(ChainFile.Era.V1211) <= 0) {
            sizes.put("Time", new double[] {System.nanoTime() / 1000000L % 1000L / 1000.0}); // 0 to 1 each second
        }
        if (this.id.equals("minecraft:blur") && this.file.era.compareTo(ChainFile.Era.V1215) <= 0) {
            sizes.put("Radius", globals.values().get("MenuBlurRadius"));
        }
        for (String name : p.plain().keySet()) {
            double[] v = s.pass.uniforms.get(name);
            boolean given = "ProjMat".equals(name) || sizes.containsKey(name) || globals.values().containsKey(name);
            p.set(name, "ProjMat".equals(name) ? projection.get(name) : sizes.containsKey(name) ? sizes.get(name)
                    : given ? globals.values().get(name) : v);
        }
        p.bindBlocks();
        if (s.pass.clears) {
            out.clear(0);
        }
        out.bind();
        if (s.pass.blend != null) {
            int[] f = s.pass.blend.factors;
            GL11.glEnable(GL11.GL_BLEND);
            GL14.glBlendEquation(s.pass.blend.equation);
            GL14.glBlendFuncSeparate(f[0], f[1], f[2], f[3]);
        }
        draw(s.pixels ? out.width : 1.0F, s.pixels ? out.height : 1.0F);
        if (s.pass.blend != null) {
            GL14.glBlendEquation(GL14.GL_FUNC_ADD);
            GL11.glDisable(GL11.GL_BLEND);
        }
        for (Target t : filtered) {
            GL11.glBindTexture(GL11.GL_TEXTURE_2D, t.texture);
            t.restoreFilter();
        }
        for (int i = unit - 1; i >= 0; i--) {
            GL13.glActiveTexture(GL13.GL_TEXTURE0 + i);
            GL11.glBindTexture(GL11.GL_TEXTURE_2D, 0);
        }
    }

    /** The corners 26.4's {@code gl_VertexIndex} gives: (0, 0), (2, 0), (0, 2) of the target. */
    static void draw(float w, float h) {
        if (vertices == 0) {
            vertices = GL15.glGenBuffers();
        }
        FloatBuffer b = BufferUtils.createFloatBuffer(15);
        b.put(new float[] {0, 0, 0, 1, 0, 2 * w, 0, 0, 1, 1, 0, 2 * h, 0, 1, 2}).flip();
        int before = GL11.glGetInteger(GL15.GL_ARRAY_BUFFER_BINDING);
        GL15.glBindBuffer(GL15.GL_ARRAY_BUFFER, vertices);
        GL15.glBufferData(GL15.GL_ARRAY_BUFFER, b, GL15.GL_STREAM_DRAW);
        GL20.glVertexAttribPointer(0, 4, GL11.GL_FLOAT, false, 20, 0L);
        GL20.glVertexAttribPointer(1, 1, GL11.GL_FLOAT, false, 20, 16L);
        GL20.glEnableVertexAttribArray(0);
        GL20.glEnableVertexAttribArray(1);
        GL11.glDrawArrays(GL11.GL_TRIANGLES, 0, 3);
        GL20.glDisableVertexAttribArray(0);
        GL20.glDisableVertexAttribArray(1);
        GL15.glBindBuffer(GL15.GL_ARRAY_BUFFER, before);
    }

    private static int texture(ChainFile.Input i) {
        ITextureObject t = Minecraft.getMinecraft().getTextureManager().getTexture(i.texture);
        if (t == null) {
            t = new SimpleTexture(i.texture);
            Minecraft.getMinecraft().getTextureManager().loadTexture(i.texture, t);
            t = Minecraft.getMinecraft().getTextureManager().getTexture(i.texture);
        }
        return t.getGlTextureId();
    }

    /** {@code Projection.setupOrtho(0.1, 1000)} over the target, column by column. */
    static double[] ortho(double w, double h, boolean reversed) {
        double near = reversed ? 1000.0 : 0.1;
        double far = reversed ? 0.1 : 1000.0;
        return new double[] {2 / w, 0, 0, 0, 0, 2 / h, 0, 0, 0, 0, -2 / (far - near), 0, -1, -1, -(far + near) / (far - near), 1};
    }

    /** {@code closePersistentTargets}; the other targets go too, until the effect is asked for again. */
    void closeTargets() {
        for (Target t : this.persistent.values()) {
            t.delete();
        }
        for (Target t : this.frame.values()) {
            t.delete();
        }
        this.persistent.clear();
        this.frame.clear();
    }

    void delete() {
        closeTargets();
        for (Step s : this.steps) {
            s.program.delete();
        }
        this.steps.clear();
    }

    static boolean supported() {
        return OpenGlHelper.shadersSupported && OpenGlHelper.isFramebufferEnabled();
    }
}
