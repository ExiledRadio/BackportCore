package com.exiledradio.backportcore.selftest;

import com.exiledradio.backportcore.presentation.VanillaRevisions;

import net.minecraftforge.fml.relauncher.Side;
import net.minecraftforge.fml.relauncher.SideOnly;

import java.lang.reflect.Field;
import java.lang.reflect.Method;

/** The game window's handle on Windows, for {@link FileDropTest}. */
@SideOnly(Side.CLIENT)
final class GameWindow {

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
    static long hwnd() throws ReflectiveOperationException {
        ClassLoader loader = GameWindow.class.getClassLoader();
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
