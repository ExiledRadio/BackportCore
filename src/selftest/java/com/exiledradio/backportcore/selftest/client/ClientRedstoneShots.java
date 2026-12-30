package com.exiledradio.backportcore.selftest.client;

import java.io.File;
import java.util.List;

import com.exiledradio.backportcore.BackportCore;
import com.exiledradio.backportcore.CoreConfig;
import com.exiledradio.backportcore.client.ModernTextures;

import net.minecraft.block.Block;
import net.minecraft.block.state.IBlockState;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiMainMenu;
import net.minecraft.client.resources.IResourcePack;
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
import net.minecraftforge.fml.common.eventhandler.SubscribeEvent;
import net.minecraftforge.fml.common.gameevent.TickEvent;
import net.minecraftforge.fml.relauncher.ReflectionHelper;
import net.minecraftforge.fml.relauncher.Side;
import net.minecraftforge.fml.relauncher.SideOnly;
import org.apache.commons.io.FileUtils;

/**
 * Dev only, environment variable {@code BACKPORTCORE_REDSTONESHOTS=1} with {@code runClient -Pselftest=all}: repeaters
 * of every delay off, on and locked, comparators of both modes off and on, and redstone torches, with 1.21's
 * textures ({@code redstone-modern}) and 1.12.2's ({@code redstone-classic}). Then quits.
 */
@SideOnly(Side.CLIENT)
public final class ClientRedstoneShots {

    private static final String WORLD = "bc-redstone-shots";
    private static final int Y = 4;
    private static final String[] SHOTS = {"redstone-modern", "redstone-classic"};

    public static boolean active() {
        return System.getenv("BACKPORTCORE_REDSTONESHOTS") != null;
    }

    public static void register() {
        MinecraftForge.EVENT_BUS.register(new ClientRedstoneShots());
    }

    private int stage = -1;
    private int ticks;
    private int index;
    private String shot;
    private int frames;

