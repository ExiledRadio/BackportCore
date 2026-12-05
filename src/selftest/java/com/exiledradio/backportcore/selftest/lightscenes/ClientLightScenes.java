package com.exiledradio.backportcore.selftest.lightscenes;

import net.minecraft.block.state.IBlockState;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiMainMenu;
import net.minecraft.init.Blocks;
import net.minecraft.util.math.BlockPos;
import net.minecraft.world.EnumSkyBlock;
import net.minecraft.world.GameType;
import net.minecraft.world.World;
import net.minecraft.world.WorldSettings;
import net.minecraft.world.WorldType;
import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.fml.common.ObfuscationReflectionHelper;
import net.minecraftforge.fml.common.eventhandler.SubscribeEvent;
import net.minecraftforge.fml.common.gameevent.TickEvent;
import net.minecraftforge.fml.relauncher.Side;
import net.minecraftforge.fml.relauncher.SideOnly;
import org.apache.commons.io.FileUtils;
import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;

import java.io.File;
import java.lang.reflect.Method;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

/**
 * The client's own light, checked against vanilla's rule ({@code World.getRawLight}) on the client world, after block
 * changes made on the client only (the server never hears of them, so only the client's engine lights them):
 * <ul>
 *   <li>{@code corner}: glowstone at a render-chunk corner (x, y, z all 15 within their section), then gone (Alfheim
 *       #40: light stopped at render-chunk boundaries);</li>
 *   <li>{@code platform}: a 31 x 31 roof in the open, then gone (MC-117067 / MC-117094 on the client);</li>
 *   <li>{@code shapes}: slabs and a stair beside glowstone, their light read the way meshes and entities read it
 *       (P126; 1.14's rule: light through open faces only, one level less);</li>
 *   <li>{@code burst}: a 21^3 glowstone cube, then air, three times, frames timed.</li>
 * </ul>
 * Then frame times standing still and flying 800 blocks (new chunks every few ticks). Each check logs
 * {@code LIGHTSCENES check <name> cells=N bad_sky=S bad_block=B}, each timed phase
 * {@code LIGHTSCENES frames <phase> n=.. avg=.. p50=.. p95=.. p99=.. max=..}; then {@code LIGHTSCENES DONE} and the
 * game closes.
 */
@SideOnly(Side.CLIENT)
public final class ClientLightScenes {

    private static final Logger LOGGER = LogManager.getLogger("LightScenes");
    private static final String WORLD = "bc-light-scenes";

    private final String run;
    private int step;
    private int wait;
    private int ticks;
    private BlockPos base;
    private int cycle;
    private boolean timing;
    private long lastFrame;
    private final List<Long> frames = new ArrayList<Long>();
    private String phase;
    private int fly;

    private ClientLightScenes(String run) {
        this.run = run;
    }

    /** The run's name: the first line of {@code config/backportcore/lightscenes.txt}, or null. */
    static String run() {
        File f = new File("config/backportcore/lightscenes.txt");
        try {
            return f.isFile() ? FileUtils.readLines(f, "UTF-8").get(0).trim() : null;
        } catch (java.io.IOException | IndexOutOfBoundsException e) {
            return null;
        }
    }

    static void register() {
        MinecraftForge.EVENT_BUS.register(new ClientLightScenes(run()));
    }

    // ---------------------------------------------------------------------------------------------

    @SubscribeEvent
    public void frame(TickEvent.RenderTickEvent event) {
        if (event.phase != TickEvent.Phase.END || !this.timing) {
            return;
        }
        long now = System.nanoTime();
        if (this.lastFrame != 0) {
            this.frames.add(now - this.lastFrame);
        }
        this.lastFrame = now;
    }

