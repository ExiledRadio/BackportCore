package com.exiledradio.backportcore.join;

/**
 * A lore line that is a translation key of a data pack's item, after its style's section-sign codes. 1.12.2's lore is
 * plain text: Core's clients translate the line as they draw it, the others get the server's words.
 *
 * @since 1.9.0
 */
public final class LoreKey {

    private LoreKey() {
    }

    /** @return where the key begins in the line, or -1 when it cannot be one */
    public static int at(String line) {
        int at = 0;
        while (at + 1 < line.length() && line.charAt(at) == '\u00a7') {
            at += 2;
        }
        return line.indexOf('.', at) > at && line.indexOf(' ', at) < 0 ? at : -1;
    }
}
