package com.exiledradio.backportcore.datapack;

import com.exiledradio.backportcore.BackportCore;

import net.minecraft.util.text.ITextComponent;

import javax.annotation.Nullable;
import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.nio.file.Files;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Enumeration;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.zip.ZipEntry;
import java.util.zip.ZipFile;

/**
 * The data packs chosen for a world that does not exist yet: today's {@code PackSelectionModel} and the part of
 * {@code CreateWorldScreen} behind its Data Packs button. Holds a temporary folder for this world's own packs (made
 * when first needed, deleted by {@link #close}), and which packs are on and in what order: the drop-in packs
 * ({@code config/backportcore/datapacks/}), on unless the game has them off, then the temporary folder's.
 *
 * <p>{@link #apply} puts it all in the new world's folder before the world first loads: every pack of the temporary
 * folder into {@code datapacks/} (zips unpacked, since a world's packs are read as folders), and the choice into
 * {@code backportcore/datapacks.json}, so it reaches the world's first chunk.
 *
 * <p>No client classes: the self-test drives it on a server.
 *
 * @since 1.9.0
 */
public final class NewWorldPacks {

    /** How today's {@code PackCompatibility} would mark a pack, for the formats Core reads (1.13's on). */
    public enum Compatibility {
        COMPATIBLE("compatible"),
        TOO_OLD("old"),
        TOO_NEW("new"),
        UNKNOWN("unknown");

        /** The end of today's {@code pack.incompatible.<key>}. */
        public final String key;

        Compatibility(String key) {
            this.key = key;
        }
    }

    private static final PackFormat OLDEST = PackFormat.of(4);
    private static final ExecutorService READER = Executors.newSingleThreadExecutor(r -> {
        Thread t = new Thread(r, "Backport Core data pack reader");
        t.setDaemon(true);
        return t;
    });

    /** Lowest first. */
    private final List<PackRepository.Pack> selected = new ArrayList<PackRepository.Pack>();
    private final List<PackRepository.Pack> available = new ArrayList<PackRepository.Pack>();
    private final Map<String, Future<List<String>>> startupOnly = new HashMap<String, Future<List<String>>>();
    private final Map<String, Future<Biomes>> biomes = new HashMap<String, Future<Biomes>>();
    private final Set<String> globalDefault = new LinkedHashSet<String>();
    private List<String> notPacks = Collections.emptyList();
    /** A world made from another keeps that world's own choice, changed or not. */
    private boolean saveGlobal;
    @Nullable
    private File temp;

    /** A new world: the drop-in packs the game has on. */
    public NewWorldPacks() {
        PackRepository.reload();
        for (PackRepository.Pack p : PackRepository.globalPacks()) {
            (p.enabled() ? this.selected : this.available).add(p);
        }
        this.globalDefault.addAll(ids(this.selected, true));
    }

    /**
     * Re-create World: the old world's own packs, copied to the temporary folder, and its choice.
     *
     * @throws IOException if its packs could not be copied
     */
    public static NewWorldPacks fromWorld(File world) throws IOException {
        NewWorldPacks out = new NewWorldPacks();
        PackRepository.State state = PackRepository.readState(PackRepository.worldState(world));
        File[] old = new File(world, "datapacks").listFiles();
        if (old != null && old.length > 0) {
            try {
                for (File f : old) {
                    copy(f, new File(out.folder(), f.getName()));
                }
            } catch (IOException e) {
                out.close();
                throw e;
            }
            out.rescan();
        }
        for (PackRepository.Pack p : out.all()) {
            boolean own = p.source == PackRepository.Source.WORLD;
            // A world's pack is on unless it says otherwise; a drop-in pack as the game has it unless it says otherwise.
            boolean on = state.enabled.contains(p.id) || !state.disabled.contains(p.id) && (own || p.enabled());
            out.selected.remove(p);
            out.available.remove(p);
            (on ? out.selected : out.available).add(p);
        }
        final List<String> order = new ArrayList<String>(state.enabled);
        out.selected.sort((a, b) -> {
            int x = order.indexOf(a.id);
            int y = order.indexOf(b.id);
            return Integer.compare(x < 0 ? Integer.MAX_VALUE : x, y < 0 ? Integer.MAX_VALUE : y);
        });
        out.group();
        out.saveGlobal = state.namesGlobal();
        return out;
    }

