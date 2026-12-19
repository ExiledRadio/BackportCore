package com.exiledradio.backportcore.client.posteffect;

import com.exiledradio.backportcore.CoreConfig;

import net.minecraft.client.Minecraft;
import net.minecraft.util.text.ITextComponent;
import net.minecraft.util.text.TextComponentTranslation;
import net.minecraft.util.text.TextFormatting;
import net.minecraft.util.text.event.ClickEvent;
import net.minecraft.util.text.event.HoverEvent;
import net.minecraftforge.client.event.ClientChatEvent;
import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.fml.common.eventhandler.EventPriority;
import net.minecraftforge.fml.common.eventhandler.SubscribeEvent;
import net.minecraftforge.fml.common.gameevent.TickEvent;
import net.minecraftforge.fml.relauncher.Side;
import net.minecraftforge.fml.relauncher.SideOnly;

import java.util.ArrayList;
import java.util.Collections;
import java.util.EnumSet;
import java.util.List;
import java.util.Set;

/**
 * Asks in chat, once per version until other resource packs are picked, before {@link VanillaShaders} downloads anything: a click in the message
 * starts it. With {@code textures.vanillaShaderFiles} ALWAYS there is no question, with OFF no download.
 *
 * @since 1.9.1
 */
@SideOnly(Side.CLIENT)
public final class VanillaShaderPrompt {

    /** What the click "runs"; it never leaves the client (Forge raises its chat event before a clicked command is sent). */
    public static final String GET = "/backportcore:get-vanilla-shaders";
    private static final String TEXT = "backportcore.resourcepack.shaders.";
    /** In the world this long before the question: a pack's shaders are tried one after another as things are drawn. */
    private static final int WAIT = 60;

    /** For the client self-test: the last line put in chat. */
    public static volatile String lastSaid = "";

    private final Set<ChainFile.Era> told = EnumSet.noneOf(ChainFile.Era.class);
    private List<String> packs = Collections.emptyList();
    private int ticks;

    private VanillaShaderPrompt() {
    }

    public static void register() {
        MinecraftForge.EVENT_BUS.register(new VanillaShaderPrompt());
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
        if (++this.ticks < WAIT || this.ticks % 20 != 0 || mc.currentScreen != null) {
            return;
        }
        Set<ChainFile.Era> need = VanillaShaders.waiting();
        if (need.isEmpty()) {
            return;
        }
        CoreConfig.PackResourceMode mode = CoreConfig.textures.vanillaShaderFiles;
        if (mode == CoreConfig.PackResourceMode.ALWAYS) {
            VanillaShaders.allow();
            return;
        }
        if (!this.packs.equals(mc.gameSettings.resourcePacks)) {
            this.packs = new ArrayList<String>(mc.gameSettings.resourcePacks);
            this.told.clear();
        }
        if (mode == CoreConfig.PackResourceMode.OFF || !this.told.addAll(need)) {
            return;
        }
        StringBuilder versions = new StringBuilder();
        int size = 0;
        for (ChainFile.Era era : need) {
            versions.append(versions.length() == 0 ? "" : ", ").append(era.folder);
            size += VanillaShaders.megabytes(era);
        }
        ITextComponent click = new TextComponentTranslation(TEXT + "get");
        click.getStyle().setColor(TextFormatting.GREEN).setUnderlined(true)
                .setClickEvent(new ClickEvent(ClickEvent.Action.RUN_COMMAND, GET))
                .setHoverEvent(new HoverEvent(HoverEvent.Action.SHOW_TEXT, new TextComponentTranslation(TEXT + "get.info", size)));
        say(new TextComponentTranslation(TEXT + "missing", versions.toString()).appendText(" ").appendSibling(click));
    }

    @SubscribeEvent(priority = EventPriority.HIGHEST)
    public void onChat(ClientChatEvent event) {
        if (GET.equals(event.getMessage())) {
            event.setMessage("");
            if (CoreConfig.textures.vanillaShaderFiles != CoreConfig.PackResourceMode.OFF && VanillaShaders.allow()) {
                say(new TextComponentTranslation(TEXT + "getting"));
            }
        }
    }

    /** From the download's thread. */
    static void done(ChainFile.Era era, boolean ok) {
        if (CoreConfig.textures.vanillaShaderFiles != CoreConfig.PackResourceMode.ASK) {
            return; // the log says it
        }
        Minecraft.getMinecraft().addScheduledTask(() -> say(new TextComponentTranslation(TEXT + (ok ? "done" : "failed"), era.folder)));
    }

    private static void say(ITextComponent text) {
        Minecraft mc = Minecraft.getMinecraft();
        lastSaid = text.getUnformattedText();
        if (mc.ingameGUI != null && mc.world != null) {
            mc.ingameGUI.getChatGUI().printChatMessage(text);
        }
    }
}
