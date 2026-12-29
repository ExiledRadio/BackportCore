package com.exiledradio.backportcore.client.modernpacks;

import java.io.Closeable;
import java.io.File;
import java.io.FileInputStream;
import java.io.FileNotFoundException;
import java.io.IOException;
import java.io.InputStream;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Enumeration;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.zip.ZipEntry;
import java.util.zip.ZipFile;

import net.minecraftforge.fml.relauncher.Side;
import net.minecraftforge.fml.relauncher.SideOnly;

/**
 * The files of a resource pack, by their path in the pack: a zip or a folder.
 */
@SideOnly(Side.CLIENT)
interface PackFiles extends Closeable {

    /** @return the files of the pack {@code file}, which is a zip or a folder */
    static PackFiles of(File file) throws IOException {
        return file.isDirectory() ? new Folder(file) : new Zip(file);
    }

    boolean has(String path);

    InputStream open(String path) throws IOException;

    /** @return the namespaces under {@code <prefix>assets/} */
    Set<String> domains(String prefix);

    /** @return every file's path in the pack */
    List<String> names();

    /** A zip. Its names are read once, since looking one up in the zip itself is slow. */
    final class Zip implements PackFiles {
        private final ZipFile zip;
        private final Set<String> names = new HashSet<>();

        Zip(File file) throws IOException {
            zip = new ZipFile(file);
            Enumeration<? extends ZipEntry> e = zip.entries();
            while (e.hasMoreElements()) {
                ZipEntry z = e.nextElement();
                if (!z.isDirectory()) {
                    names.add(z.getName());
                }
            }
        }

        @Override
        public boolean has(String path) {
            return names.contains(path);
        }

        @Override
        public List<String> names() {
            return new ArrayList<>(names);
        }

        @Override
        public InputStream open(String path) throws IOException {
            ZipEntry e = zip.getEntry(path);
            if (e == null) {
                throw new FileNotFoundException(path);
            }
            return zip.getInputStream(e);
        }

        @Override
        public Set<String> domains(String prefix) {
            Set<String> out = new HashSet<>();
            String start = prefix + "assets/";
            for (String n : names) {
                if (n.startsWith(start)) {
                    int slash = n.indexOf('/', start.length());
                    if (slash > start.length()) {
                        out.add(n.substring(start.length(), slash));
                    }
                }
            }
            return out;
        }

        @Override
        public void close() throws IOException {
            zip.close();
        }
    }

    /** A folder. Its files are looked up each time, so that a pack being worked on can change. */
    final class Folder implements PackFiles {
        private final File root;

        Folder(File root) {
            this.root = root;
        }

        @Override
        public boolean has(String path) {
            return new File(root, path).isFile();
        }

        @Override
        public InputStream open(String path) throws IOException {
            return new FileInputStream(new File(root, path));
        }

        @Override
        public Set<String> domains(String prefix) {
            Set<String> out = new HashSet<>();
            File[] dirs = new File(root, prefix + "assets").listFiles(File::isDirectory);
            if (dirs != null) {
                for (File d : dirs) {
                    out.add(d.getName());
                }
            }
            return out;
        }

        @Override
        public List<String> names() {
            List<String> out = new ArrayList<>();
            ArrayDeque<File> todo = new ArrayDeque<>();
            todo.add(root);
            String base = root.getAbsolutePath();
            while (!todo.isEmpty()) {
                File[] in = todo.poll().listFiles();
                if (in == null) {
                    continue;
                }
                for (File f : in) {
                    if (f.isDirectory()) {
                        todo.add(f);
                    } else {
                        out.add(f.getAbsolutePath().substring(base.length() + 1).replace(File.separatorChar, '/'));
                    }
                }
            }
            return out;
        }

        @Override
        public void close() {
        }
    }
}
