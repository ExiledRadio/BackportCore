import java.io.*;
import java.nio.*;
import java.nio.charset.StandardCharsets;
import java.nio.file.*;
import java.util.*;
import java.util.regex.*;
import java.util.zip.*;
import org.lwjgl.BufferUtils;
import org.lwjgl.opengl.*;

/**
 * Draws Core's own shader files and the game's with the same random corners, pictures and settings, off the screen, and
 * compares the pictures. Every mix is drawn too: a pack's half may stand in any of the three places (vertex shader,
 * fragment shader, includes), with Core's files in the others.
 *
 * <p>Run tools/shaders/compare.sh with a folder that holds versions/&lt;version&gt;/client.jar.
 */
public class ShaderCompare {
    static final int SIZE = 96, CORNERS = 240, ROUNDS = 6;
    static final String[] VERSIONS = {"1.17", "1.20.1", "1.21.1", "1.21.4", "1.21.5", "1.21.8", "1.21.10", "1.21.11", "26.1", "26.2", "26.3", "26.4"};
    static Path ours;
    static final Map<String, String> index = new HashMap<>();   // "version path" -> folder
    static ZipFile game;
    static String version;
    static int number;

    public static void main(String[] a) throws Exception {
        ours = Paths.get(a[1]);
        String only = a.length > 2 ? a[2] : "";
        readIndex();
        Pbuffer screen = new Pbuffer(16, 16, new PixelFormat(), null, null);
        screen.makeCurrent();
        System.out.println(GL11.glGetString(GL11.GL_RENDERER) + ", " + GL11.glGetString(GL11.GL_VERSION));
        GL30.glBindFramebuffer(GL30.GL_FRAMEBUFFER, target());
        GL11.glViewport(0, 0, SIZE, SIZE);
        GL11.glDisable(GL11.GL_BLEND);
        int same = 0, different = 0;
        for (number = 0; number < VERSIONS.length; number++) {
            version = VERSIONS[number];
            try (ZipFile z = new ZipFile(a[0] + "/versions/" + version + "/client.jar")) {
                game = z;
                int s = 0, d = 0;
                for (String path : paths()) {
                    if (!path.endsWith(".fsh") || !(version + " " + path).contains(only)) {
                        continue;
                    }
                    for (String options : options(path)) {
                        String said = compare(vertex(path), path, options);
                        if (said == null) {
                            s++;
                        } else {
                            d++;
                            System.out.println(version + " " + path + " [" + options + "] " + said);
                        }
                    }
                }
                System.out.println(version + ": " + s + " the same, " + d + " not");
                same += s;
                different += d;
            }
        }
        System.out.println("all: " + same + " the same, " + different + " not");
        screen.destroy();
    }

    static void readIndex() throws IOException {
        String now = null;
        Matcher m = Pattern.compile("\"([^\"]+)\": (?:\\{|\"([^\"]+)\")").matcher(text(Files.readAllBytes(ours.resolve("index.json"))));
        while (m.find()) {
            if (m.group(2) == null) {
                now = m.group(1);
            } else {
                index.put(now + " " + m.group(1), m.group(2));
            }
        }
    }

    static List<String> paths() {
        List<String> l = new ArrayList<>();
        for (String k : index.keySet()) {
            if (k.startsWith(version + " ")) {
                l.add(k.substring(version.length() + 1));
            }
        }
        Collections.sort(l);
        return l;
    }

    static String text(byte[] b) {
        return new String(b, StandardCharsets.UTF_8);
    }

    static String read(boolean own, String path) throws IOException {
        if (own) {
            String folder = index.get(version + " " + path);
            return folder == null ? null : text(Files.readAllBytes(ours.resolve(folder).resolve(path)));
        }
        ZipEntry e = game.getEntry("assets/minecraft/" + path);
        if (e == null) {
            return null;
        }
        ByteArrayOutputStream o = new ByteArrayOutputStream();
        try (InputStream i = game.getInputStream(e)) {
            byte[] b = new byte[8192];
            for (int n; (n = i.read(b)) > 0; ) {
                o.write(b, 0, n);
            }
        }
        return text(o.toByteArray());
    }

