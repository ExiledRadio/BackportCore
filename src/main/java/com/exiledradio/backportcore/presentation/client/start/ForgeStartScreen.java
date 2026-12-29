package com.exiledradio.backportcore.presentation.client.start;

import com.exiledradio.backportcore.BackportCore;
import com.exiledradio.backportcore.CoreConfig;
import com.exiledradio.backportcore.presentation.GameVersion;
import com.exiledradio.backportcore.presentation.LookArea;
import com.exiledradio.backportcore.presentation.Presentation;
import com.exiledradio.backportcore.presentation.option.OptionStore;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.ScaledResolution;
import net.minecraftforge.common.ForgeVersion;
import net.minecraftforge.fml.client.SplashProgress;
import net.minecraftforge.fml.common.Loader;
import net.minecraftforge.fml.common.ProgressManager;
import net.minecraftforge.fml.relauncher.Side;
import net.minecraftforge.fml.relauncher.SideOnly;
import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;
import org.lwjgl.opengl.Display;
import org.lwjgl.opengl.GL11;

import java.io.File;
import java.lang.reflect.Field;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Iterator;
import java.util.List;

/**
 * The game's start as the Forge of the version it looks like shows it ({@link StartEra}), with this start's real
 * memory, steps, mods and versions. Patch P361 calls {@link #frame()} on Forge's splash thread after Forge has drawn its
 * own bars and before it shows the picture, so the thread, its context and its timing stay Forge's; Core only paints over it.
 * A pack's or a mod's own screen stays ({@link PackScreen}). Anything that goes
 * wrong here is logged once and leaves Forge's bars.
 *
 * <p>Runs from before the first mod is made: {@link #frame()} must not touch {@code Presentation} or {@code CoreConfig}.
 */
@SideOnly(Side.CLIENT)
public final class ForgeStartScreen {

    private static final Logger LOGGER = LogManager.getLogger("Backport Core");

    private static final StartDrawer DRAWER = new StartDrawer();
    private static final StartProgress PROGRESS = new StartProgress();

    private static StartLook look;
    private static Field[] questions;
    private static String forge;
    private static volatile boolean broken;
    /** The first load has faded away; later ones (F3 + T) are the game's own. */
    private static boolean over;
    private static boolean ended;
    /** Forge's own screen drew at least one frame. */
    static volatile boolean called;
    /** Core drew the start; when Forge's splash is off or replaced, the end stays the game's own too. */
    private static volatile boolean drawn;

    private ForgeStartScreen() {
    }

    // ---- While the game starts: Forge's splash thread ----

    /** From patch P361, once a frame. */
    public static void frame() {
        called = true;
        if (broken) {
            return;
        }
        try {
            draw();
        } catch (Throwable t) {
            broken = true;
            LOGGER.warn("The start screen could not be drawn; Forge's own shows.", t);
        } finally {
            GL11.glDisable(GL11.GL_TEXTURE_2D);
            GL11.glBlendFunc(GL11.GL_SRC_ALPHA, GL11.GL_ONE_MINUS_SRC_ALPHA);
        }
    }

    /** From {@link MainThreadStart}: the bars and the anvil never jump, however long the game was busy in between. */
    static void easeMotion() {
        onMainThread = true;
        DRAWER.ease();
    }

    /** The last picture did not arrive in the window, so it must not be shown. */
    static boolean lost;

    /** One picture from the game's thread. @return true when there is one to show */
    static boolean mainFrame() {
        called = true;
        lost = false;
        boolean[] drew = new boolean[1];
        guarded(() -> {
            // The game may be anywhere in its own work: what could keep a picture from the window is off.
            GL11.glColorMask(true, true, true, true);
            GL11.glDisable(GL11.GL_SCISSOR_TEST);
            GL11.glDisable(GL11.GL_STENCIL_TEST);
            GL11.glDisable(GL11.GL_COLOR_LOGIC_OP);
            drew[0] = draw();
            lost = drew[0] && !DRAWER.arrived(Display.getWidth(), Display.getHeight());
        });
        return drew[0] && !broken && !lost;
    }

