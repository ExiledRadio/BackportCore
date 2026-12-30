package com.exiledradio.backportcore.presentation.client.start;

import com.exiledradio.backportcore.presentation.GameVersion;

import net.minecraftforge.fml.client.SplashProgress;
import org.lwjgl.BufferUtils;
import org.lwjgl.opengl.GL11;
import org.lwjgl.opengl.GL12;

import java.awt.Color;
import java.awt.image.BufferedImage;
import java.io.BufferedReader;
import java.io.FileNotFoundException;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.lang.management.ManagementFactory;
import java.nio.ByteBuffer;
import java.nio.IntBuffer;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Locale;
import javax.imageio.ImageIO;

/**
 * Draws the start as each version's Forge does ({@link StartEra}), over the whole window, with plain OpenGL 1.1: Forge's
 * splash thread has a context of its own, so neither the texture manager nor GlStateManager may be used here. Places,
 * sizes and colors are those of Forge's {@code EarlyLoaderGUI} (1.14 to 1.16) and {@code earlydisplay} (1.20.1 on) and of
 * the game's {@code LoadingOverlay}; the code is Core's own.
 */
final class StartDrawer {

    /** Forge's loading window is laid out at this size, then fitted into the real one. */
    private static final int WIDTH = 854;
    private static final int HEIGHT = 480;
    private static final int BAR_WIDTH = 400;
    private static final int BAR_HEIGHT = 20;
    private static final int RED = 0xEF323D;
    private static final int ANVIL = 128;
    private static final int ANVIL_FRAMES = 32;
    private static final String TEXTURES = "/assets/backportcore/textures/gui/start/";

    private int font;
    private int anvil;
    private int logo;
    private int smallLogo;
    private String logoPath;
    /** For each printable character: advance, x0, y0, x1, y1, and its place in the 256 by 128 texture. */
    private int[][] glyphs;
    private int lineHeight;
    private int descent;

    private float shownProgress;
    private long memoryAt;
    private float memory;
    private String windowMemory = "";
    private String textMemory = "";

    // ---- Motion for pictures that come unevenly (MainThreadStart) ----

    private static final int EASED = 3;
    private boolean eased;
    private long motionAt;
    private long anvilTime;
    private float toward;
    private final float[] easedPart = new float[EASED];
    private final String[] easedTitle = new String[EASED];

    void ease() {
        this.eased = true;
    }

    private void motion(long now) {
        // After a long gap the anvil goes on from where it was, one picture further.
        long passed = Math.max(0L, Math.min(50L, now - this.motionAt));
        this.motionAt = now;
        this.anvilTime += passed;
        this.toward = 1F - (float) Math.exp(-passed / 90.0);
    }

    /** @return the bar's filling on its way to {@code part}; a bar with a new title starts where it is */
    private float eased(int bar, String title, float part) {
        if (!this.eased) {
            return part;
        }
        if (!title.equals(this.easedTitle[bar]) || part < this.easedPart[bar]) {
            this.easedTitle[bar] = title;
            this.easedPart[bar] = part;
        }
        return this.easedPart[bar] += (part - this.easedPart[bar]) * this.toward;
    }

    /** Everything the later pictures need, so none of them has to read a file. */
    private void loadAll(GameVersion version) throws IOException {
        loadFont();
        loadLogo(version, true);
        loadLogo(version, false);
    }

    // ---- Whether a picture is in the window (MainThreadStart) ----

    private static final int[] MARKS = {0xFF00FF, 0x00FF00, 0x0000FF, 0xFFFF00, 0x00FFFF};
    private static final int RELOADS = 5;
    private final ByteBuffer pixel = BufferUtils.createByteBuffer(64);
    private int mark;
    private int reloads;
    private int ground = RED;
    /** A place of the logo that is white all around, and an empty one, as parts of its left half; null for a logo without them. */
    private float[] solid;
    private float[] empty;
    /** Where the logo's left half is in the last picture, in pixels from the upper left: x, y, width, height; null without it. */
    private double[] logoBox;
    /** This picture had to make textures. */
    private static boolean made;

