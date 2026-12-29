package com.exiledradio.backportcore.presentation.client;

import org.lwjgl.BufferUtils;
import org.lwjgl.opengl.GL11;
import org.lwjgl.opengl.GL13;
import org.lwjgl.opengl.GL15;
import org.lwjgl.opengl.GL20;
import org.lwjgl.opengl.GL30;
import org.lwjgl.opengl.GLContext;

import java.io.IOException;
import java.lang.reflect.Field;
import java.nio.FloatBuffer;

import com.exiledradio.backportcore.BackportCore;
import com.exiledradio.backportcore.presentation.LoadingRevision;
import com.exiledradio.backportcore.presentation.Presentation;
import com.exiledradio.backportcore.presentation.SpawnProgress;
import com.exiledradio.backportcore.presentation.VanillaRevisions;

import net.minecraft.client.LoadingScreenRenderer;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.ScaledResolution;
import net.minecraft.client.renderer.GlStateManager;
import net.minecraft.client.renderer.OpenGlHelper;
import net.minecraft.client.resources.I18n;
import net.minecraft.client.shader.Framebuffer;
import net.minecraft.server.integrated.IntegratedServer;
import net.minecraftforge.fml.client.FMLClientHandler;
import net.minecraftforge.fml.relauncher.ReflectionHelper;
import net.minecraftforge.fml.relauncher.Side;
import net.minecraftforge.fml.relauncher.SideOnly;

/**
 * The world-loading screen. 1.12.2 draws it through {@code Minecraft.loadingScreen} from inside
 * {@code launchIntegratedServer}'s wait loop (about five frames a second), not as a GUI screen, so Core puts
 * this subclass in that public field (no patch). While a singleplayer world loads, and only then, it draws the
 * newest installed version's revision ({@link LoadingScreens}). Leaving a singleplayer world it draws 1.13's
 * "Saving world" ({@link VanillaRevisions.MessageScreen}) while the internal server saves (since Core 1.4.5). Every
 * other use of the loading screen (multiplayer, other mods' progress) is 1.12.2's, untouched.
 */
@SideOnly(Side.CLIENT)
public final class WorldLoadingScreen extends LoadingScreenRenderer {

    /** Frames drawn, by kind, for the client self-test. */
    private static volatile int frames;
    static volatile int gridFrames;
    static volatile int dataFrames;
    private static volatile LoadingRevision lastRevision;
    /**
     * For the client self-test, of the frames that showed the grid: how many showed more chunks than the one before,
     * how many showed it before the spawn was set, the chunks and percentage the last one showed, and the time
     * between the first and the last.
     */
    private static volatile int fillSteps;
    private static volatile int gridBeforeSpawn;
    private static volatile int lastTracked;
    private static volatile int lastPercent;
    private static volatile int gridShown;
    private static volatile long gridSpanMs;
    private static long firstGridAt;

    /** Clears the counters above, for a self-test about to load a world. */
    public static void resetStats() {
        frames = 0;
        gridFrames = 0;
        dataFrames = 0;
        fillSteps = 0;
        gridBeforeSpawn = 0;
        lastTracked = 0;
        lastPercent = 0;
        gridShown = 0;
        gridSpanMs = 0L;
        firstGridAt = 0L;
    }

    static void countFrame(LoadingScreens.Frame frame) {
        if (!frame.preparingSpawn) {
            return;
        }
        long now = Minecraft.getSystemTime();
        if (gridShown++ == 0) {
            firstGridAt = now;
        }
        gridSpanMs = now - firstGridAt;
        if (SpawnProgress.center() == null) {
            gridBeforeSpawn++;
        }
        int tracked = 0;
        int r = SpawnProgress.GRID_RADIUS;
        for (int dx = -r; dx <= r; dx++) {
            for (int dz = -r; dz <= r; dz++) {
                if (SpawnProgress.status(dx, dz) != null) {
                    tracked++;
                }
            }
        }
        if (tracked > lastTracked) {
            fillSteps++;
        }
        lastTracked = tracked;
        lastPercent = frame.percent;
    }

