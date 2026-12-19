package com.exiledradio.backportcore.selftest;

import com.exiledradio.backportcore.BackportCore;
import com.exiledradio.backportcore.client.posteffect.VanillaShaderPrompt;
import com.exiledradio.backportcore.datapack.client.PackResourcesClient;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiChat;
import net.minecraft.client.gui.GuiMainMenu;
import net.minecraft.client.resources.ResourcePackRepository;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.nbt.NBTTagList;
import net.minecraft.util.ScreenShotHelper;
import net.minecraft.world.GameType;
import net.minecraft.world.WorldSettings;
import net.minecraft.world.WorldType;
import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.fml.common.eventhandler.SubscribeEvent;
import net.minecraftforge.fml.common.gameevent.TickEvent;
import net.minecraftforge.fml.relauncher.Side;
import net.minecraftforge.fml.relauncher.SideOnly;

import org.apache.commons.io.FileUtils;

import java.io.File;
import java.nio.charset.StandardCharsets;
import java.util.Collections;
import java.util.zip.ZipEntry;
import java.util.zip.ZipOutputStream;

/**
 * Dev only, environment variable {@code BACKPORTCORE_SHADERASK} with {@code runClient -Pselftest=all}: a resource pack for
 * 1.21.1 with half a core shader of its own. {@link VanillaShaderPrompt} must ask, nothing may come before the click, and
 * the files after it. Downloads Minecraft 1.21.1 from Mojang (27 MB).
 */
@SideOnly(Side.CLIENT)
public final class ClientShaderPromptTests {

    private static final String PACK = "bc-shaderask.zip";
    private static final File FILES = new File(Minecraft.getMinecraft().gameDir, "backportcore/vanilla-shaders");

    private int stage;
    private int ticks;
    private int pass;
    private int fail;
    private String shot;

    public static boolean active() {
        return System.getenv("BACKPORTCORE_SHADERASK") != null;
    }

    public static void register() {
        MinecraftForge.EVENT_BUS.register(new ClientShaderPromptTests());
    }

    private void check(String what, boolean ok, Object detail) {
        BackportCore.LOGGER.info("SHADERASK {} {} ({})", ok ? "PASS" : "FAIL", what, detail);
        if (ok) {
            this.pass++;
        } else {
            this.fail++;
        }
    }

    private void next() {
        this.stage++;
        this.ticks = 0;
    }

    private static int files() {
        String[] all = FILES.list();
        return all == null ? 0 : all.length;
    }

    private static void entry(ZipOutputStream zip, String name, String text) throws Exception {
        zip.putNextEntry(new ZipEntry(name));
        zip.write(text.getBytes(StandardCharsets.UTF_8));
        zip.closeEntry();
    }

    private void server() {
        NBTTagCompound root = new NBTTagCompound();
        NBTTagList packs = new NBTTagList();
        for (String sha : new String[] {"../../project/x", "0c3ec587af28e5a785c0b4a7b8a30f9a8f78f838"}) {
            NBTTagCompound pack = new NBTTagCompound();
            pack.setString("file", "\\\\host\\share\\p.zip");
            pack.setString("sha1", sha);
            packs.appendTag(pack);
        }
        root.setTag("packs", packs);
        PackResourcesClient.fromElsewhere(root);
        NBTTagCompound odd = packs.getCompoundTagAt(0);
        NBTTagCompound good = packs.getCompoundTagAt(1);
        check("a server's file paths and odd checksums are dropped, its checksum kept",
                !odd.hasKey("file") && !good.hasKey("file") && !odd.hasKey("sha1") && good.hasKey("sha1"), root);
    }

    @SubscribeEvent
    public void tick(TickEvent.ClientTickEvent event) {
        if (event.phase != TickEvent.Phase.END || this.shot != null) {
            return;
        }
        this.ticks++;
        try {
            step(Minecraft.getMinecraft());
        } catch (Exception e) {
            BackportCore.LOGGER.error("SHADERASK FAIL stage " + this.stage, e);
            Minecraft.getMinecraft().shutdown();
            this.stage = 99;
        }
    }