    @SubscribeEvent
    public void tick(TickEvent.ClientTickEvent event) {
        if (event.phase != TickEvent.Phase.END) {
            return;
        }
        Minecraft mc = Minecraft.getMinecraft();
        if (this.wait > 0) {
            this.wait--;
            return;
        }
        try {
            this.step(mc);
        } catch (RuntimeException e) {
            LOGGER.error("LIGHTSCENES failed at step {}", this.step, e);
            this.step = 99;
        }
    }

    private void step(Minecraft mc) {
        switch (this.step) {
            case SETTLING:
                this.settled();
                break;
            case 0:
                if (mc.currentScreen instanceof GuiMainMenu) {
                    LOGGER.info("LIGHTSCENES start run={}", this.run);
                    mc.gameSettings.renderDistanceChunks = 12;
                    mc.gameSettings.limitFramerate = 260;
                    mc.gameSettings.enableVsync = false;
                    mc.gameSettings.pauseOnLostFocus = false;
                    File dir = new File(mc.gameDir, "saves/" + WORLD);
                    FileUtils.deleteQuietly(dir);
                    mc.launchIntegratedServer(WORLD, WORLD,
                            new WorldSettings(42L, GameType.CREATIVE, true, false, WorldType.DEFAULT).enableCommands());
                    this.step = 1;
                }
                break;
            case 1:
                if (mc.world != null && mc.player != null && ++this.ticks > 200) {
                    // Up in the open above spawn, at a render-chunk corner.
                    int top = mc.world.getHeight(mc.player.getPosition()).getY();
                    this.base = new BlockPos((mc.player.getPosition().getX() & ~15) + 15, ((top + 24) & ~15) + 15,
                            (mc.player.getPosition().getZ() & ~15) + 15);
                    mc.player.capabilities.isFlying = true;
                    mc.player.setPosition(this.base.getX() - 20.5, this.base.getY() + 2, this.base.getZ() - 20.5);
                    this.step = 2;
                    this.wait = 60;
                }
                break;
            case 2:
                // corner
                mc.world.setBlockState(this.base, Blocks.GLOWSTONE.getDefaultState(), 3);
                this.settle(3);
                break;
            case 3:
                this.check(mc, "corner", this.base, 16);
                mc.world.setBlockState(this.base, Blocks.AIR.getDefaultState(), 3);
                this.settle(4);
                break;
            case 4:
                this.check(mc, "corner_removed", this.base, 16);
                // platform: 31 x 31, 12 above the ground
                this.fill(mc, this.platform(), 15, 0, 15, Blocks.STONE.getDefaultState());
                this.settle(5);
                break;
            case 5:
                this.checkBox(mc, "platform", this.platform().add(-20, -40, -20), this.platform().add(20, 1, 20));
                this.fill(mc, this.platform(), 15, 0, 15, Blocks.AIR.getDefaultState());
                this.settle(6);
                break;
            case 6:
                this.checkBox(mc, "platform_removed", this.platform().add(-20, -40, -20), this.platform().add(20, 1, 20));
                this.shapes(mc, true);
                this.settle(21);
                break;
            case 21:
                this.shapes(mc, false);
                this.startTiming("idle");
                this.wait = 300;
                this.step = 7;
                break;
            case 7:
                this.stopTiming();
                this.startTiming("burst");
                this.cycle = 0;
                this.step = 8;
                break;
            case 8:
                // burst: 21^3 glowstone, then air, three times, 20 ticks apart
                this.fill(mc, this.base.add(0, 20, 0), 10, 10, 10,
                        this.cycle % 2 == 0 ? Blocks.GLOWSTONE.getDefaultState() : Blocks.AIR.getDefaultState());
                this.wait = 20;
                if (++this.cycle == 6) {
                    this.step = 9;
                    this.wait = 60;
                }
                break;
            case 9:
                this.stopTiming();
                this.checkBox(mc, "burst", this.base.add(-26, 4, -26), this.base.add(26, 36, 26));
                this.startTiming("fly");
                this.fly = 0;
                this.step = 10;
                break;
            case 10:
                // 2 blocks a tick east, at y 120, for 400 ticks
                mc.player.setPosition(mc.player.posX + 2, 120, mc.player.posZ);
                if (++this.fly >= 400) {
                    this.step = 11;
                    this.wait = 40;
                }
                break;
            case 11:
                this.stopTiming();
                LOGGER.info("LIGHTSCENES engine {}", engineStats());
                LOGGER.info("LIGHTSCENES DONE run={}", this.run);
                this.step = 12;
                break;
            case 12:
                mc.shutdown();
                this.step = 13;
                break;
            case 99:
                LOGGER.info("LIGHTSCENES DONE run={} (failed)", this.run);
                mc.shutdown();
                this.step = 13;
                break;
            default:
                break;
        }
    }

