package com.exiledradio.backportcore.structure;

import com.exiledradio.backportcore.BackportCore;
import com.exiledradio.backportcore.CoreConfig;
import com.exiledradio.backportcore.datapack.PackRepository;
import com.exiledradio.backportcore.locate.StructureLocate;
import com.exiledradio.backportcore.util.ResourceIds;
import com.exiledradio.backportcore.worldgen.FlatWorlds;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonPrimitive;

import net.minecraft.util.ResourceLocation;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.ChunkPos;
import net.minecraftforge.common.MinecraftForge;

import javax.annotation.Nullable;
import java.io.File;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.HashSet;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

/** Reads the structures and structure sets of the data packs into {@link DataStructures}. */
final class DataStructureFiles {

    /**
     * Today's ids of what 1.12.2's own generators build, whether or not anything registered them for {@code /locate}
     * (its temples and village types are found only by 1.12.2's names without a 1.13+ backport).
     */
    private static final Set<String> VANILLA_112 = new HashSet<String>(Arrays.asList("minecraft:stronghold", "minecraft:monument",
            "minecraft:mansion", "minecraft:end_city", "minecraft:fortress", "minecraft:mineshaft", "minecraft:mineshaft_mesa",
            "minecraft:desert_pyramid", "minecraft:jungle_pyramid", "minecraft:swamp_hut", "minecraft:igloo", "minecraft:village_plains",
            "minecraft:village_desert", "minecraft:village_savanna", "minecraft:village_taiga"));

    private DataStructureFiles() {
    }

    static void read() {
        readVanillaSets();
        StructureOverrides.clear();
        ChunkMarks.register();
        if (!CoreConfig.structure.dataStructures) {
            BackportCore.LOGGER.info("Data-driven structures are off (structure.dataStructures).");
            return;
        }
        DataPacks.scanDropIns();
        JigsawPools.clearCache();
        DataTags.clear();
        Map<ResourceLocation, String> structureFiles = DataPacks.list("worldgen/structure", ".json");
        Map<ResourceLocation, String> setFiles = DataPacks.list("worldgen/structure_set", ".json");
        Set<String> family = new HashSet<String>(StructureLocate.ids());
        Set<String> visited = new HashSet<String>();
        for (Map.Entry<ResourceLocation, String> e : setFiles.entrySet()) {
            ResourceLocation setId = e.getKey();
            if (DataStructures.blacklisted(setId.toString())) {
                skip(setId + ": blacklisted (structure.blacklist)");
                continue;
            }
            JsonElement json = DataPacks.json(e.getValue());
            if (json == null || !json.isJsonObject()) {
                skip(setId + ": unreadable");
                continue;
            }
            JsonObject set = json.getAsJsonObject();
            DataPlacement placement;
            try {
                placement = DataPlacement.readAny(set.getAsJsonObject("placement"));
            } catch (UnsupportedOperationException ex) {
                skip(setId + ": placement " + ex.getMessage() + " is not supported");
                continue;
            } catch (RuntimeException ex) {
                skip(setId + ": placement could not be read: " + ex);
                continue;
            }
            List<DataStructures.JigsawDef> list = new ArrayList<DataStructures.JigsawDef>();
            List<Integer> weights = new ArrayList<Integer>();
            List<DataStructures.Member> members = new ArrayList<DataStructures.Member>();
            boolean kept = false;
            Set<String> listed = new HashSet<String>();
            for (JsonElement entry : set.getAsJsonArray("structures")) {
                JsonObject o = entry.getAsJsonObject();
                ResourceLocation sid = new ResourceLocation(o.get("structure").getAsString());
                listed.add(sid.toString());
                visited.add(sid.toString());
                int weight = o.has("weight") ? o.get("weight").getAsInt() : 1;
                DataStructures.JigsawDef def = readStructure(sid, structureFiles, family);
                if (def != null && weight > 0) {
                    list.add(def);
                    weights.add(weight);
                    members.add(new DataStructures.Member(sid.toString(), weight, def, def.biomes));
                } else if (def == null && weight > 0 && generatedElsewhere(sid, family)) {
                    // Its old generator keeps it; it still takes its turn in this set's draw.
                    members.add(new DataStructures.Member(sid.toString(), weight, null, vanillaBiomes(sid)));
                    kept = true;
                }
            }
            removeLeftOut(setId, listed, family);
            if (list.isEmpty()) {
                skip(setId + ": no structure of it is generated here");
                continue;
            }
            DataStructures.SetDef def = new DataStructures.SetDef(setId, placement, list, weights, kept ? members : null);
            DataStructures.SETS.put(setId, def);
            register(def);
        }
        // A pack can override a vanilla structure with no set of its own (26.3's set places it), and a structure no set
        // names does not generate but can be placed (/place structure): read those too.
        for (ResourceLocation sid : structureFiles.keySet()) {
            if (!visited.contains(sid.toString())) {
                readStructure(sid, structureFiles, family);
            }
        }
        deriveSets(family);
        StructureSteps.setStructures(DataStructures.STRUCTURES.values());
        tagStructures();
        wrapKindLocators();
        BackportCore.LOGGER.info("Data-driven structures: {} sets ({} structures) loaded, {} skipped.", DataStructures.SETS.size(),
                DataStructures.STRUCTURES.size(),
                DataStructures.SKIPPED.size());
        if (StructureOverrides.current().length > 0) {
            BackportCore.LOGGER.info("Data pack structure overrides: {}.", StructureOverrides.describe());
        }
    }