    static String vertex(String f) throws IOException {
        String n = f.substring(f.lastIndexOf('/') + 1, f.length() - 4), folder = f.substring(0, f.lastIndexOf('/') + 1);
        if (number <= 3 && !(folder + n).matches(".*core/(entity|terrain|gui|glint|lightmap)")) {
            for (String p : paths()) {      // the pairing file that names this fragment shader
                String t = p.startsWith(folder) && p.endsWith(".json") ? read(false, p) : null;
                if (t != null && t.replace("minecraft:", "").matches("(?s).*\"fragment\": *\"(core/|post/|program/)?" + n + "\".*")) {
                    Matcher m = Pattern.compile("\"vertex\": *\"(?:minecraft:)?(?:core/|post/|program/)?([a-z_]+)\"").matcher(t);
                    m.find();
                    return folder + m.group(1) + ".vsh";
                }
            }
        }
        if (n.equals("spiderclip")) {
            return folder + "rotscale.vsh";
        }
        if (n.equals("lightmap") || folder.contains("post")) {
            if (number >= 6) {
                return "shaders/core/" + (number == 11 ? "screentriangle" : "screenquad") + ".vsh";
            }
            if (n.equals("lightmap")) {
                return "shaders/core/blit_screen.vsh";
            }
            return folder + (n.contains("blur") ? "blur" : n.matches("entity_sobel|bits|color_convolve") ? "sobel" : n) + ".vsh";
        }
        return folder + n + ".vsh";
    }

    static String[] options(String path) {
        String n = path.substring(path.lastIndexOf('/') + 1, path.length() - 4);
        switch (n) {
            case "entity":
                return new String[]{"", "ALPHA_CUTOUT 0.1", "ALPHA_CUTOUT 0.1;NO_OVERLAY", "ALPHA_CUTOUT 0.1;EMISSIVE", "PER_FACE_LIGHTING", "NO_CARDINAL_LIGHTING;NO_OVERLAY;EMISSIVE", "APPLY_TEXTURE_MATRIX"};
            case "terrain":
                return new String[]{"", "ALPHA_CUTOUT 0.5"};
            case "item":
                return new String[]{"", "ALPHA_CUTOUT 0.1"};
            case "text":
                return new String[]{"", "IS_GUI", "IS_SEE_THROUGH", "IS_GRAYSCALE", "AFFECTED_BY_FOG_AND_LIGHT", "IS_GRAYSCALE;AFFECTED_BY_FOG_AND_LIGHT"};
            case "rendertype_end_portal":
                return new String[]{"PORTAL_LAYERS 15", "PORTAL_LAYERS 16"};
            default:
                return new String[]{""};
        }
    }

    /** What differs, or null. */
    static String compare(String v, String f, String options) throws IOException {
        StringBuilder said = new StringBuilder();
        float[][] wanted = null;
        String first = null;
        for (int mix = 0; mix < 8; mix++) {
            boolean ov = (mix & 1) != 0, of = (mix & 2) != 0, oi = (mix & 4) != 0;
            String name = (ov ? "o" : "g") + (of ? "o" : "g") + (oi ? "o" : "g");
            int program = 0;
            try {
                program = link(source(ov, oi, v, options), source(of, oi, f, options));
            } catch (IllegalStateException e) {
                // The game's 26.4 terrain takes its corners from a buffer; Core replaces that part itself.
                if (!(v.endsWith("core/terrain.vsh") && number == 11 && !ov)) {
                    said.append(name).append(": ").append(e.getMessage()).append("; ");
                }
                continue;
            }
            float[][] got = new float[ROUNDS][];
            for (int r = 0; r < ROUNDS; r++) {
                got[r] = draw(program, r, v);
            }
            GL20.glDeleteProgram(program);
            if (wanted == null) {
                wanted = got;
                first = name;
                int drawn = 0;
                for (float[] g : got) {
                    for (int i = 0; i < g.length; i += 4) {
                        drawn += g[i] != -7 ? 1 : 0;
                    }
                }
                if (drawn < SIZE * SIZE / 4) {
                    said.append("only ").append(drawn).append(" pixels drawn; ");
                }
                continue;
            }
            int off = 0, all = 0;
            float most = 0;
            for (int r = 0; r < ROUNDS; r++) {
                for (int i = 0; i < got[r].length; i += 4) {
                    if (wanted[r][i] == -7 && got[r][i] == -7) {
                        continue;
                    }
                    all++;
                    float x = 0;
                    for (int c = 0; c < 4; c++) {
                        float p = got[r][i + c], q = wanted[r][i + c];
                        x = Math.max(x, Float.isNaN(q) ? 0 /* the game divides by 0 there */ : Float.isNaN(p) ? 9 : p == q ? 0 : Math.abs(p - q));
                    }
                    most = Math.max(most, x);
                    off += x > 0.004f ? 1 : 0;
                }
            }
            if (off > 0) {
                said.append(name).append(" against ").append(first).append(": ").append(off).append(" of ").append(all).append(" pixels, most ").append(most).append("; ");
            }
        }
        return said.length() == 0 ? null : said.toString();
    }

