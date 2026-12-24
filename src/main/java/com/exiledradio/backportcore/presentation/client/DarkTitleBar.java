package com.exiledradio.backportcore.presentation.client;

import com.exiledradio.backportcore.BackportCore;
import com.exiledradio.backportcore.presentation.VanillaRevisions;

import com.sun.jna.Function;
import com.sun.jna.NativeLibrary;
import com.sun.jna.Pointer;
import com.sun.jna.ptr.IntByReference;
import net.minecraftforge.fml.relauncher.Side;
import net.minecraftforge.fml.relauncher.SideOnly;

import java.lang.reflect.Field;
import java.lang.reflect.Method;

/**
 * A dark title bar for the game's window on Windows ({@code lookAndFeel.darkTitleBar}, off by default), as 26.3's window
 * has in Windows' dark mode. The player picks it: Core does not read Windows' own choice, which is in the registry, and
 * CurseForge's Code and File Safety Policy forbids reading that. While the setting was never on, this
 * class is not loaded and nothing calls Windows. On, it makes two calls: {@code DwmSetWindowAttribute} for the color and
 * {@code SendMessage} to draw the frame again.
 */
@SideOnly(Side.CLIENT)
public final class DarkTitleBar {

    /** {@code DWMWA_USE_IMMERSIVE_DARK_MODE}: 20 from Windows 10 20H1, 19 before. */
    private static final int ATTRIBUTE = 20, ATTRIBUTE_OLD = 19;
    /** Asks a window to draw its frame as the active one's or not; it changes nothing else. */
    private static final int WM_NCACTIVATE = 0x86;

    /** The window Core made dark; 0 for none. */
    private long dark;
    private boolean broken;
    /** For the client self-test: the window that is dark now, 0 for none. */
    public static volatile long darkWindow;

    /** Once a second ({@link PresentationClient.TitleBar}), as borderless fullscreen makes a new window on LWJGL 2. */
    void update(boolean want) {
        if (this.broken || !want && this.dark == 0L) {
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
        // Windows 10 keeps the old color until the frame is drawn the other way and back (SetWindowPos does not do it).
        Function send = NativeLibrary.getInstance("user32").getFunction("SendMessageW", Function.ALT_CONVENTION);
        long active = org.lwjgl.opengl.Display.isActive() ? 1L : 0L;
        send.invokePointer(new Object[] {window, WM_NCACTIVATE, new Pointer(1L - active), Pointer.NULL});
        send.invokePointer(new Object[] {window, WM_NCACTIVATE, new Pointer(active), Pointer.NULL});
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
