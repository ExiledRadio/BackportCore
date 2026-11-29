package com.exiledradio.backportcore.selftest.lookshots;

import com.exiledradio.backportcore.BackportCore;
import com.exiledradio.backportcore.presentation.Presentation;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiIngameMenu;
import net.minecraft.client.gui.GuiMainMenu;
import net.minecraft.client.gui.GuiOptions;
import net.minecraft.client.gui.GuiVideoSettings;
import net.minecraft.util.ScreenShotHelper;
import net.minecraft.world.GameType;
import net.minecraft.world.WorldSettings;
import net.minecraft.world.WorldType;
import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.fml.common.eventhandler.EventPriority;
import net.minecraftforge.fml.common.eventhandler.SubscribeEvent;
import net.minecraftforge.fml.common.gameevent.TickEvent;
import net.minecraftforge.fml.relauncher.Side;
import net.minecraftforge.fml.relauncher.SideOnly;
import org.apache.commons.io.FileUtils;

import java.io.File;
import java.util.ArrayList;
import java.util.List;
import java.util.function.Supplier;

/**
 * Dev only, environment variable {@code BACKPORTCORE_LOOKSHOTS=<version>} with {@code runClient -Pselftest=all}: the
 * screenshots of {@code docs/LOOK_VERSIONS.md}. Asks for that look ({@link Presentation#requestLook}, or none for
 * {@code 1.12.2}) with no backport and none of the other self-tests' dummy versions, sizes the window to 1600x900,
 * saves the title screen, Options, Video Settings, the world-loading screen, the pause menu, F3 and the saving
 * screen to {@code screenshots/look-<version>-<screen>.png}, logs
 * {@code LOOK SHOTS DONE} and closes the game.
 */
@SideOnly(Side.CLIENT)
public final class ClientLookShots {

    static final String WORLD = "backportcore_lookshots";

    /**
     * The look to shoot: environment variable {@code BACKPORTCORE_LOOKSHOTS}, else the first line of
     * {@code config/backportcore/lookshots.txt} (for a real instance, with {@link LookShotsMod}'s jar). {@code 1.12.2}
     * asks for no look; a value starting with {@code cfg-} asks for none either, so the pack's own Look Version setting
     * and installed backports decide, and only names the shots.
     */
    public static String version() {
        String env = System.getenv("BACKPORTCORE_LOOKSHOTS");
        if (env != null) {
            return env;
        }
        java.io.File f = new java.io.File("config/backportcore/lookshots.txt");
        try {
            return f.isFile() ? org.apache.commons.io.FileUtils.readLines(f, "UTF-8").get(0).trim() : null;
        } catch (java.io.IOException | IndexOutOfBoundsException e) {
            return null;
        }
    }

    public static boolean active() {
        return version() != null;
    }

    public static void register() {
        if (!"1.12.2".equals(version()) && !version().startsWith("cfg-")) {
            Presentation.requestLook(version());
        }
        MinecraftForge.EVENT_BUS.register(new ClientLookShots());
    }

    private final String prefix = "look-" + version() + "-";
    private final List<String> names = new ArrayList<String>();
    private final List<Supplier<Boolean>> steps = new ArrayList<Supplier<Boolean>>();
    private int step = -1;
    private int ticks;
    private int waited;
    private int turns;
    private String shot;

    private ClientLookShots() {
        Minecraft mc = Minecraft.getMinecraft();
        add(null, () -> {
            BackportCore.LOGGER.info("LOOK SHOTS look {} (asked {})", Presentation.newest(), Presentation.requestedLook());
            return show(new GuiMainMenu());
        });
        add(null, () -> ++this.waited > 3);
        add("title", () -> true);
        add("options", () -> show(new GuiOptions(new GuiMainMenu(), mc.gameSettings)));
        add("video", () -> show(new GuiVideoSettings(new GuiMainMenu(), mc.gameSettings)));
        add(null, () -> {
            try {
                FileUtils.deleteDirectory(new File(mc.gameDir, "saves/" + WORLD));
            } catch (java.io.IOException e) {
                BackportCore.LOGGER.error("LOOK SHOTS delete world", e);
            }
            mc.gameSettings.tutorialStep = net.minecraft.client.tutorial.TutorialSteps.NONE;
            mc.displayGuiScreen(null);
            mc.launchIntegratedServer(WORLD, WORLD, new WorldSettings(20261128L, GameType.CREATIVE, true, false, WorldType.DEFAULT));
            // The loading screen draws into a framebuffer of its own, which still holds its last frame.
            net.minecraft.client.shader.Framebuffer fb = framebufferOf(mc.loadingScreen);
            ScreenShotHelper.saveScreenshot(mc.gameDir, this.prefix + "loading.png", mc.displayWidth, mc.displayHeight,
                    fb != null ? fb : mc.getFramebuffer());
            this.waited = 0;
            return true;
        });
        add(null, () -> mc.world != null && mc.player != null && mc.currentScreen == null && ++this.waited > 6);
        add(null, () -> {
            mc.player.rotationPitch = 10.0F;
            mc.player.rotationYaw = 135.0F;
            return true;
        });
        add("pause", () -> show(new GuiIngameMenu()));
        add(null, () -> {
            // F3's targeted-block lines need a block in reach: look down at the ground ahead, turning until one is hit.
            mc.displayGuiScreen(null);
            mc.player.rotationPitch = 45.0F;
            net.minecraft.util.math.RayTraceResult hit = mc.objectMouseOver;
            if (hit != null && hit.typeOfHit == net.minecraft.util.math.RayTraceResult.Type.BLOCK) {
                return true;
            }
            if (++this.turns > 8) {
                BackportCore.LOGGER.error("LOOK SHOTS no block in reach for F3");
                return true;
            }
            mc.player.rotationYaw += 45.0F;
            return false;
        });
        add("f3", () -> {
            mc.gameSettings.showDebugInfo = true;
            return true;
        });
        add(null, () -> {
            mc.gameSettings.showDebugInfo = false;
            mc.displayGuiScreen(null);
            // No disconnect packet first: the integrated server would shut itself down on it, and loadWorld would then
            // wait forever for a shutdown task that server thread never runs.
            mc.loadWorld(null);
            // "Saving world" is drawn into the main framebuffer while the server saves.
            ScreenShotHelper.saveScreenshot(mc.gameDir, this.prefix + "saving.png", mc.displayWidth, mc.displayHeight, mc.getFramebuffer());
            mc.displayGuiScreen(new GuiMainMenu());
            return true;
        });
    }

