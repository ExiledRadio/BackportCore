package com.exiledradio.backportcore.tweak;

import java.util.ArrayList;
import java.util.Collection;
import java.util.List;
import java.util.function.Predicate;

/**
 * One system's script changes, in the order a pack's scripts made them: adds, removes and remove-alls.
 *
 * <p>The system keeps building its own list (derived from crafting recipes, read from the furnace, from its
 * config) and runs it through here. A remove takes out every entry of the system's own list it matches, and every
 * add made before it; an add survives removes made before it. So {@code removeAll()} then {@code add(...)} leaves
 * exactly the added entries, as in CraftTweaker's own handlers.
 *
 * <p>Plain Java: nothing here needs CraftTweaker, which only fills these lists ({@code compat.crafttweaker}).
 */
public final class TweakList<T> {

    private enum Kind { ADD, REMOVE, REMOVE_ALL }

    private static final class Op<T> {
        final Kind kind;
        final T entry;
        final Predicate<? super T> filter;

        Op(Kind kind, T entry, Predicate<? super T> filter) {
            this.kind = kind;
            this.entry = entry;
            this.filter = filter;
        }

        boolean removes(T candidate) {
            return this.kind == Kind.REMOVE_ALL || (this.kind == Kind.REMOVE && this.filter.test(candidate));
        }
    }

    private final List<Op<T>> ops = new ArrayList<Op<T>>();
    /** The data packs' changes come first, in their own order, whenever they are made: scripts change them too. */
    private int packOps;
    private int changes;

    /** A data pack's recipe: before every script change. Since 1.8.0. */
    public synchronized void packAdd(T entry) {
        this.ops.add(this.packOps++, new Op<T>(Kind.ADD, entry, null));
        this.changes++;
    }

    /** A data pack's recipe replacing what the system has: before every script change. Since 1.8.0. */
    public synchronized void packRemove(Predicate<? super T> filter) {
        this.ops.add(this.packOps++, new Op<T>(Kind.REMOVE, null, filter));
        this.changes++;
    }

    /** Takes every data pack change back: the packs in force changed and are put in again. Since 1.9.0. */
    public synchronized void packClear() {
        if (this.packOps > 0) {
            this.ops.subList(0, this.packOps).clear();
            this.packOps = 0;
            this.changes++;
        }
    }

    public synchronized void add(T entry) {
        this.ops.add(new Op<T>(Kind.ADD, entry, null));
        this.changes++;
    }

    public synchronized void remove(Predicate<? super T> filter) {
        this.ops.add(new Op<T>(Kind.REMOVE, null, filter));
        this.changes++;
    }

    public synchronized void removeAll() {
        this.ops.add(new Op<T>(Kind.REMOVE_ALL, null, null));
        this.changes++;
    }

    /** @return true when no script changed this system: the system can skip every check */
    public synchronized boolean isEmpty() {
        return this.ops.isEmpty();
    }

    /** @return how many changes were made so far; a cached list built at another count is stale */
    public synchronized int changes() {
        return this.changes;
    }

    /** @return false when a remove takes out this entry of the system's own list */
    public synchronized boolean keeps(T own) {
        for (Op<T> op : this.ops) {
            if (op.removes(own)) {
                return false;
            }
        }
        return true;
    }

    /** @return the added entries no later remove took out, in the order they were added */
    public synchronized List<T> added() {
        List<T> out = new ArrayList<T>();
        for (int i = 0; i < this.ops.size(); i++) {
            Op<T> op = this.ops.get(i);
            if (op.kind == Kind.ADD && !removedAfter(i, op.entry)) {
                out.add(op.entry);
            }
        }
        return out;
    }

    /** @return the system's own entries that are kept, then the added ones */
    public synchronized List<T> apply(Collection<? extends T> own) {
        List<T> out = new ArrayList<T>();
        for (T entry : own) {
            if (keeps(entry)) {
                out.add(entry);
            }
        }
        out.addAll(added());
        return out;
    }

    private boolean removedAfter(int index, T entry) {
        for (int i = index + 1; i < this.ops.size(); i++) {
            if (this.ops.get(i).removes(entry)) {
                return true;
            }
        }
        return false;
    }
}
