package com.exiledradio.backportcore.worldgen.pack.biome;

import com.exiledradio.backportcore.util.ResourceIds;
import com.exiledradio.backportcore.worldgen.pack.density.Ctx;
import com.exiledradio.backportcore.worldgen.pack.density.Fns;
import com.exiledradio.backportcore.worldgen.pack.density.Volume;
import com.exiledradio.backportcore.worldgen.pack.gen.PackData;
import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;

import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;

/**
 * Which biome is where, in steps of four blocks: {@code fixed}, {@code checkerboard}, {@code the_end},
 * {@code multi_noise} with its own list or a named one.
 */
public abstract class Source {

    /** One user's scratch space. Not for two threads at once. */
    public static final class Scratch {
        public final Ctx ctx = new Ctx();
        final ClimateTree.Memory<PackBiome> memory = new ClimateTree.Memory<PackBiome>();
        final long[] at = new long[ClimateTree.AXES];
    }

    /** Every biome it can give, in the order features are sorted by. */
    public final Set<PackBiome> biomes = new LinkedHashSet<PackBiome>();

    public abstract PackBiome at(Climate climate, Scratch s, int quartX, int quartY, int quartZ);

    /** A chunk's biomes in x, z, y order. */
    public PackBiome[] chunk(Climate climate, Scratch s, int chunkX, int chunkZ, int minQuartY, int quarts) {
        PackBiome[] out = new PackBiome[16 * quarts];
        int i = 0;
        for (int x = 0; x < 4; x++) {
            for (int z = 0; z < 4; z++) {
                for (int y = 0; y < quarts; y++) {
                    out[i++] = this.at(climate, s, (chunkX << 2) + x, minQuartY + y, (chunkZ << 2) + z);
                }
            }
        }
        return out;
    }

    /** The only biome, where the source is made for one; else null. */
    public PackBiome fixed() {
        return null;
    }

    static final class Noisy extends Source {
        private final ClimateTree<PackBiome> tree;

        Noisy(List<ClimateTree.Entry<PackBiome>> entries) {
            for (ClimateTree.Entry<PackBiome> e : entries) {
                this.biomes.add(e.value);
            }
            this.tree = new ClimateTree<PackBiome>(entries);
        }

        @Override
        public PackBiome at(Climate climate, Scratch s, int x, int y, int z) {
            s.memory.forget();
            climate.at(s.ctx, x << 2, y << 2, z << 2, s.at);
            return this.tree.find(s.at, s.memory);
        }

        /** The whole chunk's climate is worked out at once, as today's is. */
        @Override
        public PackBiome[] chunk(Climate climate, Scratch s, int chunkX, int chunkZ, int minQuartY, int quarts) {
            Volume v = new Volume(4, quarts, 4, chunkX << 4, minQuartY << 2, chunkZ << 4, 4, 4, 4);
            float[][] all = climate.fill(s.ctx, v);
            PackBiome[] out = new PackBiome[v.size];
            s.at[6] = 0L;
            // Between equally near biomes the one found before wins, so today's order matters. Today's game also brings
            // the last biome of whatever chunk its thread did before; here a chunk is always the same.
            s.memory.forget();
            for (int from = 0; from < quarts; from += 4) {
                for (int x = 0; x < 4; x++) {
                    for (int y = from; y < from + 4 && y < quarts; y++) {
                        for (int z = 0; z < 4; z++) {
                            int i = v.index(x, y, z);
                            for (int a = 0; a < 6; a++) {
                                s.at[a] = Climate.quantize(all[a][i]);
                            }
                            out[i] = this.tree.find(s.at, s.memory);
                        }
                    }
                }
            }
            return out;
        }
    }

    static final class Fixed extends Source {
        private final PackBiome biome;

        Fixed(PackBiome biome) {
            this.biome = biome;
            this.biomes.add(biome);
        }

        @Override
        public PackBiome fixed() {
            return this.biome;
        }

        @Override
        public PackBiome at(Climate climate, Scratch s, int x, int y, int z) {
            return this.biome;
        }
    }

    static final class Checkers extends Source {
        private final List<PackBiome> list;
        private final int shift;

        Checkers(List<PackBiome> list, int scale) {
            this.list = list;
            this.shift = scale + 2;
            this.biomes.addAll(list);
        }

        @Override
        public PackBiome at(Climate climate, Scratch s, int x, int y, int z) {
            return this.list.get(Math.floorMod((x >> this.shift) + (z >> this.shift), this.list.size()));
        }
    }

    static final class End extends Source {
        private final PackBiome[] of = new PackBiome[5];

        End(BiomeSet set) {
            String[] names = {"the_end", "end_highlands", "end_midlands", "small_end_islands", "end_barrens"};
            for (int i = 0; i < 5; i++) {
                this.of[i] = set.get("minecraft:" + names[i]);
                this.biomes.add(this.of[i]);
            }
        }

        @Override
        public PackBiome at(Climate climate, Scratch s, int x, int y, int z) {
            int cx = x >> 2;
            int cz = z >> 2;
            if ((long) cx * (long) cx + (long) cz * (long) cz <= 4096L) {
                return this.of[0];
            }
            double h = (double) climate.at(Climate.EROSION, s.ctx, (cx * 2 + 1) * 8, y << 2, (cz * 2 + 1) * 8);
            return h > 0.25D ? this.of[1] : h >= -0.0625D ? this.of[2] : h < -0.21875D ? this.of[3] : this.of[4];
        }
    }

