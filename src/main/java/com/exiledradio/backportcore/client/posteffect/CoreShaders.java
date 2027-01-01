package com.exiledradio.backportcore.client.posteffect;

import com.exiledradio.backportcore.BackportCore;
import com.exiledradio.backportcore.client.modernpacks.ModernPack;
import com.exiledradio.backportcore.client.modernpacks.ModernPacks;
import com.exiledradio.backportcore.presentation.LightmapColors;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;

import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.BufferBuilder;
import net.minecraft.client.renderer.GLAllocation;
import net.minecraft.client.renderer.GlStateManager;
import net.minecraft.client.renderer.OpenGlHelper;
import net.minecraft.client.renderer.texture.DynamicTexture;
import net.minecraft.client.renderer.texture.SimpleTexture;
import net.minecraft.client.renderer.texture.TextureManager;
import net.minecraft.client.renderer.vertex.DefaultVertexFormats;
import net.minecraft.client.resources.IResource;
import net.minecraft.entity.EntityLivingBase;
import net.minecraft.entity.monster.EntityCreeper;
import net.minecraft.util.ResourceLocation;
import net.minecraftforge.client.event.RenderLivingEvent;
import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.fml.common.eventhandler.EventPriority;
import net.minecraftforge.fml.common.eventhandler.SubscribeEvent;
import net.minecraftforge.fml.common.gameevent.TickEvent;

import org.lwjgl.BufferUtils;
import org.lwjgl.opengl.GL11;
import org.lwjgl.opengl.GL13;
import org.lwjgl.opengl.GL15;
import org.lwjgl.opengl.GL20;
import org.lwjgl.opengl.GL30;
import org.lwjgl.opengl.GL31;
import org.lwjgl.util.vector.Matrix4f;

import javax.annotation.Nullable;
import java.io.IOException;
import java.lang.reflect.Field;
import java.nio.ByteBuffer;
import java.nio.FloatBuffer;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeSet;

/**
 * Resource packs' {@code shaders/core/} (1.17 to 26.4) around 1.12.2's own drawing. Patch P194 says what is being drawn
 * ({@link #begin}, {@link #end}) and calls {@link #before} and {@link #after} around 1.12.2's two ways to draw
 * ({@code GlStateManager.glDrawArrays} and {@code callList}); when a picked pack has the shader today's game draws such a
 * thing with, its program is bound for the draw ({@link CoreSource}). Everything no pack changes is drawn as ever, and with
 * no such pack each hook is one read of a field.
 *
 * <p>Off while an OptiFine shader pack is on. A shader the driver refuses is logged once and not used.
 *
 * @since 1.9.0
 */
public final class CoreShaders {

    // What is being drawn; the numbers are in P194's patch.
    public static final int SKY = 1;
    public static final int CLOUDS = 2;
    public static final int ENTITIES = 3;
    public static final int TERRAIN = 4;
    public static final int LINES = 5;
    public static final int BORDER = 6;
    public static final int CRUMBLING = 7;
    public static final int PARTICLES = 8;
    public static final int WEATHER = 9;
    public static final int HAND = 10;
    public static final int TEXT = 11;
    public static final int ITEM = 12;
    public static final int GLINT = 13;
    public static final int PORTAL = 14;
    public static final int BEAM = 15;
    public static final int LEASH = 16;
    public static final int SHADOW = 17;
    public static final int LIGHTNING = 18;
    public static final int ARMOR = 19;
    private static final int GUI = 0;

    /** A texture unit 1.12.2 leaves alone. */
    private static final int SPARE_UNIT = 5;
    private static final int WHITE_UNIT = 6;
    /** {@code OverlayTexture.NO_OVERLAY}: column 0, row 10. */
    private static final int NO_OVERLAY = 10;

    /** True while a picked pack has core shaders. */
    private static boolean on;

    private static final int[] STACK = new int[64];
    private static int depth;
    private static boolean inWorld;
    private static int terrainLayer;
    private static ShaderProgram bound;
    /** Text is drawn letter by letter: its program stays bound from begin to end. */
    private static boolean held;
    /** A line under or through the text: drawn without it. */
    private static boolean paused;
    private static int portalPass;
    private static boolean portalHidden;

    private static final Map<String, ShaderProgram> PROGRAMS = new HashMap<String, ShaderProgram>();
    private static final Set<String> NONE = new HashSet<String>();
    private static final Set<String> LOGGED = new HashSet<String>();
    /** For the tests: names of the shaders bound since the last look. */
    public static final Set<String> USED = Collections.synchronizedSet(new HashSet<String>());

