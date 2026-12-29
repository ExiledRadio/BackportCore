package com.exiledradio.backportcore.selftest.client;

import com.exiledradio.backportcore.BackportCore;
import com.exiledradio.backportcore.selftest.SelfTestRunner;
import com.exiledradio.backportcore.waterlog.Waterloggable;
import com.exiledradio.backportcore.waterlog.Waterlogging;

import net.minecraft.block.Block;
import net.minecraft.block.state.IBlockState;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiMainMenu;
import net.minecraft.entity.player.EntityPlayerMP;
import net.minecraft.init.Blocks;
import net.minecraft.inventory.EntityEquipmentSlot;
import net.minecraft.item.ItemStack;
import net.minecraft.server.integrated.IntegratedServer;
import net.minecraft.util.EnumFacing;
import net.minecraft.util.EnumHand;
import net.minecraft.util.ResourceLocation;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Vec3d;
import net.minecraft.world.EnumDifficulty;
import net.minecraft.world.GameType;
import net.minecraft.world.World;
import net.minecraft.world.WorldServer;
import net.minecraft.world.WorldSettings;
import net.minecraft.world.WorldType;
import net.minecraftforge.client.event.RenderWorldLastEvent;
import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.event.world.BlockEvent;
import net.minecraftforge.fml.common.eventhandler.SubscribeEvent;
import net.minecraftforge.fml.common.gameevent.TickEvent;
import net.minecraftforge.fml.relauncher.Side;
import net.minecraftforge.fml.relauncher.SideOnly;

import java.util.ArrayList;
import java.util.List;

import static com.exiledradio.backportcore.selftest.SelfTestRunner.check;

/**
 * No air gap, in any frame, where a player places a block into water or breaks one out of it: a real client clicks
 * through {@code PlayerControllerMP}, and every frame until the server has long answered looks at the position as the
 * renderer does (water, or a block keeping water). Also when the server refuses the placement or the break, and when
 * somebody else breaks the block. With Update Aquatic Backport's dev jar in {@code -PwithMods}, kelp and seagrass too.
 * {@code BACKPORTCORE_WATERPLACE=1 ./gradlew runClient -Pselftest=all}; it closes the game.
 */
@SideOnly(Side.CLIENT)
public final class ClientWaterPlaceTests {

    private static final String WORLD = "bcst_waterplace";
    private static final BlockPos P = new BlockPos(8, 4, 8);
    /** Ticks watched after each click; the integrated server answers within two or three. */
    private static final int WATCH = 12;

    private enum Act {PLACE, BREAK, REFUSED_BREAK, OTHER_BREAK, REFUSED_PLACE, FALLING}

    private static final Act[] ACTS = {Act.PLACE, Act.REFUSED_BREAK, Act.BREAK, Act.REFUSED_PLACE, Act.PLACE, Act.OTHER_BREAK, Act.FALLING};

    private final List<Block> blocks = new ArrayList<Block>();
    private int stage;
    private int ticks;
    private int block;
    private int act;
    private int frames;
    private int dry;
    private boolean watching;
    private volatile boolean refuse;

    private ClientWaterPlaceTests() {
    }

    public static boolean active() {
        return System.getenv("BACKPORTCORE_WATERPLACE") != null;
    }

    public static void register() {
        MinecraftForge.EVENT_BUS.register(new ClientWaterPlaceTests());
    }

    @SubscribeEvent
    public void onBreak(BlockEvent.BreakEvent event) {
        if (this.refuse) {
            event.setCanceled(true);
        }
    }

    @SubscribeEvent
    @SuppressWarnings("deprecation")
    public void onPlace(BlockEvent.PlaceEvent event) {
        if (this.refuse) {
            event.setCanceled(true);
        }
    }

    @SubscribeEvent
    public void onFrame(RenderWorldLastEvent event) {
        World world = Minecraft.getMinecraft().world;
        if (this.watching && world != null) {
            this.frames++;
            if (!Waterlogging.hasWater(world, P)) {
                this.dry++;
            }
        }
    }

    @SubscribeEvent
    public void onTick(TickEvent.ClientTickEvent event) {
        if (event.phase != TickEvent.Phase.END) {
            return;
        }
        Minecraft mc = Minecraft.getMinecraft();
        this.ticks++;
        try {
            if (this.stage == 0 && mc.currentScreen instanceof GuiMainMenu && this.ticks >= 200) {
                mc.getSaveLoader().deleteWorldDirectory(WORLD);
                mc.gameSettings.renderDistanceChunks = 4;
                mc.gameSettings.pauseOnLostFocus = false;
                mc.gameSettings.difficulty = EnumDifficulty.PEACEFUL;
                mc.launchIntegratedServer(WORLD, WORLD, new WorldSettings(20261213L, GameType.CREATIVE, false, false, WorldType.FLAT));
                for (String name : new String[] {"updateaquaticbackport:kelp", "updateaquaticbackport:seagrass"}) {
                    Block b = Block.REGISTRY.getObject(new ResourceLocation(name));
                    if (b != Blocks.AIR) {
                        this.blocks.add(b);
                    }
                }
                BackportCore.LOGGER.info("water place: {} Update Aquatic blocks", this.blocks.size());
                this.blocks.add(Blocks.OAK_STAIRS);
                this.blocks.add(Blocks.OAK_FENCE);
                next();
            } else if (this.stage == 1 && mc.player != null && mc.world != null && this.ticks >= 60) {
                server(mc, s -> s.getPlayerList().getPlayers().get(0).connection.setPlayerLocation(P.getX() + 0.5, P.getY() + 2, P.getZ() + 0.5, 0, 60));
                next();
            } else if (this.stage == 2) {
                if (mc.currentScreen != null) {
                    mc.displayGuiScreen(null);
                }
                mc.player.capabilities.isFlying = true;
                step(mc);
            } else if (this.stage == 3 && this.ticks >= 40) {
                BackportCore.LOGGER.info("CLIENT SELFTEST DONE pass={} fail={}", SelfTestRunner.pass, SelfTestRunner.fail);
                mc.shutdown();
                next();
            }
        } catch (Throwable t) {
            SelfTestRunner.fail("water place threw", t.toString());
            BackportCore.LOGGER.error("CLIENT SELFTEST water place threw", t);
            this.stage = 3;
            this.ticks = 0;
        }
    }