    public static Source read(JsonObject json, BiomeSet set, PackData data) {
        String type = ResourceIds.full(json.get("type").getAsString());
        if (type.equals("minecraft:fixed")) {
            return new Fixed(set.get(json.get("biome").getAsString()));
        }
        if (type.equals("minecraft:checkerboard")) {
            List<PackBiome> list = new ArrayList<PackBiome>();
            for (String id : set.tags.list(json.get("biomes"))) {
                list.add(set.get(id));
            }
            return new Checkers(list, json.has("scale") ? json.get("scale").getAsInt() : 2);
        }
        if (type.equals("minecraft:the_end")) {
            return new End(set);
        }
        if (type.equals("minecraft:vanilla_layered")) {
            return new Noisy(overworld(set));
        }
        if (type.equals("minecraft:multi_noise")) {
            if (json.has("biomes")) {
                List<ClimateTree.Entry<PackBiome>> out = new ArrayList<ClimateTree.Entry<PackBiome>>();
                JsonArray list = json.getAsJsonArray("biomes");
                for (JsonElement e : list) {
                    JsonObject o = e.getAsJsonObject();
                    out.add(new ClimateTree.Entry<PackBiome>(box(o.getAsJsonObject("parameters")), set.get(o.get("biome").getAsString())));
                }
                return new Noisy(out);
            }
            return new Noisy(preset(json.get("preset"), set, data));
        }
        throw new IllegalArgumentException("no such biome source: " + type);
    }

    private static List<ClimateTree.Entry<PackBiome>> preset(JsonElement json, BiomeSet set, PackData data) {
        String id = null;
        if (json.isJsonPrimitive()) {
            id = ResourceIds.full(json.getAsString());
            JsonElement file = data.json("multi_noise_biome_source_parameter_list", id);
            if (file != null) {
                json = file;
            }
        }
        if (json.isJsonObject()) {
            id = ResourceIds.full(json.getAsJsonObject().get("preset").getAsString());
        }
        if ("minecraft:overworld".equals(id)) {
            return overworld(set);
        }
        if ("minecraft:nether".equals(id)) {
            List<ClimateTree.Entry<PackBiome>> out = new ArrayList<ClimateTree.Entry<PackBiome>>();
            out.add(nether(set, "nether_wastes", 0L, 0L, 0L));
            out.add(nether(set, "soul_sand_valley", 0L, -5000L, 0L));
            out.add(nether(set, "crimson_forest", 4000L, 0L, 0L));
            out.add(nether(set, "warped_forest", 0L, 5000L, 3750L));
            out.add(nether(set, "basalt_deltas", -5000L, 0L, 1750L));
            return out;
        }
        throw new IllegalArgumentException("Unknown preset: " + id);
    }

    private static ClimateTree.Entry<PackBiome> nether(BiomeSet set, String name, long heat, long wet, long offset) {
        return new ClimateTree.Entry<PackBiome>(new long[] {heat, heat, wet, wet, 0L, 0L, 0L, 0L, 0L, 0L, 0L, 0L, offset, offset},
                set.get("minecraft:" + name));
    }

    /**
     * {@code overworld_climates.txt}: the biomes, then the ranges, then a line an entry: its biome and six ranges by
     * their number, and the offset.
     */
    private static List<ClimateTree.Entry<PackBiome>> overworld(BiomeSet set) {
        List<ClimateTree.Entry<PackBiome>> out = new ArrayList<ClimateTree.Entry<PackBiome>>();
        try (InputStream in = Source.class.getResourceAsStream("/assets/backportcore/worldgen/overworld_climates.txt")) {
            BufferedReader r = new BufferedReader(new InputStreamReader(in, StandardCharsets.UTF_8));
            String[] names = r.readLine().trim().split(" ");
            String[] ranges = r.readLine().trim().split(" ");
            for (String line = r.readLine(); line != null; line = r.readLine()) {
                String[] p = line.trim().split(" ");
                long[] box = new long[ClimateTree.AXES * 2];
                for (int i = 0; i < 6; i++) {
                    String[] range = ranges[Integer.parseInt(p[i + 1])].split(":");
                    box[i * 2] = Long.parseLong(range[0]);
                    box[i * 2 + 1] = Long.parseLong(range[1]);
                }
                box[12] = box[13] = Long.parseLong(p[7]);
                out.add(new ClimateTree.Entry<PackBiome>(box, set.get(names[Integer.parseInt(p[0])])));
            }
        } catch (IOException e) {
            throw new IllegalStateException("the overworld's climates can't be read", e);
        }
        return out;
    }

    private static long[] box(JsonObject o) {
        String[] names = {"temperature", "humidity", "continentalness", "erosion", "depth", "weirdness"};
        long[] out = new long[ClimateTree.AXES * 2];
        for (int i = 0; i < 6; i++) {
            JsonElement e = o.get(names[i]);
            if (e == null) {
                // 1.16 and 1.17 had no such axis: any value will do.
                out[i * 2] = -20000L;
                out[i * 2 + 1] = 20000L;
                continue;
            }
            JsonElement low = e;
            JsonElement high = e;
            if (e.isJsonArray()) {
                low = e.getAsJsonArray().get(0);
                high = e.getAsJsonArray().get(e.getAsJsonArray().size() - 1);
            } else if (e.isJsonObject()) {
                low = e.getAsJsonObject().get("min");
                high = e.getAsJsonObject().get("max");
            }
            out[i * 2] = Climate.quantize(low.getAsFloat());
            out[i * 2 + 1] = Climate.quantize(high.getAsFloat());
        }
        out[12] = out[13] = Climate.quantize(o.has("offset") ? o.get("offset").getAsFloat() : 0.0F);
        return out;
    }
}