    /**
     * The packs in force that have files world generation reads, lowest first. Each with a stamp of those files, so a
     * pack edited while the game runs is read again when a world opens, as today's game reads them.
     */
    static List<String> worldgenPacks() {
        List<String> out = new ArrayList<String>();
        if (!PackRepository.active()) {
            return out;
        }
        List<PackRepository.Pack> packs =
                new ArrayList<PackRepository.Pack>(
                        PackRepository.enabledGlobalPacks());
        packs.addAll(DataPacks.openWorldPacks());
        for (PackRepository.Pack p : packs) {
            StringBuilder stamp = null;
            for (String f : p.files()) {
                if (f.contains("/worldgen/") || f.contains("/structure/") || f.contains("/structures/")) {
                    if (stamp == null) {
                        stamp = new StringBuilder(p.file.getPath());
                    }
                    if (!p.file.isDirectory()) {
                        stamp.append('|').append(p.file.length()).append('|').append(p.file.lastModified());
                        break;
                    }
                    File file = new File(p.file, p.base + f);
                    stamp.append('|').append(f).append('|').append(file.length()).append('|').append(file.lastModified());
                }
            }
            if (stamp != null) {
                out.add(stamp.toString());
            }
        }
        return out;
    }

    /** @return true if a backport or 1.12.2 generates this id */
    private static boolean generatedElsewhere(ResourceLocation id, Set<String> family) {
        String full = id.toString();
        return VANILLA_112.contains(full) || family.contains(full) || Structures.has(full)
                || ("minecraft".equals(id.getNamespace()) && Structures.has(id.getPath()));
    }

    /** A vanilla id's biomes, from its {@code has_structure} tag (26.3's names). */
    static Set<String> vanillaBiomes(ResourceLocation id) {
        String path = id.getPath();
        switch (path) {
            case "jungle_pyramid": path = "jungle_temple"; break;
            case "fortress": path = "nether_fortress"; break;
            case "monument": path = "ocean_monument"; break;
            case "mansion": path = "woodland_mansion"; break;
            default: break;
        }
        return DataTags.biomes(new JsonPrimitive("#" + id.getNamespace() + ":has_structure/" + path));
    }

    /**
     * A pack's set under a vanilla set's id replaces it: a vanilla member it does not list no longer generates, so the
     * old generator of that member stops (W1).
     */
    private static void removeLeftOut(ResourceLocation setId, Set<String> listed, Set<String> family) {
        List<DataStructures.Member> vanilla = DataStructures.VANILLA_MEMBERS.get(setId);
        if (vanilla == null) {
            return;
        }
        for (DataStructures.Member m : vanilla) {
            if (!listed.contains(m.id) && generatedElsewhere(new ResourceLocation(m.id), family)) {
                StructureOverrides.remove(m.id);
                BackportCore.LOGGER.info("Data-driven structures: the pack's set {} leaves out {}; it no longer generates.", setId, m.id);
            }
        }
    }

