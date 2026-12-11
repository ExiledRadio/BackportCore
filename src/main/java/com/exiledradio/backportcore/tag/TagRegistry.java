package com.exiledradio.backportcore.tag;

import java.util.Arrays;
import java.util.Collections;
import java.util.List;

/**
 * The registries tags exist for, and their folders under {@code data/<ns>/tags/}: today's name, read after the plural
 * name 1.13-1.20 used.
 *
 * @since 1.6.0
 */
public enum TagRegistry {
    BLOCK("blocks", "block"),
    ITEM("items", "item"),
    ENTITY_TYPE("entity_types", "entity_type"),
    FLUID("fluids", "fluid"),
    /** Read through {@link com.exiledradio.backportcore.structure.DataTags}, as structures have always read them. */
    BIOME("worldgen/biome"),
    /** 1.21's enchantment tags ({@code exclusive_set/armor}, {@code in_enchanting_table}). Since 1.9.0. */
    ENCHANTMENT("enchantment");

    private final List<String> folders;

    TagRegistry(String... folders) {
        this.folders = Collections.unmodifiableList(Arrays.asList(folders));
    }

    /** @return the tag folders, older first */
    public List<String> folders() {
        return this.folders;
    }

    /** @return today's folder ({@code block}, {@code worldgen/biome}) */
    public String folder() {
        return this.folders.get(this.folders.size() - 1);
    }

    @Override
    public String toString() {
        return folder();
    }
}
