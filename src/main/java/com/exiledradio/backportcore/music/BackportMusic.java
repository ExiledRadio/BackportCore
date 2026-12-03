package com.exiledradio.backportcore.music;

import net.minecraftforge.fml.common.Loader;

/**
 * Backport Music (Core 1.7.0): the optional jar that carries the backports' music tracks and music disc audio.
 *
 * <p>The tracks moved out of the backports so that a code fix no longer means downloading some 400 MB of unchanged
 * music again. Backport Music keeps every file at its old path ({@code assets/<backport>/sounds/music/...},
 * {@code .../sounds/records/...}) and adds the files to the same sound events through its own {@code sounds.json}
 * parts, so every sound event, jukebox disc and resource-pack override keeps its name. The backports still register
 * every music event; without Backport Music those events simply have no sounds:
 * <ul>
 *   <li>Core's music ticker skips a version's choice that has nothing to play and keeps the earlier choice (the game
 *       music), {@code GameMusic.situational};</li>
 *   <li>the menu-music pool leaves out tracks whose file is not installed ({@code MenuMusicPlayer});</li>
 *   <li>a backport sound that has nothing to play (a music disc in a jukebox) is dropped quietly before vanilla's
 *       sound manager logs it ({@code MusicSilence});</li>
 *   <li>the title screen says it is missing, with a link, until hidden ({@code MusicNotice}).</li>
 * </ul>
 */
public final class BackportMusic {

    /** Backport Music's mod id. */
    public static final String MOD_ID = "backportmusic";

    /**
     * Where the title-screen notice links to by default ({@code presentation.musicDownloadLink} overrides it).
     * TODO: point this at Backport Music's CurseForge page once it exists; the slug here is a placeholder.
     */
    public static final String DEFAULT_DOWNLOAD_URL = "https://www.curseforge.com/minecraft/mc-mods/backport-music";

    /** The backports whose music, discs included, Backport Music carries. */
    public static final String[] MUSIC_OWNERS = {
            "cavesandcliffsbackport", "gamedropsbackport", "netherupdatebackport", "trailsandtalesbackport",
            "trickytrialsbackport", "updateaquaticbackport", "wildupdatebackport",
    };

    private BackportMusic() {
    }

    /** @return true when the Backport Music jar is installed */
    public static boolean installed() {
        return Loader.isModLoaded(MOD_ID);
    }

    /** @return true when a backport whose music Backport Music carries is installed */
    public static boolean anyOwnerInstalled() {
        for (String owner : MUSIC_OWNERS) {
            if (Loader.isModLoaded(owner)) {
                return true;
            }
        }
        return false;
    }

    /** @return true for a namespace of a backport whose music Backport Music carries */
    public static boolean isOwner(String namespace) {
        for (String owner : MUSIC_OWNERS) {
            if (owner.equals(namespace)) {
                return true;
            }
        }
        return false;
    }
}