    static String source(boolean own, boolean ownIncludes, String path, String options) throws IOException {
        String t = read(own, path);
        if (t == null) {
            throw new IllegalStateException("no " + path);
        }
        t = included(t, ownIncludes, new HashSet<String>());
        t = t.replace("gl_VertexIndex", "gl_VertexID").replace("#extension GL_GOOGLE_include_directive : require", "");
        StringBuilder b = new StringBuilder();
        for (String o : options.split(";")) {
            if (!o.isEmpty()) {
                b.append("#define ").append(o).append('\n');
            }
        }
        Matcher m = Pattern.compile("(?m)^\\s*#version (\\d+).*$").matcher(t);
        m.find();
        String head = "#version " + m.group(1) + " compatibility\n";
        t = t.replaceAll("(?m)^\\s*#version.*$", "");
        Matcher x = Pattern.compile("(?m)^\\s*#extension.*$").matcher(t);
        Set<String> e = new LinkedHashSet<>();
        while (x.find()) {
            e.add(x.group().trim());
        }
        return head + String.join("\n", e) + "\n" + b + t.replaceAll("(?m)^\\s*#extension.*$", "");
    }

    static String included(String t, boolean own, Set<String> had) throws IOException {
        Matcher m = Pattern.compile("(?m)^[ \\t]*#(?:moj_import|include)[ \\t]+[<\"](?:minecraft:)?([^>\"]+)[>\"].*$").matcher(t);
        StringBuffer b = new StringBuffer();
        while (m.find()) {
            String p = "shaders/include/" + m.group(1), i = had.add(p) ? read(own, p) : "";
            if (i == null) {
                i = read(!own, p);
            }
            if (i == null) {
                throw new IllegalStateException("no " + p);
            }
            m.appendReplacement(b, Matcher.quoteReplacement(included(i, own, had).replaceAll("(?m)^\\s*#version.*$", "")));
        }
        return m.appendTail(b).toString();
    }

    static int link(String v, String f) {
        int p = GL20.glCreateProgram();
        for (int i = 0; i < 2; i++) {
            int s = GL20.glCreateShader(i == 0 ? GL20.GL_VERTEX_SHADER : GL20.GL_FRAGMENT_SHADER);
            GL20.glShaderSource(s, i == 0 ? v : f);
            GL20.glCompileShader(s);
            if (GL20.glGetShaderi(s, GL20.GL_COMPILE_STATUS) == 0) {
                throw new IllegalStateException((i == 0 ? "vertex " : "fragment ") + GL20.glGetShaderInfoLog(s, 400).replace('\n', ' '));
            }
            GL20.glAttachShader(p, s);
        }
        GL20.glLinkProgram(p);
        if (GL20.glGetProgrami(p, GL20.GL_LINK_STATUS) == 0) {
            throw new IllegalStateException("link " + GL20.glGetProgramInfoLog(p, 400).replace('\n', ' '));
        }
        return p;
    }

