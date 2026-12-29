package com.exiledradio.backportcore.worldgen.pack.gen;

import com.exiledradio.backportcore.util.ResourceIds;
import com.exiledradio.backportcore.worldgen.pack.block.State;
import com.exiledradio.backportcore.worldgen.pack.density.Fn;
import com.exiledradio.backportcore.worldgen.pack.density.Fns;
import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * A file of {@code worldgen/noise_settings}. The forms of 1.18 to 26.3 are turned into today's first: the default block
 * and the ore veins become surface rules, the aquifers' noises move out of the router.
 */
public final class Settings {
    /** Temperature, vegetation, continents, erosion, depth, ridges. */
    public final Fn[] climate = new Fn[6];
    public final Fn density;
    public final Fn surfaceLevel;
    /** Barrier, floodedness, spread, lava, exclusion, surface level; or null without aquifers. */
    public final Fn[] aquifers;
    public final JsonElement rule;
    public final State fluid;
    public final int minY;
    public final int height;
    public final int seaLevel;
    public final boolean legacy;
    public final boolean noMobs;
    /** Whether the file is in the form of before 26.3. */
    public final boolean old;
    /** Where the world's spawn may be: for each choice, density functions and their ranges. */
    public final List<Map<Fn, float[]>> spawn = new ArrayList<Map<Fn, float[]>>();
    public final Fns fns;

    public static Settings read(JsonElement json, PackData data) {
        if (json.isJsonPrimitive()) {
            String id = json.getAsString();
            json = data.json("noise_settings", ResourceIds.full(id));
            if (json == null) {
                throw new IllegalArgumentException("no such noise settings: " + id);
            }
        }
        return new Settings(json.getAsJsonObject(), data);
    }

    private Settings(JsonObject o, PackData data) {
        JsonObject noise = o.getAsJsonObject("noise");
        int cellXz = (noise.has("size_horizontal") ? noise.get("size_horizontal").getAsInt() : 1) * 4;
        int cellY = (noise.has("size_vertical") ? noise.get("size_vertical").getAsInt() : 2) * 4;
        this.fns = new Fns(data, cellXz, cellY);
        this.minY = noise.has("min_y") ? noise.get("min_y").getAsInt() : 0;
        this.height = noise.get("height").getAsInt();
        this.seaLevel = o.get("sea_level").getAsInt();
        this.legacy = o.has("legacy_random_source") && o.get("legacy_random_source").getAsBoolean();
        this.noMobs = o.has("disable_mob_generation") && o.get("disable_mob_generation").getAsBoolean();
        this.fluid = State.read(o.get("default_fluid"));
        JsonObject router = o.getAsJsonObject("noise_router");
        if (router == null) {
            throw new IllegalArgumentException("noise settings of before 1.18.2, without a noise_router");
        }
        this.old = !router.has("chunk_surface_level");
        String[] names = {"temperature", "vegetation", "continents", "erosion", "depth", "ridges"};
        for (int i = 0; i < 6; i++) {
            this.climate[i] = this.fns.read(router.get(names[i]));
        }
        // Before 26.3 the game itself added what structures do to the ground; now the function asks for it.
        JsonElement density = router.get("final_density");
        this.density = this.fns.read(this.old ? make("{'type':'add','left':@,'right':{'type':'beardifier'}}", density) : density);
        if (!this.old) {
            this.surfaceLevel = this.fns.read(router.get("chunk_surface_level"));
            JsonObject a = o.getAsJsonObject("aquifers");
            this.aquifers = a == null ? null : this.read(a, "barrier", "fluid_level_floodedness", "fluid_level_spread", "lava", "exclusion", "surface_level");
            // 26.3 still named the block under every rule.
            this.rule = o.has("default_block") ? sequence(o.get("material_rule"), block(o.get("default_block"))) : o.get("material_rule");
        } else {
            JsonElement level = router.get("preliminary_surface_level");
            if (level == null) {
                level = make("{'type':'find_top_surface','cell_height':" + cellY + ",'lower_bound':" + this.minY + ",'upper_bound':" + (this.minY + this.height)
                        + ",'density':{'type':'add','argument1':-0.390625,'argument2':@}}", router.get("initial_density_without_jaggedness"));
            }
            this.surfaceLevel = this.fns.read(make("{'type':'upscale','input':@,'x':{'cell_size':16,'mode':'interpolate_linear'},"
                    + "'y':{'cell_size':1,'mode':'interpolate_linear'},'z':{'cell_size':16,'mode':'interpolate_linear'}}", level));
            if (o.has("aquifers_enabled") && o.get("aquifers_enabled").getAsBoolean()) {
                router.add("surface_level", level);
                router.add("exclusion", make("{'type':'min','left':{'type':'sub','left':-0.225,'right':@},'right':{'type':'max','left':"
                        + "{'type':'sub','left':@,'right':0.9},'right':0.0}}", router.get("erosion"), router.get("depth")));
                this.aquifers = this.read(router, "barrier", "fluid_level_floodedness", "fluid_level_spread", "lava", "exclusion", "surface_level");
            } else {
                this.aquifers = null;
            }
            JsonElement rule = sequence(o.get("surface_rule"), block(o.get("default_block")));
            if (o.has("ore_veins_enabled") && o.get("ore_veins_enabled").getAsBoolean()) {
                rule = sequence(vein(router, false), vein(router, true), rule);
            }
            this.rule = rule;
        }
        this.readSpawn(o.get("spawn_target"), router);
    }

