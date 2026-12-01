package com.exiledradio.backportcore.presentation.client;

import com.sun.jna.Function;
import com.sun.jna.Native;
import com.sun.jna.Pointer;

import net.minecraftforge.fml.relauncher.Side;
import net.minecraftforge.fml.relauncher.SideOnly;

/**
 * Windows' own cursors for {@link CursorBackend} on LWJGL 2: {@code user32!LoadCursorW(NULL, IDC_*)}, through JNA
 * (1.12.2's own library, for text2speech and OSHI). Loaded only on Windows; a game without JNA falls back to the drawn
 * cursors ({@code NoClassDefFoundError} is caught there).
 */
@SideOnly(Side.CLIENT)
final class WindowsCursors {

    private static Function loadCursor;

    private WindowsCursors() {
    }

    /** @return the shared system cursor with this {@code IDC_*} id, or 0 */
    static long load(int id) {
        if (loadCursor == null) {
            loadCursor = Function.getFunction("user32", "LoadCursorW");
        }
        Pointer p = (Pointer) loadCursor.invoke(Pointer.class, new Object[] {Pointer.NULL, Pointer.createConstant(id)});
        return p == null ? 0L : Pointer.nativeValue(p);
    }

    static int pointerSize() {
        return Native.POINTER_SIZE;
    }
}