    /**
     * True once this screen has drawn a frame of the singleplayer world now loading: Core's screen is the one showing,
     * also when another mod wraps it (a capture tool) and so is what {@code Minecraft.loadingScreen} holds.
     */
    static volatile boolean drawnThisLoad;

    private static boolean warned;
    private static Field running;

    private final Minecraft mc;
    private String title = "";
    private String message = "";
    private Framebuffer framebuffer;
    private long lastDraw;

    public WorldLoadingScreen(Minecraft mc) {
        super(mc);
        this.mc = mc;
    }

    /** Puts this in place of vanilla's loading screen, which 1.12.2 makes again on every window resize. */
    static void install(Minecraft mc) {
        // Whether the look can reach a newer screen (an installed backport or the Look Version), not whether it shows
        // now: the Look & Feel page can turn it on and off
        // in game, and this draws 1.12.2's own while it is off.
        if (Presentation.loadingRevision(Presentation.lookTop(), Presentation.installed()) == LoadingRevision.CLASSIC || mc.loadingScreen == null) {
            return;
        }
        if (mc.loadingScreen.getClass() == LoadingScreenRenderer.class) {
            mc.loadingScreen = new WorldLoadingScreen(mc);
        } else if (!(mc.loadingScreen instanceof WorldLoadingScreen) && !warned) {
            warned = true;
            BackportCore.LOGGER.warn("Presentation: another mod's loading screen ({}) is in place; the world-loading screen stays theirs",
                    mc.loadingScreen.getClass().getName());
        }
    }

    /**
     * @return true while {@link JoinLoadingScreen} is up: {@code Minecraft.loadWorld} then draws 1.12.2's empty loading
     * frame over it, which 1.21.9 has no such frame for
     */
    private boolean joinScreenUp() {
        return this.mc.currentScreen instanceof JoinLoadingScreen;
    }

    @Override
    public void resetProgressAndMessage(String message) {
        this.title = message;
        if (joinScreenUp()) {
            return;
        }
        if (message != null && !message.isEmpty()) {
            this.saving = false;
        }
        if (this.saving) {
            drawSaving();
            return;
        }
        super.resetProgressAndMessage(message);
    }

    @Override
    public void displaySavingString(String message) {
        this.title = message;
        if (message != null && message.equals(I18n.format("menu.loadingLevel"))) {
            // launchIntegratedServer, right after it starts the server thread: the last world's grid is gone.
            SpawnProgress.loadBegins();
            drawnThisLoad = false;
        }
        super.displaySavingString(message);
    }

    @Override
    public void displayLoadingString(String message) {
        this.message = message;
        if (joinScreenUp()) {
            return;
        }
        if (loadingWorld()) {
            draw();
            return;
        }
        // Minecraft.loadWorld(null) leaving a singleplayer world: Forge's "Shutting down internal server..." while the
        // server saves, then two empty frames. 1.13 on show "Saving world" ({@code GenericMessageScreen}) for all of it.
        if (!this.saving && isRunning() && this.mc.getIntegratedServer() != null && this.mc.world != null
                && message != null && message.equals(I18n.format("forge.client.shutdown.internal"))
                && VanillaRevisions.messageScreen() != VanillaRevisions.MessageScreen.NONE) {
            this.saving = true;
        }
        if (this.saving) {
            drawSaving();
            return;
        }
        super.displayLoadingString(message);
    }

    /** True from the internal server's shutdown until the loading screen next shows a title. */
    private boolean saving;
    /** "Saving world" frames drawn, for the client self-test. */
    private static volatile int savingFrames;

