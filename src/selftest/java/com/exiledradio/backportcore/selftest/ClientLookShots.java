package com.exiledradio.backportcore.selftest;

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
 * {@code 1.12.2}) with no backport and none of the other self-tests' dummy versions, sizes the window to 1280x720,
 * saves the title screen, Options, Video Settings, the pause menu and F3
 * to {@code screenshots/look-<version>-<screen>.png}, logs
 * {@code LOOK SHOTS DONE} and closes the game.
 */
@SideOnly(Side.CLIENT)
final class ClientLookShots {

    static final String WORLD = "backportcore_lookshots";

    static String version() {
        return System.getenv("BACKPORTCORE_LOOKSHOTS");
    }

    static boolean active() {
        return version() != null;
    }

    static void register() {
        if (!"1.12.2".equals(version())) {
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
        add("f3", () -> {
            mc.displayGuiScreen(null);
            mc.gameSettings.showDebugInfo = true;
            return true;
        });
        add(null, () -> {
            mc.gameSettings.showDebugInfo = false;
            return true;
        });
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
            if (mc.currentScreen instanceof GuiMainMenu && ++this.ticks > 60) {
                if (mc.displayWidth != 1280 || mc.displayHeight != 720) {
                    size(mc, 1280, 720);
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
        // Keep the pointer off the buttons, so none shows hovered.
        org.lwjgl.input.Mouse.setCursorPosition(2, 2);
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
        if (event.phase != TickEvent.Phase.END || this.shot == null) {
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
