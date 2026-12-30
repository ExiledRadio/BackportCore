package com.exiledradio.backportcore.selftest.client;

import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;
import java.util.zip.ZipEntry;
import java.util.zip.ZipOutputStream;

import com.exiledradio.backportcore.BackportCore;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiMainMenu;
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
 * Dev only, environment variable {@code BACKPORTCORE_BACKPORTSOUNDS}: writes a small modern pack ({@code pack_format}
 * 48) to the run dir's {@code resourcepacks/} with a few vanilla sound files, then checks the backports' sound files
 * three times: with no pack picked (each answered by the backport itself), with the pack picked (each answered by the
 * pack's vanilla file, or by the pack's own file in the backport's namespace where it has one), and with it unpicked
 * again. Needs Caves &amp; Cliffs, Nether Update and Village &amp; Pillage in {@code mods/}; a check for a mod that is
 * missing is skipped. Logs BACKPORTSOUNDS PASS/FAIL lines and quits.
 */
@SideOnly(Side.CLIENT)
public final class ClientBackportSoundTests {

    private static final String PACK = "backportcore-sound-test.zip";

    /** {backport's sound file, the pack's file that should answer it}. */
    private static final String[][] SOUNDS = {
            {"cavesandcliffsbackport:sounds/music/game/an_ordinary_day.ogg", "minecraft/sounds/music/game/an_ordinary_day.ogg"},
            {"cavesandcliffsbackport:sounds/records/otherside.ogg", "minecraft/sounds/records/otherside.ogg"},
            {"cavesandcliffsbackport:sounds/block/candle/break1.ogg", "minecraft/sounds/block/candle/break1.ogg"},
            // 1.21.6 moved the glow squid to mob/.
            {"cavesandcliffsbackport:sounds/entity/glow_squid/ambient1.ogg", "minecraft/sounds/mob/glow_squid/ambient1.ogg"},
            // The pack's own file for the backport wins over its vanilla one.
            {"cavesandcliffsbackport:sounds/block/azalea/break1.ogg", "cavesandcliffsbackport/sounds/block/azalea/break1.ogg"},
            {"netherupdatebackport:sounds/records/pigstep.ogg", "minecraft/sounds/records/pigstep.ogg"},
            {"villagerbackport:sounds/block/note_block/banjo.ogg", "minecraft/sounds/note/banjo.ogg"},
            {"backportcore:sounds/modern/block/amethyst/break1.ogg", "minecraft/sounds/block/amethyst/break1.ogg"},
    };

    /** Pack files no check should be answered by: the vanilla azalea file the pack's own one beats. */
    private static final String[] DECOYS = {"minecraft/sounds/block/azalea/break1.ogg"};

    private int stage = -1;
    private int ticks;
    private int pass;
    private int fail;

    public static boolean active() {
        return System.getenv("BACKPORTCORE_BACKPORTSOUNDS") != null;
    }

    public static void register() {
        MinecraftForge.EVENT_BUS.register(new ClientBackportSoundTests());
    }

    private ClientBackportSoundTests() {
    }

    private void check(String what, boolean ok, Object detail) {
        BackportCore.LOGGER.info("BACKPORTSOUNDS {} {} ({})", ok ? "PASS" : "FAIL", what, detail);
        if (ok) {
            pass++;
        } else {
            fail++;
        }
    }

    /** @return the fake .ogg bytes the test pack holds at {@code file}: its own path, so every file differs */
    private static byte[] bytes(String file) {
        return ("backportcore sound test " + file).getBytes(StandardCharsets.UTF_8);
    }

    private static void writePack(File out) throws IOException {
        out.getParentFile().mkdirs();
        try (ZipOutputStream zip = new ZipOutputStream(new FileOutputStream(out))) {
            zip.putNextEntry(new ZipEntry("pack.mcmeta"));
            zip.write("{\"pack\":{\"pack_format\":48,\"description\":\"Backport Core sound test\"}}".getBytes(StandardCharsets.UTF_8));
            zip.closeEntry();
            List<String> files = new ArrayList<>();
            for (String[] s : SOUNDS) {
                files.add(s[1]);
            }
            files.addAll(Arrays.asList(DECOYS));
            for (String f : files) {
                zip.putNextEntry(new ZipEntry("assets/" + f));
                zip.write(bytes(f));
                zip.closeEntry();
            }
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
            if (stage < 0) {
                if (mc.currentScreen != null && mc.currentScreen.getClass().getName().contains("AccessibilityOnboarding")) {
                    mc.displayGuiScreen(new GuiMainMenu());
                }
                if (mc.currentScreen instanceof GuiMainMenu && ticks > 60) {
                    writePack(new File(mc.gameDir, "resourcepacks/" + PACK));
                    stage = 0;
                    ticks = 0;
                    pick(mc, false);
                }
                return;
            }
            if (ticks == 20) {
                verify(mc, stage == 1);
                stage++;
                ticks = 0;
                if (stage < 3) {
                    pick(mc, stage == 1);
                } else {
                    BackportCore.LOGGER.info("BACKPORTSOUNDS done: {} passed, {} failed", pass, fail);
                    mc.shutdown();
                }
            }
        } catch (Exception e) {
            BackportCore.LOGGER.error("BACKPORTSOUNDS FAIL error", e);
            mc.shutdown();
        }
    }

    private void pick(Minecraft mc, boolean withPack) {
        ResourcePackRepository repo = mc.getResourcePackRepository();
        repo.updateRepositoryEntriesAll();
        List<ResourcePackRepository.Entry> chosen = new ArrayList<>();
        if (withPack) {
            for (ResourcePackRepository.Entry e : repo.getRepositoryEntriesAll()) {
                if (e.getResourcePackName().equals(PACK)) {
                    chosen.add(e);
                }
            }
            check(PACK + " listed", chosen.size() == 1, chosen.size());
        }
        repo.setRepositories(withPack ? chosen : Collections.<ResourcePackRepository.Entry>emptyList());
        mc.refreshResources();
    }

    private void verify(Minecraft mc, boolean withPack) throws IOException {
        String state = withPack ? "picked" : stage == 0 ? "not picked" : "unpicked again";
        for (String[] s : SOUNDS) {
            ResourceLocation loc = new ResourceLocation(s[0]);
            if (!Loader.isModLoaded(loc.getNamespace())) {
                BackportCore.LOGGER.info("BACKPORTSOUNDS skip {}: {} not loaded", s[0], loc.getNamespace());
                continue;
            }
            String from;
            byte[] got;
            try (IResource r = mc.getResourceManager().getResource(loc)) {
                from = r.getResourcePackName();
                try (InputStream in = r.getInputStream()) {
                    got = org.apache.commons.io.IOUtils.toByteArray(in);
                }
            } catch (IOException e) {
                check(state + ": " + loc + " found", false, e.toString());
                continue;
            }
            if (withPack) {
                check(state + ": " + loc + " is the pack's " + s[1], Arrays.equals(got, bytes(s[1])),
                        from + ", " + got.length + " bytes");
            } else {
                boolean packs = false;
                for (String[] t : SOUNDS) {
                    packs |= Arrays.equals(got, bytes(t[1]));
                }
                for (String d : DECOYS) {
                    packs |= Arrays.equals(got, bytes(d));
                }
                check(state + ": " + loc + " is the backport's own", !packs && got.length > 1000 && from != null && !from.contains(PACK),
                        from + ", " + got.length + " bytes");
            }
        }
    }
}
