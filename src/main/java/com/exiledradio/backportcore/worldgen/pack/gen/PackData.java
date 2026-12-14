package com.exiledradio.backportcore.worldgen.pack.gen;

import com.exiledradio.backportcore.worldgen.pack.density.Fns;
import com.google.gson.JsonElement;

import java.util.List;

/** A world's data packs, today's own data under them. */
public interface PackData extends Fns.Files {

    /** Every pack's file of a tag, the lowest first; {@code kind} is {@code block}, {@code worldgen/biome} ... */
    List<JsonElement> tags(String kind, String id);

    /** A file outside {@code worldgen}: {@code dimension}, {@code dimension_type}. Null when there is none. */
    JsonElement other(String folder, String id);

    /** The ids of every file in a folder of {@code worldgen}. */
    List<String> ids(String folder);
}
