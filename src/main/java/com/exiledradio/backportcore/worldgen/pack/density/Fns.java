package com.exiledradio.backportcore.worldgen.pack.density;

import com.exiledradio.backportcore.util.ResourceIds;
import com.exiledradio.backportcore.worldgen.pack.noise.Octaves;
import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonPrimitive;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;

/**
 * Reads density functions as packs write them, in today's form and in those of 1.18.2 to 26.2. Two functions that are
 * written the same become one object, which is what lets their caches be shared.
 */
public final class Fns {

    /** Where the files are. */
    public interface Files {
        /** @return the file of {@code worldgen/<folder>}, or null */
        JsonElement json(String folder, String id);
    }

    private final Files files;
    private final int cellXz;
    private final int cellY;
    private final Map<String, Fn> made = new HashMap<String, Fn>();
    private final Map<Fn, Integer> numbers = new IdentityHashMap<Fn, Integer>();
    private final Map<String, Fn> named = new HashMap<String, Fn>();
    private final Map<String, Octaves> noises = new HashMap<String, Octaves>();

    /** @param cellXz,cellY how wide and high the cells of an older pack's {@code interpolated} are */
    public Fns(Files files, int cellXz, int cellY) {
        this.files = files;
        this.cellXz = cellXz;
        this.cellY = cellY;
    }

    public synchronized Fn named(String id) {
        Fn f = this.named.get(id);
        if (f == null) {
            JsonElement json = this.files.json("density_function", id);
            if (json == null) {
                throw new IllegalArgumentException("no density function " + id);
            }
            try {
                f = this.read(json);
            } catch (RuntimeException e) {
                throw new IllegalArgumentException("density function " + id + ": " + e.getMessage(), e);
            }
            this.named.put(id, f);
        }
        return f;
    }

    public synchronized Octaves noise(String id) {
        Octaves noise = this.noises.get(id);
        if (noise == null) {
            JsonElement json = this.files.json("noise", id);
            if (json == null) {
                throw new IllegalArgumentException("no noise " + id);
            }
            noise = Octaves.read(json.getAsJsonObject());
            this.noises.put(id, noise);
        }
        return noise;
    }

    /** The one function like this. */
    private Fn one(String key, Fn made) {
        StringBuilder full = new StringBuilder(key);
        if (made instanceof Ops.Made) {
            for (Fn f : ((Ops.Made) made).of) {
                full.append('#').append(this.numbers.get(f));
            }
        }
        Fn known = this.made.get(full.toString());
        if (known == null) {
            known = made;
            this.made.put(full.toString(), made);
            this.numbers.put(made, this.numbers.size());
        }
        return known;
    }

    public Fn constant(float value) {
        return this.one("k" + Float.floatToIntBits(value), new Ops.Const(value));
    }

    private Fn binary(int type, Fn a, Fn b) {
        return this.one("b" + type, new Ops.Binary(type, a, b));
    }

    private Fn unary(int type, Fn in) {
        return this.one("u" + type, new Ops.Unary(type, in));
    }

    private Fn cache(Fn in) {
        return this.one("cache", new Ops.Cache(in));
    }

    private Fn slice(int axis, int at, Fn in) {
        return this.one("slice" + axis + "@" + at, new Ops.Slice(axis, at, in));
    }

    private Fn upscale(Fn in, Upscale.Axis x, Upscale.Axis y, Upscale.Axis z) {
        return this.one("up" + x.mode + ":" + x.cell + "," + y.mode + ":" + y.cell + "," + z.mode + ":" + z.cell, new Upscale(in, x, y, z));
    }

    private Fn noise(String id, double xz, double y, Fn dx, Fn dy, Fn dz) {
        return this.one("noise " + id + " " + xz + " " + y, new Gens.NoiseAt(id, this.noise(id), xz, y, dx, dy, dz));
    }

    private Fn gradient(int axis, int tiling, Anchor from, Anchor to, float fromValue, float toValue) {
        if (from.key().equals(to.key())) {
            throw new IllegalArgumentException("from_coordinate cannot be equal to to_coordinate");
        }
        return this.one("grad" + axis + "," + tiling + "," + from.key() + "," + to.key() + "," + Float.floatToIntBits(fromValue) + ","
                + Float.floatToIntBits(toValue), new Gens.Gradient(axis, tiling, from, to, fromValue, toValue));
    }