    /**
     * Draws a mark into the lower left corner after all else, another color each time, and reads it back. Then the corner
     * is covered again. Textures made for a picture that did not arrive did not arrive either, and stay white: they are made
     * anew for the next one, and so are those of a logo that does not look like one.
     *
     * @return whether what was drawn is in the window
     */
    boolean arrived(int w, int h) {
        this.mark = (this.mark + 1) % MARKS.length;
        GL11.glViewport(0, 0, w, h);
        ortho(w, h);
        fill(0, h - 4, 4, h, MARKS[this.mark], 1F);
        if (!near(read(1, 1), MARKS[this.mark])) {
            if (made) {
                forget();
            }
            return false;
        }
        if (this.logoBox != null) {
            if (shows(this.solid, 0xFFFFFF, w, h) && shows(this.empty, this.ground, w, h)) {
                this.reloads = 0;
            } else if (this.reloads < RELOADS) {
                this.reloads++;
                forget();
            }
        }
        fill(0, h - 4, 4, h, this.ground, 1F);
        return true;
    }

    /** The next picture makes its textures again. They are not deleted: the names may be another's by now. */
    private void forget() {
        this.logo = this.smallLogo = this.font = this.anvil = 0;
        this.glyphs = null;
        this.logoPath = null;
    }

    private boolean shows(float[] place, int rgb, int w, int h) {
        int x = (int) (this.logoBox[0] + place[0] * this.logoBox[2]);
        int y = h - 1 - (int) (this.logoBox[1] + place[1] * this.logoBox[3]);
        return x < 0 || y < 0 || x >= w || y >= h || near(read(x, y), rgb);
    }

    private int read(int x, int y) {
        this.pixel.clear();
        GL11.glReadPixels(x, y, 1, 1, GL11.GL_RGBA, GL11.GL_UNSIGNED_BYTE, this.pixel);
        return (this.pixel.get(0) & 255) << 16 | (this.pixel.get(1) & 255) << 8 | this.pixel.get(2) & 255;
    }

    /** A phone's window may keep fewer shades than were drawn. */
    static boolean near(int a, int b) {
        for (int c = 0; c < 24; c += 8) {
            if (Math.abs((a >> c & 255) - (b >> c & 255)) > 40) {
                return false;
            }
        }
        return true;
    }

    /** @return a place in the left half (the upper one of the file) with only the logo's white around it, or nothing at all, in parts of that half */
    static float[] place(BufferedImage img, boolean white) {
        int w = img.getWidth();
        int h = img.getHeight() / 2;
        int r = Math.max(1, w / 100);
        for (int y = r; y < h - r; y += r) {
            next:
            for (int x = r; x < w - r; x += r) {
                for (int i = -r; i <= r; i++) {
                    for (int j = -r; j <= r; j++) {
                        int argb = img.getRGB(x + i, y + j);
                        if (white ? argb >>> 24 < 250 || !near(argb, 0xFFFFFF) : argb >>> 24 > 5) {
                            continue next;
                        }
                    }
                }
                return new float[] {(x + 0.5F) / w, (y + 0.5F) / h};
            }
        }
        return null;
    }

    /** The logo's left half was drawn into this part of the window, in pixels from the upper left. */
    private void logoAt(double x, double y, double width, double height) {
        if (this.solid != null && this.empty != null) {
            this.logoBox = new double[] {x, y, width, height};
        }
    }

    // ---- What a version shows ----

    /** The start itself, while the mods and the game load. */
    void start(StartEra era, GameVersion version, boolean dark, int w, int h, int guiScale, StartProgress p, String forge, long now)
            throws IOException {
        boolean game = p.game();
        this.logoBox = null;
        made = false;
        if (this.eased) {
            motion(now);
            loadAll(version);
        }
        switch (era) {
            case MOJANG_1_13:
                mojang(era, version, false, w, h, scale(w, h, guiScale), -1F);
                break;
            case TEXT_1_14:
            case TEXT_1_16:
                if (game) {
                    mojang(era, version, false, w, h, scale(w, h, guiScale), p.gamePart());
                } else {
                    background(era, false, w, h, 1F);
                }
                text(era, w, h, scale(w, h, game ? guiScale : 0), p, now);
                break;
            case MOJANG_1_17:
                mojang(era, version, dark, w, h, scale(w, h, guiScale), p.whole());
                break;
            case WINDOW_1_20:
                window(version, dark, w, h, p, forge, game, now, 1F);
                break;
            case WINDOW_1_21_5:
                if (game) {
                    mojang(era, version, dark, w, h, scale(w, h, guiScale), p.gamePart());
                } else {
                    window(version, dark, w, h, p, forge, false, now, 1F);
                }
                break;
            default:
                break;
        }
    }

