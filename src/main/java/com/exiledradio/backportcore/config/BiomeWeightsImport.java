package com.exiledradio.backportcore.config;

import com.exiledradio.backportcore.BackportCore;
import com.exiledradio.backportcore.CoreConfig;
import com.exiledradio.backportcore.util.ModIds;
import com.exiledradio.backportcore.worldgen.BiomeWeights;

import net.minecraftforge.common.config.ConfigCategory;
import net.minecraftforge.common.config.Configuration;
import net.minecraftforge.common.config.Property;
import net.minecraftforge.fml.common.Loader;
import net.minecraftforge.fml.common.ModContainer;
import net.minecraftforge.fml.common.versioning.ComparableVersion;

import javax.annotation.Nullable;
import java.io.File;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Set;

/**
 * Moves each backport's own {@code biomes.weights} list into Core's one list ({@link BiomeWeights}), once.
 *
 * <p>Until Core 1.6.0, Caves &amp; Cliffs, Wild Update, Trails &amp; Tales, Tricky Trials, Game Drops and Nether Update each had
 * {@code biomes.weights} in their own config, as {@code biome=number}. From the versions in {@link #OWNERS} they read
 * Core's list instead and no longer declare their key. The first time Core loads beside such a version while that
 * mod's {@code .cfg} still has the old key, every line is written into {@code config/backportcore.cfg} as
 * {@code modid:biome=number} (replacing that biome's line), and the old key is then removed from the backport's file.
 * The removed key is the record that it was read: it never happens twice, and a value set in Core's list afterwards
 * is never overwritten.
 *
 * <p>Beside an older version of a backport (which still reads its own list) nothing is moved; that happens when the
 * backport is updated. Both files are edited here, in Core's constructor, before Forge first reads either of them
 * (Core constructs before every backport, which all require it).
 */
public final class BiomeWeightsImport {

    /** Each backport that had its own list, and its first version that reads Core's. */
    static final String[][] OWNERS = {
            {ModIds.CAVES_AND_CLIFFS, "1.3.0"},
            {ModIds.WILD_UPDATE, "1.3.0"},
            {ModIds.TRAILS_AND_TALES, "1.1.0"},
            {ModIds.TRICKY_TRIALS, "1.2.0"},
            {ModIds.GAME_DROPS, "1.2.0"},
            {ModIds.NETHER_UPDATE, "1.3.0"},
    };

    /**
     * Owners whose old list skipped a line with a namespace ({@code netherupdatebackport:crimson_forest=2} did nothing
     * in Nether Update's): such a line is not carried over, so nothing starts counting that did not before.
     */
    static final Set<String> NAMESPACE_SKIPPED = Collections.singleton(ModIds.NETHER_UPDATE);

    /** Where {@code @Config} put the old key: every category sits under {@code general}. */
    static final String CATEGORY = "general.biomes";
    static final String KEY = "weights";

    private BiomeWeightsImport() {
    }

    /** From Core's constructor, after {@link ConfigImport#importOnce()}. */
    public static void run() {
        File dir = Loader.instance().getConfigDir();
        if (dir == null) {
            return;
        }
        List<String> ready = new ArrayList<String>();
        for (String[] owner : OWNERS) {
            ModContainer mc = Loader.instance().getIndexedModList().get(owner[0]);
            if (mc != null && readsCore(mc.getVersion(), owner[1])) {
                ready.add(owner[0]);
            }
        }
        run(dir, ready);
    }

    /** @return whether a backport at {@code version} reads Core's list (its own key is gone) */
    public static boolean readsCore(@Nullable String version, String since) {
        if (version == null || version.isEmpty()) {
            return false;
        }
        return new ComparableVersion(version).compareTo(new ComparableVersion(since)) >= 0;
    }

