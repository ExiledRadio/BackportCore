package com.exiledradio.backportcore.presentation.client.start;

import com.exiledradio.backportcore.BackportCore;
import com.exiledradio.backportcore.asm.StartTick;

import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.OpenGlHelper;
import net.minecraft.client.renderer.texture.TextureManager;
import net.minecraftforge.fml.relauncher.Side;
import net.minecraftforge.fml.relauncher.SideOnly;
import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;
import org.lwjgl.LWJGLException;
import org.lwjgl.opengl.Display;
import org.lwjgl.opengl.GL11;
import org.lwjgl.opengl.GL13;
import org.lwjgl.opengl.GL20;

import java.io.File;
import java.util.Locale;

/**
 * The start's window on Android launchers (patch P470). They turn Forge's start screen off, because it draws on a thread
 * and in a graphics context of its own, and they have one context. So the game's thread draws it itself, in between:
 * at each of Forge's steps ({@link #step}), and wherever else the start passes by ({@link StartTick#poll}).
 *
 * <p>From {@code poll} it may be in the middle of loading a class, so nothing here may load one of the game's or a mod's
 * then: the class could be the same one. The first frames, which load all the window needs, come from {@code step} only.
 *
 * <p>A phone whose graphics cannot do it could end the game without an error to catch. {@link StartGuard} counts starts
 * that ended early and leaves the window out when it is to blame.
 */
@SideOnly(Side.CLIENT)
public final class MainThreadStart {

    private static final Logger LOGGER = LogManager.getLogger("Backport Core");
    /** A picture each 20 ms at most, and at least this many times its own cost apart, so the start is not much longer. */
    private static final long SHORTEST = 20000000L;
    private static final long LONGEST = 50000000L;
    private static final int COST = 5;
    private static final int FRAMEBUFFER = 36160;
    private static final int FRAMEBUFFER_BINDING = 36006;
    /** So many pictures in a row that did not arrive, and the window is left as it is. */
    private static final int LOST = 40;
    /** Pictures from Forge's own steps before any come from elsewhere. */
    private static final int WARM = 3;

    private static boolean decided;
    private static String why = "";
    private static boolean on;
    private static boolean paused;
    private static boolean busy;
    private static Thread thread;
    private static StartGuard guard;
    private static long interval = SHORTEST;
    private static long cost;
    /** When the last picture was done and how many there were; also for the tests. */
    static volatile long last;
    static volatile int frames;
    private static int lost;
    private static int lostNow;

    private MainThreadStart() {
    }

    /** From Forge's ProgressManager, whenever a step begins or a bar comes or goes. */
    public static void step() {
        if (!decided) {
            decide();
        }
        if (on && Thread.currentThread() == thread) {
            // The first ones at once: Forge's next step may be seconds away, and until then only these make others possible.
            int before;
            do {
                before = frames;
                interval = frames < WARM ? 0L : interval;
                picture();
            } while (on && frames < WARM && frames > before);
        }
    }

    /** Forge stops its own screen while the game makes its renderers, which compile lists of drawing calls. */
    public static void pause() {
        paused = true;
    }

    public static void resume() {
        paused = false;
    }

    /** The game has started: from here on it draws its own pictures. */
    public static void stop() {
        decided = true;
        on = false;
        StartTick.drawWith(null);
        if (guard != null) {
            guard.started();
            guard = null;
        }
        if (frames == 0) {
            LOGGER.info("The start's window did not show on this Android launcher: {}.", why.isEmpty() ? "Forge gave no step to draw at" : why);
        } else {
            LOGGER.info("The start's window was drawn by the game's thread, {} pictures of {} ms{}.",
                    frames, String.format(Locale.ROOT, "%.1f", cost / 1.0e6), lost == 0 ? "" : "; " + lost + " did not arrive and were not shown");
        }
    }

    /** Instead of the game's own Mojang picture, which shows while Forge's screen is off. */
    public static void vanillaScreen(Minecraft mc, TextureManager textures) throws LWJGLException {
        if (!on || frames == 0) {
            mc.drawSplashScreen(textures);
        }
    }

    private static void decide() {
        try {
            if (!Display.isCreated()) {
                return;
            }
            decided = true;
            Minecraft mc = Minecraft.getMinecraft();
            why = !mc.isCallingFromMinecraftThread() ? "another thread loads the game" : !PackScreen.off(mc.gameDir) ? "Forge's own screen is on"
                    : !StartLook.read(new File(mc.gameDir, "config")).enabled() ? "turned off in the settings" : "";
            if (!why.isEmpty()) {
                return;
            }
            guard = new StartGuard(new File(mc.gameDir, "config/backportcore/start_window.txt"), BackportCore.VERSION);
            if (!guard.begin()) {
                why = "the game did not get past it before";
                LOGGER.info("The start's window stays off: the game did not get past it before. Delete config/backportcore/start_window.txt to try again.");
                return;
            }
            thread = Thread.currentThread();
            ForgeStartScreen.easeMotion();
            on = true;
        } catch (Throwable t) {
            decided = true;
            why = "it could not be prepared, " + t;
            LOGGER.warn("The start's window could not be prepared.", t);
        }
    }

