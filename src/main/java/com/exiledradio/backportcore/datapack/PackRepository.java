package com.exiledradio.backportcore.datapack;

import com.exiledradio.backportcore.BackportCore;
import com.exiledradio.backportcore.CoreConfig;
import com.exiledradio.backportcore.datapack.codec.DecodeException;
import com.exiledradio.backportcore.loot.PackLootTables;
import com.exiledradio.backportcore.structure.DataPacks;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;

import net.minecraftforge.common.DimensionManager;
import net.minecraftforge.fml.common.Loader;
import net.minecraftforge.fml.common.ModContainer;

import javax.annotation.Nullable;
import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.io.OutputStreamWriter;
import java.io.Reader;
import java.io.Writer;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.Enumeration;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.TreeSet;
import java.util.zip.ZipEntry;
import java.util.zip.ZipFile;

/**
 * Every data pack the game has, lowest first: mod jars' {@code data/} ({@code mod/<modid>}), the old drop-in folder
 * {@code config/backportcore/structures/} ({@code structures/<name>}), the drop-in folder
 * {@code config/backportcore/datapacks/} ({@code global/<name>}), then the running world's {@code datapacks/}
 * ({@code file/<name>}, as today's game names them; server only). Reads each pack's {@code pack.mcmeta} for its
 * formats, overlays and filter, and keeps which packs are switched off: global packs in
 * {@code config/backportcore/datapacks.json}, a world's in {@code <world>/backportcore/datapacks.json}. Mod jars' data
 * is the family's base layer and is always on.
 *
 * <p>Since 1.9.0 a world's file may also name drop-in packs ({@code global/...}, {@code structures/...}): while that
 * world is open ({@link #enterWorld}) those are on or off as it says, whatever the global file says, as a pack chosen
 * on today's Create New World screen stays that world's own choice. The order of its {@code Enabled} list is the order
 * the packs go in, lowest first, as in today's {@code level.dat}.
 *
 * <p>Only while {@code dataPacks.enabled} is on; off, Core reads {@code config/backportcore/structures/} and world
 * folders as it did before.
 *
 * @since 1.8.0
 */
public final class PackRepository {

    /** The drop-in folder (decision D4), under the config folder. */
    public static final String GLOBAL_FOLDER = "backportcore/datapacks";

    private static final Gson GSON = new GsonBuilder().setPrettyPrinting().create();

    /** Where a pack comes from, lowest first. */
    public enum Source {
        MOD("mod"),
        /** {@code config/backportcore/structures/}, the old name of the drop-in folder. */
        STRUCTURES("structures"),
        GLOBAL("global"),
        WORLD("file");

        public final String prefix;

        Source(String prefix) {
            this.prefix = prefix;
        }
    }

    /** One pack. */
    public static final class Pack {
        public final String id;
        public final Source source;
        /** The folder, {@code .zip} or {@code .jar}; a world's zip is unpacked ({@link UnpackedPacks}), and this is that folder. */
        public final File file;
        /** Where the pack starts inside {@link #file}: {@code ""}, or one top folder ({@code "MyPack/"}). */
        public final String base;
        public final PackMeta meta;
        /** Why {@code pack.mcmeta} did not read (then {@link #meta} is {@link PackMeta#NONE}), or null. */
        @Nullable
        public final String metaProblem;
        final boolean hasMeta;
        boolean enabled = true;
        @Nullable
        private List<String> files;

        Pack(String id, Source source, File file, String base, PackMeta meta, @Nullable String metaProblem, boolean hasMeta) {
            this.id = id;
            this.source = source;
            this.file = file;
            this.base = base;
            this.meta = meta;
            this.metaProblem = metaProblem;
            this.hasMeta = hasMeta;
        }

        public boolean enabled() {
            return this.enabled;
        }

        /** @return true for a mod jar's data, which cannot be switched off */
        public boolean required() {
            return this.source == Source.MOD;
        }

        /** @return the overlays that apply at the format Core claims, in file order (later ones on top) */
        public List<PackMeta.Overlay> overlays() {
            return this.meta.overlaysFor(PackFormats.claimed());
        }

