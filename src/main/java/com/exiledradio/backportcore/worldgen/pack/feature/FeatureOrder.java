package com.exiledradio.backportcore.worldgen.pack.feature;

import com.exiledradio.backportcore.worldgen.pack.biome.PackBiome;

import java.util.ArrayList;
import java.util.Collection;
import java.util.Collections;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;
import java.util.TreeSet;

/**
 * The order features are placed in, one for the whole dimension: every biome's own order holds in it. A feature's
 * number in its step also decides its random numbers, so the order has to be today's to the letter.
 */
public final class FeatureOrder {
    /** For each step its features. */
    public final List<List<Placed>> steps = new ArrayList<List<Placed>>();
    private final List<Map<Placed, Integer>> numbers = new ArrayList<Map<Placed, Integer>>();

    private static final class Node implements Comparable<Node> {
        final int index;
        final int step;
        final Placed feature;

        Node(int index, int step, Placed feature) {
            this.index = index;
            this.step = step;
            this.feature = feature;
        }

        @Override
        public int compareTo(Node o) {
            return this.step != o.step ? this.step - o.step : this.index - o.index;
        }
    }

    /** @param biomes what the dimension's biome source can give, in its order */
    public FeatureOrder(Collection<PackBiome> biomes, Features features) {
        Map<Placed, Integer> seen = new IdentityHashMap<Placed, Integer>();
        TreeMap<Node, TreeSet<Node>> after = new TreeMap<Node, TreeSet<Node>>();
        int count = 0;
        for (PackBiome biome : biomes) {
            List<List<Placed>> own = features.of(biome);
            count = Math.max(count, own.size());
            Node last = null;
            for (int step = 0; step < own.size(); step++) {
                for (Placed p : own.get(step)) {
                    Integer index = seen.get(p);
                    if (index == null) {
                        index = seen.size();
                        seen.put(p, index);
                    }
                    Node node = new Node(index, step, p);
                    if (!after.containsKey(node)) {
                        after.put(node, new TreeSet<Node>());
                    }
                    if (last != null) {
                        after.get(last).add(node);
                    }
                    last = node;
                }
            }
        }
        List<Node> sorted = new ArrayList<Node>();
        TreeSet<Node> done = new TreeSet<Node>();
        for (Node node : after.keySet()) {
            visit(node, after, done, new TreeSet<Node>(), sorted);
        }
        Collections.reverse(sorted);
        for (int step = 0; step < count; step++) {
            List<Placed> list = new ArrayList<Placed>();
            Map<Placed, Integer> number = new IdentityHashMap<Placed, Integer>();
            for (Node node : sorted) {
                if (node.step == step) {
                    number.put(node.feature, list.size());
                    list.add(node.feature);
                }
            }
            this.steps.add(list);
            this.numbers.add(number);
        }
    }

    private static void visit(Node node, Map<Node, TreeSet<Node>> after, TreeSet<Node> done, TreeSet<Node> open, List<Node> out) {
        if (done.contains(node)) {
            return;
        }
        if (!open.add(node)) {
            throw new IllegalArgumentException("biomes list their features in orders that can't all hold: " + node.feature.id);
        }
        for (Node next : after.get(node)) {
            visit(next, after, done, open, out);
        }
        open.remove(node);
        done.add(node);
        out.add(node);
    }

    public int number(int step, Placed feature) {
        return this.numbers.get(step).get(feature);
    }
}
