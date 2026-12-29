package com.exiledradio.backportcore.datapack;

import com.exiledradio.backportcore.BackportCore;
import com.exiledradio.backportcore.structure.DataPacks;

import javax.annotation.Nullable;
import java.io.ByteArrayInputStream;
import java.io.File;
import java.io.FileInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.nio.file.Files;
import java.nio.file.attribute.BasicFileAttributes;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.zip.ZipFile;

/**
 * The folders data packs are in, read once while a world opens or {@code /reload} runs. Dozens of readers each list the
 * packs and look for each file in each of them; on the disk that is hundreds of thousands of questions with a couple of
 * dozen packs. While {@link #begin} is on for a thread, its questions about those folders are answered from one listing,
 * and JSON and function files come from memory; both are read by several threads at the start. Outside of it, and for any
 * other folder, every call goes to the disk as ever.
 *
 * @since 1.9.0
 */
public final class PackFolders {

    private static final Child[] NONE = new Child[0];
    /** Files read ahead. Templates are not: few are asked for. */
    private static final String[] TEXT = {".json", ".mcfunction", ".mcmeta"};

    private static final long MAX_TEXT = 4L << 20;

    private static final ThreadLocal<Listing> LISTING = new ThreadLocal<Listing>();

    private PackFolders() {
    }

    /** A file or folder in a folder. */
    public static final class Child {
        public final File file;
        public final boolean directory;
        /** Bytes and date; 0 when not listed ahead. */
        public final long size;
        public final long modified;

        Child(File file, boolean directory, long size, long modified) {
            this.file = file;
            this.directory = directory;
            this.size = size;
            this.modified = modified;
        }

        public String name() {
            return this.file.getName();
        }
    }

    private static final class Listing {
        int depth = 1;
        final List<File> roots = new ArrayList<File>();
        final Map<File, Child[]> folders = new ConcurrentHashMap<File, Child[]>();
        final Map<File, Child> files = new ConcurrentHashMap<File, Child>();
        final Map<File, byte[]> text = new ConcurrentHashMap<File, byte[]>();
        final Map<File, ZipFile> zips = new HashMap<File, ZipFile>();

        /** @return true for a file or folder under a folder this holds all of */
        boolean knows(File f) {
            for (File p = f; p != null; p = p.getParentFile()) {
                if (p.getName().equals("..") || p.getName().equals(".")) {
                    // Written another way than it was listed: the disk knows.
                    return false;
                }
                if (this.roots.contains(p)) {
                    return true;
                }
            }
            return false;
        }
    }

    /** What {@link #once} runs. */
    public interface Work<E extends Exception> {
        void run() throws E;
    }

    /** Runs a reload with the pack folders read once. */
    public static <E extends Exception> void once(Work<E> work) throws E {
        begin(PackRepository.worldRoot());
        try {
            work.run();
        } finally {
            end();
        }
    }

    /** From here to {@link #end} this thread's questions about the pack folders are answered from one reading. Nests. */
    public static void begin(@Nullable File world) {
        Listing on = LISTING.get();
        if (on != null) {
            on.depth++;
            return;
        }
        if (!PackRepository.active()) {
            return;
        }
        long start = System.nanoTime();
        Listing l = new Listing();
        List<File> roots = new ArrayList<File>();
        roots.add(DataPacks.dropInFolder());
        roots.add(PackRepository.globalFolder());
        if (world != null) {
            roots.add(new File(world, "datapacks"));
        }
        try {
            roots.parallelStream().forEach(r -> walk(l, r));
            l.files.values().parallelStream().filter(c -> c.size <= MAX_TEXT && text(c.file.getName())).forEach(c -> {
                try {
                    l.text.put(c.file, Files.readAllBytes(c.file.toPath()));
                } catch (IOException | RuntimeException e) {
                    // Its reader opens it itself, and reports what is wrong.
                }
            });
        } catch (RuntimeException e) {
            BackportCore.LOGGER.warn("The data pack folders could not be read ahead: {}", e.toString());
            return;
        }
        l.roots.addAll(roots);
        LISTING.set(l);
        BackportCore.LOGGER.debug("Data pack folders: {} files read ahead in {} ms.", l.files.size(), (System.nanoTime() - start) / 1000000L);
    }

    /** Ends {@link #begin}; the files can change again. */
    public static void end() {
        Listing l = LISTING.get();
        if (l != null && --l.depth <= 0) {
            LISTING.remove();
            for (ZipFile zip : l.zips.values()) {
                try {
                    zip.close();
                } catch (IOException ignored) {
                    // only read from
                }
            }
        }
    }