    @javax.annotation.Nullable
    private static net.minecraft.client.shader.Framebuffer framebufferOf(Object screen) {
        for (Class<?> c = screen.getClass(); c != null && c != Object.class; c = c.getSuperclass()) {
            for (java.lang.reflect.Field f : c.getDeclaredFields()) {
                if (f.getType() == net.minecraft.client.shader.Framebuffer.class) {
                    try {
                        f.setAccessible(true);
                        Object fb = f.get(screen);
                        if (fb != null) {
                            return (net.minecraft.client.shader.Framebuffer) fb;
                        }
                    } catch (IllegalAccessException e) {
                        return null;
                    }
                }
            }
        }
        return null;
    }

    private static boolean show(net.minecraft.client.gui.GuiScreen screen) {
        Minecraft.getMinecraft().displayGuiScreen(screen);
        return true;
    }

    private void add(String name, Supplier<Boolean> step) {
        this.names.add(name);
        this.steps.add(step);
    }

    private static void size(Minecraft mc, int w, int h) {
        try {
            org.lwjgl.opengl.Display.setDisplayMode(new org.lwjgl.opengl.DisplayMode(w, h));
            java.lang.reflect.Method resize = net.minecraftforge.fml.common.ObfuscationReflectionHelper.findMethod(
                    Minecraft.class, "func_71370_a", void.class, int.class, int.class);
            resize.invoke(mc, w, h);
        } catch (Exception e) {
            BackportCore.LOGGER.error("LOOK SHOTS resize", e);
        }
    }

    @SubscribeEvent
    public void onTick(TickEvent.ClientTickEvent event) {
        if (event.phase != TickEvent.Phase.END) {
            return;
        }
        Minecraft mc = Minecraft.getMinecraft();
        if (this.step < 0) {
            if (mc.currentScreen != null && mc.currentScreen.getClass().getName().equals(
                    "com.exiledradio.backportcore.presentation.client.AccessibilityOnboarding$Screen")) {
                // 1.19.4's first-start onboarding ("Press enter to enable the narrator") waits for a key: Continue.
                com.exiledradio.backportcore.presentation.option.OptionStore.put(
                        com.exiledradio.backportcore.presentation.client.AccessibilityOnboarding.STORE_KEY, "false");
                mc.displayGuiScreen(new GuiMainMenu());
                return;
            }
            if (mc.currentScreen instanceof GuiMainMenu && ++this.ticks > 60) {
                if (mc.displayWidth != 1600 || mc.displayHeight != 900) {
                    size(mc, 1600, 900);
                    this.ticks = 0;
                    return;
                }
                this.step = 0;
                this.ticks = 0;
                run();
            }
            return;
        }
        if (this.shot != null || ++this.ticks < 20) {
            return;
        }
        this.ticks = 0;
        this.step++;
        if (this.step >= this.steps.size()) {
            BackportCore.LOGGER.info("LOOK SHOTS DONE {}", version());
            mc.shutdown();
            return;
        }
        run();
    }

    private void run() {
        boolean done;
        try {
            done = this.steps.get(this.step).get();
        } catch (RuntimeException e) {
            BackportCore.LOGGER.error("LOOK SHOTS step " + this.step, e);
            done = true;
        }
        if (!done) {
            this.step--;
            return;
        }
        this.shot = this.names.get(this.step);
    }

    @SubscribeEvent(priority = EventPriority.LOWEST)
    public void onRender(TickEvent.RenderTickEvent event) {
        if (event.phase == TickEvent.Phase.START) {
            // Every frame, before the screen draws: the pointer in the top-left corner, where no screen has a button.
            // Only over a screen: in game the pointer is grabbed and moving it would turn the camera.
            if (Minecraft.getMinecraft().currentScreen != null) {
                org.lwjgl.input.Mouse.setCursorPosition(1, Minecraft.getMinecraft().displayHeight - 2);
            }
            return;
        }
        if (this.shot == null) {
            return;
        }
        if (++this.ticks < 10) {
            return;
        }
        Minecraft mc = Minecraft.getMinecraft();
        ScreenShotHelper.saveScreenshot(mc.gameDir, this.prefix + this.shot + ".png", mc.displayWidth, mc.displayHeight, mc.getFramebuffer());
        BackportCore.LOGGER.info("LOOK SHOT {} ({})", this.shot, mc.currentScreen == null ? "none" : mc.currentScreen.getClass().getSimpleName());
        this.shot = null;
        this.ticks = 0;
    }
}
