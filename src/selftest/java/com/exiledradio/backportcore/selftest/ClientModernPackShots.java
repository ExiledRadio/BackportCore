package com.exiledradio.backportcore.selftest;

import java.io.File;

import com.exiledradio.backportcore.BackportCore;

import net.minecraft.block.Block;
import net.minecraft.block.state.IBlockState;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiMainMenu;
import net.minecraft.client.gui.GuiScreenResourcePacks;
import net.minecraft.entity.item.EntityItemFrame;
import net.minecraft.entity.player.EntityPlayerMP;
import net.minecraft.init.Blocks;
import net.minecraft.init.Items;
import net.minecraft.item.ItemStack;
import net.minecraft.server.MinecraftServer;
import net.minecraft.util.EnumFacing;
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
import net.minecraftforge.fml.common.registry.ForgeRegistries;
import net.minecraftforge.fml.relauncher.ReflectionHelper;
import net.minecraftforge.fml.relauncher.Side;
import net.minecraftforge.fml.relauncher.SideOnly;
import org.apache.commons.io.FileUtils;

/**
 * Dev only, environment variable {@code BACKPORTCORE_MODERNPACKSHOTS=1} with {@code runClient -Pselftest=all} and the
 * test packs of {@code testrigs/modernpack} picked in {@code eclipse/options.txt}: Core 1.8.0's
 * {@code client.modernpacks}. Shoots the title screen ({@code modernpacks-title}: the pack's en_us.json), the pack list
 * ({@code modernpacks-list}: no red), and a row of blocks ({@code modernpacks-world}), then quits.
 */
@SideOnly(Side.CLIENT)
public final class ClientModernPackShots {

    private static final String WORLD = "bc-modernpack-shots";
    private static final int Y = 4;

    public static boolean active() {
        return System.getenv("BACKPORTCORE_MODERNPACKSHOTS") != null;
    }

    public static void register() {
        MinecraftForge.EVENT_BUS.register(new ClientModernPackShots());
    }

    private int stage = -1;
    private int ticks;
    private String shot;
    private int frames;

    @SubscribeEvent
    public void hud(RenderGameOverlayEvent.Pre event) {
        if (this.stage >= 3) {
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
            BackportCore.LOGGER.error("MODERN PACK SHOTS stage " + this.stage, e);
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
                if (mc.currentScreen instanceof GuiMainMenu && this.ticks > 80) {
                    this.shot = "modernpacks-title";
                    this.stage = 0;
                    this.ticks = 0;
                }
                break;
            case 0:
                mc.displayGuiScreen(new GuiScreenResourcePacks(new GuiMainMenu()));
                this.stage = 1;
                this.ticks = 0;
                break;
            case 1:
                if (this.ticks > 20) {
                    this.shot = "modernpacks-list";
                    this.stage = 2;
                    this.ticks = 0;
                }
                break;
            case 2:
                mc.displayGuiScreen(new GuiMainMenu());
                FileUtils.deleteDirectory(new File(mc.gameDir, "saves/" + WORLD));
                mc.gameSettings.tutorialStep = net.minecraft.client.tutorial.TutorialSteps.NONE;
                mc.launchIntegratedServer(WORLD, WORLD, new WorldSettings(20261205L, GameType.CREATIVE, false, false, WorldType.FLAT));
                this.stage = 3;
                this.ticks = 0;
                break;
            case 3:
                if (mc.world != null && mc.player != null && mc.currentScreen == null && this.ticks > 40) {
                    build(mc);
                    mc.gameSettings.fovSetting = 70.0F;
                    mc.gameSettings.hideGUI = true;
                    this.stage = 4;
                    this.ticks = 0;
                }
                break;
            case 4:
                if (this.ticks > 80) {
                    this.shot = "modernpacks-world";
                    this.stage = 5;
                }
                break;
            case 5:
                BackportCore.LOGGER.info("MODERN PACK SHOTS DONE");
                mc.shutdown();
                this.stage = 6;
                break;
            default:
                break;
        }
    }

    /**
     * From the left: stone (block/stone, red), cobblestone (overlay ov_new, green), gravel (the pack's own 1.12.2 path,
     * white), dirt (overlay ov_old does not apply: vanilla), oak planks (the min_format pack, orange), Core's deepslate
     * (backportcore:blocks/modern/deepslate from vanilla's block/deepslate, blue), a chest (1.15 layout: vanilla), and
     * tall grass (block/short_grass) in front; a diamond (item/diamond, purple) in a frame above.
     */
    private void build(Minecraft mc) {
        MinecraftServer server = mc.getIntegratedServer();
        server.addScheduledTask(() -> {
            WorldServer w = server.getWorld(0);
            w.getGameRules().setOrCreateGameRule("doDaylightCycle", "false");
            w.getGameRules().setOrCreateGameRule("doMobSpawning", "false");
            w.setWorldTime(6000L);
            Block deepslate = ForgeRegistries.BLOCKS.getValue(new net.minecraft.util.ResourceLocation(BackportCore.MOD_ID, "deepslate"));
            IBlockState[] row = {Blocks.STONE.getDefaultState(), Blocks.COBBLESTONE.getDefaultState(), Blocks.GRAVEL.getDefaultState(),
                    Blocks.DIRT.getDefaultState(), Blocks.PLANKS.getDefaultState(),
                    deepslate != null && deepslate != Blocks.AIR ? deepslate.getDefaultState() : Blocks.BEDROCK.getDefaultState(),
                    Blocks.CHEST.getDefaultState()};
            for (int i = 0; i < row.length; i++) {
                w.setBlockState(new BlockPos(i * 2, Y, 0), row[i], 2);
                w.setBlockState(new BlockPos(i * 2, Y + 1, -1), Blocks.QUARTZ_BLOCK.getDefaultState(), 2);
                w.setBlockState(new BlockPos(i * 2 + 1, Y + 1, -1), Blocks.QUARTZ_BLOCK.getDefaultState(), 2);
            }
            w.setBlockState(new BlockPos(3, Y, 2), Blocks.TALLGRASS.getStateFromMeta(1), 2);
            w.setBlockState(new BlockPos(9, Y, 2), Blocks.TALLGRASS.getStateFromMeta(1), 2);
            EntityItemFrame frame = new EntityItemFrame(w, new BlockPos(6, Y + 1, 0), EnumFacing.SOUTH);
            frame.setDisplayedItem(new ItemStack(Items.DIAMOND));
            w.spawnEntity(frame);
            BackportCore.LOGGER.info("MODERN PACK SHOTS: Core deepslate block {}", deepslate == null ? "missing" : deepslate.getRegistryName());
        });
        double eyeX = 6.5, eyeY = Y + 2.6, eyeZ = 6.5;
        double dx = 6.5 - eyeX, dy = (Y + 0.8) - eyeY, dz = 0.5 - eyeZ;
        float yaw = (float) Math.toDegrees(Math.atan2(-dx, dz));
        float pitch = (float) -Math.toDegrees(Math.atan2(dy, Math.sqrt(dx * dx + dz * dz)));
        server.addScheduledTask(() -> {
            EntityPlayerMP p = server.getPlayerList().getPlayers().get(0);
            p.capabilities.isFlying = true;
            p.sendPlayerAbilities();
            p.connection.setPlayerLocation(eyeX, eyeY - p.getEyeHeight(), eyeZ, yaw, pitch);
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
        BackportCore.LOGGER.info("MODERN PACK SHOT {} saved", this.shot);
        this.shot = null;
        this.frames = 0;
    }
}
