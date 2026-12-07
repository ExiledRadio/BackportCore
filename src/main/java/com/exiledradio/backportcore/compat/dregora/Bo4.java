package com.exiledradio.backportcore.compat.dregora;

import java.io.BufferedReader;
import java.io.File;
import java.io.FileInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.jar.JarEntry;
import java.util.jar.JarFile;

import javax.annotation.Nullable;

import com.exiledradio.backportcore.BackportCore;

import net.minecraft.nbt.CompressedStreamTools;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraftforge.fml.common.Loader;
import net.minecraftforge.fml.common.ModContainer;

/**
 * One of RLCraft Dregora's OTG BO4 objects, read from its preset (the DregoraRL jar, else the preset OTG unpacked):
 * its blocks (each a list of choices, one for a Block line, several for a RandomBlock), its branches and the few
 * settings the sites use. Blocks are justified as OTG keeps them: a branch's 16 x 16 cell runs 0-15, file -8 to 7.
 */
final class Bo4 {
    /** Where the preset's objects are. */
    private static final String PRESET = "assets/worldpacker/DregoraRL/";
    private static final Map<String, String> BO3S = new HashMap<>();
    private static final Map<String, String> CONFIGS = new HashMap<>();

    final String path;
    String spawnHeight = "highestBlock";
    int minHeight;
    int maxHeight;
    boolean overrideParentHeight;

    int count;
    short[] bx = new short[1024];
    short[] by = new short[1024];
    short[] bz = new short[1024];
    /** Choices of block i: first[i] to first[i + 1] - 1. */
    int[] first = new int[1025];
    short[] optMat = new short[1024];
    short[] optNbt = new short[1024];
    byte[] optChance = new byte[1024];
    int options;
    final List<String> mats = new ArrayList<>();
    final List<String> nbts = new ArrayList<>();
    final List<BranchLine> branches = new ArrayList<>();
    int minX = Integer.MAX_VALUE;
    int maxX = Integer.MIN_VALUE;
    int minZ = Integer.MAX_VALUE;
    int maxZ = Integer.MIN_VALUE;

    /** A Branch or WeightedBranch line. */
    static final class BranchLine {
        int x;
        int y;
        int z;
        boolean required;
        boolean weighted;
        final List<String> names = new ArrayList<>();
        final List<Integer> rotations = new ArrayList<>();
        final List<Double> chances = new ArrayList<>();
        double total = -1;
    }

    private Bo4(String path) {
        this.path = path;
    }

    // ---- the files

    private static Map<String, String> index;
    @Nullable
    private static JarFile jar;
    @Nullable
    private static File disk;
    private static final Map<String, Bo4> CACHE = Collections.synchronizedMap(new LinkedHashMap<String, Bo4>(64, 0.75F, true) {
        @Override
        protected boolean removeEldestEntry(Map.Entry<String, Bo4> eldest) {
            return size() > 48;
        }
    });
    private static final Map<String, NBTTagCompound> NBT = Collections.synchronizedMap(new HashMap<String, NBTTagCompound>());

    /** Every BO4 object by lowercase name; empty when the preset is not found. */
    static synchronized Map<String, String> index() {
        if (index != null) {
            return index;
        }
        index = new HashMap<>();
        BO3S.clear();
        CONFIGS.clear();
        try {
            ModContainer mod = Loader.instance().getIndexedModList().get("dregorarl");
            File source = mod == null ? null : mod.getSource();
            if (source != null && source.isFile()) {
                jar = new JarFile(source);
                java.util.Enumeration<JarEntry> entries = jar.entries();
                while (entries.hasMoreElements()) {
                    String name = entries.nextElement().getName();
                    if (name.startsWith(PRESET)) {
                        add(name);
                    }
                }
            }
            if (index.isEmpty()) {
                File dir = new File("mods/OpenTerrainGenerator/worlds/DregoraRL");
                if (dir.isDirectory()) {
                    disk = dir;
                    walk(dir, "");
                }
            }
        } catch (IOException e) {
            BackportCore.LOGGER.warn("Dregora: could not read the preset's objects.", e);
        }
        BackportCore.LOGGER.info("Dregora: {} BO4 and {} BO3 objects and {} biome configs of the preset found.", index.size(),
                BO3S.size(), CONFIGS.size());
        return index;
    }