    @SubscribeEvent
    public void hud(RenderGameOverlayEvent.Pre event) {
        if (this.stage >= 1) {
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
            BackportCore.LOGGER.error("REDSTONE SHOTS stage " + this.stage, e);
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
                    org.lwjgl.opengl.Display.setDisplayMode(new org.lwjgl.opengl.DisplayMode(1600, 900));
                    java.lang.reflect.Method resize = ReflectionHelper.findMethod(Minecraft.class, "resize", "func_71370_a", int.class, int.class);
                    resize.invoke(mc, 1600, 900);
                }
                if (mc.currentScreen instanceof GuiMainMenu && this.ticks > 60) {
                    aboveDevForge(mc);
                    FileUtils.deleteDirectory(new File(mc.gameDir, "saves/" + WORLD));
                    mc.gameSettings.tutorialStep = net.minecraft.client.tutorial.TutorialSteps.NONE;
                    mc.launchIntegratedServer(WORLD, WORLD, new WorldSettings(20261204L, GameType.CREATIVE, false, false, WorldType.FLAT));
                    this.stage = 0;
                    this.ticks = 0;
                }
                break;
            case 0:
                if (mc.world != null && mc.player != null && mc.currentScreen == null && this.ticks > 40) {
                    build(mc);
                    mc.gameSettings.fovSetting = 60.0F;
                    mc.gameSettings.hideGUI = true;
                    this.stage = 1;
                    this.ticks = 0;
                    this.index = 0;
                }
                break;
            case 1:
                if (this.index == 1) {
                    CoreConfig.textures.modernTextures = false;
                    ModernTextures.sync();
                }
                mc.refreshResources();
                BackportCore.LOGGER.info("REDSTONE SHOT {}", SHOTS[this.index]);
                look(mc);
                this.stage = 2;
                this.ticks = 0;
                break;
            case 2:
                if (this.ticks > 60) {
                    this.shot = SHOTS[this.index];
                    this.frames = 0;
                    this.index++;
                    this.stage = this.index >= SHOTS.length ? 3 : 1;
                    this.ticks = 0;
                }
                break;
            case 3:
                CoreConfig.textures.modernTextures = true;
                BackportCore.LOGGER.info("REDSTONE SHOTS DONE");
                mc.shutdown();
                this.stage = 4;
                break;
            default:
                break;
        }
    }

    private void build(Minecraft mc) {
        MinecraftServer server = mc.getIntegratedServer();
        server.addScheduledTask(() -> {
            WorldServer w = server.getWorld(0);
            w.getGameRules().setOrCreateGameRule("doDaylightCycle", "false");
            w.getGameRules().setOrCreateGameRule("doMobSpawning", "false");
            w.setWorldTime(6000L);
            for (int x = -4; x <= 14; x++) {
                for (int z = -4; z <= 10; z++) {
                    w.setBlockState(new BlockPos(x, Y - 1, z), Blocks.STONE_SLAB.getDefaultState()
                            .withProperty(net.minecraft.block.BlockSlab.HALF, net.minecraft.block.BlockSlab.EnumBlockHalf.TOP), 2);
                }
            }
            // Output to the north, input from the south: a block of redstone there when lit.
            net.minecraft.util.EnumFacing south = net.minecraft.util.EnumFacing.SOUTH;
            for (int d = 1; d <= 4; d++) {
                IBlockState off = Blocks.UNPOWERED_REPEATER.getDefaultState().withProperty(net.minecraft.block.BlockHorizontal.FACING, south)
                        .withProperty(net.minecraft.block.BlockRedstoneRepeater.DELAY, d);
                IBlockState on = Blocks.POWERED_REPEATER.getDefaultState().withProperty(net.minecraft.block.BlockHorizontal.FACING, south)
                        .withProperty(net.minecraft.block.BlockRedstoneRepeater.DELAY, d);
                int x = (d - 1) * 3;
                w.setBlockState(new BlockPos(x, Y, 0), off, 2);
                lit(w, new BlockPos(x, Y, 3), on);
                // Locked by the powered repeater beside it.
                lit(w, new BlockPos(x, Y, 6), on);
                w.setBlockState(new BlockPos(x + 1, Y, 6), on.withProperty(net.minecraft.block.BlockHorizontal.FACING,
                        net.minecraft.util.EnumFacing.EAST), 2);
            }
            int x = -3;
            for (net.minecraft.block.BlockRedstoneComparator.Mode m : net.minecraft.block.BlockRedstoneComparator.Mode.values()) {
                IBlockState c = Blocks.UNPOWERED_COMPARATOR.getDefaultState().withProperty(net.minecraft.block.BlockHorizontal.FACING, south)
                        .withProperty(net.minecraft.block.BlockRedstoneComparator.MODE, m);
                w.setBlockState(new BlockPos(x, Y, x == -3 ? 0 : 2), c, 2);
                lit(w, new BlockPos(x, Y, x == -3 ? 4 : 6), c.withProperty(net.minecraft.block.BlockRedstoneComparator.POWERED, true));
                x++;
            }
            w.setBlockState(new BlockPos(12, Y, 2), Blocks.REDSTONE_TORCH.getDefaultState(), 2);
            w.setBlockState(new BlockPos(12, Y, 4), Blocks.UNLIT_REDSTONE_TORCH.getDefaultState(), 2);
        });
    }

    private static void lit(WorldServer w, BlockPos pos, IBlockState state) {
        w.setBlockState(pos.south(), Blocks.REDSTONE_BLOCK.getDefaultState(), 2);
        w.setBlockState(pos, state, 2);
    }

    private void look(Minecraft mc) {
        double eyeX = 4.5, eyeY = Y + 3.6, eyeZ = -0.5;
        double dx = 4.5 - eyeX, dy = Y - eyeY, dz = 3.2 - eyeZ;
        float yaw = (float) Math.toDegrees(Math.atan2(-dx, dz));
        float pitch = (float) -Math.toDegrees(Math.atan2(dy, Math.sqrt(dx * dx + dz * dz)));
        MinecraftServer server = mc.getIntegratedServer();
        server.addScheduledTask(() -> {
            EntityPlayerMP p = server.getPlayerList().getPlayers().get(0);
            p.capabilities.isFlying = true;
            p.sendPlayerAbilities();
            p.connection.setPlayerLocation(eyeX, eyeY - p.getEyeHeight(), eyeZ, yaw, pitch);
        });
    }

    /** Dev only: Forge's merged jar holds every vanilla asset above Core's packs (ClientTextureTests). */
    @SuppressWarnings("unchecked")
    private static void aboveDevForge(Minecraft mc) throws Exception {
        List<IResourcePack> packs = (List<IResourcePack>) ReflectionHelper.findField(Minecraft.class, "defaultResourcePacks", "field_110449_ao").get(mc);
        IResourcePack modern = null;
        IResourcePack forge = null;
        for (IResourcePack p : packs) {
            if ((BackportCore.MOD_ID + ":modern").equals(p.getPackName())) {
                modern = p;
            } else if (p.getPackName().endsWith(":Minecraft Forge")) {
                forge = p;
            }
        }
        if (modern != null && forge != null) {
            packs.remove(modern);
            packs.add(packs.indexOf(forge) + 1, modern);
        }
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
        BackportCore.LOGGER.info("REDSTONE SHOT {} saved", this.shot);
        this.shot = null;
    }
}