    private static final Frame FRAME = new Frame();
    private static int frame;
    private static final Map<ShaderProgram, Integer> FRAME_OF = new HashMap<ShaderProgram, Integer>();
    private static final Map<ShaderProgram, Object> VIEW_OF = new HashMap<ShaderProgram, Object>();
    private static double[] worldView = moved(0);
    private static double[] worldViewInverse = moved(0);
    private static final double[] HAND_VIEW = moved(0);
    /** 1.12.2 draws a GUI 2000 behind; its layers are what is left. */
    private static final double[] GUI_VIEW = moved(-2000);
    private static final double[] GUI_VIEW_INVERSE = moved(2000);
    private static int hurt = NO_OVERLAY;
    private static int overlay;
    private static int white;
    /** {@link #guiPictures} and {@link #cloudFaces}, asked once a reload. */
    private static String guiPictures;
    private static Boolean cloudFaces;
    private static Boolean cloudCells;

    private static Field shaderPack;
    private static boolean shaderPackLooked;

    private static int cloudBuffer;
    private static int cloudTexture;

    private CoreShaders() {
    }

    private static double[] moved(double z) {
        return new double[] {1, 0, 0, 0, 0, 1, 0, 0, 0, 0, 1, 0, 0, 0, z, 1};
    }

    // ---- files

    public static void init() {
        MinecraftForge.EVENT_BUS.register(new CoreShaders());
    }

    /** Resources are read again. */
    public static void reload() {
        for (ShaderProgram p : PROGRAMS.values()) {
            p.delete();
        }
        PROGRAMS.clear();
        NONE.clear();
        FRAME_OF.clear();
        VIEW_OF.clear();
        LOGGED.clear();
        guiPictures = null;
        cloudFaces = null;
        cloudCells = null;
        Set<String> files = new TreeSet<String>();
        for (String s : new String[] {".vsh", ".fsh", ".json"}) {
            files.addAll(ModernPacks.files("shaders/core/", s));
        }
        files.addAll(ModernPacks.files("shaders/include/", ".glsl"));
        on = !files.isEmpty() && OpenGlHelper.shadersSupported;
        if (on) {
            BackportCore.LOGGER.info("Core shaders from resource packs: {}", files);
        }
    }

    public static boolean on() {
        return on;
    }

    /** @return true while an OptiFine shader pack is on: it draws the world with its own programs */
    public static boolean optifineShaders() {
        if (!shaderPackLooked) {
            shaderPackLooked = true;
            try {
                shaderPack = Class.forName("net.optifine.shaders.Shaders").getField("shaderPackLoaded");
            } catch (Throwable t) {
                shaderPack = null; // no OptiFine
            }
        }
        try {
            return shaderPack != null && shaderPack.getBoolean(null);
        } catch (IllegalAccessException e) {
            return false;
        }
    }

    /** @return the version of the pack that has this file, or null when none has */
    @Nullable
    private static ChainFile.Era era(ResourceLocation file) {
        try (IResource r = ModernPacks.shaderFile(Minecraft.getMinecraft().getResourceManager(), file)) {
            ModernPack view = ModernPacks.viewNamed(r.getResourcePackName());
            return view == null ? ChainFile.Era.V264 : ChainFile.Era.of(view.newestFormat());
        } catch (IOException | RuntimeException e) {
            return null;
        }
    }

    /** The version a pack's shader is for, or null when no pack has it: vanilla's is not worth a program. */
    @Nullable
    private static ChainFile.Era era(String name) {
        for (String s : new String[] {".fsh", ".vsh", ".json"}) {
            ChainFile.Era e = era(new ResourceLocation("shaders/core/" + name + s));
            if (e != null) {
                return e;
            }
        }
        return null;
    }

    /** A pack that changes only an include: 26.4 builds every shader that imports it with it. */
    @Nullable
    private static ChainFile.Era includes() {
        for (String id : ModernPacks.files("shaders/include/", ".glsl")) {
            ChainFile.Era e = !id.startsWith("minecraft:") ? null
                    : era(new ResourceLocation("shaders/include/" + id.substring("minecraft:".length()) + ".glsl"));
            if (e != null) {
                return e;
            }
        }
        return null;
    }

    private static boolean inVanilla(ChainFile.Era era, String name) {
        for (String s : new String[] {".fsh", ".vsh", ".json"}) {
            if (OwnShaderFiles.has(era, "shaders/core/" + name + s)) {
                return true;
            }
        }
        return false;
    }

    /**
     * @param key     what the program draws, for the log too
     * @param defines as 26.4's pipeline has them, {@code NAME VALUE}
     * @param names   the shader's names, newest first
     */
    @Nullable
    private static ShaderProgram program(String key, CoreSource.Space space, String defines, String... names) {
        ShaderProgram have = PROGRAMS.get(key);
        if (have != null || NONE.contains(key)) {
            return have;
        }
        Map<String, String> define = new HashMap<String, String>();
        for (String d : defines.isEmpty() ? new String[0] : defines.split(",")) {
            int sp = d.indexOf(' ');
            define.put(sp < 0 ? d : d.substring(0, sp), sp < 0 ? "" : d.substring(sp + 1));
        }
        for (int pass = 0; pass < 2; pass++) {
            for (String name : names) {
                ChainFile.Era era = pass == 0 ? era(name) : includes();
                if (era == null || pass == 1 && !inVanilla(era, name)) {
                    continue;
                }
                List<String> errors = new ArrayList<String>();
                ShaderProgram p = load(name, era, space, define, errors, pass == 1);
                if (p != null) {
                    BackportCore.LOGGER.info("Core shader {} ({}) draws {}{}", name, era.folder, key, p.translated() ? ", in GLSL 1.20" : "");
                    p.name = name;
                    PROGRAMS.put(key, p);
                    return p;
                }
                if (!errors.isEmpty() && LOGGED.add(name)) {
                    BackportCore.LOGGER.warn("Core shader {} of a resource pack does not work here, so 1.12.2 draws {}: {}", name, key, errors);
                }
            }
        }
        NONE.add(key);
        return null;
    }

