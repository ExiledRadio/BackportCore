package com.exiledradio.backportcore.client.posteffect;

import com.exiledradio.backportcore.CoreConfig;

import net.minecraft.client.Minecraft;
import net.minecraft.util.text.ITextComponent;
import net.minecraft.util.text.TextComponentTranslation;
import net.minecraftforge.common.MinecraftForge;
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
 * Says in chat, once per version until other resource packs are picked, that a pack needs a newer Minecraft's shader files
 * and that installing that version in the launcher supplies them ({@link VanillaShaders}). Core downloads nothing for it.
 *
 * @since 1.9.1
 */
@SideOnly(Side.CLIENT)
public final class VanillaShaderPrompt {

    private static final String TEXT = "backportcore.resourcepack.shaders.";
    /** In the world this long before the message: a pack's shaders are tried one after another as things are drawn. */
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
        if (!this.packs.equals(mc.gameSettings.resourcePacks)) {
            this.packs = new ArrayList<String>(mc.gameSettings.resourcePacks);
            this.told.clear();
        }
        if (!CoreConfig.textures.vanillaShaderFiles || !this.told.addAll(need)) {
            return;
        }
        StringBuilder versions = new StringBuilder();
        for (ChainFile.Era era : need) {
            versions.append(versions.length() == 0 ? "" : ", ").append(era.folder);
        }
        say(new TextComponentTranslation(TEXT + "missing", versions.toString()).appendText(" ")
                .appendSibling(new TextComponentTranslation(TEXT + "install", versions.toString())));
    }

    private static void say(ITextComponent text) {
        Minecraft mc = Minecraft.getMinecraft();
        lastSaid = text.getUnformattedText();
        if (mc.ingameGUI != null && mc.world != null) {
            mc.ingameGUI.getChatGUI().printChatMessage(text);
        }
    }
}