        /**
         * @return the format the pack's base files are read at: the lowest {@code pack.mcmeta} states, else guessed from
         *         its folder names (see {@link #formatGuessed()})
         */
        public PackFormat baseFormat() {
            PackFormat f = this.meta.baseFormat();
            return f != null ? f : guessFormat(files());
        }

        /** @return true when {@link #baseFormat()} is a guess (no readable {@code pack.mcmeta}) */
        public boolean formatGuessed() {
            return this.meta.baseFormat() == null;
        }

        /** @return every file of the pack, from the pack's root ({@code data/...}, overlay folders), sorted */
        public synchronized List<String> files() {
            if (this.files == null) {
                List<String> out = new ArrayList<String>();
                try {
                    listFiles(this.file, this.base, this.source == Source.MOD, out);
                } catch (IOException | RuntimeException e) {
                    BackportCore.LOGGER.error("Could not list data pack {}.", this.id, e);
                }
                Collections.sort(out);
                this.files = Collections.unmodifiableList(out);
            }
            return this.files;
        }

        /** @return the file at {@code path} from the pack's root, or null */
        @Nullable
        public InputStream open(String path) throws IOException {
            return PackRepository.open(this.file, this.base + path);
        }

        @Override
        public String toString() {
            return this.id;
        }
    }

    private static final Object LOCK = new Object();
    @Nullable
    private static List<Pack> modPacks;
    @Nullable
    private static List<Pack> globalPacks;
    /** A world's packs by its folder; read again after {@link #reload}. */
    private static final Map<File, List<Pack>> WORLD_PACKS = new HashMap<File, List<Pack>>();
    /** The world whose own choice of drop-in packs is in force, or null. */
    @Nullable
    private static volatile File openWorld;

    private PackRepository() {
    }

    /** @return true while {@code dataPacks.enabled} is on */
    public static boolean active() {
        return CoreConfig.dataPacks.enabled;
    }

    // ---- folders

    /** @return {@code config/backportcore/datapacks} */
    public static File globalFolder() {
        return new File(Loader.instance().getConfigDir(), GLOBAL_FOLDER);
    }

    private static File globalState() {
        return new File(Loader.instance().getConfigDir(), "backportcore/datapacks.json");
    }

    /**
     * @return the open world's folder, or null. Known from before its first chunk on, when Forge's
     *         {@code getCurrentSaveRootDirectory} still says null. Since 1.9.0.
     */
    @Nullable
    public static File worldRoot() {
        if (closed) {
            // Forge names the stopped server until the next one.
            return null;
        }
        File open = openWorld;
        if (open != null) {
            return open;
        }
        try {
            return DimensionManager.getCurrentSaveRootDirectory();
        } catch (RuntimeException e) {
            return null;
        }
    }

    static File worldState(File world) {
        return new File(world, "backportcore/datapacks.json");
    }

    // ---- the packs

    /** Forgets every pack read, so the next call reads the folders again ({@code /reload}, tests). */
    public static void reload() {
        synchronized (LOCK) {
            modPacks = null;
            globalPacks = null;
            WORLD_PACKS.clear();
        }
        PackFiles.forget();
        PackLootTables.forget();
    }

    /** The last world closed and no other opened yet. */
    private static volatile boolean closed;

    /**
     * A world opens (its own choice of drop-in packs is in force from now on) or, with null, closes. Forgets every
     * pack read. Since 1.9.0.
     */
    static void enterWorld(@Nullable File world) {
        closed = world == null;
        synchronized (LOCK) {
            openWorld = world;
        }
        reload();
    }

    /** @return true while an open world's file names drop-in packs, so they may differ from the game's. Since 1.9.0. */
    public static boolean worldChoosesGlobal() {
        File world;
        synchronized (LOCK) {
            world = openWorld;
        }
        return world != null && readState(worldState(world)).namesGlobal();
    }

    /** @return the drop-in packs ({@code structures/}, then {@code datapacks/}), enabled or not, lowest first */
    public static List<Pack> globalPacks() {
        synchronized (LOCK) {
            if (globalPacks == null) {
                File folder = globalFolder();
                if (!folder.isDirectory() && !folder.mkdirs()) {
                    BackportCore.LOGGER.warn("Could not make {}.", folder);
                }
                List<Pack> out = new ArrayList<Pack>();
                scanFolder(DataPacks.dropInFolder(), Source.STRUCTURES, out);
                scanFolder(folder, Source.GLOBAL, out);
                applyState(out, readState(globalState()));
                if (openWorld != null) {
                    applyWorldChoice(out, readState(worldState(openWorld)));
                }
                globalPacks = Collections.unmodifiableList(out);
            }
            return globalPacks;
        }
    }