    @Nullable
    private static ShaderProgram load(String name, ChainFile.Era era, CoreSource.Space space, Map<String, String> define, List<String> errors,
            boolean includes) {
        int program = ShaderProgram.current();
        try {
            ShaderFiles files = new ShaderFiles(Minecraft.getMinecraft().getResourceManager());
            String vertex = "core/" + name;
            String fragment = vertex;
            Map<String, String> defines = new HashMap<String, String>(define);
            if (era.compareTo(ChainFile.Era.V1214) <= 0) { // the file that pairs them
                JsonObject o = files.read("core", new ResourceLocation("core/" + name), era);
                if (o != null) {
                    vertex = part(o, "vertex", vertex);
                    fragment = part(o, "fragment", fragment);
                    JsonObject more = o.has("defines") ? o.getAsJsonObject("defines") : new JsonObject();
                    if (more.has("values")) {
                        for (Map.Entry<String, JsonElement> e : more.getAsJsonObject("values").entrySet()) {
                            defines.put(e.getKey(), e.getValue().getAsString());
                        }
                    }
                    if (more.has("flags")) {
                        for (JsonElement e : more.getAsJsonArray("flags")) {
                            defines.put(e.getAsString(), "");
                        }
                    }
                }
            } else if (space == CoreSource.Space.SCREEN) {
                vertex = era == ChainFile.Era.V264 ? "core/screentriangle"
                        : era.compareTo(ChainFile.Era.V12110) >= 0 ? "core/screenquad" : "core/blit_screen";
            }
            ShaderProgram p = files.linkCore(new ResourceLocation(vertex), new ResourceLocation(fragment), era, space, defines, errors);
            if (p != null && includes && !files.ownInclude) {
                p.delete(); // nothing of the pack's in it
                return null;
            }
            return p;
        } catch (RuntimeException e) {
            errors.add(e.toString());
            return null;
        } finally {
            GL20.glUseProgram(program);
        }
    }

    private static String part(JsonObject o, String key, String or) {
        if (!o.has(key)) {
            return or;
        }
        String s = o.get(key).getAsString();
        s = s.startsWith("minecraft:") ? s.substring("minecraft:".length()) : s;
        return s.contains("/") ? s : "core/" + s;
    }

    // ---- what is being drawn (P194)

    public static void begin(int what) {
        if (!on) {
            return;
        }
        if (depth < STACK.length) {
            STACK[depth] = what;
        }
        depth++;
        if (what == TEXT && bound == null) {
            before();
            held = bound != null;
        } else if (what == PORTAL) {
            portalPass = 0;
        }
    }

    public static void end() {
        if (!on || depth == 0) {
            return;
        }
        depth--;
        if (held && (depth >= STACK.length || STACK[depth] == TEXT)) {
            held = false;
            unbind();
        }
    }

    /** {@code RenderGlobal.renderBlockLayer}, its layer as the ordinal. */
    public static void terrain(int layer) {
        terrainLayer = layer & 3;
        begin(TERRAIN);
    }

    /** @return true when a picked pack's own shader draws the blocks */
    public static boolean drawsTerrain() {
        return on && pick(TERRAIN) != null;
    }

    /** {@code ActiveRenderInfo.updateRenderInfo}: the camera is set up, the world follows. */
    public static void camera() {
        if (!on) {
            return;
        }
        FloatBuffer b = BufferUtils.createFloatBuffer(16);
        GL11.glGetFloat(GL11.GL_MODELVIEW_MATRIX, b);
        double[] m = new double[16];
        for (int i = 0; i < 16; i++) {
            m[i] = b.get(i);
        }
        m[12] = 0;
        m[13] = 0;
        m[14] = 0;
        worldView = m;
        worldViewInverse = inverse(m);
        newFrame();
        inWorld = true;
    }

    private static void newFrame() {
        worldDone();
        frame++;
        Minecraft mc = Minecraft.getMinecraft();
        FRAME.update(mc, mc.displayWidth, mc.displayHeight);
    }

    /** P193: the world is drawn, the GUI follows. */
    public static void worldDone() {
        inWorld = false;
        depth = 0;
        if (held) {
            held = false;
            unbind();
        }
    }

    @SubscribeEvent
    public void frame(TickEvent.RenderTickEvent event) {
        if (on && event.phase == TickEvent.Phase.START) {
            newFrame();
        }
    }

