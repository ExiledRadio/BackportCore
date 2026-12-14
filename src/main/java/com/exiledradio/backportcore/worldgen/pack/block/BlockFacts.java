package com.exiledradio.backportcore.worldgen.pack.block;

import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * How today's block states behave where world generation asks: solid, sturdy sides, light, what they stand on. From
 * {@code block_facts.txt}: {@code name|what it stands on|n*facts,...}, its states in the order of {@code blocks.txt},
 * the last property changing first, the facts a number in base 36.
 */
final class BlockFacts {
    /** A block of another mod: a plain full cube. */
    private static final long CUBE = 2L | 8L | 16L | 63L << 6 | 63L << 12 | 63L << 18 | 63L << 24 | 1L << 30 | 1L << 31 | 1L << 37 | 15L << 38;
    private static final Map<String, long[]> FACTS = new HashMap<String, long[]>();
    private static final Map<String, String> GROUND = new HashMap<String, String>();

    static {
        try (InputStream in = BlockFacts.class.getResourceAsStream("/assets/backportcore/worldgen/block_facts.txt")) {
            if (in == null) {
                throw new IOException("block_facts.txt is missing");
            }
            BufferedReader r = new BufferedReader(new InputStreamReader(in, StandardCharsets.UTF_8));
            for (String line = r.readLine(); line != null; line = r.readLine()) {
                String[] parts = line.trim().split("\\|");
                if (parts.length < 3) {
                    continue;
                }
                String[] runs = parts[2].split(",");
                int size = 0;
                for (String run : runs) {
                    int star = run.indexOf('*');
                    size += star < 0 ? 1 : Integer.parseInt(run.substring(0, star));
                }
                long[] facts = new long[size];
                int at = 0;
                for (String run : runs) {
                    int star = run.indexOf('*');
                    int n = star < 0 ? 1 : Integer.parseInt(run.substring(0, star));
                    long value = Long.parseLong(run.substring(star + 1), 36);
                    for (int i = 0; i < n; i++) {
                        facts[at++] = value;
                    }
                }
                FACTS.put("minecraft:" + parts[0], facts);
                GROUND.put("minecraft:" + parts[0], parts[1].intern());
            }
        } catch (IOException e) {
            throw new IllegalStateException("what today's blocks are like can't be read", e);
        }
    }

    private BlockFacts() {
    }

    static long of(String block, Map<String, String> props) {
        long[] facts = FACTS.get(block);
        if (facts == null) {
            return CUBE;
        }
        int index = 0;
        for (Map.Entry<String, List<String>> e : BlockTable.properties(block).entrySet()) {
            index = index * e.getValue().size() + Math.max(0, e.getValue().indexOf(props.get(e.getKey())));
        }
        return facts[index];
    }

    static String ground(String block) {
        String rule = GROUND.get(block);
        return rule == null ? "always" : rule;
    }
}
