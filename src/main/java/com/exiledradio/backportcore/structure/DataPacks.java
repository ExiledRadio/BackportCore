package com.exiledradio.backportcore.structure;

import com.exiledradio.backportcore.BackportCore;
import com.exiledradio.backportcore.datapack.PackFolders;
import com.exiledradio.backportcore.datapack.PackFormat;
import com.exiledradio.backportcore.datapack.PackFormats;
import com.exiledradio.backportcore.datapack.PackMeta;
import com.exiledradio.backportcore.datapack.PackRepository;

import com.google.gson.JsonElement;
import com.google.gson.JsonParser;

import net.minecraft.launchwrapper.Launch;
import net.minecraft.util.ResourceLocation;
import net.minecraftforge.fml.common.Loader;
import net.minecraftforge.fml.common.ModContainer;

import javax.annotation.Nullable;
import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.FileInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.io.Reader;
import java.net.URL;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.Enumeration;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.zip.ZipEntry;
import java.util.zip.ZipFile;

/**
 * Today's datapack files ({@code data/<namespace>/...}) as 1.12.2 can have them: in any mod jar on the class path, and
 * in the drop-in folder {@code config/backportcore/structures/}, where each folder, {@code .zip} or {@code .jar} is
 * laid out like a datapack ({@code data/} at its root, or inside one top folder). 1.12.2 itself reads nothing under
 * {@code data/}, so these files are only what Core reads: {@link JigsawPools}' pools, processor lists and templates,
 * and {@link DataStructures}' structures, structure sets and tags.
 *
 * <p>A drop-in file takes the place of a jar's file of the same path.
 *
 * @since 1.4.5
 */
public final class DataPacks {

    /** The drop-in folder, under the config folder. */
    public static final String DROP_IN = "backportcore/structures";

    private static final List<Root> DROP_INS = new ArrayList<Root>();
    /** The open world's packs that were on when it opened, for world generation's files only ({@link #worldOpened}). */
    private static volatile List<Root> worldRoots = Collections.emptyList();
    /** The world's packs that are on now, for templates only, once {@code /reload} has read them again; else null. */
    @Nullable
    private static volatile List<Root> templateRoots;
    private static volatile List<PackRepository.Pack> worldPacks = Collections.emptyList();
    /** Each mod jar's {@code data/} files, read once per {@link #scanDropIns}. */
    private static final Map<File, List<String>> JAR_NAMES = new java.util.HashMap<File, List<String>>();
    @Nullable
    private static List<File> classPathRoots;
    private static boolean dropInsScanned;
    /** The format Core claimed when the overlays were picked: a backport registering later picks them again. */
    @Nullable
    private static PackFormat scannedClaim;

    private DataPacks() {
    }

    /** A pack: a folder or an archive, its {@code data/} folder under {@code base}. */
    private abstract static class Root {
        final String name;
        final String base;
        /** The pack's folder or archive, for the change stamp; null for none. */
        @Nullable
        File source;
        /** The pack's {@code filter}: hides lower packs' files (data packs only). */
        List<PackMeta.Filter> filters = Collections.emptyList();
        /** The format this root's files are written for; null for jars and structure packs (today's or 1.12.2's ids). */
        @Nullable
        PackFormat format;
        /** The newest data pack format it says it is for, 0 when it says none. */
        int newest;

        /** @return the format the file at this path is written for (the layer it comes from, for a layered pack) */
        @Nullable
        PackFormat formatOf(String path) throws IOException {
            return this.format;
        }

        Root(String name, String base) {
            this.name = name;
            this.base = base;
        }

        @Nullable
        abstract InputStream open(String path) throws IOException;

        /** Every file path (from {@code data/}) under the prefix, sorted. */
        abstract List<String> list(String prefix) throws IOException;

        @Override
        public String toString() {
            return this.name;
        }
    }

    private static final class FolderRoot extends Root {
        final File dir;
        /**
         * The packs' files as the world opened or {@code /reload} ran, or null. World generation's are read only then,
         * and a jigsaw structure asks every pack for every one of its pieces while chunks generate.
         */
        @Nullable
        private final Map<File, PackFolders.Child> known;

        FolderRoot(File dir, String base) {
            super(dir.getName(), base);
            this.dir = dir;
            this.known = PackFolders.files(dir);
        }

        File file(String path) {
            return new File(this.dir, this.base + path);
        }

        @Nullable
        @Override
        InputStream open(String path) throws IOException {
            File f = file(path);
            if (this.known != null && worldgen(path) && !this.known.containsKey(f)) {
                return null;
            }
            return PackFolders.isFile(f) ? PackFolders.open(f) : null;
        }