    static int target() {
        int f = GL30.glGenFramebuffers(), t = GL11.glGenTextures();
        GL30.glBindFramebuffer(GL30.GL_FRAMEBUFFER, f);
        GL11.glBindTexture(GL11.GL_TEXTURE_2D, t);
        GL11.glTexImage2D(GL11.GL_TEXTURE_2D, 0, GL30.GL_RGBA32F, SIZE, SIZE, 0, GL11.GL_RGBA, GL11.GL_FLOAT, (FloatBuffer) null);
        GL11.glTexParameteri(GL11.GL_TEXTURE_2D, GL11.GL_TEXTURE_MIN_FILTER, GL11.GL_NEAREST);
        GL30.glFramebufferTexture2D(GL30.GL_FRAMEBUFFER, GL30.GL_COLOR_ATTACHMENT0, GL11.GL_TEXTURE_2D, t, 0);
        return f;
    }

    static Random random(String name, int round) {
        return new Random(name.hashCode() * 31L + round * 7919L);
    }

    static float[] row(float... f) {
        return f;
    }

    /** The value of a setting: any that the game could give it. Both sides ask by name, so they get the same. */
    static float[] value(String name, int count, int round, boolean pixels) {
        Random r = random(name, round);
        float x = r.nextFloat();
        switch (name) {
            case "ProjMat":
                if (pixels) {   // the screen's corners in pixels
                    return row(2f / SIZE, 0, 0, 0, 0, 2f / SIZE, 0, 0, 0, 0, -1, 0, -1, -1, 0, 1);
                }
                float n = 0.05f, f = 60, s = 1.3f;
                return row(s, 0, 0, 0, 0, s, 0, 0, 0, 0, -(f + n) / (f - n), -1, 0, 0, -2 * f * n / (f - n), 0);
            case "ModelViewMat":
                float c = (float) Math.cos(x), d = (float) Math.sin(x);
                return row(c, 0, -d, 0, 0, 1, 0, 0, d, 0, c, 0, 0.2f, -0.1f, -7, 1);
            case "TextureMat":
                return row(0.8f, 0.3f, 0, 0, -0.3f, 0.8f, 0, 0, 0, 0, 1, 0, x, 0.4f, 0, 1);
            case "IViewRotMat":
                float g = (float) Math.cos(x), h = (float) Math.sin(x);
                return row(g, h, 0, -h, g, 0, 0, 0, 1);
            case "ColorModulator":
                return row(0.6f + 0.4f * r.nextFloat(), 0.6f + 0.4f * r.nextFloat(), 0.6f + 0.4f * r.nextFloat(), 0.8f + 0.2f * r.nextFloat());
            case "FogStart": case "FogEnvironmentalStart": case "FogRenderDistanceStart":
                return row(1 + 4 * x);
            case "FogEnd": case "FogEnvironmentalEnd": case "FogRenderDistanceEnd": case "FogSkyEnd": case "FogCloudsEnd":
                return row(6 + 4 * x);
            case "FogShape": case "UseBrightLightmap":
                return row(round % 2);
            case "EndPortalLayers":
                return row(15 + round % 2);
            case "UseRgss":
                return row(0);
            case "MenuBlurRadius":
                return row(round);
            case "Radius":
                return row(round == 0 ? 0 : 1 + round * 1.3f);
            case "RadiusMultiplier":
                return row(0.5f + x);
            case "ScreenSize": case "InSize": case "OutSize":
                return row(SIZE, SIZE);
            case "TextureSize":
                return row(64, 64);
            case "LineWidth":
                return row(6);
            case "CameraBlockPos":
                return row(100, 64, -30);
            case "ChunkPosition":
                return row(101, 64, -31);
            case "CameraOffset": case "ModelOffset": case "ChunkOffset": case "CloudOffset":
                return row(x - 0.5f, r.nextFloat() - 0.5f, r.nextFloat() - 0.5f);
            case "CellSize":
                return row(1, 0.7f, 1);
            case "GameTime":
                return row(x);
            case "AmbientLightFactor": case "DarkenWorldFactor": case "BossOverlayWorldDarkeningFactor": case "NightVisionFactor":
                return row(round % 3 == 0 ? 0 : x);
            case "DarknessScale":
                return row(round % 2 == 0 ? 0 : 0.4f * x);
            case "MosaicSize": case "Resolution":
                return row(4 + round);
            case "InRotation":
                return row(round * 40 - 90);
            case "InScale":
                return row(1.2f + x, 1.2f + r.nextFloat());
            case "InOffset":
                return row(-0.1f - 0.3f * x, 0.2f - r.nextFloat());
            case "Scissor":
                return row(0.1f * x, 0.05f, 1 - 0.1f * x, 0.95f);
            case "Vignette":
                return row(0.25f, 0.2f, 0.7f, 0.8f);
            case "BlurDir":
                return round % 2 == 0 ? row(1, 0) : row(0, 1);
            default:
                float[] o = new float[count];
                for (int i = 0; i < count; i++) {
                    o[i] = r.nextFloat();
                }
                if (name.endsWith("_Direction")) {
                    float l = (float) Math.sqrt((o[0] - 0.5f) * (o[0] - 0.5f) + (o[1] - 0.5f) * (o[1] - 0.5f) + (o[2] - 0.5f) * (o[2] - 0.5f));
                    for (int i = 0; i < 3; i++) {
                        o[i] = (o[i] - 0.5f) / l;
                    }
                }
                return o;
        }
    }

