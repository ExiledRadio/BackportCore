package com.exiledradio.backportcore.selftest.client;

import com.exiledradio.backportcore.BackportCore;
import com.exiledradio.backportcore.CoreConfig;
import com.exiledradio.backportcore.selftest.SelfTestRunner;
import com.exiledradio.backportcore.waterlog.Waterlogging;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiMainMenu;
import net.minecraft.entity.player.EntityPlayerMP;
import net.minecraft.init.Blocks;
import net.minecraft.init.Items;
import net.minecraft.item.ItemStack;
import net.minecraft.server.integrated.IntegratedServer;
import net.minecraft.util.EnumFacing;
import net.minecraft.util.EnumHand;
import net.minecraft.util.ScreenShotHelper;
import net.minecraft.util.math.BlockPos;
import net.minecraft.world.EnumDifficulty;
import net.minecraft.world.GameType;
import net.minecraft.world.WorldServer;
import net.minecraft.world.WorldSettings;
import net.minecraft.world.WorldType;
import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.common.util.FakePlayerFactory;
import net.minecraftforge.fml.common.eventhandler.SubscribeEvent;
import net.minecraftforge.fml.common.gameevent.TickEvent;
import net.minecraftforge.fml.relauncher.Side;
import net.minecraftforge.fml.relauncher.SideOnly;

import static com.exiledradio.backportcore.selftest.SelfTestRunner.check;

/**
 * An oak door placed in a pool of water, seen from above the pool's glass side, in each {@code waterlogging.vanillaBlocks}
 * mode: VANILLA (dry: an air pocket, as current Java), ALWAYS (Fluidlogged API waterlogs it) and SNEAK with the door
 * placed by a sneaking player (waterlogged). Screenshots {@code eclipse/screenshots/waterlog_door_vanilla.png},
 * {@code waterlog_door_fluidlogged.png} and {@code waterlog_door_sneak.png}. Run with {@code
 * BACKPORTCORE_WATERSHOTS=1 ./gradlew runClient -Pselftest=all}; it closes the game.
 */
@SideOnly(Side.CLIENT)
public final class ClientWaterShots {

    private static final String WORLD = "bcst_water";
    /** A flat world's surface: the grass is at y 3. */
    private static final int Y = 4;
    private static final BlockPos A = new BlockPos(8, Y, 8);
    private static final BlockPos B = A.add(10, 0, 0);
    private static final BlockPos C = A.add(20, 0, 0);

    private int stage;
    private int ticks;

    private ClientWaterShots() {
    }

    public static boolean active() {
        return System.getenv("BACKPORTCORE_WATERSHOTS") != null;
    }