        @Override
        List<String> list(String prefix) {
            List<String> out = new ArrayList<String>();
            File start = new File(this.dir, this.base + prefix);
            walk(start, prefix.endsWith("/") ? prefix : prefix + "/", out);
            Collections.sort(out);
            return out;
        }

        private static void walk(File dir, String path, List<String> out) {
            for (PackFolders.Child c : PackFolders.list(dir)) {
                if (c.directory) {
                    walk(c.file, path + c.name() + "/", out);
                } else {
                    out.add(path + c.name());
                }
            }
        }
    }

    private static final class ArchiveRoot extends Root {
        final Map<String, byte[]> files = new LinkedHashMap<String, byte[]>();

        ArchiveRoot(File file) throws IOException {
            this(file, null);
        }

        /** @param forcedBase where the pack starts inside the archive, or null to find it */
        ArchiveRoot(File file, @Nullable String forcedBase) throws IOException {
            super(file.getName(), "");
            String base = forcedBase;
            try (ZipFile zip = new ZipFile(file)) {
                List<String> names = new ArrayList<String>();
                Enumeration<? extends ZipEntry> entries = zip.entries();
                while (entries.hasMoreElements()) {
                    ZipEntry e = entries.nextElement();
                    if (!e.isDirectory()) {
                        names.add(e.getName().replace('\\', '/'));
                    }
                }
                for (String n : forcedBase != null ? java.util.Collections.<String>emptyList() : names) {
                    if (n.startsWith("data/")) {
                        base = "";
                        break;
                    }
                    int slash = n.indexOf('/');
                    if (slash > 0 && n.startsWith("data/", slash + 1)) {
                        // One top folder holding the pack, as an archive of the pack's folder has it.
                        base = n.substring(0, slash + 1);
                    }
                }
                if (base == null) {
                    base = "";
                }
                for (String n : names) {
                    if (n.startsWith(base + "data/")) {
                        try (InputStream in = zip.getInputStream(zip.getEntry(n))) {
                            this.files.put(n.substring(base.length()), readAll(in));
                        }
                    }
                }
            }
        }

        @Nullable
        @Override
        InputStream open(String path) {
            byte[] b = this.files.get(path);
            return b == null ? null : new ByteArrayInputStream(b);
        }

        @Override
        List<String> list(String prefix) {
            String p = prefix.endsWith("/") ? prefix : prefix + "/";
            List<String> out = new ArrayList<String>();
            for (String n : this.files.keySet()) {
                if (n.startsWith(p)) {
                    out.add(n);
                }
            }
            Collections.sort(out);
            return out;
        }
    }

    static byte[] readAll(InputStream in) throws IOException {
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        byte[] buf = new byte[8192];
        int n;
        while ((n = in.read(buf)) > 0) {
            out.write(buf, 0, n);
        }
        return out.toByteArray();
    }

    /** A data pack with overlays: the overlays' files over the base's, the last overlay on top. */
    private static final class LayeredRoot extends Root {
        /** Lowest first: the pack's base, then its overlays in order. */
        final List<Root> layers;

        LayeredRoot(String name, List<Root> layers) {
            super(name, "");
            this.layers = layers;
        }

        @Nullable
        @Override
        InputStream open(String path) throws IOException {
            for (int i = this.layers.size() - 1; i >= 0; i--) {
                InputStream in = this.layers.get(i).open(path);
                if (in != null) {
                    return in;
                }
            }
            return null;
        }

        @Nullable
        @Override
        PackFormat formatOf(String path) throws IOException {
            for (int i = this.layers.size() - 1; i >= 0; i--) {
                InputStream in = this.layers.get(i).open(path);
                if (in != null) {
                    in.close();
                    return this.layers.get(i).format;
                }
            }
            return this.format;
        }

        @Override
        List<String> list(String prefix) throws IOException {
            Set<String> out = new java.util.TreeSet<String>();
            for (Root r : this.layers) {
                out.addAll(r.list(prefix));
            }
            return new ArrayList<String>(out);
        }
    }

    // ---- the drop-in folder

    /** @return the drop-in folder ({@code config/backportcore/structures}) */
    public static File dropInFolder() {
        return new File(Loader.instance().getConfigDir(), DROP_IN);
    }

