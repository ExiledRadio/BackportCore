package com.exiledradio.backportcore.selftest.client;

import com.exiledradio.backportcore.BackportCore;
import com.exiledradio.backportcore.presentation.JoinShield;
import com.exiledradio.backportcore.presentation.SpawnProgress;
import com.exiledradio.backportcore.presentation.client.JoinLoadingScreen;
import com.exiledradio.backportcore.presentation.client.WorldLoadingScreen;
import com.exiledradio.backportcore.selftest.SelfTestRunner;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiMainMenu;
import net.minecraft.entity.player.EntityPlayerMP;
import net.minecraft.server.integrated.IntegratedServer;
import net.minecraft.util.DamageSource;
import net.minecraft.util.math.ChunkPos;
import net.minecraft.util.math.MathHelper;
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
import java.util.UUID;

import static com.exiledradio.backportcore.selftest.SelfTestRunner.check;

/**
 * The world-loading screen with no spawn chunks prepared (1.21.9's rule, Tricky Trials Backport's default), which the dev
 * client has no backport for: {@code SpawnProgress.testRadiusForTests()} stands in for Tricky Trials' answer. A new world then
 * prepares nothing; the screen must stay up through the join, follow the chunks loading around the player, and close
 * once the player's 7 by 7 has loaded and the player's own section has been built, as 1.21.9's {@code LevelLoadTracker}.
 * The main presentation tests cover the other case (1.12.2's 25 by 25, the screen closing as the server starts).
 */
@SideOnly(Side.CLIENT)
public final class ClientJoinLoadingTests {

    private static final String WORLD = "bc-joinload-selftest";

    static boolean done;
    private static boolean hitSent;
    /** Set on the server thread: the shield was up when the void damage was dealt, and the health after it. */
    private static volatile boolean hitShielded;
    private static volatile float healthAfterHit = -1.0F;
    private static int stage;
    private static int ticks;

    private ClientJoinLoadingTests() {
    }

    /**
     * Dev only, environment variable {@code BACKPORTCORE_JOINLOADTEST=1} with {@code runClient -Pselftest=all}: only
     * this test, from the title screen; logs {@code CLIENT SELFTEST JOINLOAD DONE pass=N fail=M} and quits.
     */
    public static boolean active() {
        return System.getenv("BACKPORTCORE_JOINLOADTEST") != null;
    }

    /**
     * {@code BACKPORTCORE_JOINLOADTEST=slow}: the screen counts the player's chunks as still loading for 50 s, as a
     * large pack's first world does, and the void hit lands at 42 s, past the shield's old 40 s cap.
     */
    private static final long SLOW_MS = "slow".equals(System.getenv("BACKPORTCORE_JOINLOADTEST")) ? 50000L : 0L;
    private static final long SLOW_HIT_MS = 42000L;
    /**
     * {@code BACKPORTCORE_JOINLOADTEST=short}: render distance 2. The server then loads the 7 by 7 and no more, and never
     * finishes (or sends) its south and east edge: the screen waited a minute for those.
     */
    private static final boolean SHORT = "short".equals(System.getenv("BACKPORTCORE_JOINLOADTEST"));
    private static int distanceBefore;
    private static long launchedAt;

    public static void register() {
        // The dev client has no backport: a 1.16 piece gives the grid screen (1.14 on), as the main suite's tests do.
        com.exiledradio.backportcore.presentation.Presentation.version("1.16");
        MinecraftForge.EVENT_BUS.register(new Alone());
    }

    /** Runs {@link #tick} on its own after the title screen has settled. */
    private static final class Alone {
        private int menuTicks;
        private boolean started;
        private boolean finished;

