package com.exiledradio.backportcore.selftest.client;

import java.io.File;
import java.util.ArrayList;
import java.util.List;

import com.exiledradio.backportcore.BackportCore;
import com.exiledradio.backportcore.CoreConfig;
import com.exiledradio.backportcore.client.ModdedBaseTextures;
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
import net.minecraftforge.fml.common.registry.ForgeRegistries;
import net.minecraftforge.fml.relauncher.ReflectionHelper;
import net.minecraftforge.fml.relauncher.Side;
import net.minecraftforge.fml.relauncher.SideOnly;
import org.apache.commons.io.FileUtils;

/**
 * Dev only, environment variable {@code BACKPORTCORE_NETHERRACKSHOTS=1} with {@code runClient -Pselftest=all} and
 * Biomes O' Plenty and Netherending Ores in {@code eclipse/mods}: Core 1.7.0's {@code client.ModdedBaseTextures}. A
 * netherrack wall with every Netherending nether ore and vanilla's quartz ore in it, BoP's overgrown and mycelial
 * netherrack in front, shot three times: modern textures without the repaint ({@code netherrack-before}), with it
 * ({@code netherrack-after}), then with the modern textures off, without and with it ({@code netherrack-classic-before},
 * {@code -after}: Nether Update Backport's nylium and nether gold ore, from {@code eclipse/mods}, on 1.12.2's netherrack).
 * Logs what was redrawn, then quits.
 */
@SideOnly(Side.CLIENT)
public final class ClientNetherrackShots {

    private static final String WORLD = "bc-netherrack-shots";
    private static final int Y = 4;
    private static final String[] SHOTS = {"netherrack-before", "netherrack-after", "netherrack-classic-before", "netherrack-classic-after"};

    public static boolean active() {
        return System.getenv("BACKPORTCORE_NETHERRACKSHOTS") != null;
    }

    public static void register() {
        MinecraftForge.EVENT_BUS.register(new ClientNetherrackShots());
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
            BackportCore.LOGGER.error("NETHERRACK SHOTS stage " + this.stage, e);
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
                    mc.gameSettings.fovSetting = 70.0F;
                    mc.gameSettings.hideGUI = true;
                    this.stage = 1;
                    this.ticks = 0;
                    this.index = 0;
                }
                break;
            case 1:
                // Each shot's textures: modern with the repaint off, on; then 1.12.2's with it off, on.
                ModdedBaseTextures.disabledForTest = this.index % 2 == 0;
                if (this.index == 2) {
                    CoreConfig.textures.modernTextures = false;
                    ModernTextures.sync();
                }
                mc.refreshResources();
                BackportCore.LOGGER.info("NETHERRACK SHOT {}: redrawn {}", SHOTS[this.index], ModdedBaseTextures.repainted());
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
                BackportCore.LOGGER.info("NETHERRACK SHOTS DONE");
                mc.shutdown();
                this.stage = 4;
                break;
            default:
                break;
        }
    }

    private static List<IBlockState> modOres() {
        List<IBlockState> out = new ArrayList<IBlockState>();
        for (Block b : ForgeRegistries.BLOCKS.getValuesCollection()) {
            if ("netherendingores".equals(b.getRegistryName().getNamespace()) && b.getRegistryName().getPath().contains("nether")) {
                for (IBlockState s : b.getBlockState().getValidStates()) {
                    if (!out.contains(s)) {
                        out.add(s);
                    }
                }
            }
        }
        return out;
    }

    private static List<IBlockState> bopNetherrack() {
        List<IBlockState> out = new ArrayList<IBlockState>();
        Block grass = ForgeRegistries.BLOCKS.getValue(new net.minecraft.util.ResourceLocation("biomesoplenty", "grass"));
        if (grass != null && grass != Blocks.AIR) {
            for (IBlockState s : grass.getBlockState().getValidStates()) {
                if (s.toString().contains("netherrack") && s.toString().contains("snowy=false")) {
                    out.add(s);
                }
            }
        }
        return out;
    }

    private void build(Minecraft mc) {
        MinecraftServer server = mc.getIntegratedServer();
        server.addScheduledTask(() -> {
            WorldServer w = server.getWorld(0);
            w.getGameRules().setOrCreateGameRule("doDaylightCycle", "false");
            w.getGameRules().setOrCreateGameRule("doMobSpawning", "false");
            w.setWorldTime(6000L);
            IBlockState rack = Blocks.NETHERRACK.getDefaultState();
            for (int x = -2; x <= 14; x++) {
                for (int z = -2; z <= 8; z++) {
                    w.setBlockState(new BlockPos(x, Y - 1, z), rack, 2);
                }
                for (int y = Y; y <= Y + 5; y++) {
                    w.setBlockState(new BlockPos(x, y, -1), rack, 2);
                }
            }
            List<IBlockState> ores = modOres();
            ores.add(Blocks.QUARTZ_ORE.getDefaultState());
            int i = 0;
            for (int row = 0; row < 3 && i < ores.size(); row++) {
                for (int x = (row % 2 == 0 ? -1 : 0); x <= 13 && i < ores.size(); x += 2) {
                    w.setBlockState(new BlockPos(x, Y + 1 + row * 2 - (row == 2 ? 1 : 0), -1), ores.get(i++), 2);
                }
            }
            List<IBlockState> bop = bopNetherrack();
            int x = 1;
            for (int k = 0; k < 6 && !bop.isEmpty(); k++) {
                w.setBlockState(new BlockPos(x, Y, 2), bop.get(k % bop.size()), 2);
                w.setBlockState(new BlockPos(x + 1, Y, 2), k % 2 == 0 ? rack : bop.get((k + 1) % bop.size()), 2);
                x += 2;
            }
            String[] family = {"crimson_nylium", "nether_gold_ore", "warped_nylium"};
            for (int k = 0; k < family.length; k++) {
                Block b = ForgeRegistries.BLOCKS.getValue(new net.minecraft.util.ResourceLocation("netherupdatebackport", family[k]));
                if (b != null && b != Blocks.AIR) {
                    w.setBlockState(new BlockPos(3 + k * 3, Y, 5), b.getDefaultState(), 2);
                }
            }
            BackportCore.LOGGER.info("NETHERRACK SHOTS: {} Netherending ore states, BoP {}", ores.size() - 1, bop);
        });
    }

    private void look(Minecraft mc) {
        double eyeX = 6.0, eyeY = Y + 3.2, eyeZ = 8.5;
        double dx = 6.0 - eyeX, dy = (Y + 1.5) - eyeY, dz = 0.5 - eyeZ;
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
        BackportCore.LOGGER.info("NETHERRACK SHOT {} saved", this.shot);
        this.shot = null;
    }
}