    /**
     * Reads the drop-in folders again (at startup, {@code /reload}, and for tests). Creates them, empty, if they are
     * missing. With {@code dataPacks.enabled} on, the packs are {@link PackRepository}'s drop-in packs that are on
     * ({@code config/backportcore/structures/}, then {@code config/backportcore/datapacks/}), each with its overlays for
     * the format Core claims and its filter; off, only {@code config/backportcore/structures/}, as before 1.8.0.
     */
    public static synchronized void scanDropIns() {
        DROP_INS.clear();
        synchronized (JAR_NAMES) {
            JAR_NAMES.clear();
        }
        dropInsScanned = true;
        if (PackRepository.active()) {
            scannedClaim = PackFormats.claimed();
            PackRepository.reload();
            for (PackRepository.Pack p : PackRepository.enabledGlobalPacks()) {
                Root root = dataPackRoot(p);
                if (root != null) {
                    DROP_INS.add(root);
                }
            }
            if (!DROP_INS.isEmpty()) {
                BackportCore.LOGGER.info("Data packs in {} and {}: {}", PackRepository.globalFolder(), dropInFolder(), DROP_INS);
            }
            return;
        }
        File folder = dropInFolder();
        if (!folder.isDirectory() && !folder.mkdirs()) {
            return;
        }
        File[] packs = folder.listFiles();
        if (packs == null) {
            return;
        }
        Arrays.sort(packs);
        for (File pack : packs) {
            Root root = openPack(pack, "Structure pack");
            if (root != null) {
                root.source = pack;
                DROP_INS.add(root);
            }
        }
        if (!DROP_INS.isEmpty()) {
            BackportCore.LOGGER.info("Structure packs in {}: {}", folder, DROP_INS);
        }
    }

    /** @return a drop-in data pack as a root: its base, its overlays on top, its filter; null if it cannot be read */
    @Nullable
    private static Root dataPackRoot(PackRepository.Pack p) {
        try {
            List<Root> layers = new ArrayList<Root>();
            Root base = layer(p, p.base);
            // A pack with no pack.mcmeta is still a data pack: read for the format Core claims.
            base.format = p.meta.baseFormat() != null ? p.meta.baseFormat() : PackFormats.claimed();
            layers.add(base);
            for (PackMeta.Overlay o : p.overlays()) {
                // An overlay applies at the format Core claims, so its files are written for that one.
                Root overlay = layer(p, p.base + o.directory + "/");
                overlay.format = PackFormats.claimed();
                layers.add(overlay);
            }
            Root root = layers.size() == 1 ? layers.get(0) : new LayeredRoot(p.file.getName(), layers);
            root.format = base.format;
            root.source = p.file;
            root.filters = p.meta.filters;
            root.newest = p.meta.newestFormat() == null ? 0 : p.meta.newestFormat().major;
            return root;
        } catch (IOException | RuntimeException e) {
            BackportCore.LOGGER.error("Could not read data pack {}.", p.file, e);
            return null;
        }
    }

    private static Root layer(PackRepository.Pack p, String base) throws IOException {
        return p.file.isDirectory() ? new FolderRoot(p.file, base) : new ArchiveRoot(p.file, base);
    }

    /**
     * @param index the root the file is from: its place in the drop-in list, or -1 for a jar or class path folder
     * @return true when a drop-in pack above it filters the file out
     */
    private static boolean hiddenAbove(List<Root> roots, String path, int index) {
        for (int i = index + 1; i < roots.size(); i++) {
            for (PackMeta.Filter f : roots.get(i).filters) {
                if (f.matchesDataPath(path)) {
                    return true;
                }
            }
        }
        return false;
    }

    /** @return the mod jars and class path folders Core looks through for {@code data/}, in load order */
    public static List<File> sourceRoots() {
        return new ArrayList<File>(classPathRoots());
    }

    private static synchronized List<Root> dropIns() {
        if (!dropInsScanned || scannedClaim != null && !scannedClaim.equals(PackFormats.claimed())) {
            scanDropIns();
        }
        return new ArrayList<Root>(DROP_INS);
    }

    /**
     * The packs a file is read from, lowest first: the drop-in packs, then, for what world generation reads (a
     * structure, set, pool, processor list, feature or template), the open world's.
     */
    private static List<Root> roots(String path) {
        List<Root> out = dropIns();
        List<Root> world = worldRoots;
        List<Root> templates = templateRoots;
        if (templates != null && worldgen(path) && !path.startsWith("worldgen/", path.indexOf('/', 5) + 1)) {
            world = templates;
        }
        if (!world.isEmpty() && worldgen(path)) {
            out.addAll(world);
        }
        return out;
    }

    /**
     * Every data pack in force, lowest first, for world generation: the drop-in data packs, then the open world's.
     * Since 1.9.0.
     */
    public static List<com.exiledradio.backportcore.worldgen.pack.gen.Layer> layers() {
        List<com.exiledradio.backportcore.worldgen.pack.gen.Layer> out = new ArrayList<com.exiledradio.backportcore.worldgen.pack.gen.Layer>();
        for (Root r : dropIns()) {
            if (r.format != null) {
                out.add(new PackLayer(r));
            }
        }
        for (PackRepository.Pack p : PackRepository.worldPacks()) {
            Root r = p.enabled() ? dataPackRoot(p) : null;
            if (r != null) {
                out.add(new PackLayer(r));
            }
        }
        return out;
    }

