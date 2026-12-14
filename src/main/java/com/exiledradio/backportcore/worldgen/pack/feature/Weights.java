package com.exiledradio.backportcore.worldgen.pack.feature;

import com.exiledradio.backportcore.worldgen.pack.noise.Rng;
import com.google.gson.JsonObject;

import java.util.ArrayList;
import java.util.List;

/** Things of which one is picked by weight. */
final class Weights<T> {
    final List<T> values = new ArrayList<T>();
    private final List<Integer> weights = new ArrayList<Integer>();
    private int total;

    void add(T value, JsonObject entry) {
        this.add(value, entry.has("weight") ? entry.get("weight").getAsInt() : 1);
    }

    void add(T value, int weight) {
        this.values.add(value);
        this.weights.add(weight);
        this.total += weight;
    }

    /** Null when nothing has any weight. */
    T pick(Rng random) {
        if (this.total == 0) {
            return null;
        }
        int at = random.nextInt(this.total);
        for (int i = 0; i < this.values.size(); i++) {
            at -= this.weights.get(i);
            if (at < 0) {
                return this.values.get(i);
            }
        }
        throw new IllegalStateException();
    }
}
