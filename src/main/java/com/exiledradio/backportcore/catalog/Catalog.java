package com.exiledradio.backportcore.catalog;

import com.exiledradio.backportcore.BackportCore;
import com.exiledradio.backportcore.datapack.PackFormat;
import com.exiledradio.backportcore.presentation.GameVersion;
import com.exiledradio.backportcore.util.ResourceIds;

import com.google.gson.JsonElement;
import com.google.gson.JsonParser;

import javax.annotation.Nullable;
import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;

/**
 * Every Java Edition block and item id from 1.13 to 26.x, generated from Mojang's jars by
 * {@code tools/catalog/build.py} ({@code assets/backportcore/catalog/*.tsv}): when it came and went, its renames,
 * its physical properties at the newest version, its states, its vanilla tags at each version, which backport owns it,
 * whether Core supplies it, and its 1.12.2 equivalent. Information only: nothing registers through it, and Core's own
 * tables ({@code Flattening}, {@code ModernItems}, {@code BlockOwnership}, {@code SuppliedBlocks}) are unchanged.
 *
 * <pre>
 * Catalog.block("minecraft:cherry_planks").owner()      // "trailsandtalesbackport"
 * Catalog.at(PackFormat.of(15)).block("minecraft:grass") // the 1.20 name, today's short_grass
 * </pre>
 *
 * @since 1.8.0
 */
public final class Catalog {

    private static final String ROOT = "/assets/backportcore/catalog/";

    /** A release the catalog was built from: its version, data version and data pack format. */
    public static final class Version {
        public final GameVersion version;
        public final String text;
        public final int dataVersion;
        public final PackFormat format;

        Version(String text, int dataVersion, PackFormat format) {
            this.version = GameVersion.parse(text);
            this.text = text;
            this.dataVersion = dataVersion;
            this.format = format;
        }
    }

    /** A rename by the data fixers. */
    public static final class Rename {
        public final int dataVersion;
        public final String from;
        public final String to;
        public final boolean block;
        public final boolean item;

        Rename(int dataVersion, String from, String to, boolean block, boolean item) {
            this.dataVersion = dataVersion;
            this.from = from;
            this.to = to;
            this.block = block;
            this.item = item;
        }
    }

    private static final class Data {
        final List<Version> versions = new ArrayList<Version>();
        final Map<String, Entry> blocks = new LinkedHashMap<String, Entry>();
        final Map<String, Entry> items = new LinkedHashMap<String, Entry>();
        final List<Rename> renames = new ArrayList<Rename>();
        /** "block minecraft:logs" -> runs of (first, last, values). */
        final Map<String, List<String[]>> tags = new TreeMap<String, List<String[]>>();
    }

    @Nullable
    private static volatile Data data;

    private Catalog() {
    }

    private static Data data() {
        Data d = data;
        if (d == null) {
            synchronized (Catalog.class) {
                d = data;
                if (d == null) {
                    d = load();
                    data = d;
                }
            }
        }
        return d;
    }

    private static Data load() {
        Data d = new Data();
        for (String[] f : rows("versions.tsv")) {
            String[] fmt = f[2].split("\\.");
            d.versions.add(new Version(f[0], Integer.parseInt(f[1]), new PackFormat(Integer.parseInt(fmt[0]), Integer.parseInt(fmt[1]))));
        }
        for (String[] f : rows("blocks.tsv")) {
            Entry e = new Entry(Entry.Kind.BLOCK, f);
            d.blocks.put(e.id, e);
        }
        for (String[] f : rows("items.tsv")) {
            Entry e = new Entry(Entry.Kind.ITEM, f);
            d.items.put(e.id, e);
        }
        for (String[] f : rows("renames.tsv")) {
            d.renames.add(new Rename(Integer.parseInt(f[0]), f[1], f[2], f[3].contains("block"), f[3].contains("item")));
        }
        for (String[] f : rows("tags.tsv")) {
            String key = f[0] + " " + f[1];
            List<String[]> runs = d.tags.get(key);
            if (runs == null) {
                runs = new ArrayList<String[]>();
                d.tags.put(key, runs);
            }
            runs.add(new String[] {f[2], f[3], f[4]});
        }
        return d;
    }

    private static List<String[]> rows(String file) {
        List<String[]> out = new ArrayList<String[]>();
        try (InputStream in = Catalog.class.getResourceAsStream(ROOT + file)) {
            if (in == null) {
                BackportCore.LOGGER.error("The catalog has no {}.", file);
                return out;
            }
            BufferedReader r = new BufferedReader(new InputStreamReader(in, StandardCharsets.UTF_8));
            String line;
            while ((line = r.readLine()) != null) {
                if (!line.isEmpty() && line.charAt(0) != '#') {
                    out.add(line.split("\t", -1));
                }
            }
        } catch (IOException | RuntimeException e) {
            BackportCore.LOGGER.error("Could not read the catalog's {}.", file, e);
        }
        return out;
    }

