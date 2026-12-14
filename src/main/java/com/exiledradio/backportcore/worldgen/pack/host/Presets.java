package com.exiledradio.backportcore.worldgen.pack.host;

import javax.annotation.Nullable;
import java.util.Locale;

/** The world types that are one of today's presets. */
public final class Presets {
    private Presets() {
    }

    /** @param type a world type's name, in any case */
    @Nullable
    static String of(String type) {
        switch (type.toLowerCase(Locale.ROOT)) {
            case "":
            case "default":
            case "default_1_1":
            case "cavesandcliffs":
                return "minecraft:normal";
            case "largebiomes":
                return "minecraft:large_biomes";
            case "amplified":
                return "minecraft:amplified";
            default:
                return null;
        }
    }
}
