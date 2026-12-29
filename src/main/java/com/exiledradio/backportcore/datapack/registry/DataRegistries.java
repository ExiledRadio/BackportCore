package com.exiledradio.backportcore.datapack.registry;

import com.exiledradio.backportcore.BackportCore;

import javax.annotation.Nullable;
import java.io.File;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

/**
 * Every data-driven registry ({@link DataRegistry}) and when their files are read: once at load complete on both
 * sides, and again for the server-only ones when a world starts (its packs) and on {@code /reload}.
 *
 * <p>The registries of Phase 6a: {@link DamageTypes}, trims ({@link PackTrims}), {@link PaintingVariants},
 * {@link MobVariants} (wolf, frog, cat, pig, cow, chicken), {@link BannerPatterns}, {@link JukeboxSongs} and
 * villager trades ({@link PackTrades}).
 *
 * @since 1.9.0
 */
public final class DataRegistries {

    private static final List<DataRegistry<?>> ALL = new ArrayList<DataRegistry<?>>();
    private static final List<Runnable> AFTER_LOAD = new ArrayList<Runnable>();
    private static boolean started;

    private DataRegistries() {
    }

    static synchronized void add(DataRegistry<?> registry) {
        ALL.add(registry);
    }

    /** Runs after every load (startup and world): a registry's owner applies what changed. */
    public static synchronized void afterLoad(Runnable action) {
        AFTER_LOAD.add(action);
    }

    /** @return every registry, in the order they were made */
    public static synchronized List<DataRegistry<?>> all() {
        touch();
        return new ArrayList<DataRegistry<?>>(ALL);
    }

    /** @return the registry reading this folder ({@code wolf_variant}), or null */
    @Nullable
    public static synchronized DataRegistry<?> byFolder(String folder) {
        touch();
        for (DataRegistry<?> r : ALL) {
            for (String f : r.folders()) {
                if (f.equals(folder)) {
                    return r;
                }
            }
        }
        return null;
    }

    /** Makes sure every registry class has made its registry (they are made in their static blocks). */
    private static void touch() {
        if (started) {
            return;
        }
        started = true;
        DamageTypes.init();
        PackTrims.init();
        PaintingVariants.init();
        MobVariants.init();
        BannerPatterns.init();
        JukeboxSongs.init();
        PackTrades.init();
    }

    /** Load complete: reads every registry's files. */
    public static void load() {
        long start = System.nanoTime();
        for (DataRegistry<?> r : all()) {
            r.load();
        }
        afterLoad();
        BackportCore.LOGGER.debug("Data-driven registries read in {} ms.", (System.nanoTime() - start) / 1000000L);
    }

    /** A world starts, or {@code /reload}: reads the server-only registries again, with the world's packs. */
    public static void reloadServer() {
        for (DataRegistry<?> r : all()) {
            if (r.serverOnly()) {
                r.load();
            }
        }
        afterLoad();
    }

    /** A client took a server's packs, or left it: reads the registries clients use again. Since 1.9.0. */
    static void reloadShared() {
        for (DataRegistry<?> r : all()) {
            if (!r.serverOnly()) {
                r.load();
            }
        }
        afterLoad();
    }

    /** True while the registries hold an open world's packs. */
    private static boolean forWorld;

    /** A world opens: every registry again, with its packs, as today's game reads them once when a world opens. Since 1.9.0. */
    public static void worldOpened(File worldFolder) {
        MobVariants.enterWorld(worldFolder);
        RegistryTags.forget();
        forWorld = true;
        load();
    }

    /** The world closed: the drop-in packs' registries again. Since 1.9.0. */
    public static void worldClosed() {
        if (forWorld) {
            forWorld = false;
            MobVariants.enterWorld(null);
            RegistryTags.forget();
            load();
        }
    }

    private static void afterLoad() {
        RegistryTags.forget();
        List<Runnable> actions;
        synchronized (DataRegistries.class) {
            actions = new ArrayList<Runnable>(AFTER_LOAD);
        }
        for (Runnable a : actions) {
            try {
                a.run();
            } catch (RuntimeException e) {
                BackportCore.LOGGER.error("Applying a data-driven registry failed.", e);
            }
        }
    }

    /**
     * For {@code /datapack report}: the reader of a pack file at {@code rest} ({@code wolf_variant/x.json},
     * {@code tags/damage_type/x.json}), or null.
     *
     * @param world true for a world pack's file
     */
    @Nullable
    public static String reader(String rest, boolean world) {
        int slash = rest.indexOf('/');
        if (slash < 0) {
            return null;
        }
        String top = rest.substring(0, slash);
        String folder = top;
        if (top.equals("tags")) {
            int next = rest.indexOf('/', slash + 1);
            if (next < 0) {
                return null;
            }
            folder = rest.substring(slash + 1, next);
            if (!TAG_FOLDERS.contains(folder)) {
                return null;
            }
            return folder + " tags";
        }
        DataRegistry<?> r = byFolder(folder);
        if (r == null) {
            return null;
        }
        return r.name;
    }

    /** The tag folders these registries read. */
    static final List<String> TAG_FOLDERS = Arrays.asList("damage_type", "painting_variant", "banner_pattern",
            "villager_trade");
}