    /**
     * A replacing structure no pack set places goes on 26.3's vanilla set that lists it, with that set's other members
     * kept by their old generators.
     */
    private static void deriveSets(Set<String> family) {
        Set<String> placed = new HashSet<String>();
        for (DataStructures.SetDef s : DataStructures.SETS.values()) {
            for (DataStructures.JigsawDef d : s.structures) {
                placed.add(d.id.toString());
            }
        }
        for (DataStructures.JigsawDef def : new ArrayList<DataStructures.JigsawDef>(DataStructures.STRUCTURES.values())) {
            String full = def.id.toString();
            if (!def.replaces || placed.contains(full)) {
                continue;
            }
            ResourceLocation vset = null;
            for (Map.Entry<ResourceLocation, List<DataStructures.Member>> e : DataStructures.VANILLA_MEMBERS.entrySet()) {
                for (DataStructures.Member m : e.getValue()) {
                    if (m.id.equals(full)) {
                        vset = e.getKey();
                    }
                }
            }
            if (vset == null) {
                skip(full + ": no structure set places it (the pack has none, and 26.3 has none for it)");
                continue;
            }
            if (DataStructures.SETS.containsKey(vset)) {
                skip(full + ": the pack's set " + vset + " leaves it out");
                continue;
            }
            JsonElement json = DataPacks.json("assets/backportcore/vanilla_structure_sets/" + vset.getPath() + ".json");
            DataPlacement placement;
            try {
                placement = DataPlacement.readAny(json.getAsJsonObject().getAsJsonObject("placement"));
            } catch (RuntimeException e) {
                skip(full + ": 26.3's set " + vset + " could not be read: " + e);
                continue;
            }
            List<DataStructures.JigsawDef> list = new ArrayList<DataStructures.JigsawDef>();
            List<Integer> weights = new ArrayList<Integer>();
            List<DataStructures.Member> members = new ArrayList<DataStructures.Member>();
            boolean kept = false;
            for (DataStructures.Member m : DataStructures.VANILLA_MEMBERS.get(vset)) {
                DataStructures.JigsawDef d = DataStructures.STRUCTURES.get(new ResourceLocation(m.id));
                if (d != null && d.replaces && !placed.contains(m.id)) {
                    list.add(d);
                    weights.add(m.weight);
                    members.add(new DataStructures.Member(m.id, m.weight, d, d.biomes));
                    placed.add(m.id);
                } else if (generatedElsewhere(new ResourceLocation(m.id), family)) {
                    members.add(new DataStructures.Member(m.id, m.weight, null, vanillaBiomes(new ResourceLocation(m.id))));
                    kept = true;
                }
            }
            DataStructures.SetDef set = new DataStructures.SetDef(vset, placement, list, weights, kept ? members : null);
            DataStructures.SETS.put(vset, set);
            register(set);
            BackportCore.LOGGER.info("Data-driven structures: {} goes on 26.3's set {}.", list, vset);
        }
    }

    /**
     * A kind's own locator ({@link Structures}: dolphins, maps) of an id a pack replaced also finds the pack's: the
     * nearer of the old generator's (in the chunks it keeps) and the pack's.
     */
    private static void wrapKindLocators() {
        for (String id : StructureOverrides.replaced()) {
            ResourceLocation rl = ResourceIds.of(id);
            if (!"minecraft".equals(rl.getNamespace())) {
                continue;
            }
            final String kind = rl.getPath();
            final Structures.Locator old = Structures.locator(kind);
            if (old == null) {
                continue;
            }
            Structures.register(kind, (world, from, radius) -> {
                BlockPos mine = old.nearest(world, from, radius);
                BlockPos pack = null;
                try {
                    StructureLocate.Found f = StructureLocate.nearest(world, from, id, Math.max(1, radius / 16 + 1), false);
                    pack = f == null ? null : f.pos;
                } catch (StructureLocate.Unavailable e) {
                    // None in this world.
                }
                if (mine == null || pack == null) {
                    return mine != null ? mine : pack;
                }
                return from.distanceSq(mine) <= from.distanceSq(pack) ? mine : pack;
            });
        }
    }

