package com.exiledradio.backportcore.selftest.client;

import java.io.File;

import org.lwjgl.BufferUtils;
import org.lwjgl.opengl.GL11;

import com.exiledradio.backportcore.BackportCore;
import com.exiledradio.backportcore.presentation.LookArea;
import com.exiledradio.backportcore.presentation.Presentation;
import com.exiledradio.backportcore.presentation.VanillaRevisions;
import com.exiledradio.backportcore.presentation.client.StartupScreen;

import net.minecraft.client.Minecraft;
import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.fml.common.eventhandler.EventPriority;
import net.minecraftforge.fml.common.eventhandler.SubscribeEvent;
import net.minecraftforge.fml.common.gameevent.TickEvent;
import net.minecraftforge.fml.relauncher.Side;
import net.minecraftforge.fml.relauncher.SideOnly;

/**
 * Dev only, environment variable {@code BACKPORTCORE_STARTUPSHOTS=<look>} with {@code runClient -Pselftest=all}: the
 * startup screen at the end of the game's start, as an author's look asks for it. Saves
 * {@code screenshots/startup-<look>-full.png} (its first second, bar full), {@code -fade.png} (halfway through the
 * fade) and {@code -title.png} (the title screen after), read from the back buffer since the screen draws after the
 * frame, and quits. Logs how long after the load's end its first frame came.
 */
@SideOnly(Side.CLIENT)
public final class ClientStartupShots {

    private int stage;
    private long titleAt = -1L;

    public static boolean active() {
        return System.getenv("BACKPORTCORE_STARTUPSHOTS") != null;
    }

    private static String look() {
        return System.getenv("BACKPORTCORE_STARTUPSHOTS");
    }

    public static void register() {
        if (!"1.12.2".equals(look())) {
            Presentation.requestLook(look());
        }
        MinecraftForge.EVENT_BUS.register(new ClientStartupShots());
    }

    @SubscribeEvent(priority = EventPriority.LOWEST)
    public void onRender(TickEvent.RenderTickEvent event) {
        if (event.phase != TickEvent.Phase.END) {
            return;
        }
        Minecraft mc = Minecraft.getMinecraft();
        long start = StartupScreen.fadeStartForTest();
        long t = start < 0 ? -1L : Minecraft.getSystemTime() - start;
        switch (this.stage) {
            case 0:
                if (t >= 200L) {
                    BackportCore.LOGGER.info("STARTUP SHOTS look {}: startup screen {} (startup area at {})", look(),
                            VanillaRevisions.startup(), Presentation.newest(LookArea.STARTUP));
                    shot(mc, "full");
                    this.stage = 1;
                } else if (start < 0 && mc.currentScreen != null && VanillaRevisions.startup() == VanillaRevisions.Startup.NONE) {
                    BackportCore.LOGGER.info("STARTUP SHOTS look {}: no startup screen of Core's", look());
                    this.stage = 2;
                    this.titleAt = Minecraft.getSystemTime();
                }
                break;
            case 1:
                if (t >= 1500L) {
                    shot(mc, "fade");
                    this.stage = 2;
                    this.titleAt = Minecraft.getSystemTime();
                }
                break;
            case 2:
                if (Minecraft.getSystemTime() - this.titleAt > 3000L) {
                    shot(mc, "title");
                    BackportCore.LOGGER.info("STARTUP SHOTS DONE");
                    this.stage = 3;
                    mc.shutdown();
                }
                break;
            default:
                break;
        }
    }

    private static void shot(Minecraft mc, String name) {
        int w = mc.displayWidth;
        int h = mc.displayHeight;
        java.nio.IntBuffer buf = BufferUtils.createIntBuffer(w * h);
        GL11.glReadBuffer(GL11.GL_BACK);
        GL11.glPixelStorei(GL11.GL_PACK_ALIGNMENT, 1);
        GL11.glReadPixels(0, 0, w, h, org.lwjgl.opengl.GL12.GL_BGRA, org.lwjgl.opengl.GL12.GL_UNSIGNED_INT_8_8_8_8_REV, buf);
        java.awt.image.BufferedImage img = new java.awt.image.BufferedImage(w, h, java.awt.image.BufferedImage.TYPE_INT_RGB);
        for (int y = 0; y < h; y++) {
            for (int x = 0; x < w; x++) {
                img.setRGB(x, h - 1 - y, buf.get(y * w + x) & 0xFFFFFF);
            }
        }
        File file = new File(mc.gameDir, "screenshots/startup-" + look() + "-" + name + ".png");
        try {
            file.getParentFile().mkdirs();
            javax.imageio.ImageIO.write(img, "png", file);
            BackportCore.LOGGER.info("STARTUP SHOT {}", file.getName());
        } catch (java.io.IOException e) {
            BackportCore.LOGGER.error("STARTUP SHOT {}", file.getName(), e);
        }
    }
}