    /** The same of any packs, lowest first, whether a world has them or not. */
    public static List<com.exiledradio.backportcore.worldgen.pack.gen.Layer> layers(List<PackRepository.Pack> packs) {
        List<com.exiledradio.backportcore.worldgen.pack.gen.Layer> out = new ArrayList<com.exiledradio.backportcore.worldgen.pack.gen.Layer>();
        for (PackRepository.Pack p : packs) {
            Root r = dataPackRoot(p);
            if (r != null) {
                out.add(new PackLayer(r));
            }
        }
        return out;
    }

    private static final class PackLayer implements com.exiledradio.backportcore.worldgen.pack.gen.Layer {
        private final Root root;
        private final Set<String> paths;

        PackLayer(Root root) {
            this.root = root;
            Set<String> all = new java.util.LinkedHashSet<String>();
            try {
                all.addAll(root.list("data"));
            } catch (IOException e) {
                BackportCore.LOGGER.error("Could not look through data pack {}.", root, e);
            }
            this.paths = all;
        }

        @Nullable
        @Override
        public JsonElement json(String namespace, String folder, String path) {
            String full = "data/" + namespace + "/" + folder + "/" + path + ".json";
            if (!this.paths.contains(full)) {
                return null;
            }
            try (InputStream in = this.root.open(full)) {
                return in == null ? null : new com.google.gson.JsonParser().parse(new java.io.InputStreamReader(in, java.nio.charset.StandardCharsets.UTF_8));
            } catch (IOException | RuntimeException e) {
                BackportCore.LOGGER.error("Could not read {} of data pack {}.", full, this.root, e);
                return null;
            }
        }

        @Override
        public List<String> ids(String folder) {
            List<String> out = new ArrayList<String>();
            for (String p : this.paths) {
                int slash = p.indexOf('/', 5);
                if (slash > 0 && p.startsWith(folder + "/", slash + 1) && p.endsWith(".json")) {
                    out.add(p.substring(5, slash) + ":" + p.substring(slash + folder.length() + 2, p.length() - 5));
                }
            }
            return out;
        }

        @Override
        public int format() {
            return this.root.newest;
        }

        @Override
        public boolean hides(String namespace, String path) {
            for (PackMeta.Filter f : this.root.filters) {
                if (f.matches(namespace, path)) {
                    return true;
                }
            }
            return false;
        }
    }

    /**
     * {@code /reload}: structure templates are read again, from the world's packs that are on now. They are the one thing
     * of world generation today's game reads then ({@code StructureTemplateManager.onResourceManagerReload}); structures,
     * sets, pools and processors stay until the world opens again. Since 1.9.0.
     */
    public static void reloadTemplates(List<PackRepository.Pack> packs) {
        List<Root> out = new ArrayList<Root>();
        for (PackRepository.Pack p : packs) {
            Root root = p.enabled() && p.file.isDirectory() ? dataPackRoot(p) : null;
            if (root != null) {
                out.add(root);
            }
        }
        templateRoots = Collections.unmodifiableList(out);
        JigsawPools.forgetTemplates();
        ModernTemplate.clearCache();
    }

    /** @return true for {@code data/<ns>/worldgen/}, {@code structure/} and {@code structures/} */
    private static boolean worldgen(String path) {
        int slash = path.startsWith("data/") ? path.indexOf('/', 5) : -1;
        return slash > 0 && (path.startsWith("worldgen/", slash + 1) || path.startsWith("structure/", slash + 1)
                || path.startsWith("structures/", slash + 1));
    }

    /**
     * The world opens: its packs that are on join the drop-in packs for world generation's files until it closes, as
     * today's game reads them once when a world opens ({@code /reload} does not change them). Null: it closed.
     * Since 1.9.0.
     */
    public static void worldOpened(@Nullable List<PackRepository.Pack> packs) {
        List<Root> out = new ArrayList<Root>();
        List<PackRepository.Pack> used = new ArrayList<PackRepository.Pack>();
        for (PackRepository.Pack p : packs == null ? Collections.<PackRepository.Pack>emptyList() : packs) {
            // Folders only, as WorldFiles reads a world's other files.
            Root root = p.enabled() && p.file.isDirectory() ? dataPackRoot(p) : null;
            if (root != null) {
                out.add(root);
                used.add(p);
            }
        }
        templateRoots = null;
        worldPacks = Collections.unmodifiableList(used);
        worldRoots = out.isEmpty() ? Collections.<Root>emptyList() : Collections.unmodifiableList(out);
    }

