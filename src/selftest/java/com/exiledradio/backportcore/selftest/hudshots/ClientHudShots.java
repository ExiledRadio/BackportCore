package com.exiledradio.backportcore.selftest.hudshots;

import com.exiledradio.backportcore.BackportCore;
import com.exiledradio.backportcore.CoreConfig;
import com.exiledradio.backportcore.freeze.FreezeTicks;
import com.exiledradio.backportcore.hud.HudCompat;
import com.exiledradio.backportcore.presentation.Feature;
import com.exiledradio.backportcore.presentation.Features;
import com.exiledradio.backportcore.presentation.versions.look121.client.AirBubbles;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiMainMenu;
import net.minecraft.entity.player.EntityPlayerMP;
import net.minecraft.init.Blocks;
import net.minecraft.server.MinecraftServer;
import net.minecraft.util.ScreenShotHelper;
import net.minecraft.util.math.BlockPos;
import net.minecraft.world.GameType;
import net.minecraft.world.WorldServer;
import net.minecraft.world.WorldSettings;
import net.minecraft.world.WorldType;
import net.minecraftforge.client.event.RenderGameOverlayEvent;
import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.fml.common.eventhandler.EventPriority;
import net.minecraftforge.fml.common.eventhandler.SubscribeEvent;
import net.minecraftforge.fml.common.gameevent.TickEvent;
import net.minecraftforge.fml.relauncher.Side;
import net.minecraftforge.fml.relauncher.SideOnly;

import org.apache.commons.io.FileUtils;

import java.io.File;
import java.util.ArrayList;
import java.util.List;
import java.util.function.Supplier;

/** {@link HudShotsMod}'s steps, one every 20 ticks once the main menu is up. */
@SideOnly(Side.CLIENT)
final class ClientHudShots {

    static final String WORLD = "backportcore_hudshots";
    private static final File LIST = new File("config/backportcore/hudshots.txt");

    static boolean active() {
        return LIST.isFile();
    }

    static void register() {
        MinecraftForge.EVENT_BUS.register(new ClientHudShots());
    }

    private final List<String> names = new ArrayList<String>();
    private final List<Supplier<Boolean>> steps = new ArrayList<Supplier<Boolean>>();
    private String label = "none";
    private int step = -1;
    private int ticks;
    private int waited;
    private String shot;

    /** What the server holds the player at each tick: air (or -1), frozen. */
    private volatile int holdAir = -1;
    private volatile boolean holdFrozen;
    private BlockPos pool;
    private BlockPos land;

    /** Post(AIR) events seen this scene, and the scene's frames (both counted on the render thread). */
    private int airPosts;
    private int sceneFrames;
    private int bubblesAtStart;

