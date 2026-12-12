package com.exiledradio.backportcore.presentation.versions;

import javax.annotation.Nullable;

/**
 * Whose the window's title is. Core's (1.15.2's) replaces the one the game itself set; once the window has a title
 * neither the game nor Core gave it, another mod or a pack named it, and Core leaves it for the rest of the session.
 *
 * @since 1.9.0
 */
public final class TitleOwner {

    @Nullable
    private String last;
    @Nullable
    private String ours;
    private boolean theirs;

    /**
     * @param now the window's title before any mod's pre-init, null when it cannot be read
     * @param other a mod that names the window is installed
     */
    public void start(@Nullable String now, boolean other) {
        this.last = now;
        this.theirs = other;
    }

    /** @return whether Core should call the window {@code title} now */
    public boolean set(@Nullable String now, String title) {
        if (this.theirs) {
            return false;
        }
        if (now != null && this.last != null && !now.equals(this.last)) {
            this.theirs = true;
            return false;
        }
        if (title.equals(this.ours)) {
            return false;
        }
        this.ours = title;
        this.last = title;
        return true;
    }
}