    /** From {@link StartTick#poll}. */
    private static void passing() {
        if (!busy && !paused && Thread.currentThread() == thread) {
            picture();
        }
    }

    private static void picture() {
        long now = System.nanoTime();
        if (busy || now - last < interval) {
            return;
        }
        busy = true;
        try {
            if (draw()) {
                long done = System.nanoTime();
                cost = frames == 0 ? 0L : frames < WARM ? done - now : (cost * 7 + done - now) / 8;
                interval = Math.max(SHORTEST, Math.min(LONGEST, cost * COST));
                last = done;
                lostNow = 0;
                if (++frames == WARM) {
                    StartTick.drawWith(MainThreadStart::passing);
                }
            } else {
                last = now;
                if (ForgeStartScreen.lost && ++lost > 0 && ++lostNow >= LOST) {
                    on = false;
                    why = "the graphics took none of its pictures";
                    StartTick.drawWith(null);
                }
            }
            if (ForgeStartScreen.nothing()) {
                on = false;
                why = ForgeStartScreen.noneWhy;
                StartTick.drawWith(null);
            }
        } catch (Throwable t) {
            on = false;
            StartTick.drawWith(null);
            why = "it could not be drawn, " + t;
            LOGGER.warn("The start's window could not be drawn by the game's thread.", t);
        } finally {
            busy = false;
        }
    }

    /**
     * One picture. Everything it changes of the graphics' state is put back: the game may be in the middle of its own.
     *
     * <p>A phone's window holds nothing of the last picture once it is shown. Showing it again without a whole new one in
     * it gives whatever the graphics drew last, such as pieces of the launcher's buttons all over (Fold Craft Launcher).
     * So nothing is drawn while a list of drawing calls is recorded, which would take them, and a picture is only shown
     * once {@link StartDrawer#arrived} has seen it in the window.
     */
    private static boolean draw() {
        if (GL11.glGetInteger(GL11.GL_LIST_INDEX) != 0) {
            return false;
        }
        boolean buffers = OpenGlHelper.framebufferSupported;
        boolean shaders = OpenGlHelper.shadersSupported;
        int buffer = buffers ? GL11.glGetInteger(FRAMEBUFFER_BINDING) : 0;
        int program = shaders ? GL11.glGetInteger(GL20.GL_CURRENT_PROGRAM) : 0;
        int unit = GL11.glGetInteger(GL13.GL_ACTIVE_TEXTURE);
        if (buffer != 0) {
            OpenGlHelper.glBindFramebuffer(FRAMEBUFFER, 0);
        }
        if (program != 0) {
            GL20.glUseProgram(0);
        }
        if (unit != GL13.GL_TEXTURE0) {
            GL13.glActiveTexture(GL13.GL_TEXTURE0);
        }
        int texture = GL11.glGetInteger(GL11.GL_TEXTURE_BINDING_2D);
        boolean light = light(false);
        boolean drew;
        try {
            drew = ForgeStartScreen.mainFrame();
            if (drew) {
                show();
            }
        } finally {
            GL11.glBindTexture(GL11.GL_TEXTURE_2D, texture);
            if (light) {
                light(true);
            }
            if (unit != GL13.GL_TEXTURE0) {
                GL13.glActiveTexture(unit);
            }
            if (program != 0) {
                GL20.glUseProgram(program);
            }
            if (buffer != 0) {
                OpenGlHelper.glBindFramebuffer(FRAMEBUFFER, buffer);
            }
        }
        return drew;
    }

    /** Turns the light's texture on or off, which would darken the picture. @return whether it was on */
    private static boolean light(boolean on) {
        GL13.glActiveTexture(GL13.GL_TEXTURE1);
        boolean was = GL11.glIsEnabled(GL11.GL_TEXTURE_2D);
        if (on) {
            GL11.glEnable(GL11.GL_TEXTURE_2D);
        } else if (was) {
            GL11.glDisable(GL11.GL_TEXTURE_2D);
        }
        GL13.glActiveTexture(GL13.GL_TEXTURE0);
        return was;
    }

    private static boolean wholeUpdate;

    private static void show() {
        if (!wholeUpdate) {
            try {
                // Without the window's messages, as Forge's own screen does.
                Display.update(false);
                return;
            } catch (NoSuchMethodError e) {
                wholeUpdate = true;
            }
        }
        Display.update();
    }
}