    /** @return the drop-in packs that are on, lowest first */
    public static List<Pack> enabledGlobalPacks() {
        List<Pack> out = new ArrayList<Pack>();
        for (Pack p : globalPacks()) {
            if (p.enabled) {
                out.add(p);
            }
        }
        return out;
    }

    /** @return each mod jar's or class path folder's {@code data/}, one pack per jar (lists the jars: not at startup) */
    public static List<Pack> modPacks() {
        synchronized (LOCK) {
            if (modPacks == null) {
                Map<File, String> names = new LinkedHashMap<File, String>();
                for (ModContainer mod : Loader.instance().getModList()) {
                    File source = mod.getSource();
                    if (source != null && !names.containsKey(source.getAbsoluteFile())) {
                        names.put(source.getAbsoluteFile(), mod.getModId());
                    }
                }
                List<Pack> out = new ArrayList<Pack>();
                Set<String> ids = new LinkedHashSet<String>();
                for (File root : DataPacks.sourceRoots()) {
                    String name = names.get(root);
                    if (name == null) {
                        name = root.getName().toLowerCase(Locale.ROOT);
                    }
                    String id = Source.MOD.prefix + "/" + name;
                    for (int n = 2; !ids.add(id); n++) {
                        id = Source.MOD.prefix + "/" + name + "_" + n;
                    }
                    Pack p = new Pack(id, Source.MOD, root, "", PackMeta.NONE, null, false);
                    if (hasData(p)) {
                        out.add(p);
                    }
                }
                modPacks = Collections.unmodifiableList(out);
            }
            return modPacks;
        }
    }

    private static boolean hasData(Pack p) {
        for (String f : p.files()) {
            if (f.startsWith("data/")) {
                return true;
            }
        }
        return false;
    }

    /** @return the running world's packs, enabled or not, in name order; empty with no world */
    public static List<Pack> worldPacks() {
        File world = worldRoot();
        return world == null ? Collections.<Pack>emptyList() : worldPacks(world);
    }

    /** Forgets the world packs read, so the next call lists the world's folder again (a pack added while it runs). */
    public static void forgetWorldPacks() {
        synchronized (LOCK) {
            WORLD_PACKS.clear();
        }
        PackFiles.forget();
    }

    /** @return the packs of the world saved in {@code world}, enabled or not, in name order */
    public static List<Pack> worldPacks(File world) {
        File key = world.getAbsoluteFile();
        synchronized (LOCK) {
            List<Pack> packs = WORLD_PACKS.get(key);
            if (packs == null) {
                List<Pack> out = new ArrayList<Pack>();
                scanFolder(new File(world, "datapacks"), Source.WORLD, out);
                UnpackedPacks.tidy(world);
                State state = readState(worldState(world));
                applyState(out, state);
                order(out, state);
                packs = Collections.unmodifiableList(out);
                WORLD_PACKS.put(key, packs);
            }
            return packs;
        }
    }

    /** @return every pack, lowest first: mods, drop-ins, then the world's */
    public static List<Pack> all() {
        List<Pack> out = new ArrayList<Pack>(modPacks());
        out.addAll(globalPacks());
        out.addAll(worldPacks());
        return out;
    }

    /** @return the pack of that id ({@code file/MyPack}, or the name alone when only one pack has it), or null */
    @Nullable
    public static Pack find(String id) {
        List<Pack> all = all();
        for (Pack p : all) {
            if (p.id.equals(id)) {
                return p;
            }
        }
        Pack only = null;
        for (Pack p : all) {
            if (p.id.substring(p.id.indexOf('/') + 1).equals(id)) {
                if (only != null) {
                    return null;
                }
                only = p;
            }
        }
        return only;
    }