    private static double[] inverse(double[] d) {
        FloatBuffer b = BufferUtils.createFloatBuffer(16);
        for (int i = 0; i < 16; i++) {
            b.put(i, (float) d[i]);
        }
        Matrix4f m = new Matrix4f();
        m.load(b);
        m.invert();
        b.clear();
        m.store(b);
        double[] out = new double[16];
        for (int i = 0; i < 16; i++) {
            out[i] = b.get(i);
        }
        return out;
    }

    /** {@code OverlayTexture.pack(getWhiteOverlayProgress, hurtTime > 0 || deathTime > 0)}. */
    @SubscribeEvent(priority = EventPriority.LOWEST)
    public void living(RenderLivingEvent.Pre<?> event) {
        if (on) {
            EntityLivingBase e = event.getEntity();
            float white = 0.0F;
            if (e instanceof EntityCreeper) {
                float f = ((EntityCreeper) e).getCreeperFlashIntensity(event.getPartialRenderTick());
                white = (int) (f * 10.0F) % 2 == 0 ? 0.0F : Math.max(0.5F, Math.min(1.0F, f));
            }
            hurt = (int) (white * 15.0F) << 8 | (e.hurtTime > 0 || e.deathTime > 0 ? 3 : NO_OVERLAY);
        }
    }

    @SubscribeEvent(priority = EventPriority.HIGHEST)
    public void livingDone(RenderLivingEvent.Post<?> event) {
        hurt = NO_OVERLAY;
    }

    @Nullable
    private static ShaderProgram pick(int what) {
        boolean texture = GL11.glIsEnabled(GL11.GL_TEXTURE_COORD_ARRAY);
        boolean color = GL11.glIsEnabled(GL11.GL_COLOR_ARRAY);
        CoreSource.Space model = CoreSource.Space.MODEL;
        switch (what) {
            case GUI:
                if (!texture) {
                    return program("the GUI's shapes", model, "", "gui", "rendertype_gui", "position_color");
                }
                return color ? program("the GUI's colored pictures", model, "", "position_tex_color")
                        : program("the GUI's pictures", model, "", guiPictures());
            case SKY:
                if (texture) {
                    return program("the sun and the moon", model, "", "position_tex");
                }
                if (color) {
                    return program("the sunrise", model, "", "position_color");
                }
                // 1.12.2 blends the stars and not the sky.
                return GL11.glIsEnabled(GL11.GL_BLEND) ? program("the stars", model, "", "stars", "position")
                        : program("the sky", model, "", "sky", "position");
            case CLOUDS:
                return program("the clouds", model, "", "rendertype_clouds");
            case TERRAIN: {
                String define = terrainLayer == 0 ? "" : terrainLayer == 3 ? "ALPHA_CUTOUT 0.01" : "ALPHA_CUTOUT 0.5";
                String[] old = {"rendertype_solid", "rendertype_cutout_mipped", "rendertype_cutout", "rendertype_translucent"};
                String[] called = {"solid blocks", "cutout mipped blocks", "cutout blocks", "translucent blocks"};
                return program(called[terrainLayer], CoreSource.Space.CHUNK, define, "terrain", old[terrainLayer]);
            }
            case BORDER:
                return program("the world border", model, "", "world_border", "rendertype_world_border");
            case CRUMBLING:
                return program("cracks", model, "", "rendertype_crumbling");
            case PARTICLES:
            case WEATHER:
                return program("particles", model, "", "particle");
            case TEXT:
                return inWorld ? program("text in the world", model, "AFFECTED_BY_FOG_AND_LIGHT", "text", "rendertype_text")
                        : program("text", model, "", "text", "rendertype_text");
            case ITEM:
                return program("items", model, "ALPHA_CUTOUT 0.1", "item", "rendertype_item_entity_translucent_cull", "rendertype_entity_translucent_cull");
            case GLINT:
                return program("glint", model, "", "glint", "rendertype_entity_glint", "rendertype_glint");
            case PORTAL:
                return program("end portals", model, "PORTAL_LAYERS 15", "rendertype_end_portal");
            case BEAM:
                return program("beacon beams", model, "", "rendertype_beacon_beam");
            case LEASH:
                return program("leads", model, "", "rendertype_leash");
            case SHADOW:
                return program("entity shadows", model, "", "rendertype_entity_shadow");
            case LIGHTNING:
                return program("lightning", model, "", "rendertype_lightning");
            case ARMOR:
                return program("armor", model, "ALPHA_CUTOUT 0.1,NO_OVERLAY", "entity", "rendertype_armor_cutout_no_cull");
            case ENTITIES:
            case HAND:
                if (!GL11.glIsEnabled(GL11.GL_TEXTURE_2D) || outlining()) {
                    return null;
                }
                return GL11.glIsEnabled(GL11.GL_BLEND)
                        ? program("translucent entities", model, "ALPHA_CUTOUT 0.1", "entity", "rendertype_entity_translucent",
                                "rendertype_entity_translucent_cull")
                        : program("entities", model, "ALPHA_CUTOUT 0.1", "entity", "rendertype_entity_cutout_no_cull", "rendertype_entity_cutout",
                                "rendertype_entity_solid");
            default:
                return null;
        }
    }

