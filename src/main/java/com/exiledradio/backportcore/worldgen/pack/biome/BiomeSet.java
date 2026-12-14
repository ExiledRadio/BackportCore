package com.exiledradio.backportcore.worldgen.pack.biome;

import com.exiledradio.backportcore.worldgen.pack.density.Fns;
import com.exiledradio.backportcore.worldgen.pack.gen.PackData;
import com.exiledradio.backportcore.worldgen.pack.gen.Tags;
import com.google.gson.JsonElement;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/** The biomes of a world's packs, read when first asked for. */
public final class BiomeSet {
    private final PackData data;
    public final Tags tags;
    private final Map<String, PackBiome> known = new HashMap<String, PackBiome>();
    private final List<PackBiome> list = new ArrayList<PackBiome>();

    public BiomeSet(PackData data) {
        this.data = data;
        this.tags = new Tags(data, "worldgen/biome");
    }

    public synchronized PackBiome get(String name) {
        String id = Fns.id(name);
        PackBiome b = this.known.get(id);
        if (b == null) {
            JsonElement json = this.data.json("biome", id);
            if (json == null) {
                throw new IllegalArgumentException("no such biome: " + id);
            }
            b = new PackBiome(id, json.getAsJsonObject(), this.list.size());
            this.known.put(id, b);
            this.list.add(b);
        }
        return b;
    }

    public synchronized List<PackBiome> all() {
        return new ArrayList<PackBiome>(this.list);
    }
}