    private ClientHudShots() {
        try {
            List<String> lines = FileUtils.readLines(LIST, "UTF-8");
            if (!lines.isEmpty() && !lines.get(0).trim().isEmpty()) {
                this.label = lines.get(0).trim();
            }
        } catch (java.io.IOException e) {
            BackportCore.LOGGER.error("HUD SHOTS cannot read " + LIST, e);
        }
        Minecraft mc = Minecraft.getMinecraft();
        add(null, () -> {
            BackportCore.LOGGER.info("HUD SHOTS {}: air owner {}, experience owner {}, health owner {}", this.label,
                    HudCompat.owner(HudCompat.Bar.AIR), HudCompat.owner(HudCompat.Bar.EXPERIENCE), HudCompat.owner(HudCompat.Bar.HEALTH));
            try {
                FileUtils.deleteDirectory(new File(mc.gameDir, "saves/" + WORLD));
            } catch (java.io.IOException e) {
                BackportCore.LOGGER.error("HUD SHOTS delete world", e);
            }
            mc.gameSettings.tutorialStep = net.minecraft.client.tutorial.TutorialSteps.NONE;
            mc.displayGuiScreen(null);
            WorldSettings settings = new WorldSettings(20261130L, GameType.SURVIVAL, false, false, WorldType.FLAT);
            settings.enableCommands();
            mc.launchIntegratedServer(WORLD, WORLD, settings);
            return true;
        });
        add(null, () -> mc.world != null && mc.player != null && mc.currentScreen == null && ++this.waited > 10);
        add(null, () -> {
            BlockPos at = new BlockPos(mc.player);
            this.pool = at.add(6, 0, 0);
            this.land = at.add(-6, 0, 0);
            mc.getIntegratedServer().addScheduledTask(this::stage);
            return true;
        });
        add(null, () -> ++this.waited > 30);
        // Under water, air half gone: one row of bubbles.
        scene("under", () -> {
            this.holdAir = 150;
            this.place(this.pool.getX() + 0.5D, 1.0D, this.pool.getZ() + 0.5D);
        });
        // Just surfaced, air refilling: one row (1.13 refill), with the 1.21.2 look's bubbles.
        scene("surfaced-121", () -> {
            Features.request(Feature.AIR_BUBBLE_POP, true);
            this.holdAir = 150;
            this.place(this.land.getX() + 0.5D, this.land.getY(), this.land.getZ() + 0.5D);
        });
        // The same with 1.12.2's bubbles: Update Aquatic's refill row alone.
        scene("surfaced-112", () -> {
            Features.request(Feature.AIR_BUBBLE_POP, false);
            this.holdAir = 150;
        });
        // Air After Surfacing off: no bubbles on land.
        scene("surfaced-off", () -> {
            Features.request(Feature.AIR_BUBBLE_POP, true);
            CoreConfig.lookAndFeel.airAfterSurfacing = false;
            this.holdAir = 150;
        });
        // Frozen: the hearts take the frozen sprites (or a heart mod keeps its own).
        scene("frozen", () -> {
            CoreConfig.lookAndFeel.airAfterSurfacing = true;
            this.holdAir = -1;
            this.holdFrozen = true;
        });
        add(null, () -> {
            this.holdFrozen = false;
            mc.displayGuiScreen(null);
            mc.loadWorld(null);
            mc.displayGuiScreen(new GuiMainMenu());
            return true;
        });
    }

    /** A setup step, a wait, then a shot (the counts are logged with it). */
    private void scene(String name, Runnable setup) {
        add(null, () -> {
            setup.run();
            return true;
        });
        add(null, () -> true);
        add(name, () -> true);
    }

    private void place(double x, double y, double z) {
        Minecraft mc = Minecraft.getMinecraft();
        EntityPlayerMP sp = mc.getIntegratedServer().getPlayerList().getPlayerByUUID(mc.player.getUniqueID());
        mc.getIntegratedServer().addScheduledTask(() -> sp.connection.setPlayerLocation(x, y, z, 90.0F, 10.0F));
    }

    /** On the server: noon, still, no freeze damage, and a pool three deep. */
    private void stage() {
        MinecraftServer server = Minecraft.getMinecraft().getIntegratedServer();
        WorldServer world = server.getWorld(0);
        world.setWorldTime(6000L);
        world.getGameRules().setOrCreateGameRule("doDaylightCycle", "false");
        world.getGameRules().setOrCreateGameRule("doMobSpawning", "false");
        world.getGameRules().setOrCreateGameRule(FreezeTicks.GAME_RULE, "false");
        world.getGameRules().setOrCreateGameRule("naturalRegeneration", "false");
        for (int dx = -2; dx <= 2; dx++) {
            for (int dz = -2; dz <= 2; dz++) {
                for (int y = 1; y <= 3; y++) {
                    world.setBlockState(new BlockPos(this.pool.getX() + dx, y, this.pool.getZ() + dz), Blocks.WATER.getDefaultState(), 2);
                }
            }
        }
    }

    private void add(String name, Supplier<Boolean> step) {
        this.names.add(name);
        this.steps.add(step);
    }

