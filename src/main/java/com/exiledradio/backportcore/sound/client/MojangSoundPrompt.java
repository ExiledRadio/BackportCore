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
 * Says in chat how {@link MojangAssets}' download goes. With {@code assets.downloadSounds} ALWAYS (the default since 1.9.2) it
 * starts with the main menu; a player in a world before it ends is told so, and one that failed is tried once more there.
 * With ASK the player is asked once per start of the game: a click starts it, another stops the question for good.
 * With OFF there is neither.
 *
 * @since 1.9.1
 */
@SideOnly(Side.CLIENT)
public final class MojangSoundPrompt {

    /** What the clicks "run"; they never leave the client (Forge raises its chat event before a clicked command is sent). */
    public static final String GET = "/backportcore:get-mojang-sounds";
    public static final String NEVER = "/backportcore:no-mojang-sounds";
    private static final String TEXT = "backportcore.mojangsounds.";
    /** In the world this long before a line. */
    private static final int WAIT = 60;

    /** For the client self-test: the last line put in chat. */
    private static volatile String lastSaid = "";

    /** Whether the player saw that a download runs: only then is its end worth a line. */
    private static volatile boolean announced;
    /** ALWAYS: whether this start's second try, in the world, has been made. */
    private static volatile boolean retried;
    /** Whether the effects are in: the music still comes then, without another "downloading" and "ready". */
    private static volatile boolean ready;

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
        if (++this.ticks < WAIT || this.ticks % 20 != 0) {
            return;
        }
        CoreConfig.PackResourceMode mode = CoreConfig.assets.downloadSounds;
        if (mode == CoreConfig.PackResourceMode.ALWAYS) {
            always();
            return;
        }
        if (this.told || mode == CoreConfig.PackResourceMode.OFF || mc.currentScreen != null || MojangAssets.missing() == 0) {
            return;
        }
        this.told = true;
        say(new TextComponentTranslation(TEXT + "missing").appendText(" ")
                .appendSibling(click("get", GET, TextFormatting.GREEN, MojangAssets.megabytes())).appendText(" ")
                .appendSibling(click("never", NEVER, TextFormatting.GRAY)));
    }

    private static void always() {
        if (!MojangAssets.running() && MojangAssets.missing() > 0 && !retried) {
            retried = true; // before the thread can end
            boolean said = announced || ready;
            announced = !ready;
            if (MojangAssets.allow() && !said) {
                say(new TextComponentTranslation(TEXT + "getting"));
            }
        } else if (MojangAssets.running() && !announced && !ready) {
            announced = true;
            say(new TextComponentTranslation(TEXT + "getting"));
        }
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
            announced = true;
            ready = false;
            if (MojangAssets.allow()) {
                say(new TextComponentTranslation(TEXT + "getting"));
            }
        } else if (NEVER.equals(event.getMessage())) {
            event.setMessage("");
            CoreConfig.assets.downloadSounds = CoreConfig.PackResourceMode.OFF;
            ConfigManager.sync(BackportCore.MOD_ID, Config.Type.INSTANCE);
            say(new TextComponentTranslation(TEXT + "off"));
        }
    }

    /** From the download's thread. */
    static void done(boolean ok) {
        Minecraft.getMinecraft().addScheduledTask(() -> {
            ready |= ok;
            boolean always = CoreConfig.assets.downloadSounds == CoreConfig.PackResourceMode.ALWAYS;
            if (!ok && always && !retried) {
                return; // tried again in the world, and told then
            }
            if (announced) {
                announced = false;
                say(new TextComponentTranslation(TEXT + (ok ? "done" : always ? "failed.always" : "failed")));
            }
        });
    }

    private static void say(ITextComponent text) {
        Minecraft mc = Minecraft.getMinecraft();
        lastSaid = text.getUnformattedText();
        if (mc.ingameGUI != null && mc.world != null) {
            mc.ingameGUI.getChatGUI().printChatMessage(text);
        }
    }

    /** For Core's self-tests: {@link #lastSaid}. */
    public static String lastSaidForTests() {
        return lastSaid;
    }
}