    /** @return the open world's packs {@link #worldOpened} took, lowest first; empty with no world open */
    static List<PackRepository.Pack> openWorldPacks() {
        return worldPacks;
    }

    /** @return the names of the drop-in packs read */
    public static List<String> dropInNames() {
        List<String> out = new ArrayList<String>();
        for (Root r : dropIns()) {
            out.add(r.name);
        }
        return out;
    }

    /**
     * One pack of a drop-in folder: a folder or a {@code .zip} or {@code .jar}, its {@code data/} at its root or inside
     * one top folder.
     *
     * @return the pack, or null when it is none (logged when it looks like one but cannot be read)
     */
    @Nullable
    private static Root openPack(File pack, String what) {
        String n = pack.getName().toLowerCase(Locale.ROOT);
        try {
            if (pack.isDirectory()) {
                String base = "";
                if (!new File(pack, "data").isDirectory()) {
                    File[] inner = pack.listFiles(f -> f.isDirectory() && new File(f, "data").isDirectory());
                    if (inner == null || inner.length != 1) {
                        BackportCore.LOGGER.warn("{} {} has no data folder; it is left out.", what, pack);
                        return null;
                    }
                    base = inner[0].getName() + "/";
                }
                return new FolderRoot(pack, base);
            } else if (n.endsWith(".zip") || n.endsWith(".jar")) {
                return new ArchiveRoot(pack);
            }
        } catch (IOException | RuntimeException e) {
            BackportCore.LOGGER.error("Could not read {} {}.", what.toLowerCase(Locale.ROOT), pack, e);
        }
        return null;
    }

    /**
     * Every {@code data/<ns>/<folder>/...json} that {@link #list} finds (mod jars, class path folders, the structure
     * packs), then the packs of a feature's own drop-in folder, laid out the same way, whose files replace earlier
     * ones of the same id. Used by {@code loot.LootModifierFiles} for {@code config/backportcore/loot_modifiers/}.
     *
     * @param dropIns the feature's drop-in folder; created, empty, when it is missing
     * @param what    how log lines name one of its packs ({@code "Loot modifier pack"})
     * @return id ({@code <ns>:<path>} without {@code .json}) to the file's JSON, in the order found; unreadable files
     *         are logged and left out
     * @since 1.6.0
     */
    public static Map<ResourceLocation, JsonElement> listJson(String folder, File dropIns, String what) {
        Map<ResourceLocation, JsonElement> out = new LinkedHashMap<ResourceLocation, JsonElement>();
        for (Map.Entry<ResourceLocation, String> e : list(folder, ".json").entrySet()) {
            JsonElement json = json(e.getValue());
            if (json != null) {
                out.put(e.getKey(), json);
            }
        }
        if (!dropIns.isDirectory() && !dropIns.mkdirs()) {
            return out;
        }
        File[] packs = dropIns.listFiles();
        if (packs == null) {
            return out;
        }
        Arrays.sort(packs);
        for (File pack : packs) {
            Root r = openPack(pack, what);
            if (r == null) {
                continue;
            }
            Map<ResourceLocation, String> found = new LinkedHashMap<ResourceLocation, String>();
            try {
                collect(r, folder, ".json", found);
            } catch (IOException | RuntimeException e) {
                BackportCore.LOGGER.error("Could not look through {} {}.", what.toLowerCase(Locale.ROOT), r, e);
                continue;
            }
            for (Map.Entry<ResourceLocation, String> e : found.entrySet()) {
                try {
                    InputStream in = r.open(e.getValue());
                    JsonElement json = in == null ? null : parse(in, r + ": " + e.getValue());
                    if (json != null) {
                        out.remove(e.getKey());
                        out.put(e.getKey(), json);
                    }
                } catch (IOException ex) {
                    BackportCore.LOGGER.error("Could not read {} from {} {}.", e.getValue(), what.toLowerCase(Locale.ROOT), r, ex);
                }
            }
        }
        return out;
    }

    // ---- reading one file

    /**
     * @param path from the pack's root, {@code data/<namespace>/...}
     * @return the file: the last drop-in pack's that has it (a later pack goes over an earlier one, as in today's game),
     *         else the class path's; null if none has it
     */
    @Nullable
    public static InputStream open(String path) {
        List<Root> roots = roots(path);
        for (int i = roots.size() - 1; i >= 0; i--) {
            Root r = roots.get(i);
            if (hiddenAbove(roots, path, i)) {
                continue;
            }
            try {
                InputStream in = r.open(path);
                if (in != null) {
                    return in;
                }
            } catch (IOException e) {
                BackportCore.LOGGER.error("Could not read {} from structure pack {}.", path, r, e);
            }
        }
        if (hiddenAbove(roots, path, -1)) {
            return null;
        }
        return DataPacks.class.getResourceAsStream("/" + path);
    }