    /**
     * Switches a pack on or off and saves it. A world's pack takes effect at once for what Core reads from world packs;
     * a drop-in pack at the next {@code /reload} for tags, and at the next start for the rest. Where the open world has
     * its own choice of a drop-in pack, that choice changes and the other worlds keep theirs.
     *
     * @return false for a mod's data, which cannot be switched off
     */
    public static boolean setEnabled(Pack pack, boolean on) {
        if (pack.required()) {
            return false;
        }
        synchronized (LOCK) {
            pack.enabled = on;
            if (pack.source == Source.WORLD) {
                File world = worldRoot();
                if (world != null) {
                    writeState(worldState(world), worldPacks(world));
                }
            } else if (openWorld != null && readState(worldState(openWorld)).names(pack.id)) {
                State s = readState(worldState(openWorld));
                s.enabled.remove(pack.id);
                s.disabled.remove(pack.id);
                (on ? s.enabled : s.disabled).add(pack.id);
                writeState(worldState(openWorld), s);
            } else {
                State had = readState(globalState());
                List<Pack> packs = globalPacks();
                if (openWorld == null) {
                    writeState(globalState(), packs);
                } else {
                    // What the open world overrides is not the game's state.
                    had.enabled.remove(pack.id);
                    had.disabled.remove(pack.id);
                    (on ? had.enabled : had.disabled).add(pack.id);
                    writeState(globalState(), had);
                }
            }
        }
        PackFiles.forget();
        return true;
    }

    // ---- reading folders

    private static void scanFolder(File folder, Source source, List<Pack> out) {
        File[] files = folder.listFiles();
        if (files == null) {
            return;
        }
        Arrays.sort(files);
        for (File f : files) {
            Pack p = openPack(f, source);
            if (p != null) {
                out.add(p);
            }
        }
    }

    /** @return the pack in a folder, {@code .zip} or {@code .jar}, or null when it holds none */
    @Nullable
    static Pack openPack(File f, Source source) {
        return openPack(f, source, true);
    }

    /** @param unpack whether a world's zip is unpacked beside its {@code datapacks}; not while there is no world yet */
    @Nullable
    static Pack openPack(File f, Source source, boolean unpack) {
        String lower = f.getName().toLowerCase(Locale.ROOT);
        if (!f.isDirectory() && !lower.endsWith(".zip") && !lower.endsWith(".jar")) {
            return null;
        }
        try {
            String base = findBase(f);
            if (base == null) {
                if (source != Source.STRUCTURES) {
                    BackportCore.LOGGER.warn("Data pack {} has no pack.mcmeta or data folder; it is left out.", f);
                }
                return null;
            }
            String id = source.prefix + "/" + f.getName();
            if (unpack && source == Source.WORLD && f.isFile()) {
                f = UnpackedPacks.folder(f);
            }
            PackMeta meta = PackMeta.NONE;
            String problem = null;
            boolean hasMeta = false;
            try (InputStream in = open(f, base + "pack.mcmeta")) {
                if (in != null) {
                    hasMeta = true;
                    try (Reader r = new InputStreamReader(in, StandardCharsets.UTF_8)) {
                        meta = PackMeta.CODEC.decode(new JsonParser().parse(r), "");
                    } catch (DecodeException e) {
                        problem = e.getMessage();
                    } catch (RuntimeException e) {
                        problem = "not JSON: " + e.getMessage();
                    }
                }
            }
            if (problem != null) {
                BackportCore.LOGGER.warn("Data pack {}: pack.mcmeta: {}", id, problem);
            }
            return new Pack(id, source, f, base, meta, problem, hasMeta);
        } catch (IOException | RuntimeException e) {
            BackportCore.LOGGER.error("Could not read data pack {}.", f, e);
            return null;
        }
    }

    /**
     * @return where the pack starts: {@code ""} when {@code pack.mcmeta} or {@code data/} is at the root, the one top
     *         folder holding them, or null when there is neither
     */
    @Nullable
    private static String findBase(File f) throws IOException {
        if (f.isDirectory()) {
            if (new File(f, "pack.mcmeta").isFile() || new File(f, "data").isDirectory()) {
                return "";
            }
            File[] inner = f.listFiles(c -> c.isDirectory() && (new File(c, "pack.mcmeta").isFile() || new File(c, "data").isDirectory()));
            return inner != null && inner.length == 1 ? inner[0].getName() + "/" : null;
        }
        String found = null;
        try (ZipFile zip = new ZipFile(f)) {
            Enumeration<? extends ZipEntry> entries = zip.entries();
            while (entries.hasMoreElements()) {
                String n = entries.nextElement().getName().replace('\\', '/');
                if (n.equals("pack.mcmeta") || n.startsWith("data/")) {
                    return "";
                }
                int slash = n.indexOf('/');
                if (slash > 0) {
                    String rest = n.substring(slash + 1);
                    if (rest.equals("pack.mcmeta") || rest.startsWith("data/")) {
                        found = n.substring(0, slash + 1);
                    }
                }
            }
        }
        return found;
    }