    /** {@code GlStateManager.enableOutlineMode}: glowing mobs, in one color each. */
    private static boolean outlining() {
        return GL11.glGetTexEnvi(GL11.GL_TEXTURE_ENV, GL11.GL_TEXTURE_ENV_MODE) == GL13.GL_COMBINE
                && GL11.glGetTexEnvi(GL11.GL_TEXTURE_ENV, GL13.GL_COMBINE_RGB) == GL11.GL_REPLACE;
    }

    /** Since 1.21.2 a GUI's pictures are drawn with {@code position_tex_color}. */
    private static String guiPictures() {
        if (guiPictures == null) {
            ChainFile.Era e = era("position_tex");
            guiPictures = e != null && e.compareTo(ChainFile.Era.V1214) < 0 ? "position_tex" : "position_tex_color";
        }
        return guiPictures;
    }

    // ---- a draw

    /** P194: before {@code glDrawArrays}. */
    public static void before() {
        draw(GUI);
    }

    /** P194: before {@code callList}: outside the world that is a mob or a chest in a GUI. */
    public static void beforeList() {
        draw(ENTITIES);
    }

    private static void draw(int gui) {
        if (held && !paused && !GL11.glIsEnabled(GL11.GL_TEXTURE_2D)) {
            paused = true;
            GL20.glUseProgram(0);
            return;
        }
        if (!on || bound != null || depth == 0 && inWorld || depth > STACK.length) {
            return;
        }
        int what = depth == 0 ? gui : STACK[depth - 1];
        // Display lists being written, another mod's program (or 1.12.2's own), OptiFine's shaders: not ours.
        if (optifineShaders() || GL11.glGetInteger(GL11.GL_LIST_INDEX) != 0 || ShaderProgram.current() != 0) {
            return;
        }
        ShaderProgram p = pick(what);
        if (p == null) {
            return;
        }
        bind(p, what);
        if (what == PORTAL && portalPass++ > 0) {
            // 1.12.2's other layers: today's shader drew them all in one.
            GL11.glPushAttrib(GL11.GL_COLOR_BUFFER_BIT | GL11.GL_DEPTH_BUFFER_BIT);
            GL11.glColorMask(false, false, false, false);
            GL11.glDepthMask(false);
            portalHidden = true;
        }
    }

    /** P194: after it. */
    public static void after() {
        if (paused) {
            paused = false;
            bound.use();
            return;
        }
        if (bound != null && !held) {
            if (portalHidden) {
                portalHidden = false;
                GL11.glPopAttrib();
            }
            unbind();
        }
    }

    private static void unbind() {
        bound = null;
        paused = false;
        GL20.glUseProgram(0);
    }

    private static void bind(ShaderProgram p, int what) {
        bound = p;
        USED.add(p.name);
        p.use();
        double[] view = !inWorld ? GUI_VIEW : what == HAND ? HAND_VIEW : worldView;
        if (VIEW_OF.put(p, view) != view) {
            p.set("bc_View", view);
            p.set("bc_ViewInv", !inWorld ? GUI_VIEW_INVERSE : what == HAND ? HAND_VIEW : worldViewInverse);
        }
        Integer drawn = FRAME_OF.put(p, frame);
        if (drawn == null) {
            p.sampler("Sampler0", 0);
            p.sampler("Sampler1", SPARE_UNIT);
        }
        if (drawn == null || drawn != frame) {
            for (Map.Entry<String, double[]> e : FRAME.values().entrySet()) {
                p.set(e.getKey(), e.getValue());
            }
            // Window.getAppropriateLineWidth
            p.set("bc_LineWidth", new double[] {Math.max(2.5, Minecraft.getMinecraft().displayWidth / 1920.0 * 2.5)});
        }
        boolean fog = GL11.glIsEnabled(GL11.GL_FOG);
        p.set("bc_FogOn", new double[] {fog ? 1 : 0});
        if (fog) {
            boolean linear = GL11.glGetInteger(GL11.GL_FOG_MODE) == GL11.GL_LINEAR;
            // 1.12.2's thick fogs are exponential: a straight one that is as thick halfway.
            p.set("bc_FogRange", linear ? new double[] {GL11.glGetFloat(GL11.GL_FOG_START), GL11.glGetFloat(GL11.GL_FOG_END)}
                    : new double[] {0, 1.4 / Math.max(1.0E-4, GL11.glGetFloat(GL11.GL_FOG_DENSITY))});
        } else {
            p.set("bc_FogRange", new double[] {1.0E6, 2.0E6});
        }
        p.set("bc_Lit", new double[] {GL11.glIsEnabled(GL11.GL_LIGHTING) ? 1 : 0});
        if (p.has("Sampler2")) { // the lightmap, or white where 1.12.2 has it off (a GUI)
            boolean lit = lightmapOn();
            p.sampler("Sampler2", lit ? 1 : WHITE_UNIT);
            if (!lit) {
                unit(WHITE_UNIT, white());
            }
        }
        if (what == PORTAL) {
            unit(SPARE_UNIT, texture("textures/entity/end_portal.png"));
            unit(0, texture("textures/environment/end_sky.png"));
        } else if (p.has("Sampler1")) {
            int uv = what == ENTITIES || what == ARMOR ? hurt : NO_OVERLAY;
            p.set("bc_UV1", new double[] {uv >> 8, uv & 255});
            unit(SPARE_UNIT, overlayTexture());
        }
        if (p.has("TextureSize")) { // the block atlas is bound
            p.set("TextureSize", new double[] {GL11.glGetTexLevelParameteri(GL11.GL_TEXTURE_2D, 0, GL11.GL_TEXTURE_WIDTH),
                GL11.glGetTexLevelParameteri(GL11.GL_TEXTURE_2D, 0, GL11.GL_TEXTURE_HEIGHT)});
        }
    }