    static int size(int type) {
        switch (type) {
            case GL20.GL_FLOAT_VEC2: case GL20.GL_INT_VEC2: return 2;
            case GL20.GL_FLOAT_VEC3: case GL20.GL_INT_VEC3: return 3;
            case GL20.GL_FLOAT_VEC4: case GL20.GL_INT_VEC4: return 4;
            case GL20.GL_FLOAT_MAT3: return 9;
            case GL20.GL_FLOAT_MAT4: return 16;
            default: return 1;
        }
    }

    static boolean whole(int type) {
        return type == GL11.GL_INT || type == GL20.GL_INT_VEC2 || type == GL20.GL_INT_VEC3 || type == GL20.GL_INT_VEC4;
    }

    static final Map<String, Integer> textures = new HashMap<>();

    static int texture(String name, int round) {
        String key = name + round;
        if (textures.containsKey(key)) {
            return textures.get(key);
        }
        Random r = random(name, round);
        int t = GL11.glGenTextures(), n = name.equals("Sampler2") || name.equals("Sampler1") ? 16 : 64;
        ByteBuffer b = BufferUtils.createByteBuffer(n * n * 4);
        int[] clear = {0, 12, 60, 180, 255, 255};
        for (int i = 0; i < n * n; i++) {
            b.put((byte) r.nextInt(256)).put((byte) r.nextInt(256)).put((byte) r.nextInt(256)).put((byte) clear[r.nextInt(6)]);
        }
        b.flip();
        GL11.glBindTexture(GL11.GL_TEXTURE_2D, t);
        GL11.glTexImage2D(GL11.GL_TEXTURE_2D, 0, GL11.GL_RGBA8, n, n, 0, GL11.GL_RGBA, GL11.GL_UNSIGNED_BYTE, b);
        int filter = name.equals("Sampler0") ? GL11.GL_NEAREST : GL11.GL_LINEAR;
        GL11.glTexParameteri(GL11.GL_TEXTURE_2D, GL11.GL_TEXTURE_MIN_FILTER, filter);
        GL11.glTexParameteri(GL11.GL_TEXTURE_2D, GL11.GL_TEXTURE_MAG_FILTER, filter);
        textures.put(key, t);
        return t;
    }

    static int faces(int round) {
        Integer had = textures.get("faces" + round);
        if (had != null) {
            return had;
        }
        Random r = random("faces", round);
        ByteBuffer b = BufferUtils.createByteBuffer(CORNERS);
        for (int i = 0; i < CORNERS / 3; i++) {
            b.put((byte) (r.nextInt(4) - 2)).put((byte) (r.nextInt(4) - 2)).put((byte) (r.nextInt(6) | (r.nextInt(16) << 4)));
        }
        b.flip();
        int buffer = GL15.glGenBuffers(), t = GL11.glGenTextures();
        GL15.glBindBuffer(GL31.GL_TEXTURE_BUFFER, buffer);
        GL15.glBufferData(GL31.GL_TEXTURE_BUFFER, b, GL15.GL_STATIC_DRAW);
        GL11.glBindTexture(GL31.GL_TEXTURE_BUFFER, t);
        GL31.glTexBuffer(GL31.GL_TEXTURE_BUFFER, GL30.GL_R8I, buffer);
        textures.put("faces" + round, t);
        return t;
    }