        @SubscribeEvent
        public void onTick(TickEvent.ClientTickEvent event) {
            if (event.phase != TickEvent.Phase.END || this.finished) {
                return;
            }
            Minecraft mc = Minecraft.getMinecraft();
            if (!this.started) {
                if (mc.currentScreen instanceof GuiMainMenu && ++this.menuTicks >= 100) {
                    this.started = true;
                }
                return;
            }
            if (!done) {
                ClientJoinLoadingTests.tick(mc);
                return;
            }
            if (mc.world == null) {
                this.finished = true;
                BackportCore.LOGGER.info("CLIENT SELFTEST JOINLOAD DONE pass={} fail={}", SelfTestRunner.pass, SelfTestRunner.fail);
                mc.shutdown();
            }
        }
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
                    if (mc.player != null && mc.world != null && mc.currentScreen instanceof JoinLoadingScreen && !hitSent
                            && (SLOW_MS == 0L || Minecraft.getSystemTime() >= launchedAt + SLOW_HIT_MS)) {
                        hitSent = true;
                        hitBehindScreen(mc);
                    }
                    if (mc.player != null && mc.world != null && !(mc.currentScreen instanceof JoinLoadingScreen)) {
                        joined(mc);
                        stage = 2;
                        ticks = 0;
                    } else if (ticks > 1600 + SLOW_MS / 50L) {
                        check("client join: the world loaded within 80 s (and the slow hold)", false, "screen "
                                + (mc.currentScreen == null ? "none" : mc.currentScreen.getClass().getSimpleName()));
                        stage = 2;
                        ticks = 0;
                    }
                    break;
                case 2:
                    if (ticks >= 10) {
                        mc.gameSettings.renderDistanceChunks = distanceBefore;
                        SpawnProgress.setRadiusForTests(null);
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
            SpawnProgress.setRadiusForTests(null);
            done = true;
        }
    }

    private static void loadWorld(Minecraft mc) throws Exception {
        FileUtils.deleteDirectory(new File(mc.gameDir, "saves/" + WORLD));
        SpawnProgress.setRadiusForTests(-1);
        WorldLoadingScreen.resetStats();
        JoinLoadingScreen.resetStats();
        JoinShield.resetStats();
        hitSent = false;
        hitShielded = false;
        healthAfterHit = -1.0F;
        launchedAt = Minecraft.getSystemTime();
        distanceBefore = mc.gameSettings.renderDistanceChunks;
        if (SHORT) {
            mc.gameSettings.renderDistanceChunks = 2;
        }
        JoinLoadingScreen.holdUntilForTests(SLOW_MS > 0L ? launchedAt + SLOW_MS : 0L);
        mc.launchIntegratedServer(WORLD, WORLD, new WorldSettings(20261202L, GameType.CREATIVE, true, false, WorldType.DEFAULT));
        // The server has started, having prepared nothing: 1.21.9's 10 of 59 for its start, the screen still up.
        check("client join: no spawn chunks: the server goes on recording for the joining player", SpawnProgress.isPlayerStage(),
                "active " + SpawnProgress.isActive());
        check("client join: the server's start counts 10 of 59 (16%)", SpawnProgress.percent() == 16 || SpawnProgress.playerJoined(),
                SpawnProgress.percent());
        check("client join: Core's screen took GuiScreenWorking's place", mc.currentScreen instanceof JoinLoadingScreen,
                mc.currentScreen == null ? "none" : mc.currentScreen.getClass().getName());
    }

    /**
     * While the screen is still up: void damage (which hurts in creative too) on the server. 1.21.4's joining player
     * takes none; the tester who drowned behind 1.12.2's screen did.
     */
    private static void hitBehindScreen(Minecraft mc) {
        final IntegratedServer server = mc.getIntegratedServer();
        final UUID id = mc.player.getUniqueID();
        if (server == null) {
            return;
        }
        server.addScheduledTask(new Runnable() {
            @Override
            public void run() {
                EntityPlayerMP player = server.getPlayerList().getPlayerByUUID(id);
                if (player == null) {
                    return;
                }
                hitShielded = JoinShield.shields(player);
                player.attackEntityFrom(DamageSource.OUT_OF_WORLD, 6.0F);
                healthAfterHit = player.getHealth();
            }
        });
    }

