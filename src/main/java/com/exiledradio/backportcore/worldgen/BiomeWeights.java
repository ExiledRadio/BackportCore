package com.exiledradio.backportcore.worldgen;

import com.exiledradio.backportcore.BackportCore;
import com.exiledradio.backportcore.CoreConfig;

import net.minecraft.util.ResourceLocation;
import net.minecraft.world.biome.Biome;
import net.minecraftforge.common.BiomeDictionary;
import net.minecraftforge.fml.common.registry.ForgeRegistries;

import org.apache.logging.log4j.Logger;

import javax.annotation.Nullable;
import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * How often each of the family's biomes generates: Core's {@code biomes.weights} list, one line per biome as
 * {@code modid:biome=number}. 1 is the default share, 2 doubles it, 0.5 halves it, 0 turns the biome off. A line
 * without a namespace applies to every mod's biome of that name. A missing or unreadable line is the biome's
 * registered default (an unreadable one is logged). Read when chunks are generated, so it changes only chunks
 * generated afterwards.
 *
 * <p>Since Core 1.6.0 this is the one list: each backport registers its biomes while it constructs and reads them
 * back here, and Core's settings screen has a Biome Weights page with a slider for each one. Until then every
 * backport had its own {@code biomes.weights} in its own config; {@link com.exiledradio.backportcore.config.ConfigImport}
 * reads those across once.
 *
 * <pre>{@code
 * public static final BiomeWeights BIOME_WEIGHTS = BiomeWeights.of(MOD_ID)
 *         .register("cherry_grove", 1.0D, "trailsandtalesbackport:cherry_sapling");
 * double w = BIOME_WEIGHTS.get("cherry_grove");
 * }</pre>
 *
 * <p>{@link #hit} turns a "one in N" placement rule into a weighted one that keeps today's map at weight 1.
 */
public final class BiomeWeights {

    /** Where a biome generates: the Biome Weights page has a tab for each one that has a biome. */
    public enum Dimension {
        OVERWORLD, NETHER, END;

        /** @return its lang key on the settings page */
        public String langKey() {
            return "backportcore.settings.biomes.dimension." + name().toLowerCase(Locale.ENGLISH);
        }
    }

    /** One biome a backport registered: the Biome Weights page lists these. */
    public static final class Registered {
        public final String modid;
        public final String biome;
        public final double defaultWeight;
        /** The item shown beside the biome's mod on the settings page, as {@code modid:name}; may be empty. */
        public final String icon;
        /** As registered, or null: read from the biome registry ({@link #dimension()}). */
        @Nullable
        private final Dimension dimension;

        Registered(String modid, String biome, double defaultWeight, String icon, @Nullable Dimension dimension) {
            this.modid = modid;
            this.biome = biome;
            this.defaultWeight = defaultWeight;
            this.icon = icon == null ? "" : icon;
            this.dimension = dimension;
        }

        /**
         * @return the dimension it was registered for; else, once biomes are registered, the registered biome
         *         {@code modid:biome}'s Forge dictionary types (NETHER, END); else the overworld
         */
        public Dimension dimension() {
            return this.dimension != null ? this.dimension : dimensionOf(this.modid, this.biome);
        }

        /** @return {@code modid:biome}, as the list writes it */
        public String key() {
            return this.modid + ":" + this.biome;
        }
    }

    /** @return the registered biome {@code modid:biome}'s dimension by its Forge dictionary types; the overworld otherwise */
    public static Dimension dimensionOf(String modid, String biome) {
        Biome b = ForgeRegistries.BIOMES.getValue(
                new ResourceLocation(modid, biome));
        if (b != null) {
            if (BiomeDictionary.hasType(b, BiomeDictionary.Type.NETHER)) {
                return Dimension.NETHER;
            }
            if (BiomeDictionary.hasType(b, BiomeDictionary.Type.END)) {
                return Dimension.END;
            }
        }
        return Dimension.OVERWORLD;
    }

    /** Every registered biome, by {@code modid:biome}, in registration order. */
    private static final Map<String, Registered> REGISTERED = new LinkedHashMap<String, Registered>();
    private static final Map<String, BiomeWeights> BY_MOD = new HashMap<String, BiomeWeights>();

    private final String modid;

    /** The array the cached weights were read from: Forge's config sync puts a new array in the field. */
    private String[] read;
    private Map<String, Double> cache = new HashMap<String, Double>();

    private BiomeWeights(String modid) {
        this.modid = modid;
    }

    /** @return the weights of one mod's biomes in Core's list (made once per mod) */
    public static synchronized BiomeWeights of(String modid) {
        BiomeWeights w = BY_MOD.get(modid);
        if (w == null) {
            w = new BiomeWeights(modid);
            BY_MOD.put(modid, w);
        }
        return w;
    }

    /**
     * Lists a biome on the settings screen's Biome Weights page. Call while the mod constructs or in pre-init.
     *
     * @param defaultWeight what a missing line means; the family's biomes all use 1
     */
    public static synchronized Registered register(String modid, String biome, double defaultWeight) {
        return register(modid, biome, defaultWeight, "");
    }

    /** As {@link #register(String, String, double)}, with the item the page shows beside the mod's biomes. */
    public static synchronized Registered register(String modid, String biome, double defaultWeight, String icon) {
        return register(modid, biome, defaultWeight, icon, null);
    }

    /**
     * As {@link #register(String, String, double, String)}, in a given dimension's tab. Without one, the page reads the
     * dimension from the registered biome {@code modid:biome} (its NETHER or END dictionary type), else the overworld.
     */
    public static synchronized Registered register(String modid, String biome, double defaultWeight, String icon,
            @Nullable Dimension dimension) {
        String key = modid + ":" + biome;
        Registered r = new Registered(modid, biome, defaultWeight, icon, dimension);
        REGISTERED.put(key, r);
        // A new default changes what a missing line means.
        of(modid).clear();
        return r;
    }

    /** {@link #register(String, String, double, String)} for this mod; returns this, to chain. */
    public BiomeWeights register(String biome, double defaultWeight, String icon) {
        register(this.modid, biome, defaultWeight, icon, null);
        return this;
    }

    /** {@link #register(String, String, double, String, Dimension)} for this mod; returns this, to chain. */
    public BiomeWeights register(String biome, double defaultWeight, String icon, Dimension dimension) {
        register(this.modid, biome, defaultWeight, icon, dimension);
        return this;
    }

    /**
     * @return the number text of this mod's biome's line in Core's list (the last valid one), or null when there is
     *         none: for a mod that reads the number its own way (Nether Update parses a float)
     */
    @Nullable
    public String text(String name) {
        String out = null;
        String[] current = lines();
        if (current == null) {
            return null;
        }
        for (String line : current) {
            String value = valueFor(line, this.modid, name);
            if (value == null) {
                continue;
            }
            try {
                double w = Double.parseDouble(value);
                if (w >= 0.0D && !Double.isNaN(w) && !Double.isInfinite(w)) {
                    out = value;
                }
            } catch (NumberFormatException ignored) {
                // get() logs it
            }
        }
        return out;
    }

    /** @return every registered biome, in registration order */
    public static synchronized List<Registered> registered() {
        return Collections.unmodifiableList(new ArrayList<Registered>(REGISTERED.values()));
    }

    /** @return the registered biome, or null */
    @Nullable
    public static synchronized Registered registered(String modid, String biome) {
        return REGISTERED.get(modid + ":" + biome);
    }

    /** @return the default weight of a biome: its registered one, else 1 */
    public static double defaultWeight(String modid, String biome) {
        Registered r = registered(modid, biome);
        return r != null ? r.defaultWeight : 1.0D;
    }

    /** @return Core's list as it is now (a config sync replaces the array, it never changes one) */
    public static String[] lines() {
        return CoreConfig.biomes.weights;
    }

    /** @return the weight of one of this mod's biomes in Core's list; cached per array */
    public double get(String name) {
        String[] current = lines();
        // Read before taking this lock: register() holds the class lock, then this one.
        double missing = defaultWeight(this.modid, name);
        synchronized (this) {
            if (current != this.read) {
                this.read = current;
                this.cache = new HashMap<String, Double>();
            }
            Double w = this.cache.get(name);
            if (w == null) {
                w = parse(current, this.modid, name, missing, BackportCore.LOGGER);
                this.cache.put(name, w);
            }
            return w;
        }
    }

    private synchronized void clear() {
        this.read = null;
    }

    /** @return the weight of {@code modid:biome} in Core's list */
    public static double weight(String modid, String biome) {
        return of(modid).get(biome);
    }

    /**
     * @return the weight for {@code modid:name} in these lines, uncached: the last line naming it ({@code modid:name},
     *         or {@code name} with no namespace), else {@code missing}. An unreadable line is skipped and logged
     *         ({@code log} null: skipped quietly).
     */
    public static double parse(@Nullable String[] lines, @Nullable String modid, String name, double missing, @Nullable Logger log) {
        double out = missing;
        if (lines == null) {
            return out;
        }
        for (String line : lines) {
            String value = valueFor(line, modid, name);
            if (value == null) {
                continue;
            }
            try {
                double w = Double.parseDouble(value);
                if (w >= 0.0D && !Double.isNaN(w) && !Double.isInfinite(w)) {
                    out = w;
                } else if (log != null) {
                    log.warn("biomes.weights: '{}' is not a number 0 or more", line);
                }
            } catch (NumberFormatException e) {
                if (log != null) {
                    log.warn("biomes.weights: '{}' is not 'modid:biome=number'", line);
                }
            }
        }
        return out;
    }

    /**
     * The backports' own lists before Core 1.6.0 (and their import): the weight for {@code name} in a list whose
     * namespaces are ignored; 1 when it is missing or unreadable.
     */
    public static double parse(@Nullable String[] lines, String name, Logger log) {
        return parse(lines, null, name, 1.0D, log);
    }

    /**
     * @param modid null to ignore namespaces
     * @return the text after {@code =} when {@code line} names this biome, else null
     */
    @Nullable
    static String valueFor(@Nullable String line, @Nullable String modid, String name) {
        if (line == null) {
            return null;
        }
        int eq = line.indexOf('=');
        if (eq < 0) {
            return null;
        }
        String key = line.substring(0, eq).trim();
        int colon = key.indexOf(':');
        if (colon >= 0) {
            if (modid != null && !key.substring(0, colon).trim().toLowerCase(Locale.ENGLISH).equals(modid)) {
                return null;
            }
            key = key.substring(colon + 1).trim();
        }
        return key.equals(name) ? line.substring(eq + 1).trim() : null;
    }

    /**
     * @return {@code lines} with {@code modid:name} set to {@code value}: the first line naming it (with this
     *         namespace or none) becomes {@code modid:name=value}, later ones are dropped, and a new line is added at
     *         the end when none named it. Every other line is kept as it was.
     */
    public static String[] with(@Nullable String[] lines, String modid, String name, String value) {
        List<String> out = new ArrayList<String>();
        boolean placed = false;
        String line = modid + ":" + name + "=" + value;
        if (lines != null) {
            for (String l : lines) {
                if (valueFor(l, modid, name) != null) {
                    if (!placed) {
                        out.add(line);
                        placed = true;
                    }
                } else {
                    out.add(l);
                }
            }
        }
        if (!placed) {
            out.add(line);
        }
        return out.toArray(new String[0]);
    }

    /** @return a weight as the list writes it: {@code 2}, {@code 0.5}, {@code 1.25} */
    public static String format(double w) {
        if (w == Math.rint(w) && Math.abs(w) < 1.0E9D) {
            return Long.toString((long) w);
        }
        String s = Double.toString(w);
        return s.contains("E") ? new BigDecimal(w).stripTrailingZeros().toPlainString() : s;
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