    /**
     * One "Saving world" frame ({@code menu.savingLevel}) as the newest version's message screen: over 1.20.5's menu
     * background (into the main framebuffer, which its blur reads) or over the dirt.
     */
    private void drawSaving() {
        long now = Minecraft.getSystemTime();
        if (now - this.lastDraw < 50L) {
            return;
        }
        this.lastDraw = now;
        ScaledResolution resolution = new ScaledResolution(this.mc);
        int width = resolution.getScaledWidth();
        int height = resolution.getScaledHeight();
        Framebuffer main = this.mc.getFramebuffer();
        GlStateManager.clear(GL11.GL_COLOR_BUFFER_BIT | GL11.GL_DEPTH_BUFFER_BIT);
        main.bindFramebuffer(true);
        plainState();
        GlStateManager.matrixMode(GL11.GL_PROJECTION);
        GlStateManager.loadIdentity();
        GlStateManager.ortho(0.0D, resolution.getScaledWidth_double(), resolution.getScaledHeight_double(), 0.0D, 1000.0D, 3000.0D);
        GlStateManager.matrixMode(GL11.GL_MODELVIEW);
        GlStateManager.loadIdentity();
        GlStateManager.translate(0.0F, 0.0F, -2000.0F);
        GlStateManager.clear(GL11.GL_COLOR_BUFFER_BIT | GL11.GL_DEPTH_BUFFER_BIT);
        GlStateManager.enableTexture2D();
        GlStateManager.color(1.0F, 1.0F, 1.0F, 1.0F);
        VanillaRevisions.MessageScreen revision = VanillaRevisions.messageScreen();
        if (MenuBackground.active()) {
            MenuBackground.drawOutsideWorld(width, height);
        } else {
            LoadingScreens.drawDirt(width, height);
        }
        GlStateManager.enableBlend();
        MessageScreens.drawMessage(this.mc.fontRenderer, I18n.format("menu.savingLevel"), width, height, revision);
        main.unbindFramebuffer();
        main.framebufferRender(this.mc.displayWidth, this.mc.displayHeight);
        this.mc.updateDisplay();
        savingFrames++;
        Thread.yield();
    }

    private static boolean stateTold;

    /**
     * The texture state a GUI frame starts from, for a frame drawn outside the game loop: the menu's last in-world frame
     * may leave behind what the next world frame would set over, and "Saving world" comes before any. Unit 0 active, its
     * texture on and unbound, the light map's unit off, both texture matrices plain, no program, no vertex buffer or array.
     * GL itself is read and set, then GlStateManager, so its cache agrees. What was off is told once.
     */
    static void plainState() {
        StringBuilder off = new StringBuilder();
        try {
            int unit = GL11.glGetInteger(GL13.GL_ACTIVE_TEXTURE);
            if (unit != OpenGlHelper.defaultTexUnit) {
                off.append(" active texture unit ").append(unit - GL13.GL_TEXTURE0).append(';');
            }
            OpenGlHelper.setActiveTexture(OpenGlHelper.lightmapTexUnit);
            GlStateManager.setActiveTexture(OpenGlHelper.lightmapTexUnit);
            if (GL11.glIsEnabled(GL11.GL_TEXTURE_2D)) {
                off.append(" light map texture on;");
            }
            GL11.glDisable(GL11.GL_TEXTURE_2D);
            GlStateManager.disableTexture2D();
            plainTextureMatrix(off, "light map");
            OpenGlHelper.setActiveTexture(OpenGlHelper.defaultTexUnit);
            GlStateManager.setActiveTexture(OpenGlHelper.defaultTexUnit);
            plainTextureMatrix(off, "texture");
            GL11.glEnable(GL11.GL_TEXTURE_2D);
            GlStateManager.enableTexture2D();
            GL11.glBindTexture(GL11.GL_TEXTURE_2D, 0);
            GlStateManager.bindTexture(0);
            if (GL11.glGetInteger(GL20.GL_CURRENT_PROGRAM) != 0) {
                off.append(" program ").append(GL11.glGetInteger(GL20.GL_CURRENT_PROGRAM)).append(" in use;");
                OpenGlHelper.glUseProgram(0);
            }
            if (GL11.glGetInteger(GL15.GL_ARRAY_BUFFER_BINDING) != 0) {
                off.append(" vertex buffer bound;");
                OpenGlHelper.glBindBuffer(OpenGlHelper.GL_ARRAY_BUFFER, 0);
            }
            if (GLContext.getCapabilities().OpenGL30 && GL11.glGetInteger(GL30.GL_VERTEX_ARRAY_BINDING) != 0) {
                off.append(" vertex array bound;");
                GL30.glBindVertexArray(0);
            }
        } catch (RuntimeException e) {
            off.append(" (not all read: ").append(e).append(')');
        }
        if (off.length() > 0 && !stateTold) {
            stateTold = true;
            BackportCore.LOGGER.warn("Saving world: the last frame left GL state a GUI frame does not start from, now plain:{} (said once)", off);
        }
    }