    // ---- lookups at the newest version

    /** @return the block of that id (any version since 1.13; {@code "stone"} is {@code "minecraft:stone"}), or null */
    @Nullable
    public static Entry block(String id) {
        return data().blocks.get(ResourceIds.full(id));
    }

    /** @return the item of that id, or null */
    @Nullable
    public static Entry item(String id) {
        return data().items.get(ResourceIds.full(id));
    }

    /** @return every block, in id order */
    public static List<Entry> blocks() {
        return Collections.unmodifiableList(new ArrayList<Entry>(data().blocks.values()));
    }

    /** @return every item, in id order */
    public static List<Entry> items() {
        return Collections.unmodifiableList(new ArrayList<Entry>(data().items.values()));
    }

    /** @return the blocks of one shape family ({@code "stairs"}), in id order */
    public static List<Entry> byShape(String shape) {
        List<Entry> out = new ArrayList<Entry>();
        for (Entry e : data().blocks.values()) {
            if (e.shape().equals(shape)) {
                out.add(e);
            }
        }
        return out;
    }

    /** @return the blocks and items a family mod owns ({@code "trailsandtalesbackport"}), blocks first */
    public static List<Entry> byOwner(String modid) {
        List<Entry> out = new ArrayList<Entry>();
        for (Entry e : data().blocks.values()) {
            if (e.owner().equals(modid)) {
                out.add(e);
            }
        }
        for (Entry e : data().items.values()) {
            if (e.owner().equals(modid)) {
                out.add(e);
            }
        }
        return out;
    }

    /** @return the releases the catalog was built from, oldest first */
    public static List<Version> versions() {
        return Collections.unmodifiableList(data().versions);
    }

    /** @return the data fixers' renames, in data version order */
    public static List<Rename> renames() {
        return Collections.unmodifiableList(data().renames);
    }

    /** @return the release a pack of this format was written for: the newest catalog release with that format or older */
    public static Version versionOf(PackFormat format) {
        List<Version> vs = data().versions;
        Version found = vs.get(0);
        for (Version v : vs) {
            if (v.format.compareTo(format) <= 0) {
                found = v;
            }
        }
        return found;
    }

    /** @return the catalog as a pack of {@code format} sees it: its ids, renamed to today's */
    public static At at(PackFormat format) {
        return new At(versionOf(format));
    }

    /** @return the catalog at its newest release */
    public static At today() {
        List<Version> versions = data().versions;
        return new At(versions.get(versions.size() - 1));
    }

    /** @return the catalog at one release */
    public static At at(GameVersion version) {
        Version found = data().versions.get(0);
        for (Version v : data().versions) {
            if (version.isAtLeast(v.version)) {
                found = v;
            }
        }
        return new At(found);
    }

    /**
     * @return the vanilla tag's values as that release wrote them ({@code "minecraft:oak_log"}, {@code "#minecraft:logs"}),
     *         or null when it had no such tag
     */
    @Nullable
    static List<String> tagValues(String registry, String tag, Version at) {
        List<String[]> runs = data().tags.get(registry + " " + ResourceIds.full(tag));
        if (runs == null) {
            return null;
        }
        for (String[] run : runs) {
            GameVersion first = GameVersion.parse(run[0]);
            boolean open = run[1].equals("-");
            if (at.version.isAtLeast(first) && (open || GameVersion.parse(run[1]).isAtLeast(at.version))) {
                List<String> out = new ArrayList<String>();
                for (JsonElement e : new JsonParser().parse(run[2]).getAsJsonArray()) {
                    out.add(e.isJsonObject() ? e.getAsJsonObject().get("id").getAsString() : e.getAsString());
                }
                return out;
            }
        }
        return null;
    }

    /** @return every tag id of a registry ({@code "block"}, {@code "item"}) at a release, sorted */
    static Set<String> tagIds(String registry, Version at) {
        Set<String> out = new LinkedHashSet<String>();
        for (String key : data().tags.keySet()) {
            if (key.startsWith(registry + " ")) {
                String tag = key.substring(registry.length() + 1);
                if (tagValues(registry, tag, at) != null) {
                    out.add(tag);
                }
            }
        }
        return out;
    }

    /** @return the tag's members at a release, nested tags followed */
    static Set<String> tagMembers(String registry, String tag, Version at) {
        Set<String> out = new LinkedHashSet<String>();
        collect(registry, ResourceIds.full(tag), at, out, new LinkedHashSet<String>());
        return out;
    }

    private static void collect(String registry, String tag, Version at, Set<String> out, Set<String> seen) {
        if (!seen.add(tag)) {
            return;
        }
        List<String> values = tagValues(registry, tag, at);
        if (values == null) {
            return;
        }
        for (String v : values) {
            if (v.startsWith("#")) {
                collect(registry, ResourceIds.full(v.substring(1)), at, out, seen);
            } else {
                out.add(ResourceIds.full(v));
            }
        }
    }

}