    private static void joined(Minecraft mc) {
        ChunkPos player = new ChunkPos(MathHelper.floor(mc.player.posX) >> 4, MathHelper.floor(mc.player.posZ) >> 4);
        String what = "opened " + JoinLoadingScreen.openedForTests() + ", " + JoinLoadingScreen.framesDrawnForTests() + " frames (" + JoinLoadingScreen.framesInWorldForTests()
                + " in the world), up " + JoinLoadingScreen.upMsForTests() + " ms, center " + JoinLoadingScreen.centerAtCloseForTests() + " player " + player
                + ", 7x7 " + JoinLoadingScreen.playerAreaAtCloseForTests() + " (" + JoinLoadingScreen.fullAtCloseForTests() + " full) at " + JoinLoadingScreen.percentAtCloseForTests()
                + "%, " + JoinLoadingScreen.shownAtCloseForTests() + " cells (" + JoinLoadingScreen.outsideAtCloseForTests() + " outside 11x11), grid steps "
                + WorldLoadingScreen.fillStepsForTests() + (JoinLoadingScreen.timedOutForTests() ? ", timed out" : "")
                + (JoinLoadingScreen.sectionGraceUsedForTests() ? ", section not built" : "") + "; player ticks held: client "
                + JoinLoadingScreen.playerTicksHeldForTests() + " (sounds " + JoinLoadingScreen.soundsHeldForTests() + "), server " + JoinShield.ticksHeldForTests() + "; void hit shielded " + hitShielded
                + ", health after " + healthAfterHit + ", damage cancelled " + JoinShield.damageCancelledForTests();
        BackportCore.LOGGER.info("CLIENT SELFTEST join screen: {}", what);
        check("client join: the screen stayed up through the join", JoinLoadingScreen.openedForTests() == 1 && JoinLoadingScreen.framesInWorldForTests() > 0, what);
        JoinLoadingScreen.holdUntilForTests(0L);
        check("client join: it closed when the player's chunks were ready, not on a timeout",
                JoinLoadingScreen.closedReadyForTests() && !JoinLoadingScreen.timedOutForTests(), what);
        if (SLOW_MS > 0L) {
            check("client join (slow): it stayed up while loading went on, past 40 s", JoinLoadingScreen.upMsForTests() > 40000L, what);
        }
        check("client join: it closed promptly once ready (within 10 s)", JoinLoadingScreen.upMsForTests() > 0
                && JoinLoadingScreen.upMsForTests() < SLOW_MS + 10000L, what);
        check("client join: the client did not tick its player behind the screen", JoinLoadingScreen.playerTicksHeldForTests() > 0, what);
        check("client join: the server did not tick the joining player behind the screen", JoinShield.ticksHeldForTests() > 0, what);
        check("client join: the player took no damage behind the screen",
                hitShielded && healthAfterHit == mc.player.getMaxHealth() && JoinShield.damageCancelledForTests() > 0, what);
        check("client join: the grid moved to the player's chunk", player.equals(JoinLoadingScreen.centerAtCloseForTests()), what);
        check("client join: the player's 7 by 7 was full, at 100%",
                JoinLoadingScreen.fullAtCloseForTests() >= (SHORT ? 16 : 49) && JoinLoadingScreen.percentAtCloseForTests() == 100, what);
        // 1.21.9 draws only the chunks its player ticket generates: a square, not 1.12.2's nearest-first disc.
        check("client join: the grid is a square around the player (11 by 11, nothing outside)",
                JoinLoadingScreen.outsideAtCloseForTests() == 0 && JoinLoadingScreen.shownAtCloseForTests() >= (SHORT ? 49 : 81) && JoinLoadingScreen.shownAtCloseForTests() <= 121, what);
        check("client join: the grid filled chunk by chunk", WorldLoadingScreen.fillStepsForTests() >= 5, what);
        check("client join: the player stage ended with the screen", !SpawnProgress.isActive(), "active " + SpawnProgress.isActive());
    }
}