    private static boolean lightmapOn() {
        int active = GL11.glGetInteger(GL13.GL_ACTIVE_TEXTURE);
        GL13.glActiveTexture(GL13.GL_TEXTURE1);
        boolean is = GL11.glIsEnabled(GL11.GL_TEXTURE_2D);
        GL13.glActiveTexture(active);
        return is;
    }

    private static int white() {
        if (white == 0) {
            ByteBuffer b = BufferUtils.createByteBuffer(16 * 16 * 4);
            while (b.hasRemaining()) {
                b.put((byte) 255);
            }
            b.flip();
            white = upload(b);
        }
        return white;
    }

    private static int upload(ByteBuffer pixels) {
        int before = GL11.glGetInteger(GL11.GL_TEXTURE_BINDING_2D);
        int t = GL11.glGenTextures();
        GL11.glBindTexture(GL11.GL_TEXTURE_2D, t);
        GL11.glTexImage2D(GL11.GL_TEXTURE_2D, 0, GL11.GL_RGBA8, 16, 16, 0, GL11.GL_RGBA, GL11.GL_UNSIGNED_BYTE, pixels);
        Target.filter(false);
        GL11.glBindTexture(GL11.GL_TEXTURE_2D, before);
        return t;
    }

    private static void unit(int unit, int texture) {
        int active = GL11.glGetInteger(GL13.GL_ACTIVE_TEXTURE);
        GL13.glActiveTexture(GL13.GL_TEXTURE0 + unit);
        GL11.glBindTexture(GL11.GL_TEXTURE_2D, texture);
        GL13.glActiveTexture(active);
    }

    private static int texture(String path) {
        ResourceLocation r = new ResourceLocation(path);
        TextureManager t = Minecraft.getMinecraft().getTextureManager();
        if (t.getTexture(r) == null) {
            t.loadTexture(r, new SimpleTexture(r));
        }
        return t.getTexture(r).getGlTextureId();
    }

    /** 26.4's {@code OverlayTexture}: red rows for a hurt mob, white by column for a creeper about to blow. */
    private static int overlayTexture() {
        if (overlay == 0) {
            ByteBuffer b = BufferUtils.createByteBuffer(16 * 16 * 4);
            for (int y = 0; y < 16; y++) {
                for (int x = 0; x < 16; x++) {
                    byte other = (byte) (y < 8 ? 0 : 255);
                    b.put((byte) 255).put(other).put(other).put((byte) (y < 8 ? 178 : (int) ((1.0F - x / 15.0F * 0.75F) * 255.0F)));
                }
            }
            b.flip();
            overlay = upload(b);
        }
        return overlay;
    }

    // ---- lines