    private static int index(String[] names, String name) {
        return Arrays.asList(names).indexOf(name);
    }

    private static int choose(String[] names, String name) {
        int i = index(names, name);
        if (i < 0) {
            throw new IllegalArgumentException("not one of " + Arrays.toString(names) + ": " + name);
        }
        return i;
    }

    private static JsonElement get(JsonObject o, String... names) {
        for (String name : names) {
            if (o.has(name)) {
                return o.get(name);
            }
        }
        throw new IllegalArgumentException("no " + names[0] + " in a " + o.get("type"));
    }

    private static int axis(JsonObject o) {
        return 1 << choose(new String[]{"x", "y", "z"}, get(o, "axis").getAsString());
    }

    private Fn or(JsonObject o, String name, float value) {
        return o.has(name) ? this.read(o.get(name)) : this.constant(value);
    }

    private static double number(JsonObject o, String name, double otherwise) {
        return o.has(name) ? o.get(name).getAsDouble() : otherwise;
    }

    public synchronized Fn read(JsonElement json) {
        if (json.isJsonPrimitive()) {
            JsonPrimitive p = json.getAsJsonPrimitive();
            if (p.isNumber()) {
                return this.constant(p.getAsFloat());
            }
            String id = ResourceIds.full(p.getAsString());
            return this.one("ref " + id, new Ops.Ref(id, this));
        }
        JsonObject o = json.getAsJsonObject();
        String type = ResourceIds.full(get(o, "type").getAsString());
        type = type.startsWith("minecraft:") ? type.substring(10) : type;
        int i = index(Ops.Unary.NAMES, type);
        if (i >= 0) {
            return this.unary(i, this.read(get(o, "input", "argument")));
        }
        i = index(Ops.Binary.NAMES, type);
        if (i >= 0) {
            return this.binary(i, this.read(get(o, "left", "argument1")), this.read(get(o, "right", "argument2")));
        }
        i = index(Ops.Round.NAMES, type);
        if (i >= 0) {
            return this.one("round" + i, new Ops.Round(i, this.read(get(o, "input")), this.or(o, "multiple", 1.0F)));
        }
        i = index(Gens.Given.NAMES, type);
        if (i >= 0) {
            return this.one("given" + i, new Gens.Given(i));
        }
        i = index(Gens.Shift.NAMES, type);
        if (i >= 0) {
            String id = ResourceIds.full(get(o, "noise", "argument").getAsString());
            return this.one("shift" + i + " " + id, new Gens.Shift(i, id, this.noise(id)));
        }
        switch (type) {
            case "constant":
                return this.constant(get(o, "value", "argument").getAsFloat());
            case "noise":
                return this.noise(ResourceIds.full(get(o, "noise").getAsString()), get(o, "xz_scale").getAsDouble(), get(o, "y_scale").getAsDouble(),
                        this.or(o, "shift_x", 0.0F), this.or(o, "shift_y", 0.0F), this.or(o, "shift_z", 0.0F));
            case "end_outer_islands":
                return this.one("islands", new Gens.EndIslands());
            case "distance_to_point":
                return this.distance(o);
            case "gradient":
                return this.gradient(axis(o), o.has("tiling") ? choose(Gens.Gradient.TILING, o.get("tiling").getAsString()) : 0,
                        Anchor.read(get(o, "from_coordinate")), Anchor.read(get(o, "to_coordinate")), get(o, "from_value").getAsFloat(),
                        get(o, "to_value").getAsFloat());
            case "pow":
                return this.one("pow", new Ops.Pow(this.read(get(o, "base")), this.read(get(o, "exponent"))));
            case "spline": {
                List<Fn> coordinates = new ArrayList<Fn>();
                Spline.Curve curve = Spline.Curve.read(get(o, "spline"), this, coordinates);
                StringBuilder key = new StringBuilder("spline ");
                curve.key(key);
                return this.one(key.toString(), new Spline(curve, coordinates.toArray(new Fn[coordinates.size()])));
            }
            case "lerp":
                return this.one("lerp", new Ops.Lerp(this.read(get(o, "alpha")), this.read(get(o, "first")), this.read(get(o, "second"))));
            case "clamp":
                return this.clamp(o);
            case "range_choice":
                return this.choice(new float[]{get(o, "min_inclusive").getAsFloat(), get(o, "max_exclusive").getAsFloat()}, true,
                        this.read(get(o, "input")), this.read(get(o, "when_in_range")), this.read(get(o, "when_out_of_range")));
            case "interval_select":
                return this.intervals(o);
            case "cache":
                return this.cache(this.read(get(o, "input")));
            case "blend_density":
                // Blending with an older world's chunks is all this does, and this terrain has no such neighbors.
                return this.one("blend", new Blend(this.read(get(o, "input", "argument"))));
            case "upscale":
                return this.upscale(this.read(get(o, "input")), up(get(o, "x")), up(get(o, "y")), up(get(o, "z")));
            case "slice":
                return this.slice(axis(o), get(o, "coordinate").getAsInt(), this.read(get(o, "input")));
            case "find_top_surface": {
                int lower = get(o, "lower_bound").getAsInt();
                int cell = get(o, "cell_height").getAsInt();
                return this.one("top" + lower + "," + cell, new Ops.TopSurface(this.read(get(o, "density")), this.read(get(o, "upper_bound")), lower, cell));
            }
            case "domain_warp":
                return this.one("warp", new Ops.Warp(this.read(get(o, "input")), this.or(o, "offset_x", 0.0F), this.or(o, "offset_y", 0.0F),
                        this.or(o, "offset_z", 0.0F)));
            case "old_blended_noise":
                return this.oldBlended(o);
            default:
                Fn old = this.older(type, o);
                if (old == null) {
                    throw new IllegalArgumentException("unknown density function type " + type);
                }
                return old;
        }
    }

