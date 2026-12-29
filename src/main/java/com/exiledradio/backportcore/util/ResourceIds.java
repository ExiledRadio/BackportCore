package com.exiledradio.backportcore.util;

import net.minecraft.util.ResourceLocation;

/**
 * Reads {@code ns:path} as today's game does. 1.12.2's {@code new ResourceLocation("h:init")} folds a one-letter
 * namespace into {@code minecraft} (it only splits when the colon is past index 1), so a pack's {@code data/h/} would
 * never be found; this always builds the id from its two halves.
 *
 * @since 1.9.0
 */
public final class ResourceIds {

    private ResourceIds() {
    }

    /** {@code ns:path}, or {@code path} (and {@code :path}) as {@code minecraft:path}. */
    public static ResourceLocation of(String s) {
        int colon = s.indexOf(':');
        if (colon < 0) {
            return new ResourceLocation("minecraft", s);
        }
        return new ResourceLocation(colon == 0 ? "minecraft" : s.substring(0, colon), s.substring(colon + 1));
    }

    /**
     * The id with its namespace written out: {@code stone} becomes {@code minecraft:stone}, and an id with a colon anywhere
     * stays as it is.
     */
    public static String full(String id) {
        return id.indexOf(':') < 0 ? "minecraft:" + id : id;
    }
}
