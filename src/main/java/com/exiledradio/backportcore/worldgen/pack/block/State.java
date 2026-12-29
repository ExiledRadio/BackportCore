package com.exiledradio.backportcore.worldgen.pack.block;

import com.exiledradio.backportcore.util.ResourceIds;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;

import java.util.Arrays;
import java.util.Collections;
import java.util.HashMap;
import java.util.Map;
import java.util.TreeMap;
import java.util.concurrent.ConcurrentHashMap;

/**
 * A block state of today's game, by its name and every property. There is one object for each, so states are compared
 * with {@code ==}.
 */
public final class State {
    private static final Map<String, Integer> BLOCKS = new HashMap<String, Integer>();
    private static final Map<String, State> ALL = new ConcurrentHashMap<String, State>();

    /** The namespace of blocks of the game this runs in that today's has no name for. */
    public static final String FOREIGN = "1.12.2:";

    /** Says how a {@link #foreign} block behaves, as {@code block_facts.txt} writes it. */
    public interface Foreign {
        long facts(String text);
    }

    private static volatile Foreign foreign;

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
    /** The block's number, the same for all its states. */
    final int number;
    private final long facts;
    /** What it needs to stand on: a word {@code Survival} knows. */
    public final String ground;
    /** The fluid in it: {@code minecraft:water}, {@code minecraft:lava} or {@code minecraft:empty}; flowing or not. */
    public final String fluid;
    /** Of eight; a source has all eight. */
    public final int fluidAmount;
    private final boolean source;

    private State(String block, Map<String, String> props, String text) {
        this.block = block;
        this.props = props;
        this.text = text;
        this.air = block.equals("minecraft:air") || block.equals("minecraft:cave_air") || block.equals("minecraft:void_air");
        this.water = block.equals("minecraft:water");
        this.lava = block.equals("minecraft:lava");
        this.facts = block.startsWith(FOREIGN) ? foreignFacts(text) : BlockFacts.of(block, props);
        this.ground = BlockFacts.ground(block);
        if (this.water || this.lava) {
            int level = Integer.parseInt(props.get("level"));
            this.fluid = block;
            this.source = level == 0;
            this.fluidAmount = level == 0 || level >= 8 ? 8 : 8 - level;
        } else {
            boolean wet = this.wet();
            this.fluid = wet ? "minecraft:water" : "minecraft:empty";
            this.fluidAmount = wet ? 8 : 0;
            this.source = wet;
        }
        synchronized (BLOCKS) {
            Integer number = BLOCKS.get(block);
            if (number == null) {
                number = BLOCKS.size();
                BLOCKS.put(block, number);
            }
            this.number = number;
        }
    }

    /** A block's own state. */
    public static State of(String block) {
        return of(block, Collections.<String, String>emptyMap());
    }