    // ---- 1.20.1's window ----

    private long logoSince = -1L;

    /** @param fade 1 while it covers the screen, down to 0 as the title screen shows */
    void window(GameVersion version, boolean dark, int w, int h, StartProgress p, String forge, boolean withLogo, long now, float fade)
            throws IOException {
        loadFont();
        background(StartEra.WINDOW_1_20, dark, w, h, fade);
        float scale = Math.min((float) w / WIDTH, (float) h / HEIGHT);
        int left = Math.max(0, (int) (w * 0.5F - scale * WIDTH / 2F));
        int top = Math.max(0, (int) (h * 0.5F - scale * HEIGHT / 2F));
        int right = Math.min(w, (int) (w * 0.5F + scale * WIDTH / 2F));
        int bottom = Math.min(h, (int) (h * 0.5F + scale * HEIGHT / 2F));
        GL11.glViewport(left, h - bottom, Math.max(1, right - left), Math.max(1, bottom - top));
        ortho(WIDTH, HEIGHT);
        int white = 0xFFFFFF;

        // The anvil, 20 pictures a second.
        if (this.anvil == 0) {
            this.anvil = upload(image(TEXTURES + "forge_anvil.png"), false);
        }
        float frame = (this.eased ? this.anvilTime : now) / 50L % ANVIL_FRAMES;
        int base = HEIGHT - this.descent - this.lineHeight;
        texture(this.anvil, WIDTH - ANVIL, base - ANVIL, WIDTH, base, 0F, frame / ANVIL_FRAMES, 1F, (frame + 1F) / ANVIL_FRAMES, white, fade);

        // The log: the last two lines, the older one above and fainter.
        List<StartProgress.Line> lines = p.lines();
        int shown = 0;
        for (int i = 0; i < Math.min(2, lines.size()); i++) {
            shown += age(lines.get(i), i, now) < 0.01F ? 0 : 1;
        }
        int room = (WIDTH - 10 - width(forge) - 10) / width(" ") - 2;
        int y = HEIGHT - shown * this.lineHeight + this.descent - 10;
        for (int i = Math.min(2, lines.size()) - 1; i >= 0; i--) {
            float a = age(lines.get(i), i, now);
            if (a >= 0.01F) {
                // Forge lets a long line run under the version.
                string(StartProgress.ascii(lines.get(i).text, room), 10, y, white, a * fade);
                y += this.lineHeight;
            }
        }
        string(forge, WIDTH - width(forge) - 10, HEIGHT - this.lineHeight + this.descent - 10, white, fade);

        readMemory(now);
        // Forge writes the color's bytes in the other order, so a full memory is blue, not red.
        int rgb = memoryColor();
        int x = (WIDTH - BAR_WIDTH) / 2;
        bar(x, 10, eased(2, "", this.memory), (rgb & 255) << 16 | rgb & 0xFF00 | rgb >> 16 & 255, 1F, fade);
        string(this.windowMemory, WIDTH / 2 - width(this.windowMemory) / 2, 10 + 18, white, fade);

        StartProgress.Bar current = p.current();
        int row = 0;
        if (current != null && !(withLogo && "Loading".equals(current.title))) {
            progress(row++, StartProgress.ascii(current.title, 34), eased(0, current.title, current.part()), fade);
        }
        if (withLogo) {
            progress(row, "Minecraft Progress", eased(1, "", p.gamePart()), fade);
            if (this.logoSince < 0L) {
                this.logoSince = now;
            }
            loadLogo(version, true);
            texture(this.smallLogo, (WIDTH - 512) / 2, 96, (WIDTH + 512) / 2, 96 + 128, 0F, 0F, 1F, 1F, white,
                    Math.min((now - this.logoSince) / 50L * 10L, 255L) / 255F * fade);
            if (now - this.logoSince > 1500L && fade >= 1F) {
                logoAt(left + (WIDTH - 512) / 2 * scale, top + 96 * scale, 256 * scale, 128 * scale);
            }
        }
        GL11.glViewport(0, 0, w, h);
    }

