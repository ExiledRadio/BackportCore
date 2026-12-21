package com.exiledradio.backportcore.client.posteffect;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * A GLSL 1.50+ shader written again as GLSL 1.20, for a context that goes no further (GL 2.1: macOS without a core
 * profile, old drivers). Uniform blocks become plain uniforms, varyings that only share a {@code location} get one name,
 * {@code gl_VertexID} comes from an attribute, and what 1.20 has no word for comes from
 * {@code GL_EXT_gpu_shader4} and a few small functions. What a driver still refuses is logged and not shown.
 *
 * @since 1.9.0
 */
final class GlslDown {

    private static final Pattern INTERFACE = Pattern.compile(
            "(?m)^[ \\t]*(?:layout\\s*\\(([^)]*)\\)\\s*)?((?:(?:flat|smooth|noperspective|centroid|invariant|highp|mediump|lowp)\\s+)*)(in|out)\\s+"
                    + "(?:(?:highp|mediump|lowp)\\s+)?(\\w+)\\s+(\\w+)\\s*(\\[[^\\]]*\\])?\\s*;");
    private static final Pattern LOCATION = Pattern.compile("location\\s*=\\s*(\\d+)");

    private static final String HELPERS = "float bc_round(float x){return floor(x+0.5);}vec2 bc_round(vec2 x){return floor(x+0.5);}"
            + "vec3 bc_round(vec3 x){return floor(x+0.5);}vec4 bc_round(vec4 x){return floor(x+0.5);}"
            + "float bc_trunc(float x){return sign(x)*floor(abs(x));}vec2 bc_trunc(vec2 x){return sign(x)*floor(abs(x));}"
            + "vec3 bc_trunc(vec3 x){return sign(x)*floor(abs(x));}vec4 bc_trunc(vec4 x){return sign(x)*floor(abs(x));}"
            + "float bc_tanh(float x){float e=exp(2.0*clamp(x,-20.0,20.0));return (e-1.0)/(e+1.0);}"
            + "float bc_sinh(float x){return (exp(x)-exp(-x))*0.5;}float bc_cosh(float x){return (exp(x)+exp(-x))*0.5;}"
            + "mat2 bc_inverse(mat2 m){return mat2(m[1][1],-m[0][1],-m[1][0],m[0][0])/(m[0][0]*m[1][1]-m[1][0]*m[0][1]);}"
            + "mat3 bc_inverse(mat3 m){vec3 a=cross(m[1],m[2]),b=cross(m[2],m[0]),c=cross(m[0],m[1]);return transpose(mat3(a,b,c))/dot(m[0],a);}"
            + "mat4 bc_inverse(mat4 m){vec4 a=m[0],b=m[1],c=m[2],d=m[3];vec3 s=cross(a.xyz,b.xyz),t=cross(c.xyz,d.xyz),"
            + "u=a.xyz*b.w-b.xyz*a.w,v=c.xyz*d.w-d.xyz*c.w;float i=1.0/(dot(s,v)+dot(t,u));s*=i;t*=i;u*=i;v*=i;"
            + "return transpose(mat4(vec4(cross(b.xyz,v)+t*b.w,-dot(b.xyz,t)),vec4(cross(v,a.xyz)-t*a.w,dot(a.xyz,t)),"
            + "vec4(cross(d.xyz,u)+s*d.w,-dot(d.xyz,s)),vec4(cross(u,c.xyz)-s*c.w,dot(c.xyz,s))));}\n";

    private GlslDown() {
    }

    /** @return true when every varying of the pair has a location to match it by; else names match, as GL does where only one has */
    static boolean located(GlslSource vertex, GlslSource fragment) {
        return located(vertex.text, "out") && located(fragment.text, "in");
    }

    private static boolean located(String s, String way) {
        Matcher m = INTERFACE.matcher(s);
        boolean any = false;
        while (m.find()) {
            if (way.equals(m.group(3))) {
                if (m.group(1) == null || !LOCATION.matcher(m.group(1)).find()) {
                    return false;
                }
                any = true;
            }
        }
        return any;
    }

    /** @return the source with each block's members as uniforms of their own */
    static String flatten(String s) {
        // Blocks: each member a uniform of its own; "block.member" through an instance name is the member.
        List<String> instances = new ArrayList<String>();
        Matcher m = GlslSource.BLOCK.matcher(s);
        StringBuffer out = new StringBuffer();
        while (m.find()) {
            StringBuilder plain = new StringBuilder();
            for (String line : m.group(2).split(";")) {
                String decl = line.trim();
                int at = 0;
                while (decl.startsWith("#", at)) { // a condition inside the block stays
                    int nl = decl.indexOf('\n', at);
                    nl = nl < 0 ? decl.length() : nl + 1;
                    plain.append('\n').append(decl, at, nl).append('\n');
                    at = nl;
                    while (at < decl.length() && Character.isWhitespace(decl.charAt(at))) {
                        at++;
                    }
                }
                decl = decl.substring(at).trim();
                if (!decl.isEmpty()) {
                    plain.append("uniform ").append(decl.replaceAll("^layout\\s*\\([^)]*\\)\\s*", "")).append("; ");
                }
            }
            if (m.group(3) != null) {
                instances.add(m.group(3));
            }
            m.appendReplacement(out, Matcher.quoteReplacement(plain.toString()));
        }
        s = m.appendTail(out).toString();
        for (String i : instances) {
            s = s.replaceAll("\\b" + i + "\\s*\\.\\s*", "");
        }
        return s;
    }