    /**
     * Five cases 6 blocks apart, east of the corner scene, in the open (block light only): glowstone above a bottom
     * slab, east of one, below a top slab, below a bottom slab (through its full face: no), above a bottom stair.
     */
    private void shapes(Minecraft mc, boolean build) {
        net.minecraft.block.state.IBlockState bottom = Blocks.STONE_SLAB.getDefaultState();
        net.minecraft.block.state.IBlockState top = bottom.withProperty(net.minecraft.block.BlockSlab.HALF,
                net.minecraft.block.BlockSlab.EnumBlockHalf.TOP);
        net.minecraft.block.state.IBlockState stair = Blocks.STONE_STAIRS.getDefaultState();
        net.minecraft.util.EnumFacing[] glow = {net.minecraft.util.EnumFacing.UP, net.minecraft.util.EnumFacing.EAST,
                net.minecraft.util.EnumFacing.DOWN, net.minecraft.util.EnumFacing.DOWN, net.minecraft.util.EnumFacing.UP};
        net.minecraft.block.state.IBlockState[] block = {bottom, bottom, top, bottom, stair};
        int[] expect = {14, 14, 14, 12, 14};
        StringBuilder got = new StringBuilder();
        int bad = 0;
        for (int i = 0; i < 5; i++) {
            BlockPos p = this.base.add(40 + 6 * i, 8, 0);
            if (build) {
                mc.world.setBlockState(p.offset(glow[i]), Blocks.GLOWSTONE.getDefaultState(), 3);
                mc.world.setBlockState(p, block[i], 3);
                continue;
            }
            int entity = mc.world.getLightFromNeighborsFor(EnumSkyBlock.BLOCK, p);
            int mesh = new net.minecraft.world.ChunkCache(mc.world, p.add(-1, -1, -1), p.add(1, 1, 1), 1)
                    .getCombinedLight(p, 0) >> 4 & 15;
            bad += (entity != expect[i] ? 1 : 0) + (mesh != expect[i] ? 1 : 0);
            got.append(' ').append(entity).append('/').append(mesh).append(" (").append(expect[i]).append(')');
        }
        if (!build) {
            LOGGER.info("LIGHTSCENES check shapes cells=10 bad_sky=0 bad_block={} entity/mesh (expected):{}", bad, got);
        }
    }

    private BlockPos platform() {
        return this.base.add(-15, -2, -15);
    }

    private void fill(Minecraft mc, BlockPos from, int dx, int dy, int dz, IBlockState state) {
        boolean centered = dy > 0;
        BlockPos a = centered ? from.add(-dx, -dy, -dz) : from;
        BlockPos b = centered ? from.add(dx, dy, dz) : from.add(2 * dx, dy, 2 * dz);
        for (BlockPos p : BlockPos.getAllInBoxMutable(a, b)) {
            mc.world.setBlockState(p.toImmutable(), state, 3);
        }
    }

    /**
     * Waits until the client's light is done before the step after: at least 10 ticks, then until Core's engine has
     * nothing queued (at most 20 s; vanilla and Alfheim light at once).
     */
    private void settle(int next) {
        this.step = SETTLING;
        this.settling = next;
        this.ticks = 0;
        this.wait = 10;
    }

    private static final int SETTLING = 50;
    private int settling;