    /** @return true when there is nothing more to draw: it failed, or the screen is a pack's own or an old Forge's */
    static boolean nothing() {
        return broken || none;
    }

    private static boolean onMainThread;
    private static Collection<String> jars;
    private static boolean none;
    /** Why there is nothing to draw, for the log. */
    static String noneWhy = "";

    /** @return true when Core drew it */
    private static boolean draw() throws Exception {
        long now = System.currentTimeMillis();
        Minecraft mc = Minecraft.getMinecraft();
        if (look == null) {
            look = StartLook.read(new File(mc.gameDir, "config"));
            PROGRESS.say(cleanroom() == null ? "Forge loading " + ForgeVersion.getVersion() : "Cleanroom loading " + cleanroom(), now);
        }
        if (!look.enabled() || PackScreen.own() || asking()) {
            none = true;
            noneWhy = !look.enabled() ? "turned off in the settings" : PackScreen.own() ? "the pack has its own" : "Forge asks a question";
            return false;
        }
        PROGRESS.update(bars(), now);
        GameVersion version = look.version(look.known() ? null : mods(mc));
        StartEra era = version == null ? StartEra.FORGE_1_12 : StartEra.forVersion(version);
        if (era == StartEra.FORGE_1_12) {
            none = version != null;
            noneWhy = "the game looks like 1.12.2 (no backport found)";
            return false;
        }
        DRAWER.start(era, version, look.dark(), Display.getWidth(), Display.getHeight(), mc.gameSettings.guiScale, PROGRESS, forgeText(), now);
        drawn = true;
        return true;
    }

    /** @return the ids of the installed mods, or null while Forge is still looking for them */
    private static Collection<String> mods(Minecraft mc) {
        try {
            Collection<String> ids = Loader.instance().getIndexedModList().keySet();
            // Forge's list begins empty and fills once all mods are found: until Core itself is in it, it says nothing.
            if (ids.contains(BackportCore.MOD_ID)) {
                return ids;
            }
        } catch (RuntimeException e) {
            // Not made yet.
        }
        if (onMainThread && jars == null) {
            // On a phone Forge looks for a long while, with nothing to see but white.
            jars = StartLook.inFolder(new File(mc.gameDir, "mods"));
        }
        return jars == null || jars.isEmpty() ? null : jars;
    }

    private static List<StartProgress.Bar> bars() {
        List<StartProgress.Bar> out = new ArrayList<StartProgress.Bar>();
        for (Iterator<ProgressManager.ProgressBar> it = ProgressManager.barIterator(); it.hasNext(); ) {
            ProgressManager.ProgressBar b = it.next();
            out.add(new StartProgress.Bar(b.getTitle(), b.getMessage(), b.getStep(), b.getSteps()));
        }
        return out;
    }

    /** Cleanroom asks questions on this screen (a mod missing, an old world): its own drawing stays then. */
    private static boolean asking() throws IllegalAccessException {
        if (questions == null) {
            List<Field> found = new ArrayList<Field>();
            for (String name : new String[] {"warningWarning", "warningPrompt"}) {
                try {
                    Field f = SplashProgress.class.getDeclaredField(name);
                    f.setAccessible(true);
                    found.add(f);
                } catch (NoSuchFieldException e) {
                    // Forge has no questions.
                }
            }
            questions = found.toArray(new Field[0]);
        }
        for (Field f : questions) {
            if (f.get(null) != null) {
                return true;
            }
        }
        return false;
    }

    /**
     * The corner's version, written as modern Forge writes it ("1.20.1-47.4.0") but with what really runs: Minecraft
     * 1.12.2 and this Forge's own version, or Cleanroom's.
     */
    static String forgeText() {
        if (forge == null) {
            forge = Loader.MC_VERSION + "-" + (cleanroom() == null ? ForgeVersion.getVersion() : "Cleanroom " + cleanroom());
        }
        return forge;
    }

