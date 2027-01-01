package com.exiledradio.backportcore.presentation.client;

import com.exiledradio.backportcore.client.posteffect.CoreShaders;
import com.exiledradio.backportcore.client.posteffect.ShaderProgram;
import com.exiledradio.backportcore.presentation.Feature;
import com.exiledradio.backportcore.presentation.Features;
import com.exiledradio.backportcore.presentation.LookArea;
import com.exiledradio.backportcore.presentation.Presentation;
import com.exiledradio.backportcore.presentation.versions.Look118;
import com.exiledradio.backportcore.presentation.versions.Look264;
import com.exiledradio.backportcore.presentation.versions.look121.Rules;
import com.exiledradio.backportcore.presentation.versions.look121.client.Fog;

import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.GLAllocation;
import net.minecraft.client.renderer.GlStateManager;
import net.minecraft.client.renderer.OpenGlHelper;
import net.minecraftforge.fml.relauncher.Side;
import net.minecraftforge.fml.relauncher.SideOnly;
import org.lwjgl.BufferUtils;
import org.lwjgl.opengl.GL11;
import org.lwjgl.opengl.GL12;
import org.lwjgl.opengl.GL20;

import java.nio.ByteBuffer;
import java.nio.IntBuffer;

/**
 * The open-air fog over the blocks as 1.21.6 and later draw it. 1.12.2 has one fog: nothing up to near the render
 * distance, then all at once. 1.21.6 has two and shows the thicker of them: a pale haze that grows from the camera to
 * 1024 blocks, and the fog at the edge of the render distance. 26.4's Improved Fog then fades that edge into the sky that
 * is behind it. Neither fits the fixed drawing's one fog, so the blocks are drawn with a small shader while it applies.
 *
 * <p>{@link FogPipeline} says each time the game sets its fog up whether it applies; patch P497 calls {@link #begin} and
 * {@link #end} around each layer of blocks. Everything else keeps the fixed fog: a mob is only drawn where the haze is
 * too thin to see.
 *
 * <p>1.12.2's way of drawing stays under water, in lava, while blind, in the nether, the End and a boss's fog, with
 * OptiFine's fog off or a shader pack on, where a resource pack brings its own shader for the blocks, and when another
 * mod changed the fog after Core's.
 */
@SideOnly(Side.CLIENT)
public final class TerrainFog {

    /** 1.12.2's sky reaches this far from the camera: fog that ended farther out would leave an edge around it. */
    static final float SKY_REACH = 384.0F;
    /** At a render distance under 4 chunks 1.12.2 draws no sky, only the fog's color. */
    private static final float NO_SKY_UNDER = 64.0F;
    /** A texture unit neither 1.12.2 nor Core's other shaders use; the last one GlStateManager keeps track of. */
    private static final int SKY_UNIT = 7;

    private static final FogShader SHADER = new FogShader("terrain");
    private static final IntBuffer VIEW = BufferUtils.createIntBuffer(16);

    /** For the fog that was set up last: whether the shader's fits, its distances, and what the fixed fog was set to. */
    private static boolean wanted;
    private static float hazeStart;
    private static float hazeEnd;
    private static float edgeStart;
    private static float edgeEnd;
    private static float fixedStart;
    private static float fixedEnd;
    /** Looked at once for each set up: nobody else changed the fog, and no other mod draws the blocks with its own program. */
    private static boolean checked;
    private static boolean untouched;

    /** The picture of the sky, as large as the largest view so far. */
    private static int skyTexture;
    private static int skyWidth;
    private static int skyHeight;
    private static int skyLeft;
    private static int skyBottom;
    /** The sky was drawn, and its picture is still to be taken; then: the picture is this frame's. */
    private static boolean skyDrawn;
    private static boolean skyTaken;
    private static boolean skyRefused;

    private static boolean bound;
    private static float visible;
    private static int layers;
    private static int emptyList;

    private TerrainFog() {
    }

    /** @return true while 1.21.6's fog and fading clouds are on */
    static boolean on() {
        return Features.on(Feature.MODERN_FOG, LookArea.SKY);
    }

    /** The game sets its fog up anew: until {@link #setUp} says so, the shader's doesn't fit. */
    static void reset() {
        wanted = false;
    }