    private void settled() {
        int q = clientQueued();
        if (this.ticks % 20 == 0) {
            LOGGER.info("LIGHTSCENES settle step={} tick={} queued={} {}", this.settling, this.ticks, q, engineStats());
        }
        if (q <= 0 || ++this.ticks > 400) {
            if (q > 0) {
                LOGGER.warn("LIGHTSCENES client light still has {} checks queued after 20 s", q);
            }
            this.step = this.settling;
        }
    }

    private void check(Minecraft mc, String name, BlockPos at, int r) {
        this.checkBox(mc, name, at.add(-r, -r, -r), at.add(r, r, r));
    }

    private void checkBox(Minecraft mc, String name, BlockPos a, BlockPos b) {
        World w = mc.world;
        long cells = 0;
        long sky = 0;
        long block = 0;
        List<String> examples = new ArrayList<String>();
        for (BlockPos.MutableBlockPos p : BlockPos.getAllInBoxMutable(a, b)) {
            if (p.getY() < 0 || p.getY() > 255) {
                continue;
            }
            cells++;
            for (EnumSkyBlock type : EnumSkyBlock.values()) {
                int stored = w.getLightFor(type, p);
                int expected = raw(w, p, type);
                if (stored != expected) {
                    if (type == EnumSkyBlock.SKY) {
                        sky++;
                    } else {
                        block++;
                    }
                    if (examples.size() < 6) {
                        examples.add(type.name().charAt(0) + "@" + p.getX() + "," + p.getY() + "," + p.getZ() + ":" + stored + "/" + expected);
                    }
                }
            }
        }
        LOGGER.info("LIGHTSCENES check {} cells={} bad_sky={} bad_block={} e.g. {}", name, cells, sky, block, examples);
    }

    private static Method rawLight;

    private static int raw(World w, BlockPos p, EnumSkyBlock type) {
        try {
            if (rawLight == null) {
                rawLight = ObfuscationReflectionHelper.findMethod(World.class, "func_175638_a", int.class, BlockPos.class,
                        EnumSkyBlock.class);
            }
            return (Integer) rawLight.invoke(w, p.toImmutable(), type);
        } catch (ReflectiveOperationException e) {
            throw new IllegalStateException(e);
        }
    }

    /** Core's client engine queue, or -1 (no engine: vanilla or Alfheim light at once). */
    private static int clientQueued() {
        try {
            return (Integer) Class.forName("com.exiledradio.backportcore.light.LightEngine").getMethod("clientQueued").invoke(null);
        } catch (ReflectiveOperationException | LinkageError e) {
            return -1;
        }
    }

    private static String engineStats() {
        try {
            return (String) Class.forName("com.exiledradio.backportcore.light.LightEngine").getMethod("allStats").invoke(null);
        } catch (ReflectiveOperationException | LinkageError e) {
            return "no Core light engine";
        }
    }

    private void startTiming(String name) {
        this.phase = name;
        this.frames.clear();
        this.lastFrame = 0;
        this.timing = true;
    }

    private void stopTiming() {
        this.timing = false;
        long[] f = new long[this.frames.size()];
        long sum = 0;
        for (int i = 0; i < f.length; i++) {
            f[i] = this.frames.get(i);
            sum += f[i];
        }
        Arrays.sort(f);
        if (f.length == 0) {
            LOGGER.info("LIGHTSCENES frames {} n=0", this.phase);
            return;
        }
        LOGGER.info(String.format("LIGHTSCENES frames %s n=%d avg=%.2f p50=%.2f p95=%.2f p99=%.2f max=%.2f fps=%.1f",
                this.phase, f.length, sum / 1e6 / f.length, f[f.length / 2] / 1e6, f[(int) (f.length * 0.95)] / 1e6,
                f[(int) (f.length * 0.99)] / 1e6, f[f.length - 1] / 1e6, f.length / (sum / 1e9)));
    }
}
