package com.exiledradio.backportcore.structure;

import com.exiledradio.backportcore.datapack.PackMeta;
import com.exiledradio.backportcore.datapack.PackRepository;

import net.minecraft.util.ResourceLocation;

import javax.annotation.Nullable;
import java.io.File;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

/**
 * The running world's own structure files, for what a jigsaw block builds in game: templates a 1.12.2 structure block
 * saved ({@code <world>/structures/<path>.nbt}), today's {@code <world>/generated/<namespace>/structures/<path>.nbt},
 * and folder data packs ({@code <world>/datapacks/<pack>/data/<namespace>/...}), where today's game reads a world's
 * template pools and templates. Asked only for a name no mod's jar has. Since 1.4.5.
 */
public final class WorldFiles {

    private WorldFiles() {
    }

    /** @return the world's save folder, or null with no server running */
    @Nullable
    private static File root() {
        try {
            return PackRepository.worldRoot();
        } catch (RuntimeException e) {
            return null;
        }
    }

    /** @return true while a world is open on this side's server. Since 1.9.0. */
    public static boolean open() {
        return root() != null;
    }

    /** @return the world's file of a template, or null */
    @Nullable
    public static File template(ResourceLocation id) {
        File root = root();
        if (root == null) {
            return null;
        }
        List<File> candidates = new ArrayList<File>();
        // 1.12.2's TemplateManager keeps only the path.
        candidates.add(new File(new File(root, "structures"), id.getPath() + ".nbt"));
        candidates.add(new File(root, "generated/" + id.getNamespace() + "/structures/" + id.getPath() + ".nbt"));
        candidates.add(new File(root, "generated/" + id.getNamespace() + "/structure/" + id.getPath() + ".nbt"));
        for (File pack : packs(root)) {
            candidates.add(new File(pack, "data/" + id.getNamespace() + "/structure/" + id.getPath() + ".nbt"));
            candidates.add(new File(pack, "data/" + id.getNamespace() + "/structures/" + id.getPath() + ".nbt"));
        }
        for (File f : candidates) {
            if (f.isFile()) {
                return f;
            }
        }
        return null;
    }

    /** @return a world data pack's file of {@code folder} ({@code worldgen/template_pool}) and id, or null */
    @Nullable
    static File data(String folder, ResourceLocation id, String ext) {
        File root = root();
        if (root == null) {
            return null;
        }
        for (File pack : packs(root)) {
            File f = new File(pack, "data/" + id.getNamespace() + "/" + folder + "/" + id.getPath() + ext);
            if (f.isFile()) {
                return f;
            }
        }
        return null;
    }

    /**
     * Every file of a folder data pack folder in every namespace: {@code list("test_instance", ".json")} finds
     * {@code <world>/datapacks/<pack>/data/<ns>/test_instance/<path>.json}, a later pack replacing an earlier one's
     * file of the same id. Since 1.8.0.
     *
     * @return id ({@code <ns>:<path>}, without the extension) to the file, in the order found
     */
    public static java.util.Map<ResourceLocation, File> list(String folder, String ext) {
        java.util.Map<ResourceLocation, File> out = new java.util.LinkedHashMap<ResourceLocation, File>();
        File root = root();
        if (root == null) {
            return out;
        }
        for (File pack : listOrder(root)) {
            File[] namespaces = new File(pack, "data").listFiles(File::isDirectory);
            if (namespaces == null) {
                continue;
            }
            Arrays.sort(namespaces);
            for (File ns : namespaces) {
                walk(new File(ns, folder), "", ns.getName(), ext, out);
            }
        }
        return out;
    }

    private static void walk(File dir, String path, String ns, String ext, java.util.Map<ResourceLocation, File> out) {
        File[] children = dir.listFiles();
        if (children == null) {
            return;
        }
        Arrays.sort(children);
        for (File c : children) {
            if (c.isDirectory()) {
                walk(c, path + c.getName() + "/", ns, ext, out);
            } else if (c.getName().endsWith(ext)) {
                String id = path + c.getName().substring(0, c.getName().length() - ext.length());
                try {
                    ResourceLocation key = new ResourceLocation(ns, id);
                    out.remove(key);
                    out.put(key, c);
                } catch (RuntimeException ignored) {
                    // not a valid id: today's game skips such a file too
                }
            }
        }
    }