    // ---- the folder

    /** @return the temporary folder the new world's own packs go in, made now if there is none */
    public synchronized File folder() throws IOException {
        if (this.temp == null || !this.temp.isDirectory()) {
            this.temp = Files.createTempDirectory("mcworld-").toFile();
        }
        return this.temp;
    }

    /** @return the temporary folder, or null when none was made */
    @Nullable
    public synchronized File madeFolder() {
        return this.temp;
    }

    /**
     * Files dropped on the screen: copies the packs among them to the new world's folder.
     *
     * @return those that are no pack, which stay where they are
     * @throws IOException if one could not be copied, or a pack of its name is there already
     */
    public List<File> add(List<File> files) throws IOException {
        List<File> wrong = new ArrayList<File>();
        for (File f : files) {
            if (PackRepository.openPack(f, PackRepository.Source.WORLD, false) == null) {
                wrong.add(f);
                continue;
            }
            File to = new File(folder(), f.getName());
            if (to.exists()) {
                throw new IOException(f.getName() + " is there already");
            }
            try {
                copy(f, to);
            } catch (IOException e) {
                delete(to);
                throw e;
            }
        }
        return wrong;
    }

    /** Deletes the temporary folder: the world was made, or Create World was left. */
    public synchronized void close() {
        if (this.temp != null) {
            delete(this.temp);
            this.temp = null;
        }
    }

    /**
     * Looks through the folders again, as today's screen does when its folder changes: new packs are available, and
     * what is gone goes from both lists. What was chosen keeps its place.
     */
    public void rescan() {
        PackRepository.reload();
        List<PackRepository.Pack> now = new ArrayList<PackRepository.Pack>(PackRepository.globalPacks());
        File own = madeFolder();
        File[] files = own == null ? null : own.listFiles();
        List<String> broken = new ArrayList<String>();
        if (files != null) {
            java.util.Arrays.sort(files);
            for (File f : files) {
                PackRepository.Pack p = PackRepository.openPack(f, PackRepository.Source.WORLD, false);
                if (p != null) {
                    now.add(p);
                } else if (!f.isHidden()) {
                    broken.add(f.getName());
                }
            }
        }
        this.notPacks = broken;
        Map<String, PackRepository.Pack> byId = new java.util.LinkedHashMap<String, PackRepository.Pack>();
        for (PackRepository.Pack p : now) {
            byId.put(p.id, p);
        }
        refresh(this.selected, byId);
        refresh(this.available, byId);
        this.available.addAll(byId.values());
        synchronized (this.startupOnly) {
            this.startupOnly.clear();
        }
        synchronized (this.biomes) {
            this.biomes.clear();
        }
    }

    private static void refresh(List<PackRepository.Pack> list, Map<String, PackRepository.Pack> now) {
        List<PackRepository.Pack> out = new ArrayList<PackRepository.Pack>();
        for (PackRepository.Pack p : list) {
            PackRepository.Pack fresh = now.remove(p.id);
            if (fresh != null) {
                out.add(fresh);
            }
        }
        list.clear();
        list.addAll(out);
    }

    /** @return what is in the temporary folder that is no data pack, by file name */
    public List<String> notPacks() {
        return this.notPacks;
    }

    /** Copies a pack (a folder, {@code .zip} or {@code .jar}) into the temporary folder. */
    public void add(File pack) throws IOException {
        copy(pack, new File(folder(), pack.getName()));
    }

    // ---- choosing

    /** @return the packs that are on, lowest first */
    public List<PackRepository.Pack> selected() {
        return Collections.unmodifiableList(this.selected);
    }

    /** @return the packs that are off */
    public List<PackRepository.Pack> available() {
        return Collections.unmodifiableList(this.available);
    }

    private List<PackRepository.Pack> all() {
        List<PackRepository.Pack> out = new ArrayList<PackRepository.Pack>(this.selected);
        out.addAll(this.available);
        return out;
    }