    /** Every BO3 object by lowercase name. */
    static Map<String, String> bo3s() {
        index();
        return BO3S;
    }

    /** A biome config's path by its lowercase file name ("abyssal rift.bc"), or null. */
    @Nullable
    static String config(String fileName) {
        index();
        return CONFIGS.get(fileName.toLowerCase(Locale.ROOT));
    }

    private static void walk(File dir, String prefix) {
        File[] files = dir.listFiles();
        if (files == null) {
            return;
        }
        for (File f : files) {
            if (f.isDirectory()) {
                walk(f, prefix + f.getName() + "/");
            } else {
                add(prefix + f.getName());
            }
        }
    }

    private static void add(String path) {
        String file = path.substring(path.lastIndexOf('/') + 1);
        String lower = file.toLowerCase(Locale.ROOT);
        Map<String, String> map;
        if (lower.endsWith(".bo4")) {
            map = index;
        } else if (lower.endsWith(".bo3")) {
            map = BO3S;
        } else if (lower.endsWith(".bc")) {
            CONFIGS.put(lower, path);
            return;
        } else {
            return;
        }
        String name = lower.substring(0, lower.length() - 4);
        String old = map.get(name);
        // The same name twice: the shallower one, as OTG's search finds it first.
        if (old == null || old.length() > path.length()) {
            map.put(name, path);
        }
    }

    static InputStream open(String path) throws IOException {
        if (jar != null) {
            JarEntry e = jar.getJarEntry(path);
            if (e == null) {
                throw new IOException("not in the preset: " + path);
            }
            return jar.getInputStream(e);
        }
        return new FileInputStream(new File(disk, path));
    }

    /** The object of this name, parsed (kept for a while); null when the preset has none. */
    @Nullable
    static Bo4 get(String name) {
        String path = index().get(name.toLowerCase(Locale.ROOT));
        if (path == null) {
            return null;
        }
        Bo4 b = CACHE.get(path);
        if (b != null) {
            return b;
        }
        try {
            b = parse(path, true);
        } catch (IOException | RuntimeException e) {
            BackportCore.LOGGER.warn("Dregora: could not read {}.", path, e);
            return null;
        }
        CACHE.put(path, b);
        return b;
    }

    private static final Map<String, Bo4> HEADERS = Collections.synchronizedMap(new HashMap<String, Bo4>());

    /** The object's settings, branches and extent without its blocks (kept); null when the preset has none. */
    @Nullable
    static Bo4 header(String name) {
        String path = index().get(name.toLowerCase(Locale.ROOT));
        if (path == null) {
            return null;
        }
        Bo4 b = HEADERS.get(path);
        if (b != null) {
            return b;
        }
        try {
            b = parse(path, false);
        } catch (IOException | RuntimeException e) {
            BackportCore.LOGGER.warn("Dregora: could not read {}.", path, e);
            return null;
        }
        HEADERS.put(path, b);
        return b;
    }

    /** A tile entity's data from the .nbt file a block names, relative to its object; null if missing. */
    @Nullable
    static NBTTagCompound nbt(String objectPath, String relative) {
        String dir = objectPath.substring(0, objectPath.lastIndexOf('/') + 1);
        String path = normalize(dir + relative.replace('\\', '/'));
        if (NBT.containsKey(path)) {
            NBTTagCompound t = NBT.get(path);
            return t == null ? null : t.copy();
        }
        NBTTagCompound tag = null;
        try (InputStream in = open(path)) {
            tag = CompressedStreamTools.readCompressed(in);
        } catch (IOException | RuntimeException e) {
            BackportCore.LOGGER.debug("Dregora: no tile data at {}.", path);
        }
        NBT.put(path, tag);
        return tag == null ? null : tag.copy();
    }