    static float[] draw(int program, int round, String vertex) {
        GL20.glUseProgram(program);
        boolean effect = !vertex.contains("/core/") || vertex.contains("blit_screen"), quad = false, pixels = effect && number <= 3 && !vertex.contains("blit_screen");
        List<Integer> buffers = new ArrayList<>();
        int n = GL20.glGetProgrami(program, GL20.GL_ACTIVE_UNIFORMS), unit = 0;
        Map<Integer, ByteBuffer> blocks = new HashMap<>();
        IntBuffer one = BufferUtils.createIntBuffer(1);
        for (int i = 0; i < n; i++) {
            String full = GL20.glGetActiveUniform(program, i, 200);
            int type = GL20.glGetActiveUniformType(program, i), at = GL20.glGetUniformLocation(program, full);
            String name = full.substring(full.lastIndexOf('.') + 1);
            if (type == GL20.GL_SAMPLER_2D) {
                GL13.glActiveTexture(GL13.GL_TEXTURE0 + unit);
                GL11.glBindTexture(GL11.GL_TEXTURE_2D, texture(name, round));
                GL20.glUniform1i(at, unit++);
                continue;
            }
            if (type == 0x8DD0 /* an isamplerBuffer */) {
                GL13.glActiveTexture(GL13.GL_TEXTURE0 + unit);
                GL11.glBindTexture(GL31.GL_TEXTURE_BUFFER, faces(round));
                GL20.glUniform1i(at, unit++);
                continue;
            }
            float[] f = value(name, size(type), round, effect);
            if (at < 0) {
                IntBuffer which = BufferUtils.createIntBuffer(1);
                which.put(0, i);
                GL31.glGetActiveUniforms(program, which, GL31.GL_UNIFORM_BLOCK_INDEX, one);
                int block = one.get(0);
                GL31.glGetActiveUniforms(program, which, GL31.GL_UNIFORM_OFFSET, one);
                int offset = one.get(0);
                ByteBuffer b = blocks.get(block);
                if (b == null) {
                    blocks.put(block, b = BufferUtils.createByteBuffer(1024));
                }
                for (int c = 0; c < size(type); c++) {
                    if (whole(type)) {
                        b.putInt(offset + c * 4, (int) f[c]);
                    } else {
                        b.putFloat(offset + c * 4, f[c]);
                    }
                }
                continue;
            }
            FloatBuffer b = BufferUtils.createFloatBuffer(16);
            b.put(f, 0, size(type)).flip();
            switch (type) {
                case GL11.GL_FLOAT: GL20.glUniform1(at, b); break;
                case GL20.GL_FLOAT_VEC2: GL20.glUniform2(at, b); break;
                case GL20.GL_FLOAT_VEC3: GL20.glUniform3(at, b); break;
                case GL20.GL_FLOAT_VEC4: GL20.glUniform4(at, b); break;
                case GL20.GL_FLOAT_MAT3: GL20.glUniformMatrix3(at, false, b); break;
                case GL20.GL_FLOAT_MAT4: GL20.glUniformMatrix4(at, false, b); break;
                case GL11.GL_INT: GL20.glUniform1i(at, (int) f[0]); break;
                default: throw new IllegalStateException("setting " + full);
            }
        }
        for (Map.Entry<Integer, ByteBuffer> e : blocks.entrySet()) {
            int b = GL15.glGenBuffers();
            buffers.add(b);
            GL15.glBindBuffer(GL31.GL_UNIFORM_BUFFER, b);
            GL15.glBufferData(GL31.GL_UNIFORM_BUFFER, e.getValue(), GL15.GL_STREAM_DRAW);
            GL31.glUniformBlockBinding(program, e.getKey(), e.getKey());
            GL30.glBindBufferBase(GL31.GL_UNIFORM_BUFFER, e.getKey(), b);
        }
        int attributes = GL20.glGetProgrami(program, GL20.GL_ACTIVE_ATTRIBUTES);
        List<Integer> on = new ArrayList<>();
        for (int i = 0; i < attributes; i++) {
            String name = GL20.glGetActiveAttrib(program, i, 100);
            if (name.startsWith("gl_")) {
                continue;
            }
            int type = GL20.glGetActiveAttribType(program, i), at = GL20.glGetAttribLocation(program, name), size = size(type);
            ByteBuffer b = BufferUtils.createByteBuffer(CORNERS * 16);
            Random r = random(name, round);
            for (int c = 0; c < CORNERS; c++) {
                float[] f = new float[4];
                if (name.equals("Position") && effect) {
                    quad = true;
                    int s = pixels ? SIZE : 1;
                    f = row(c % 4 == 1 || c % 4 == 2 ? s : 0, c % 4 >= 2 ? s : 0, 0, 1);
                } else if (name.equals("Position")) {
                    f = row(r.nextFloat() * 8 - 4, r.nextFloat() * 8 - 4, r.nextFloat() * 8 - 4, 1);
                } else if (name.equals("UV1") || name.equals("UV2")) {
                    int most = name.equals("UV1") ? 16 : 241;
                    f = row(r.nextInt(most), r.nextInt(most), 0, 0);
                } else if (name.equals("Normal")) {
                    f = row(r.nextFloat() * 2 - 1, r.nextFloat() * 2 - 1, r.nextFloat() * 2 - 1, 0);
                    float l = (float) Math.sqrt(f[0] * f[0] + f[1] * f[1] + f[2] * f[2]);
                    f = row(f[0] / l, f[1] / l, f[2] / l, 0);
                } else if (name.equals("LineWidth")) {
                    f = row(6, 0, 0, 0);
                } else {
                    for (int k = 0; k < 4; k++) {
                        f[k] = r.nextFloat();
                    }
                }
                for (int k = 0; k < size; k++) {
                    if (whole(type)) {
                        b.putInt((int) f[k]);
                    } else {
                        b.putFloat(f[k]);
                    }
                }
            }
            b.flip();
            int buffer = GL15.glGenBuffers();
            buffers.add(buffer);
            GL15.glBindBuffer(GL15.GL_ARRAY_BUFFER, buffer);
            GL15.glBufferData(GL15.GL_ARRAY_BUFFER, b, GL15.GL_STREAM_DRAW);
            if (whole(type)) {
                GL30.glVertexAttribIPointer(at, size, GL11.GL_INT, 0, 0);
            } else {
                GL20.glVertexAttribPointer(at, size, GL11.GL_FLOAT, false, 0, 0);
            }
            GL20.glEnableVertexAttribArray(at);
            on.add(at);
        }
        GL11.glClearColor(-7, -7, -7, -7);
        GL11.glClear(GL11.GL_COLOR_BUFFER_BIT);
        boolean triangle = vertex.contains("screenquad") && number >= 6 || vertex.contains("screentriangle") || vertex.contains("rotscale") && number >= 6;
        GL11.glDrawArrays(triangle ? GL11.GL_TRIANGLES : GL11.GL_QUADS, 0, triangle ? 3 : quad ? 4 : CORNERS);
        FloatBuffer out = BufferUtils.createFloatBuffer(SIZE * SIZE * 4);
        GL11.glReadPixels(0, 0, SIZE, SIZE, GL11.GL_RGBA, GL11.GL_FLOAT, out);
        for (int at : on) {
            GL20.glDisableVertexAttribArray(at);
        }
        for (int b : buffers) {
            GL15.glDeleteBuffers(b);
        }
        int error = GL11.glGetError();
        if (error != 0) {
            throw new IllegalStateException("GL error " + error);
        }
        float[] f = new float[SIZE * SIZE * 4];
        out.get(f);
        return f;
    }
}
