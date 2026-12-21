package com.exiledradio.backportcore.sound.client;

import com.exiledradio.backportcore.BackportCore;
import com.exiledradio.backportcore.CoreConfig;

import net.minecraft.client.Minecraft;
import net.minecraft.util.text.ITextComponent;
import net.minecraft.util.text.TextComponentTranslation;
import net.minecraft.util.text.TextFormatting;
import net.minecraft.util.text.event.ClickEvent;
import net.minecraft.util.text.event.HoverEvent;
import net.minecraftforge.client.event.ClientChatEvent;
import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.common.config.Config;
import net.minecraftforge.common.config.ConfigManager;
import net.minecraftforge.fml.common.eventhandler.EventPriority;
import net.minecraftforge.fml.common.eventhandler.SubscribeEvent;
import net.minecraftforge.fml.common.gameevent.TickEvent;
import net.minecraftforge.fml.relauncher.Side;
import net.minecraftforge.fml.relauncher.SideOnly;

/**
 * Asks in chat, once per start of the game, before {@link MojangAssets} downloads anything: a click starts it, another
 * stops the question for good. With {@code assets.sounds} ALWAYS there is no question, with OFF no download.
 *
 * @since 1.9.1
 */
@SideOnly(Side.CLIENT)
public final class MojangSoundPrompt {

    /** What the clicks "run"; they never leave the client (Forge raises its chat event before a clicked command is sent). */
    public static final String GET = "/backportcore:get-mojang-sounds";
    public static final String NEVER = "/backportcore:no-mojang-sounds";
    private static final String TEXT = "backportcore.mojangsounds.";
    /** In the world this long before the question. */
    private static final int WAIT = 60;

    /** For the client self-test: the last line put in chat. */
    public static volatile String lastSaid = "";

    private boolean told;
    private int ticks;

    private MojangSoundPrompt() {
    }

    static void register() {
        MinecraftForge.EVENT_BUS.register(new MojangSoundPrompt());
    }

    @SubscribeEvent
    public void onTick(TickEvent.ClientTickEvent event) {
        if (event.phase != TickEvent.Phase.END) {
            return;
        }
        Minecraft mc = Minecraft.getMinecraft();
        if (mc.world == null || mc.player == null) {
            this.ticks = 0;
            return;
        }
        if (this.told || ++this.ticks < WAIT || this.ticks % 20 != 0 || mc.currentScreen != null || MojangAssets.missing() == 0) {
            return;
        }
        CoreConfig.PackResourceMode mode = CoreConfig.assets.sounds;
        if (mode == CoreConfig.PackResourceMode.OFF) {
            return;
        }
        this.told = true;
        if (mode == CoreConfig.PackResourceMode.ALWAYS) { // set since the start
            MojangAssets.allow();
            return;
        }
        say(new TextComponentTranslation(TEXT + "missing").appendText(" ")
                .appendSibling(click("get", GET, TextFormatting.GREEN, MojangAssets.megabytes())).appendText(" ")
                .appendSibling(click("never", NEVER, TextFormatting.GRAY)));
    }

    private static ITextComponent click(String key, String runs, TextFormatting color, Object... args) {
        ITextComponent t = new TextComponentTranslation(TEXT + key, args);
        t.getStyle().setColor(color).setUnderlined(true).setClickEvent(new ClickEvent(ClickEvent.Action.RUN_COMMAND, runs))
                .setHoverEvent(new HoverEvent(HoverEvent.Action.SHOW_TEXT, new TextComponentTranslation(TEXT + key + ".info", args)));
        return t;
    }

    @SubscribeEvent(priority = EventPriority.HIGHEST)
    public void onChat(ClientChatEvent event) {
        if (GET.equals(event.getMessage())) {
            event.setMessage("");
            if (MojangAssets.allow()) {
                say(new TextComponentTranslation(TEXT + "getting"));
            }
        } else if (NEVER.equals(event.getMessage())) {
            event.setMessage("");
            CoreConfig.assets.sounds = CoreConfig.PackResourceMode.OFF;
            ConfigManager.sync(BackportCore.MOD_ID, Config.Type.INSTANCE);
            say(new TextComponentTranslation(TEXT + "off"));
        }
    }

    /** From the download's thread. */
    static void done(boolean ok) {
        Minecraft.getMinecraft().addScheduledTask(() -> say(new TextComponentTranslation(TEXT + (ok ? "done" : "failed"))));
    }

    private static void say(ITextComponent text) {
        Minecraft mc = Minecraft.getMinecraft();
        lastSaid = text.getUnformattedText();
        if (mc.ingameGUI != null && mc.world != null) {
            mc.ingameGUI.getChatGUI().printChatMessage(text);
        }
    }
}