    /** @return the pack of that id, or null */
    @Nullable
    public PackRepository.Pack find(String id) {
        for (PackRepository.Pack p : all()) {
            if (p.id.equals(id)) {
                return p;
            }
        }
        return null;
    }

    /** Turns a pack on: it goes on top, as today (a drop-in pack on top of the drop-in packs, under the world's). */
    public void select(PackRepository.Pack p) {
        if (this.available.remove(p)) {
            this.selected.add(p);
            group();
        }
    }

    /** Turns a pack off. */
    public void unselect(PackRepository.Pack p) {
        if (this.selected.remove(p)) {
            this.available.add(p);
        }
    }

    /** @return true if the pack can go {@code by} places up (1) or down (-1): a world's packs stay above drop-in packs */
    public boolean canMove(PackRepository.Pack p, int by) {
        int i = this.selected.indexOf(p);
        int to = i + by;
        return i >= 0 && to >= 0 && to < this.selected.size() && world(this.selected.get(to)) == world(p);
    }

    public void move(PackRepository.Pack p, int by) {
        if (canMove(p, by)) {
            Collections.swap(this.selected, this.selected.indexOf(p), this.selected.indexOf(p) + by);
        }
    }

    private static boolean world(PackRepository.Pack p) {
        return p.source == PackRepository.Source.WORLD;
    }

    /** The drop-in packs under the world's own, each group in its order. */
    private void group() {
        this.selected.sort((a, b) -> Boolean.compare(world(a), world(b)));
    }

    // ---- what the screen says of a pack

    public static Compatibility compatibility(PackRepository.Pack p) {
        if (p.metaProblem != null) {
            return Compatibility.UNKNOWN;
        }
        PackFormat low = p.meta.baseFormat();
        if (low == null) {
            return Compatibility.COMPATIBLE; // no pack.mcmeta: Core works the format out
        }
        PackFormat high = low;
        for (PackFormat f : new PackFormat[] {p.meta.packFormat, p.meta.supported == null ? null : p.meta.supported.max, p.meta.maxFormat}) {
            if (f != null && f.isAfter(high)) {
                high = f;
            }
        }
        return OLDEST.isAfter(high) ? Compatibility.TOO_OLD : low.isAfter(PackFormats.newest()) ? Compatibility.TOO_NEW : Compatibility.COMPATIBLE;
    }

    /** @return the pack's file name, its name on today's screen */
    public static String name(PackRepository.Pack p) {
        return p.file.getName();
    }

    public static ITextComponent description(PackRepository.Pack p) {
        return p.meta.descriptionComponent();
    }

    /**
     * What the choice cannot do for a pack, or null while its files are being read: {@link StartupOnly} content of a
     * world's pack that is on (it needs the drop-in folder and a restart).
     */
    @Nullable
    public List<String> notFollowing(final PackRepository.Pack p) {
        Future<List<String>> f;
        synchronized (this.startupOnly) {
            f = this.startupOnly.get(p.id);
            if (f == null) {
                f = READER.submit(() -> StartupOnly.of(p));
                this.startupOnly.put(p.id, f);
            }
        }
        if (!f.isDone()) {
            return null;
        }
        try {
            return f.get();
        } catch (Exception e) {
            BackportCore.LOGGER.error("Data pack {} could not be looked through.", p.id, e);
            return Collections.emptyList();
        }
    }

    /** The biomes a pack has files of. */
    public static final class Biomes {
        /** Those today's game does not have, sorted. */
        public final List<String> added;
        /** Today's own that the pack changes, sorted. */
        public final List<String> changed;

        private Biomes(Set<String> added, Set<String> changed) {
            this.added = Collections.unmodifiableList(new ArrayList<String>(added));
            this.changed = Collections.unmodifiableList(new ArrayList<String>(changed));
        }

        public boolean isEmpty() {
            return this.added.isEmpty() && this.changed.isEmpty();
        }

