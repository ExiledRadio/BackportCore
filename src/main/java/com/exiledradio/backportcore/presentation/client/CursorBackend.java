package com.exiledradio.backportcore.presentation.client;

import com.exiledradio.backportcore.BackportCore;
import com.exiledradio.backportcore.presentation.client.CursorShapes.Shape;

import net.minecraftforge.fml.relauncher.Side;
import net.minecraftforge.fml.relauncher.SideOnly;
import org.lwjgl.BufferUtils;
import org.lwjgl.input.Cursor;
import org.lwjgl.input.Mouse;
import org.lwjgl.opengl.Display;

import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.nio.IntBuffer;
import java.util.EnumMap;
import java.util.Locale;
import java.util.Map;

/**
 * The system cursors behind {@link CursorShapes}. 26.3 asks SDL for them ({@code SDL_CreateSystemCursor}); a shape the
 * system lacks falls back to the default arrow ({@code CursorType.createStandardCursor}'s fallback). 1.12.2 has one of
 * two window libraries:
 * <ul>
 * <li>Cleanroom's lwjglx (LWJGL 3): GLFW's {@code glfwCreateStandardCursor} and {@code glfwSetCursor} on the game's
 * window ({@code Display.getWindow()}), the same system cursors SDL gives 26.3. GLFW before 3.4 lacks "not allowed",
 * which then stays the arrow.</li>
 * <li>LWJGL 2 (Forge): its {@code Mouse.setNativeCursor} keeps one cursor for the window and puts it back on every
 * {@code WM_SETCURSOR}, but only makes cursors from images. On Windows the shapes are the system's own: Windows'
 * {@code LoadCursorW(NULL, IDC_HAND)} and the like (through JNA, a library 1.12.2 ships) go in an LWJGL cursor's handle,
 * which LWJGL hands straight to {@code SetCursor}, so the player's cursor scheme and size apply. Elsewhere (macOS,
 * Linux), or if that fails, the cursor is drawn: Core's copies of the shapes.</li>
 * </ul>
 * Anything failing leaves the arrow: each shape is made once, the first time it is wanted.
 */
@SideOnly(Side.CLIENT)
final class CursorBackend {

    private interface Impl {
        /** @return false where this shape cannot be made (the arrow stays) */
        boolean select(Shape shape) throws Exception;

        String name();
    }

    private static Impl impl;
    private static boolean failed;

    private CursorBackend() {
    }

    /** @return true once the window shows this shape (or the arrow in its place, where the system lacks it) */
    static boolean select(Shape shape) {
        if (failed) {
            return shape == Shape.ARROW;
        }
        try {
            if (impl == null) {
                impl = choose();
                BackportCore.LOGGER.info("Cursor shapes: {}", impl.name());
            }
            if (!impl.select(shape) && shape != Shape.ARROW) {
                impl.select(Shape.ARROW);
            }
            return true;
        } catch (Throwable t) {
            failed = true;
            BackportCore.LOGGER.warn("Cursor shapes: the window's cursor cannot be changed ({}); it stays the arrow", t.toString());
            try {
                if (impl != null) {
                    impl.select(Shape.ARROW);
                }
            } catch (Throwable ignored) {
                // Nothing more to put back.
            }
            return shape == Shape.ARROW;
        }
    }

    static String describe() {
        return failed ? "none (failed)" : impl == null ? "not chosen yet" : impl.name();
    }

    private static Impl choose() throws Exception {
        Method getWindow = null;
        try {
            // Display.class, not the name: Cleanroom redirects this reference to the lwjglx class the game uses.
            getWindow = Display.class.getMethod("getWindow");
        } catch (NoSuchMethodException e) {
            // LWJGL 2.
        }
        if (getWindow != null) {
            return new Glfw((Long) getWindow.invoke(null));
        }
        return new Lwjgl2(System.getProperty("os.name", "").toLowerCase(Locale.ROOT).startsWith("windows"));
    }

    /** Cleanroom: GLFW's standard cursors. */
    private static final class Glfw implements Impl {
        private final long window;
        private final Method create;
        private final Method set;
        private final Map<Shape, Long> made = new EnumMap<Shape, Long>(Shape.class);

        Glfw(long window) throws ReflectiveOperationException {
            this.window = window;
            Class<?> glfw = Class.forName("org.lwjgl.glfw.GLFW", true, CursorBackend.class.getClassLoader());
            this.create = glfw.getMethod("glfwCreateStandardCursor", int.class);
            this.set = glfw.getMethod("glfwSetCursor", long.class, long.class);
        }