    /** The server stopped, perhaps before it had started: nothing is held any more. */
    static void clear() {
        Listing l = LISTING.get();
        if (l != null) {
            l.depth = 1;
            end();
        }
    }

    private static boolean text(String name) {
        for (String t : TEXT) {
            if (name.endsWith(t)) {
                return true;
            }
        }
        return false;
    }

    private static void walk(Listing l, File dir) {
        File[] files = dir.listFiles();
        if (files == null) {
            // One that cannot be read is still a folder.
            if (dir.isDirectory()) {
                l.folders.put(dir, NONE);
            }
            return;
        }
        Arrays.sort(files);
        Child[] children = new Child[files.length];
        for (int i = 0; i < files.length; i++) {
            File f = files[i];
            try {
                BasicFileAttributes a = Files.readAttributes(f.toPath(), BasicFileAttributes.class);
                children[i] = new Child(f, a.isDirectory(), a.size(), a.lastModifiedTime().toMillis());
            } catch (IOException | RuntimeException e) {
                children[i] = new Child(f, f.isDirectory(), 0, 0);
            }
        }
        l.folders.put(dir, children);
        List<File> inner = new ArrayList<File>();
        for (Child c : children) {
            if (c.directory) {
                inner.add(c.file);
            } else {
                l.files.put(c.file, c);
            }
        }
        inner.parallelStream().forEach(d -> walk(l, d));
    }

    // ---- asking

    /** @return what is in a folder, in {@link File}'s order; empty for none, or a file */
    public static Child[] list(File dir) {
        Listing l = LISTING.get();
        if (l != null) {
            Child[] known = l.folders.get(dir);
            if (known != null) {
                return known;
            }
            if (l.knows(dir)) {
                return NONE;
            }
        }
        File[] files = dir.listFiles();
        if (files == null) {
            return NONE;
        }
        Arrays.sort(files);
        Child[] out = new Child[files.length];
        for (int i = 0; i < files.length; i++) {
            out[i] = new Child(files[i], files[i].isDirectory(), 0, 0);
        }
        return out;
    }

    /** @return the folders in a folder, in {@link File}'s order */
    public static List<File> folders(File dir) {
        List<File> out = new ArrayList<File>();
        for (Child c : list(dir)) {
            if (c.directory) {
                out.add(c.file);
            }
        }
        return out;
    }

    public static boolean isFile(File f) {
        Listing l = LISTING.get();
        if (l == null) {
            return f.isFile();
        }
        if (l.files.containsKey(f)) {
            return true;
        }
        File in = f.getParentFile();
        return (in == null || !l.folders.containsKey(in)) && !l.knows(f) && f.isFile();
    }

    public static boolean isDirectory(File f) {
        Listing l = LISTING.get();
        if (l == null) {
            return f.isDirectory();
        }
        return l.folders.containsKey(f) || !l.knows(f) && f.isDirectory();
    }

    /**
     * @param pack a pack's folder
     * @return every file of the pack folders, while they are read once and this is in one of them, else null; to keep,
     *         for what is read only then
     */
    @Nullable
    public static Map<File, Child> files(File pack) {
        Listing l = LISTING.get();
        return l == null || !l.folders.containsKey(pack) ? null : l.files;
    }

    /** {@link FileInputStream}, from memory when the file was read ahead. */
    public static InputStream open(File f) throws IOException {
        Listing l = LISTING.get();
        byte[] b = l == null ? null : l.text.get(f);
        return b != null ? new ByteArrayInputStream(b) : new FileInputStream(f);
    }

    /** @return a file's size and date when this thread listed it ahead, else null */
    @Nullable
    public static Child listed(File f) {
        Listing l = LISTING.get();
        return l == null ? null : l.files.get(f);
    }

    /** @return the archive kept open until {@link #end}, or null when the caller opens and closes it itself */
    @Nullable
    static ZipFile zip(File f) throws IOException {
        Listing l = LISTING.get();
        if (l == null) {
            return null;
        }
        ZipFile zip = l.zips.get(f);
        if (zip == null) {
            zip = new ZipFile(f);
            l.zips.put(f, zip);
        }
        return zip;
    }

    /** For the self-test. */
    static List<File> known() {
        Listing l = LISTING.get();
        return l == null ? Collections.<File>emptyList() : new ArrayList<File>(l.roots);
    }
}
