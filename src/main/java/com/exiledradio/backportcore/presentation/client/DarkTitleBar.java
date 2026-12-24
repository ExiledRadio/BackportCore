package com.exiledradio.backportcore.presentation.client;

import com.exiledradio.backportcore.BackportCore;
import com.exiledradio.backportcore.CoreConfig;
import com.exiledradio.backportcore.presentation.VanillaRevisions;

import com.sun.jna.Function;
import com.sun.jna.NativeLibrary;
import com.sun.jna.Pointer;
import com.sun.jna.ptr.IntByReference;
import net.minecraftforge.fml.common.eventhandler.SubscribeEvent;
import net.minecraftforge.fml.common.gameevent.TickEvent;
import net.minecraftforge.fml.relauncher.Side;
import net.minecraftforge.fml.relauncher.SideOnly;

import java.lang.reflect.Field;
import java.lang.reflect.Method;

/**
 * A dark title bar for the game's window on Windows ({@code lookAndFeel.darkTitleBar}, off by default), as 26.3's window
 * has in Windows' dark mode. The player picks it: Core does not read Windows' own choice, which is in the registry, and
 * CurseForge's Code and File Safety Policy forbids reading that. While the setting was never on, nothing here calls Windows.
 * Checked once a second, as borderless fullscreen makes a new window on LWJGL 2.
 */
@SideOnly(Side.CLIENT)
public final class DarkTitleBar {

    private static final boolean WINDOWS = System.getProperty("os.name", "").toLowerCase(java.util.Locale.ROOT).contains("win");
    /** {@code DWMWA_USE_IMMERSIVE_DARK_MODE}: 20 from Windows 10 20H1, 19 before. */
    private static final int ATTRIBUTE = 20, ATTRIBUTE_OLD = 19;
    /** Keeps size, place, order and focus; only the frame is drawn again. */
    private static final int SWP_FLAGS = 0x0001 | 0x0002 | 0x0004 | 0x0010 | 0x0020;

    /** The window Core made dark; 0 for none. */
    private long dark;
    private int ticks;
    private boolean broken;
    /** For the client self-test: the window that is dark now, 0 for none. */
    public static volatile long darkWindow;

    @SubscribeEvent
    public void onTick(TickEvent.ClientTickEvent event) {
        if (!WINDOWS || this.broken || event.phase != TickEvent.Phase.END || ++this.ticks % 20 != 1) {
            return;
        }
        boolean want = CoreConfig.lookAndFeel.darkTitleBar;
        if (!want && this.dark == 0L) {
            return;
        }
        try {
            long window = windowHandle();
            if (window == 0L || want && window == this.dark) {
                return;
            }
            // A new window is light already.
            if (want || window == this.dark) {
                set(window, want);
            }
            darkWindow = this.dark = want ? window : 0L;
        } catch (Throwable t) {
            this.broken = true;
            BackportCore.LOGGER.warn("Couldn't change the window's title bar; it stays as it is.", t);
        }
    }

    private static void set(long hwnd, boolean dark) {
        Pointer window = new Pointer(hwnd);
        Function attribute = NativeLibrary.getInstance("dwmapi").getFunction("DwmSetWindowAttribute", Function.ALT_CONVENTION);
        IntByReference value = new IntByReference(dark ? 1 : 0);
        int result = attribute.invokeInt(new Object[] {window, ATTRIBUTE, value, 4});
        if (result != 0) {
            result = attribute.invokeInt(new Object[] {window, ATTRIBUTE_OLD, value, 4});
        }
        if (result != 0) {
            BackportCore.LOGGER.info("This Windows has no dark title bars (0x{}).", Integer.toHexString(result));
            return;
        }
        // Draw the frame now rather than when the window is next chosen.
        NativeLibrary.getInstance("user32").getFunction("SetWindowPos", Function.ALT_CONVENTION)
                .invokeInt(new Object[] {window, null, 0, 0, 0, 0, SWP_FLAGS});
    }

    private static Method glfwWindow;
    private static Method lwjglxWindow;
    private static Field displayImpl;
    private static Method getHwnd;

    private static Method sdlCurrent;
    private static Method sdlProps;
    private static Method sdlPointer;
    private static boolean sdlChecked;

    /** LWJGL 3's SDL is there (Cleanroom 0.7's lwjgly, which has neither getWindow nor display_impl). */
    private static boolean sdl(ClassLoader loader) {
        if (!sdlChecked) {
            sdlChecked = true;
            try {
                Class<?> video = Class.forName("org.lwjgl.sdl.SDLVideo", true, loader);
                sdlCurrent = video.getMethod("SDL_GL_GetCurrentWindow");
                sdlProps = video.getMethod("SDL_GetWindowProperties", long.class);
                sdlPointer = Class.forName("org.lwjgl.sdl.SDLProperties", true, loader).getMethod("SDL_GetPointerProperty", int.class, CharSequence.class, long.class);
            } catch (ReflectiveOperationException | LinkageError e) {
                sdlCurrent = null;
            }
        }
        return sdlCurrent != null;
    }

    /** Cleanroom's lwjglx Display has getWindow (and no display_impl), whatever the borderless check found. */
    private static boolean lwjglx() {
        try {
            org.lwjgl.opengl.Display.class.getMethod("getWindow");
            return true;
        } catch (NoSuchMethodException e) {
            return false;
        }
    }

    /** @return the game window's HWND: lwjglx's GLFW window on Cleanroom, LWJGL 2's {@code WindowsDisplay} otherwise; 0 if none yet */
    public static long windowHandle() throws ReflectiveOperationException {
        ClassLoader loader = DarkTitleBar.class.getClassLoader();
        if (VanillaRevisions.lwjglxBorderless() != null || lwjglxWindow != null || lwjglx()) {
            if (lwjglxWindow == null) {
                lwjglxWindow = org.lwjgl.opengl.Display.class.getMethod("getWindow");
                glfwWindow = Class.forName("org.lwjgl.glfw.GLFWNativeWin32", true, loader).getMethod("glfwGetWin32Window", long.class);
            }
            long window = (Long) lwjglxWindow.invoke(null);
            return window == 0L ? 0L : (Long) glfwWindow.invoke(null, window);
        }
        if (sdl(loader)) {
            // this tick runs on the thread whose GL context is the game window
            long window = (Long) sdlCurrent.invoke(null);
            if (window == 0L) {
                return 0L;
            }
            int props = (Integer) sdlProps.invoke(null, window);
            return props == 0 ? 0L : (Long) sdlPointer.invoke(null, props, "SDL.window.win32.hwnd", 0L);
        }
        if (displayImpl == null) {
            displayImpl = Class.forName("org.lwjgl.opengl.Display", false, loader).getDeclaredField("display_impl");
            displayImpl.setAccessible(true);
        }
        Object impl = displayImpl.get(null);
        if (impl == null) {
            return 0L;
        }
        if (getHwnd == null) {
            getHwnd = impl.getClass().getDeclaredMethod("getHwnd");
            getHwnd.setAccessible(true);
        }
        return (Long) getHwnd.invoke(impl);
    }
}
