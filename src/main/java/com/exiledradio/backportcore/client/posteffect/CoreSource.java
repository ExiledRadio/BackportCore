package com.exiledradio.backportcore.client.posteffect;

import java.util.LinkedHashMap;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Today's {@code core} shader (1.17 to 26.4) as one for 1.12.2's drawing: its vertex attributes, matrices, fog and light
 * directions come from the fixed-function state ({@code gl_Vertex}, {@code gl_ModelViewMatrix}...), which 1.12.2 sets
 * anyway, so nothing about a draw changes but the program. Uniform blocks become plain uniforms ({@link CoreShaders} sets
 * what is left by name).
 *
 * <p>26.4 gives positions relative to the camera along the world's axes, and the view's rotation as {@code ModelViewMat};
 * 1.12.2 has both in one matrix. {@code bc_View} is the rotation alone, so {@code Position} is what is left of the rest.
 */
final class CoreSource {

    /** Where a program draws. */
    enum Space {
        /** Positions within a chunk section, the section's place apart. */
        CHUNK,
        /** Everything else. */
        MODEL,
        /** A pass over a whole target ({@code lightmap}). */
        SCREEN,
        /** Faces from a buffer ({@code clouds} since 1.21.6); {@code ModelViewMat} is the view. */
        VIEW
    }

    /** Set in both stages. */
    private static final Map<String, String[]> BOTH = new LinkedHashMap<String, String[]>();
    /** Set in the vertex stage, name to {type, value}. */
    private static final Map<String, String[]> VERTEX = new LinkedHashMap<String, String[]>();

    static {
        BOTH.put("ProjMat", new String[] {"mat4", "gl_ProjectionMatrix"});
        BOTH.put("ColorModulator", new String[] {"vec4", null});
        BOTH.put("FogColor", new String[] {"vec4", "vec4(gl_Fog.color.rgb, bc_FogOn)"});
        for (String s : new String[] {"FogStart", "FogEnvironmentalStart", "FogRenderDistanceStart"}) {
            BOTH.put(s, new String[] {"float", "bc_FogRange.x"});
        }
        for (String s : new String[] {"FogEnd", "FogEnvironmentalEnd", "FogRenderDistanceEnd", "FogSkyEnd", "FogCloudsEnd"}) {
            BOTH.put(s, new String[] {"float", "bc_FogRange.y"});
        }
        BOTH.put("FogShape", new String[] {"int", "0"});
        BOTH.put("TextureMat", new String[] {"mat4", "mat4(1.0)"});
        BOTH.put("ChunkVisibility", new String[] {"float", "1.0"});
        // 1.17 to 1.20.4: back from the view; positions here are not in it yet.
        BOTH.put("IViewRotMat", new String[] {"mat3", "mat3(1.0)"});
        VERTEX.put("ModelOffset", new String[] {"vec3", null});
        VERTEX.put("ChunkOffset", new String[] {"vec3", null});
        VERTEX.put("ChunkPosition", new String[] {"ivec3", null});
        VERTEX.put("Color", new String[] {"vec4", "gl_Color"});
        VERTEX.put("UV0", new String[] {"vec2", "(gl_TextureMatrix[0] * gl_MultiTexCoord0).xy"});
        VERTEX.put("UV1", new String[] {"ivec2", "bc_UV1"});
        VERTEX.put("UV2", new String[] {"ivec2", "ivec2(gl_MultiTexCoord1.xy)"});
        VERTEX.put("Normal", new String[] {"vec3", null});
        VERTEX.put("LineWidth", new String[] {"float", "bc_LineWidth"});
        for (String s : new String[] {"Light0_Direction", "Light1_Direction"}) {
            VERTEX.put(s, new String[] {"vec3", null});
        }
    }

    private static final String UNIFORMS = "uniform mat4 bc_View; uniform mat4 bc_ViewInv; uniform float bc_FogOn; uniform vec2 bc_FogRange;"
            + " uniform ivec2 bc_UV1; uniform float bc_LineWidth; uniform float bc_Lit;\n";
    private static final Pattern MAIN = Pattern.compile("\\bvoid\\s+main\\s*\\(\\s*(?:void)?\\s*\\)");
    private static final Pattern DECODE = Pattern.compile("\\bVertexData\\s+decodeVertex\\s*\\(([^)]*)\\)\\s*\\{");

    private CoreSource() {
    }