        /** Lists the pack's files (a big pack takes a while: not on the client thread). */
        public static Biomes of(PackRepository.Pack pack) {
            Set<String> today = new HashSet<String>(new com.exiledradio.backportcore.worldgen.pack.gen.Layers(
                    Collections.<com.exiledradio.backportcore.worldgen.pack.gen.Layer>emptyList()).ids("biome"));
            List<String> dirs = new ArrayList<String>();
            dirs.add("data/");
            for (PackMeta.Overlay o : pack.overlays()) {
                dirs.add(o.directory + "/data/");
            }
            Set<String> added = new java.util.TreeSet<String>();
            Set<String> changed = new java.util.TreeSet<String>();
            for (String file : pack.files()) {
                for (String dir : dirs) {
                    if (!file.startsWith(dir) || !file.endsWith(".json")) {
                        continue;
                    }
                    String path = file.substring(dir.length(), file.length() - 5);
                    int slash = path.indexOf('/');
                    if (slash > 0 && path.startsWith("worldgen/biome/", slash + 1)) {
                        String id = path.substring(0, slash) + ":" + path.substring(slash + 16);
                        (today.contains(id) ? changed : added).add(id);
                    }
                }
            }
            return new Biomes(added, changed);
        }
    }

    /** @return the biomes a pack has, or null while its files are being read */
    @Nullable
    public Biomes biomes(final PackRepository.Pack p) {
        Future<Biomes> f;
        synchronized (this.biomes) {
            f = this.biomes.get(p.id);
            if (f == null) {
                f = READER.submit(() -> Biomes.of(p));
                this.biomes.put(p.id, f);
            }
        }
        if (!f.isDone()) {
            return null;
        }
        try {
            return f.get();
        } catch (Exception e) {
            BackportCore.LOGGER.error("The biomes of data pack {} could not be listed.", p.id, e);
            return new Biomes(Collections.<String>emptySet(), Collections.<String>emptySet());
        }
    }

    /** @return true where {@link #notFollowing} says something the player should know: see there */
    public boolean concerns(PackRepository.Pack p) {
        return world(p) && this.selected.contains(p);
    }

    // ---- the new world

    private static List<String> ids(List<PackRepository.Pack> packs, boolean global) {
        List<String> out = new ArrayList<String>();
        for (PackRepository.Pack p : packs) {
            if (world(p) != global) {
                out.add(p.id);
            }
        }
        return out;
    }

    /** @return true if the choice of drop-in packs is not what the game has: the world then keeps its own */
    public boolean changesGlobal() {
        return this.saveGlobal || !new ArrayList<String>(this.globalDefault).equals(ids(this.selected, true));
    }

    /**
     * Puts the packs and the choice into the new world's folder, before it first loads.
     *
     * @param world {@code saves/<folder>}; made if it is not there
     * @throws IOException if a pack could not be copied or the choice not saved: nothing half-done stays
     */
    public void apply(File world) throws IOException {
        File own = madeFolder();
        File[] files = own == null ? null : own.listFiles();
        boolean packs = files != null && files.length > 0;
        if (!packs && !changesGlobal()) {
            return;
        }
        File datapacks = new File(world, "datapacks");
        boolean madeWorld = !world.exists();
        List<File> made = new ArrayList<File>();
        try {
            // Every pack goes along, on or off, as today: an id to the folder it got.
            Map<String, String> ids = new HashMap<String, String>();
            if (packs) {
                if (!datapacks.isDirectory() && !datapacks.mkdirs()) {
                    throw new IOException("could not make " + datapacks);
                }
                Set<String> taken = new HashSet<String>();
                for (File f : files) {
                    if (f.isDirectory()) {
                        taken.add(f.getName().toLowerCase(Locale.ROOT));
                    }
                }
                for (File f : files) {
                    String lower = f.getName().toLowerCase(Locale.ROOT);
                    boolean archive = f.isFile() && (lower.endsWith(".zip") || lower.endsWith(".jar"));
                    String name = f.getName();
                    if (archive) {
                        String bare = name.substring(0, name.length() - 4);
                        name = bare;
                        for (int n = 2; !taken.add(name.toLowerCase(Locale.ROOT)); n++) {
                            name = bare + "_" + n;
                        }
                    }
                    File to = new File(datapacks, name);
                    if (to.exists()) {
                        throw new IOException(to + " is there already");
                    }
                    made.add(to);
                    if (archive) {
                        unpack(f, to);
                    } else {
                        copy(f, to);
                    }
                    ids.put(PackRepository.Source.WORLD.prefix + "/" + f.getName(), PackRepository.Source.WORLD.prefix + "/" + name);
                }
            }
            PackRepository.State state = new PackRepository.State();
            boolean global = changesGlobal();
            for (PackRepository.Pack p : this.selected) {
                if (world(p) || global) {
                    state.enabled.add(world(p) ? ids.getOrDefault(p.id, p.id) : p.id);
                }
            }
            for (PackRepository.Pack p : this.available) {
                if (world(p) || global) {
                    state.disabled.add(world(p) ? ids.getOrDefault(p.id, p.id) : p.id);
                }
            }
            if (!PackRepository.writeState(PackRepository.worldState(world), state)) {
                throw new IOException("could not save " + PackRepository.worldState(world));
            }
            BackportCore.LOGGER.info("New world {}: data packs on {}, off {}.", world.getName(), state.enabled, state.disabled);
        } catch (IOException | RuntimeException e) {
            for (File f : made) {
                delete(f);
            }
            if (madeWorld) {
                delete(world);
            }
            throw e instanceof IOException ? (IOException) e : new IOException(e);
        }
    }

