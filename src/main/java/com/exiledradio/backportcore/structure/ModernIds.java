package com.exiledradio.backportcore.structure;

import com.exiledradio.backportcore.BackportCore;

import javax.annotation.Nullable;
import java.io.BufferedReader;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.Arrays;
import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;
import java.util.TreeSet;

/**
 * What today's game accepts, for {@link ModernExport}: every block with its properties and default state, and the
 * ids of its items, block entities, entities, enchantments and potions. Read from {@code structure/modern_blocks.txt}
 * and {@code structure/modern_ids.txt}, built by {@code tools/flattening/modern.py} from the newest release's data
 * report (26.3, DataVersion 5023). Since 1.6.0.
 */
public final class ModernIds {

    /** One block of today's game. */
    static final class BlockDef {
        /** Each property's values, in the game's order. */
        final Map<String, List<String>> values;
        final Map<String, String> defaults;

        BlockDef(Map<String, List<String>> values, Map<String, String> defaults) {
            this.values = values;
            this.defaults = defaults;
        }
    }

    private static Map<String, BlockDef> blocks;
    private static Map<String, Set<String>> ids;
    private static String version = "26.3";
    private static int dataVersion = 5023;

    private ModernIds() {
    }

    /** @return the DataVersion the tables are from (26.3's 5023): what an exported file says it is */
    public static int dataVersion() {
        blocks();
        return dataVersion;
    }

    /** @return the game version the tables are from, {@code 26.3} */
    public static String version() {
        blocks();
        return version;
    }

    /** @return true if today's game has this block */
    public static boolean hasBlock(String name) {
        return blocks().containsKey(name);
    }

    @Nullable
    static BlockDef block(String name) {
        return blocks().get(name);
    }

    /** @return true if today's game has this id of the kind ({@code item}, {@code block_entity}, {@code entity}, {@code enchantment}, {@code potion}) */
    public static boolean has(String kind, String name) {
        Set<String> set = ids().get(kind);
        return set != null && set.contains(name);
    }

    /** @return every id of the kind (see {@link #has}), sorted. Since 1.9.0. */
    public static Set<String> names(String kind) {
        Set<String> set = ids().get(kind);
        return set == null ? Collections.<String>emptySet() : new TreeSet<String>(set);
    }

    /** @return every block of today's game, sorted. Since 1.9.0. */
    public static Set<String> blockNames() {
        return new TreeSet<String>(blocks().keySet());
    }

    /**
     * Today's properties for a block: every property it has, the given value where today's game accepts it, else the
     * default. Walls' {@code true}/{@code false} sides (1.13 to 1.15) become {@code low}/{@code none}. Sorted by key, as
     * today's game writes them.
     *
     * @return the properties; the given ones, sorted, for a block today's game does not have
     */
    public static Map<String, String> normalize(String name, Map<String, String> props) {
        BlockDef def = block(name);
        Map<String, String> out = new TreeMap<String, String>();
        if (def == null) {
            out.putAll(props);
            return out;
        }
        for (Map.Entry<String, List<String>> e : def.values.entrySet()) {
            String key = e.getKey();
            String have = props.get(key);
            if (have != null && !e.getValue().contains(have) && e.getValue().contains("low")) {
                have = "true".equals(have) ? "low" : "false".equals(have) ? "none" : have;
            }
            out.put(key, have != null && e.getValue().contains(have) ? have : def.defaults.get(key));
        }
        return out;
    }

    /** @return true if every given property is one today's block has, with a value it accepts */
    static boolean accepts(String name, Map<String, String> props) {
        BlockDef def = block(name);
        if (def == null) {
            return false;
        }
        for (Map.Entry<String, String> e : props.entrySet()) {
            List<String> values = def.values.get(e.getKey());
            if (values == null || !values.contains(e.getValue())) {
                return false;
            }
        }
        return true;
    }

    private static synchronized Map<String, BlockDef> blocks() {
        if (blocks == null) {
            blocks = loadBlocks();
        }
        return blocks;
    }

    private static synchronized Map<String, Set<String>> ids() {
        if (ids == null) {
            ids = loadIds();
        }
        return ids;
    }

    private static InputStream open(String file) {
        return ModernIds.class.getResourceAsStream("/assets/" + BackportCore.MOD_ID + "/structure/" + file);
    }

    private static Map<String, BlockDef> loadBlocks() {
        Map<String, BlockDef> out = new HashMap<String, BlockDef>();
        InputStream in = open("modern_blocks.txt");
        if (in == null) {
            BackportCore.LOGGER.error("Today's block list structure/modern_blocks.txt is missing from the jar; exported structures keep "
                    + "every property as converted.");
            return out;
        }
        try (BufferedReader reader = new BufferedReader(new InputStreamReader(in, StandardCharsets.UTF_8))) {
            String line;
            while ((line = reader.readLine()) != null) {
                if (line.startsWith("#version ")) {
                    String[] v = line.split(" ");
                    version = v[1];
                    dataVersion = Integer.parseInt(v[2]);
                    continue;
                }
                if (line.isEmpty() || line.charAt(0) == '#') {
                    continue;
                }
                String[] cells = line.split("\t", -1);
                Map<String, List<String>> values = new LinkedHashMap<String, List<String>>();
                if (cells.length > 1 && !cells[1].isEmpty()) {
                    for (String prop : cells[1].split(";")) {
                        int eq = prop.indexOf('=');
                        values.put(prop.substring(0, eq), Arrays.asList(prop.substring(eq + 1).split(",")));
                    }
                }
                Map<String, String> defaults = new LinkedHashMap<String, String>();
                if (cells.length > 2 && !cells[2].isEmpty()) {
                    for (String pair : cells[2].split(",")) {
                        int eq = pair.indexOf('=');
                        defaults.put(pair.substring(0, eq), pair.substring(eq + 1));
                    }
                }
                out.put(cells[0], new BlockDef(Collections.unmodifiableMap(values), Collections.unmodifiableMap(defaults)));
            }
        } catch (Exception e) {
            BackportCore.LOGGER.error("Could not read today's block list structure/modern_blocks.txt.", e);
        }
        return out;
    }

    private static Map<String, Set<String>> loadIds() {
        Map<String, Set<String>> out = new HashMap<String, Set<String>>();
        InputStream in = open("modern_ids.txt");
        if (in == null) {
            BackportCore.LOGGER.error("Today's ids structure/modern_ids.txt are missing from the jar.");
            return out;
        }
        try (BufferedReader reader = new BufferedReader(new InputStreamReader(in, StandardCharsets.UTF_8))) {
            String line;
            while ((line = reader.readLine()) != null) {
                if (line.isEmpty() || line.charAt(0) == '#') {
                    continue;
                }
                int sp = line.indexOf(' ');
                String kind = line.substring(0, sp);
                Set<String> set = out.get(kind);
                if (set == null) {
                    set = new HashSet<String>();
                    out.put(kind, set);
                }
                set.add(line.substring(sp + 1));
            }
        } catch (Exception e) {
            BackportCore.LOGGER.error("Could not read today's ids structure/modern_ids.txt.", e);
        }
        return out;
    }
}
