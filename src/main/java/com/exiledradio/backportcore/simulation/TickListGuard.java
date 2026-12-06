package com.exiledradio.backportcore.simulation;

import java.util.Collections;
import java.util.Iterator;
import java.util.List;

/**
 * Patch P135 ({@code asm/TickListGuardTransformer}). 1.12.2's {@code WorldServer.getPendingBlockUpdates(box, true)}
 * also takes matching entries out of {@code pendingTickListEntriesThisTick}, the list {@code tickUpdates} is walking
 * while it runs block ticks. When a block tick generates a chunk and that chunk's decoration asks for its ticks with
 * {@code remove} (Trails & Tales Backport's suspicious sand and gravel do, as do other mods' structures),
 * {@code tickUpdates}' iterator throws {@code ConcurrentModificationException} and the server crashes.
 *
 * <p>Outside {@code tickUpdates} that list is always empty, so only a call made during block ticks is affected: with
 * {@code remove} it now leaves this tick's entries alone and does not hand them over (they run this tick as they would
 * have anyway, and a caller that puts back what it took cannot double them). A read without {@code remove}, such as a
 * chunk's save, still lists them.
 */
public final class TickListGuard {

    private TickListGuard() {
    }

    /** In place of {@code pendingTickListEntriesThisTick.iterator()} in {@code getPendingBlockUpdates}. */
    public static <T> Iterator<T> thisTick(List<T> list, boolean remove) {
        return remove ? Collections.<T>emptyIterator() : list.iterator();
    }
}
