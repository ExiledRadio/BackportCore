package com.exiledradio.backportcore.loot;

import com.exiledradio.backportcore.structure.DataPacks;
import com.exiledradio.backportcore.structure.WorldFiles;

import com.google.gson.JsonElement;

import net.minecraft.util.ResourceLocation;

import java.util.Comparator;
import java.util.Iterator;
import java.util.Map;
import java.util.TreeMap;

/**
 * Where loot modifier files are: {@code data/<ns>/loot_modifiers/<path>.json} (id {@code <ns>:<path>}) in every mod jar
 * and class path folder, in the structure packs, and in the packs in {@code config/backportcore/loot_modifiers/} (each
 * a folder, {@code .zip} or {@code .jar} laid out like a data pack). A pack's file replaces a jar's of the same id, and
 * the open world's own packs' ({@code <world>/datapacks/}, since 1.9.0) replace those.
 *
 * <p>Today's index files ({@code forge} and {@code neoforge}'s {@code global_loot_modifiers.json}) are skipped: every
 * file is a modifier here.
 *
 * @since 1.6.0
 */
final class LootModifierFiles {

    static final String DROP_IN = "backportcore/loot_modifiers";
    static final String FOLDER = "loot_modifiers";

    private LootModifierFiles() {
    }

    static Map<ResourceLocation, JsonElement> read() {
        Map<ResourceLocation, JsonElement> files = DataPacks.listJson(FOLDER, LootModifiers.dropInFolder(), "Loot modifier pack");
        // The open world's own packs, on top (1.9.0).
        for (Map.Entry<ResourceLocation, DataPacks.Sourced> e : WorldFiles.json(FOLDER).entrySet()) {
            files.put(e.getKey(), e.getValue().json);
        }
        for (Iterator<ResourceLocation> it = files.keySet().iterator(); it.hasNext(); ) {
            if ("global_loot_modifiers".equals(it.next().getPath())) {
                it.remove();
            }
        }
        // By id, so the order does not depend on the class path.
        Map<ResourceLocation, JsonElement> sorted = new TreeMap<ResourceLocation, JsonElement>(Comparator.comparing(ResourceLocation::toString));
        sorted.putAll(files);
        return sorted;
    }
}