    /** After every version's step, in the open air (Forge's event for linear fog). */
    static void setUp(FogPipeline.Distance distance) {
        if (distance.entity == null || distance.entity.world == null || !distance.entity.world.provider.isSurfaceWorld()
                || !Fog.atmospheric(distance) || Fog.thick(distance.entity) || !on()) {
            return;
        }
        if (distance.fogMode < 0 || distance.far < NO_SKY_UNDER) {
            skyDrawn = distance.fogMode < 0;
            skyTaken = false;
        }
        if (distance.fogMode < 0) {
            if (Float.isNaN(distance.start())) {
                distance.set(0.0F, Math.min(realFar(distance), SKY_REACH));
            }
            return;
        }
        if (Float.isNaN(distance.start())) {
            distance.set(Look118.terrainFogStart(distance.far), Look118.terrainFogEnd(distance.far));
        }
        float rain = Fog.rainHaze(distance);
        hazeStart = Rules.hazeStart(rain);
        hazeEnd = Rules.hazeEnd(rain);
        boolean plain = distance.clearStart() == Look118.terrainFogStart(distance.far) && distance.end() == Look118.terrainFogEnd(distance.far);
        edgeStart = plain ? Look118.terrainFogStart(realFar(distance)) : distance.clearStart();
        edgeEnd = plain ? Look118.terrainFogEnd(realFar(distance)) : distance.end();
        fixedStart = distance.start();
        fixedEnd = distance.end();
        wanted = true;
        checked = false;
        // Right after the sky and before the clouds. With Improved Transparency the clouds belong in the picture too.
        if (!cloudsInSky()) {
            takeSky();
        }
    }

    /**
     * OptiFine tells its fog a render distance 5% (Fancy) or 17% (Fast) short, because its fixed fog is thinner towards the
     * corners of the view. This fog isn't, so it gets the whole one.
     */
    private static float realFar(FogPipeline.Distance distance) {
        return Math.max(distance.far, Minecraft.getMinecraft().gameSettings.renderDistanceChunks * 16.0F);
    }

    /**
     * P498: 1.12.2 ends its sky with a dark blue plane at sea level, which shows below the horizon wherever the land fades
     * out. Today's sky has none: the fog's color goes on down there.
     *
     * @return true when the plane is left out
     */
    static boolean withoutSeaPlane() {
        Minecraft mc = Minecraft.getMinecraft();
        return mc.world != null && mc.world.provider.isSurfaceWorld() && !CoreShaders.optifineShaders() && on();
    }

    /** @return a display list that draws nothing, for a call that has to stay */
    static int emptyList() {
        if (emptyList == 0) {
            emptyList = GLAllocation.generateDisplayLists(1);
            GlStateManager.glNewList(emptyList, GL11.GL_COMPILE);
            GlStateManager.glEndList();
        }
        return emptyList;
    }

    private static boolean cloudsInSky() {
        return Presentation.IMPROVED_TRANSPARENCY.isShown() && Presentation.IMPROVED_TRANSPARENCY.get();
    }

    /** P497: before {@code RenderGlobal.renderBlockLayer} draws a layer's chunks. */
    static void begin() {
        if (!wanted || !GameFog.isLinear()) {
            return;
        }
        if (!checked) {
            checked = true;
            untouched = same(GameFog.start(), fixedStart) && same(GameFog.end(), fixedEnd) && ShaderProgram.current() == 0;
        }
        if (!untouched || CoreShaders.optifineShaders() || CoreShaders.drawsTerrain()) {
            return;
        }
        ShaderProgram program = SHADER.program();
        if (program == null) {
            return;
        }
        takeSky();
        if (skyTaken) {
            GlStateManager.setActiveTexture(OpenGlHelper.defaultTexUnit + SKY_UNIT);
            GlStateManager.bindTexture(skyTexture);
            GlStateManager.setActiveTexture(OpenGlHelper.defaultTexUnit);
        }
        program.use();
        GL20.glUniform1i(program.at("Blocks"), 0);
        GL20.glUniform1i(program.at("Light"), OpenGlHelper.lightmapTexUnit - OpenGlHelper.defaultTexUnit);
        GL20.glUniform1i(program.at("Sky"), SKY_UNIT);
        GL20.glUniform4f(program.at("Distances"), hazeStart, hazeEnd, edgeStart, edgeEnd);
        GL20.glUniform2f(program.at("SkySize"), Math.max(1, skyWidth), Math.max(1, skyHeight));
        GL20.glUniform2f(program.at("SkyCorner"), skyLeft, skyBottom);
        GL20.glUniform1f(program.at("SkyBehind"), skyTaken ? 1.0F : 0.0F);
        bound = true;
        visible = -1.0F;
        visibility(1.0F);
        layers++;
    }