    /** Forge's age of a line of the log: full for a while, then fainter; the later in the list the sooner. */
    private static float age(StartProgress.Line line, int index, long now) {
        return clamp((4000F - (now - line.time) - (index - 4) * 1000F) / 5000F);
    }

    private void progress(int row, String label, float part, float fade) {
        float alpha = row == 0 ? 1F : 127F / 255F;
        int y = 250 + row * (this.lineHeight - this.descent + BAR_HEIGHT);
        int x = (WIDTH - BAR_WIDTH) / 2;
        string(label, x, y, 0xFFFFFF, alpha * fade);
        bar(x, y + this.lineHeight - this.descent, part, 0xFFFFFF, alpha, fade);
    }

    /** A white outline two wide, a gap two wide, the filling. */
    private static void bar(int x, int y, float part, int color, float alpha, float fade) {
        int right = x + BAR_WIDTH + 8;
        int bottom = y + BAR_HEIGHT;
        float a = alpha * fade;
        fill(x, y, right, y + 2, 0xFFFFFF, a);
        fill(x, bottom - 2, right, bottom, 0xFFFFFF, a);
        fill(x, y + 2, x + 2, bottom - 2, 0xFFFFFF, a);
        fill(right - 2, y + 2, right, bottom - 2, 0xFFFFFF, a);
        fill(x + 4, y + 4, x + 4 + (int) (clamp(part) * BAR_WIDTH), bottom - 4, color, a);
    }

    // ---- 1.14 to 1.16's text ----

    void text(StartEra era, int w, int h, int scale, StartProgress p, long now) {
        int gh = ceil(h, scale);
        GL11.glViewport(0, 0, w, h);
        ortho((double) w / scale, (double) h / scale);
        List<StartProgress.Line> lines = p.lines();
        for (int i = 0; i < lines.size(); i++) {
            // From 1.15 the newest line stays.
            float a = i == 0 && era == StartEra.TEXT_1_16 ? 1F : age(lines.get(i), i, now);
            if (a >= 0.01F) {
                color(0x00007F, a);
                EasyFont.draw(lines.get(i).text, 10, ((gh - 15) / 10 - i + 1) * 10);
            }
        }
        readMemory(now);
        color(memoryColor(), 1F);
        EasyFont.draw(this.textMemory, 10, 10);
    }

    // ---- The game's own loading screen ----

    /** @param part how full the bar is, or below 0 for a version without one */
    private void mojang(StartEra era, GameVersion version, boolean dark, int w, int h, int scale, float part) throws IOException {
        background(era, dark, w, h, 1F);
        ortho((double) w / scale, (double) h / scale);
        loadLogo(version, false);
        int gw = ceil(w, scale);
        int gh = ceil(h, scale);
        // LoadingOverlay's bar runs after the real progress.
        this.shownProgress = clamp(this.shownProgress * 0.95F + Math.max(0F, part) * 0.05F);
        if (era == StartEra.MOJANG_1_13 || era == StartEra.TEXT_1_14) {
            int x = (gw - 256) / 2;
            int y = (gh - 256) / 2;
            texture(this.logo, x, y, x + 256, y + 256, 0F, 0F, 1F, 1F, 0xFFFFFF, 1F);
            if (part >= 0F) {
                int x1 = gw / 2 - 150;
                int x2 = gw / 2 + 150;
                int y1 = gh / 4 * 3;
                fill(x1 - 1, y1 - 1, x2 + 1, y1 + 11, 0x000000, 1F);
                fill(x1, y1, x2, y1 + 10, 0xFFFFFF, 1F);
                fill(x1 + 1, y1 + 1, x1 + (int) Math.ceil((x2 - x1 - 2) * this.shownProgress), y1 + 9, 0xE22837, 1F);
            }
            return;
        }
        double unit = Math.min(gw * 0.75, gh) * 0.25;
        int half = (int) (unit * 2.0);
        int cx = (int) (gw * 0.5);
        int top = (int) (gh * 0.5) - (int) (unit * 0.5);
        GL11.glBlendFunc(GL11.GL_SRC_ALPHA, GL11.GL_ONE);
        float in = 0.0625F / 120F;
        texture(this.logo, cx - half, top, cx, top + (int) unit, -in, 0F, 1F - in, 0.5F, 0xFFFFFF, 1F);
        texture(this.logo, cx, top, cx + half, top + (int) unit, in, 0.5F, 1F + in, 1F, 0xFFFFFF, 1F);
        logoAt((cx - half + in * half) * (double) scale, top * (double) scale, half * (double) scale, (int) unit * (double) scale);
        GL11.glBlendFunc(GL11.GL_SRC_ALPHA, GL11.GL_ONE_MINUS_SRC_ALPHA);
        int x1 = gw / 2 - half;
        int x2 = gw / 2 + half;
        int y1 = (int) (gh * 0.8325) - 5;
        int y2 = y1 + 10;
        fill(x1 + 1, y1, x2 - 1, y1 + 1, 0xFFFFFF, 1F);
        fill(x1 + 1, y2 - 1, x2 - 1, y2, 0xFFFFFF, 1F);
        fill(x1, y1, x1 + 1, y2, 0xFFFFFF, 1F);
        fill(x2 - 1, y1, x2, y2, 0xFFFFFF, 1F);
        int end = x1 + (int) Math.ceil((x2 - x1 - 2) * this.shownProgress);
        if (end > x1 + 2) {
            fill(x1 + 2, y1 + 2, end, y2 - 2, 0xFFFFFF, 1F);
        }
    }