    /** One function for each interval between the thresholds. */
    private Fn intervals(JsonObject o) {
        JsonArray thresholds = get(o, "thresholds").getAsJsonArray();
        JsonArray functions = get(o, "functions").getAsJsonArray();
        if (functions.size() < 2 || thresholds.size() != functions.size() - 1) {
            throw new IllegalArgumentException("Expected " + (functions.size() - 1) + " thresholds, but got " + thresholds.size());
        }
        float[] at = new float[thresholds.size()];
        Fn[] of = new Fn[functions.size() + 1];
        of[0] = this.read(get(o, "input"));
        for (int i = 0; i < at.length; i++) {
            at[i] = thresholds.get(i).getAsFloat();
        }
        for (int i = 0; i < functions.size(); i++) {
            of[i + 1] = this.read(functions.get(i));
        }
        return this.choice(at, false, of);
    }

    /** The noise the terrain had before 1.18. */
    private Fn oldBlended(JsonObject o) {
        double xz = number(o, "xz_scale", 0.25D);
        double y = number(o, "y_scale", 0.125D);
        double xzFactor = number(o, "xz_factor", 80.0D);
        double yFactor = number(o, "y_factor", 160.0D);
        double smear = number(o, "smear_scale_multiplier", 8.0D);
        return this.one("old " + xz + "," + y + "," + xzFactor + "," + yFactor + "," + smear, new Gens.OldTerrain(xz, y, xzFactor, yFactor, smear));
    }

    /** Between two values, which have to be in order. */
    private Fn clamp(JsonObject o) {
        float min = get(o, "min").getAsFloat();
        float max = get(o, "max").getAsFloat();
        if (max < min) {
            throw new IllegalArgumentException("min (" + min + ") must be less than or equal to max (" + max + ")");
        }
        return this.one("clamp" + Float.floatToIntBits(min) + "," + Float.floatToIntBits(max), new Ops.Clamp(this.read(get(o, "input")), min, max));
    }

    /** How far from one point. */
    private Fn distance(JsonObject o) {
        JsonArray p = get(o, "point").getAsJsonArray();
        int metric = choose(Gens.Distance.METRICS, get(o, "metric").getAsString());
        int x = p.get(0).getAsInt();
        int y = p.get(1).getAsInt();
        int z = p.get(2).getAsInt();
        return this.one("dist" + metric + "," + x + "," + y + "," + z, new Gens.Distance(x, y, z, metric));
    }

    private Fn choice(float[] at, boolean range, Fn... of) {
        StringBuilder key = new StringBuilder(range ? "range" : "choose");
        for (float f : at) {
            key.append(' ').append(Float.floatToIntBits(f));
        }
        return this.one(key.toString(), new Ops.Choice(at, range, of));
    }

