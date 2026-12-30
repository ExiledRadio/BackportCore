package com.exiledradio.backportcore.waterlog;

/** Which liquids blocks can hold, with Core's own waterlogging (setting {@code waterlogging.liquids}). */
public enum KeptLiquids {
    /** Current Java: water sources. */
    WATER,
    /** Lava and every other mod's fluid too. */
    ALL
}