    /** Sets the active unit's texture matrix back to the identity, noting it if it was not. */
    private static void plainTextureMatrix(StringBuilder off, String what) {
        FloatBuffer m = BufferUtils.createFloatBuffer(16);
        GL11.glGetFloat(GL11.GL_TEXTURE_MATRIX, m);
        for (int i = 0; i < 16; i++) {
            if (m.get(i) != (i % 5 == 0 ? 1.0F : 0.0F)) {
                off.append(' ').append(what).append(" matrix moved;");
                break;
            }
        }
        GlStateManager.matrixMode(GL11.GL_TEXTURE);
        GlStateManager.loadIdentity();
        GlStateManager.matrixMode(GL11.GL_MODELVIEW);
    }

    @Override
    public void setLoadingProgress(int progress) {
        if (joinScreenUp()) {
            return;
        }
        if (loadingWorld()) {
            draw();
            return;
        }
        if (this.saving) {
            drawSaving();
            return;
        }
        super.setLoadingProgress(progress);
    }

    /**
     * @return true while Core's world-loading screen draws a revision with the chunk grid (1.14 on) for a singleplayer
     * world: {@code launchIntegratedServer} then redraws it every 16 ms, as 1.14 on do (P100)
     */
    static boolean drawsGrid() {
        Minecraft mc = Minecraft.getMinecraft();
        return mc.loadingScreen instanceof WorldLoadingScreen && ((WorldLoadingScreen) mc.loadingScreen).loadingWorld()
                && Presentation.loadingRevision().ordinal() >= LoadingRevision.GRID_1_14.ordinal();
    }

    /** @return true while {@code launchIntegratedServer} waits for the server it started */
    private boolean loadingWorld() {
        if (!isRunning()) {
            return false;
        }
        IntegratedServer server = this.mc.getIntegratedServer();
        return server != null && !server.serverIsInRunLoop() && this.mc.world == null
                && this.title.equals(I18n.format("menu.loadingLevel"))
                && LoadingScreens.drawer(Presentation.loadingRevision()) != null;
    }

    /** {@code Minecraft.running} is package-private; false while the game shuts down (vanilla's path then throws). */
    private boolean isRunning() {
        try {
            if (running == null) {
                running = ReflectionHelper.findField(Minecraft.class, "running", "field_71425_J");
            }
            return running.getBoolean(this.mc);
        } catch (Exception e) {
            return false; // another mod changed the field: as if the game were closing
        }
    }