    /** @return Cleanroom's version, or null on Forge */
    private static String cleanroom() {
        try {
            return (String) Class.forName("com.cleanroommc.common.CleanroomVersion").getMethod("getVersion").invoke(null);
        } catch (ReflectiveOperationException e) {
            return null;
        }
    }

    // ---- Once everything has loaded: the game's thread ----

    /** From Core's load-complete: the next start knows what is installed before its first mod is made. */
    public static void loadComplete() {
        OptionStore.put(StartLook.TOP_ID, Presentation.startTop().toString());
    }

    /** The first frame after the start: Forge's last steps are over, so this is the log's last line. */
    private static void loaded() {
        if (!ended) {
            ended = true;
            PROGRESS.done();
            PROGRESS.say("Mod loading complete - " + Loader.instance().getActiveModList().size() + " mods loaded", System.currentTimeMillis());
        }
    }

    private static StartEra era() {
        return CoreConfig.lookAndFeel.forgeStartScreen && drawn && !broken ? StartEra.forVersion(Presentation.newest(LookArea.STARTUP)) : StartEra.FORGE_1_12;
    }

    /** @return true while the start's end is Forge's window too, not the game's own screen (1.20.1 to 1.21.4) */
    public static boolean endsAsWindow() {
        return !over && era() == StartEra.WINDOW_1_20;
    }

    /** The window as it fades into the title screen. @param fade 1 to 0 */
    public static void drawEnd(Minecraft mc, float fade) {
        loaded();
        boolean dark = Presentation.MONOCHROME_LOGO.isShown() && Presentation.MONOCHROME_LOGO.get();
        guarded(() -> DRAWER.window(Presentation.newest(LookArea.STARTUP), dark, mc.displayWidth, mc.displayHeight, PROGRESS, forgeText(),
                true, System.currentTimeMillis(), fade));
    }

    /** 1.14 to 1.16: Forge's lines over the game's own loading screen, on every load. */
    public static void drawText(Minecraft mc) {
        StartEra era = era();
        if (era.text()) {
            loaded();
            guarded(() -> DRAWER.text(era, mc.displayWidth, mc.displayHeight, new ScaledResolution(mc).getScaleFactor(), PROGRESS,
                    System.currentTimeMillis()));
        }
    }

    /** The first load's screen is gone (Forge's splash thread too): called every frame from then on. */
    public static void finished() {
        if (!over) {
            over = true;
            DRAWER.release();
        }
    }

    private interface Drawing {
        void draw() throws Exception;
    }

    /** Draws with plain OpenGL and leaves every state, GlStateManager's copy included, as it was. */
    private static void guarded(Drawing d) {
        GL11.glPushAttrib(GL11.GL_ALL_ATTRIB_BITS);
        GL11.glMatrixMode(GL11.GL_PROJECTION);
        GL11.glPushMatrix();
        GL11.glMatrixMode(GL11.GL_MODELVIEW);
        GL11.glPushMatrix();
        try {
            GL11.glDisable(GL11.GL_LIGHTING);
            GL11.glDisable(GL11.GL_FOG);
            GL11.glDisable(GL11.GL_DEPTH_TEST);
            GL11.glDisable(GL11.GL_CULL_FACE);
            GL11.glDisable(GL11.GL_ALPHA_TEST);
            GL11.glDisable(GL11.GL_TEXTURE_2D);
            GL11.glEnable(GL11.GL_BLEND);
            GL11.glBlendFunc(GL11.GL_SRC_ALPHA, GL11.GL_ONE_MINUS_SRC_ALPHA);
            d.draw();
        } catch (Throwable t) {
            broken = true;
            noneWhy = "it could not be drawn, " + t;
            LOGGER.warn("The start screen could not be drawn; the game's own shows.", t);
        } finally {
            GL11.glMatrixMode(GL11.GL_PROJECTION);
            GL11.glPopMatrix();
            GL11.glMatrixMode(GL11.GL_MODELVIEW);
            GL11.glPopMatrix();
            GL11.glPopAttrib();
        }
    }
}