    /** While this thread reloads everything: pack folder to the paths of its files. */
    private static final ThreadLocal<java.util.Map<File, java.util.Set<String>>> LISTED = new ThreadLocal<java.util.Map<File, java.util.Set<String>>>();

    /**
     * Runs a reload with each pack's folder listed once. It asks every pack for every file of every pack: with 23 packs
     * that was most of the time, and the server stood still for over half a minute. Since 1.9.0.
     */
    public static <E extends Exception> void listedOnce(Reload<E> reload) throws E {
        boolean outer = LISTED.get() == null;
        if (outer) {
            LISTED.set(new java.util.HashMap<File, java.util.Set<String>>());
        }
        try {
            reload.run();
        } finally {
            if (outer) {
                LISTED.remove();
            }
        }
    }

    /** What {@link #listedOnce} runs. */
    public interface Reload<E extends Exception> {
        void run() throws E;
    }

    private static boolean has(File pack, File f) {
        java.util.Map<File, java.util.Set<String>> listed = LISTED.get();
        if (listed == null) {
            return f.isFile();
        }
        if (!listed.containsKey(pack)) {
            java.util.Set<String> files = new java.util.HashSet<String>();
            try (java.util.stream.Stream<java.nio.file.Path> all = java.nio.file.Files.find(pack.toPath(), Integer.MAX_VALUE,
                    (path, is) -> is.isRegularFile(), java.nio.file.FileVisitOption.FOLLOW_LINKS)) {
                java.util.Iterator<java.nio.file.Path> i = all.iterator();
                while (i.hasNext()) {
                    files.add(i.next().toString());
                }
            } catch (java.io.IOException | RuntimeException e) {
                com.exiledradio.backportcore.BackportCore.LOGGER.warn("Could not list data pack {}: {}", pack, e.toString());
                files = null;
            }
            listed.put(pack, files);
        }
        java.util.Set<String> files = listed.get(pack);
        return files == null ? f.isFile() : files.contains(f.getPath());
    }

    /** A world data pack's file and the format it is written for. Since 1.8.0. */
    public static final class Sourced {
        public final File file;
        public final com.exiledradio.backportcore.datapack.PackFormat format;

        Sourced(File file, com.exiledradio.backportcore.datapack.PackFormat format) {
            this.file = file;
            this.format = format;
        }
    }

    /**
     * @return the topmost world data pack's file of {@code folder} and id, with its format (an overlay's file at the
     *         format Core claims; a pack with no pack.mcmeta at that format too); null with data packs off. Since 1.8.0.
     */
    @Nullable
    public static Sourced dataSourced(String folder, ResourceLocation id, String ext) {
        File root = root();
        if (root == null || !PackRepository.active()) {
            return null;
        }
        List<PackRepository.Pack> packs = PackRepository.worldPacks(root);
        com.exiledradio.backportcore.datapack.PackFormat claimed = com.exiledradio.backportcore.datapack.PackFormats.claimed();
        String rel = "data/" + id.getNamespace() + "/" + folder + "/" + id.getPath() + ext;
        for (int i = packs.size() - 1; i >= 0; i--) {
            PackRepository.Pack p = packs.get(i);
            if (!p.enabled() || !p.file.isDirectory()) {
                continue;
            }
            File base = p.base.isEmpty() ? p.file : new File(p.file, p.base);
            List<PackMeta.Overlay> overlays = p.overlays();
            for (int o = overlays.size() - 1; o >= 0; o--) {
                File f = new File(new File(base, overlays.get(o).directory), rel);
                if (has(p.file, f)) {
                    return new Sourced(f, claimed);
                }
            }
            File f = new File(base, rel);
            if (has(p.file, f)) {
                com.exiledradio.backportcore.datapack.PackFormat own = p.meta.baseFormat();
                return new Sourced(f, own == null ? claimed : own);
            }
        }
        return null;
    }

