package com.exiledradio.backportcore.datapack.registry;

import com.exiledradio.backportcore.BackportCore;
import com.exiledradio.backportcore.datapack.PackFormat;
import com.exiledradio.backportcore.util.ResourceIds;

import com.google.gson.JsonObject;

import net.minecraft.util.ResourceLocation;

import javax.annotation.Nullable;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Collections;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * One of today's data-driven registries on 1.12.2 ({@code wolf_variant}, {@code painting_variant}, ...), by string
 * id. Three layers, lowest first:
 * <ol>
 *   <li>code: what the owning backport registers with {@link #register} (its own content, as it always had it);</li>
 *   <li>mod jars' files of the registry (Core's copy of vanilla's, for ids no code registered);</li>
 *   <li>data packs: a file of a registered id replaces that entry, a new id adds one.</li>
 * </ol>
 * Entries keep their string ids, which are what the owning backports save in NBT, so a pack never renumbers or
 * renames anything a world holds. An entry a pack names that later goes away (the pack is taken out) reads back as
 * the owner's default, as an unknown id always has.
 *
 * <p>Load order: backports register in pre-init to post-init; Core reads the files at load complete
 * ({@link DataRegistries#load}), on both sides alike, so a client with the same packs agrees with its server. A
 * registry only the server uses ({@link #serverOnly}) reads the world's packs too, again when a world starts.
 *
 * @param <T> the entry
 * @since 1.9.0
 */
public final class DataRegistry<T> {

    /** Reads one file into an entry. */
    public interface Reader<T> {
        /**
         * @param existing the entry the file replaces (code's or a jar's), or null for a new id
         * @param format   the format the file's pack writes for, or null for a mod jar's file
         * @return the entry, or null to leave the file out (say why with {@link Notes#skip})
         */
        @Nullable
        T read(ResourceLocation id, JsonObject json, @Nullable PackFormat format, @Nullable T existing, Notes notes);
    }

    /** What a load found, for the log and {@code /datapack report}. */
    public static final class Notes {
        final List<String> lines = new ArrayList<String>();
        String file = "";

        /** The file is left out, and why. */
        public void skip(String why) {
            this.lines.add(this.file + ": left out: " + why);
        }

        /** The file loads, with something about it that does not carry over to 1.12.2. */
        public void note(String what) {
            this.lines.add(this.file + ": " + what);
        }
    }

    public final String name;
    private final String[] folders;
    private final boolean serverOnly;
    private final Reader<T> reader;

    private final Map<String, T> code = new LinkedHashMap<String, T>();
    /** Ids whose code entry is Core's stand-in ({@link #registerDefault}). */
    private final Set<String> defaults = new HashSet<String>();
    private Map<String, T> current = new LinkedHashMap<String, T>();
    private Set<String> fromPacks = Collections.emptySet();
    private List<String> notes = Collections.emptyList();
    private boolean loaded;
    private int generation;

    /**
     * @param name       for messages: {@code wolf_variant}
     * @param serverOnly true when only the server uses it: {@code /reload} reads it again, and clients are not sent it
     * @param folders    the registry's folders under {@code data/<ns>/}, each read in turn
     */
    public DataRegistry(String name, boolean serverOnly, Reader<T> reader, String... folders) {
        this.name = name;
        this.serverOnly = serverOnly;
        this.reader = reader;
        this.folders = folders.length == 0 ? new String[] {name} : folders;
        DataRegistries.add(this);
    }

    public boolean serverOnly() {
        return this.serverOnly;
    }

    public String[] folders() {
        return this.folders.clone();
    }

    // ---- code

    /** Registers an entry from code (the owning backport's own content). A pack's file of the same id replaces it. */
    public synchronized T register(ResourceLocation id, T entry) {
        String key = id.toString();
        this.code.put(key, entry);
        this.defaults.remove(key);
        if (!this.fromPacks.contains(key)) {
            this.current.put(key, entry);
        }
        return entry;
    }

    /**
     * Registers Core's stand-in for a vanilla entry, kept only while no owner registered that id (an owner's
     * {@link #register}, before or after, wins). A pack's file of the same id replaces it.
     */
    public synchronized void registerDefault(ResourceLocation id, T entry) {
        String key = id.toString();
        if (this.code.containsKey(key)) {
            return;
        }
        this.defaults.add(key);
        this.code.put(key, entry);
        if (!this.fromPacks.contains(key)) {
            this.current.put(key, entry);
        }
    }

    /** @return true while the entry of this id is Core's stand-in, not an owner's */
    public synchronized boolean isDefault(String id) {
        return this.defaults.contains(normalize(id));
    }

    /** @return the entry code registered under this id, whatever packs did, or null */
    @Nullable
    public synchronized T builtIn(String id) {
        return this.code.get(normalize(id));
    }

    // ---- asking

    /** @param id {@code minecraft:pale} or {@code pale}; null for an unknown one */
    @Nullable
    public synchronized T get(String id) {
        return this.current.get(normalize(id));
    }

    @Nullable
    public T get(ResourceLocation id) {
        return get(id.toString());
    }

    public synchronized boolean contains(String id) {
        return this.current.containsKey(normalize(id));
    }

    /** @return the id of an entry this registry holds, or null */
    @Nullable
    public synchronized String idOf(T entry) {
        for (Map.Entry<String, T> e : this.current.entrySet()) {
            if (e.getValue() == entry) {
                return e.getKey();
            }
        }
        return null;
    }

    /** @return every id, code's first in their order, then the files' */
    public synchronized List<String> ids() {
        return new ArrayList<String>(this.current.keySet());
    }

    /** @return every entry, in {@link #ids} order */
    public synchronized List<T> values() {
        return new ArrayList<T>(this.current.values());
    }

    /** @return id to entry, in {@link #ids} order */
    public synchronized Map<String, T> entries() {
        return new LinkedHashMap<String, T>(this.current);
    }

    /** @return true when a data pack's file made or replaced this entry */
    public synchronized boolean fromPack(String id) {
        return this.fromPacks.contains(normalize(id));
    }

    /** @return the ids a data pack made or replaced */
    public synchronized Set<String> packIds() {
        return new LinkedHashSet<String>(this.fromPacks);
    }

    /** @return what the last load had to say: files left out and why, and what did not carry over */
    public synchronized List<String> notes() {
        return new ArrayList<String>(this.notes);
    }

    /** @return the load number: changes every time the files are read again */
    public synchronized int generation() {
        return this.generation;
    }

    public synchronized boolean loaded() {
        return this.loaded;
    }

    // ---- loading

    /** Reads the files again over code's entries. */
    public void load() {
        Map<ResourceLocation, RegistryFiles.Entry> files = RegistryFiles.all(true, this.folders);
        Map<String, T> next;
        Set<String> packs = new LinkedHashSet<String>();
        Notes notes = new Notes();
        synchronized (this) {
            next = new LinkedHashMap<String, T>(this.code);
        }
        for (RegistryFiles.Entry f : files.values()) {
            String key = f.id.toString();
            if (!f.fromPack() && next.containsKey(key)) {
                continue; // a jar's copy of something code registered: code is the base
            }
            notes.file = f.path;
            T entry;
            try {
                entry = this.reader.read(f.id, f.json, f.format, next.get(key), notes);
            } catch (RuntimeException e) {
                notes.skip("cannot be read (" + e + ")");
                entry = null;
            }
            if (entry != null) {
                next.put(key, entry);
                if (f.fromPack()) {
                    packs.add(key);
                }
            }
        }
        synchronized (this) {
            this.current = next;
            this.fromPacks = packs;
            this.notes = notes.lines;
            this.loaded = true;
            this.generation++;
        }
        if (!packs.isEmpty() || !notes.lines.isEmpty()) {
            BackportCore.LOGGER.info("Data packs: {} {} from packs ({} in all).", packs.size(), this.name, next.size());
        }
        for (String n : notes.lines) {
            BackportCore.LOGGER.warn("Data packs, {}: {}", this.name, n);
        }
    }

    static String normalize(String id) {
        if (id.startsWith("#")) {
            id = id.substring(1);
        }
        return ResourceIds.full(id);
    }

    @Override
    public String toString() {
        return this.name;
    }

    /** @return the registry's entries for a dump: {@code id <- pack} or {@code id}, sorted */
    public synchronized Collection<String> dump() {
        List<String> out = new ArrayList<String>();
        for (String id : this.current.keySet()) {
            out.add(id + (this.fromPacks.contains(id) ? " (pack)" : ""));
        }
        Collections.sort(out);
        return out;
    }
}