    private static Upscale.Axis up(JsonElement json) {
        JsonObject o = json.getAsJsonObject();
        int cell = get(o, "cell_size").getAsInt();
        if (cell < 1 || cell > 64) {
            throw new IllegalArgumentException("a cell of " + cell);
        }
        return Upscale.Axis.of(choose(Upscale.MODES, get(o, "mode").getAsString()), cell);
    }

    /** The types 26.3 did away with, made of those it put in their place. */
    private Fn older(String type, JsonObject o) {
        switch (type) {
            case "interpolated": {
                // 26.3 gave the cells their size here, versions before it in the noise settings.
                Upscale.Axis xz = Upscale.Axis.of(Upscale.LINEAR, (int) number(o, "cell_size_xz", (double) this.cellXz));
                Upscale.Axis y = Upscale.Axis.of(Upscale.LINEAR, (int) number(o, "cell_size_y", (double) this.cellY));
                return this.upscale(this.read(get(o, "input", "argument")), xz, y, xz);
            }
            case "flat_cache": {
                Upscale.Axis quart = Upscale.Axis.of(Upscale.NEAREST, 4);
                return this.cache(this.upscale(this.slice(Fn.Y, 0, this.read(get(o, "argument"))), quart, Upscale.Axis.of(Upscale.NEAREST, 1), quart));
            }
            case "cache_2d":
            case "cache_once":
            case "cache_all_in_cell":
                return this.cache(this.read(get(o, "argument")));
            case "invert":
                return this.unary(6, this.read(get(o, "argument")));
            case "shifted_noise":
                return this.noise(ResourceIds.full(get(o, "noise").getAsString()), get(o, "xz_scale").getAsDouble(), get(o, "y_scale").getAsDouble(),
                        this.read(get(o, "shift_x")), this.read(get(o, "shift_y")), this.read(get(o, "shift_z")));
            case "y_clamped_gradient": {
                Anchor from = Anchor.read(get(o, "from_y"));
                Anchor to = Anchor.read(get(o, "to_y"));
                float value = get(o, "from_value").getAsFloat();
                return from.key().equals(to.key()) ? this.constant(value) : this.gradient(Fn.Y, 0, from, to, value, get(o, "to_value").getAsFloat());
            }
            case "weird_scaled_sampler": {
                boolean three = "type_1".equals(get(o, "rarity_value_mapper").getAsString());
                float[] at = three ? new float[]{-0.5F, 0.0F, 0.5F} : new float[]{-0.75F, -0.5F, 0.5F, 0.75F};
                double[] wide = three ? new double[]{0.75D, 1.0D, 1.5D, 2.0D} : new double[]{0.5D, 0.75D, 1.0D, 2.0D, 3.0D};
                Fn zero = this.constant(0.0F);
                Fn[] of = new Fn[wide.length + 1];
                of[0] = this.read(get(o, "input"));
                for (int i = 0; i < wide.length; i++) {
                    of[i + 1] = this.binary(2, this.noise(ResourceIds.full(get(o, "noise").getAsString()), 1.0D / wide[i], 1.0D / wide[i], zero, zero, zero),
                            this.constant((float) wide[i]));
                }
                return this.unary(0, this.choice(at, false, of));
            }
            case "end_islands": {
                Fn near = this.one("dist0,0,0,0", new Gens.Distance(0, 0, 0, 0));
                Fn main = this.one("clamp" + Float.floatToIntBits(-100.0F) + "," + Float.floatToIntBits(80.0F),
                        new Ops.Clamp(this.binary(1, this.constant(100.0F), near), -100.0F, 80.0F));
                return this.cache(this.binary(5, this.slice(Fn.Y, 0, this.binary(2, this.binary(1, main, this.constant(8.0F)),
                        this.constant(0.0078125F))), this.one("islands", new Gens.EndIslands())));
            }
            default:
                return null;
        }
    }

    /** {@code blend_density}: the function itself, where there is nothing to blend with. */
    private static final class Blend extends Ops.Made {
        Blend(Fn in) {
            super(in);
        }

        @Override
        Fn with(Fn[] of) {
            return new Blend(of[0]);
        }

        @Override
        Range findRange() {
            return this.of[0].range();
        }

        @Override
        Sampler compile(Compiler c) {
            return c.compile(this.of[0]);
        }
    }
}