    /**
     * As 1.12.2's {@code setLoadingProgress} sets up a frame, with the revision's drawer in place of its text. A grid
     * revision draws every call (P100 calls every 16 ms, as 1.14's loop renders a frame each time round); the text
     * revisions at most every 50 ms, as 1.12.2's own screen.
     */
    private void draw() {
        LoadingRevision revision = Presentation.loadingRevision();
        long now = Minecraft.getSystemTime();
        if (now - this.lastDraw < (revision.ordinal() >= LoadingRevision.GRID_1_14.ordinal() ? 10L : 50L)) {
            return;
        }
        this.lastDraw = now;
        LoadingScreens.Drawer drawer = LoadingScreens.drawer(revision);
        ScaledResolution resolution = new ScaledResolution(this.mc);
        int scale = resolution.getScaleFactor();
        int width = resolution.getScaledWidth();
        int height = resolution.getScaledHeight();
        if (this.framebuffer == null || this.framebuffer.framebufferWidth != this.mc.displayWidth
                || this.framebuffer.framebufferHeight != this.mc.displayHeight) {
            if (this.framebuffer != null) {
                this.framebuffer.deleteFramebuffer();
            }
            this.framebuffer = new Framebuffer(this.mc.displayWidth, this.mc.displayHeight, false);
            this.framebuffer.setFramebufferFilter(9728);
        }
        if (OpenGlHelper.isFramebufferEnabled()) {
            this.framebuffer.framebufferClear();
        } else {
            GlStateManager.clear(GL11.GL_DEPTH_BUFFER_BIT);
        }
        this.framebuffer.bindFramebuffer(false);
        GlStateManager.matrixMode(GL11.GL_PROJECTION);
        GlStateManager.loadIdentity();
        GlStateManager.ortho(0.0D, resolution.getScaledWidth_double(), resolution.getScaledHeight_double(), 0.0D, 100.0D, 300.0D);
        GlStateManager.matrixMode(GL11.GL_MODELVIEW);
        GlStateManager.loadIdentity();
        GlStateManager.translate(0.0F, 0.0F, -200.0F);
        if (!OpenGlHelper.isFramebufferEnabled()) {
            GlStateManager.clear(GL11.GL_COLOR_BUFFER_BIT | GL11.GL_DEPTH_BUFFER_BIT);
        }
        try {
            if (!FMLClientHandler.instance().handleLoadingScreen(resolution)) {
                LoadingScreens.Frame frame = LoadingScreens.frame(this.title, this.message);
                drawer.draw(this.mc, width, height, frame);
                countFrame(frame);
                drawnThisLoad = true;
                frames++;
                lastRevision = revision;
            }
        } catch (IOException e) {
            throw new RuntimeException(e);
        }
        this.framebuffer.unbindFramebuffer();
        if (OpenGlHelper.isFramebufferEnabled()) {
            this.framebuffer.framebufferRender(width * scale, height * scale);
        }
        this.mc.updateDisplay();
        Thread.yield();
    }

    /** For Core's self-tests: {@link #frames}. */
    public static int framesForTests() {
        return frames;
    }

    /** For Core's self-tests: {@link #gridFrames}. */
    public static int gridFramesForTests() {
        return gridFrames;
    }

    /** For Core's self-tests: {@link #dataFrames}. */
    public static int dataFramesForTests() {
        return dataFrames;
    }

    /** For Core's self-tests: {@link #lastRevision}. */
    public static LoadingRevision lastRevisionForTests() {
        return lastRevision;
    }

    /** For Core's self-tests: {@link #fillSteps}. */
    public static int fillStepsForTests() {
        return fillSteps;
    }

    /** For Core's self-tests: {@link #gridBeforeSpawn}. */
    public static int gridBeforeSpawnForTests() {
        return gridBeforeSpawn;
    }

    /** For Core's self-tests: {@link #lastTracked}. */
    public static int lastTrackedForTests() {
        return lastTracked;
    }

    /** For Core's self-tests: {@link #lastPercent}. */
    public static int lastPercentForTests() {
        return lastPercent;
    }

    /** For Core's self-tests: {@link #gridShown}. */
    public static int gridShownForTests() {
        return gridShown;
    }

    /** For Core's self-tests: {@link #gridSpanMs}. */
    public static long gridSpanMsForTests() {
        return gridSpanMs;
    }

    /** For Core's self-tests: {@link #savingFrames}. */
    public static int savingFramesForTests() {
        return savingFrames;
    }
}