    /**
     * Every enabled world data pack's copy of one file ({@code data/<ns>/tags/item/logs.json}), lowest pack first, each
     * pack's own file before its overlays' (the order today's game merges tag files in). Empty with data packs off or
     * no server. Since 1.9.0 (world-pack tags).
     */
    public static List<Sourced> copies(String rel) {
        List<Sourced> out = new ArrayList<Sourced>();
        File root = root();
        if (root == null || !PackRepository.active()) {
            return out;
        }
        com.exiledradio.backportcore.datapack.PackFormat claimed = com.exiledradio.backportcore.datapack.PackFormats.claimed();
        for (PackRepository.Pack p : PackRepository.worldPacks(root)) {
            if (!p.enabled() || !p.file.isDirectory()) {
                continue;
            }
            File base = p.base.isEmpty() ? p.file : new File(p.file, p.base);
            File f = new File(base, rel);
            if (has(p.file, f)) {
                com.exiledradio.backportcore.datapack.PackFormat own = p.meta.baseFormat();
                out.add(new Sourced(f, own == null ? claimed : own));
            }
            for (PackMeta.Overlay o : p.overlays()) {
                File of = new File(new File(base, o.directory), rel);
                if (has(p.file, of)) {
                    out.add(new Sourced(of, claimed));
                }
            }
        }
        return out;
    }

    /**
     * The world's packs' JSON objects of these folders: the topmost pack's copy of each id, a later folder's over an
     * earlier one's. Empty with data packs off or no world open. Since 1.9.0.
     */
    public static java.util.Map<ResourceLocation, DataPacks.Sourced> json(String... folders) {
        java.util.Map<ResourceLocation, DataPacks.Sourced> out = new java.util.LinkedHashMap<ResourceLocation, DataPacks.Sourced>();
        for (String folder : folders) {
            for (ResourceLocation id : list(folder, ".json").keySet()) {
                Sourced s = dataSourced(folder, id, ".json");
                if (s == null) {
                    continue;
                }
                try (java.io.Reader r = new java.io.InputStreamReader(new java.io.FileInputStream(s.file), java.nio.charset.StandardCharsets.UTF_8)) {
                    com.google.gson.JsonElement json = new com.google.gson.JsonParser().parse(r);
                    if (json.isJsonObject()) {
                        out.remove(id);
                        out.put(id, DataPacks.Sourced.of(json, s.format));
                    }
                } catch (java.io.IOException | RuntimeException e) {
                    com.exiledradio.backportcore.BackportCore.LOGGER.error("Could not read world data pack file {}.", s.file, e);
                }
            }
        }
        return out;
    }

    /** {@link #packs}, each pack's own folder before its overlays, so an overlay's file replaces the pack's in {@link #list}. */
    private static List<File> listOrder(File root) {
        if (!PackRepository.active()) {
            return packs(root);
        }
        List<File> out = new ArrayList<File>();
        for (PackRepository.Pack p : PackRepository.worldPacks(root)) {
            if (!p.enabled() || !p.file.isDirectory()) {
                continue;
            }
            File base = p.base.isEmpty() ? p.file : new File(p.file, p.base);
            out.add(base);
            for (PackMeta.Overlay o : p.overlays()) {
                out.add(new File(base, o.directory));
            }
        }
        return out;
    }

    /**
     * Folder data packs in name order (zipped ones are not read). With {@code dataPacks.enabled}, only the packs that
     * are on, each as its overlays' folders for the format Core claims (last overlay first), then its own.
     */
    private static List<File> packs(File root) {
        if (PackRepository.active()) {
            List<File> out = new ArrayList<File>();
            for (PackRepository.Pack p : PackRepository.worldPacks(root)) {
                if (!p.enabled() || !p.file.isDirectory()) {
                    continue;
                }
                File base = p.base.isEmpty() ? p.file : new File(p.file, p.base);
                List<PackMeta.Overlay> overlays = p.overlays();
                for (int i = overlays.size() - 1; i >= 0; i--) {
                    out.add(new File(base, overlays.get(i).directory));
                }
                out.add(base);
            }
            return out;
        }
        File[] packs = new File(root, "datapacks").listFiles(File::isDirectory);
        if (packs == null) {
            return new ArrayList<File>();
        }
        Arrays.sort(packs);
        return Arrays.asList(packs);
    }
}