    public static void register() {
        MinecraftForge.EVENT_BUS.register(new ClientWaterShots());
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
                        mc.getSaveLoader().deleteWorldDirectory(WORLD);
                        mc.gameSettings.renderDistanceChunks = 6;
                        mc.gameSettings.pauseOnLostFocus = false;
                        mc.gameSettings.difficulty = EnumDifficulty.PEACEFUL;
                        WorldSettings settings = new WorldSettings(20261201L, GameType.CREATIVE, false, false, WorldType.FLAT);
                        mc.launchIntegratedServer(WORLD, WORLD, settings);
                        next();
                    }
                    break;
                case 1:
                    if (mc.player != null && mc.world != null && this.ticks >= 60) {
                        server(mc, s -> build(s.getWorld(0)));
                        next();
                    }
                    break;
                case 2:
                    if (this.ticks == 1) {
                        teleport(mc, A);
                    }
                    camera(mc);
                    if (this.ticks == 40) {
                        // Moved render chunks are not rebuilt after a jump (1.12.2); F3 + A's reload.
                        mc.renderGlobal.loadRenderers();
                    }
                    if (this.ticks == 60) {
                        server(mc, s -> {
                            WorldServer w = s.getWorld(0);
                            check("water shots: vanilla rules, the door is dry", w.getBlockState(A).getBlock() == Blocks.OAK_DOOR
                                    && !Waterlogging.hasWater(w, A) && !Waterlogging.hasWater(w, A.up()), w.getBlockState(A));
                            check("water shots: rules off, Fluidlogged API waterlogs the door", w.getBlockState(B).getBlock() == Blocks.OAK_DOOR
                                    && Waterlogging.hasWater(w, B), w.getBlockState(B));
                        });
                    }
                    if (this.ticks == 100) {
                        BackportCore.LOGGER.info("water shots: camera at {} {} {}, client sees {} at the door", mc.player.posX, mc.player.posY,
                                mc.player.posZ, mc.world.getBlockState(A));
                        shot(mc, "waterlog_door_vanilla.png");
                        next();
                    }
                    break;
                case 3:
                    if (this.ticks == 1) {
                        teleport(mc, B);
                    }
                    camera(mc);
                    if (this.ticks == 40) {
                        mc.renderGlobal.loadRenderers();
                    }
                    if (this.ticks == 80) {
                        shot(mc, "waterlog_door_fluidlogged.png");
                        next();
                    }
                    break;
                case 4:
                    if (this.ticks == 1) {
                        teleport(mc, C);
                    }
                    camera(mc);
                    if (this.ticks == 40) {
                        mc.renderGlobal.loadRenderers();
                        server(mc, s -> {
                            WorldServer w = s.getWorld(0);
                            check("water shots: SNEAK, the door a sneaking player placed is waterlogged", w.getBlockState(C).getBlock() == Blocks.OAK_DOOR
                                    && Waterlogging.hasWater(w, C), w.getBlockState(C));
                        });
                    }
                    if (this.ticks == 80) {
                        shot(mc, "waterlog_door_sneak.png");
                        next();
                        mc.loadWorld(null);
                        mc.displayGuiScreen(new GuiMainMenu());
                    }
                    break;
                case 5:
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
            SelfTestRunner.fail("water shots stage " + this.stage + " threw", t.toString());
            BackportCore.LOGGER.error("CLIENT SELFTEST water shots stage {} threw", this.stage, t);
            this.stage = 5;
            this.ticks = 0;
            mc.loadWorld(null);
            mc.displayGuiScreen(new GuiMainMenu());
        }
    }

    private void next() {
        this.stage++;
        this.ticks = 0;
    }

    /** Above the pool's glass side, looking down at the door (north): moved by the server. */
    private static void teleport(Minecraft mc, BlockPos door) {
        double y = door.getY() + 3.6 - mc.player.getEyeHeight();
        server(mc, s -> s.getPlayerList().getPlayers().get(0).connection.setPlayerLocation(door.getX() + 0.5, y, door.getZ() + 3.2, 180.0F, PITCH));
    }

    private static final float PITCH = 42.0F;

    /** Holds the camera still and clear: no screen, no HUD, flying, looking north. */
    private static void camera(Minecraft mc) {
        if (mc.currentScreen != null) {
            mc.displayGuiScreen(null);
        }
        mc.gameSettings.hideGUI = true;
        mc.player.capabilities.isFlying = true;
        mc.player.rotationYaw = 180.0F;
        mc.player.rotationPitch = PITCH;
        mc.player.motionX = mc.player.motionY = mc.player.motionZ = 0.0;
    }

    /** Two pools, a door placed in each by a player's right click: rules on in A, off in B. Noon, clear. */
    private static void build(WorldServer world) {
        world.setWorldTime(6000L);
        world.getGameRules().setOrCreateGameRule("doDaylightCycle", "false");
        world.getWorldInfo().setRaining(false);
        pool(world, A);
        pool(world, B);
        pool(world, C);
        place(world, A, CoreConfig.WaterloggingMode.VANILLA, false);
        place(world, B, CoreConfig.WaterloggingMode.ALWAYS, false);
        place(world, C, CoreConfig.WaterloggingMode.SNEAK, true);
    }

    /** Water two deep, 5 wide and 3 long around {@code c}, stone floor and walls, glass on the south side. */
    private static void pool(WorldServer world, BlockPos c) {
        for (int dx = -3; dx <= 3; dx++) {
            for (int dz = -2; dz <= 2; dz++) {
                world.setBlockState(c.add(dx, -1, dz), Blocks.STONE.getDefaultState(), 2);
                boolean wall = Math.abs(dx) == 3 || Math.abs(dz) == 2;
                for (int dy = 0; dy <= 1; dy++) {
                    world.setBlockState(c.add(dx, dy, dz), !wall ? Blocks.WATER.getDefaultState()
                            : dz == 2 ? Blocks.GLASS.getDefaultState() : Blocks.STONE.getDefaultState(), 2);
                }
            }
        }
    }

    /** A right click through the server's interaction manager, as a player's packet, sneaking or not. */
    private static void place(WorldServer world, BlockPos pos, CoreConfig.WaterloggingMode mode, boolean sneaking) {
        CoreConfig.WaterloggingMode was = CoreConfig.waterlogging.vanillaBlocks;
        CoreConfig.waterlogging.vanillaBlocks = mode;
        try {
            EntityPlayerMP player = FakePlayerFactory.getMinecraft(world);
            player.setSneaking(sneaking);
            // Facing north, as the camera does: the door is hung on the pool's far side of its block.
            player.setLocationAndAngles(pos.getX() + 0.5, pos.getY(), pos.getZ() + 2.5, 180.0F, 0.0F);
            ItemStack door = new ItemStack(Items.OAK_DOOR);
            player.setHeldItem(EnumHand.MAIN_HAND, door);
            player.interactionManager.processRightClickBlock(player, world, door, EnumHand.MAIN_HAND, pos.down(), EnumFacing.UP, 0.5F, 1.0F, 0.5F);
            player.setHeldItem(EnumHand.MAIN_HAND, ItemStack.EMPTY);
            player.setSneaking(false);
        } finally {
            CoreConfig.waterlogging.vanillaBlocks = was;
        }
    }

    private static void server(Minecraft mc, java.util.function.Consumer<IntegratedServer> task) {
        IntegratedServer s = mc.getIntegratedServer();
        if (s != null) {
            s.addScheduledTask(() -> task.accept(s));
        }
    }

    private static void shot(Minecraft mc, String name) {
        ScreenShotHelper.saveScreenshot(mc.gameDir, name, mc.displayWidth, mc.displayHeight, mc.getFramebuffer());
        BackportCore.LOGGER.info("water shots: saved {}", name);
    }
}