    // ---- Pieces ----

    private void background(StartEra era, boolean dark, int w, int h, float fade) {
        GL11.glViewport(0, 0, w, h);
        ortho(w, h);
        boolean white = era == StartEra.MOJANG_1_13 || era == StartEra.TEXT_1_14;
        this.ground = white ? 0xFFFFFF : dark ? 0x000000 : RED;
        fill(0, 0, w, h, this.ground, fade);
    }

    private static void ortho(double w, double h) {
        GL11.glMatrixMode(GL11.GL_PROJECTION);
        GL11.glLoadIdentity();
        GL11.glOrtho(0.0, w, h, 0.0, -1.0, 1.0);
        GL11.glMatrixMode(GL11.GL_MODELVIEW);
        GL11.glLoadIdentity();
    }

    /** The game's GUI scale for a setting (0: as large as fits). */
    static int scale(int w, int h, int setting) {
        int s = 1;
        while (s != setting && w / (s + 1) >= 320 && h / (s + 1) >= 240) {
            s++;
        }
        return s;
    }

    private static int ceil(int size, int scale) {
        return (size + scale - 1) / scale;
    }

    private static float clamp(float f) {
        return f < 0F ? 0F : f > 1F ? 1F : f;
    }

    private static void color(int rgb, float alpha) {
        GL11.glColor4f((rgb >> 16 & 255) / 255F, (rgb >> 8 & 255) / 255F, (rgb & 255) / 255F, alpha);
    }

    private static void fill(int x1, int y1, int x2, int y2, int rgb, float alpha) {
        color(rgb, alpha);
        GL11.glBegin(GL11.GL_QUADS);
        GL11.glVertex2f(x1, y1);
        GL11.glVertex2f(x1, y2);
        GL11.glVertex2f(x2, y2);
        GL11.glVertex2f(x2, y1);
        GL11.glEnd();
    }

    private static void texture(int name, int x1, int y1, int x2, int y2, float u1, float v1, float u2, float v2, int rgb, float alpha) {
        GL11.glEnable(GL11.GL_TEXTURE_2D);
        GL11.glBindTexture(GL11.GL_TEXTURE_2D, name);
        color(rgb, alpha);
        GL11.glBegin(GL11.GL_QUADS);
        corners(x1, y1, x2, y2, u1, v1, u2, v2);
        GL11.glEnd();
        GL11.glDisable(GL11.GL_TEXTURE_2D);
    }

    private static void corners(float x1, float y1, float x2, float y2, float u1, float v1, float u2, float v2) {
        GL11.glTexCoord2f(u1, v1);
        GL11.glVertex2f(x1, y1);
        GL11.glTexCoord2f(u1, v2);
        GL11.glVertex2f(x1, y2);
        GL11.glTexCoord2f(u2, v2);
        GL11.glVertex2f(x2, y2);
        GL11.glTexCoord2f(u2, v1);
        GL11.glVertex2f(x2, y1);
    }

    private int width(String text) {
        int n = 0;
        for (int i = 0; i < text.length(); i++) {
            n += glyph(text.charAt(i))[0];
        }
        return n;
    }

