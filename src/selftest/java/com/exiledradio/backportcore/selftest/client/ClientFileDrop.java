package com.exiledradio.backportcore.selftest.client;

import com.exiledradio.backportcore.datapack.client.FileDrops;
import com.exiledradio.backportcore.presentation.client.DarkTitleBar;

import com.sun.jna.Function;
import com.sun.jna.Memory;
import com.sun.jna.NativeLibrary;
import com.sun.jna.Pointer;

import net.minecraftforge.fml.relauncher.Side;
import net.minecraftforge.fml.relauncher.SideOnly;

import java.io.File;
import java.lang.reflect.Method;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;

/**
 * Drops files on the game's own window with no mouse: the {@code WM_DROPFILES} Windows itself would post (GLFW), or SDL's
 * drop events on SDL's queue.
 */
@SideOnly(Side.CLIENT)
public final class ClientFileDrop {

    /** SDL keeps the pointers until the events are read. */
    private static final List<Object> HELD = new ArrayList<Object>();

    private ClientFileDrop() {
    }

    static void drop(File... files) throws Exception {
        if ("SDL".equals(FileDrops.state())) {
            for (File f : files) {
                sdl(0x1000, f.getPath());
            }
            sdl(0x1003, null);
            return;
        }
        StringBuilder names = new StringBuilder();
        for (File f : files) {
            names.append(f.getPath()).append('\0');
        }
        byte[] b = names.append('\0').toString().getBytes(StandardCharsets.UTF_16LE);
        Pointer handle = (Pointer) call("kernel32", "GlobalAlloc").invoke(Pointer.class, new Object[] {0x42, new Pointer(20L + b.length)});
        Pointer at = (Pointer) call("kernel32", "GlobalLock").invoke(Pointer.class, new Object[] {handle});
        // DROPFILES: where the names start, the point, in the client area or not, wide characters.
        at.setInt(0, 20);
        at.setInt(16, 1);
        at.write(20, b, 0, b.length);
        call("kernel32", "GlobalUnlock").invokeInt(new Object[] {handle});
        call("user32", "PostMessageW").invokeInt(new Object[] {new Pointer(DarkTitleBar.windowHandle()), 0x233, handle, null});
    }

    private static Function call(String library, String name) {
        return NativeLibrary.getInstance(library).getFunction(name, Function.ALT_CONVENTION);
    }

    private static void sdl(int type, String data) throws Exception {
        Class<?> event = Class.forName("org.lwjgl.sdl.SDL_Event");
        Class<?> drop = Class.forName("org.lwjgl.sdl.SDL_DropEvent");
        Object e = event.getMethod("calloc").invoke(null);
        long at = (Long) event.getMethod("address").invoke(e);
        Object d = drop.getMethod("create", long.class).invoke(null, at);
        for (Method m : drop.getMethods()) {
            if (m.getName().equals("type") && m.getParameterCount() == 1) {
                m.invoke(d, type);
            }
        }
        if (data != null) {
            byte[] b = (data + '\0').getBytes(StandardCharsets.UTF_8);
            Memory text = new Memory(b.length);
            text.write(0, b, 0, b.length);
            HELD.add(text);
            new Pointer(at).setPointer(((Integer) drop.getField("DATA").get(null)).longValue(), text);
        }
        HELD.add(e);
        Class.forName("org.lwjgl.sdl.SDLEvents").getMethod("SDL_PushEvent", event).invoke(null, e);
    }
}
