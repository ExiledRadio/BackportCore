package com.exiledradio.backportcore.worldgen.pack.gen;

import com.google.gson.JsonElement;

import java.util.List;

/** One data pack's files, or the game's own. */
public interface Layer {

    /** The file {@code data/<namespace>/<folder>/<path>.json}, or null. */
    JsonElement json(String namespace, String folder, String path);

    /** The ids of every file in a folder, of all namespaces. */
    List<String> ids(String folder);

    /** Whether the pack hides the file of every pack under it: {@code pack.mcmeta}'s {@code filter}. */
    default boolean hides(String namespace, String path) {
        return false;
    }
}
