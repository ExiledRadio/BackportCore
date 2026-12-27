package com.exiledradio.backportcore.util;

import java.util.Map;
import java.util.WeakHashMap;
import java.util.function.BiFunction;
import java.util.function.Function;

/**
 * A WeakHashMap that several threads may use. Two threads in a plain one can tie its chains into a ring, and the next
 * {@code get} never returns: with Entity Threading, which ticks mobs on many threads, the server stood still for good.
 * {@link com.exiledradio.backportcore.asm.SafeWeakMapsTransformer} gives it to the backports' classes.
 */
public final class SafeWeakMap<K, V> extends WeakHashMap<K, V> {

    public SafeWeakMap() {
    }

    public SafeWeakMap(int capacity) {
        super(capacity);
    }

    @Override
    public synchronized int size() {
        return super.size();
    }

    @Override
    public synchronized boolean isEmpty() {
        return super.isEmpty();
    }

    @Override
    public synchronized V get(Object key) {
        return super.get(key);
    }

    @Override
    public synchronized boolean containsKey(Object key) {
        return super.containsKey(key);
    }

    @Override
    public synchronized boolean containsValue(Object value) {
        return super.containsValue(value);
    }

    @Override
    public synchronized V put(K key, V value) {
        return super.put(key, value);
    }

    @Override
    public synchronized void putAll(Map<? extends K, ? extends V> m) {
        super.putAll(m);
    }

    @Override
    public synchronized V remove(Object key) {
        return super.remove(key);
    }

    @Override
    public synchronized void clear() {
        super.clear();
    }

    @Override
    public synchronized V putIfAbsent(K key, V value) {
        return super.putIfAbsent(key, value);
    }

    @Override
    public synchronized V computeIfAbsent(K key, Function<? super K, ? extends V> f) {
        return super.computeIfAbsent(key, f);
    }

    @Override
    public synchronized V computeIfPresent(K key, BiFunction<? super K, ? super V, ? extends V> f) {
        return super.computeIfPresent(key, f);
    }

    @Override
    public synchronized V compute(K key, BiFunction<? super K, ? super V, ? extends V> f) {
        return super.compute(key, f);
    }

    @Override
    public synchronized V merge(K key, V value, BiFunction<? super V, ? super V, ? extends V> f) {
        return super.merge(key, value, f);
    }
}