    @Nullable
    static InputStream open(File f, String path) throws IOException {
        if (PackFolders.isDirectory(f)) {
            File file = new File(f, path);
            return PackFolders.isFile(file) ? PackFolders.open(file) : null;
        }
        ZipFile kept = PackFolders.zip(f);
        if (kept != null) {
            ZipEntry e = kept.getEntry(path);
            if (e == null) {
                return null;
            }
            try (InputStream in = kept.getInputStream(e)) {
                return new ByteArrayInputStream(readAll(in));
            }
        }
        ZipFile zip = new ZipFile(f);
        ZipEntry e = zip.getEntry(path);
        if (e == null) {
            zip.close();
            return null;
        }
        byte[] bytes;
        try (InputStream in = zip.getInputStream(e)) {
            bytes = readAll(in);
        } finally {
            zip.close();
        }
        return new ByteArrayInputStream(bytes);
    }

    private static byte[] readAll(InputStream in) throws IOException {
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        byte[] buf = new byte[8192];
        int n;
        while ((n = in.read(buf)) > 0) {
            out.write(buf, 0, n);
        }
        return out.toByteArray();
    }

    /** Lists a pack's files from its root; a mod jar's only under {@code data/}. */
    private static void listFiles(File f, String base, boolean dataOnly, List<String> out) throws IOException {
        if (f.isDirectory()) {
            File start = base.isEmpty() ? f : new File(f, base);
            if (dataOnly) {
                walk(new File(start, "data"), "data/", out);
            } else {
                walk(start, "", out);
            }
            return;
        }
        if (!f.isFile()) {
            return;
        }
        try (ZipFile zip = new ZipFile(f)) {
            Enumeration<? extends ZipEntry> entries = zip.entries();
            while (entries.hasMoreElements()) {
                ZipEntry e = entries.nextElement();
                String n = e.getName().replace('\\', '/');
                if (e.isDirectory() || !n.startsWith(base)) {
                    continue;
                }
                String rel = n.substring(base.length());
                if (!dataOnly || rel.startsWith("data/")) {
                    out.add(rel);
                }
            }
        }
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

    /**
     * A pack without a readable {@code pack.mcmeta}: 1.21's singular folders ({@code recipe/}, {@code loot_table/},
     * {@code tags/item/}) mean 1.21 on, the plural ones alone mean 1.20.5's format; neither, or both, Core's newest.
     */
    static PackFormat guessFormat(List<String> files) {
        boolean singular = false;
        boolean plural = false;
        for (String f : files) {
            int slash = f.startsWith("data/") ? f.indexOf('/', 5) : -1;
            if (slash < 0) {
                continue;
            }
            String rest = f.substring(slash + 1);
            for (String s : new String[] {"recipe/", "loot_table/", "advancement/", "function/", "predicate/", "item_modifier/", "tags/item/", "tags/block/"}) {
                if (rest.startsWith(s)) {
                    singular = true;
                }
            }
            for (String s : new String[] {"recipes/", "loot_tables/", "advancements/", "functions/", "predicates/", "item_modifiers/", "tags/items/", "tags/blocks/"}) {
                if (rest.startsWith(s)) {
                    plural = true;
                }
            }
        }
        return plural && !singular ? PackFormat.of(41) : singular && !plural ? PackFormat.of(48) : PackFormats.newest();
    }

    // ---- state

    static final class State {
        final Set<String> enabled = new LinkedHashSet<String>();
        final Set<String> disabled = new LinkedHashSet<String>();

        boolean names(String id) {
            return this.enabled.contains(id) || this.disabled.contains(id);
        }

        /** @return true if some id is a drop-in pack's */
        boolean namesGlobal() {
            for (Set<String> ids : Arrays.asList(this.enabled, this.disabled)) {
                for (String id : ids) {
                    if (global(id)) {
                        return true;
                    }
                }
            }
            return false;
        }
    }

    /** @return true for a drop-in pack's id */
    static boolean global(String id) {
        return id.startsWith(Source.GLOBAL.prefix + "/") || id.startsWith(Source.STRUCTURES.prefix + "/");
    }

    static State readState(File file) {
        State s = new State();
        if (!file.isFile()) {
            return s;
        }
        try (Reader r = new InputStreamReader(new FileInputStream(file), StandardCharsets.UTF_8)) {
            JsonObject o = new JsonParser().parse(r).getAsJsonObject();
            for (String key : new String[] {"Enabled", "Disabled"}) {
                JsonElement e = o.get(key);
                if (e != null && e.isJsonArray()) {
                    for (JsonElement x : e.getAsJsonArray()) {
                        (key.equals("Enabled") ? s.enabled : s.disabled).add(x.getAsString());
                    }
                }
            }
        } catch (IOException | RuntimeException e) {
            BackportCore.LOGGER.error("Could not read {}; every pack is on.", file, e);
        }
        return s;
    }

    /** Packs named in Disabled are off; every other pack is on (a new pack starts on, as in today's game). */
    private static void applyState(List<Pack> packs, State state) {
        for (Pack p : packs) {
            p.enabled = !state.disabled.contains(p.id);
        }
    }

    /** A world's own choice of drop-in packs over the game's: what it names is on or off as it says, in its order. */
    private static void applyWorldChoice(List<Pack> packs, State state) {
        for (Pack p : packs) {
            if (state.disabled.contains(p.id)) {
                p.enabled = false;
            } else if (state.enabled.contains(p.id)) {
                p.enabled = true;
            }
        }
        order(packs, state);
    }

    /**
     * Puts the packs the state's {@code Enabled} list names in its order, in the places those packs have; the others
     * stay where the folder's name order has them.
     */
    private static void order(List<Pack> packs, State state) {
        if (state.enabled.isEmpty()) {
            return;
        }
        List<String> order = new ArrayList<String>(state.enabled);
        List<Pack> named = new ArrayList<Pack>();
        for (Pack p : packs) {
            if (state.enabled.contains(p.id)) {
                named.add(p);
            }
        }
        named.sort((a, b) -> Integer.compare(order.indexOf(a.id), order.indexOf(b.id)));
        int next = 0;
        for (int i = 0; i < packs.size(); i++) {
            if (state.enabled.contains(packs.get(i).id)) {
                packs.set(i, named.get(next++));
            }
        }
    }

    private static void writeState(File file, List<Pack> packs) {
        Set<String> sorted = new TreeSet<String>();
        for (Pack p : packs) {
            sorted.add(p.id);
        }
        State state = new State();
        // Keep packs switched off that are missing now, so putting one back keeps it off; and a world's own choice of
        // drop-in packs.
        State old = readState(file);
        for (String id : old.enabled) {
            if (!sorted.contains(id) && global(id) && !file.equals(globalState())) {
                state.enabled.add(id);
            }
        }
        for (Pack p : packs) {
            (p.enabled ? state.enabled : state.disabled).add(p.id);
        }
        for (String id : old.disabled) {
            if (!sorted.contains(id)) {
                state.disabled.add(id);
            }
        }
        writeState(file, state);
    }

    /** @return false if it could not be saved (logged) */
    static boolean writeState(File file, State state) {
        JsonObject o = new JsonObject();
        JsonArray on = new JsonArray();
        JsonArray off = new JsonArray();
        for (String id : state.enabled) {
            on.add(id);
        }
        for (String id : state.disabled) {
            off.add(id);
        }
        o.add("Enabled", on);
        o.add("Disabled", off);
        File dir = file.getParentFile();
        if (dir != null && !dir.isDirectory() && !dir.mkdirs()) {
            BackportCore.LOGGER.error("Could not make {}.", dir);
            return false;
        }
        try (Writer w = new OutputStreamWriter(new FileOutputStream(file), StandardCharsets.UTF_8)) {
            GSON.toJson(o, w);
            return true;
        } catch (IOException e) {
            BackportCore.LOGGER.error("Could not save {}.", file, e);
            return false;
        }
    }
}
