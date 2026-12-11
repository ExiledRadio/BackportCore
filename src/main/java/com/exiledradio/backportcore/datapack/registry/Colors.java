package com.exiledradio.backportcore.datapack.registry;

import java.util.HashMap;
import java.util.Locale;
import java.util.Map;

/** Text component colors: {@code #RRGGBB} or one of the sixteen names. @since 1.9.0 */
final class Colors {

    private static final Map<String, Integer> NAMED = new HashMap<String, Integer>();

    static {
        Object[] t = {"black", 0x000000, "dark_blue", 0x0000AA, "dark_green", 0x00AA00, "dark_aqua", 0x00AAAA,
                "dark_red", 0xAA0000, "dark_purple", 0xAA00AA, "gold", 0xFFAA00, "gray", 0xAAAAAA, "dark_gray", 0x555555,
                "blue", 0x5555FF, "green", 0x55FF55, "aqua", 0x55FFFF, "red", 0xFF5555, "light_purple", 0xFF55FF,
                "yellow", 0xFFFF55, "white", 0xFFFFFF};
        for (int i = 0; i < t.length; i += 2) {
            NAMED.put((String) t[i], (Integer) t[i + 1]);
        }
    }

    private Colors() {
    }

    static int parse(String color, int fallback) {
        String c = color.trim().toLowerCase(Locale.ROOT);
        if (c.startsWith("#") && c.length() == 7) {
            try {
                return Integer.parseInt(c.substring(1), 16);
            } catch (NumberFormatException e) {
                return fallback;
            }
        }
        Integer named = NAMED.get(c);
        return named == null ? fallback : named;
    }
}
