package com.exiledradio.backportcore.tag;

import com.exiledradio.backportcore.BackportCore;

import net.minecraft.util.ResourceLocation;

import java.util.ArrayList;
import java.util.BitSet;
import java.util.Collections;
import java.util.IdentityHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * A tag of one registry, as {@link Tags} hands it out: the same object for the same id for the whole game, so it can
 * be kept in a field. Its contents are worked out on first use and again after every reload; a lookup is one or two
 * hash lookups.
 *
 * @param <T> the registry's type (Block, Item, EntityEntry, Fluid, Biome)
 * @since 1.6.0
 */
public abstract class Tag<T> {

    private final TagRegistry registry;
    private final ResourceLocation id;
    private volatile Contents<T> contents;

    protected Tag(TagRegistry registry, ResourceLocation id) {
        this.registry = registry;
        this.id = id;
    }

    /** What one load of a tag holds. */
    protected static final class Contents<T> {
        /** Members with every metadata. */
        final Set<T> whole = Collections.newSetFromMap(new IdentityHashMap<T, Boolean>());
        /** Members with some metadata only. */
        final Map<T, BitSet> metas = new IdentityHashMap<T, BitSet>();
        final Set<T> values = new LinkedHashSet<T>();
        /** Some file, code or the Ore Dictionary bridge has it. */
        boolean defined;
        /** A required entry is missing: the tag keeps the entries this game has. */
        boolean failed;
        /** An entity type tag has {@code minecraft:player}, which 1.12.2 has no type for. */
        boolean players;
        final List<String> missing = new ArrayList<String>();
        /** The {@link Tags#generation()} it was read at. */
        int generation = -1;
        /** The tags being read that this one leads back to: without their entries it is not whole, so it is not kept. */
        final Set<String> loops = new LinkedHashSet<String>();
        /** Those of them it leads back to by required entries alone: only such a loop is a mistake. */
        final Set<String> required = new LinkedHashSet<String>();

        void addWhole(T value) {
            this.whole.add(value);
            this.metas.remove(value);
            this.values.add(value);
        }

        void addMeta(T value, int meta) {
            if (this.whole.contains(value)) {
                return;
            }
            BitSet bits = this.metas.get(value);
            if (bits == null) {
                bits = new BitSet();
                this.metas.put(value, bits);
            }
            bits.set(meta);
            this.values.add(value);
        }

        void addAll(Contents<T> other) {
            this.players |= other.players;
            for (T v : other.whole) {
                addWhole(v);
            }
            for (Map.Entry<T, BitSet> e : other.metas.entrySet()) {
                for (int m = e.getValue().nextSetBit(0); m >= 0; m = e.getValue().nextSetBit(m + 1)) {
                    addMeta(e.getKey(), m);
                }
            }
        }

        void clear() {
            this.whole.clear();
            this.metas.clear();
            this.values.clear();
            this.players = false;
        }
    }

    /** @return {@code namespace:path} */
    public final ResourceLocation id() {
        return this.id;
    }

    public final TagRegistry registry() {
        return this.registry;
    }

    /** @return true if the value is in the tag with any metadata (every value of a registry without metadata) */
    public boolean contains(T value) {
        return value != null && contents().values.contains(value);
    }

    /** @return true if the value with this metadata is in the tag */
    public boolean contains(T value, int meta) {
        if (value == null) {
            return false;
        }
        Contents<T> c = contents();
        if (c.whole.contains(value)) {
            return true;
        }
        BitSet bits = c.metas.get(value);
        return bits != null && meta >= 0 && bits.get(meta);
    }

    /** @return true if the value is in the tag with every metadata */
    public boolean containsAll(T value) {
        return value != null && contents().whole.contains(value);
    }

    /** @return the tag's values (with any metadata), in file order; unmodifiable */
    public Set<T> values() {
        return Collections.unmodifiableSet(contents().values);
    }

