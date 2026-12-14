package com.exiledradio.backportcore.worldgen.pack.feature;

/** Where structure templates come from: the packs' {@code structure} folders, which only the host can read. */
public interface Templates {
    /** A template by its id, with its namespace; null when there is none. It is asked for again and again. */
    Template template(String id);
}
