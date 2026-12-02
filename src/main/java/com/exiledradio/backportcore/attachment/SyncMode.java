package com.exiledradio.backportcore.attachment;

/** Which clients see an attachment's value. */
public enum SyncMode {

    /** The server keeps it to itself (the default). */
    NONE,

    /**
     * Everyone who can see the holder: an entity's trackers and, for a player, that player; a chunk's or tile
     * entity's watchers; everyone in a world's dimension.
     */
    TRACKING,

    /**
     * Only the player who is the holder (a player's mana bar). On anything that is not a player there is no owner,
     * so nothing is sent.
     */
    OWNER
}
