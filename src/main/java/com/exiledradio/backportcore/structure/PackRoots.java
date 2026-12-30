package com.exiledradio.backportcore.structure;

import com.exiledradio.backportcore.datapack.PackFolders;
import com.exiledradio.backportcore.datapack.PackFormat;
import com.exiledradio.backportcore.datapack.PackMeta;

import org.apache.commons.io.IOUtils;

import javax.annotation.Nullable;
import java.io.ByteArrayInputStream;
import java.io.File;
import java.io.IOException;
import java.io.InputStream;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Enumeration;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeSet;
import java.util.zip.ZipEntry;
import java.util.zip.ZipFile;

/** Where the files of a data pack are: a folder, an archive, or one laid over another. */
final class PackRoots {

    private PackRoots() {
    }

    /** A pack: a folder or an archive, its {@code data/} folder under {@code base}. */
    abstract static class Root {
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

    static final class FolderRoot extends Root {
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
            if (this.known != null && DataPacks.worldgen(path) && !this.known.containsKey(f)) {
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

        static void walk(File dir, String path, List<String> out) {
            for (PackFolders.Child c : PackFolders.list(dir)) {
                if (c.directory) {
                    walk(c.file, path + c.name() + "/", out);
                } else {
                    out.add(path + c.name());
                }
            }
        }
    }

    static final class ArchiveRoot extends Root {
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
                for (String n : forcedBase != null ? Collections.<String>emptyList() : names) {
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
                            this.files.put(n.substring(base.length()), IOUtils.toByteArray(in));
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

    /** A data pack with overlays: the overlays' files over the base's, the last overlay on top. */
    static final class LayeredRoot extends Root {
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
            Set<String> out = new TreeSet<String>();
            for (Root r : this.layers) {
                out.addAll(r.list(prefix));
            }
            return new ArrayList<String>(out);
        }
    }
}
