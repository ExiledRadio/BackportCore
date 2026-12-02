package com.exiledradio.backportcore.selftest;

import com.exiledradio.backportcore.BackportCore;
import com.exiledradio.backportcore.presentation.SpawnProgress;
import com.exiledradio.backportcore.presentation.client.JoinLoadingScreen;
import com.exiledradio.backportcore.presentation.client.WorldLoadingScreen;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiMainMenu;
import net.minecraft.util.math.ChunkPos;
import net.minecraft.util.math.MathHelper;
import net.minecraft.world.GameType;
import net.minecraft.world.WorldSettings;
import net.minecraft.world.WorldType;
import net.minecraftforge.fml.relauncher.Side;
import net.minecraftforge.fml.relauncher.SideOnly;
import org.apache.commons.io.FileUtils;

import java.io.File;

import static com.exiledradio.backportcore.selftest.SelfTestRunner.check;

/**
 * The world-loading screen with no spawn chunks prepared (1.21.9's rule, Tricky Trials Backport's default), which the dev
 * client has no backport for: {@code SpawnProgress.testRadius} stands in for Tricky Trials' answer. A new world then
 * prepares nothing; the screen must stay up through the join, follow the chunks loading around the player, and close
 * once the player's 7 by 7 has loaded and the player's own section has been built, as 1.21.9's {@code LevelLoadTracker}.
 * The main presentation tests cover the other case (1.12.2's 25 by 25, the screen closing as the server starts).
 */
@SideOnly(Side.CLIENT)
final class ClientJoinLoadingTests {

    private static final String WORLD = "bc-joinload-selftest";

    static boolean done;
    private static int stage;
    private static int ticks;

    private ClientJoinLoadingTests() {
    }

    static void tick(Minecraft mc) {
        ticks++;
        try {
            switch (stage) {
                case 0:
                    loadWorld(mc);
                    stage = 1;
                    ticks = 0;
                    break;
                case 1:
                    if (mc.player != null && mc.world != null && !(mc.currentScreen instanceof JoinLoadingScreen)) {
                        joined(mc);
                        stage = 2;
                        ticks = 0;
                    } else if (ticks > 1600) {
                        check("client join: the world loaded within 80 s", false, "screen "
                                + (mc.currentScreen == null ? "none" : mc.currentScreen.getClass().getSimpleName()));
                        stage = 2;
                        ticks = 0;
                    }
                    break;
                case 2:
                    if (ticks >= 10) {
                        SpawnProgress.testRadius = null;
                        mc.loadWorld(null);
                        mc.displayGuiScreen(new GuiMainMenu());
                        done = true;
                    }
                    break;
                default:
                    done = true;
                    break;
            }
        } catch (Throwable t) {
            SelfTestRunner.fail("client join stage " + stage + " threw", t.toString());
            BackportCore.LOGGER.error("CLIENT SELFTEST join stage {} threw", stage, t);
            SpawnProgress.testRadius = null;
            done = true;
        }
    }

    private static void loadWorld(Minecraft mc) throws Exception {
        FileUtils.deleteDirectory(new File(mc.gameDir, "saves/" + WORLD));
        SpawnProgress.testRadius = -1;
        WorldLoadingScreen.resetStats();
        JoinLoadingScreen.resetStats();
        mc.launchIntegratedServer(WORLD, WORLD, new WorldSettings(20261202L, GameType.CREATIVE, true, false, WorldType.DEFAULT));
        // The server has started, having prepared nothing: 1.21.9's 10 of 59 for its start, the screen still up.
        check("client join: no spawn chunks: the server goes on recording for the joining player", SpawnProgress.isPlayerStage(),
                "active " + SpawnProgress.isActive());
        check("client join: the server's start counts 10 of 59 (16%)", SpawnProgress.percent() == 16 || SpawnProgress.playerJoined(),
                SpawnProgress.percent());
        check("client join: Core's screen took GuiScreenWorking's place", mc.currentScreen instanceof JoinLoadingScreen,
                mc.currentScreen == null ? "none" : mc.currentScreen.getClass().getName());
    }

    private static void joined(Minecraft mc) {
        ChunkPos player = new ChunkPos(MathHelper.floor(mc.player.posX) >> 4, MathHelper.floor(mc.player.posZ) >> 4);
        String what = "opened " + JoinLoadingScreen.opened + ", " + JoinLoadingScreen.framesDrawn + " frames (" + JoinLoadingScreen.framesInWorld
                + " in the world), up " + JoinLoadingScreen.upMs + " ms, center " + JoinLoadingScreen.centerAtClose + " player " + player
                + ", 7x7 " + JoinLoadingScreen.playerAreaAtClose + " (" + JoinLoadingScreen.fullAtClose + " full) at " + JoinLoadingScreen.percentAtClose
                + "%, " + JoinLoadingScreen.shownAtClose + " cells (" + JoinLoadingScreen.outsideAtClose + " outside 11x11), grid steps "
                + WorldLoadingScreen.fillSteps + (JoinLoadingScreen.timedOut ? ", timed out" : "");
        BackportCore.LOGGER.info("CLIENT SELFTEST join screen: {}", what);
        check("client join: the screen stayed up through the join", JoinLoadingScreen.opened == 1 && JoinLoadingScreen.framesInWorld > 0, what);
        check("client join: it closed when the player's chunks were ready, not on the 30 s timeout",
                JoinLoadingScreen.closedReady && !JoinLoadingScreen.timedOut, what);
        check("client join: the grid moved to the player's chunk", player.equals(JoinLoadingScreen.centerAtClose), what);
        check("client join: the player's 7 by 7 was full, at 100%",
                JoinLoadingScreen.fullAtClose == 49 && JoinLoadingScreen.percentAtClose == 100, what);
        // 1.21.9 draws only the chunks its player ticket generates: a square, not 1.12.2's nearest-first disc.
        check("client join: the grid is a square around the player (11 by 11, nothing outside)",
                JoinLoadingScreen.outsideAtClose == 0 && JoinLoadingScreen.shownAtClose >= 81 && JoinLoadingScreen.shownAtClose <= 121, what);
        check("client join: the grid filled chunk by chunk", WorldLoadingScreen.fillSteps >= 5, what);
        check("client join: the player stage ended with the screen", !SpawnProgress.isActive(), "active " + SpawnProgress.isActive());
    }
}
