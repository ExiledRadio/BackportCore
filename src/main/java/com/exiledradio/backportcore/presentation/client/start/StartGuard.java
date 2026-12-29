package com.exiledradio.backportcore.presentation.client.start;

import java.io.File;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;

/**
 * Whether the window drawn by the game's thread may show, from how the last starts ended. A start that ends before the
 * title screen leaves its note. After two of them in a row one start goes without the window: if that one gets through,
 * the window is to blame and stays off until Core is updated; if it does not, something else is, and the count starts over.
 */
final class StartGuard {

    private static final int TRIES = 2;

    private final File file;
    private final String version;
    private boolean without;

    StartGuard(File file, String version) {
        this.file = file;
        this.version = version;
    }

    /** @return true when the window may show in this start */
    boolean begin() {
        String[] note = read().split(" ");
        String what = note.length == 2 && note[1].equals(this.version) ? note[0] : "";
        if (what.equals("off")) {
            return false;
        }
        int died = what.equals("died1") ? 1 : what.equals("died2") ? 2 : 0;
        if (died >= TRIES) {
            this.without = true;
            write("without");
            return false;
        }
        // Counted as ended early until it is not.
        return write("died" + (died + 1));
    }

    /** The game reached its title screen. */
    void started() {
        if (this.without) {
            write("off");
        } else if (!read().startsWith("off")) {
            this.file.delete();
        }
    }

    private String read() {
        try {
            return this.file.isFile() ? new String(Files.readAllBytes(this.file.toPath()), StandardCharsets.UTF_8).trim() : "";
        } catch (IOException e) {
            return "";
        }
    }

    /** @return false when it could not be written: without a note a broken start would never be noticed */
    private boolean write(String what) {
        try {
            this.file.getParentFile().mkdirs();
            Files.write(this.file.toPath(), (what + " " + this.version).getBytes(StandardCharsets.UTF_8));
            return true;
        } catch (IOException e) {
            return false;
        }
    }
}