    /** @return the stage's 1.20 source */
    static String translate(GlslSource source, boolean vertex, boolean located, Map<String, String> defines) {
        String s = source.text;
        s = s.replaceAll("(?m)^[ \\t]*#[ \\t]*(?:version|extension|line|pragma)\\b[^\\n]*", "");

        s = flatten(s);

        // in and out.
        Map<String, String> names = new LinkedHashMap<String, String>();
        Matcher m = INTERFACE.matcher(s);
        StringBuffer out = new StringBuffer();
        int outputs = 0;
        while (m.find()) {
            boolean in = "in".equals(m.group(3));
            String type = m.group(4);
            String name = m.group(5);
            String array = m.group(6) == null ? "" : m.group(6);
            Matcher l = m.group(1) == null ? null : LOCATION.matcher(m.group(1));
            String location = l != null && l.find() ? l.group(1) : null;
            String now;
            if (vertex && in) {
                now = "attribute " + floats(type) + " " + name + ";";
            } else if (!vertex && !in) {
                now = "";
                names.put(name, "gl_FragData[" + (location != null ? location : String.valueOf(outputs)) + "]");
                outputs++;
            } else {
                String shared = !located || location == null ? name : "bc_v" + location;
                if (located && location != null) {
                    names.put(name, shared);
                }
                boolean flat = m.group(2).contains("flat") || integer(type);
                now = (flat ? "flat " : "") + "varying " + type + " " + shared + array + ";";
            }
            m.appendReplacement(out, Matcher.quoteReplacement(now));
        }
        s = m.appendTail(out).toString();
        for (Map.Entry<String, String> e : names.entrySet()) {
            s = s.replaceAll("(?<![\\w.])" + e.getKey() + "\\b", Matcher.quoteReplacement(e.getValue()));
        }
        s = s.replaceAll("layout\\s*\\([^)]*\\)\\s*", "");

        // Functions by the sampler's type.
        Map<String, String> samplers = new LinkedHashMap<String, String>();
        m = Pattern.compile("\\b([iu]?sampler\\w+)\\s+(\\w+)").matcher(s);
        while (m.find()) {
            samplers.put(m.group(2), m.group(1));
        }
        m = Pattern.compile("(?<![\\w.])(texture|textureLod|texelFetch|textureSize|textureGrad|textureProj)\\s*\\(\\s*(\\w+)").matcher(s);
        out = new StringBuffer();
        while (m.find()) {
            String type = samplers.get(m.group(2));
            String kind = type == null ? "2D" : type.replaceAll("^[iu]?sampler", "").replace("Shadow", "");
            String f = m.group(1);
            String now = "texture".equals(f) ? "texture" + kind : "textureLod".equals(f) ? "texture" + kind + "Lod"
                    : "texelFetch".equals(f) ? "texelFetch" + kind : "textureSize".equals(f) ? "textureSize" + kind
                    : "textureGrad".equals(f) ? "texture" + kind + "Grad" : "texture" + kind + "Proj";
            m.appendReplacement(out, Matcher.quoteReplacement(now + "(" + m.group(2)));
        }
        s = m.appendTail(out).toString();
        for (String f : new String[] {"round", "trunc", "inverse", "tanh", "sinh", "cosh"}) {
            s = s.replaceAll("(?<![\\w.])" + f + "\\s*\\(", "bc_" + f + "(");
        }
        s = s.replaceAll("\\buint\\b", "unsigned int");
        s = s.replaceAll("\\bgl_Vertex(?:ID|Index)\\b", "bc_VertexID");

        StringBuilder head = new StringBuilder("#version 120\n#extension GL_EXT_gpu_shader4 : enable\n#extension GL_ARB_shader_texture_lod : enable\n");
        for (Map.Entry<String, String> e : defines.entrySet()) {
            head.append("#define ").append(e.getKey()).append(' ').append(e.getValue()).append('\n');
        }
        if (vertex) {
            head.append("attribute float bc_Vertex;\n#define bc_VertexID int(bc_Vertex+0.5)\n");
        }
        return head.append(HELPERS).append(s).toString();
    }

    /** 1.20 has no integer attributes. */
    private static String floats(String type) {
        return "int".equals(type) || "uint".equals(type) ? "float" : type.startsWith("ivec") || type.startsWith("uvec") ? type.substring(1) : type;
    }

    private static boolean integer(String type) {
        return "int".equals(type) || "uint".equals(type) || type.startsWith("ivec") || type.startsWith("uvec");
    }
}