    @Nullable
    private static DataStructures.JigsawDef readStructure(ResourceLocation id, Map<ResourceLocation, String> files, Set<String> family) {
        DataStructures.JigsawDef known = DataStructures.STRUCTURES.get(id);
        if (known != null) {
            return known;
        }
        String full = id.toString();
        if (DataStructures.blacklisted(full)) {
            skip(full + ": blacklisted (structure.blacklist)");
            return null;
        }
        boolean elsewhere = generatedElsewhere(id, family);
        String path = files.get(id);
        if (elsewhere && path == null) {
            skip(full + ": already generated by a backport or 1.12.2");
            return null;
        }
        JsonElement json = path == null ? null : DataPacks.json(path);
        if (json == null || !json.isJsonObject()) {
            skip(full + ": no structure file");
            return null;
        }
        JsonObject s = json.getAsJsonObject();
        String type = ResourceIds.full(s.has("type") ? s.get("type").getAsString() : "");
        if (!"minecraft:jigsaw".equals(type)) {
            skip(full + (elsewhere ? ": the pack's " + type + " keeps the generator a backport or 1.12.2 has (only a jigsaw structure replaces one)"
                    : ": structure type " + type + " is not data-driven"));
            return null;
        }
        try {
            DataStructures.JigsawDef def = new DataStructures.JigsawDef(id, s);
            if (elsewhere) {
                def.replaces = true;
                StructureOverrides.replace(full);
                BackportCore.LOGGER.info("Data-driven structures: the pack's {} replaces the generator a backport or 1.12.2 has.", full);
            }
            DataStructures.STRUCTURES.put(id, def);
            return def;
        } catch (RuntimeException ex) {
            BackportCore.LOGGER.error("Structure {} could not be read.", id, ex);
            skip(full + ": could not be read: " + ex);
            return null;
        }
    }

    private static void skip(String why) {
        DataStructures.SKIPPED.add(why);
        BackportCore.LOGGER.info("Data-driven structures: skipped {}", why);
    }

    static void readVanillaSets() {
        if (!DataStructures.VANILLA_SETS.isEmpty()) {
            return;
        }
        for (String name : new String[] {"ancient_cities", "buried_treasures", "desert_pyramids", "end_cities", "igloos",
                "jungle_temples", "nether_complexes", "nether_fossils", "ocean_monuments", "ocean_ruins", "pillager_outposts",
                "ruined_portals", "shipwrecks", "swamp_huts", "trail_ruins", "trial_chambers", "villages", "woodland_mansions",
                "abandoned_camp", "mineshafts", "strongholds"}) {
            JsonElement json = DataPacks.json("assets/backportcore/vanilla_structure_sets/" + name + ".json");
            if (json == null) {
                continue;
            }
            ResourceLocation id = new ResourceLocation("minecraft", name);
            try {
                List<DataStructures.Member> members = new ArrayList<DataStructures.Member>();
                for (JsonElement e : json.getAsJsonObject().getAsJsonArray("structures")) {
                    JsonObject o = e.getAsJsonObject();
                    members.add(new DataStructures.Member(StructureLocate.normalize(o.get("structure").getAsString()),
                            o.has("weight") ? o.get("weight").getAsInt() : 1, null, Collections.<String>emptySet()));
                }
                DataStructures.VANILLA_MEMBERS.put(id, members);
            } catch (RuntimeException e) {
                BackportCore.LOGGER.debug("Vanilla structure set {} lists no structures.", name);
            }
            try {
                DataStructures.VANILLA_SETS.put(id, DataPlacement.readAny(json.getAsJsonObject().getAsJsonObject("placement")));
            } catch (RuntimeException e) {
                BackportCore.LOGGER.debug("Vanilla structure set {} has a placement Core does not read.", name);
            }
        }
    }

