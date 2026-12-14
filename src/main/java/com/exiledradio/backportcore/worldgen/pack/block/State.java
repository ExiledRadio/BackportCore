package com.exiledradio.backportcore.worldgen.pack.block;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;

import java.util.Collections;
import java.util.Map;
import java.util.TreeMap;
import java.util.concurrent.ConcurrentHashMap;

/**
 * A block state of today's game, by its name and every property. There is one object for each, so states are compared
 * with {@code ==}.
 */
public final class State {
    private static final Map<String, State> ALL = new ConcurrentHashMap<String, State>();

    public static final State AIR = of("minecraft:air");
    public static final State WATER = of("minecraft:water");
    public static final State LAVA = of("minecraft:lava");
    public static final State STONE = of("minecraft:stone");

    /** The block, with its namespace. */
    public final String block;
    public final Map<String, String> props;
    private final String text;
    public final boolean air;
    public final boolean water;
    public final boolean lava;

    private State(String block, Map<String, String> props, String text) {
        this.block = block;
        this.props = props;
        this.text = text;
        this.air = block.equals("minecraft:air") || block.equals("minecraft:cave_air") || block.equals("minecraft:void_air");
        this.water = block.equals("minecraft:water");
        this.lava = block.equals("minecraft:lava");
    }

    /** A block's own state. */
    public static State of(String block) {
        return of(block, Collections.<String, String>emptyMap());
    }

    /** A block with some properties given; the rest are the block's own. */
    public static State of(String block, Map<String, String> given) {
        String id = block.indexOf(':') < 0 ? "minecraft:" + block : block;
        Map<String, String> own = BlockTable.defaults(id);
        TreeMap<String, String> props = new TreeMap<String, String>(own);
        for (Map.Entry<String, String> e : given.entrySet()) {
            if (own.isEmpty() && !BlockTable.knows(id) || BlockTable.allows(id, e.getKey(), e.getValue())) {
                props.put(e.getKey(), e.getValue());
            }
        }
        return intern(id, props);
    }

    private static State intern(String id, TreeMap<String, String> props) {
        String text = props.isEmpty() ? id : id + props.toString().replace(", ", ",").replace('{', '[').replace('}', ']');
        State known = ALL.get(text);
        if (known == null) {
            State made = new State(id, Collections.unmodifiableMap(props), text);
            known = ALL.putIfAbsent(text, made);
            if (known == null) {
                known = made;
            }
        }
        return known;
    }

    /** Reads {@code "stone"}, {@code {"id", "properties"}} and the older {@code {"Name", "Properties"}}. */
    public static State read(JsonElement json) {
        if (json.isJsonPrimitive()) {
            return of(json.getAsString());
        }
        JsonObject o = json.getAsJsonObject();
        JsonElement name = o.has("id") ? o.get("id") : o.get("Name");
        JsonElement props = o.has("properties") ? o.get("properties") : o.get("Properties");
        if (name == null) {
            throw new IllegalArgumentException("not a block state: " + json);
        }
        Map<String, String> given = new TreeMap<String, String>();
        if (props != null) {
            for (Map.Entry<String, JsonElement> e : props.getAsJsonObject().entrySet()) {
                given.put(e.getKey(), e.getValue().getAsString());
            }
        }
        return of(name.getAsString(), given);
    }

    public State with(String property, String value) {
        if (!this.props.containsKey(property) || value.equals(this.props.get(property)) || !BlockTable.allows(this.block, property, value)) {
            return this;
        }
        TreeMap<String, String> props = new TreeMap<String, String>(this.props);
        props.put(property, value);
        return intern(this.block, props);
    }

    public String get(String property) {
        return this.props.get(property);
    }

    public boolean is(String block) {
        return this.block.equals(block);
    }

    /** Whether water or lava fills it, the block itself or water in another block. */
    public boolean wet() {
        return this.water || this.lava || "true".equals(this.props.get("waterlogged")) || BlockTable.alwaysWet(this.block);
    }

    @Override
    public String toString() {
        return this.text;
    }
}
