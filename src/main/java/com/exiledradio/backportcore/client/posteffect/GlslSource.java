package com.exiledradio.backportcore.client.posteffect;

import com.exiledradio.backportcore.util.ResourceIds;

import net.minecraft.util.ResourceLocation;

import javax.annotation.Nullable;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * One of today's shader files as text: its {@code #moj_import} (1.17-26.2) and {@code #include} (26.3+) lines put in,
 * and what it declares (uniform blocks, plain uniforms) read for {@link ShaderProgram}. No GL here.
 *
 * @since 1.9.0
 */
public final class GlslSource {

    /** Where files come from. */
    public interface Files {
        /** @return the file's text, or null */
        @Nullable
        String read(ResourceLocation file);
    }

    /** A uniform's declaration. */
    public static final class Uniform {
        public final String type;
        public final String name;
        /** 0: not an array. */
        public final int array;

        Uniform(String type, String name, int array) {
            this.type = type;
            this.name = name;
            this.array = array;
        }
    }

    private static final Pattern IMPORT = Pattern.compile("(?m)^[ \\t]*#[ \\t]*(?:moj_import|include)[ \\t]*(?:<([^>\\r\\n]+)>|\"([^\"\\r\\n]+)\")[^\\r\\n]*");
    private static final Pattern VERSION = Pattern.compile("(?m)^[ \\t]*#[ \\t]*version[ \\t]+(\\d+)([^\\r\\n]*)");
    private static final Pattern COMMENT = Pattern.compile("//[^\\r\\n]*|/\\*.*?\\*/", Pattern.DOTALL);
    static final Pattern BLOCK = Pattern.compile("(?:layout\\s*\\([^)]*\\)\\s*)?\\buniform\\s+(\\w+)\\s*\\{([^}]*)\\}\\s*(\\w+)?\\s*(?:\\[[^\\]]*\\])?\\s*;");
    private static final Pattern MEMBER = Pattern.compile(
            "^(?:layout\\s*\\([^)]*\\)\\s*)?(?:(?:highp|mediump|lowp|row_major|column_major)\\s+)*(\\w+)\\s+(.+)$", Pattern.DOTALL);
    private static final Pattern PLAIN = Pattern.compile("(?:layout\\s*\\([^)]*\\)\\s*)?\\buniform\\s+(?:(?:highp|mediump|lowp)\\s+)?(\\w+)\\s+([^;{]+);");

    public final String text;
    /** {@code #version}'s number; 110 without one. */
    public final int version;

    private Map<String, List<Uniform>> blocks;
    private Map<String, Uniform> uniforms;

    private GlslSource(String text, int version) {
        this.text = text;
        this.version = version;
    }

    /** @return the shader with its imports in it, or null when the file or one of its imports is missing (why: {@code errors}) */
    @Nullable
    public static GlslSource load(ResourceLocation file, Files files, List<String> errors) {
        String raw = files.read(file);
        if (raw == null) {
            errors.add("no file " + file);
            return null;
        }
        String s = imports(file, raw, files, new HashSet<ResourceLocation>(), errors, 0);
        return errors.isEmpty() ? of(s) : null;
    }

    /** A shader with nothing left to import. */
    static GlslSource of(String text) {
        String s = strip(text);
        Matcher m = VERSION.matcher(s);
        int version = m.find() ? Integer.parseInt(m.group(1)) : 110;
        return new GlslSource(s, version);
    }

    private static String strip(String s) {
        Matcher m = COMMENT.matcher(s);
        StringBuffer out = new StringBuffer();
        while (m.find()) {
            // Lines stay where they are, for the driver's messages.
            StringBuilder lines = new StringBuilder(" ");
            for (int i = m.start(); i < m.end(); i++) {
                if (s.charAt(i) == '\n') {
                    lines.append('\n');
                }
            }
            m.appendReplacement(out, lines.toString());
        }
        return m.appendTail(out).toString();
    }

    /**
     * {@code <ns:file>} is {@code ns:shaders/include/file}, {@code "file"} one beside the shader
     * ({@code GlslPreprocessor}: each once; {@code #include}: its file guards itself, so once is the same).
     */
    private static String imports(ResourceLocation file, String s, Files files, Set<ResourceLocation> done, List<String> errors, int depth) {
        Matcher m = IMPORT.matcher(strip(s));
        StringBuffer out = new StringBuffer();
        while (m.find()) {
            ResourceLocation id;
            if (m.group(1) != null) {
                ResourceLocation r = ResourceIds.of(m.group(1).trim());
                id = new ResourceLocation(r.getNamespace(), "shaders/include/" + r.getPath());
            } else {
                String path = file.getPath();
                id = new ResourceLocation(file.getNamespace(), path.substring(0, path.lastIndexOf('/') + 1) + m.group(2).trim());
            }
            String text = "";
            if (done.add(id) && depth < 32) {
                String raw = files.read(id);
                if (raw == null) {
                    errors.add("no file " + id + " (" + file + " imports it)");
                } else {
                    text = VERSION.matcher(imports(id, raw, files, done, errors, depth + 1)).replaceAll("");
                }
            }
            m.appendReplacement(out, Matcher.quoteReplacement(text + "\n"));
        }
        return m.appendTail(out).toString();
    }

