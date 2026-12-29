package com.exiledradio.backportcore.selftest.client;

import java.awt.image.BufferedImage;
import java.io.File;
import java.io.InputStream;
import java.util.ArrayList;
import java.util.List;
import java.util.zip.ZipEntry;
import java.util.zip.ZipFile;

import javax.imageio.ImageIO;

import com.exiledradio.backportcore.BackportCore;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiMainMenu;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.client.resources.IResource;
import net.minecraft.client.resources.ResourcePackRepository;
import net.minecraft.util.ResourceLocation;
import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.fml.common.Loader;
import net.minecraftforge.fml.common.eventhandler.SubscribeEvent;
import net.minecraftforge.fml.common.gameevent.TickEvent;
import net.minecraftforge.fml.relauncher.Side;
import net.minecraftforge.fml.relauncher.SideOnly;

/**
 * Dev only, environment variable {@code BACKPORTCORE_BACKPORTPACKS}: comma-separated pack file names in the run
 * dir's {@code resourcepacks/}, each {@code <file>=<namespace>/<folder>} naming where that pack keeps the barrel (a
 * modern pack's {@code minecraft/block}, a 1.12.2 pack's {@code futuremc/block} ...). Picks each pack alone, reloads,
 * and checks that the backports' textures of the same blocks come from it: the resource manager's answer and the
 * stitched sprite's pixels. Needs a backport with those blocks in {@code mods/} (Village &amp; Pillage, Caves &amp;
 * Cliffs). Logs BACKPORTPACKS PASS/FAIL lines and quits.
 */
@SideOnly(Side.CLIENT)
public final class ClientBackportPackTests {

    /** {backport texture, the vanilla name a pack keeps it under}. */
    private static final String[][] TEXTURES = {
            {"villagerbackport:blocks/barrel_side", "barrel_side"},
            {"villagerbackport:blocks/smoker_front", "smoker_front"},
            {"villagerbackport:blocks/loom_front", "loom_front"},
            {"villagerbackport:blocks/lectern_front", "lectern_front"},
            {"villagerbackport:blocks/smithing_table_front", "smithing_table_front"},
            {"villagerbackport:blocks/composter_side", "composter_side"},
            {"villagerbackport:blocks/stonecutter_saw", "stonecutter_saw"},
            {"cavesandcliffsbackport:block/deepslate", "deepslate"},
            {"cavesandcliffsbackport:block/copper_block", "copper_block"},
    };

    private final List<String[]> packs = new ArrayList<>();
    private int at = -1;
    private int ticks;
    private int pass;
    private int fail;

    public static boolean active() {
        return System.getenv("BACKPORTCORE_BACKPORTPACKS") != null;
    }

    public static void register() {
        MinecraftForge.EVENT_BUS.register(new ClientBackportPackTests());
    }

    private ClientBackportPackTests() {
        for (String p : System.getenv("BACKPORTCORE_BACKPORTPACKS").split(",")) {
            int eq = p.lastIndexOf('=');
            packs.add(new String[] {p.substring(0, eq), p.substring(eq + 1)});
        }
    }

    private void check(String what, boolean ok, Object detail) {
        BackportCore.LOGGER.info("BACKPORTPACKS {} {} ({})", ok ? "PASS" : "FAIL", what, detail);
        if (ok) {
            pass++;
        } else {
            fail++;
        }
    }

    @SubscribeEvent
    public void tick(TickEvent.ClientTickEvent event) {
        if (event.phase != TickEvent.Phase.END) {
            return;
        }
        Minecraft mc = Minecraft.getMinecraft();
        ticks++;
        try {
            if (at < 0) {
                if (mc.currentScreen != null && mc.currentScreen.getClass().getName().contains("AccessibilityOnboarding")) {
                    mc.displayGuiScreen(new GuiMainMenu());
                }
                if (mc.currentScreen instanceof GuiMainMenu && ticks > 60) {
                    at = 0;
                    ticks = 0;
                    pick(mc);
                }
                return;
            }
            if (ticks == 20) {
                verify(mc, packs.get(at));
                at++;
                ticks = 0;
                if (at < packs.size()) {
                    pick(mc);
                } else {
                    BackportCore.LOGGER.info("BACKPORTPACKS done: {} passed, {} failed", pass, fail);
                    mc.shutdown();
                }
            }
        } catch (Exception e) {
            BackportCore.LOGGER.error("BACKPORTPACKS FAIL error", e);
            mc.shutdown();
        }
    }

    private void pick(Minecraft mc) {
        ResourcePackRepository repo = mc.getResourcePackRepository();
        repo.updateRepositoryEntriesAll();
        List<ResourcePackRepository.Entry> chosen = new ArrayList<>();
        for (ResourcePackRepository.Entry e : repo.getRepositoryEntriesAll()) {
            if (e.getResourcePackName().equals(packs.get(at)[0])) {
                chosen.add(e);
            }
        }
        check(packs.get(at)[0] + " listed", chosen.size() == 1, chosen.size());
        repo.setRepositories(chosen);
        mc.refreshResources();
    }

    private void verify(Minecraft mc, String[] pack) throws Exception {
        File file = new File(mc.gameDir, "resourcepacks/" + pack[0]);
        try (ZipFile zip = new ZipFile(file)) {
            for (String[] t : TEXTURES) {
                ResourceLocation tex = new ResourceLocation(t[0]);
                if (!Loader.isModLoaded(tex.getNamespace())) {
                    continue;
                }
                ZipEntry e = zip.getEntry("assets/" + pack[1] + "/" + t[1] + ".png");
                if (e == null) {
                    BackportCore.LOGGER.info("BACKPORTPACKS skip {}: {} has no {}", t[0], pack[0], pack[1] + "/" + t[1]);
                    continue;
                }
                BufferedImage want;
                try (InputStream in = zip.getInputStream(e)) {
                    want = ImageIO.read(in);
                }
                ResourceLocation file2 = new ResourceLocation(tex.getNamespace(), "textures/" + tex.getPath() + ".png");
                String from;
                try (IResource r = mc.getResourceManager().getResource(file2)) {
                    from = r.getResourcePackName();
                }
                check(pack[0] + ": " + file2 + " answered by the pack", from != null && from.contains(pack[0]), from);
                TextureAtlasSprite s = mc.getTextureMapBlocks().getAtlasSprite(t[0]);
                boolean same = s != null && s.getFrameCount() > 0 && s.getIconWidth() == want.getWidth();
                int diff = -1;
                if (same) {
                    int[] px = s.getFrameTextureData(0)[0];
                    diff = 0;
                    for (int y = 0; y < s.getIconHeight() && y < want.getHeight(); y++) {
                        for (int x = 0; x < s.getIconWidth(); x++) {
                            int a = px[y * s.getIconWidth() + x];
                            int b = want.getRGB(x, y);
                            if ((a >>> 24) != 0 && (a & 0xFFFFFF) != (b & 0xFFFFFF)) {
                                diff++;
                            }
                        }
                    }
                }
                check(pack[0] + ": stitched " + t[0] + " has the pack's pixels", diff == 0,
                        s == null ? "no sprite" : s.getIconName() + " " + s.getIconWidth() + "px vs " + want.getWidth() + "px, " + diff + " differ");
            }
        }
    }
}