    private int[] glyph(char c) {
        return this.glyphs[c >= 32 && c < 127 ? c - 32 : 0];
    }

    private void string(String text, int x, int y, int rgb, float alpha) {
        GL11.glEnable(GL11.GL_TEXTURE_2D);
        GL11.glBindTexture(GL11.GL_TEXTURE_2D, this.font);
        color(rgb, alpha);
        GL11.glBegin(GL11.GL_QUADS);
        for (int i = 0; i < text.length(); i++) {
            int[] g = glyph(text.charAt(i));
            if (text.charAt(i) != ' ') {
                corners(x + g[1], y + g[2], x + g[3], y + g[4], g[5] / 256F, g[6] / 128F, g[7] / 256F, g[8] / 128F);
            }
            x += g[0];
        }
        GL11.glEnd();
        GL11.glDisable(GL11.GL_TEXTURE_2D);
    }

    private void readMemory(long now) {
        if (now - this.memoryAt < 500L && !this.windowMemory.isEmpty()) {
            return;
        }
        this.memoryAt = now;
        Runtime r = Runtime.getRuntime();
        long max = r.maxMemory();
        long used = r.totalMemory() - r.freeMemory();
        this.memory = (float) used / max;
        this.windowMemory = String.format(Locale.ROOT, "Memory: %d/%dMB (%.1f%%)", used >>> 20, max >>> 20, this.memory * 100F);
        this.textMemory = String.format(Locale.ROOT, "Memory Heap: %d / %d MB (%.1f%%)  OffHeap: %d MB", used >> 20, max >> 20,
                this.memory * 100F, ManagementFactory.getMemoryMXBean().getNonHeapMemoryUsage().getUsed() >> 20);
    }

    /** Green while there is room, through yellow, to red; half as bright as it could be. */
    private int memoryColor() {
        return Color.HSBtoRGB((1F - (float) Math.pow(clamp(this.memory), 1.5)) / 3F, 1F, 0.5F) & 0xFFFFFF;
    }

    // ---- Textures ----

    private void loadFont() throws IOException {
        if (this.glyphs != null) {
            return;
        }
        int[][] all = new int[95][];
        try (BufferedReader r = new BufferedReader(new InputStreamReader(open(TEXTURES + "monocraft.txt"), StandardCharsets.US_ASCII))) {
            int[] head = numbers(r.readLine());
            this.lineHeight = head[0];
            this.descent = head[1];
            for (int i = 0; i < all.length; i++) {
                all[i] = numbers(r.readLine());
            }
        }
        this.font = upload(image(TEXTURES + "monocraft.png"), false);
        this.glyphs = all;
    }

    private static int[] numbers(String line) throws IOException {
        if (line == null) {
            throw new IOException("monocraft.txt is cut short");
        }
        String[] parts = line.trim().split(" ");
        int[] out = new int[parts.length];
        for (int i = 0; i < out.length; i++) {
            out[i] = Integer.parseInt(parts[i]);
        }
        return out;
    }

    /** The logo that Core's look of that version has, or the game's own before 1.14. */
    static String logoOf(GameVersion v) {
        String look = v.isAtLeast("1.21.11") ? "1.21.11" : v.isAtLeast("1.19") ? "1.19" : v.isAtLeast("1.16") ? "1.16" : null;
        if (look != null) {
            return "/assets/backportcore/look/" + look + "/textures/gui/title/mojangstudios.png";
        }
        return v.isAtLeast("1.14") ? "/assets/backportcore/look/1.14/textures/gui/title/mojang.png"
                : "/assets/minecraft/textures/gui/title/mojang.png";
    }

    private void loadLogo(GameVersion version, boolean small) throws IOException {
        String path = logoOf(version);
        if (this.eased && !path.equals(this.logoPath)) {
            BufferedImage img = version.isAtLeast("1.16") ? image(path) : null;
            this.solid = img == null ? null : place(img, true);
            this.empty = img == null ? null : place(img, false);
        }
        if (!path.equals(this.logoPath)) {
            delete(this.logo);
            delete(this.smallLogo);
            this.logo = 0;
            this.smallLogo = 0;
            this.logoPath = path;
        }
        if (small && this.smallLogo == 0) {
            this.smallLogo = upload(sideBySide(image(path)), false);
        } else if (!small && this.logo == 0) {
            this.logo = upload(image(path), true);
        }
    }