    /**
     * P194, at the head of {@code WorldVertexBufferUploader.draw}: the outline of the block looked at, for a pack's
     * {@code rendertype_lines}. Today's lines are four corners each, with their direction as the normal.
     *
     * @return true when the lines are drawn and the buffer is done with
     */
    public static boolean lines(BufferBuilder b) {
        if (!on || depth == 0 || depth > STACK.length || STACK[depth - 1] != LINES || bound != null) {
            return false;
        }
        int mode = b.getDrawMode();
        if (mode != GL11.GL_LINE_STRIP && mode != GL11.GL_LINES || !b.getVertexFormat().equals(DefaultVertexFormats.POSITION_COLOR)
                || optifineShaders() || ShaderProgram.current() != 0) {
            return false;
        }
        ShaderProgram p = program("block outlines", CoreSource.Space.MODEL, "", "rendertype_lines");
        if (p == null) {
            return false;
        }
        ByteBuffer out = corners(b.getByteBuffer(), b.getVertexCount(), mode == GL11.GL_LINES ? 2 : 1);
        int count = out.limit() / 32;
        bind(p, LINES);
        int before = GL11.glGetInteger(GL15.GL_ARRAY_BUFFER_BINDING);
        GL15.glBindBuffer(GL15.GL_ARRAY_BUFFER, 0);
        boolean cull = GL11.glIsEnabled(GL11.GL_CULL_FACE);
        GL11.glDisable(GL11.GL_CULL_FACE);
        out.position(0);
        GL11.glVertexPointer(3, GL11.GL_FLOAT, 32, out);
        out.position(12);
        GL11.glColorPointer(4, GL11.GL_UNSIGNED_BYTE, 32, out);
        out.position(16);
        GL11.glNormalPointer(GL11.GL_FLOAT, 32, out);
        out.position(28);
        GL20.glVertexAttribPointer(7, 1, GL11.GL_FLOAT, false, 32, out);
        GL11.glEnableClientState(GL11.GL_VERTEX_ARRAY);
        GL11.glEnableClientState(GL11.GL_COLOR_ARRAY);
        GL11.glEnableClientState(GL11.GL_NORMAL_ARRAY);
        GL20.glEnableVertexAttribArray(7);
        GL11.glDrawArrays(GL11.GL_QUADS, 0, count);
        GL20.glDisableVertexAttribArray(7);
        GL11.glDisableClientState(GL11.GL_VERTEX_ARRAY);
        GL11.glDisableClientState(GL11.GL_COLOR_ARRAY);
        GL11.glDisableClientState(GL11.GL_NORMAL_ARRAY);
        GlStateManager.resetColor();
        if (cull) {
            GL11.glEnable(GL11.GL_CULL_FACE);
        }
        GL15.glBindBuffer(GL15.GL_ARRAY_BUFFER, before);
        unbind();
        b.reset();
        return true;
    }

    /** Position, color, direction and corner of each line's quad: start, start, end, end, the sides crossed so it does not fold. */
    private static ByteBuffer corners(ByteBuffer in, int n, int step) {
        List<Integer> lines = new ArrayList<Integer>();
        for (int i = 0; i + 1 < n; i += step) {
            if (in.get(i * 16 + 15) != 0 && in.get(i * 16 + 31) != 0) { // else a strip's way to the next line
                lines.add(i * 16);
            }
        }
        ByteBuffer out = GLAllocation.createDirectByteBuffer(Math.max(1, lines.size()) * 4 * 32);
        // The shader offsets even corners to one side and odd ones to the other.
        int[] order = {0, 1, 3, 2};
        for (int at : lines) {
            float x = in.getFloat(at + 16) - in.getFloat(at);
            float y = in.getFloat(at + 20) - in.getFloat(at + 4);
            float z = in.getFloat(at + 24) - in.getFloat(at + 8);
            float d = (float) Math.max(1.0E-6, Math.sqrt(x * x + y * y + z * z));
            for (int c : order) {
                int from = c < 2 ? at : at + 16;
                for (int k = 0; k < 16; k += 4) {
                    out.putInt(in.getInt(from + k));
                }
                out.putFloat(x / d).putFloat(y / d).putFloat(z / d).putFloat(c);
            }
        }
        out.flip();
        return out;
    }

    // ---- clouds since 1.21.6, drawn from a buffer of faces (ModernClouds)

    /** @return true when a pack has clouds that read {@code CloudFaces} */
    public static boolean cloudFaces() {
        if (!on || !ShaderProgram.direct() || optifineShaders()) {
            return false;
        }
        if (cloudFaces == null) {
            ChainFile.Era e = era("clouds");
            e = e == null ? era("rendertype_clouds") : e;
            cloudFaces = e != null && e.compareTo(ChainFile.Era.V1218) >= 0 && cloudProgram() != null;
        }
        return cloudFaces;
    }

    /** @return true when a pack has the clouds of 1.21.2 to 1.21.5: cells without a texture, so ModernClouds' */
    public static boolean cloudCells() {
        if (!on || optifineShaders()) {
            return false;
        }
        if (cloudCells == null) {
            ChainFile.Era e = era("rendertype_clouds");
            cloudCells = e != null && e.compareTo(ChainFile.Era.V1214) >= 0 && e.compareTo(ChainFile.Era.V1218) < 0;
        }
        return cloudCells;
    }

    @Nullable
    private static ShaderProgram cloudProgram() {
        return program("clouds from faces", CoreSource.Space.VIEW, "", "clouds", "rendertype_clouds");
    }

