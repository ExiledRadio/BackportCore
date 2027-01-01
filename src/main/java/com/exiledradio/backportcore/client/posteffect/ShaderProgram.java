package com.exiledradio.backportcore.client.posteffect;

import net.minecraft.client.renderer.OpenGlHelper;

import org.lwjgl.BufferUtils;
import org.lwjgl.opengl.ContextCapabilities;
import org.lwjgl.opengl.GL11;
import org.lwjgl.opengl.GL15;
import org.lwjgl.opengl.GL20;
import org.lwjgl.opengl.GL30;
import org.lwjgl.opengl.GL31;
import org.lwjgl.opengl.GLContext;

import javax.annotation.Nullable;
import java.nio.ByteBuffer;
import java.nio.FloatBuffer;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * One of today's shader pairs, compiled for this context: as it is where the driver knows GLSL 1.50 and uniform blocks
 * (a compatibility context runs both, and 1.12.2's own drawing goes on beside it), else through {@link GlslDown}.
 * Uniforms are set by name either way.
 *
 * @since 1.9.0
 */
public final class ShaderProgram {

    /** {@code -Dbackportcore.glsl120=true}: translate on any driver (tests). */
    private static final boolean FORCE_DOWN = Boolean.getBoolean("backportcore.glsl120");
    /** Binding points no 1.12.2 mod uses. */
    private static final int FIRST_BINDING = 24;

    private static int glsl = -1;
    private static boolean separate;
    private static boolean blocks;

    public final int id;
    /** A core shader's, for the log. */
    String name = "";
    private final boolean down;
    private final Map<String, List<GlslSource.Uniform>> blockMembers = new LinkedHashMap<String, List<GlslSource.Uniform>>();
    private final Map<String, GlslSource.Uniform> plain = new LinkedHashMap<String, GlslSource.Uniform>();
    private final Map<String, Integer> locations = new HashMap<String, Integer>();
    /** Block name to {binding point, buffer}. */
    private final Map<String, int[]> buffers = new LinkedHashMap<String, int[]>();

    private ShaderProgram(int id, boolean down, GlslSource... sources) {
        this.id = id;
        this.down = down;
        for (GlslSource s : sources) {
            this.blockMembers.putAll(s.blocks());
            this.plain.putAll(s.uniforms());
        }
    }

    private static void probe() {
        if (glsl >= 0) {
            return;
        }
        ContextCapabilities caps = GLContext.getCapabilities();
        glsl = 120;
        try {
            Matcher m = Pattern.compile("(\\d+)\\.(\\d+)").matcher(String.valueOf(GL11.glGetString(GL20.GL_SHADING_LANGUAGE_VERSION)));
            if (m.find()) {
                glsl = Integer.parseInt(m.group(1)) * 100 + Integer.parseInt((m.group(2) + "0").substring(0, 2));
            }
        } catch (RuntimeException e) {
            // 1.20, which every driver that takes shaders knows
        }
        separate = caps.GL_ARB_separate_shader_objects || caps.OpenGL41;
        blocks = caps.OpenGL31 && glsl >= 150 && !FORCE_DOWN;
    }

    /** @return true when shaders run as written, false when they are translated to GLSL 1.20 */
    public static boolean direct() {
        probe();
        return blocks;
    }

    /**
     * @param errors what the driver said, when null comes back
     * @return the linked program, or null
     */
    @Nullable
    public static ShaderProgram link(GlslSource vertex, GlslSource fragment, Map<String, String> defines, String[] attributes, List<String> errors) {
        return link(vertex, fragment, defines, attributes, errors, false, !direct());
    }

    /**
     * For {@link CoreSource}'s: with the fixed-function state. A driver may know today's GLSL and not its compatibility
     * profile; then it is translated too.
     */
    @Nullable
    static ShaderProgram linkCore(GlslSource vertex, GlslSource fragment, Map<String, String> defines, List<String> errors) {
        ShaderProgram p = direct() ? link(vertex, fragment, defines, new String[0], errors, true, false) : null;
        return p != null ? p : link(vertex, fragment, defines, new String[0], errors, true, true);
    }

    @Nullable
    private static ShaderProgram link(GlslSource vertex, GlslSource fragment, Map<String, String> defines, String[] attributes, List<String> errors,
            boolean fixed, boolean down) {
        probe();
        if (!OpenGlHelper.shadersSupported) {
            errors.add("this driver runs no shaders");
            return null;
        }
        while (GL11.glGetError() != 0) {
            // not ours
        }
        boolean located = down && GlslDown.located(vertex, fragment);
        int v = compile(GL20.GL_VERTEX_SHADER,
                down ? GlslDown.translate(vertex, true, located, defines) : vertex.current(glsl, separate, fixed, defines), errors);
        int f = v == 0 ? 0 : compile(GL20.GL_FRAGMENT_SHADER,
                down ? GlslDown.translate(fragment, false, located, defines) : fragment.current(glsl, separate, fixed, defines), errors);
        int vertexNumber = fixed ? 7 : attributes.length;
        String[] named = Arrays.copyOf(attributes, vertexNumber + 1);
        named[vertexNumber] = "bc_Vertex";
        int p = join(v, f, named, errors);
        if (p == 0) {
            return null;
        }
        ShaderProgram program = new ShaderProgram(p, down, vertex, fragment);
        if (!down) {
            int point = FIRST_BINDING;
            for (String block : program.blockMembers.keySet()) {
                int index = GL31.glGetUniformBlockIndex(p, block);
                if (index >= 0) { // GL_INVALID_INDEX is -1
                    GL31.glUniformBlockBinding(p, index, point);
                    program.buffers.put(block, new int[] {point++, 0});
                }
            }
        }
        return program;
    }

    /**
     * A pair written in GLSL 1.20 for 1.12.2's own drawing, with the fixed-function state ({@code gl_Vertex}, {@code gl_Fog}).
     * Its uniforms are set by their place, {@link #at}.
     *
     * @param errors what the driver said, when null comes back
     * @return the linked program, or null
     */
    @Nullable
    public static ShaderProgram linkFixed(String vertex, String fragment, List<String> errors) {
        if (!OpenGlHelper.shadersSupported) {
            errors.add("this driver runs no shaders");
            return null;
        }
        int v = compile(GL20.GL_VERTEX_SHADER, vertex, errors);
        int f = v == 0 ? 0 : compile(GL20.GL_FRAGMENT_SHADER, fragment, errors);
        int p = join(v, f, new String[0], errors);
        return p == 0 ? null : new ShaderProgram(p, true);
    }

    /**
     * Links two compiled shaders, and lets go of them either way.
     *
     * @return the program, or 0
     */
    private static int join(int vertexShader, int fragmentShader, String[] attributes, List<String> errors) {
        if (fragmentShader == 0) {
            if (vertexShader != 0) {
                GL20.glDeleteShader(vertexShader);
            }
            return 0;
        }
        int linked = GL20.glCreateProgram();
        GL20.glAttachShader(linked, vertexShader);
        GL20.glAttachShader(linked, fragmentShader);
        for (int i = 0; i < attributes.length; i++) {
            if (attributes[i] != null) {
                GL20.glBindAttribLocation(linked, i, attributes[i]);
            }
        }
        GL20.glLinkProgram(linked);
        GL20.glDeleteShader(vertexShader);
        GL20.glDeleteShader(fragmentShader);
        if (GL20.glGetProgrami(linked, GL20.GL_LINK_STATUS) == 0) {
            errors.add("link: " + GL20.glGetProgramInfoLog(linked, 4096).trim());
            GL20.glDeleteProgram(linked);
            return 0;
        }
        return linked;
    }

    private static int compile(int type, String source, List<String> errors) {
        int s = GL20.glCreateShader(type);
        GL20.glShaderSource(s, source);
        GL20.glCompileShader(s);
        if (GL20.glGetShaderi(s, GL20.GL_COMPILE_STATUS) == 0) {
            errors.add((type == GL20.GL_VERTEX_SHADER ? "vertex: " : "fragment: ") + GL20.glGetShaderInfoLog(s, 4096).trim());
            GL20.glDeleteShader(s);
            return 0;
        }
        return s;
    }

    /** @return the program that is bound: 0 is 1.12.2's fixed drawing, any other is Core's, a mod's or a shader pack's */
    public static int current() {
        return GL11.glGetInteger(GL20.GL_CURRENT_PROGRAM);
    }

    public void use() {
        GL20.glUseProgram(this.id);
    }

    /** @return the uniform's place, or -1 when the shader has none of that name */
    public int at(String uniform) {
        return location(uniform);
    }

    private int location(String name) {
        Integer l = this.locations.get(name);
        if (l == null) {
            l = GL20.glGetUniformLocation(this.id, name);
            this.locations.put(name, l);
        }
        return l;
    }

    /** @return true when this one is in GLSL 1.20 */
    boolean translated() {
        return this.down;
    }

    boolean has(String uniform) {
        return this.plain.containsKey(uniform);
    }

    Map<String, GlslSource.Uniform> plain() {
        return this.plain;
    }

    /** @return the declared blocks' names */
    Iterable<String> blocks() {
        return this.blockMembers.keySet();
    }

    /** While {@link #use used}: a sampler's texture unit. */
    void sampler(String name, int unit) {
        int l = location(name);
        if (l >= 0) {
            GL20.glUniform1i(l, unit);
        }
    }

    /** While {@link #use used}: a uniform outside of blocks, of whatever type the shader says. */
    void set(String name, double[] v) {
        GlslSource.Uniform u = this.plain.get(name);
        if (u != null && v != null) {
            set(u, v);
        }
    }

    private void set(GlslSource.Uniform u, double[] given) {
        int l = location(u.name);
        int n = ShaderValue.count(u.type);
        if (l < 0 || n == 0) {
            return;
        }
        double[] v = given.length >= n ? given : Arrays.copyOf(given, n);
        if (u.array > 1) {
            for (int i = 0; i < u.array && (i + 1) * n <= given.length; i++) {
                set(new GlslSource.Uniform(u.type, u.name + "[" + i + "]", 0), Arrays.copyOfRange(given, i * n, (i + 1) * n));
            }
            return;
        }
        if (u.type.startsWith("mat")) {
            FloatBuffer b = BufferUtils.createFloatBuffer(n);
            for (int i = 0; i < n; i++) {
                b.put(i, (float) v[i]);
            }
            if (n == 16) {
                OpenGlHelper.glUniformMatrix4(l, false, b);
            } else if (n == 9) {
                OpenGlHelper.glUniformMatrix3(l, false, b);
            } else {
                OpenGlHelper.glUniformMatrix2(l, false, b);
            }
        } else if (ShaderValue.integer(u.type)) {
            switch (n) {
                case 1: GL20.glUniform1i(l, (int) v[0]); break;
                case 2: GL20.glUniform2i(l, (int) v[0], (int) v[1]); break;
                case 3: GL20.glUniform3i(l, (int) v[0], (int) v[1], (int) v[2]); break;
                default: GL20.glUniform4i(l, (int) v[0], (int) v[1], (int) v[2], (int) v[3]); break;
            }
        } else {
            switch (n) {
                case 1: GL20.glUniform1f(l, (float) v[0]); break;
                case 2: GL20.glUniform2f(l, (float) v[0], (float) v[1]); break;
                case 3: GL20.glUniform3f(l, (float) v[0], (float) v[1], (float) v[2]); break;
                default: GL20.glUniform4f(l, (float) v[0], (float) v[1], (float) v[2], (float) v[3]); break;
            }
        }
    }

    /** While {@link #use used}: a block, each member by its name. */
    void block(String name, Map<String, double[]> values) {
        List<GlslSource.Uniform> members = this.blockMembers.get(name);
        if (members == null) {
            return;
        }
        if (this.down) {
            for (GlslSource.Uniform u : members) {
                double[] v = values.get(u.name);
                if (v != null) {
                    set(u, v);
                }
            }
        } else {
            upload(name, Std140.named(members, values));
        }
    }

    /** While {@link #use used}: a block, its members in order. */
    void block(String name, List<ShaderValue> values) {
        List<GlslSource.Uniform> members = this.blockMembers.get(name);
        if (members == null) {
            return;
        }
        if (this.down) {
            for (int i = 0; i < members.size() && i < values.size(); i++) {
                set(members.get(i), values.get(i).v);
            }
        } else {
            upload(name, Std140.inOrder(members, values));
        }
    }

    private void upload(String name, ByteBuffer data) {
        int[] b = this.buffers.get(name);
        if (b == null) {
            return;
        }
        if (b[1] == 0) {
            b[1] = GL15.glGenBuffers();
        }
        GL15.glBindBuffer(GL31.GL_UNIFORM_BUFFER, b[1]);
        GL15.glBufferData(GL31.GL_UNIFORM_BUFFER, data, GL15.GL_STREAM_DRAW);
        GL15.glBindBuffer(GL31.GL_UNIFORM_BUFFER, 0);
    }

    /** While {@link #use used}, before drawing: the blocks' buffers at their binding points; one nobody filled is zeros. */
    void bindBlocks() {
        for (Map.Entry<String, int[]> e : this.buffers.entrySet()) {
            if (e.getValue()[1] == 0) {
                upload(e.getKey(), BufferUtils.createByteBuffer(Std140.size(this.blockMembers.get(e.getKey()))));
            }
            GL30.glBindBufferBase(GL31.GL_UNIFORM_BUFFER, e.getValue()[0], e.getValue()[1]);
        }
    }

    void delete() {
        for (int[] b : this.buffers.values()) {
            if (b[1] != 0) {
                GL15.glDeleteBuffers(b[1]);
            }
        }
        this.buffers.clear();
        GL20.glDeleteProgram(this.id);
    }

    static List<String> errors() {
        return new ArrayList<String>();
    }
}