    /** @return each uniform block's members in order, by block name */
    public Map<String, List<Uniform>> blocks() {
        if (this.blocks == null) {
            Map<String, List<Uniform>> out = new LinkedHashMap<String, List<Uniform>>();
            Matcher m = BLOCK.matcher(this.text);
            while (m.find()) {
                List<Uniform> members = new ArrayList<Uniform>();
                for (String line : m.group(2).split(";")) {
                    declaration(line.replaceAll("(?m)^[ \\t]*#[^\\n]*", " ").trim(), members);
                }
                out.put(m.group(1), members);
            }
            this.blocks = out;
        }
        return this.blocks;
    }

    /** @return the uniforms outside of blocks, samplers too, by name */
    public Map<String, Uniform> uniforms() {
        if (this.uniforms == null) {
            Map<String, Uniform> out = new LinkedHashMap<String, Uniform>();
            Matcher m = PLAIN.matcher(BLOCK.matcher(this.text).replaceAll(" "));
            List<Uniform> all = new ArrayList<Uniform>();
            while (m.find()) {
                declaration(m.group(1) + " " + m.group(2).trim(), all);
            }
            for (Uniform u : all) {
                out.put(u.name, u);
            }
            this.uniforms = out;
        }
        return this.uniforms;
    }

    /** {@code vec2 A, B[4] = ...}. */
    private static void declaration(String line, List<Uniform> out) {
        Matcher m = MEMBER.matcher(line);
        if (!m.matches()) {
            return;
        }
        String names = m.group(2);
        int init = names.indexOf('=');
        if (init >= 0) {
            names = names.substring(0, init);
        }
        for (String n : names.split(",")) {
            n = n.trim();
            int array = 0;
            int b = n.indexOf('[');
            if (b >= 0) {
                try {
                    array = Integer.parseInt(n.substring(b + 1, n.indexOf(']')).trim());
                } catch (RuntimeException e) {
                    array = 1; // a constant's name: the driver knows
                }
                n = n.substring(0, b).trim();
            }
            if (!n.isEmpty()) {
                out.add(new Uniform(m.group(1), n, array));
            }
        }
    }

    /**
     * The shader for a driver that runs its version (1.13 to 1.16's GLSL 1.10 and 1.20 in a compatibility one): 26.3's
     * Vulkan names by GL's, no binding numbers.
     *
     * @param max      the newest {@code #version} the driver takes
     * @param separate true when it knows {@code GL_ARB_separate_shader_objects}
     * @param compatibility true for one that reads the fixed-function state
     */
    public String current(int max, boolean separate, boolean compatibility, Map<String, String> defines) {
        StringBuilder head = new StringBuilder("#version " + Math.min(Math.max(this.version, 150), max)
                + (compatibility || this.version < 130 ? " compatibility" : this.profile()) + "\n");
        head.append("#define gl_VertexIndex gl_VertexID\n#define gl_InstanceIndex gl_InstanceID\n");
        if (!this.text.contains("layout(packed")) {
            head.append("#define packed bc_packed\n"); // a name in 26.4, a word of GL's GLSL
        }
        for (Map.Entry<String, String> e : defines.entrySet()) {
            head.append("#define ").append(e.getKey()).append(' ').append(e.getValue()).append('\n');
        }
        String s = VERSION.matcher(this.text).replaceAll("");
        s = QUALIFIERS.matcher(s).replaceAll("");
        s = s.replaceAll("layout\\s*\\(\\s*\\)", "");
        if (!separate) {
            s = s.replaceAll("(?m)^[ \\t]*#[ \\t]*extension[ \\t]+GL_ARB_separate_shader_objects[^\\n]*", "");
        }
        return head + s;
    }

    /** {@code set = 0, binding = 3}: Vulkan's, and GL's only from 4.2; names do it here. */
    private static final Pattern QUALIFIERS = Pattern.compile(
            "(?:,\\s*)?\\b(?:set|binding)\\s*=\\s*\\d+\\s*,?(?=[^;{}]*\\)\\s*(?:readonly\\s+|writeonly\\s+)?uniform\\b)");

    private String profile() {
        Matcher m = VERSION.matcher(this.text);
        return m.find() && m.group(2).contains("compatibility") ? " compatibility" : "";
    }
}
