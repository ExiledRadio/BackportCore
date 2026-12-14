package com.exiledradio.backportcore.datapack.client;

import com.exiledradio.backportcore.BackportCore;

import net.minecraft.client.Minecraft;
import net.minecraftforge.fml.relauncher.Side;
import net.minecraftforge.fml.relauncher.SideOnly;
import org.lwjgl.opengl.Display;

import java.io.File;
import java.lang.reflect.InvocationHandler;
import java.lang.reflect.Method;
import java.lang.reflect.Proxy;
import java.util.ArrayList;
import java.util.List;
import java.util.function.Consumer;

/**
 * Files dropped on the game window, which today's window library reports to the open screen
 * ({@code Screen.onFilesDrop}) and 1.12.2's does not know. Taken only while a screen listens:
 * <ul>
 * <li>Cleanroom with GLFW (lwjglx): {@code glfwSetDropCallback}.</li>
 * <li>Cleanroom 0.7 and later with SDL (lwjgly): SDL's drop events, through {@code SDL_AddEventWatch}.</li>
 * <li>LWJGL 2 (Forge): the library has no file drops. On Windows the window takes them from Windows itself
 * ({@link WindowsFileDrops}); on macOS and Linux there is no way to, and the folder button stays.</li>
 * </ul>
 *
 * @since 1.9.0
 */
@SideOnly(Side.CLIENT)
public final class FileDrops {

    interface Backend {
        void stop() throws Exception;
    }

    private static Backend backend;
    /** For the self-test: which library gives the drops, or why none does. */
    public static volatile String state = "not asked";

    private FileDrops() {
    }

    /** Gives every file dropped on the window to {@code to}, on the client thread, until {@link #stop}. */
    static void listen(Consumer<List<File>> to) {
        stop();
        Consumer<List<File>> onClient = files -> {
            if (!files.isEmpty()) {
                Minecraft.getMinecraft().addScheduledTask(() -> to.accept(files));
            }
        };
        try {
            backend = choose(onClient);
        } catch (Throwable t) {
            state = "failed: " + t;
            BackportCore.LOGGER.warn("Files cannot be dropped on this window: {}", t.toString());
        }
    }

    /** @return true while the window takes files */
    static boolean listening() {
        return backend != null;
    }

    static void stop() {
        if (backend != null) {
            try {
                backend.stop();
            } catch (Throwable t) {
                BackportCore.LOGGER.warn("Dropped files are still taken from this window: {}", t.toString());
            }
            backend = null;
        }
    }

    private static Backend choose(Consumer<List<File>> to) throws Exception {
        ClassLoader loader = FileDrops.class.getClassLoader();
        try {
            // Display.class, not the name: Cleanroom redirects this reference to the class the game uses.
            long window = (Long) Display.class.getMethod("getWindow").invoke(null);
            state = "GLFW";
            return new Glfw(loader, window, to);
        } catch (NoSuchMethodException e) {
            // LWJGL 2, or SDL.
        }
        boolean sdl;
        try {
            Class.forName("org.lwjgl.sdl.SDLEvents", false, loader);
            sdl = true;
        } catch (ClassNotFoundException e) {
            sdl = false;
        }
        if (sdl) {
            state = "SDL";
            return new Sdl(loader, to);
        }
        if (System.getProperty("os.name", "").toLowerCase(java.util.Locale.ROOT).startsWith("windows")) {
            state = "Windows";
            return WindowsFileDrops.start(to);
        }
        state = "none: LWJGL 2 reports no dropped files here";
        return null;
    }

    private interface Call {
        Object call(Object[] args) throws Exception;
    }

