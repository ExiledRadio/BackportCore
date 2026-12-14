package com.exiledradio.backportcore.worldgen.pack.biome;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.Comparator;
import java.util.List;

/**
 * Finds the biome whose climate is nearest. A tree as today's game builds it, node for node: two biomes can be equally
 * near, and then the order of the search decides.
 */
public final class ClimateTree<T> {
    static final int AXES = 7;
    private static final int CHILDREN = 19;

    /** A biome and its climate: a low and a high end for each axis, the offset twice last. Ten-thousandths. */
    public static final class Entry<T> {
        final long[] box;
        final T value;

        public Entry(long[] box, T value) {
            if (box.length != AXES * 2) {
                throw new IllegalArgumentException("a climate of " + box.length);
            }
            this.box = box;
            this.value = value;
        }
    }

    static final class Node<T> {
        final long[] box;
        final T value;
        Node<T>[] inside;

        Node(Entry<T> e) {
            this.box = e.box;
            this.value = e.value;
        }

        @SuppressWarnings("unchecked")
        Node(List<Node<T>> inside) {
            this.value = null;
            this.inside = inside.toArray(new Node[0]);
            this.box = inside.get(0).box.clone();
            for (Node<T> n : inside) {
                for (int i = 0; i < AXES; i++) {
                    this.box[i * 2] = Math.min(this.box[i * 2], n.box[i * 2]);
                    this.box[i * 2 + 1] = Math.max(this.box[i * 2 + 1], n.box[i * 2 + 1]);
                }
            }
        }

        long middle(int axis) {
            return (this.box[axis * 2] + this.box[axis * 2 + 1]) / 2L;
        }

        long distance(long[] at) {
            long out = 0L;
            for (int i = 0; i < AXES; i++) {
                long above = at[i] - this.box[i * 2 + 1] + 1L;
                long d = above > 0L ? above : Math.max(this.box[i * 2] - at[i], 0L);
                out += d * d;
            }
            return out;
        }
    }

    /** One user's memory of the last biome found, which makes the next search short. */
    public static final class Memory<T> {
        private Node<T> last;

        void forget() {
            this.last = null;
        }
    }

    private final Node<T> root;

    public ClimateTree(List<Entry<T>> entries) {
        List<Node<T>> leaves = new ArrayList<Node<T>>(entries.size());
        for (Entry<T> e : entries) {
            leaves.add(new Node<T>(e));
        }
        this.root = build(leaves);
    }

    private static <T> Node<T> build(List<Node<T>> nodes) {
        if (nodes.size() == 1) {
            return nodes.get(0);
        }
        if (nodes.size() <= CHILDREN) {
            Collections.sort(nodes, new Comparator<Node<T>>() {
                private long size(Node<T> n) {
                    long out = 0L;
                    for (int i = 0; i < AXES; i++) {
                        out += Math.abs(n.middle(i));
                    }
                    return out;
                }

                @Override
                public int compare(Node<T> a, Node<T> b) {
                    return Long.compare(this.size(a), this.size(b));
                }
            });
            return new Node<T>(nodes);
        }
        long least = Long.MAX_VALUE;
        int axis = -1;
        List<Node<T>> best = null;
        for (int i = 0; i < AXES; i++) {
            sort(nodes, i, false);
            List<Node<T>> split = split(nodes);
            long cost = 0L;
            for (Node<T> n : split) {
                for (int a = 0; a < AXES; a++) {
                    cost += Math.abs(n.box[a * 2 + 1] - n.box[a * 2]);
                }
            }
            if (least > cost) {
                least = cost;
                axis = i;
                best = split;
            }
        }
        sort(best, axis, true);
        List<Node<T>> out = new ArrayList<Node<T>>();
        for (Node<T> n : best) {
            out.add(build(Arrays.asList(n.inside)));
        }
        return new Node<T>(out);
    }

    private static <T> void sort(List<Node<T>> nodes, final int first, final boolean size) {
        Collections.sort(nodes, new Comparator<Node<T>>() {
            @Override
            public int compare(Node<T> a, Node<T> b) {
                for (int i = 0; i < AXES; i++) {
                    int axis = (first + i) % AXES;
                    long x = a.middle(axis);
                    long y = b.middle(axis);
                    int c = size ? Long.compare(Math.abs(x), Math.abs(y)) : Long.compare(x, y);
                    if (c != 0) {
                        return c;
                    }
                }
                return 0;
            }
        });
    }

    private static <T> List<Node<T>> split(List<Node<T>> nodes) {
        int each = (int) Math.pow((double) CHILDREN, Math.floor(Math.log((double) nodes.size() - 0.01D) / Math.log((double) CHILDREN)));
        List<Node<T>> out = new ArrayList<Node<T>>();
        List<Node<T>> part = new ArrayList<Node<T>>();
        for (Node<T> n : nodes) {
            part.add(n);
            if (part.size() >= each) {
                out.add(new Node<T>(part));
                part = new ArrayList<Node<T>>();
            }
        }
        if (!part.isEmpty()) {
            out.add(new Node<T>(part));
        }
        return out;
    }

    public T find(long[] at, Memory<T> memory) {
        Node<T> found = search(this.root, at, memory.last);
        memory.last = found;
        return found.value;
    }

    private static <T> Node<T> search(Node<T> in, long[] at, Node<T> nearest) {
        if (in.inside == null) {
            return in;
        }
        long least = nearest == null ? Long.MAX_VALUE : nearest.distance(at);
        for (Node<T> child : in.inside) {
            long d = child.distance(at);
            if (least > d) {
                Node<T> leaf = search(child, at, nearest);
                long l = child == leaf ? d : leaf.distance(at);
                if (least > l) {
                    least = l;
                    nearest = leaf;
                }
            }
        }
        return nearest;
    }
}