    /** @return true if {@link #open} finds the file */
    public static boolean exists(String path) {
        InputStream in = open(path);
        if (in == null) {
            return false;
        }
        try {
            in.close();
        } catch (IOException ignored) {
            // nothing to do
        }
        return true;
    }

    /** @return the file as JSON, or null (missing, or logged as unreadable) */
    @Nullable
    public static JsonElement json(String path) {
        InputStream in = open(path);
        return in == null ? null : parse(in, path);
    }

    @Nullable
    private static JsonElement parse(InputStream in, String what) {
        try (Reader reader = new InputStreamReader(in, StandardCharsets.UTF_8)) {
            return new JsonParser().parse(reader);
        } catch (Exception e) {
            BackportCore.LOGGER.error("Could not read {}.", what, e);
            return null;
        }
    }

    /**
     * Every copy of a file, class path first (in its order), then the drop-in packs: what a tag merges.
     */
    public static List<JsonElement> jsonAll(String path) {
        List<JsonElement> out = new ArrayList<JsonElement>();
        for (Sourced s : jsonAllSourced(path)) {
            out.add(s.json);
        }
        return out;
    }

    /** A copy of a file, and the format its pack is written for. Since 1.8.0. */
    public static final class Sourced {
        public final JsonElement json;
        /** The data pack's format for this file; null for a mod jar's or a structure pack's (today's or 1.12.2's ids). */
        @Nullable
        public final PackFormat format;

        Sourced(JsonElement json, @Nullable PackFormat format) {
            this.json = json;
            this.format = format;
        }

        /** A copy from somewhere else (a world pack, a server's sync packet). Since 1.9.0. */
        public static Sourced of(JsonElement json, @Nullable PackFormat format) {
            return new Sourced(json, format);
        }
    }

    /** {@link #jsonAll}, each copy with the format it is written for. Since 1.8.0. */
    public static List<Sourced> jsonAllSourced(String path) {
        List<Sourced> out = new ArrayList<Sourced>();
        List<Root> roots = roots(path);
        try {
            // A data pack's filter can hide every jar's copy.
            Enumeration<URL> urls = hiddenAbove(roots, path, -1) ? Collections.<URL>emptyEnumeration()
                    : DataPacks.class.getClassLoader().getResources(path);
            Set<String> seen = new LinkedHashSet<String>();
            while (urls.hasMoreElements()) {
                URL u = urls.nextElement();
                if (seen.add(u.toString())) {
                    JsonElement e = parse(u.openStream(), u.toString());
                    if (e != null) {
                        out.add(new Sourced(e, null));
                    }
                }
            }
        } catch (IOException e) {
            BackportCore.LOGGER.error("Could not list {} on the class path.", path, e);
        }
        for (int i = 0; i < roots.size(); i++) {
            Root r = roots.get(i);
            if (hiddenAbove(roots, path, i)) {
                continue;
            }
            try {
                InputStream in = r.open(path);
                if (in != null) {
                    JsonElement e = parse(in, r + ": " + path);
                    if (e != null) {
                        out.add(new Sourced(e, r.formatOf(path)));
                    }
                }
            } catch (IOException e) {
                BackportCore.LOGGER.error("Could not read {} from structure pack {}.", path, r, e);
            }
        }
        return out;
    }

    // ---- listing

    /**
     * Every file of a datapack folder in every namespace: {@code list("worldgen/structure", ".json")} finds
     * {@code data/<ns>/worldgen/structure/<path>.json} in every mod jar and class path folder, then in the drop-in packs
     * (which replace a jar's file of the same id).
     *
     * @return id ({@code <ns>:<path>}, without the extension) to the file's path from the pack root, in the order found
     */
    public static Map<ResourceLocation, String> list(String folder, String ext) {
        Map<ResourceLocation, String> out = new LinkedHashMap<ResourceLocation, String>();
        for (File root : classPathRoots()) {
            try {
                if (root.isDirectory()) {
                    collect(new FolderRoot(root, ""), folder, ext, out);
                } else if (root.isFile()) {
                    collectJar(root, folder, ext, out);
                }
            } catch (IOException | RuntimeException e) {
                BackportCore.LOGGER.debug("Could not look through {} for {}: {}", root, folder, e.toString());
            }
        }
        for (Root r : roots("data/x/" + folder + "/")) {
            if (!r.filters.isEmpty()) {
                // A data pack's filter hides the files of everything below it.
                out.values().removeIf(path -> {
                    for (PackMeta.Filter f : r.filters) {
                        if (f.matchesDataPath(path)) {
                            return true;
                        }
                    }
                    return false;
                });
            }
            try {
                collect(r, folder, ext, out);
            } catch (IOException | RuntimeException e) {
                BackportCore.LOGGER.error("Could not look through structure pack {}.", r, e);
            }
        }
        return out;
    }

