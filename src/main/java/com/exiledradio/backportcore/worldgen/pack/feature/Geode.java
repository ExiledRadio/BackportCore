package com.exiledradio.backportcore.worldgen.pack.feature;

import com.exiledradio.backportcore.worldgen.pack.block.BlockSet;
import com.exiledradio.backportcore.worldgen.pack.block.Dir;
import com.exiledradio.backportcore.worldgen.pack.block.Pos;
import com.exiledradio.backportcore.worldgen.pack.block.State;
import com.exiledradio.backportcore.worldgen.pack.gen.Numbers;
import com.exiledradio.backportcore.worldgen.pack.noise.Noise;
import com.exiledradio.backportcore.worldgen.pack.noise.Octaves;
import com.exiledradio.backportcore.worldgen.pack.noise.Rng;
import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonPrimitive;
import java.util.ArrayList;
import java.util.List;

/** A ball of layers around a hollow, cracked open on one side more often than not. */
final class Geode extends Feature {
    private final Chooser filling;
    private final Chooser inner;
    private final Chooser other;
    private final Chooser middle;
    private final Chooser outer;
    private final List<State> buds = new ArrayList<State>();
    private final BlockSet spared;
    private final BlockSet invalid;
    private final int threshold;

    private final double fillingSize;
    private final double innerSize;
    private final double middleSize;
    private final double outerSize;
    private final double crackChance;
    private final double crackSize;
    private final int crackOffset;

    private final double budChance;
    private final double otherChance;
    private final boolean budsOnOther;
    private final Numbers.Whole wall;
    private final int wallMax;
    private final Numbers.Whole points;
    private final Numbers.Whole offset;
    private final int from;
    private final int to;
    private final double noiseScale;
    private final Octaves octaves;
    private volatile SeedNoise last;

    /** The noise of the world last asked for. */
    private static final class SeedNoise {
        final long seed;
        final Noise noise;

        SeedNoise(long seed, Noise noise) {
            this.seed = seed;
            this.noise = noise;
        }
    }

    private Geode(JsonObject o, Features f) {
        JsonObject blocks = o.getAsJsonObject("blocks");
        this.filling = Chooser.read(blocks.get("filling_provider"), f);
        this.inner = Chooser.read(blocks.get("inner_layer_provider"), f);
        this.other = Chooser.read(blocks.get("alternate_inner_layer_provider"), f);
        this.middle = Chooser.read(blocks.get("middle_layer_provider"), f);
        this.outer = Chooser.read(blocks.get("outer_layer_provider"), f);
        for (JsonElement e : blocks.getAsJsonArray("inner_placements")) {
            this.buds.add(State.read(e));
        }
        this.spared = new BlockSet(f.blocks.list(blocks.get("cannot_replace")));
        this.invalid = new BlockSet(f.blocks.list(blocks.get("invalid_blocks")));
        this.threshold = o.get("invalid_blocks_threshold").getAsInt();
        JsonObject layers = o.getAsJsonObject("layers");
        this.fillingSize = number(layers, "filling", 1.7D);
        this.innerSize = number(layers, "inner_layer", 2.2D);
        this.middleSize = number(layers, "middle_layer", 3.2D);
        this.outerSize = number(layers, "outer_layer", 4.2D);
        JsonObject crack = o.getAsJsonObject("crack");
        this.crackChance = number(crack, "generate_crack_chance", 1.0D);
        this.crackSize = number(crack, "base_crack_size", 2.0D);
        this.crackOffset = (int) number(crack, "crack_point_offset", 2.0D);
        this.budChance = number(o, "use_potential_placements_chance", 0.35D);
        this.otherChance = number(o, "use_alternate_layer0_chance", 0.0D);
        this.budsOnOther = !o.has("placements_require_layer0_alternate") || o.get("placements_require_layer0_alternate").getAsBoolean();
        JsonElement wall = o.has("outer_wall_distance") ? o.get("outer_wall_distance") : uniform(4, 5);
        this.wall = Numbers.whole(wall);
        this.wallMax = most(wall);
        this.points = Numbers.whole(o.has("distribution_points") ? o.get("distribution_points") : uniform(3, 4));
        this.offset = Numbers.whole(o.has("point_offset") ? o.get("point_offset") : uniform(1, 2));
        this.from = (int) number(o, "min_gen_offset", -16.0D);
        this.to = (int) number(o, "max_gen_offset", 16.0D);
        this.noiseScale = number(o, "noise_multiplier", 0.05D);
        JsonObject noise = new JsonObject();
        noise.addProperty("firstOctave", -4);
        JsonArray amplitudes = new JsonArray();
        amplitudes.add(new JsonPrimitive(1.0D));
        noise.add("amplitudes", amplitudes);
        this.octaves = Octaves.read(noise);
    }

    static Feature read(String type, JsonObject o, Features f) {
        return type.equals("geode") ? new Geode(o, f) : null;
    }

    private static double number(JsonObject o, String name, double or) {
        return o != null && o.has(name) ? o.get(name).getAsDouble() : or;
    }

    private static JsonObject uniform(int min, int max) {
        JsonObject o = new JsonObject();
        o.addProperty("type", "minecraft:uniform");
        o.addProperty("min_inclusive", min);
        o.addProperty("max_inclusive", max);
        return o;
    }

