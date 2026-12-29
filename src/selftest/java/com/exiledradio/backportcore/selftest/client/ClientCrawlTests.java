package com.exiledradio.backportcore.selftest.client;

import com.exiledradio.backportcore.BackportCore;
import com.exiledradio.backportcore.pose.Crawling;
import com.exiledradio.backportcore.pose.Pose;
import com.exiledradio.backportcore.pose.Poses;
import com.exiledradio.backportcore.selftest.entity.CrawlTests;
import com.exiledradio.backportcore.selftest.entity.PoseTests;

import net.minecraft.block.BlockTrapDoor;
import net.minecraft.client.Minecraft;
import net.minecraft.entity.player.EntityPlayerMP;
import net.minecraft.init.Blocks;
import net.minecraft.util.ScreenShotHelper;
import net.minecraft.util.math.BlockPos;
import net.minecraft.world.World;
import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.fml.relauncher.Side;
import net.minecraftforge.fml.relauncher.SideOnly;

import static com.exiledradio.backportcore.selftest.SelfTestRunner.check;

/**
 * Crawling on a real client through {@link com.exiledradio.backportcore.pose.PoseRules#enableCrawling} alone (test
 * owner A on, no swimming rules): the player is put under a row of closed trapdoors at head height and crawls, the
 * server agreeing; walking forward moves at sneaking speed with the sneak key up; the swim animation reaches 1 so the
 * player is drawn lying flat, shown in two third-person screenshots ({@code crawl-third-back.png},
 * {@code crawl-third-front.png} in the run folder); out from under the trapdoors the player stands.
 */
@SideOnly(Side.CLIENT)
public final class ClientCrawlTests {

    private static BlockPos base;
    private static int stage;
    private static int wait;
    private static int retries;
    private static double startX;
    private static int viewBefore;
    static boolean done;

    private static boolean forwardDown;
    private static Object inputDriver;

    private ClientCrawlTests() {
    }

    /** Highest priority: before Backport Core's handler, as vanilla's key reading comes before it. */
    public static final class InputDriver {
        @net.minecraftforge.fml.common.eventhandler.SubscribeEvent(priority = net.minecraftforge.fml.common.eventhandler.EventPriority.HIGHEST)
        public void onInput(net.minecraftforge.client.event.InputUpdateEvent event) {
            net.minecraft.util.MovementInput input = event.getMovementInput();
            input.sneak = false;
            input.moveStrafe = 0.0F;
            input.moveForward = forwardDown ? 1.0F : 0.0F;
            input.forwardKeyDown = forwardDown;
        }
    }

    private static String size(Minecraft mc) {
        return mc.player.height + " tall, eyes " + mc.player.getEyeHeight() + ", pose " + Poses.get(mc.player) + " at " + mc.player.getPositionVector();
    }

    private static EntityPlayerMP server(Minecraft mc) {
        return mc.getIntegratedServer().getPlayerList().getPlayerByUUID(mc.player.getUniqueID());
    }

    private static void shot(Minecraft mc, String name) {
        ScreenShotHelper.saveScreenshot(mc.gameDir, name, mc.displayWidth, mc.displayHeight, mc.getFramebuffer());
        BackportCore.LOGGER.info("CRAWL screenshot {}", name);
    }

