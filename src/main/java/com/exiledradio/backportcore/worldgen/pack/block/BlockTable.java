package com.exiledradio.backportcore.worldgen.pack.block;

import java.io.BufferedReader;
import java.io.IOException;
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

/**
 * What today's blocks are called and which properties they have. The list is {@code blocks.txt}: a line a block,
 * {@code name prop=value,*own,value ...}, the block's own value starred; minecraft's without their namespace.
 */
public final class BlockTable {
    private static final Map<String, Map<String, String>> OWN = new LinkedHashMap<String, Map<String, String>>();
    private static final Map<String, Map<String, List<String>>> VALUES = new HashMap<String, Map<String, List<String>>>();
    private static final Set<String> WET = new HashSet<String>(Arrays.asList("minecraft:seagrass", "minecraft:tall_seagrass", "minecraft:kelp",
            "minecraft:kelp_plant", "minecraft:bubble_column"));

    static {
        try (InputStream in = BlockTable.class.getResourceAsStream("/assets/backportcore/worldgen/blocks.txt")) {
            if (in == null) {
                throw new IOException("blocks.txt is missing");
            }
            BufferedReader r = new BufferedReader(new InputStreamReader(in, StandardCharsets.UTF_8));
            for (String line = r.readLine(); line != null; line = r.readLine()) {
                line = line.trim();
                if (line.isEmpty()) {
                    continue;
                }
                String[] parts = line.split(" ");
                Map<String, String> own = new TreeMap<String, String>();
                Map<String, List<String>> values = new LinkedHashMap<String, List<String>>();
                for (int i = 1; i < parts.length; i++) {
                    int eq = parts[i].indexOf('=');
                    String property = parts[i].substring(0, eq);
                    String[] list = parts[i].substring(eq + 1).split(",");
                    for (int j = 0; j < list.length; j++) {
                        if (list[j].startsWith("*")) {
                            list[j] = list[j].substring(1);
                            own.put(property, list[j]);
                        }
                    }
                    values.put(property, Arrays.asList(list));
                }
                OWN.put("minecraft:" + parts[0], own);
                VALUES.put("minecraft:" + parts[0], values);
            }
        } catch (IOException e) {
            throw new IllegalStateException("today's blocks can't be read", e);
        }
    }

    private BlockTable() {
    }

    public static boolean knows(String id) {
        return OWN.containsKey(id);
    }

    public static Set<String> names() {
        return Collections.unmodifiableSet(OWN.keySet());
    }

    static Map<String, String> defaults(String id) {
        Map<String, String> own = OWN.get(id);
        return own == null ? Collections.<String, String>emptyMap() : own;
    }

    static boolean allows(String id, String property, String value) {
        Map<String, List<String>> values = VALUES.get(id);
        if (values == null) {
            return true;
        }
        List<String> list = values.get(property);
        return list != null && list.contains(value);
    }

    /** The values a property of a block can have, or null. */
    public static List<String> values(String id, String property) {
        Map<String, List<String>> values = VALUES.get(id);
        return values == null ? null : values.get(property);
    }

    /** A block's properties and their values, in today's order. */
    static Map<String, List<String>> properties(String id) {
        return VALUES.get(id);
    }

    /** Every state of every block, in today's order. */
    public static List<State> states() {
        List<State> out = new java.util.ArrayList<State>();
        for (String id : OWN.keySet()) {
            List<Map<String, String>> all = new java.util.ArrayList<Map<String, String>>();
            all.add(new TreeMap<String, String>());
            for (Map.Entry<String, List<String>> e : VALUES.get(id).entrySet()) {
                List<Map<String, String>> more = new java.util.ArrayList<Map<String, String>>();
                for (Map<String, String> before : all) {
                    for (String value : e.getValue()) {
                        Map<String, String> props = new TreeMap<String, String>(before);
                        props.put(e.getKey(), value);
                        more.add(props);
                    }
                }
                all = more;
            }
            for (Map<String, String> props : all) {
                out.add(State.of(id, props));
            }
        }
        return out;
    }

    static boolean alwaysWet(String id) {
        return WET.contains(id);
    }
}
