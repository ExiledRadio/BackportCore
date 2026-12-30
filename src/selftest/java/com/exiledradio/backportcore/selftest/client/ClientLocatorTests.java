package com.exiledradio.backportcore.selftest.client;

import com.exiledradio.backportcore.BackportCore;
import com.exiledradio.backportcore.CoreConfig;
import com.exiledradio.backportcore.locator.LocatorBar;
import com.exiledradio.backportcore.locator.client.LocatorBarClient;
import com.exiledradio.backportcore.presentation.Feature;
import com.exiledradio.backportcore.presentation.Features;
import com.exiledradio.backportcore.selftest.SelfTestRunner;
import com.mojang.authlib.GameProfile;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiMainMenu;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.entity.player.EntityPlayerMP;
import net.minecraft.scoreboard.ScorePlayerTeam;
import net.minecraft.server.integrated.IntegratedServer;
import net.minecraft.util.ScreenShotHelper;
import net.minecraft.util.text.TextFormatting;
import net.minecraft.world.EnumDifficulty;
import net.minecraft.world.GameType;
import net.minecraft.world.WorldServer;
import net.minecraft.world.WorldSettings;
import net.minecraft.world.WorldType;
import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.common.util.FakePlayer;
import net.minecraftforge.common.util.FakePlayerFactory;
import net.minecraftforge.fml.common.eventhandler.SubscribeEvent;
import net.minecraftforge.fml.common.gameevent.TickEvent;
import net.minecraftforge.fml.relauncher.Side;
import net.minecraftforge.fml.relauncher.SideOnly;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

import static com.exiledradio.backportcore.selftest.SelfTestRunner.check;

/**
 * 1.21.6's locator bar in a dev client, end to end: fake players on the integrated server are waypoints
 * ({@link LocatorBar#testSources}), the client subscribes, the packets arrive and the bar is drawn in the experience
 * bar's place. Five players around the camera: in view, above the screen (red team), beyond the view distance (a chunk),
 * past 332 blocks (an angle) and behind. Screenshots in {@code eclipse/screenshots/locator_*.png}. Run with
 * {@code BACKPORTCORE_LOCATORTEST=1 ./gradlew runClient -Pselftest=all}; it closes the game.
 */
@SideOnly(Side.CLIENT)
public final class ClientLocatorTests {

    private static final String WORLD = "bcst_locator";

    private int stage;
    private int ticks;
    private int framesAt;
    private final List<FakePlayer> fakes = new ArrayList<FakePlayer>();

    private ClientLocatorTests() {
    }

    public static boolean active() {
        return System.getenv("BACKPORTCORE_LOCATORTEST") != null;
    }

    public static void register() {
        MinecraftForge.EVENT_BUS.register(new ClientLocatorTests());
    }

    @SubscribeEvent
    public void onTick(TickEvent.ClientTickEvent event) {
        if (event.phase != TickEvent.Phase.END) {
            return;
        }
        Minecraft mc = Minecraft.getMinecraft();
        this.ticks++;
        try {
            switch (this.stage) {
                case 0:
                    if (mc.currentScreen instanceof GuiMainMenu && this.ticks >= 200) {
                        mc.gameSettings.renderDistanceChunks = 4;
                        mc.gameSettings.difficulty = EnumDifficulty.PEACEFUL;
                        Features.setForTests(Feature.LOCATOR_BAR, CoreConfig.FeatureSetting.ON);
                        mc.launchIntegratedServer(WORLD, WORLD, new WorldSettings(20261129L, GameType.SURVIVAL, true, false, WorldType.DEFAULT));
                        next();
                    }
                    break;
                case 1:
                    if (mc.player != null && mc.world != null && this.ticks >= 60) {
                        mc.player.rotationYaw = 0.0F;
                        mc.player.rotationPitch = 0.0F;
                        mc.gameSettings.hideGUI = false;
                        place(mc);
                        next();
                    }
                    break;
                case 2:
                    mc.player.rotationYaw = 0.0F;
                    mc.player.rotationPitch = 0.0F;
                    if (LocatorBarClient.waypoints().size() >= 5 || this.ticks > 300) {
                        List<LocatorBar.Waypoint> w = LocatorBarClient.waypoints();
                        check("client locator: five waypoints arrived", w.size() == 5, w.size());
                        check("client locator: kinds (2 blocks, a chunk, an angle, a block behind)", count(w, LocatorBar.Type.BLOCK) == 3
                                && count(w, LocatorBar.Type.CHUNK) == 1 && count(w, LocatorBar.Type.ANGLE) == 1, kinds(w));
                        check("client locator: the red team's color arrived", hasColor(w, 0xFF5555));
                        next();
                    }
                    break;
                case 3:
                    if (this.ticks == 10) {
                        check("client locator: the bar is drawn with four dots (one is behind)", LocatorBarClient.framesForTests() > 0 && LocatorBarClient.lastDotsForTests() == 4,
                                LocatorBarClient.framesForTests() + " frames, " + LocatorBarClient.lastDotsForTests() + " dots");
                        shot(mc, "locator_bar.png");
                        // Experience: the first change after joining only readies the timer (1.21's
                        // EXPERIENCE_DISPLAY_READY_TO_SET); the next shows the experience bar for 100 ticks.
                        server(mc, s -> s.getPlayerList().getPlayers().get(0).addExperience(3));
                    }
                    if (this.ticks == 20) {
                        server(mc, s -> s.getPlayerList().getPlayers().get(0).addExperience(3));
                    }
                    if (this.ticks == 30) {
                        this.framesAt = LocatorBarClient.framesForTests();
                    }
                    if (this.ticks == 50) {
                        check("client locator: gaining experience shows the experience bar", LocatorBarClient.framesForTests() == this.framesAt,
                                (LocatorBarClient.framesForTests() - this.framesAt) + " frames");
                        shot(mc, "locator_xp.png");
                    }
                    if (this.ticks == 150) {
                        check("client locator: the bar is back 100 ticks later", LocatorBarClient.framesForTests() > this.framesAt);
                        server(mc, s -> this.fakes.get(0).setSneaking(true));
                        next();
                    }
                    break;
                case 4:
                    if (LocatorBarClient.waypoints().size() == 4 || this.ticks > 200) {
                        check("client locator: a sneaking player leaves the bar", LocatorBarClient.waypoints().size() == 4, LocatorBarClient.waypoints().size());
                        server(mc, s -> s.getWorld(0).getGameRules().setOrCreateGameRule("locatorBar", "false"));
                        next();
                    }
                    break;
                case 5:
                    if (LocatorBarClient.waypoints().isEmpty() || this.ticks > 200) {
                        check("client locator: the locatorBar game rule false empties the bar", LocatorBarClient.waypoints().isEmpty());
                        server(mc, s -> s.getWorld(0).getGameRules().setOrCreateGameRule("locatorBar", "true"));
                        next();
                    }
                    break;
                case 6:
                    if (LocatorBarClient.waypoints().size() == 4 || this.ticks > 200) {
                        check("client locator: back with the game rule", LocatorBarClient.waypoints().size() == 4);
                        Features.setForTests(Feature.LOCATOR_BAR, CoreConfig.FeatureSetting.OFF);
                        next();
                    }
                    break;
                case 7:
                    if (this.ticks == 40) {
                        check("client locator: OFF unsubscribes and clears it", LocatorBarClient.waypoints().isEmpty() && LocatorBar.subscribers() == 0);
                        Features.setForTests(null, null);
                        LocatorBar.setSourcesForTests(null);
                        next();
                        mc.loadWorld(null);
                        mc.displayGuiScreen(new GuiMainMenu());
                    }
                    break;
                case 8:
                    if (this.ticks >= 40) {
                        BackportCore.LOGGER.info("CLIENT SELFTEST DONE pass={} fail={}", SelfTestRunner.pass, SelfTestRunner.fail);
                        mc.shutdown();
                        next();
                    }
                    break;
                default:
                    break;
            }
        } catch (Throwable t) {
            SelfTestRunner.fail("client locator stage " + this.stage + " threw", t.toString());
            BackportCore.LOGGER.error("CLIENT SELFTEST locator stage {} threw", this.stage, t);
            this.stage = 7;
            this.ticks = 39;
        }
    }