    /** @return the metadata a value is in the tag with: null for every metadata, empty if not in the tag */
    public BitSet metadata(T value) {
        Contents<T> c = contents();
        if (c.whole.contains(value)) {
            return null;
        }
        BitSet bits = c.metas.get(value);
        return bits == null ? new BitSet() : (BitSet) bits.clone();
    }

    public boolean isEmpty() {
        return contents().values.isEmpty();
    }

    /** @return true if some tag file, code or the Ore Dictionary bridge has this tag */
    public boolean exists() {
        return contents().defined;
    }

    /**
     * @return true if a required entry is missing (an id 1.12.2 and the installed mods lack, or a tag no one has). The
     * tag keeps the entries that are there: today's game would leave it empty, but a tag written for a newer game
     * mostly names blocks 1.12.2 does not have.
     */
    public boolean failed() {
        return contents().failed;
    }

    /** @return the required entries that were missing at the last load */
    public List<String> missing() {
        return Collections.unmodifiableList(contents().missing);
    }

    final Contents<T> contents() {
        Contents<T> c = this.contents;
        if (c != null && c.generation == Tags.generation()) {
            return c;
        }
        synchronized (Tags.LOCK) {
            return contents(new LinkedHashSet<String>());
        }
    }

    /** Under {@link Tags#LOCK}. */
    final Contents<T> contents(Set<String> visiting) {
        int gen = Tags.generation();
        Contents<T> c = this.contents;
        if (c != null && c.generation == gen) {
            return c;
        }
        String key = this.registry + " #" + this.id;
        if (!visiting.add(key)) {
            Contents<T> cycle = new Contents<T>();
            cycle.defined = true;
            cycle.loops.add(key);
            cycle.required.add(key);
            return cycle;
        }
        try {
            c = build(visiting);
        } finally {
            visiting.remove(key);
        }
        c.loops.remove(key);
        if (c.required.remove(key)) {
            BackportCore.LOGGER.error("Tag #{} ({}) includes itself.", this.id, this.registry);
            c.failed = true;
            c.missing.add("#" + this.id + " (a loop)");
        }
        if (c.loops.isEmpty()) {
            c.generation = gen;
            this.contents = c;
        }
        return c;
    }

    /** Reads the files and resolves every entry. */
    protected Contents<T> build(Set<String> visiting) {
        Contents<T> out = new Contents<T>();
        List<TagEntry> base = Tags.base(this.registry, this.id.toString());
        TagFiles.Merged merged = TagFiles.read(this.registry.folders(), this.id.toString(), base);
        out.defined = !base.isEmpty() || merged.anyFile;
        for (TagEntry e : merged.entries) {
            boolean found;
            if (e.tag) {
                Tag<T> other = Tags.get(this.registry, e.id);
                Contents<T> oc = other.contents(visiting);
                found = oc.defined;
                // Two names of one thing may name each other when one need not be there (#c:foods/soup and #c:foods/soups).
                out.loops.addAll(oc.loops);
                if (e.required) {
                    out.required.addAll(oc.required);
                }
                if (found) {
                    out.addAll(oc);
                }
            } else {
                try {
                    found = add(e, out);
                } catch (RuntimeException ex) {
                    BackportCore.LOGGER.error("Tag #{} ({}): entry {} ({}) cannot be used: {}", this.id, this.registry, e,
                            e.source, ex.getMessage());
                    found = false;
                }
            }
            if (!found && e.required) {
                out.missing.add(e.toString() + " (" + e.source + ")");
            }
        }
        if (!out.missing.isEmpty()) {
            // Load complete names every such tag in one line; this is for debug.log.
            BackportCore.LOGGER.debug("Tag #{} ({}) lacks {}, which this game does not have; it keeps the rest.", this.id,
                    this.registry, out.missing);
            out.failed = true;
        }
        return out;
    }

    /**
     * Adds one entry (not a tag reference).
     *
     * @return false if this game lacks it
     */
    protected abstract boolean add(TagEntry entry, Contents<T> out);

    @Override
    public String toString() {
        return "#" + this.id + " (" + this.registry + ")";
    }
}
