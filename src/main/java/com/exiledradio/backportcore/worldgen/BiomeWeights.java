package com.exiledradio.backportcore.worldgen;

import org.apache.logging.log4j.Logger;

import javax.annotation.Nullable;
import java.util.HashMap;
import java.util.Map;
import java.util.function.Supplier;

/**
 * A backport's {@code biomes.weights} setting: how often each of its biomes generates, as {@code biome=number}. 1 is
 * the default share, 2 doubles it, 0.5 halves it, 0 turns the biome off. A key may carry a namespace, which is
 * ignored; a missing or unreadable entry is 1 (an unreadable one is logged). Read when chunks are generated, so it
 * changes only chunks generated afterwards.
 *
 * <p>Every backport that adds a biome has the setting, in its own config under its own key (Nether Update's nether
 * biomes started it). Caves &amp; Cliffs, Game Drops, Trails &amp; Tales, Tricky Trials and Wild Update each had a copy
 * of this class until Core 1.6.0; each now makes one of these with its config field and logger:
 *
 * <pre>{@code
 * public static final BiomeWeights WEIGHTS = new BiomeWeights(() -> ModConfig.biomes.weights, LOGGER);
 * double w = WEIGHTS.get("cherry_grove");
 * }</pre>
 *
 * <p>{@link #hit} turns a "one in N" placement rule into a weighted one that keeps today's map at weight 1.
 */
public final class BiomeWeights {

    private final Supplier<String[]> lines;
    private final Logger log;

    /** The array the cached weights were read from: Forge's config sync puts a new array in the field. */
    private String[] read;
    private Map<String, Double> cache = new HashMap<String, Double>();

    /**
     * @param lines the config field, read on every call (a sync replaces the array)
     * @param log   the owner's logger, for unreadable entries
     */
    public BiomeWeights(Supplier<String[]> lines, Logger log) {
        this.lines = lines;
        this.log = log;
    }

    /** @return the weight for {@code name} (no namespace); 1 when it is missing or unreadable. Cached per array. */
    public double get(String name) {
        String[] current = this.lines.get();
        synchronized (this) {
            if (current != this.read) {
                this.read = current;
                this.cache = new HashMap<String, Double>();
            }
            Double w = this.cache.get(name);
            if (w == null) {
                w = parse(current, name, this.log);
                this.cache.put(name, w);
            }
            return w;
        }
    }

    /**
     * @return the weight for {@code name} (no namespace) in these lines, uncached; 1 when it is missing or unreadable.
     *         The last entry for a name wins.
     */
    public static double parse(@Nullable String[] lines, String name, Logger log) {
        double out = 1.0D;
        if (lines == null) {
            return out;
        }
        for (String line : lines) {
            if (line == null) {
                continue;
            }
            int eq = line.indexOf('=');
            if (eq < 0) {
                continue;
            }
            String key = line.substring(0, eq).trim();
            int colon = key.indexOf(':');
            if (colon >= 0) {
                key = key.substring(colon + 1);
            }
            if (!key.equals(name)) {
                continue;
            }
            try {
                double w = Double.parseDouble(line.substring(eq + 1).trim());
                if (w >= 0.0D && !Double.isNaN(w) && !Double.isInfinite(w)) {
                    out = w;
                } else {
                    log.warn("biomes.weights: '{}' is not a number 0 or more", line);
                }
            } catch (NumberFormatException e) {
                log.warn("biomes.weights: '{}' is not 'biome=number'", line);
            }
        }
        return out;
    }

    /**
     * A "one in {@code chance}" rule under weight {@code w}: the default roll alone at 1; at less than 1 a subset of the
     * default hits ({@code u < w}); at more than 1 every default hit and more, a share of {@code w / chance} (capped at
     * all). {@code u} is an extra uniform draw in [0, 1), not read when {@code w == 1}.
     */
    public static boolean hit(boolean rolled, int chance, double w, double u) {
        if (w == 1.0D) {
            return rolled;
        }
        if (w < 1.0D) {
            return rolled && u < w;
        }
        return rolled || u < (w - 1.0D) / (chance - 1);
    }

    /** A uniform number in [0, 1) from a hash's top 53 bits. */
    public static double unit(long hash) {
        return (hash >>> 11) * 0x1.0p-53;
    }
}