    private Fn[] read(JsonObject o, String... names) {
        Fn[] out = new Fn[names.length];
        for (int i = 0; i < out.length; i++) {
            out[i] = this.fns.read(o.get(names[i]));
        }
        return out;
    }

    private static final String[] OLD_AXES = {"temperature", "humidity", "continentalness", "erosion", "depth", "weirdness"};

    private void readSpawn(JsonElement list, JsonObject router) {
        if (list == null) {
            return;
        }
        for (JsonElement e : list.getAsJsonArray()) {
            Map<Fn, float[]> point = new LinkedHashMap<Fn, float[]>();
            JsonObject o = e.getAsJsonObject();
            if (o.has("continentalness")) {
                for (int i = 0; i < 6; i++) {
                    point.put(this.climate[i], range(o.get(OLD_AXES[i])));
                }
            } else {
                for (Map.Entry<String, JsonElement> f : o.entrySet()) {
                    point.put(this.fns.named(ResourceIds.full(f.getKey())), range(f.getValue()));
                }
            }
            this.spawn.add(point);
        }
    }

    private static float[] range(JsonElement json) {
        if (json.isJsonArray()) {
            return new float[] {json.getAsJsonArray().get(0).getAsFloat(), json.getAsJsonArray().get(1).getAsFloat()};
        }
        if (json.isJsonObject()) {
            return new float[] {json.getAsJsonObject().get("min").getAsFloat(), json.getAsJsonObject().get("max").getAsFloat()};
        }
        return new float[] {json.getAsFloat(), json.getAsFloat()};
    }

    /** Reads a piece of JSON with each {@code @} replaced. */
    private static JsonElement make(String text, JsonElement... parts) {
        StringBuilder out = new StringBuilder();
        int at = 0;
        for (int i = 0; i < text.length(); i++) {
            char c = text.charAt(i);
            if (c == '@') {
                out.append(parts[at++]);
            } else {
                out.append(c == '\'' ? '"' : c);
            }
        }
        return new JsonParser().parse(out.toString());
    }

    private static JsonElement sequence(JsonElement... rules) {
        JsonArray list = new JsonArray();
        for (JsonElement r : rules) {
            if (r != null) {
                list.add(r);
            }
        }
        JsonObject o = new JsonObject();
        o.addProperty("type", "minecraft:sequence");
        o.add("sequence", list);
        return o;
    }

    private static JsonElement block(JsonElement state) {
        return make("{'type':'block','result_state':@}", state);
    }

    /** The copper or the iron vein, from the three functions the router had for both. */
    private static JsonElement vein(JsonObject router, boolean iron) {
        JsonElement toggle = router.get("vein_toggle");
        int low = iron ? -60 : 0;
        int high = iron ? -8 : 50;
        JsonElement mask = make("{'type':'range_choice','input':@,'min_inclusive':-0.4,'max_exclusive':0.4,'when_in_range':-1.0,"
                + "'when_out_of_range':{'type':'negate','input':@}}", toggle, router.get("vein_ridged"));
        JsonElement side = iron ? make("{'type':'negate','input':@}", toggle) : toggle;
        String edge = "{'type':'add','left':{'type':'sub','left':@,'right':0.4},'right':{'type':'add','left':{'type':'mul','left':{'type':'clamp','min':0.0,"
                + "'max':20.0,'input':{'type':'min','left':{'type':'sub','left':" + high
                + ",'right':'minecraft:y'},'right':{'type':'sub','left':'minecraft:y','right':"
                + low + "}}},'right':0.01},'right':-0.2}}";
        JsonElement density = make("{'type':'range_choice','input':'minecraft:y','min_inclusive':" + low + ",'max_exclusive':" + (high + 1)
                + ",'when_in_range':{'type':'range_choice','input':@,'min_inclusive':0.0,'max_exclusive':1000000.0,"
                + "'when_in_range':{'type':'range_choice','input':"
                + edge + ",'min_inclusive':0.0,'max_exclusive':1000000.0,'when_in_range':0.7,'when_out_of_range':-1.0},'when_out_of_range':-1.0},"
                + "'when_out_of_range':-1.0}", mask, side);
        return make("{'type':'ore_vein','ore_block':'" + (iron ? "deepslate_iron_ore" : "copper_ore") + "','raw_ore_block':'"
                + (iron ? "raw_iron_block" : "raw_copper_block")
                + "','filler_block':'" + (iron ? "tuff" : "granite")
                + "','raw_ore_chance':0.02,'density':@,'richness':{'type':'add','left':{'type':'mul','left':"
                + "{'type':'clamp','min':0.4,'max':0.6,'input':{'type':'abs','input':@}},'right':1.0},'right':-0.3},"
                + "'filler_gap':{'type':'sub','left':-0.3,'right':@}}",
                density, toggle, router.get("vein_gap"));
    }
}