    /** The highest a number can come out. */
    private static int most(JsonElement json) {
        if (json.isJsonPrimitive()) {
            return json.getAsInt();
        }
        JsonObject o = json.getAsJsonObject();
        if (o.has("distribution")) {
            int out = Integer.MIN_VALUE;
            for (JsonElement e : o.getAsJsonArray("distribution")) {
                out = Math.max(out, most(e.getAsJsonObject().get("data")));
            }
            return out;
        }
        if (o.has("value")) {
            return most(o.get("value"));
        }
        if (o.has("source")) {
            return Math.min(o.get("max_inclusive").getAsInt(), most(o.get("source")));
        }
        if (o.has("max_inclusive") || o.has("max")) {
            return o.get(o.has("max_inclusive") ? "max_inclusive" : "max").getAsInt();
        }
        return (o.has("base") ? o.get("base").getAsInt() : 0) + (o.has("spread") ? o.get("spread").getAsInt() : 0);
    }

    private Noise noise(long seed) {
        SeedNoise last = this.last;
        if (last == null || last.seed != seed) {
            last = new SeedNoise(seed, this.octaves.create(new Rng.Legacy(seed)));
            this.last = last;
        }
        return last.noise;
    }

    private static double inverse(double v) {
        return 1.0D / Math.sqrt(v);
    }

    /** How near a place is to a set of points, each with something added to its distance. */
    private static double near(Pos p, Pos[] points, int[] add, double wobble) {
        double out = 0.0D;
        for (int i = 0; i < points.length; i++) {
            out += inverse(p.square(points[i]) + (double) add[i]) + wobble;
        }
        return out;
    }

    /** The points the crack runs through: straight up one side of the ball. */
    private static Pos[] crack(Pos at, int side, int out) {
        int x = side == 0 || side == 2 ? out : 0;
        int z = side == 1 || side == 2 ? out : 0;
        return new Pos[] {at.add(x, 7, z), at.add(x, 5, z), at.add(x, 1, z)};
    }

    private void put(Region r, Pos p, State s) {
        if (!this.spared.has(r.get(p))) {
            r.set(p, s);
        }
    }

    @Override
    public boolean place(Region r, Rng random, Pos at) {
        int count = this.points.pick(random);
        Noise noise = this.noise(r.seed);
        double wider = (double) count / (double) this.wallMax;
        double air = inverse(this.fillingSize);
        double innermost = inverse(this.innerSize + wider);
        double crust = inverse(this.middleSize + wider);
        double shell = inverse(this.outerSize + wider);
        double opening = inverse(this.crackSize + random.nextDouble() / 2.0D + (count > 3 ? wider : 0.0D));
        boolean cracked = (double) random.nextFloat() < this.crackChance;
        Pos[] points = new Pos[count];
        int[] offsets = new int[count];
        int bad = 0;
        for (int i = 0; i < count; i++) {
            int x = this.wall.pick(random);
            int y = this.wall.pick(random);
            points[i] = at.add(x, y, this.wall.pick(random));
            State s = r.get(points[i]);
            if ((s.air || this.invalid.has(s)) && ++bad > this.threshold) {
                return false;
            }
            offsets[i] = this.offset.pick(random);
        }
        Pos[] crack = cracked ? crack(at, random.nextInt(4), count * 2 + 1) : new Pos[0];
        int[] crackOffsets = {this.crackOffset, this.crackOffset, this.crackOffset};
        List<Pos> places = new ArrayList<Pos>();
        for (int z = this.from; z <= this.to; z++) {
            for (int y = this.from; y <= this.to; y++) {
                for (int x = this.from; x <= this.to; x++) {
                    Pos p = at.add(x, y, z);
                    double wobble = (double) noise.get((double) p.x, (double) p.y, (double) p.z) * this.noiseScale;
                    double depth = near(p, points, offsets, wobble);
                    if (depth < shell) {
                        continue;
                    }
                    if (cracked && depth < air && near(p, crack, crackOffsets, wobble) >= opening) {
                        this.open(r, p);
                    } else if (depth >= air) {
                        this.put(r, p, this.filling.get(r, random, p));
                    } else if (depth >= innermost) {
                        this.line(r, random, p, places);
                    } else {
                        this.put(r, p, (depth >= crust ? this.middle : this.outer).get(r, random, p));
                    }
                }
            }
        }
        for (Pos p : places) {
            this.bud(r, random, p);
        }
        return true;
    }

    private void open(Region r, Pos p) {
        this.put(r, p, State.AIR);
        for (int dir = 0; dir < 6; dir++) {
            Pos side = p.to(dir);
            if (!r.get(side).dry() && r.canWrite(side.x, side.z)) {
                r.flow(side);
            }
        }
    }

    /** The innermost layer, some of which grows what the geode is for. */
    private void line(Region r, Rng random, Pos p, List<Pos> places) {
        boolean other = (double) random.nextFloat() < this.otherChance;
        this.put(r, p, (other ? this.other : this.inner).get(r, random, p));
        if ((!this.budsOnOther || other) && (double) random.nextFloat() < this.budChance) {
            places.add(p);
        }
    }

    private void bud(Region r, Rng random, Pos p) {
        State bud = Chooser.pick(this.buds, random);
        // What only faces four ways, as ladders do, stays as it is.
        boolean turns = "up".equals(bud.with("facing", "up").get("facing"));
        for (int dir = 0; dir < 6; dir++) {
            Pos out = p.to(dir);
            State there = r.get(out);
            State s = (turns ? bud.with("facing", Dir.name(dir)) : bud).with("waterlogged", String.valueOf(there.source()));
            if (there.air || there.water && there.fluidAmount == 8) {
                this.put(r, out, s);
                return;
            }
        }
    }
}
