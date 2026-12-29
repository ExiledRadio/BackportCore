package com.exiledradio.backportcore.datapack.client;

import java.awt.Toolkit;
import java.awt.datatransfer.DataFlavor;
import java.awt.datatransfer.Transferable;
import java.io.File;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.concurrent.Callable;

/**
 * Files copied in the system's file manager, for the Data Packs screen's Ctrl+V: LWJGL 2 (Forge) reports no files dropped
 * on the window. Java's own clipboard, the one 1.12.2's text boxes paste from; no call into the system. Read only when the
 * player presses the keys.
 *
 * @since 1.9.2
 */
public final class ClipboardFiles {

    /** For the self-test, which must leave the player's clipboard alone. */
    private static volatile Callable<Transferable> source = ClipboardFiles::system;

    private ClipboardFiles() {
    }

    private static Transferable system() {
        return Toolkit.getDefaultToolkit().getSystemClipboard().getContents(null);
    }

    /**
     * @return the copied files; empty when something else is there
     * @throws Exception if the clipboard cannot be read now (another program has it open)
     */
    public static List<File> read() throws Exception {
        Transferable copied = source.call();
        if (copied == null || !copied.isDataFlavorSupported(DataFlavor.javaFileListFlavor)) {
            return Collections.emptyList();
        }
        List<File> files = new ArrayList<File>();
        for (Object file : (List<?>) copied.getTransferData(DataFlavor.javaFileListFlavor)) {
            files.add((File) file);
        }
        return files;
    }

    public static Callable<Transferable> source() {
        return source;
    }

    public static void setSource(Callable<Transferable> value) {
        source = value;
    }
}
