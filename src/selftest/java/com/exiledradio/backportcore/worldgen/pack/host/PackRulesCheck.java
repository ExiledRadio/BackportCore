package com.exiledradio.backportcore.worldgen.pack.host;

import com.exiledradio.backportcore.structure.JigsawPools;
import com.exiledradio.backportcore.structure.ModernTemplate;
import com.exiledradio.backportcore.worldgen.pack.biome.BiomeSet;
import com.exiledradio.backportcore.worldgen.pack.feature.Features;
import com.exiledradio.backportcore.worldgen.pack.gen.Layer;
import com.exiledradio.backportcore.worldgen.pack.gen.Layers;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import net.minecraft.util.ResourceLocation;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collection;
import java.util.Collections;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;

/** For the self-test: which biomes get a number, and names only older versions have. */
public final class PackRulesCheck {
    private PackRulesCheck() {
    }

    /** @return what is wrong, nothing when all is right */
    public static List<String> all() {
        List<String> out = new ArrayList<String>();
        biomes(out);
        names(out);
        templates(out);
        return out;
    }

    private static void biomes(List<String> out) {
        List<Collection<String>> dims = new ArrayList<Collection<String>>();
        dims.add(Arrays.asList("plains", "a", "b"));
        dims.add(Arrays.asList("c", "d", "e", "f", "g"));
        dims.add(Arrays.asList("b", "h"));
        List<String> there = Collections.singletonList("plains");
        Set<String> first = PackBiomes.fit(5, there, new ArrayList<String>(), dims);
        expect(out, "whole dimensions before parts of one", "[a, b, h, c, d]", first);
        Set<String> again = PackBiomes.fit(5, there, first, dims);
        expect(out, "the same once the save knows them", new LinkedHashSet<String>(first), again);
        expect(out, "all where there is room", 8, PackBiomes.fit(100, there, new ArrayList<String>(), dims).size());
        expect(out, "none where there is none", "[]", PackBiomes.fit(0, there, new ArrayList<String>(), dims));
    }

    private static void names(List<String> out) {
        final JsonElement placed = new JsonParser().parse("{\"feature\":\"minecraft:flower_default\",\"placement\":[]}");
        expect(out, "1.21's flower_default", "minecraft:flower_default@94", meant(placed, 48));
        expect(out, "1.18's flower_default", "minecraft:flower_default@94", meant(placed, 9));
        expect(out, "today's flower_default", "minecraft:flower_default", meant(placed, 129));
        Layers data = new Layers(Collections.<Layer>emptyList());
        Features f = new Features(data);
        for (String id : new String[] {"patch_grass", "trees_plains", "ore_infested", "fancy_oak_bees_0002", "seagrass_simple", "flower_forest"}) {
            expect(out, id + " is there", true, data.json("feature", "minecraft:" + id) != null || data.json("placed_feature", "minecraft:" + id) != null);
            f.placed("minecraft:" + id);
        }
        expect(out, "mountains", "minecraft:windswept_hills", new BiomeSet(data).get("minecraft:mountains").id);
    }

    private static String meant(final JsonElement file, final int format) {
        Layers data = new Layers(Collections.singletonList(new Layer() {
            @Override
            public JsonElement json(String namespace, String folder, String path) {
                return namespace.equals("test") && folder.equals("worldgen/placed_feature") ? new JsonParser().parse(file.toString()) : null;
            }

            @Override
            public List<String> ids(String folder) {
                return Collections.emptyList();
            }

            @Override
            public int format() {
                return format;
            }
        }));
        JsonObject o = data.json("placed_feature", "test:one").getAsJsonObject();
        return o.get("feature").getAsString();
    }

    private static void templates(List<String> out) {
        for (String id : new String[] {"village/plains/town_centers/plains_meeting_point_1", "village/plains/zombie/town_centers/plains_meeting_point_3",
                "pillager_outpost/watchtower", "end_city/third_floor_2", "igloo/top", "fossil/spine_1_coal", "woodland_mansion/carpet_south_1"}) {
            expect(out, "template " + id, false, ModernTemplate.load(JigsawPools.templateId(new ResourceLocation(id))).isEmpty());
        }
        for (String id : new String[] {"village/desert/houses", "village/taiga/streets", "pillager_outpost/base_plates"}) {
            JigsawPools.Pool p = JigsawPools.pool(new ResourceLocation(id));
            expect(out, "pool " + id, true, p != null && p.size() > 0);
        }
    }

    private static void expect(List<String> out, String what, Object want, Object is) {
        if (!String.valueOf(want).equals(String.valueOf(is))) {
            out.add(what + ": " + is + ", not " + want);
        }
    }
}