    /**
     * Moves the old lists of {@code modids} found in {@code dir} into {@code dir/backportcore.cfg}.
     *
     * @return the mods whose list was moved
     */
    public static List<String> run(File dir, List<String> modids) {
        List<String> moved = new ArrayList<String>();
        List<File> sources = new ArrayList<File>();
        String[] merged = null;
        for (String modid : modids) {
            File file = new File(dir, modid + ".cfg");
            String[] old = oldList(file);
            if (old == null) {
                continue;
            }
            if (merged == null) {
                merged = coreList(new File(dir, BackportCore.MOD_ID + ".cfg"));
            }
            merged = merge(merged, modid, old);
            moved.add(modid);
            sources.add(file);
            BackportCore.LOGGER.info("Biome weights: took {}'s biomes.weights ({}) into {}.cfg; set them there, or on the"
                    + " settings screen's Biome Weights page, from now on.", modid, String.join(", ", old), BackportCore.MOD_ID);
        }
        if (merged == null) {
            return moved;
        }
        try {
            Configuration core = new Configuration(new File(dir, BackportCore.MOD_ID + ".cfg"));
            Property p = core.get(CATEGORY, KEY, CoreConfig.biomes.weights);
            p.set(merged);
            core.save();
        } catch (RuntimeException e) {
            // Nothing is removed from the backports' files, so the next start tries again.
            BackportCore.LOGGER.warn("Biome weights: couldn't write {}.cfg; the backports' lists stay where they are.", BackportCore.MOD_ID, e);
            return new ArrayList<String>();
        }
        for (File file : sources) {
            removeOld(file);
        }
        return moved;
    }

    /** @return the old list in a backport's file, or null when the file or the key is not there */
    @Nullable
    static String[] oldList(File file) {
        if (!file.isFile()) {
            return null;
        }
        try {
            // Read only here: Configuration's constructor never writes a file that exists.
            Configuration config = new Configuration(file);
            if (!config.hasCategory(CATEGORY) || !config.getCategory(CATEGORY).containsKey(KEY)) {
                return null;
            }
            return config.getCategory(CATEGORY).get(KEY).getStringList();
        } catch (RuntimeException e) {
            BackportCore.LOGGER.warn("Biome weights: couldn't read {}", file.getName(), e);
            return null;
        }
    }

    /** @return Core's list as its file has it, else its defaults */
    private static String[] coreList(File file) {
        if (file.isFile()) {
            try {
                Configuration config = new Configuration(file);
                if (config.hasCategory(CATEGORY) && config.getCategory(CATEGORY).containsKey(KEY)) {
                    return config.getCategory(CATEGORY).get(KEY).getStringList();
                }
            } catch (RuntimeException e) {
                BackportCore.LOGGER.warn("Biome weights: couldn't read {}", file.getName(), e);
            }
        }
        return CoreConfig.biomes.weights.clone();
    }

    /**
     * @return Core's {@code lines} with each {@code biome=number} of one backport's old list set as
     *         {@code modid:biome=number} (a namespace in the old line is dropped: the old lists ignored it)
     */
    public static String[] merge(String[] lines, String modid, String[] old) {
        String[] out = lines;
        boolean skipNamespaced = NAMESPACE_SKIPPED.contains(modid);
        for (String line : old) {
            if (line == null) {
                continue;
            }
            int eq = line.indexOf('=');
            if (eq < 0) {
                // The old list skipped it too.
                continue;
            }
            String name = line.substring(0, eq).trim();
            int colon = name.indexOf(':');
            if (colon >= 0) {
                if (skipNamespaced) {
                    BackportCore.LOGGER.info("Biome weights: {}'s line '{}' did nothing there (a namespace), so it is not carried over.",
                            modid, line);
                    continue;
                }
                name = name.substring(colon + 1).trim();
            }
            if (name.isEmpty()) {
                continue;
            }
            out = BiomeWeights.with(out, modid, name, line.substring(eq + 1).trim());
        }
        return out;
    }

    private static void removeOld(File file) {
        try {
            Configuration config = new Configuration(file);
            if (!config.hasCategory(CATEGORY)) {
                return;
            }
            ConfigCategory cat = config.getCategory(CATEGORY);
            cat.remove(KEY);
            if (cat.isEmpty() && cat.getChildren().isEmpty()) {
                config.removeCategory(cat);
            }
            config.save();
        } catch (RuntimeException e) {
            BackportCore.LOGGER.warn("Biome weights: couldn't remove biomes.weights from {}", file.getName(), e);
        }
    }
}
