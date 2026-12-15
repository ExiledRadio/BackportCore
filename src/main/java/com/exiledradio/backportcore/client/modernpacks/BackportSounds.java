package com.exiledradio.backportcore.client.modernpacks;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

import com.exiledradio.backportcore.BackportCore;

import net.minecraftforge.fml.relauncher.Side;
import net.minecraftforge.fml.relauncher.SideOnly;

/**
 * The backports' own sound files, by the vanilla file a modern pack replaces for the same sound.
 *
 * <p>The backports keep vanilla's sound files at vanilla's paths ({@code cavesandcliffsbackport:sounds/music/game/an_ordinary_day.ogg}
 * is vanilla's {@code sounds/music/game/an_ordinary_day.ogg}), so a pack's vanilla file plays for the backport's. Core keeps its
 * copies under {@code modern/} and {@code shared/}; Village &amp; Pillage keeps 1.14's note block instruments under
 * {@code block/note_block/}, where vanilla has {@code note/}. 1.21.6 moved the glow squid's, pufferfish's and squid's squirt
 * files from {@code entity/} to {@code mob/}: either is tried, so packs made before and after both play. Every other file
 * the backports ship (checked against 26.4's) has the same path as vanilla's.
 */
@SideOnly(Side.CLIENT)
final class BackportSounds {

    /** Folders vanilla moved since the backports took the older one: {backport's: today's}. */
    private static final String[][] MOVED = {
            {"entity/glow_squid/", "mob/glow_squid/"},
            {"entity/pufferfish/", "mob/pufferfish/"},
            {"entity/squid/", "mob/squid/"},
    };

    private BackportSounds() {
    }

    /**
     * @param name the sound file under {@code sounds/}, without {@code .ogg} ({@code music/game/an_ordinary_day})
     * @return the vanilla files (most likely first) that may stand for backport sound file {@code ns:name}
     */
    static List<String> vanillaNames(String ns, String name) {
        if (!BackportTextures.namespaces().contains(ns)) {
            return Collections.emptyList();
        }
        if (BackportCore.MOD_ID.equals(ns) && (name.startsWith("modern/") || name.startsWith("shared/"))) {
            name = name.substring(name.indexOf('/') + 1);
        }
        if (name.startsWith("block/note_block/")) {
            name = "note/" + name.substring("block/note_block/".length());
        }
        List<String> out = new ArrayList<>(2);
        for (String[] m : MOVED) {
            if (name.startsWith(m[0])) {
                out.add(m[1] + name.substring(m[0].length()));
            }
        }
        out.add(name);
        return out;
    }
}