    private static void collect(Root root, String folder, String ext, Map<ResourceLocation, String> out) throws IOException {
        if (root instanceof FolderRoot) {
            File data = new File(((FolderRoot) root).dir, root.base + "data");
            for (File ns : PackFolders.folders(data)) {
                String prefix = "data/" + ns.getName() + "/" + folder;
                for (String path : root.list(prefix)) {
                    add(path, folder, ext, out);
                }
            }
        } else {
            for (String path : root.list("data")) {
                add(path, folder, ext, out);
            }
        }
    }

    private static void collectJar(File jar, String folder, String ext, Map<ResourceLocation, String> out) throws IOException {
        for (String n : jarNames(jar)) {
            add(n, folder, ext, out);
        }
    }

    /** The jar's {@code data/} files and {@code assets/} structure files, read once per {@link #scanDropIns}. */
    private static List<String> jarNames(File jar) throws IOException {
        List<String> names;
        synchronized (JAR_NAMES) {
            names = JAR_NAMES.get(jar);
        }
        if (names == null) {
            names = new ArrayList<String>();
            try (ZipFile zip = new ZipFile(jar)) {
                Enumeration<? extends ZipEntry> entries = zip.entries();
                while (entries.hasMoreElements()) {
                    ZipEntry e = entries.nextElement();
                    String n = e.getName();
                    if (!e.isDirectory() && (n.startsWith("data/") || isAssetStructure(n))) {
                        names.add(n);
                    }
                }
            }
            Collections.sort(names);
            synchronized (JAR_NAMES) {
                JAR_NAMES.put(jar, names);
            }
        }
        return names;
    }

    /** {@code assets/<ns>/structure(s)/...nbt}: where 1.12.2 mods (and Core) keep their templates. */
    private static boolean isAssetStructure(String n) {
        return n.startsWith("assets/") && n.endsWith(".nbt") && (n.contains("/structures/") || n.contains("/structure/"));
    }

    /** One file found by {@link #everyFile}: its path from the pack root, and where it is. */
    public static final class Found {
        public final String path;
        /** The jar, folder or drop-in pack holding it. */
        public final String root;
        private final Root dropIn;

        Found(String path, String root, @Nullable Root dropIn) {
            this.path = path;
            this.root = root;
            this.dropIn = dropIn;
        }

        /** @return true for a drop-in or world pack's file, false for a mod's */
        boolean inPack() {
            return this.dropIn != null;
        }

        /** @return a folder pack's file, or null for one in an archive or a mod's */
        @Nullable
        File file() {
            Root r = this.dropIn;
            if (r instanceof LayeredRoot) {
                List<Root> layers = ((LayeredRoot) r).layers;
                for (int i = layers.size() - 1; i >= 0; i--) {
                    if (!(layers.get(i) instanceof FolderRoot)) {
                        return null;
                    }
                    File f = ((FolderRoot) layers.get(i)).file(this.path);
                    if (PackFolders.isFile(f)) {
                        return f;
                    }
                }
                return null;
            }
            return r instanceof FolderRoot ? ((FolderRoot) r).file(this.path) : null;
        }

        /** @return the file's bytes, or null if it cannot be read */
        @Nullable
        public InputStream open() throws IOException {
            if (this.dropIn != null) {
                return this.dropIn.open(this.path);
            }
            return DataPacks.class.getResourceAsStream("/" + this.path);
        }
    }