    /** LWJGL 3's callback interface as an object: its one method ({@code invoke}) is {@code call}, the rest its own. */
    private static Object callback(Class<?> type, Call call) {
        return Proxy.newProxyInstance(type.getClassLoader(), new Class<?>[] {type}, (proxy, method, args) -> {
            if ("invoke".equals(method.getName())) {
                try {
                    return call.call(args);
                } catch (Throwable t) {
                    // Never into the window library.
                    BackportCore.LOGGER.error("Dropped files could not be read.", t);
                    return method.getReturnType() == boolean.class ? Boolean.TRUE : null;
                }
            }
            if (method.isDefault()) {
                // Java 16's; Cleanroom needs a later Java.
                return InvocationHandler.class.getMethod("invokeDefault", Object.class, Method.class, Object[].class).invoke(null, proxy, method, args);
            }
            switch (method.getName()) {
                case "hashCode":
                    return System.identityHashCode(proxy);
                case "equals":
                    return proxy == args[0];
                default:
                    return "Backport Core's dropped files";
            }
        });
    }

    /** GLFW's drop callback; the one set before (none, in lwjglx) comes back after. */
    private static final class Glfw implements Backend {
        private final Method set;
        private final long window;
        private final Object before;
        private final Object mine;
        private final Class<?> callback;

        Glfw(ClassLoader loader, long window, Consumer<List<File>> to) throws Exception {
            Class<?> type = Class.forName("org.lwjgl.glfw.GLFWDropCallbackI", true, loader);
            this.callback = Class.forName("org.lwjgl.glfw.GLFWDropCallback", true, loader);
            Method name = this.callback.getMethod("getName", long.class, int.class);
            this.window = window;
            this.mine = this.callback.getMethod("create", type).invoke(null, callback(type, args -> {
                List<File> files = new ArrayList<File>();
                for (int i = 0; i < (Integer) args[1]; i++) {
                    files.add(new File((String) name.invoke(null, (Long) args[2], i)));
                }
                to.accept(files);
                return null;
            }));
            this.set = Class.forName("org.lwjgl.glfw.GLFW", true, loader).getMethod("glfwSetDropCallback", long.class, type);
            this.before = this.set.invoke(null, window, this.mine);
        }

        @Override
        public void stop() throws Exception {
            this.set.invoke(null, this.window, this.before);
            this.callback.getMethod("free").invoke(this.mine);
        }
    }

    /** SDL's events, watched as they come in: one per file, then one for the end of the drop. */
    private static final class Sdl implements Backend {
        private static final int DROP_FILE = 0x1000;
        private static final int DROP_COMPLETE = 0x1003;
        private final Method remove;
        private final Object mine;
        private final Class<?> filter;

        Sdl(ClassLoader loader, Consumer<List<File>> to) throws Exception {
            Class<?> type = Class.forName("org.lwjgl.sdl.SDL_EventFilterI", true, loader);
            this.filter = Class.forName("org.lwjgl.sdl.SDL_EventFilter", true, loader);
            Class<?> drop = Class.forName("org.lwjgl.sdl.SDL_DropEvent", true, loader);
            Class<?> events = Class.forName("org.lwjgl.sdl.SDLEvents", true, loader);
            Method kind = drop.getMethod("ntype", long.class);
            Method at = drop.getMethod("create", long.class);
            Method data = drop.getMethod("dataString");
            List<File> files = new ArrayList<File>();
            this.mine = this.filter.getMethod("create", type).invoke(null, callback(type, args -> {
                int k = (Integer) kind.invoke(null, (Long) args[1]);
                if (k == DROP_FILE) {
                    files.add(new File((String) data.invoke(at.invoke(null, (Long) args[1]))));
                } else if (k == DROP_COMPLETE) {
                    to.accept(new ArrayList<File>(files));
                    files.clear();
                }
                return true;
            }));
            Method enable = events.getMethod("SDL_SetEventEnabled", int.class, boolean.class);
            for (int e = DROP_FILE; e <= DROP_COMPLETE; e++) {
                enable.invoke(null, e, true);
            }
            this.remove = events.getMethod("SDL_RemoveEventWatch", type, long.class);
            if (!(Boolean) events.getMethod("SDL_AddEventWatch", type, long.class).invoke(null, this.mine, 0L)) {
                throw new IllegalStateException("SDL takes no event watch");
            }
        }

        @Override
        public void stop() throws Exception {
            this.remove.invoke(null, this.mine, 0L);
            this.filter.getMethod("free").invoke(this.mine);
        }
    }
}
