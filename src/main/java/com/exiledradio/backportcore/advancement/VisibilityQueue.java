package com.exiledradio.backportcore.advancement;

import net.minecraft.advancements.Advancement;

import java.util.ArrayDeque;
import java.util.Collections;
import java.util.IdentityHashMap;
import java.util.Set;

/**
 * P360: which advancements a player sees is worked out one after another. 1.12.2's PlayerAdvancements.ensureVisibility
 * calls itself for the parent of one that changed and for every child, so each child of one parent that becomes visible
 * goes one step deeper: a player with some thousand recipes under {@code minecraft:recipes/root} ran out of stack as the
 * world loaded (pack D). The game's method stays as it is and does one advancement; the ones it asks for from inside
 * itself wait here. What it decides for one hangs only on the player's progress, so each is looked at once, and the same
 * ones end up visible.
 */
public final class VisibilityQueue {

    /** What P360 makes of PlayerAdvancements: a way in to its private method. */
    public interface Player {
        void backportcore$ensureVisibility(Advancement a);
    }

    private static final class Run {
        final Object of;
        final ArrayDeque<Advancement> waiting = new ArrayDeque<Advancement>();
        final Set<Advancement> seen = Collections.newSetFromMap(new IdentityHashMap<Advancement, Boolean>());
        /** The one the game's method is let through for. */
        Advancement now;

        Run(Object of) {
            this.of = of;
        }

        void add(Advancement a) {
            if (this.seen.add(a)) {
                this.waiting.add(a);
            }
        }
    }

    private static final ThreadLocal<Run> RUN = new ThreadLocal<Run>();

    private VisibilityQueue() {
    }

    /** At the head of ensureVisibility. @return true when it was seen to here and the method ends, false when it does this one */
    public static boolean take(Object player, Advancement a) {
        Run r = RUN.get();
        if (r != null && r.of == player) {
            if (r.now == a && a != null) {
                r.now = null;
                return false;
            }
            r.add(a);
            return true;
        }
        Run mine = new Run(player);
        RUN.set(mine);
        try {
            mine.add(a);
            for (Advancement x = mine.waiting.poll(); x != null; x = mine.waiting.poll()) {
                mine.now = x;
                ((Player) player).backportcore$ensureVisibility(x);
            }
        } finally {
            if (r == null) {
                RUN.remove();
            } else {
                RUN.set(r);
            }
        }
        return true;
    }
}