    private static void register(DataStructures.SetDef set) {
        FlatWorlds.packSet(set.kind, set.id.toString());
        for (DataStructures.JigsawDef def : set.structures) {
            if (!"minecraft".equals(def.id.getNamespace())) {
                FlatWorlds.packSet(def.id.toString(), set.id.toString());
            }
        }
        ScatteredStructure.register(set.kind, world -> DataStructures.in(set, world) && DataStructures.canStart(set, world)
                ? new DataStructures.Generator(set) : null);
        String[] ids = new String[set.structures.size()];
        boolean replacing = false;
        for (int i = 0; i < ids.length; i++) {
            ids[i] = set.structures.get(i).id.toString();
            replacing |= set.structures.get(i).replaces;
        }
        if (set.placement.rings() != null) {
            // Not on a grid: each id gets a finder (it replaces 1.12.2's, for a replaced stronghold).
            for (String id : ids) {
                StructureLocate.finder(id, (world, from) -> DataStructures.ringsNearest(world, set, from, id));
            }
            StructureLocate.insideKind(set.kind, ids);
        } else {
            // A vanilla set's name a backport registered stays the backport's (its kept members); ours goes beside it.
            String name = replacing && StructureLocate.hasSet(set.id.toString()) ? "backportcore:packs/" + set.id : set.id.toString();
            StructureLocate.scattered(name, set.kind, (world, structure, x, z) -> {
                DataStructures.Choice c = structure instanceof DataStructures.Generator ? ((DataStructures.Generator) structure).choose(world, x, z) : null;
                return c == null ? null : c.def.id.toString();
            }, set.placement.offsetX(), set.placement.offsetY(), set.placement.offsetZ(), ids);
        }
        if (set.structures.size() > 1) {
            for (DataStructures.JigsawDef def : set.structures) {
                final String id = def.id.toString();
                Structures.register(id, (world, from, radius) -> {
                    ScatteredStructure s = ScatteredStructure.of(world, set.kind);
                    if (!(s instanceof DataStructures.Generator)) {
                        return null;
                    }
                    DataStructures.Generator g = (DataStructures.Generator) s;
                    if (set.placement.rings() != null) {
                        return DataStructures.ringsNearest(world, set, from, id);
                    }
                    ChunkPos c = g.placement().nearest(world.getSeed(), from, radius, p -> {
                        DataStructures.Choice choice = g.locatableAt(world, p.x, p.z) ? g.choose(world, p.x, p.z) : null;
                        return choice != null && choice.def.id.toString().equals(id);
                    });
                    return c == null ? null : new BlockPos((c.x << 4) + 8, from.getY(), (c.z << 4) + 8);
                });
            }
        }
        // Each structure has its own (terrain_adaptation), so a set with several gets an entry for each.
        for (TerrainAdaptation.Kind adaptation : set.adaptations) {
            String name = adaptation == set.adaptations.iterator().next() ? set.kind
                    : set.kind + "#" + adaptation.name().toLowerCase(Locale.ROOT);
            TerrainAdaptation.register(name, adaptation, (world, cx, cz, out) -> {
                ScatteredStructure s = ScatteredStructure.of(world, set.kind);
                if (s instanceof DataStructures.Generator) {
                    ((DataStructures.Generator) s).startsNear(world, cx, cz, start -> {
                        if (start instanceof DataStructures.Start && DataStructures.adaptationOf((DataStructures.Start) start) == adaptation) {
                            out.accept(start);
                        }
                    });
                }
            });
        }
        for (DataStructures.JigsawDef def : set.structures) {
            if (!def.spawns.isEmpty() && !DataStructures.spawnsRegistered) {
                DataStructures.spawnsRegistered = true;
                MinecraftForge.EVENT_BUS.register(new DataStructures.Spawns());
            }
        }
        BackportCore.LOGGER.info("Data-driven structure set {}: {} in dimensions {}.", set.id, set.structures, set.dimensions);
    }

    /** Structure tags ({@code data/<ns>/tags/worldgen/structure}) for {@code /locate structure #tag}, with the loaded members. */
    private static void tagStructures() {
        Set<String> loaded = new HashSet<String>();
        for (ResourceLocation id : DataStructures.STRUCTURES.keySet()) {
            loaded.add(id.toString());
        }
        Set<ResourceLocation> tags = new LinkedHashSet<ResourceLocation>(DataPacks.list("tags/worldgen/structure", ".json").keySet());
        if (!DataPacks.openWorldPacks().isEmpty()) {
            tags.addAll(WorldFiles.list("tags/worldgen/structure", ".json").keySet());
        }
        for (ResourceLocation tag : tags) {
            List<String> members = new ArrayList<String>();
            for (String m : DataTags.members("worldgen/structure", tag.toString())) {
                if (loaded.contains(m)) {
                    members.add(m);
                }
            }
            if (!members.isEmpty()) {
                StructureLocate.tag(tag.toString(), members.toArray(new String[0]));
            }
        }
    }

    /** 1.12.2's dimensions a structure's biomes are in: the nether, the end, else the overworld. */
    static Set<Integer> dimensionsOf(Set<String> biomes) {
        Set<String> nether = new HashSet<String>(Arrays.asList("minecraft:nether_wastes", "minecraft:crimson_forest",
                "minecraft:warped_forest", "minecraft:soul_sand_valley", "minecraft:basalt_deltas"));
        Set<String> end = new HashSet<String>(Arrays.asList("minecraft:the_end", "minecraft:end_highlands", "minecraft:end_midlands",
                "minecraft:small_end_islands", "minecraft:end_barrens"));
        Set<Integer> out = new LinkedHashSet<Integer>();
        for (String b : biomes) {
            out.add(nether.contains(b) ? -1 : end.contains(b) ? 1 : 0);
        }
        if (out.isEmpty()) {
            out.add(0);
        }
        return out;
    }
}
