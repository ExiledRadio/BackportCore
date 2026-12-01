package com.exiledradio.backportcore.selftest.fogshots;

import com.exiledradio.backportcore.BackportCore;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiMainMenu;
import net.minecraft.entity.player.EntityPlayerMP;
import net.minecraft.init.Blocks;
import net.minecraft.server.MinecraftServer;
import net.minecraft.util.ScreenShotHelper;
import net.minecraft.util.math.BlockPos;
import net.minecraft.world.EnumSkyBlock;
import net.minecraft.world.GameType;
import net.minecraft.world.WorldServer;
import net.minecraft.world.WorldSettings;
import net.minecraft.world.WorldType;
import net.minecraftforge.client.event.EntityViewRenderEvent;
import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.fml.common.eventhandler.EventPriority;
import net.minecraftforge.fml.common.eventhandler.SubscribeEvent;
import net.minecraftforge.fml.common.gameevent.TickEvent;
import net.minecraftforge.fml.relauncher.Side;
import net.minecraftforge.fml.relauncher.SideOnly;

import org.apache.commons.io.FileUtils;
import org.lwjgl.opengl.GL11;

import java.io.File;
import java.util.ArrayList;
import java.util.List;
import java.util.function.Supplier;

/** {@link FogShotsMod}'s steps, one every 20 ticks once the main menu is up. */
@SideOnly(Side.CLIENT)
final class ClientFogShots {

    static final String WORLD = "backportcore_fogshots";
    private static final File LIST = new File("config/backportcore/fogshots.txt");

    static boolean active() {
        return LIST.isFile();
    }

    static void register() {
        MinecraftForge.EVENT_BUS.register(new ClientFogShots());
    }

    private final List<String> names = new ArrayList<String>();
    private final List<Supplier<Boolean>> steps = new ArrayList<Supplier<Boolean>>();
    private String label = "none";
    private int step = -1;
    private int ticks;
    private int waited;
    private String shot;
    private volatile BlockPos base;
    private volatile boolean staged;

    /** The terrain fog as the last frame left it (fogMode 0, after every other handler). */
    private float fogStart;
    private float fogEnd;
    private int fogMode;
    private float red;
    private float green;
    private float blue;

    private ClientFogShots() {
        try {
            List<String> lines = FileUtils.readLines(LIST, "UTF-8");
            if (!lines.isEmpty() && !lines.get(0).trim().isEmpty()) {
                this.label = lines.get(0).trim();
            }
        } catch (java.io.IOException e) {
            BackportCore.LOGGER.error("FOG SHOTS cannot read " + LIST, e);
        }
        Minecraft mc = Minecraft.getMinecraft();
        add(null, () -> {
            try {
                FileUtils.deleteDirectory(new File(mc.gameDir, "saves/" + WORLD));
            } catch (java.io.IOException e) {
                BackportCore.LOGGER.error("FOG SHOTS delete world", e);
            }
            WorldType type = WorldType.DEFAULT;
            for (WorldType t : WorldType.WORLD_TYPES) {
                if (t != null && t.getClass().getSimpleName().equals("WorldTypeCavesAndCliffs")) {
                    type = t;
                }
            }
            BackportCore.LOGGER.info("FOG SHOTS {}: world type {}", this.label, type.getName());
            mc.gameSettings.tutorialStep = net.minecraft.client.tutorial.TutorialSteps.NONE;
            mc.displayGuiScreen(null);
            WorldSettings settings = new WorldSettings(20261130L, GameType.CREATIVE, false, false, type);
            settings.enableCommands();
            mc.launchIntegratedServer(WORLD, WORLD, settings);
            return true;
        });
        add(null, () -> mc.world != null && mc.player != null && mc.currentScreen == null && ++this.waited > 10);
        add(null, () -> {
            mc.getIntegratedServer().addScheduledTask(this::stage);
            return true;
        });
        add(null, () -> this.staged);
        // Rain ramps up over 100 ticks on the client; the rain fog eases in after it.
        for (int i = 0; i < 8; i++) {
            add(null, () -> true);
        }
        // Under the roof's edge, looking out: roof right above the eyes, open sky beside them.
        scene("edge", 0.5D, 1, 0.5D);
        // Two blocks in under the roof, looking out.
        scene("inside", 0.5D, 1, -2.5D);
        // Out in the rain.
        scene("open", 0.5D, 1, 3.5D);
        // Under water in the pool.
        scene("water", 10.5D, 1, 0.5D);
        add(null, () -> {
            mc.displayGuiScreen(null);
            mc.loadWorld(null);
            mc.displayGuiScreen(new GuiMainMenu());
            return true;
        });
    }

    /** Places the player (feet {@code dy} above the floor), waits, then a shot. */
    private void scene(String name, double dx, int dy, double dz) {
        add(null, () -> {
            this.place(this.base.getX() + dx, this.base.getY() + dy, this.base.getZ() + dz);
            return true;
        });
        add(null, () -> true);
        add(null, () -> true);
        add(name, () -> true);
    }

