package com.exiledradio.backportcore.structure;

import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;

import javax.annotation.Nullable;

/**
 * The Flattening table read forwards: a 1.12.2 block state's name today, with its properties as 1.13 wrote them
 * (client.modernpacks.ModernBlockModels reads a modern pack's block states by it). Since 1.8.0.
 */
public final class LegacyStates {

    /** A block state by today's name: {@code minecraft:white_wool}, its properties. */
    public static final class Modern {
        public final String name;
        public final Map<String, String> props;

        Modern(String name, Map<String, String> props) {
            this.name = name;
            this.props = Collections.unmodifiableMap(props);
        }
    }

    private static Map<String, Modern> index;

    private LegacyStates() {
    }

    /**
     * @param legacyName a 1.12.2 block, as {@code minecraft:wool}
     * @param props all its properties, as {@code IBlockState.getProperties} names them
     * @return the state it became, or null when the table has no such state
     */
    @Nullable
    public static Modern modern(String legacyName, Map<String, String> props) {
        return index().get(key(legacyName, props));
    }

    /**
     * @param legacyName a 1.12.2 item, as {@code minecraft:dye}
     * @return today's name of that item and metadata ({@code minecraft:bone_meal}), or null when its name and metadata
     *         did not change
     */
    @Nullable
    public static String modernItem(String legacyName, int meta) {
        return ModernItems.modernName(legacyName, meta);
    }

    /** @return the properties of today's block's default state (1.16.5's), or an empty map */
    public static Map<String, String> defaults(String modernName) {
        return Flattening.defaults(modernName);
    }

    private static String key(String name, Map<String, String> props) {
        return name + new TreeMap<String, String>(props);
    }

    private static synchronized Map<String, Modern> index() {
        if (index == null) {
            Map<String, Modern> out = new HashMap<String, Modern>();
            for (Map.Entry<String, List<Flattening.Entry>> e : Flattening.all().entrySet()) {
                for (Flattening.Entry entry : e.getValue()) {
                    Modern m = new Modern(e.getKey(), entry.modern);
                    for (Map<String, String> legacy : entry.legacy) {
                        String k = key(entry.legacyName, legacy);
                        if (!out.containsKey(k)) {
                            out.put(k, m);
                        }
                    }
                }
            }
            index = out;
        }
        return index;
    }
}