    private void next() {
        this.stage++;
        this.ticks = 0;
    }

    /** On the integrated server's thread: five fake players around the player, who faces south. */
    private void place(Minecraft mc) {
        double px = mc.player.posX;
        double py = mc.player.posY;
        double pz = mc.player.posZ;
        server(mc, s -> {
            WorldServer world = s.getWorld(0);
            double[][] at = {
                    {0, 0, 20},      // ahead, in view: a block
                    {15, 40, 40},    // ahead on the left, above the screen: a block, red team, an up arrow
                    {60, 0, 150},    // beyond 4 chunks: its chunk
                    {-200, 0, 300},  // past 332 blocks: its angle, on the right
                    {0, 0, -30}};    // behind: not on the bar
            for (int i = 0; i < at.length; i++) {
                FakePlayer f = FakePlayerFactory.get(world, new GameProfile(new UUID(0xBC57L, i + 1), "[Locator" + i + "]"));
                f.setPosition(px + at[i][0], py + at[i][1], pz + at[i][2]);
                f.ticksExisted = 20;
                this.fakes.add(f);
            }
            ScorePlayerTeam team = world.getScoreboard().getTeam("bcst_red");
            if (team == null) {
                team = world.getScoreboard().createTeam("bcst_red");
            }
            team.setColor(TextFormatting.RED);
            world.getScoreboard().addPlayerToTeam(this.fakes.get(1).getName(), "bcst_red");
            List<EntityPlayer> list = new ArrayList<EntityPlayer>(this.fakes);
            LocatorBar.setSourcesForTests(() -> list);
        });
    }

    private static void server(Minecraft mc, java.util.function.Consumer<IntegratedServer> task) {
        IntegratedServer s = mc.getIntegratedServer();
        if (s != null) {
            s.addScheduledTask(() -> task.accept(s));
        }
    }

    private static void shot(Minecraft mc, String name) {
        mc.ingameGUI.getChatGUI().printChatMessage(ScreenShotHelper.saveScreenshot(mc.gameDir, name, mc.displayWidth, mc.displayHeight,
                mc.getFramebuffer()));
    }

    private static int count(List<LocatorBar.Waypoint> w, LocatorBar.Type t) {
        int n = 0;
        for (LocatorBar.Waypoint p : w) {
            n += p.type == t ? 1 : 0;
        }
        return n;
    }

    private static boolean hasColor(List<LocatorBar.Waypoint> w, int rgb) {
        for (LocatorBar.Waypoint p : w) {
            if (p.color == rgb) {
                return true;
            }
        }
        return false;
    }

    private static String kinds(List<LocatorBar.Waypoint> w) {
        StringBuilder b = new StringBuilder();
        for (LocatorBar.Waypoint p : w) {
            b.append(p.type).append(' ');
        }
        return b.toString();
    }

    @SuppressWarnings("unused")
    private static EntityPlayerMP first(IntegratedServer s) {
        return s.getPlayerList().getPlayers().get(0);
    }
}