    /**
     * @param faces three bytes each, as {@code CloudRenderer} packs them
     * @param fresh true when they are not the last ones
     */
    public static void clouds(ByteBuffer faces, int count, boolean fresh, float x, float y, float z, float r, float g, float b) {
        ShaderProgram p = cloudProgram();
        if (p == null) {
            return;
        }
        boolean upload = fresh;
        if (cloudBuffer == 0) {
            cloudBuffer = GL15.glGenBuffers();
            cloudTexture = GL11.glGenTextures();
            upload = true;
        }
        if (upload) {
            GL15.glBindBuffer(GL31.GL_TEXTURE_BUFFER, cloudBuffer);
            GL15.glBufferData(GL31.GL_TEXTURE_BUFFER, faces, GL15.GL_STATIC_DRAW);
            GL15.glBindBuffer(GL31.GL_TEXTURE_BUFFER, 0);
        }
        bind(p, CLOUDS);
        int active = GL11.glGetInteger(GL13.GL_ACTIVE_TEXTURE);
        GL13.glActiveTexture(GL13.GL_TEXTURE0 + SPARE_UNIT);
        GL11.glBindTexture(GL31.GL_TEXTURE_BUFFER, cloudTexture);
        GL31.glTexBuffer(GL31.GL_TEXTURE_BUFFER, GL30.GL_R8I, cloudBuffer);
        p.sampler("CloudFaces", SPARE_UNIT);
        p.set("CloudColor", new double[] {r, g, b, 0.8});
        p.set("CloudOffset", new double[] {x, y, z});
        p.set("CellSize", new double[] {12, 4, 12});
        GL11.glDrawArrays(GL11.GL_QUADS, 0, count * 4);
        GL11.glBindTexture(GL31.GL_TEXTURE_BUFFER, 0);
        GL13.glActiveTexture(active);
        unbind();
    }

    // ---- the lightmap (ModernLightmap)

    /** @return true when a pack has {@code core/lightmap} */
    public static boolean lightmap() {
        return on && OpenGlHelper.isFramebufferEnabled() && lightmapProgram() != null;
    }

    @Nullable
    private static ShaderProgram lightmapProgram() {
        return program("the lightmap", CoreSource.Space.SCREEN, "", "lightmap");
    }

    /** Draws the lightmap's 256 colors with the pack's shader, into 1.12.2's array and texture. */
    public static void lightmap(LightmapColors.Inputs in, boolean nether, boolean end, DynamicTexture texture, int[] colors) {
        ShaderProgram p = lightmapProgram();
        if (p == null) {
            return;
        }
        Map<String, double[]> v = new HashMap<String, double[]>();
        v.put("SkyFactor", new double[] {in.skyFactor});
        v.put("BlockFactor", new double[] {in.blockFactor});
        v.put("NightVisionFactor", new double[] {in.nightVision});
        v.put("DarknessScale", new double[] {in.darknessScale});
        v.put("BossOverlayWorldDarkeningFactor", new double[] {in.bossDarkening});
        v.put("DarkenWorldFactor", new double[] {in.bossDarkening});
        v.put("BrightnessFactor", new double[] {in.brightness});
        v.put("BlockLightTint", three(in.blockLightTint));
        v.put("SkyLightColor", three(in.skyLightColor));
        v.put("AmbientColor", three(in.ambientColor));
        v.put("NightVisionColor", three(in.nightVisionColor));
        v.put("AmbientLightFactor", new double[] {nether ? 0.1 : 0.0});
        v.put("UseBrightLightmap", new double[] {end ? 1 : 0});
        v.put("OutSize", new double[] {16, 16});
        v.put("ProjMat", Chain.ortho(16, 16, false));
        int program = ShaderProgram.current();
        int fbo = GL11.glGetInteger(GL30.GL_FRAMEBUFFER_BINDING);
        GL11.glPushAttrib(GL11.GL_ENABLE_BIT | GL11.GL_COLOR_BUFFER_BIT | GL11.GL_VIEWPORT_BIT | GL11.GL_DEPTH_BUFFER_BIT);
        Target t = Target.create(16, 16, GL11.GL_RGBA8);
        try {
            for (int cap : new int[] {GL11.GL_DEPTH_TEST, GL11.GL_BLEND, GL11.GL_ALPHA_TEST, GL11.GL_CULL_FACE, GL11.GL_SCISSOR_TEST}) {
                GL11.glDisable(cap);
            }
            GL11.glColorMask(true, true, true, true);
            t.bind();
            p.use();
            USED.add(p.name);
            for (Map.Entry<String, double[]> e : v.entrySet()) {
                p.set(e.getKey(), e.getValue());
            }
            float size = p.has("ProjMat") ? 16.0F : 1.0F;
            Chain.draw(size, size);
            ByteBuffer b = BufferUtils.createByteBuffer(16 * 16 * 4);
            GL11.glReadPixels(0, 0, 16, 16, GL11.GL_RGBA, GL11.GL_UNSIGNED_BYTE, b);
            for (int i = 0; i < 256; i++) {
                colors[i] = 0xFF000000 | (b.get(i * 4) & 255) << 16 | (b.get(i * 4 + 1) & 255) << 8 | b.get(i * 4 + 2) & 255;
            }
        } finally {
            t.delete();
            GL20.glUseProgram(program);
            // The framebuffer first: its draw buffer is among what is popped.
            OpenGlHelper.glBindFramebuffer(OpenGlHelper.GL_FRAMEBUFFER, fbo);
            GL11.glPopAttrib();
        }
        texture.updateDynamicTexture();
    }

    private static double[] three(float[] f) {
        return new double[] {f[0], f[1], f[2]};
    }
}