    private static boolean same(float now, float expected) {
        return Math.abs(now - expected) < 0.01F;
    }

    /** P497: after the layer's chunks. */
    static void end() {
        if (bound) {
            bound = false;
            GL20.glUseProgram(0);
        }
    }

    /** @return true while the blocks are drawn with this fog */
    static boolean isDrawing() {
        return bound;
    }

    /** Chunk Fade: how much of the chunk that is drawn next shows, 0 to 1. */
    static void visibility(float part) {
        if (part != visible) {
            visible = part;
            GL20.glUniform1f(SHADER.program().at("Visible"), part);
        }
    }

    /** Copies what is drawn so far, the sky, once a frame while Improved Fog is on. Not with a shader pack: its shadows have no picture to copy. */
    private static void takeSky() {
        if (!skyDrawn || skyTaken || skyRefused || CoreShaders.optifineShaders() || !Look264.IMPROVED_FOG.isShown() || !Look264.IMPROVED_FOG.get()
                || SHADER.program() == null) {
            return;
        }
        skyDrawn = false;
        VIEW.clear();
        GL11.glGetInteger(GL11.GL_VIEWPORT, VIEW);
        skyLeft = VIEW.get(0);
        skyBottom = VIEW.get(1);
        int width = VIEW.get(2);
        int height = VIEW.get(3);
        GlStateManager.setActiveTexture(OpenGlHelper.defaultTexUnit + SKY_UNIT);
        boolean larger = skyTexture == 0 || width > skyWidth || height > skyHeight;
        if (larger) {
            clearErrors();
            grow(Math.max(width, skyWidth), Math.max(height, skyHeight));
        } else {
            GlStateManager.bindTexture(skyTexture);
        }
        GL11.glCopyTexSubImage2D(GL11.GL_TEXTURE_2D, 0, 0, 0, skyLeft, skyBottom, width, height);
        // Asking for errors holds up the driver, so only after a new texture. A smoothed (multisampled) window can't be copied.
        if (larger && GL11.glGetError() != GL11.GL_NO_ERROR) {
            skyRefused = true;
        }
        GlStateManager.setActiveTexture(OpenGlHelper.defaultTexUnit);
        skyTaken = !skyRefused;
    }

    /** With the sky's texture unit active: a texture of that size, left bound. */
    private static void grow(int width, int height) {
        if (skyTexture == 0) {
            skyTexture = GlStateManager.generateTexture();
        }
        skyWidth = width;
        skyHeight = height;
        GlStateManager.bindTexture(skyTexture);
        GL11.glTexParameteri(GL11.GL_TEXTURE_2D, GL11.GL_TEXTURE_MIN_FILTER, GL11.GL_NEAREST);
        GL11.glTexParameteri(GL11.GL_TEXTURE_2D, GL11.GL_TEXTURE_MAG_FILTER, GL11.GL_NEAREST);
        GL11.glTexParameteri(GL11.GL_TEXTURE_2D, GL11.GL_TEXTURE_WRAP_S, GL12.GL_CLAMP_TO_EDGE);
        GL11.glTexParameteri(GL11.GL_TEXTURE_2D, GL11.GL_TEXTURE_WRAP_T, GL12.GL_CLAMP_TO_EDGE);
        GL11.glTexImage2D(GL11.GL_TEXTURE_2D, 0, GL11.GL_RGB8, width, height, 0, GL11.GL_RGB, GL11.GL_UNSIGNED_BYTE, (ByteBuffer) null);
    }

    /** Errors other drawing left behind, so they aren't taken for the copy's. */
    private static void clearErrors() {
        for (int i = 0; i < 16 && GL11.glGetError() != GL11.GL_NO_ERROR; i++) {
            continue;
        }
    }

    /** For Core's client tests: layers of blocks drawn with this fog so far. */
    public static int layersForTests() {
        return layers;
    }
}