    @SubscribeEvent
    public void onServerTick(TickEvent.ServerTickEvent event) {
        MinecraftServer server = Minecraft.getMinecraft().getIntegratedServer();
        if (event.phase != TickEvent.Phase.START || server == null || server.getPlayerList().getPlayers().isEmpty()) {
            return;
        }
        EntityPlayerMP p = server.getPlayerList().getPlayers().get(0);
        p.setHealth(p.getMaxHealth());
        if (this.holdAir >= 0) {
            p.setAir(this.holdAir);
        }
        if (this.holdFrozen) {
            // As if in powder snow: the counter stays full instead of thawing before it is sent.
            FreezeTicks.setTicks(p, FreezeTicks.REQUIRED);
            FreezeTicks.markInFreezingBlock(p);
        } else if (FreezeTicks.ticks(p) > 0) {
            FreezeTicks.clear(p);
        }
    }

    @SubscribeEvent(priority = EventPriority.LOWEST, receiveCanceled = true)
    public void onAirPost(RenderGameOverlayEvent.Post event) {
        if (event.getType() == RenderGameOverlayEvent.ElementType.AIR) {
            this.airPosts++;
        }
    }

    @SubscribeEvent
    public void onTick(TickEvent.ClientTickEvent event) {
        if (event.phase != TickEvent.Phase.END) {
            return;
        }
        Minecraft mc = Minecraft.getMinecraft();
        if (mc.player != null && this.holdAir >= 0) {
            // The client's own copy, so the bar shows the held value between the server's updates.
            mc.player.setAir(this.holdAir);
        }
        if (this.step < 0) {
            // A fresh instance's first title screen is the accessibility onboarding: leaving it ends it.
            if (mc.currentScreen instanceof com.exiledradio.backportcore.presentation.client.AccessibilityOnboarding.Screen) {
                mc.displayGuiScreen(new GuiMainMenu());
                return;
            }
            if (mc.currentScreen instanceof GuiMainMenu && ++this.ticks > 60) {
                this.step = 0;
                this.ticks = 0;
                this.run();
            }
            return;
        }
        if (this.shot != null || ++this.ticks < 20) {
            return;
        }
        this.ticks = 0;
        this.step++;
        if (this.step >= this.steps.size()) {
            BackportCore.LOGGER.info("HUD SHOTS DONE {}", this.label);
            mc.shutdown();
            return;
        }
        this.run();
    }

    private void run() {
        boolean done;
        try {
            done = this.steps.get(this.step).get();
        } catch (RuntimeException e) {
            BackportCore.LOGGER.error("HUD SHOTS step " + this.step, e);
            done = true;
        }
        if (!done) {
            this.step--;
            return;
        }
        this.shot = this.names.get(this.step);
    }

    @SubscribeEvent
    public void onRender(TickEvent.RenderTickEvent event) {
        if (event.phase != TickEvent.Phase.END || this.shot == null) {
            return;
        }
        if (this.ticks == 0) {
            this.airPosts = 0;
            this.sceneFrames = 0;
            this.bubblesAtStart = AirBubbles.framesForTests();
        }
        this.sceneFrames++;
        if (++this.ticks < 10) {
            return;
        }
        Minecraft mc = Minecraft.getMinecraft();
        String file = "hud-" + this.label + "-" + this.shot + ".png";
        ScreenShotHelper.saveScreenshot(mc.gameDir, file, mc.displayWidth, mc.displayHeight, mc.getFramebuffer());
        BackportCore.LOGGER.info("HUD SHOT {}: {} frames, Core bubbles drew {}, Post(AIR) fired {}, under water {}, air {}",
                file, this.sceneFrames, AirBubbles.framesForTests() - this.bubblesAtStart, this.airPosts,
                mc.player != null && mc.player.isInsideOfMaterial(net.minecraft.block.material.Material.WATER),
                mc.player == null ? -1 : mc.player.getAir());
        this.shot = null;
        this.ticks = 0;
    }
}
