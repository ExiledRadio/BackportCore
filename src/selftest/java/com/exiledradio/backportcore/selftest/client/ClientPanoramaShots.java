package com.exiledradio.backportcore.selftest.client;

import com.exiledradio.backportcore.BackportCore;
import com.exiledradio.backportcore.presentation.PanoramaChoice;
import com.exiledradio.backportcore.selftest.SelfTestRunner;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiMainMenu;
import net.minecraft.world.GameType;
import net.minecraft.world.WorldSettings;
import net.minecraft.world.WorldType;
import net.minecraftforge.client.ClientCommandHandler;
import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.fml.common.eventhandler.SubscribeEvent;
import net.minecraftforge.fml.common.gameevent.TickEvent;
import net.minecraftforge.fml.relauncher.Side;
import net.minecraftforge.fml.relauncher.SideOnly;

import javax.imageio.ImageIO;
import java.awt.image.BufferedImage;
import java.io.File;

import static com.exiledradio.backportcore.selftest.SelfTestRunner.check;

/**
 * Dev only, environment variable {@code BACKPORTCORE_PANORAMA=1} with {@code runClient -Pselftest=all}: opens a creative
 * world, runs {@code /panorama 512} and checks the six faces: all saved, square, and each seam's two edges alike (the
 * four sides in a ring, the top and bottom against the front). Logs {@code PANORAMA SELFTEST DONE pass=N fail=M} and
 * closes the game; the faces stay in {@code config/backportcore/panorama/} to look at.
 */
@SideOnly(Side.CLIENT)
public final class ClientPanoramaShots {

    private static final String WORLD = "selftest-panorama";
    private static final int SIZE = 512;
    /** Seam i is between face i and face i + 1: the diagonal it looks along, from yaw 0 (south) turning right. */
    private static final int[][] SEAMS = {{-1, 1}, {-1, -1}, {1, -1}, {1, 1}};
    /** Red, blue, lime, yellow. */
    private static final int[] WOOL = {14, 11, 5, 4};
    private static final int[] RGB = {0xA12722, 0x35399D, 0x70B919, 0xF9C627};

    private int stage;
    private int ticks;
    private long started;

    public static boolean active() {
        return System.getenv("BACKPORTCORE_PANORAMA") != null;
    }

    public static void register() {
        MinecraftForge.EVENT_BUS.register(new ClientPanoramaShots());
    }

    @SubscribeEvent
    public void onTick(TickEvent.ClientTickEvent event) {
        if (event.phase != TickEvent.Phase.END) {
            return;
        }
        Minecraft mc = Minecraft.getMinecraft();
        if (mc.inGameHasFocus) {
            // The mouse turns the view: let it go.
            mc.setIngameNotInFocus();
        }
        switch (this.stage) {
            case 0:
                if (mc.currentScreen instanceof GuiMainMenu && mc.world == null) {
                    WorldSettings settings = new WorldSettings(20261129L, GameType.CREATIVE, true, false, WorldType.FLAT);
                    settings.enableCommands();
                    mc.launchIntegratedServer(WORLD, WORLD, settings);
                    this.stage = 1;
                }
                break;
            case 1:
                if (mc.player != null && mc.world != null && mc.currentScreen == null) {
                    java.util.List<String> cmds = new java.util.ArrayList<String>();
                    cmds.add("time set 6000");
                    cmds.add("weather clear");
                    cmds.add("tp " + mc.player.getName() + " 0.5 10 0.5 0 0");
                    net.minecraft.server.MinecraftServer server = mc.getIntegratedServer();
                    server.addScheduledTask(() -> {
                        for (String c : cmds) {
                            server.getCommandManager().executeCommand(server, c);
                        }
                        // A pillar on each seam's diagonal, 3 and 12 blocks out: each must show on both edges of its seam.
                        net.minecraft.world.World world = server.getWorld(0);
                        for (int i = 0; i < 4; i++) {
                            net.minecraft.block.state.IBlockState wool = net.minecraft.init.Blocks.WOOL.getDefaultState()
                                    .withProperty(net.minecraft.block.BlockColored.COLOR, net.minecraft.item.EnumDyeColor.byMetadata(WOOL[i]));
                            for (int r : new int[] {3, 12}) {
                                for (int y = 4; y <= 30; y++) {
                                    world.setBlockState(new net.minecraft.util.math.BlockPos(SEAMS[i][0] * r, y, SEAMS[i][1] * r), wool);
                                }
                            }
                        }
                        // A white stripe on the ground straight ahead, across the front's crease with the bottom.
                        for (int z = 1; z <= 14; z++) {
                            world.setBlockState(new net.minecraft.util.math.BlockPos(0, 3, z), net.minecraft.init.Blocks.WOOL.getDefaultState());
                        }
                    });
                    this.ticks = 0;
                    this.stage = 2;
                }
                break;
            case 2:
                // Let the chunks around the spawn load and build.
                if (++this.ticks >= 200) {
                    for (int i = 0; i < 6; i++) {
                        new File(PanoramaChoice.folder(), "panorama_" + i + ".png").delete();
                    }
                    this.started = System.currentTimeMillis();
                    mc.player.rotationYaw = 0.0F;
                    mc.player.rotationPitch = 0.0F;
                    ClientCommandHandler.instance.executeCommand(mc.player, "/panorama " + SIZE);
                    this.ticks = 0;
                    this.stage = 3;
                }
                break;
            case 3:
                // Each face is held over a few frames now: wait for all six (at most 60 s).
                if (++this.ticks >= 20 && (!com.exiledradio.backportcore.presentation.client.PanoramaCapture.busy() || this.ticks >= 1200)) {
                    verify(mc);
                    // Back to the title screen, which reads the new faces from the folder.
                    mc.world.sendQuittingDisconnectingPacket();
                    mc.loadWorld(null);
                    mc.displayGuiScreen(new GuiMainMenu());
                    this.ticks = 0;
                    this.stage = 4;
                }
                break;
            case 4:
                if (++this.ticks >= 60) {
                    com.exiledradio.backportcore.presentation.PanoramaChoice choice =
                            com.exiledradio.backportcore.presentation.client.PanoramaRenderer.choice();
                    check("panorama: the title screen shows the captured faces", choice.custom
                            && com.exiledradio.backportcore.presentation.client.PanoramaRenderer.faces()[0].getPath().startsWith("dynamic/custom_panorama"), choice);
                    try {
                        File shot = new File(mc.gameDir, "screenshots/panorama-title.png");
                        shot.getParentFile().mkdirs();
                        ImageIO.write(net.minecraft.util.ScreenShotHelper.createScreenshot(mc.displayWidth, mc.displayHeight, mc.getFramebuffer()), "png", shot);
                    } catch (Exception e) {
                        BackportCore.LOGGER.warn("panorama selftest: no title screenshot", e);
                    }
                    BackportCore.LOGGER.info("PANORAMA SELFTEST DONE pass={} fail={}", SelfTestRunner.pass, SelfTestRunner.fail);
                    this.stage = 5;
                    mc.shutdown();
                }
                break;
            default:
                break;
        }
    }