    private static String normalize(String path) {
        List<String> parts = new ArrayList<>();
        for (String p : path.split("/")) {
            if (p.isEmpty() || ".".equals(p)) {
                continue;
            }
            if ("..".equals(p)) {
                if (!parts.isEmpty()) {
                    parts.remove(parts.size() - 1);
                }
            } else {
                parts.add(p);
            }
        }
        return String.join("/", parts);
    }

    // ---- parsing

    private static Bo4 parse(String path, boolean blocks) throws IOException {
        Bo4 b = new Bo4(path);
        Map<String, Integer> matIds = new HashMap<>();
        Map<String, Integer> nbtIds = new HashMap<>();
        try (BufferedReader r = new BufferedReader(new InputStreamReader(open(path), StandardCharsets.UTF_8), 1 << 16)) {
            String line;
            while ((line = r.readLine()) != null) {
                line = line.trim();
                if (line.isEmpty() || line.charAt(0) == '#') {
                    continue;
                }
                if (line.startsWith("Block(") || line.startsWith("RandomBlock(")) {
                    if (blocks) {
                        b.block(args(line), line.charAt(0) == 'R', matIds, nbtIds);
                    } else {
                        b.extent(line);
                    }
                } else if (line.startsWith("Branch(") || line.startsWith("WeightedBranch(")) {
                    b.branch(args(line), line.charAt(0) == 'W');
                } else {
                    int colon = line.indexOf(':');
                    if (colon > 0 && line.indexOf('(') < 0) {
                        b.setting(line.substring(0, colon).trim(), line.substring(colon + 1).trim());
                    }
                }
            }
        }
        b.first[b.count] = b.options;
        return b;
    }

    private static String[] args(String line) {
        int open = line.indexOf('(');
        int close = line.lastIndexOf(')');
        String inner = close > open ? line.substring(open + 1, close) : line.substring(open + 1);
        String[] a = inner.split(",");
        for (int i = 0; i < a.length; i++) {
            a[i] = a[i].trim();
        }
        return a;
    }

    private void setting(String key, String value) {
        switch (key) {
            case "SpawnHeight":
                this.spawnHeight = value;
                break;
            case "MinHeight":
                this.minHeight = parseInt(value, 0);
                break;
            case "MaxHeight":
                this.maxHeight = parseInt(value, 255);
                break;
            case "OverrideParentHeight":
                this.overrideParentHeight = Boolean.parseBoolean(value);
                break;
            default:
                break;
        }
    }

    private static int parseInt(String s, int fallback) {
        try {
            return Integer.parseInt(s.trim());
        } catch (NumberFormatException e) {
            return fallback;
        }
    }

    /** A block line's x and z only, for the extent. */
    private void extent(String line) {
        int open = line.indexOf('(');
        int c1 = line.indexOf(',', open + 1);
        int c2 = c1 < 0 ? -1 : line.indexOf(',', c1 + 1);
        int c3 = c2 < 0 ? -1 : line.indexOf(',', c2 + 1);
        if (c3 < 0) {
            return;
        }
        try {
            int x = Integer.parseInt(line.substring(open + 1, c1).trim()) + 8;
            int z = Integer.parseInt(line.substring(c2 + 1, c3).trim()) + 8;
            this.minX = Math.min(this.minX, x);
            this.maxX = Math.max(this.maxX, x);
            this.minZ = Math.min(this.minZ, z);
            this.maxZ = Math.max(this.maxZ, z);
        } catch (NumberFormatException ignored) {
            // Not a block line after all.
        }
    }

