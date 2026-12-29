package com.exiledradio.backportcore.selftest.client;

import org.apache.commons.io.FileUtils;

import java.io.File;
import java.util.ArrayList;
import java.util.List;

import com.exiledradio.backportcore.BackportCore;
import com.exiledradio.backportcore.selftest.block.ShapeTests;
import com.exiledradio.backportcore.shape.client.ShapeOutlines;
import com.exiledradio.backportcore.supply.tile.SuppliedBell;
import com.exiledradio.backportcore.supply.tile.SuppliedLectern;

import net.minecraft.block.Block;
import net.minecraft.block.BlockHorizontal;
import net.minecraft.block.state.IBlockState;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiMainMenu;
import net.minecraft.entity.player.EntityPlayerMP;
import net.minecraft.init.Blocks;
import net.minecraft.server.MinecraftServer;
import net.minecraft.util.EnumFacing;
import net.minecraft.util.ScreenShotHelper;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.RayTraceResult;
import net.minecraft.world.GameType;
import net.minecraft.world.WorldServer;
import net.minecraft.world.WorldSettings;
import net.minecraft.world.WorldType;
import net.minecraftforge.client.event.RenderGameOverlayEvent;
import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.fml.common.eventhandler.SubscribeEvent;
import net.minecraftforge.fml.common.gameevent.TickEvent;
import net.minecraftforge.fml.common.registry.ForgeRegistries;
import net.minecraftforge.fml.relauncher.Side;
import net.minecraftforge.fml.relauncher.SideOnly;

/**
 * Dev only, environment variable {@code BACKPORTCORE_SHAPESHOTS=1} with {@code runClient -Pselftest=all}: Core 1.6.0's
 * multi-box outlines ({@code shape.client.ShapeOutlines}) in a flat creative world, the crosshair on each block: the
 * self-test's stair-shaped block, Core's lectern and a wall bell. The HUD is hidden (the outline needs the GUI on).
 * Saves {@code screenshots/shapes-<scene>.png}, logs whether each target was picked and outlined, and quits.
 */
@SideOnly(Side.CLIENT)
public final class ClientShapeShots {

    private static final String WORLD = "bc-shape-shots";
    private static final int Y = 4;

    public static boolean active() {
        return System.getenv("BACKPORTCORE_SHAPESHOTS") != null;
    }

    public static void register() {
        MinecraftForge.EVENT_BUS.register(new ClientShapeShots());
    }

    private static final class Scene {
        final String name;
        final BlockPos target;
        final double eyeX;
        final double eyeY;
        final double eyeZ;
        final double lookX;
        final double lookY;
        final double lookZ;

        Scene(String name, BlockPos target, double eyeX, double eyeY, double eyeZ, double lookX, double lookY, double lookZ) {
            this.name = name;
            this.target = target;
            this.eyeX = eyeX;
            this.eyeY = eyeY;
            this.eyeZ = eyeZ;
            this.lookX = lookX;
            this.lookY = lookY;
            this.lookZ = lookZ;
        }
    }

    private final List<Scene> scenes = new ArrayList<Scene>();
    private int stage = -1;
    private int ticks;
    private int scene;
    private String shot;
    private int frames;
    private int drawnBefore;

    private ClientShapeShots() {
        this.scenes.add(new Scene("stair", new BlockPos(0, Y, 0), 1.6, Y + 1.6, 1.8, 0.5, Y + 0.5, 0.8));
        this.scenes.add(new Scene("lectern", new BlockPos(6, Y, 0), 7.6, Y + 1.8, 1.8, 6.5, Y + 0.95, 0.6));
        this.scenes.add(new Scene("bell", new BlockPos(12, Y + 1, 0), 13.3, Y + 1.8, 1.6, 12.5, Y + 1.45, 0.5));
    }

    private static Block find(Class<?> type) {
        for (Block b : ForgeRegistries.BLOCKS.getValuesCollection()) {
            if (type.isInstance(b)) {
                return b;
            }
        }
        return null;
    }

    @SubscribeEvent
    public void hud(RenderGameOverlayEvent.Pre event) {
        if (this.stage >= 1 && event.getType() == RenderGameOverlayEvent.ElementType.ALL) {
            event.setCanceled(true);
        }
    }

    @SubscribeEvent
    public void onTick(TickEvent.ClientTickEvent event) {
        if (event.phase != TickEvent.Phase.END || this.shot != null) {
            return;
        }
        Minecraft mc = Minecraft.getMinecraft();
        this.ticks++;
        try {
            step(mc);
        } catch (Exception e) {
            BackportCore.LOGGER.error("SHAPE SHOTS stage " + this.stage, e);
            mc.shutdown();
        }
    }