    /** Called every client tick in a world until {@link #done}. */
    static void tick(Minecraft mc) {
        if (done) {
            return;
        }
        if (wait > 0) {
            wait--;
            return;
        }
        switch (stage) {
            case 0:
                PoseTests.rulesOn = false;
                CrawlTests.aOn = true;
                CrawlTests.bOn = false;
                inputDriver = new InputDriver();
                MinecraftForge.EVENT_BUS.register(inputDriver);
                build(mc);
                stage = 1;
                wait = 30;
                break;
            case 1: {
                if (!(base != null && mc.world.getBlockState(base.add(5, 1, 0)).getBlock() == Blocks.TRAPDOOR
                        && mc.player.getDistanceSq(base.getX() + 3.5, base.getY(), base.getZ() + 0.5) < 0.01 && mc.player.onGround)
                        && ++retries < 100) {
                    wait = 5;
                    return;
                }
                check("client: crawl: on through the API alone", Crawling.on() && Crawling.slowedHere() && Poses.active(), "");
                check("client: crawl: under the trapdoors: crawls (SWIMMING out of water, 0.6 tall, eyes 0.4)",
                        Poses.isCrawling(mc.player) && mc.player.height == 0.6F && Math.abs(mc.player.getEyeHeight() - 0.4F) < 1.0E-4F, size(mc));
                EntityPlayerMP sp = server(mc);
                check("client: crawl: the server agrees", sp != null && Poses.get(sp) == Pose.SWIMMING && sp.height == 0.6F,
                        sp == null ? "no server player" : sp.height + " " + Poses.get(sp));
                check("client: crawl: swim animation at 1 (drawn lying flat)", Poses.swimAmount(mc.player, 1.0F) > 0.99F, Poses.swimAmount(mc.player, 1.0F));
                startX = mc.player.posX;
                forwardDown = true;
                stage = 2;
                wait = 20;
                break;
            }
            case 2: {
                forwardDown = false;
                double moved = mc.player.posX - startX;
                // Walking covers about 4.3 blocks in 20 ticks; sneaking speed, 0.3 of it, about 1.3.
                check("client: crawl: moves at sneaking speed with the sneak key up", moved > 0.3D && moved < 2.0D, moved);
                EntityPlayerMP sp = server(mc);
                check("client: crawl: the server keeps the crawler where it went (no pull back)",
                        sp != null && Math.abs(sp.posX - mc.player.posX) < 0.3D, sp == null ? "no server player" : sp.posX + " vs " + mc.player.posX);
                check("client: crawl: eyes never inside the trapdoors", !mc.player.isEntityInsideOpaqueBlock(), size(mc));
                viewBefore = mc.gameSettings.thirdPersonView;
                mc.gameSettings.thirdPersonView = 1;
                mc.player.rotationYaw = mc.player.prevRotationYaw = 0.0F; // facing +z: the camera looks across the row
                stage = 3;
                wait = 10;
                break;
            }
            case 3:
                shot(mc, "crawl-third-back.png");
                mc.gameSettings.thirdPersonView = 2;
                stage = 4;
                wait = 10;
                break;
            case 4:
                shot(mc, "crawl-third-front.png");
                mc.gameSettings.thirdPersonView = viewBefore;
                mc.getIntegratedServer().addScheduledTask(() -> server(mc).connection.setPlayerLocation(base.getX() - 1.5, base.getY(), base.getZ() + 0.5, -90.0F, 0.0F));
                stage = 5;
                wait = 20;
                break;
            case 5:
                check("client: crawl: out from under the trapdoors: stands, 1.8, eyes 1.62",
                        Poses.get(mc.player) == Pose.STANDING && mc.player.height == 1.8F && Math.abs(mc.player.getEyeHeight() - 1.62F) < 1.0E-4F, size(mc));
                CrawlTests.aOn = false;
                MinecraftForge.EVENT_BUS.unregister(inputDriver);
                done = true;
                break;
            default:
                break;
        }
    }

    /** A stone strip along x at y 200; x 2..12 has closed bottom-half trapdoors one block up and a wall at x 13. */
    private static void build(Minecraft mc) {
        mc.getIntegratedServer().addScheduledTask(() -> {
            World world = mc.getIntegratedServer().getWorld(0);
            if (base == null) {
                BlockPos spawn = world.getSpawnPoint();
                base = new BlockPos(spawn.getX() + 40, 200, spawn.getZ() + 60);
            }
            for (BlockPos p : BlockPos.getAllInBox(base.add(-4, -1, -3), base.add(14, 4, 3))) {
                world.setBlockState(p, Blocks.AIR.getDefaultState(), 2);
            }
            for (BlockPos p : BlockPos.getAllInBox(base.add(-4, -1, -3), base.add(14, -1, 3))) {
                world.setBlockState(p, Blocks.STONE.getDefaultState(), 2);
            }
            for (BlockPos p : BlockPos.getAllInBox(base.add(2, 1, -1), base.add(12, 1, 1))) {
                world.setBlockState(p, Blocks.TRAPDOOR.getDefaultState().withProperty(BlockTrapDoor.HALF, BlockTrapDoor.DoorHalf.BOTTOM)
                        .withProperty(BlockTrapDoor.OPEN, false), 2);
            }
            for (BlockPos p : BlockPos.getAllInBox(base.add(13, 0, -1), base.add(13, 2, 1))) {
                world.setBlockState(p, Blocks.STONE.getDefaultState(), 2);
            }
            EntityPlayerMP player = mc.getIntegratedServer().getPlayerList().getPlayerByUUID(mc.player.getUniqueID());
            player.capabilities.isFlying = false;
            player.sendPlayerAbilities();
            player.connection.setPlayerLocation(base.getX() + 3.5, base.getY(), base.getZ() + 0.5, -90.0F, 0.0F);
        });
    }
}