        @Override
        public boolean select(Shape shape) throws Exception {
            long cursor = 0L;
            if (shape != Shape.ARROW) {
                Long c = this.made.get(shape);
                if (c == null) {
                    // 0 (and a GLFW error) where this GLFW has no such shape: the arrow, as 26.3's fallback.
                    c = (Long) this.create.invoke(null, shape.glfw);
                    this.made.put(shape, c);
                }
                cursor = c;
            }
            this.set.invoke(null, this.window, cursor);
            return cursor != 0L || shape == Shape.ARROW;
        }

        @Override
        public String name() {
            return "GLFW standard cursors (LWJGL 3)";
        }
    }

    /** LWJGL 2: Windows' own cursors in LWJGL cursors, or drawn ones. */
    private static final class Lwjgl2 implements Impl {
        private final boolean windows;
        private final Map<Shape, Cursor> made = new EnumMap<Shape, Cursor>(Shape.class);
        private boolean system;
        private boolean systemFailed;

        Lwjgl2(boolean windows) {
            this.windows = windows;
        }

        @Override
        public boolean select(Shape shape) throws Exception {
            if (shape == Shape.ARROW) {
                Mouse.setNativeCursor(null);
                return true;
            }
            if ((Cursor.getCapabilities() & Cursor.CURSOR_ONE_BIT_TRANSPARENCY) == 0) {
                return false;
            }
            Cursor c = this.made.get(shape);
            if (c == null && !this.made.containsKey(shape)) {
                c = make(shape);
                this.made.put(shape, c);
            }
            if (c == null) {
                return false;
            }
            Mouse.setNativeCursor(c);
            return true;
        }

        private Cursor make(Shape shape) throws Exception {
            Cursor drawn = CursorArt.cursor(shape);
            if (drawn == null || !this.windows || this.systemFailed) {
                return drawn;
            }
            try {
                long handle = WindowsCursors.load(shape.windows);
                if (handle == 0L) {
                    return drawn;
                }
                Cursor own = CursorArt.cursor(shape);
                systemHandle(own, handle);
                this.system = true;
                return own;
            } catch (Throwable t) {
                this.systemFailed = true;
                BackportCore.LOGGER.warn("Cursor shapes: Windows' own cursors are not reachable ({}); Core's drawn ones are used", t.toString());
                return drawn;
            }
        }

        @Override
        public String name() {
            return this.system ? "Windows system cursors (LWJGL 2)" : "drawn cursors (LWJGL 2)";
        }
    }

    /**
     * Puts a Windows cursor in an LWJGL 2 cursor: {@code WindowsDisplay.nSetNativeCursor} reads the handle as a direct
     * buffer holding an {@code HCURSOR} ({@code nCreateCursor} makes one), and hands it to {@code SetClassLongPtr} and
     * {@code SetCursor}. The drawn cursor the buffer replaces is left as it was (a few bytes for the game's life). The
     * system's cursors are shared: nothing ever destroys them.
     */
    private static void systemHandle(Cursor cursor, long hcursor) throws ReflectiveOperationException {
        Field elements = Cursor.class.getDeclaredField("cursors");
        elements.setAccessible(true);
        Object[] array = (Object[]) elements.get(cursor);
        Field handle = array[0].getClass().getDeclaredField("cursorHandle");
        // An accessible final instance field can be set (Java 8, which LWJGL 2's Forge runs on).
        handle.setAccessible(true);
        ByteBuffer buffer = ByteBuffer.allocateDirect(8).order(ByteOrder.nativeOrder());
        if (WindowsCursors.pointerSize() == 8) {
            buffer.putLong(0, hcursor);
        } else {
            buffer.putInt(0, (int) hcursor);
        }
        handle.set(array[0], buffer);
    }

    /** Core's drawn shapes, 16 by 16 at 2x (or the size the system wants), black with a white outline like the OS's. */
    static final class CursorArt {
        private CursorArt() {
        }

        private static final String[] HAND = {
                "    ##          ",
                "   #oo#         ",
                "   #oo#         ",
                "   #oo#         ",
                "   #oo###       ",
                "   #oo#oo###    ",
                "   #oo#oo#oo##  ",
                "## #oo#oo#oo#o# ",
                "#oo#oooooooooo# ",
                "#ooooooooooooo# ",
                " #oooooooooooo# ",
                " #oooooooooooo# ",
                "  #oooooooooo#  ",
                "   #oooooooo#   ",
                "   #oooooooo#   ",
                "   ##########   ",
        };
        private static final String[] IBEAM = {
                "   ooooooo      ",
                "   o#####o      ",
                "   ooo#ooo      ",
                "     o#o        ",
                "     o#o        ",
                "     o#o        ",
                "     o#o        ",
                "     o#o        ",
                "     o#o        ",
                "     o#o        ",
                "     o#o        ",
                "     o#o        ",
                "     o#o        ",
                "   ooo#ooo      ",
                "   o#####o      ",
                "   ooooooo      ",
        };
        private static final String[] RESIZE_EW = {
                "                ",
                "                ",
                "                ",
                "                ",
                "   o        o   ",
                "  o#o      o#o  ",
                " o##oooooooo##o ",
                "o##############o",
                " o##oooooooo##o ",
                "  o#o      o#o  ",
                "   o        o   ",
                "                ",
                "                ",
                "                ",
                "                ",
                "                ",
        };