    /**
     * The logo's two halves, one above the other in its file, side by side at 512 by 128: the size Forge's window draws
     * them at before it is enlarged pixel by pixel, each pixel the average of those it covers.
     */
    static BufferedImage sideBySide(BufferedImage from) {
        BufferedImage out = new BufferedImage(512, 128, BufferedImage.TYPE_INT_ARGB);
        int n = Math.max(1, from.getWidth() / 256);
        for (int y = 0; y < 128; y++) {
            for (int x = 0; x < 512; x++) {
                int[] sum = new int[4];
                int fx = x % 256 * from.getWidth() / 256;
                int fy = (y + (x < 256 ? 0 : 128)) * from.getHeight() / 256;
                for (int i = 0; i < n * n; i++) {
                    int argb = from.getRGB(Math.min(fx + i % n, from.getWidth() - 1), Math.min(fy + i / n, from.getHeight() - 1));
                    for (int c = 0; c < 4; c++) {
                        sum[c] += argb >>> c * 8 & 255;
                    }
                }
                int argb = 0;
                for (int c = 0; c < 4; c++) {
                    argb |= sum[c] / (n * n) << c * 8;
                }
                out.setRGB(x, y, argb);
            }
        }
        return out;
    }

    private static InputStream open(String path) throws IOException {
        InputStream in = StartDrawer.class.getResourceAsStream(path);
        if (in == null) {
            throw new FileNotFoundException(path);
        }
        return in;
    }

    static BufferedImage image(String path) throws IOException {
        try (InputStream in = open(path)) {
            BufferedImage img = ImageIO.read(in);
            if (img == null) {
                throw new IOException("not a picture: " + path);
            }
            return img;
        }
    }

    private static int upload(BufferedImage img, boolean smooth) {
        made = true;
        int w = img.getWidth();
        int h = img.getHeight();
        IntBuffer pixels = BufferUtils.createIntBuffer(w * h);
        pixels.put(img.getRGB(0, 0, w, h, null, 0, w)).flip();
        int name;
        // As Forge's splash does: the main thread makes textures too.
        synchronized (SplashProgress.class) {
            name = GL11.glGenTextures();
            GL11.glBindTexture(GL11.GL_TEXTURE_2D, name);
        }
        GL11.glPushClientAttrib(GL11.GL_CLIENT_PIXEL_STORE_BIT);
        GL11.glPixelStorei(GL11.GL_UNPACK_ROW_LENGTH, 0);
        GL11.glPixelStorei(GL11.GL_UNPACK_SKIP_ROWS, 0);
        GL11.glPixelStorei(GL11.GL_UNPACK_SKIP_PIXELS, 0);
        int filter = smooth ? GL11.GL_LINEAR : GL11.GL_NEAREST;
        GL11.glTexParameteri(GL11.GL_TEXTURE_2D, GL11.GL_TEXTURE_MIN_FILTER, filter);
        GL11.glTexParameteri(GL11.GL_TEXTURE_2D, GL11.GL_TEXTURE_MAG_FILTER, filter);
        GL11.glTexParameteri(GL11.GL_TEXTURE_2D, GL11.GL_TEXTURE_WRAP_S, GL12.GL_CLAMP_TO_EDGE);
        GL11.glTexParameteri(GL11.GL_TEXTURE_2D, GL11.GL_TEXTURE_WRAP_T, GL12.GL_CLAMP_TO_EDGE);
        GL11.glTexImage2D(GL11.GL_TEXTURE_2D, 0, GL11.GL_RGBA8, w, h, 0, GL12.GL_BGRA, GL12.GL_UNSIGNED_INT_8_8_8_8_REV, pixels);
        GL11.glPopClientAttrib();
        return name;
    }

    private static void delete(int name) {
        if (name != 0) {
            GL11.glDeleteTextures(name);
        }
    }

    /** Gives its textures back; they are loaded again if it draws again. */
    void release() {
        delete(this.font);
        delete(this.anvil);
        delete(this.logo);
        delete(this.smallLogo);
        this.font = this.anvil = this.logo = this.smallLogo = 0;
        this.glyphs = null;
        this.logoPath = null;
    }
}
