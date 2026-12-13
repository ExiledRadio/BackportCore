package com.exiledradio.backportcore.structure;

import java.util.ArrayList;
import java.util.Collection;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.Function;

/**
 * Takes back what one load put into the structure registries, so the structures of another world's data packs can load
 * in their place ({@link DataStructures#loadForWorld}). Remembers the registries as they are now; {@link #finish}
 * works out what changed since; {@link #undo} puts exactly that back and leaves alone what others registered later.
 *
 * @since 1.9.0
 */
public final class RegistryMark {

    private final List<Runnable> compare = new ArrayList<Runnable>();
    private final List<Runnable> undo = new ArrayList<Runnable>();

    /** Watches a map whose values are replaced, never changed. */
    public <K, V> void map(final Map<K, V> live, final Object lock) {
        final Map<K, V> before = new LinkedHashMap<K, V>(live);
        this.compare.add(() -> {
            final Map<K, V> changed = new LinkedHashMap<K, V>();
            synchronized (lock) {
                for (Map.Entry<K, V> e : live.entrySet()) {
                    if (before.get(e.getKey()) != e.getValue()) {
                        changed.put(e.getKey(), e.getValue());
                    }
                }
            }
            final Map<K, V> gone = new LinkedHashMap<K, V>();
            for (Map.Entry<K, V> e : before.entrySet()) {
                if (!live.containsKey(e.getKey())) {
                    gone.put(e.getKey(), e.getValue());
                }
            }
            this.undo.add(() -> {
                synchronized (lock) {
                    for (Map.Entry<K, V> e : changed.entrySet()) {
                        if (live.get(e.getKey()) != e.getValue()) {
                            continue; // replaced since: not this load's any more
                        }
                        V old = before.get(e.getKey());
                        if (old == null) {
                            live.remove(e.getKey());
                        } else {
                            live.put(e.getKey(), old);
                        }
                    }
                    for (Map.Entry<K, V> e : gone.entrySet()) {
                        if (!live.containsKey(e.getKey())) {
                            live.put(e.getKey(), e.getValue());
                        }
                    }
                }
            });
        });
    }

    /** Watches a map of collections that are added to in place: takes the added members out again. */
    public <K, E, C extends Collection<E>> void members(final Map<K, C> live, final Object lock) {
        final Map<K, Set<E>> before = new LinkedHashMap<K, Set<E>>();
        for (Map.Entry<K, C> e : live.entrySet()) {
            before.put(e.getKey(), new LinkedHashSet<E>(e.getValue()));
        }
        this.compare.add(() -> {
            final Map<K, List<E>> added = new LinkedHashMap<K, List<E>>();
            synchronized (lock) {
                for (Map.Entry<K, C> e : live.entrySet()) {
                    Set<E> had = before.get(e.getKey());
                    List<E> fresh = new ArrayList<E>(e.getValue());
                    if (had != null) {
                        fresh.removeAll(had);
                    }
                    if (!fresh.isEmpty()) {
                        added.put(e.getKey(), fresh);
                    }
                }
            }
            this.undo.add(() -> {
                synchronized (lock) {
                    for (Map.Entry<K, List<E>> e : added.entrySet()) {
                        C now = live.get(e.getKey());
                        if (now != null) {
                            now.removeAll(e.getValue());
                            if (now.isEmpty() && !before.containsKey(e.getKey())) {
                                live.remove(e.getKey());
                            }
                        }
                    }
                }
            });
        });
    }

    /** Watches a list whose entries have a key and are replaced in place or added. */
    public <T> void list(final List<T> live, final Function<T, ?> key, final Object lock) {
        final List<T> before = new ArrayList<T>(live);
        this.compare.add(() -> {
            final List<T> changed = new ArrayList<T>();
            synchronized (lock) {
                changed.addAll(live);
            }
            changed.removeAll(before);
            this.undo.add(() -> {
                synchronized (lock) {
                    for (T t : changed) {
                        int at = live.indexOf(t);
                        if (at < 0) {
                            continue;
                        }
                        T old = null;
                        for (T b : before) {
                            if (key.apply(b).equals(key.apply(t))) {
                                old = b;
                            }
                        }
                        if (old == null) {
                            live.remove(at);
                        } else {
                            live.set(at, old);
                        }
                    }
                }
            });
        });
    }

    /** The load is done: what differs now is its doing. */
    void finish() {
        for (Runnable r : this.compare) {
            r.run();
        }
        this.compare.clear();
    }

    /** Puts back what the load changed. Once. */
    void undo() {
        for (int i = this.undo.size() - 1; i >= 0; i--) {
            this.undo.get(i).run();
        }
        this.undo.clear();
    }
}