    /** A block with some properties given; the rest are the block's own. */
    public static State of(String block, Map<String, String> given) {
        String id = ResourceIds.full(block);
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

    public static void foreigners(Foreign who) {
        foreign = who;
    }

    private static long foreignFacts(String text) {
        Foreign who = foreign;
        return who == null ? BlockFacts.of(text, Collections.<String, String>emptyMap()) : who.facts(text);
    }

    /** @param text {@link #FOREIGN} and whatever tells the block from others */
    public static State foreign(String text) {
        State known = ALL.get(text);
        if (known == null) {
            State made = new State(text, Collections.<String, String>emptyMap(), text);
            known = ALL.putIfAbsent(text, made);
            if (known == null) {
                known = made;
            }
        }
        return known;
    }

    /** Reads what {@link #toString} wrote. */
    public static State parse(String text) {
        State known = ALL.get(text);
        if (known == null && text.startsWith(FOREIGN)) {
            return foreign(text);
        }
        int open = text.indexOf('[');
        if (known != null || open < 0) {
            return known != null ? known : of(text);
        }
        Map<String, String> props = new TreeMap<String, String>();
        for (String part : text.substring(open + 1, text.length() - 1).split(",")) {
            int eq = part.indexOf('=');
            props.put(part.substring(0, eq), part.substring(eq + 1));
        }
        return of(text.substring(0, open), props);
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

    /** What {@link #with} answered before: property, value and state in turn. Replaced, never changed. */
    private volatile Object[] changed = new Object[0];
    private static final int MOST_CHANGED = 3 * 48;

    public State with(String property, String value) {
        Object[] known = this.changed;
        for (int i = 0; i < known.length; i += 3) {
            if (property.equals(known[i]) && value.equals(known[i + 1])) {
                return (State) known[i + 2];
            }
        }
        State out = this.changed(property, value);
        if (known.length < MOST_CHANGED) {
            Object[] more = Arrays.copyOf(known, known.length + 3);
            more[known.length] = property;
            more[known.length + 1] = value;
            more[known.length + 2] = out;
            this.changed = more;
        }
        return out;
    }

    private State changed(String property, String value) {
        if (!this.props.containsKey(property) || value.equals(this.props.get(property)) || !BlockTable.allows(this.block, property, value)) {
            return this;
        }
        TreeMap<String, String> props = new TreeMap<String, String>(this.props);
        props.put(property, value);
        return intern(this.block, props);
    }

    private boolean fact(int bit) {
        return (this.facts >>> bit & 1L) != 0L;
    }

    public boolean solid() {
        return this.fact(1);
    }

    /** Whether a block placed there takes its place, as grass and snow let it. */
    public boolean replaceable() {
        return this.fact(2);
    }

    /** Whether it hides everything behind it. */
    public boolean opaque() {
        return this.fact(3);
    }

    /** Whether nothing can enter any part of it. */
    public boolean fullCollision() {
        return this.fact(4);
    }

    public boolean noCollision() {
        return this.fact(36);
    }

    public boolean hasTile() {
        return this.fact(5);
    }

    /** {@code side} is one of {@link Dir}'s. */
    public boolean sturdy(int side) {
        return this.fact(6 + side);
    }

    public boolean sturdyCenter(int side) {
        return this.fact(12 + side);
    }

    public boolean sturdyRigid(int side) {
        return this.fact(18 + side);
    }

    /** Whether vines and lichen hold on to a side. */
    public boolean holds(int side) {
        return this.fact(24 + side);
    }

    /** Whether one stands on a full square on top of it. */
    public boolean fullTop() {
        return this.fact(30);
    }

    public boolean someTop() {
        return this.fact(31);
    }

    public int light() {
        return (int) (this.facts >>> 32 & 15L);
    }

    public int dampening() {
        return (int) (this.facts >>> 38 & 15L);
    }

    public boolean burns() {
        return this.fact(45);
    }

    /** The height, from the block's own, of the block to look over again once the chunk is done; or 9 for none. */
    public int again() {
        int v = (int) (this.facts >>> 42 & 7L);
        return v == 0 ? 9 : v - 2;
    }

    public boolean isWater() {
        return this.fluid.equals("minecraft:water");
    }

    public boolean isLava() {
        return this.lava;
    }

    public boolean dry() {
        return this.fluidAmount == 0;
    }

    /** Whether the fluid in it is a source. */
    public boolean source() {
        return this.source;
    }

    public boolean has(String property) {
        return this.props.containsKey(property);
    }

    public int number(String property) {
        return Integer.parseInt(this.props.get(property));
    }

    public boolean yes(String property) {
        return "true".equals(this.props.get(property));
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

    /** A block with this one's properties, where it has them. */
    public State like(State other) {
        State out = this;
        for (Map.Entry<String, String> e : other.props.entrySet()) {
            out = out.with(e.getKey(), e.getValue());
        }
        return out;
    }

    @Override
    public String toString() {
        return this.text;
    }
}