    private void place(double x, double y, double z) {
        Minecraft mc = Minecraft.getMinecraft();
        EntityPlayerMP sp = mc.getIntegratedServer().getPlayerList().getPlayerByUUID(mc.player.getUniqueID());
        mc.getIntegratedServer().addScheduledTask(() -> {
            sp.capabilities.isFlying = true;
            sp.sendPlayerAbilities();
            sp.connection.setPlayerLocation(x, y, z, 0.0F, 5.0F);
        });
    }

    /** On the server: noon, rain, a stone floor with a roof over its north half, and a pool to the east. */
    private void stage() {
        MinecraftServer server = Minecraft.getMinecraft().getIntegratedServer();
        WorldServer world = server.getWorld(0);
        world.setWorldTime(6000L);
        world.getGameRules().setOrCreateGameRule("doDaylightCycle", "false");
        world.getGameRules().setOrCreateGameRule("doMobSpawning", "false");
        world.getGameRules().setOrCreateGameRule("doWeatherCycle", "false");
        world.getWorldInfo().setRaining(true);
        world.getWorldInfo().setRainTime(1000000);
        world.getWorldInfo().setThundering(false);
        EntityPlayerMP p = server.getPlayerList().getPlayers().get(0);
        BlockPos top = world.getHeight(new BlockPos(p));
        BlockPos b = new BlockPos(top.getX(), Math.max(top.getY(), world.getSeaLevel()) + 1, top.getZ());
        for (int x = -5; x <= 14; x++) {
            for (int z = -6; z <= 8; z++) {
                world.setBlockState(b.add(x, 0, z), Blocks.STONE.getDefaultState(), 2);
                for (int y = 1; y <= 6; y++) {
                    world.setBlockState(b.add(x, y, z), Blocks.AIR.getDefaultState(), 2);
                }
            }
        }
        // The roof: 3 blocks over the floor's top, covering z <= 0 (the edge scene stands at z 0.5 under its last row).
        for (int x = -5; x <= 5; x++) {
            for (int z = -6; z <= 0; z++) {
                world.setBlockState(b.add(x, 4, z), Blocks.STONE.getDefaultState(), 2);
            }
        }
        // The pool: water 3 deep in a stone box at x 10.
        for (int x = 8; x <= 12; x++) {
            for (int z = -2; z <= 2; z++) {
                for (int y = 1; y <= 4; y++) {
                    boolean wall = x == 8 || x == 12 || z == -2 || z == 2;
                    world.setBlockState(b.add(x, y, z), wall ? Blocks.STONE.getDefaultState()
                            : y <= 3 ? Blocks.WATER.getDefaultState() : Blocks.AIR.getDefaultState(), 2);
                }
            }
        }
        this.base = b;
        this.staged = true;
    }

    private void add(String name, Supplier<Boolean> step) {
        this.names.add(name);
        this.steps.add(step);
    }

    @SubscribeEvent(priority = EventPriority.LOWEST, receiveCanceled = true)
    public void onFog(EntityViewRenderEvent.RenderFogEvent event) {
        if (event.getFogMode() == 0) {
            this.fogStart = GL11.glGetFloat(GL11.GL_FOG_START);
            this.fogEnd = GL11.glGetFloat(GL11.GL_FOG_END);
            this.fogMode = GL11.glGetInteger(GL11.GL_FOG_MODE);
        }
    }

    @SubscribeEvent(priority = EventPriority.LOWEST, receiveCanceled = true)
    public void onColors(EntityViewRenderEvent.FogColors event) {
        this.red = event.getRed();
        this.green = event.getGreen();
        this.blue = event.getBlue();
    }

    @SubscribeEvent
    public void onTick(TickEvent.ClientTickEvent event) {
        if (event.phase != TickEvent.Phase.END) {
            return;
        }
        Minecraft mc = Minecraft.getMinecraft();
        if (this.step < 0) {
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
            BackportCore.LOGGER.info("FOG SHOTS DONE {}", this.label);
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
            BackportCore.LOGGER.error("FOG SHOTS step " + this.step, e);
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
        if (++this.ticks < 10) {
            return;
        }
        Minecraft mc = Minecraft.getMinecraft();
        String file = "fog-" + this.label + "-" + this.shot + ".png";
        ScreenShotHelper.saveScreenshot(mc.gameDir, file, mc.displayWidth, mc.displayHeight, mc.getFramebuffer());
        BlockPos eye = new BlockPos(mc.player.posX, mc.player.posY + mc.player.getEyeHeight(), mc.player.posZ);
        String mode = this.fogMode == GL11.GL_LINEAR ? "linear" : this.fogMode == GL11.GL_EXP2 ? "exp2" : this.fogMode == GL11.GL_EXP ? "exp" : String.valueOf(this.fogMode);
        BackportCore.LOGGER.info(String.format("FOG SHOT %s: fog %s %.1f..%.1f color %.3f %.3f %.3f, rain %.2f, sky light at eyes %d, render distance %d, eyes in water %s",
                file, mode, this.fogStart, this.fogEnd, this.red, this.green, this.blue, mc.world.getRainStrength(1.0F),
                mc.world.getLightFor(EnumSkyBlock.SKY, eye), mc.gameSettings.renderDistanceChunks,
                mc.player.isInsideOfMaterial(net.minecraft.block.material.Material.WATER)));
        this.shot = null;
        this.ticks = 0;
    }
}