    static GlslSource adapt(GlslSource source, boolean vertex, Space space) {
        if (space == Space.SCREEN) {
            return GlslSource.of(GlslDown.flatten(source.text));
        }
        String s = GlslDown.flatten(source.text);
        Map<String, String[]> names = new LinkedHashMap<String, String[]>(BOTH);
        if (vertex) {
            names.putAll(VERTEX);
            if (space != Space.VIEW) {
                names.put("Position", new String[] {"vec3", null});
            }
        }
        if (vertex && space == Space.CHUNK) {
            s = pulled(s);
        }
        names.put("ModelViewMat", new String[] {"mat4", "bc_View"});

        StringBuilder globals = new StringBuilder(UNIFORMS);
        StringBuilder set = new StringBuilder();
        boolean normal = false;
        // 1.12.2 has one color, 26.4 a vertex color and a modulator: the latter where the vertices have none (the sky, glint).
        boolean colored = space == Space.VIEW || vertex && (space == Space.CHUNK || declared("Color").matcher(s).find());
        for (Map.Entry<String, String[]> e : names.entrySet()) {
            String name = e.getKey();
            Matcher m = declared(name).matcher(s);
            if (!m.find()) {
                continue;
            }
            boolean attribute = !"uniform".equals(m.group(1));
            if (!vertex && attribute) {
                continue; // a varying of that name
            }
            s = m.replaceAll(" ");
            String type = e.getValue()[0];
            String value = e.getValue()[1];
            if ("ColorModulator".equals(name)) {
                value = colored ? "vec4(1.0)" : "gl_Color";
            } else if ("Position".equals(name)) {
                value = space == Space.CHUNK ? "gl_Vertex.xyz" : "(bc_ViewInv * (gl_ModelViewMatrix * gl_Vertex)).xyz";
            } else if ("ModelOffset".equals(name) || "ChunkOffset".equals(name)) {
                value = space == Space.CHUNK ? "(bc_ViewInv * gl_ModelViewMatrix[3]).xyz" : "vec3(0.0)";
            } else if ("ChunkPosition".equals(name)) {
                value = "CameraBlockPos + ivec3(floor((bc_ViewInv * gl_ModelViewMatrix[3]).xyz - CameraOffset + 0.5))";
                if (!Pattern.compile("\\buniform\\s+ivec3\\s+CameraBlockPos\\b").matcher(s).find()) {
                    globals.append("uniform ivec3 CameraBlockPos; uniform vec3 CameraOffset;\n");
                }
            } else if ("Normal".equals(name)) {
                value = "bc_normal";
                normal = true;
            } else if (name.startsWith("Light")) {
                // Without 1.12.2's lighting a face is at full light: both lights straight on it.
                value = "bc_Lit > 0.5 ? normalize((bc_ViewInv * vec4(gl_LightSource[" + name.charAt(5) + "].position.xyz, 0.0)).xyz) : bc_normal";
                normal = true;
            }
            globals.append(type).append(' ').append(name).append(";\n");
            set.append(name).append(" = ").append(value).append("; ");
        }
        if (normal) {
            globals.append("vec3 bc_normal;\n");
            set.insert(0, "bc_normal = normalize((bc_ViewInv * vec4(gl_NormalMatrix * gl_Normal, 0.0)).xyz); ");
        }
        if (vertex && space != Space.VIEW) {
            set.append("gl_FrontColor = ").append(colored ? "vec4(1.0)" : "gl_Color").append("; gl_BackColor = gl_FrontColor; ");
        }
        s = MAIN.matcher(s).replaceAll("void bc_main()");
        // After the directives, which come first.
        Matcher d = Pattern.compile("(?m)^[ \\t]*#[ \\t]*(?:version|extension)[^\\n]*\\n").matcher(s);
        StringBuffer out = new StringBuffer();
        StringBuilder head = new StringBuilder();
        while (d.find()) {
            head.append(d.group());
            d.appendReplacement(out, "\n");
        }
        d.appendTail(out);
        return GlslSource.of(head + globals.toString() + out + "\nvoid main() { " + set + "bc_main(); }\n");
    }

    private static Pattern declared(String name) {
        return Pattern.compile("(?:layout\\s*\\([^)]*\\)\\s*)?\\b(uniform|in|attribute)\\s+(?:(?:highp|mediump|lowp|flat)\\s+)*\\w+\\s+" + name + "\\s*;");
    }

    /** 26.3 and later read terrain from a buffer; {@code decodeVertex} gives 1.12.2's vertex instead. */
    private static String pulled(String s) {
        Matcher m = DECODE.matcher(s);
        if (!m.find()) {
            return s;
        }
        int depth = 1;
        int end = m.end();
        while (end < s.length() && depth > 0) {
            char c = s.charAt(end++);
            depth += c == '{' ? 1 : c == '}' ? -1 : 0;
        }
        s = s.substring(0, m.start()) + "VertexData decodeVertex(int a, ivec2 b, int c) { return VertexData(gl_Vertex.xyz, gl_Color, "
                + "gl_MultiTexCoord0.xy, gl_MultiTexCoord1.xy / 255.0); }" + s.substring(end);
        s = s.replaceAll("\\bdecodeVertex\\s*\\(\\s*\\w+\\s*,", "decodeVertex(0,");
        s = s.replace("VertexData decodeVertex(0, ivec2 b", "VertexData decodeVertex(int a, ivec2 b");
        return s.replaceAll("(?:layout\\s*\\([^)]*\\)\\s*)?\\buniform\\s+usamplerBuffer\\s+\\w+\\s*;", " ");
    }
}