        /** @return the drawn cursor, or null where LWJGL cannot make it */
        static Cursor cursor(Shape shape) throws Exception {
            String[] art;
            int hx;
            int hy;
            switch (shape) {
                case POINTING_HAND: art = HAND; hx = 4; hy = 0; break;
                case IBEAM: art = IBEAM; hx = 6; hy = 8; break;
                case RESIZE_EW: art = RESIZE_EW; hx = 7; hy = 7; break;
                case RESIZE_NS: art = transpose(RESIZE_EW); hx = 7; hy = 7; break;
                case RESIZE_ALL: art = union(RESIZE_EW, transpose(RESIZE_EW)); hx = 7; hy = 7; break;
                case NOT_ALLOWED: art = notAllowed(); hx = 7; hy = 7; break;
                case CROSSHAIR: art = crosshair(); hx = 7; hy = 7; break;
                default: return null;
            }
            int min = Cursor.getMinCursorSize();
            int max = Cursor.getMaxCursorSize();
            int scale = 2;
            while (16 * scale < min) {
                scale++;
            }
            while (scale > 1 && 16 * scale > max) {
                scale--;
            }
            int size = Math.max(16 * scale, min);
            if (size > max) {
                return null;
            }
            IntBuffer pixels = BufferUtils.createIntBuffer(size * size);
            for (int y = 0; y < size; y++) {
                // LWJGL's cursor images start at the bottom row, like OpenGL's.
                int row = size - 1 - y;
                for (int x = 0; x < size; x++) {
                    int ax = x / scale;
                    int ay = row / scale;
                    char c = ax < 16 && ay < 16 ? art[ay].charAt(ax) : ' ';
                    pixels.put(c == '#' ? 0xFF000000 : c == 'o' ? 0xFFFFFFFF : 0);
                }
            }
            pixels.flip();
            int hotX = hx * scale + scale / 2;
            int hotY = size - 1 - (hy * scale + scale / 2);
            return new Cursor(size, size, hotX, hotY, 1, pixels, null);
        }

        static String[] transpose(String[] art) {
            String[] out = new String[16];
            for (int y = 0; y < 16; y++) {
                StringBuilder b = new StringBuilder(16);
                for (int x = 0; x < 16; x++) {
                    b.append(art[x].charAt(y));
                }
                out[y] = b.toString();
            }
            return out;
        }

        static String[] union(String[] a, String[] b) {
            String[] out = new String[16];
            for (int y = 0; y < 16; y++) {
                StringBuilder s = new StringBuilder(16);
                for (int x = 0; x < 16; x++) {
                    char ca = a[y].charAt(x);
                    char cb = b[y].charAt(x);
                    s.append(ca == '#' || cb == '#' ? '#' : ca == 'o' || cb == 'o' ? 'o' : ' ');
                }
                out[y] = s.toString();
            }
            return out;
        }

        /** A ring with a slash from top left to bottom right. */
        static String[] notAllowed() {
            String[] out = new String[16];
            for (int y = 0; y < 16; y++) {
                StringBuilder s = new StringBuilder(16);
                for (int x = 0; x < 16; x++) {
                    double dx = x - 7.5;
                    double dy = y - 7.5;
                    double d = Math.sqrt(dx * dx + dy * dy);
                    boolean slash = Math.abs(dx - dy) <= 1.0 && d < 6.0;
                    boolean ring = d >= 4.6 && d <= 6.6;
                    boolean edge = d <= 7.6 && (d > 6.6 || d > 3.6 && d < 4.6 && !slash || Math.abs(dx - dy) <= 2.0 && d < 4.6);
                    s.append(ring || slash ? '#' : edge ? 'o' : ' ');
                }
                out[y] = s.toString();
            }
            return out;
        }

        static String[] crosshair() {
            String[] out = new String[16];
            for (int y = 0; y < 16; y++) {
                StringBuilder s = new StringBuilder(16);
                for (int x = 0; x < 16; x++) {
                    boolean line = (x == 7 && y < 15) || (y == 7 && x < 15);
                    boolean edge = (Math.abs(x - 7) == 1 && y < 15) || (Math.abs(y - 7) == 1 && x < 15);
                    s.append(line ? '#' : edge ? 'o' : ' ');
                }
                out[y] = s.toString();
            }
            return out;
        }
    }
}
