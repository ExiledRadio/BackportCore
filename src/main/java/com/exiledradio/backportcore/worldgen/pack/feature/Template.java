package com.exiledradio.backportcore.worldgen.pack.feature;

import com.exiledradio.backportcore.worldgen.pack.block.Pos;
import com.exiledradio.backportcore.worldgen.pack.block.State;
import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.List;
import java.util.Map;

/**
 * A building as structure blocks save it: one or more palettes of the same blocks, what its block entities hold, and
 * its entities.
 */
public final class Template {

    public static final class Block {
        public final Pos pos;
        public final State state;
        /** What its block entity holds, or null. */
        public final JsonObject tag;

        public Block(Pos pos, State state, JsonObject tag) {
            this.pos = pos;
            this.state = state;
            this.tag = tag;
        }

        Block with(State state) {
            return state == this.state ? this : new Block(this.pos, state, this.tag);
        }

        boolean same(Block o) {
            return this.pos.equals(o.pos) && this.state == o.state && (this.tag == null ? o.tag == null : this.tag.equals(o.tag));
        }
    }

    public static final class Entity {
        final double x;
        final double y;
        final double z;
        final Pos block;
        final JsonObject tag;

        Entity(double x, double y, double z, Pos block, JsonObject tag) {
            this.x = x;
            this.y = y;
            this.z = z;
            this.block = block;
            this.tag = tag;
        }
    }

    /** What an id no pack has is good for. */
    static final Template NONE = new Template(0, 0, 0, Collections.<List<Block>>emptyList(), Collections.<Entity>emptyList());

    public final int sizeX;
    public final int sizeY;
    public final int sizeZ;
    final List<List<Block>> palettes = new ArrayList<List<Block>>();
    final List<Entity> entities;

    public Template(int sizeX, int sizeY, int sizeZ, List<List<Block>> palettes, List<Entity> entities) {
        this.sizeX = sizeX;
        this.sizeY = sizeY;
        this.sizeZ = sizeZ;
        this.entities = entities;
        for (List<Block> palette : palettes) {
            this.palettes.add(sorted(palette));
        }
    }

    /**
     * Reads the tag of an {@code .nbt} file turned into JSON: {@code size}, {@code palette} or {@code palettes},
     * {@code blocks}, {@code entities}. The host brings what older files hold up to today's names before.
     */
    public static Template read(JsonObject o) {
        int[] size = ints(o.getAsJsonArray("size"));
        List<JsonArray> palettes = new ArrayList<JsonArray>();
        if (o.has("palettes")) {
            for (JsonElement e : o.getAsJsonArray("palettes")) {
                palettes.add(e.getAsJsonArray());
            }
        } else if (o.has("palette")) {
            palettes.add(o.getAsJsonArray("palette"));
        }
        List<List<Block>> all = new ArrayList<List<Block>>();
        for (JsonArray palette : palettes) {
            List<State> states = new ArrayList<State>();
            for (JsonElement e : palette) {
                states.add(State.read(e));
            }
            List<Block> blocks = new ArrayList<Block>();
            for (JsonElement e : o.getAsJsonArray("blocks")) {
                JsonObject b = e.getAsJsonObject();
                int[] p = ints(b.getAsJsonArray("pos"));
                int state = b.get("state").getAsInt();
                JsonObject tag = b.has("nbt") ? b.getAsJsonObject("nbt") : null;
                blocks.add(new Block(new Pos(p[0], p[1], p[2]), state < states.size() ? states.get(state) : State.AIR, tag));
            }
            all.add(blocks);
        }
        List<Entity> entities = new ArrayList<Entity>();
        if (o.has("entities")) {
            for (JsonElement e : o.getAsJsonArray("entities")) {
                JsonObject b = e.getAsJsonObject();
                JsonArray p = b.getAsJsonArray("pos");
                int[] q = ints(b.getAsJsonArray("blockPos"));
                if (b.has("nbt")) {
                    entities.add(new Entity(p.get(0).getAsDouble(), p.get(1).getAsDouble(), p.get(2).getAsDouble(), new Pos(q[0], q[1], q[2]),
                            b.getAsJsonObject("nbt")));
                }
            }
        }
        return new Template(size[0], size[1], size[2], all, entities);
    }

    private static int[] ints(JsonArray list) {
        return new int[] {list.get(0).getAsInt(), list.get(1).getAsInt(), list.get(2).getAsInt()};
    }

    /** The order blocks are put in: full ones, others, then those with something inside; each from the ground up. */
    private static List<Block> sorted(List<Block> blocks) {
        List<List<Block>> kinds = new ArrayList<List<Block>>();
        for (int i = 0; i < 3; i++) {
            kinds.add(new ArrayList<Block>());
        }
        for (Block b : blocks) {
            boolean full = b.state.fullCollision() && !b.state.block.endsWith("shulker_box");
            kinds.get(b.tag != null ? 2 : full ? 0 : 1).add(b);
        }
        List<Block> out = new ArrayList<Block>(blocks.size());
        for (List<Block> kind : kinds) {
            Collections.sort(kind, new Comparator<Block>() {
                @Override
                public int compare(Block a, Block b) {
                    return a.pos.y != b.pos.y ? Integer.compare(a.pos.y, b.pos.y) : a.pos.x != b.pos.x ? Integer.compare(a.pos.x, b.pos.x)
                            : Integer.compare(a.pos.z, b.pos.z);
                }
            });
            out.addAll(kind);
        }
        return out;
    }

    /** A tag of its own, to write into. */
    static JsonObject copy(JsonObject tag) {
        JsonObject out = new JsonObject();
        for (Map.Entry<String, JsonElement> e : tag.entrySet()) {
            out.add(e.getKey(), e.getValue().isJsonObject() ? copy(e.getValue().getAsJsonObject()) : e.getValue());
        }
        return out;
    }

    /** Writes all of one tag into another, which is changed and given back. */
    static JsonObject merge(JsonObject into, JsonObject from) {
        for (Map.Entry<String, JsonElement> e : from.entrySet()) {
            JsonElement old = into.get(e.getKey());
            if (old != null && old.isJsonObject() && e.getValue().isJsonObject()) {
                merge(old.getAsJsonObject(), e.getValue().getAsJsonObject());
            } else {
                into.add(e.getKey(), e.getValue().isJsonObject() ? copy(e.getValue().getAsJsonObject()) : e.getValue());
            }
        }
        return into;
    }
}