    private void step(Minecraft mc) throws Exception {
        switch (this.stage) {
            case -1:
                if (mc.currentScreen != null && mc.currentScreen.getClass().getName().equals(
                        "com.exiledradio.backportcore.presentation.client.AccessibilityOnboarding$Screen")) {
                    com.exiledradio.backportcore.presentation.option.OptionStore.put(
                            com.exiledradio.backportcore.presentation.client.AccessibilityOnboarding.STORE_KEY, "false");
                    mc.displayGuiScreen(new GuiMainMenu());
                    break;
                }
                if (mc.currentScreen instanceof GuiMainMenu && this.ticks == 20 && mc.displayWidth < 1600) {
                    // A larger window, so the 2-pixel outline reads in the shot.
                    org.lwjgl.opengl.Display.setDisplayMode(new org.lwjgl.opengl.DisplayMode(1600, 900));
                    java.lang.reflect.Method resize = net.minecraftforge.fml.relauncher.ReflectionHelper.findMethod(Minecraft.class,
                            "resize", "func_71370_a", int.class, int.class);
                    resize.invoke(mc, 1600, 900);
                }
                if (mc.currentScreen instanceof GuiMainMenu && this.ticks > 60) {
                    FileUtils.deleteDirectory(new File(mc.gameDir, "saves/" + WORLD));
                    mc.gameSettings.tutorialStep = net.minecraft.client.tutorial.TutorialSteps.NONE;
                    WorldSettings settings = new WorldSettings(20261202L, GameType.CREATIVE, false, false, WorldType.FLAT);
                    mc.launchIntegratedServer(WORLD, WORLD, settings);
                    this.stage = 0;
                    this.ticks = 0;
                }
                break;
            case 0:
                if (mc.world != null && mc.player != null && mc.currentScreen == null && this.ticks > 40) {
                    MinecraftServer server = mc.getIntegratedServer();
                    server.addScheduledTask(() -> {
                        WorldServer w = server.getWorld(0);
                        w.getGameRules().setOrCreateGameRule("doDaylightCycle", "false");
                        w.getGameRules().setOrCreateGameRule("doMobSpawning", "false");
                        w.setWorldTime(6000L);
                        w.setBlockState(new BlockPos(0, Y, 0), ShapeTests.shaped.getDefaultState(), 3);
                        Block lectern = find(SuppliedLectern.class);
                        if (lectern != null) {
                            w.setBlockState(new BlockPos(6, Y, 0), lectern.getDefaultState().withProperty(BlockHorizontal.FACING, EnumFacing.SOUTH), 3);
                        }
                        Block bell = find(SuppliedBell.class);
                        if (bell != null) {
                            w.setBlockState(new BlockPos(12, Y + 1, -1), Blocks.STONEBRICK.getDefaultState(), 3);
                            w.setBlockState(new BlockPos(12, Y, -1), Blocks.STONEBRICK.getDefaultState(), 3);
                            IBlockState s = bell.getDefaultState().withProperty(BlockHorizontal.FACING, EnumFacing.NORTH)
                                    .withProperty(SuppliedBell.ATTACHMENT, SuppliedBell.Attachment.SINGLE_WALL);
                            w.setBlockState(new BlockPos(12, Y + 1, 0), s, 3);
                        }
                    });
                    mc.gameSettings.hideGUI = false;
                    mc.gameSettings.fovSetting = 70.0F;
                    this.stage = 1;
                    this.scene = 0;
                    this.ticks = 0;
                }
                break;
            case 1:
                move(mc, this.scenes.get(this.scene));
                this.stage = 2;
                this.ticks = 0;
                break;
            case 2:
                if (this.ticks > 60) {
                    Scene s = this.scenes.get(this.scene);
                    RayTraceResult over = mc.objectMouseOver;
                    boolean picked = over != null && over.typeOfHit == RayTraceResult.Type.BLOCK && s.target.equals(over.getBlockPos());
                    BackportCore.LOGGER.info("SHAPE SHOT {}: target {} picked={} hit={} subHit={}", s.name, s.target, picked,
                            over == null ? null : over.hitVec, over == null ? -1 : over.subHit);
                    this.drawnBefore = ShapeOutlines.drawn();
                    this.shot = "shapes-" + s.name;
                    this.frames = 0;
                    this.scene++;
                    this.stage = this.scene >= this.scenes.size() ? 3 : 1;
                    this.ticks = 0;
                }
                break;
            case 3:
                BackportCore.LOGGER.info("SHAPE SHOTS DONE");
                mc.shutdown();
                this.stage = 4;
                break;
            default:
                break;
        }
    }

    private void move(Minecraft mc, Scene s) {
        double dx = s.lookX - s.eyeX;
        double dy = s.lookY - s.eyeY;
        double dz = s.lookZ - s.eyeZ;
        float yaw = (float) Math.toDegrees(Math.atan2(-dx, dz));
        float pitch = (float) -Math.toDegrees(Math.atan2(dy, Math.sqrt(dx * dx + dz * dz)));
        MinecraftServer server = mc.getIntegratedServer();
        server.addScheduledTask(() -> {
            EntityPlayerMP p = server.getPlayerList().getPlayers().get(0);
            p.capabilities.isFlying = true;
            p.sendPlayerAbilities();
            p.connection.setPlayerLocation(s.eyeX, s.eyeY - p.getEyeHeight(), s.eyeZ, yaw, pitch);
        });
    }

    @SubscribeEvent
    public void onRender(TickEvent.RenderTickEvent event) {
        if (event.phase != TickEvent.Phase.END || this.shot == null) {
            return;
        }
        if (++this.frames < 10) {
            return;
        }
        Minecraft mc = Minecraft.getMinecraft();
        ScreenShotHelper.saveScreenshot(mc.gameDir, this.shot + ".png", mc.displayWidth, mc.displayHeight, mc.getFramebuffer());
        BackportCore.LOGGER.info("SHAPE SHOT {} saved, shaped outlines drawn meanwhile: {}", this.shot, ShapeOutlines.drawn() - this.drawnBefore);
        this.shot = null;
    }
}
