package com.exiledradio.backportcore.structure;

import java.util.Collections;
import java.util.HashMap;
import java.util.LinkedHashMap;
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
        if ("minecraft:double_plant".equals(legacyName) && "upper".equals(props.get("half"))) {
            // The Flattening table sends every upper half to peony's (1.13's fixer then reads the lower half); a full
            // 1.12.2 state (getActualState) names its variant, so it becomes that plant's own top.
            String plant = DOUBLE_PLANT_TOPS.get(props.get("variant"));
            if (plant != null) {
                Map<String, String> half = new HashMap<String, String>();
                half.put("half", "upper");
                return new Modern(plant, half);
            }
        }
        return index().get(key(legacyName, props));
    }

    /** 1.12.2's {@code double_plant} variants and the blocks they became. */
    private static final Map<String, String> DOUBLE_PLANT_TOPS = new HashMap<String, String>();

    static {
        DOUBLE_PLANT_TOPS.put("sunflower", "minecraft:sunflower");
        DOUBLE_PLANT_TOPS.put("syringa", "minecraft:lilac");
        DOUBLE_PLANT_TOPS.put("double_grass", "minecraft:tall_grass");
        DOUBLE_PLANT_TOPS.put("double_fern", "minecraft:large_fern");
        DOUBLE_PLANT_TOPS.put("double_rose", "minecraft:rose_bush");
        DOUBLE_PLANT_TOPS.put("paeonia", "minecraft:peony");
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

    /**
     * @param modernName today's block, as {@code minecraft:oak_planks}
     * @param modernProps the properties asked for (others any)
     * @return the 1.12.2 blocks it was, each with the properties every matching 1.12.2 state of it shares
     *         ({@code minecraft:planks} {@code variant=oak}); empty when 1.12.2 had no such block
     */
    public static Map<String, Map<String, String>> legacyBlocks(String modernName, Map<String, String> modernProps) {
        Map<String, Map<String, String>> out = new LinkedHashMap<String, Map<String, String>>();
        for (Flattening.Entry e : Flattening.entries(modernName)) {
            boolean fits = true;
            for (Map.Entry<String, String> p : modernProps.entrySet()) {
                String v = e.modern.get(p.getKey());
                fits &= v == null || v.equals(p.getValue());
            }
            if (!fits) {
                continue;
            }
            for (Map<String, String> legacy : e.legacy) {
                Map<String, String> shared = out.get(e.legacyName);
                if (shared == null) {
                    out.put(e.legacyName, new TreeMap<String, String>(legacy));
                } else {
                    shared.entrySet().removeIf(s -> !s.getValue().equals(legacy.get(s.getKey())));
                }
            }
        }
        return out;
    }

    /** @return {id, meta} of the 1.12.2 item today's {@code modernName} was, or null when its name and metadata did not change */
    @Nullable
    public static Object[] legacyItem(String modernName) {
        return ModernItems.legacy(modernName);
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