    /**
     * Every structure file ({@code .nbt} under {@code data/<ns>/structure(s)/} or {@code assets/<ns>/structure(s)/})
     * and every {@code .json} under {@code data/<ns>/worldgen/}, in every mod jar, class path folder and drop-in pack,
     * for {@link ModernBlockScan}. A drop-in's file replaces a jar's of the same path.
     *
     * @param stamp gets each root's name, size and date, to tell whether anything changed since a cached scan
     * @since 1.5.0
     */
    public static List<Found> everyFile(StringBuilder stamp) {
        Map<String, Found> out = new LinkedHashMap<String, Found>();
        for (File root : classPathRoots()) {
            try {
                if (root.isDirectory()) {
                    List<String> paths = new ArrayList<String>();
                    for (String top : new String[] {"data", "assets"}) {
                        FolderRoot.walk(new File(root, top), top + "/", paths);
                    }
                    long newest = 0;
                    for (String path : paths) {
                        if (wanted(path)) {
                            out.put(path, new Found(path, root.getName(), null));
                            newest = Math.max(newest, new File(root, path).lastModified());
                        }
                    }
                    stamp.append(root).append('|').append(paths.size()).append('|').append(newest).append('\n');
                } else if (root.isFile()) {
                    for (String path : jarNames(root)) {
                        if (wanted(path)) {
                            out.put(path, new Found(path, root.getName(), null));
                        }
                    }
                    stamp.append(root).append('|').append(root.length()).append('|').append(root.lastModified()).append('\n');
                }
            } catch (IOException | RuntimeException e) {
                BackportCore.LOGGER.debug("Could not look through {} for structure files: {}", root, e.toString());
            }
        }
        File folder = dropInFolder();
        for (Root r : dropIns()) {
            try {
                for (String path : r.list("data")) {
                    if (wanted(path)) {
                        out.put(path, new Found(path, r.name, r));
                    }
                }
            } catch (IOException | RuntimeException e) {
                BackportCore.LOGGER.error("Could not look through structure pack {}.", r, e);
            }
            File f = r.source != null ? r.source : new File(folder, r.name);
            stamp.append(f).append('|').append(f.isFile() ? f.length() : -1).append('|').append(newest(f)).append('\n');
        }
        return new ArrayList<Found>(out.values());
    }

    /** {@link #everyFile}'s files of the drop-in packs that are on and the open world's packs, topmost copies. Since 1.9.0. */
    public static List<Found> packFiles() {
        Map<String, Found> out = new LinkedHashMap<String, Found>();
        List<Root> roots = dropIns();
        roots.addAll(worldRoots);
        for (Root r : roots) {
            try {
                for (String path : r.list("data")) {
                    if (wanted(path)) {
                        out.put(path, new Found(path, r.name, r));
                    }
                }
            } catch (IOException | RuntimeException e) {
                BackportCore.LOGGER.error("Could not look through structure pack {}.", r, e);
            }
        }
        return new ArrayList<Found>(out.values());
    }

    private static boolean wanted(String path) {
        if (isAssetStructure(path)) {
            return true;
        }
        if (!path.startsWith("data/")) {
            return false;
        }
        return path.endsWith(".nbt") && (path.contains("/structure/") || path.contains("/structures/"))
                || path.endsWith(".json") && path.contains("/worldgen/");
    }

    private static long newest(File f) {
        if (!f.isDirectory()) {
            return f.lastModified();
        }
        long n = f.lastModified();
        for (PackFolders.Child c : PackFolders.list(f)) {
            n = Math.max(n, c.directory ? newest(c.file) : c.modified != 0 ? c.modified : c.file.lastModified());
        }
        return n;
    }

    /** Adds {@code data/<ns>/<folder>/<rest><ext>} as {@code <ns>:<rest>}; any other path is skipped. */
    private static void add(String path, String folder, String ext, Map<ResourceLocation, String> out) {
        if (!path.startsWith("data/") || !path.endsWith(ext)) {
            return;
        }
        int slash = path.indexOf('/', 5);
        if (slash < 0) {
            return;
        }
        String ns = path.substring(5, slash);
        String prefix = "data/" + ns + "/" + folder + "/";
        if (!path.startsWith(prefix) || path.length() <= prefix.length() + ext.length()) {
            return;
        }
        String rest = path.substring(prefix.length(), path.length() - ext.length());
        try {
            ResourceLocation id = new ResourceLocation(ns, rest);
            // A later root replaces an earlier one's file of the same path; keep the order of first sight.
            out.put(id, path);
        } catch (RuntimeException e) {
            BackportCore.LOGGER.debug("Skipping data file with an unusable name: {}", path);
        }
    }

    /**
     * Mod jars and folders, and the class path's folders (a development workspace's resources): where a mod's
     * {@code data/} can be. Other jars on the class path (libraries) are not looked through.
     */
    private static synchronized List<File> classPathRoots() {
        if (classPathRoots == null) {
            Set<File> roots = new LinkedHashSet<File>();
            for (ModContainer mod : Loader.instance().getModList()) {
                File source = mod.getSource();
                if (source != null && !source.getName().endsWith(".class")) {
                    roots.add(source.getAbsoluteFile());
                }
            }
            if (Launch.classLoader != null) {
                for (URL u : Launch.classLoader.getSources()) {
                    if (!"file".equals(u.getProtocol())) {
                        continue;
                    }
                    try {
                        File f = new File(u.toURI()).getAbsoluteFile();
                        if (f.isDirectory()) {
                            roots.add(f);
                        }
                    } catch (Exception ignored) {
                        // not a plain file URL
                    }
                }
            }
            classPathRoots = new ArrayList<File>(roots);
        }
        return classPathRoots;
    }
}
