package com.exiledradio.backportcore.datapack.client;

import com.exiledradio.backportcore.BackportCore;
import com.exiledradio.backportcore.presentation.client.DarkTitleBar;

import com.sun.jna.Function;
import com.sun.jna.Native;
import com.sun.jna.NativeLibrary;
import com.sun.jna.Pointer;
import com.sun.jna.win32.StdCallLibrary;

import net.minecraftforge.fml.relauncher.Side;
import net.minecraftforge.fml.relauncher.SideOnly;

import java.io.File;
import java.util.ArrayList;
import java.util.List;
import java.util.function.Consumer;

/**
 * {@link FileDrops} for LWJGL 2 on Windows, through JNA (1.12.2's own library): the window accepts files
 * ({@code DragAcceptFiles}), and a hook on this thread's messages ({@code WH_GETMESSAGE}) reads the
 * {@code WM_DROPFILES} Windows posts, which LWJGL 2 passes over. Both go when the screen closes; LWJGL's window
 * procedure is never touched.
 */
@SideOnly(Side.CLIENT)
final class WindowsFileDrops implements FileDrops.Backend {

    private static final int WH_GETMESSAGE = 3;
    private static final int WM_DROPFILES = 0x233;

    /** Windows' {@code HOOKPROC}. Pointers, as its numbers are as wide as the process. */
    public interface Hook extends StdCallLibrary.StdCallCallback {
        Pointer callback(int code, Pointer removed, Pointer message);
    }

    private final Pointer window;
    private final Pointer handle;
    /** Held while Windows may call it. */
    private final Hook hook;

    static FileDrops.Backend start(Consumer<List<File>> to) throws ReflectiveOperationException {
        long hwnd = DarkTitleBar.windowHandle();
        if (hwnd == 0L) {
            throw new IllegalStateException("no window");
        }
        return new WindowsFileDrops(new Pointer(hwnd), to);
    }

    private WindowsFileDrops(Pointer window, Consumer<List<File>> to) {
        this.window = window;
        final Function next = user("CallNextHookEx");
        this.hook = (code, removed, message) -> {
            try {
                if (code >= 0 && Pointer.nativeValue(removed) == 1L && message.getInt(Native.POINTER_SIZE) == WM_DROPFILES) {
                    to.accept(read(message.getPointer(2L * Native.POINTER_SIZE)));
                    // Read and freed: nobody else may.
                    message.setInt(Native.POINTER_SIZE, 0);
                }
            } catch (Throwable t) {
                BackportCore.LOGGER.error("Dropped files could not be read.", t);
            }
            return (Pointer) next.invoke(Pointer.class, new Object[] {null, code, removed, message});
        };
        int thread = NativeLibrary.getInstance("kernel32").getFunction("GetCurrentThreadId", Function.ALT_CONVENTION).invokeInt(new Object[0]);
        this.handle = (Pointer) user("SetWindowsHookExW").invoke(Pointer.class, new Object[] {WH_GETMESSAGE, this.hook, null, thread});
        if (this.handle == null) {
            throw new IllegalStateException("Windows takes no message hook");
        }
        accept(true);
    }

    private static Function user(String name) {
        return NativeLibrary.getInstance("user32").getFunction(name, Function.ALT_CONVENTION);
    }

    private static Function shell(String name) {
        return NativeLibrary.getInstance("shell32").getFunction(name, Function.ALT_CONVENTION);
    }

    private void accept(boolean files) {
        shell("DragAcceptFiles").invokeVoid(new Object[] {this.window, files ? 1 : 0});
    }

    private static List<File> read(Pointer drop) {
        List<File> out = new ArrayList<File>();
        Function query = shell("DragQueryFileW");
        int count = query.invokeInt(new Object[] {drop, -1, null, 0});
        for (int i = 0; i < count; i++) {
            char[] name = new char[query.invokeInt(new Object[] {drop, i, null, 0}) + 1];
            query.invokeInt(new Object[] {drop, i, name, name.length});
            out.add(new File(Native.toString(name)));
        }
        shell("DragFinish").invokeVoid(new Object[] {drop});
        return out;
    }

    @Override
    public void stop() {
        accept(false);
        user("UnhookWindowsHookEx").invokeInt(new Object[] {this.handle});
    }
}