    private void verify(Minecraft mc) {
        BufferedImage[] faces = new BufferedImage[6];
        File dir = PanoramaChoice.folder();
        for (int i = 0; i < 6; i++) {
            File f = new File(dir, "panorama_" + i + ".png");
            try {
                faces[i] = f.isFile() && f.lastModified() >= this.started - 2000L ? ImageIO.read(f) : null;
            } catch (Exception e) {
                faces[i] = null;
            }
            check("panorama: face " + i + " saved at " + SIZE + " by " + SIZE, faces[i] != null && faces[i].getWidth() == SIZE
                    && faces[i].getHeight() == SIZE, faces[i] == null ? f + " missing" : faces[i].getWidth() + "x" + faces[i].getHeight());
        }
        for (BufferedImage face : faces) {
            if (face == null) {
                return;
            }
        }
        check("panorama: the view was put back", mc.player.rotationPitch == 0.0F && mc.player.rotationYaw == 0.0F,
                mc.player.rotationYaw + " " + mc.player.rotationPitch);
        check("panorama: the window size was put back", mc.displayWidth == mc.getFramebuffer().framebufferWidth,
                mc.displayWidth + " vs " + mc.getFramebuffer().framebufferWidth);
        for (int i = 0; i < 4; i++) {
            int next = (i + 1) % 4;
            double left = share(faces[i], SIZE - 2, RGB[i]);
            double right = share(faces[next], 0, RGB[i]);
            check("panorama: seam " + i + "'s pillar shows on face " + i + "'s right edge and face " + next + "'s left",
                    left > 0.3 && right > 0.3, String.format("%.2f / %.2f", left, right));
        }
        // The near pillar's inner edge, where a 90 degree camera at the eye puts it: the block from 2.5 to 3.5 across and
        // 2.5 to 3.5 ahead of the eye (x and z + 0.5) has its inner edge at 2.5 / 3.5 of the way to the face's edge. A
        // camera 0.05 behind the eye (first person's) puts it 2.6 pixels further in.
        double expected = (1.0 + 2.5 / 3.5) / 2.0 * SIZE;
        for (int i = 0; i < 4; i++) {
            int next = (i + 1) % 4;
            double right = innerEdge(faces[i], RGB[i], true);
            double left = innerEdge(faces[next], RGB[i], false);
            check("panorama: seam " + i + "'s near pillar starts where a camera at the eye sees it, on both faces",
                    Math.abs(right - expected) < 1.3 && Math.abs(left - expected) < 1.3,
                    String.format("%.2f / %.2f, expected %.2f", right, left, expected));
        }
        double top = diff(row(faces[4], SIZE - 1), row(faces[0], 0));
        check("panorama: the top's bottom edge meets the front's top", top < 6.0, String.format("%.1f", top));
        int[] front = extent(row(faces[0], SIZE - 1));
        int[] down = extent(row(faces[5], 0));
        check("panorama: the stripe crosses the front's bottom edge and the bottom's top edge in the same place",
                front[1] > front[0] && Math.abs(front[0] - down[0]) <= 3 && Math.abs(front[1] - down[1]) <= 3,
                front[0] + "-" + front[1] + " / " + down[0] + "-" + down[1]);
    }

