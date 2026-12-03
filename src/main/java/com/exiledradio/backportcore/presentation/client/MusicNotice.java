package com.exiledradio.backportcore.presentation.client;

import com.exiledradio.backportcore.BackportCore;
import com.exiledradio.backportcore.CoreConfig;
import com.exiledradio.backportcore.music.BackportMusic;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.FontRenderer;
import net.minecraft.client.gui.GuiConfirmOpenLink;
import net.minecraft.client.gui.GuiMainMenu;
import net.minecraft.client.gui.GuiScreen;
import net.minecraft.client.gui.GuiYesNoCallback;
import net.minecraft.client.resources.I18n;
import net.minecraftforge.client.event.GuiScreenEvent;
import net.minecraftforge.common.config.Config;
import net.minecraftforge.common.config.ConfigManager;
import net.minecraftforge.fml.common.eventhandler.SubscribeEvent;
import net.minecraftforge.fml.relauncher.Side;
import net.minecraftforge.fml.relauncher.SideOnly;
import org.lwjgl.input.Mouse;

import java.net.URI;

/**
 * Core 1.7.0: a small notice in the title screen's top-left corner while a backport with music is installed and
 * Backport Music ({@link BackportMusic}) is not. Two lines: what is missing, then three links: Download (opens
 * {@code presentation.musicDownloadLink}, through vanilla's open-link prompt when chat links ask first), Don't show
 * again (turns {@code presentation.musicNotice} off and saves it) and Close (hides it until the game restarts).
 */
@SideOnly(Side.CLIENT)
public final class MusicNotice {

    private static final int X = 4;
    private static final int Y = 4;
    private static final int LINE = 11;
    private static final int GAP = 10;

    private static boolean closed;
    private static Boolean wanted;

    /** For the client self-test: whether the notice was drawn on the last title-screen frame. */
    public static volatile boolean shown;

    /** @return true when the notice belongs on the title screen now */
    public static boolean visible() {
        if (closed || !CoreConfig.presentation.musicNotice) {
            return false;
        }
        if (wanted == null) {
            wanted = !BackportMusic.installed() && BackportMusic.anyOwnerInstalled();
        }
        return wanted;
    }

    /** @return the download link: the setting, or Core's default when that is empty */
    public static String link() {
        String link = CoreConfig.presentation.musicDownloadLink;
        return link == null || link.trim().isEmpty() ? BackportMusic.DEFAULT_DOWNLOAD_URL : link.trim();
    }

    private static String[] labels() {
        return new String[] {I18n.format("backportcore.music_notice.download"), I18n.format("backportcore.music_notice.hide"),
                I18n.format("backportcore.music_notice.close")};
    }

    /** @return which link (0 to 2) is at the point, or -1 */
    private static int linkAt(FontRenderer font, int mouseX, int mouseY) {
        int y = Y + LINE;
        if (mouseY < y - 1 || mouseY > y + font.FONT_HEIGHT) {
            return -1;
        }
        int x = X;
        String[] labels = labels();
        for (int i = 0; i < labels.length; i++) {
            int w = font.getStringWidth(labels[i]);
            if (mouseX >= x - 1 && mouseX <= x + w) {
                return i;
            }
            x += w + GAP;
        }
        return -1;
    }

    @SubscribeEvent
    public void onDraw(GuiScreenEvent.DrawScreenEvent.Post event) {
        if (!(event.getGui() instanceof GuiMainMenu)) {
            return;
        }
        if (!visible()) {
            shown = false;
            return;
        }
        FontRenderer font = Minecraft.getMinecraft().fontRenderer;
        font.drawStringWithShadow(I18n.format("backportcore.music_notice.text"), X, Y, 0xFFFF55);
        int hover = linkAt(font, event.getMouseX(), event.getMouseY());
        int x = X;
        String[] labels = labels();
        for (int i = 0; i < labels.length; i++) {
            font.drawStringWithShadow((i == hover ? "\u00a7n" : "") + labels[i], x, Y + LINE, i == 0 ? 0x55FFFF : 0xAAAAAA);
            x += font.getStringWidth(labels[i]) + GAP;
        }
        shown = true;
    }

    @SubscribeEvent
    public void onMouse(GuiScreenEvent.MouseInputEvent.Pre event) {
        if (!(event.getGui() instanceof GuiMainMenu) || !visible() || Mouse.getEventButton() != 0 || !Mouse.getEventButtonState()) {
            return;
        }
        GuiScreen menu = event.getGui();
        Minecraft mc = Minecraft.getMinecraft();
        int mouseX = Mouse.getEventX() * menu.width / mc.displayWidth;
        int mouseY = menu.height - Mouse.getEventY() * menu.height / mc.displayHeight - 1;
        int link = linkAt(mc.fontRenderer, mouseX, mouseY);
        if (link < 0) {
            return;
        }
        event.setCanceled(true);
        if (link == 0) {
            openLink(mc, menu, link());
        } else if (link == 1) {
            CoreConfig.presentation.musicNotice = false;
            ConfigManager.sync(BackportCore.MOD_ID, Config.Type.INSTANCE);
        } else {
            closed = true;
        }
    }

    /** As vanilla's chat links: the confirm screen first when Chat Links Prompt is on, then the system browser. */
    private static void openLink(Minecraft mc, GuiScreen back, String url) {
        if (!mc.gameSettings.chatLinksPrompt) {
            browse(url);
            return;
        }
        GuiYesNoCallback callback = (result, id) -> {
            if (result) {
                browse(url);
            }
            mc.displayGuiScreen(back);
        };
        mc.displayGuiScreen(new GuiConfirmOpenLink(callback, url, 0, true));
    }

    private static void browse(String url) {
        try {
            java.awt.Desktop.getDesktop().browse(new URI(url));
        } catch (Throwable t) {
            try {
                org.lwjgl.Sys.openURL(url);
            } catch (Throwable t2) {
                BackportCore.LOGGER.warn("Backport Music notice: could not open {}", url, t);
            }
        }
    }
}