    // ---- files

    static void copy(File from, File to) throws IOException {
        if (from.isDirectory()) {
            if (!to.isDirectory() && !to.mkdirs()) {
                throw new IOException("could not make " + to);
            }
            File[] children = from.listFiles();
            if (children == null) {
                throw new IOException("could not list " + from);
            }
            for (File c : children) {
                copy(c, new File(to, c.getName()));
            }
        } else {
            Files.copy(from.toPath(), to.toPath(), java.nio.file.StandardCopyOption.REPLACE_EXISTING);
        }
    }

    static void unpack(File archive, File to) throws IOException {
        if (!to.isDirectory() && !to.mkdirs()) {
            throw new IOException("could not make " + to);
        }
        // By the names alone: a canonical path follows links, and newer Javas do so only for what exists already. A game
        // folder that is a link (or a Windows junction) then seemed to lie outside itself.
        java.nio.file.Path root = to.toPath().toAbsolutePath().normalize();
        byte[] buf = new byte[8192];
        try (ZipFile zip = new ZipFile(archive)) {
            Enumeration<? extends ZipEntry> entries = zip.entries();
            while (entries.hasMoreElements()) {
                ZipEntry e = entries.nextElement();
                File f = new File(to, e.getName().replace('\\', '/'));
                if (!f.toPath().toAbsolutePath().normalize().startsWith(root)) {
                    throw new IOException(archive.getName() + " holds a file outside itself: " + e.getName());
                }
                if (e.isDirectory() || e.getName().endsWith("\\")) {
                    f.mkdirs();
                    continue;
                }
                File dir = f.getParentFile();
                if (!dir.isDirectory() && !dir.mkdirs()) {
                    throw new IOException("could not make " + dir);
                }
                try (InputStream in = zip.getInputStream(e); OutputStream out = new FileOutputStream(f)) {
                    int n;
                    while ((n = in.read(buf)) > 0) {
                        out.write(buf, 0, n);
                    }
                }
            }
        }
    }

    /** Deletes a folder this class made. A link (or Windows junction) inside it goes, not what it points to. */
    static void delete(File f) {
        boolean folder;
        try {
            java.nio.file.attribute.BasicFileAttributes a = Files.readAttributes(f.toPath(), java.nio.file.attribute.BasicFileAttributes.class,
                    java.nio.file.LinkOption.NOFOLLOW_LINKS);
            folder = a.isDirectory() && !a.isOther() && !a.isSymbolicLink();
        } catch (IOException e) {
            folder = false;
        }
        if (folder) {
            File[] children = f.listFiles();
            if (children != null) {
                for (File c : children) {
                    delete(c);
                }
            }
        }
        if (!f.delete() && f.exists()) {
            BackportCore.LOGGER.warn("Could not delete {}.", f);
        }
    }
}