    /**
     * @return where the pillar of this color reaching the face's right (or left) edge stops, in pixels from the face's
     *     left edge (or right edge, mirrored), averaged over rows just above the horizon (below it, grass passes for lime wool)
     */
    private static double innerEdge(BufferedImage image, int rgb, boolean fromRight) {
        double sum = 0;
        int rows = 0;
        for (int y = SIZE / 2 - 60; y <= SIZE / 2 - 4; y++) {
            int run = 0;
            while (run < SIZE / 2 && close(image.getRGB(fromRight ? SIZE - 1 - run : run, y), rgb)) {
                run++;
            }
            if (run > 0 && run < SIZE / 2) {
                sum += SIZE - run;
                rows++;
            }
        }
        return rows == 0 ? -1 : sum / rows;
    }

    /** @return the share of the pixels in columns x and x + 1 close to the wool color (shading allowed) */
    private static double share(BufferedImage image, int x, int rgb) {
        int hits = 0;
        int all = 0;
        for (int c = x; c < x + 2; c++) {
            for (int y = 0; y < image.getHeight(); y++) {
                all++;
                if (close(image.getRGB(c, y), rgb)) {
                    hits++;
                }
            }
        }
        return hits / (double) all;
    }

    /** @return true when the pixel is the color at some brightness (block faces are shaded 50 to 100%) */
    private static boolean close(int pixel, int rgb) {
        double[] p = {(pixel >> 16) & 255, (pixel >> 8) & 255, pixel & 255};
        double[] w = {(rgb >> 16) & 255, (rgb >> 8) & 255, rgb & 255};
        double k = (p[0] * w[0] + p[1] * w[1] + p[2] * w[2]) / (w[0] * w[0] + w[1] * w[1] + w[2] * w[2]);
        if (k < 0.35 || k > 1.3) {
            return false;
        }
        double e = 0;
        for (int i = 0; i < 3; i++) {
            e += Math.abs(p[i] - w[i] * k);
        }
        return e < 75;
    }

    private static int[] column(BufferedImage image, int x) {
        int[] out = new int[image.getHeight()];
        for (int y = 0; y < out.length; y++) {
            out[y] = image.getRGB(x, y);
        }
        return out;
    }

    private static int[] row(BufferedImage image, int y) {
        int[] out = new int[image.getWidth()];
        for (int x = 0; x < out.length; x++) {
            out[x] = image.getRGB(x, y);
        }
        return out;
    }

    /** @return the first and last pixel of the line that is near white, or {0, -1} */
    private static int[] extent(int[] line) {
        int first = -1;
        int last = -1;
        for (int i = 0; i < line.length; i++) {
            int r = (line[i] >> 16) & 255;
            int g = (line[i] >> 8) & 255;
            int b = line[i] & 255;
            if (Math.min(r, Math.min(g, b)) > 150 && Math.max(r, Math.max(g, b)) - Math.min(r, Math.min(g, b)) < 40) {
                if (first < 0) {
                    first = i;
                }
                last = i;
            }
        }
        return first < 0 ? new int[] {0, -1} : new int[] {first, last};
    }

    /** @return the line in averages of {@code n} pixels each */
    private static int[] average(int[] line, int n) {
        int[] out = new int[line.length / n];
        for (int i = 0; i < out.length; i++) {
            int r = 0;
            int g = 0;
            int b = 0;
            for (int j = i * n; j < (i + 1) * n; j++) {
                r += (line[j] >> 16) & 255;
                g += (line[j] >> 8) & 255;
                b += line[j] & 255;
            }
            out[i] = (r / n) << 16 | (g / n) << 8 | (b / n);
        }
        return out;
    }

    /** @return the mean difference per channel (0 to 255) of two lines of pixels */
    private static double diff(int[] a, int[] b) {
        long sum = 0;
        for (int i = 0; i < a.length; i++) {
            for (int shift = 0; shift <= 16; shift += 8) {
                sum += Math.abs(((a[i] >> shift) & 255) - ((b[i] >> shift) & 255));
            }
        }
        return sum / (a.length * 3.0);
    }
}