    private void step(Minecraft mc) throws Exception {
        switch (this.stage) {
            case 0:
                if (mc.currentScreen != null && mc.currentScreen.getClass().getName().contains("AccessibilityOnboarding")) {
                    mc.displayGuiScreen(new GuiMainMenu());
                }
                if (!(mc.currentScreen instanceof GuiMainMenu) || this.ticks <= 60) {
                    break;
                }
                server();
                FileUtils.deleteDirectory(FILES);
                FileUtils.deleteDirectory(new File(mc.gameDir, "saves/bc-shaderask"));
                File zip = new File(mc.getResourcePackRepository().getDirResourcepacks(), PACK);
                try (ZipOutputStream out = new ZipOutputStream(java.nio.file.Files.newOutputStream(zip.toPath()))) {
                    entry(out, "pack.mcmeta", "{\"pack\":{\"pack_format\":34,\"description\":\"half a shader\"}}");
                    // Text in cyan. Its vertex shader and fog.glsl are vanilla's.
                    entry(out, "assets/minecraft/shaders/core/rendertype_text.fsh", "#version 150\n#moj_import <fog.glsl>\n"
                            + "uniform sampler2D Sampler0;\nuniform vec4 ColorModulator;\nuniform float FogStart;\nuniform float FogEnd;\n"
                            + "uniform vec4 FogColor;\nin float vertexDistance;\nin vec4 vertexColor;\nin vec2 texCoord0;\nout vec4 fragColor;\n"
                            + "void main() {\n    vec4 c = texture(Sampler0, texCoord0) * vertexColor * ColorModulator;\n    if (c.a < 0.1) discard;\n"
                            + "    fragColor = linear_fog(vec4(0.0, c.g, c.b, c.a), vertexDistance, FogStart, FogEnd, FogColor);\n}\n");
                }
                ResourcePackRepository repo = mc.getResourcePackRepository();
                repo.updateRepositoryEntriesAll();
                for (ResourcePackRepository.Entry e : repo.getRepositoryEntriesAll()) {
                    if (e.getResourcePackName().equals(PACK)) {
                        repo.setRepositories(Collections.singletonList(e));
                        mc.gameSettings.resourcePacks.add(PACK);
                    }
                }
                mc.refreshResources();
                mc.gameSettings.tutorialStep = net.minecraft.client.tutorial.TutorialSteps.NONE;
                mc.gameSettings.pauseOnLostFocus = false;
                mc.launchIntegratedServer("bc-shaderask", "bc-shaderask",
                        new WorldSettings(20261218L, GameType.CREATIVE, false, false, WorldType.FLAT).enableCommands());
                next();
                break;
            case 1:
                if (!VanillaShaderPrompt.lastSaid.isEmpty()) {
                    check("the question names the version", VanillaShaderPrompt.lastSaid.contains("1.21.1"), VanillaShaderPrompt.lastSaid);
                    mc.displayGuiScreen(new GuiChat());
                    next();
                } else if (this.ticks > 2400) {
                    check("a question came", false, this.ticks);
                    this.stage = 4;
                }
                break;
            case 2:
                if (this.ticks == 100) {
                    check("nothing was downloaded before the click", files() == 0, files());
                    this.shot = "shaderask-question";
                } else if (this.ticks > 102) {
                    mc.currentScreen.sendChatMessage(VanillaShaderPrompt.GET, false);
                    next();
                }
                break;
            case 3:
                if (files() > 0 && new File(FILES, "1.21.1.zip").isFile() && this.ticks % 100 == 0 || this.ticks > 3600) {
                    check("the shader files came, and nothing else stayed", files() == 1 && new File(FILES, "1.21.1.zip").length() < 2000000,
                            java.util.Arrays.toString(FILES.list()) + " " + new File(FILES, "1.21.1.zip").length());
                    check("the last line says so", VanillaShaderPrompt.lastSaid.contains("1.21.1"), VanillaShaderPrompt.lastSaid);
                    this.shot = "shaderask-done";
                    next();
                }
                break;
            case 4:
                BackportCore.LOGGER.info("SHADERASK DONE pass {} fail {}", this.pass, this.fail);
                mc.gameSettings.resourcePacks.remove(PACK);
                mc.gameSettings.saveOptions();
                mc.shutdown();
                this.stage = 99;
                break;
            default:
                break;
        }
    }

    @SubscribeEvent
    public void onRender(TickEvent.RenderTickEvent event) {
        if (event.phase == TickEvent.Phase.END && this.shot != null) {
            Minecraft mc = Minecraft.getMinecraft();
            ScreenShotHelper.saveScreenshot(mc.gameDir, this.shot + ".png", mc.displayWidth, mc.displayHeight, mc.getFramebuffer());
            this.shot = null;
        }
    }
}