    private void block(String[] a, boolean random, Map<String, Integer> matIds, Map<String, Integer> nbtIds) {
        if (a.length < 4) {
            return;
        }
        int x;
        int y;
        int z;
        try {
            x = Integer.parseInt(a[0]) + 8;
            y = Integer.parseInt(a[1]);
            z = Integer.parseInt(a[2]) + 8;
        } catch (NumberFormatException e) {
            return;
        }
        int start = this.options;
        int i = 3;
        while (i < a.length) {
            String mat = a[i++];
            String nbt = null;
            if (i < a.length && a[i].toLowerCase(Locale.ROOT).endsWith(".nbt")) {
                nbt = a[i++];
            }
            int chance = 100;
            if (random) {
                if (i >= a.length) {
                    break;
                }
                try {
                    chance = (int) Double.parseDouble(a[i++]);
                } catch (NumberFormatException e) {
                    break;
                }
            }
            option(id(this.mats, matIds, mat), nbt == null ? -1 : id(this.nbts, nbtIds, nbt), chance);
            if (!random) {
                break;
            }
        }
        if (this.options == start) {
            return;
        }
        if (this.count == this.bx.length) {
            int n = this.count * 2;
            this.bx = java.util.Arrays.copyOf(this.bx, n);
            this.by = java.util.Arrays.copyOf(this.by, n);
            this.bz = java.util.Arrays.copyOf(this.bz, n);
            this.first = java.util.Arrays.copyOf(this.first, n + 1);
        }
        this.bx[this.count] = (short) x;
        this.by[this.count] = (short) y;
        this.bz[this.count] = (short) z;
        this.first[this.count] = start;
        this.count++;
        this.minX = Math.min(this.minX, x);
        this.maxX = Math.max(this.maxX, x);
        this.minZ = Math.min(this.minZ, z);
        this.maxZ = Math.max(this.maxZ, z);
    }

    private void option(int mat, int nbt, int chance) {
        if (this.options == this.optMat.length) {
            int n = this.options * 2;
            this.optMat = java.util.Arrays.copyOf(this.optMat, n);
            this.optNbt = java.util.Arrays.copyOf(this.optNbt, n);
            this.optChance = java.util.Arrays.copyOf(this.optChance, n);
        }
        this.optMat[this.options] = (short) mat;
        this.optNbt[this.options] = (short) nbt;
        this.optChance[this.options] = (byte) Math.max(0, Math.min(100, chance));
        this.options++;
    }

    private static int id(List<String> list, Map<String, Integer> ids, String s) {
        Integer i = ids.get(s);
        if (i == null) {
            i = list.size();
            list.add(s);
            ids.put(s, i);
        }
        return i;
    }

    private void branch(String[] a, boolean weighted) {
        if (a.length < 8) {
            return;
        }
        BranchLine l = new BranchLine();
        try {
            l.x = Integer.parseInt(a[0]);
            l.y = Integer.parseInt(a[1]);
            l.z = Integer.parseInt(a[2]);
            l.required = Boolean.parseBoolean(a[3]);
            l.weighted = weighted;
            int i = 4;
            while (i + 3 < a.length) {
                l.names.add(a[i]);
                l.rotations.add(rotation(a[i + 1]));
                l.chances.add(Double.parseDouble(a[i + 2]));
                i += 4;
            }
            if (i < a.length) {
                l.total = Double.parseDouble(a[i]);
            }
        } catch (NumberFormatException e) {
            return;
        }
        if (!l.names.isEmpty()) {
            this.branches.add(l);
        }
    }

    /** OTG's rotation ids: NORTH 0, WEST 1, SOUTH 2, EAST 3 (each a quarter turn counterclockwise). */
    static int rotation(String s) {
        switch (s.trim().toUpperCase(Locale.ROOT)) {
            case "NORTH":
            case "0":
                return 0;
            case "SOUTH":
            case "2":
                return 2;
            case "EAST":
            case "3":
                return 3;
            default:
                return 1;
        }
    }
}