    private void step(Minecraft mc) {
        final Block b = this.blocks.get(this.block);
        final Act a = ACTS[this.act];
        if (this.ticks == 1) {
            this.refuse = false;
            boolean wet = a == Act.BREAK || a == Act.REFUSED_BREAK || a == Act.OTHER_BREAK;
            server(mc, s -> {
                WorldServer w = s.getWorld(0);
                if (!wet) {
                    pool(w);
                    if (a == Act.FALLING) {
                        w.setBlockState(P, Blocks.FLOWING_WATER.getStateFromMeta(8), 2);
                    }
                }
                EntityPlayerMP p = s.getPlayerList().getPlayers().get(0);
                p.setItemStackToSlot(EntityEquipmentSlot.MAINHAND, wet ? ItemStack.EMPTY : new ItemStack(b, 64));
            });
        } else if (this.ticks == 15) {
            if (a == Act.FALLING && !(b instanceof Waterloggable
                    && ((Waterloggable) b).waterNeed(b.getDefaultState()) == Waterloggable.Need.REQUIRED)) {
                nextAct(mc);
                return;
            }
            this.frames = 0;
            this.dry = 0;
            this.refuse = a == Act.REFUSED_BREAK || a == Act.REFUSED_PLACE;
            this.watching = true;
            if (a == Act.OTHER_BREAK) {
                server(mc, s -> s.getWorld(0).destroyBlock(P, false));
            } else if (a == Act.BREAK || a == Act.REFUSED_BREAK) {
                check("water place: " + b.getRegistryName() + " " + a + " starts on the block", mc.world.getBlockState(P).getBlock() == b, mc.world.getBlockState(P));
                mc.playerController.clickBlock(P, EnumFacing.UP);
            } else {
                mc.playerController.processRightClickBlock(mc.player, mc.world, P.down(), EnumFacing.UP,
                        new Vec3d(P.getX() + 0.5, P.getY(), P.getZ() + 0.5), EnumHand.MAIN_HAND);
            }
            if (a != Act.OTHER_BREAK) {
                boolean now = mc.world.getBlockState(P).getBlock() == b;
                check("water place: " + b.getRegistryName() + " " + a + " shows on the client at the click",
                        now == (a != Act.BREAK && a != Act.REFUSED_BREAK), mc.world.getBlockState(P));
            }
        } else if (this.ticks == 15 + WATCH) {
            this.watching = false;
            final boolean there = a == Act.PLACE || a == Act.FALLING || a == Act.REFUSED_BREAK;
            check("water place: " + b.getRegistryName() + " " + a + " never dry (" + this.frames + " frames)", this.frames > 0 && this.dry == 0,
                    this.dry + " of " + this.frames + " frames with no water");
            final IBlockState client = mc.world.getBlockState(P);
            final boolean clientWet = Waterlogging.hasWaterSource(mc.world, P);
            check("water place: " + b.getRegistryName() + " " + a + " ends as it should", (client.getBlock() == b) == there && clientWet,
                    client + " source " + clientWet);
            server(mc, s -> {
                WorldServer w = s.getWorld(0);
                check("water place: " + b.getRegistryName() + " " + a + " same on the server", (w.getBlockState(P).getBlock() == b) == there
                        && Waterlogging.hasWaterSource(w, P) == clientWet, w.getBlockState(P));
            });
        } else if (this.ticks >= 15 + WATCH + 5) {
            nextAct(mc);
        }
    }

    private void nextAct(Minecraft mc) {
        this.ticks = 0;
        if (++this.act == ACTS.length) {
            this.act = 0;
            if (++this.block == this.blocks.size()) {
                next();
                mc.loadWorld(null);
                mc.displayGuiScreen(new GuiMainMenu());
            }
        }
    }

    private void next() {
        this.stage++;
        this.ticks = 0;
    }

    /** A walled pool two deep on stone, full of still water. */
    private static void pool(WorldServer world) {
        for (int dx = -2; dx <= 2; dx++) {
            for (int dz = -2; dz <= 2; dz++) {
                world.setBlockState(P.add(dx, -1, dz), Blocks.STONE.getDefaultState(), 2);
                boolean wall = Math.abs(dx) == 2 || Math.abs(dz) == 2;
                for (int dy = 0; dy <= 1; dy++) {
                    world.setBlockState(P.add(dx, dy, dz), (wall ? Blocks.STONE : Blocks.WATER).getDefaultState(), 2);
                }
            }
        }
    }

    private static void server(Minecraft mc, java.util.function.Consumer<IntegratedServer> task) {
        IntegratedServer s = mc.getIntegratedServer();
        if (s != null) {
            s.addScheduledTask(() -> task.accept(s));
        }
    }
}
