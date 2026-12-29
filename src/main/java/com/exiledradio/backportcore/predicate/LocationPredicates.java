package com.exiledradio.backportcore.predicate;

import com.exiledradio.backportcore.advancement.AdventuringTime;
import com.exiledradio.backportcore.datapack.PackFiles;
import com.exiledradio.backportcore.datapack.PackFormat;
import com.exiledradio.backportcore.locate.BiomeLocate;
import com.exiledradio.backportcore.loot.ModernLoot;
import com.exiledradio.backportcore.locate.StructureLocate;
import com.exiledradio.backportcore.structure.DataTags;
import com.exiledradio.backportcore.tag.Tags;
import com.exiledradio.backportcore.util.ResourceIds;
import com.exiledradio.backportcore.waterlog.Waterlogging;
import com.exiledradio.backportcore.worldgen.pack.host.PackDimension;
import com.exiledradio.backportcore.worldgen.pack.host.PackWorlds;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonPrimitive;

import net.minecraft.block.BlockLiquid;
import net.minecraft.block.state.IBlockState;
import net.minecraft.block.material.Material;
import net.minecraft.util.ResourceLocation;
import net.minecraft.util.math.BlockPos;
import net.minecraft.world.World;
import net.minecraft.world.WorldServer;

import javax.annotation.Nullable;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/** Today's location predicate: the biome, the structure, the dimension, the block and the fluid at a place. */
final class LocationPredicates {

    /** 26.1's structure tags, for a pack that names one without its own file. */
    private static final Map<String, String[]> STRUCTURE_TAGS = new HashMap<String, String[]>();

    static {
        STRUCTURE_TAGS.put("minecraft:village", new String[] {"minecraft:village_plains", "minecraft:village_desert", "minecraft:village_savanna",
                "minecraft:village_snowy", "minecraft:village_taiga"});
        STRUCTURE_TAGS.put("minecraft:mineshaft", new String[] {"minecraft:mineshaft", "minecraft:mineshaft_mesa"});
        STRUCTURE_TAGS.put("minecraft:ocean_ruin", new String[] {"minecraft:ocean_ruin_cold", "minecraft:ocean_ruin_warm"});
        STRUCTURE_TAGS.put("minecraft:shipwreck", new String[] {"minecraft:shipwreck", "minecraft:shipwreck_beached"});
        STRUCTURE_TAGS.put("minecraft:ruined_portal", new String[] {"minecraft:ruined_portal_desert", "minecraft:ruined_portal_jungle",
                "minecraft:ruined_portal_mountain", "minecraft:ruined_portal_nether", "minecraft:ruined_portal_ocean", "minecraft:ruined_portal",
                "minecraft:ruined_portal_swamp"});
        STRUCTURE_TAGS.put("minecraft:dolphin_located", new String[] {"#minecraft:ocean_ruin", "#minecraft:shipwreck"});
        STRUCTURE_TAGS.put("minecraft:eye_of_ender_located", new String[] {"minecraft:stronghold"});
        STRUCTURE_TAGS.put("minecraft:cats_spawn_in", new String[] {"minecraft:swamp_hut"});
        STRUCTURE_TAGS.put("minecraft:cats_spawn_as_black", new String[] {"minecraft:swamp_hut"});
        STRUCTURE_TAGS.put("minecraft:on_treasure_maps", new String[] {"minecraft:buried_treasure"});
        STRUCTURE_TAGS.put("minecraft:on_ocean_explorer_maps", new String[] {"minecraft:monument"});
        STRUCTURE_TAGS.put("minecraft:on_woodland_explorer_maps", new String[] {"minecraft:mansion"});
        STRUCTURE_TAGS.put("minecraft:on_jungle_explorer_maps", new String[] {"minecraft:jungle_pyramid"});
        STRUCTURE_TAGS.put("minecraft:on_swamp_explorer_maps", new String[] {"minecraft:swamp_hut"});
        STRUCTURE_TAGS.put("minecraft:on_trial_chambers_maps", new String[] {"minecraft:trial_chambers"});
        for (String v : new String[] {"desert", "plains", "savanna", "snowy", "taiga"}) {
            STRUCTURE_TAGS.put("minecraft:on_" + v + "_village_maps", new String[] {"minecraft:village_" + v});
        }
    }

    private LocationPredicates() {
    }

    /** What {@link ModernPredicates#location} does. */
    public static boolean location(JsonObject p, World world, BlockPos pos, @Nullable PackFormat format) {
        for (Map.Entry<String, JsonElement> e : p.entrySet()) {
            JsonElement v = e.getValue();
            switch (e.getKey()) {
                case "position": {
                    JsonObject o = v.getAsJsonObject();
                    if (o.has("x") && !ModernPredicates.within(o.get("x"), pos.getX() + 0.5F) || o.has("y") && !ModernPredicates.within(o.get("y"), pos.getY())
                            || o.has("z") && !ModernPredicates.within(o.get("z"), pos.getZ() + 0.5F)) {
                        return false;
                    }
                    break;
                }
                case "biome":
                case "biomes":
                    if (!biome(v, world, pos)) {
                        return false;
                    }
                    break;
                case "feature":
                case "structure":
                case "structures":
                    if (!structure(v, world, pos)) {
                        return false;
                    }
                    break;
                case "dimension":
                    if (!dimension(v.getAsString()).equals(world.provider.getDimensionType().getName())) {
                        return false;
                    }
                    break;
                case "light":
                    if (!ModernPredicates.within(v.getAsJsonObject().get("light"), world.getLightFromNeighbors(pos))) {
                        return false;
                    }
                    break;
                case "can_see_sky":
                    if (world.canSeeSky(pos) != v.getAsBoolean()) {
                        return false;
                    }
                    break;
                case "block":
                    if (!ModernPredicates.block(v.getAsJsonObject(), world.getBlockState(pos), format)) {
                        return false;
                    }
                    break;
                case "fluid":
                    if (!fluid(v.getAsJsonObject(), world, pos)) {
                        return false;
                    }
                    break;
                case "smokey":
                    if (smokey(world, pos) != v.getAsBoolean()) {
                        return false;
                    }
                    break;
                default:
                    return ModernPredicates.unread("location test " + e.getKey());
            }
        }
        return true;
    }

    private static boolean biome(JsonElement v, World world, BlockPos pos) {
        if (v.isJsonArray()) {
            for (JsonElement e : v.getAsJsonArray()) {
                if (biome(e, world, pos)) {
                    return true;
                }
            }
            return false;
        }
        return biomeIs(v.getAsString(), world, pos);
    }

    /** What {@link ModernPredicates#biomeIs} does. */
    public static boolean biomeIs(String want, World world, BlockPos pos) {
        String here = AdventuringTime.standingIn(world, pos);
        if (want.startsWith("#")) {
            return DataTags.members("worldgen/biome", ResourceIds.full(want.substring(1))).contains(here)
                    || Tags.biome(want.substring(1)).contains(world.getBiome(pos)) && columnOnly(world, pos, here);
        }
        ResourceLocation name = world.getBiome(pos).getRegistryName();
        return ResourceIds.full(want).equals(here) || name != null && ResourceIds.full(want).equals(name.toString()) && columnOnly(world, pos, here);
    }

    /** True when the column's own biome is what the block is in, not a cave biome below it. */
    private static boolean columnOnly(World world, BlockPos pos, String here) {
        return here == null || here.equals(BiomeLocate.id(world.getBiome(pos)));
    }

    private static boolean structure(JsonElement v, World world, BlockPos pos) {
        if (!(world instanceof WorldServer)) {
            return false;
        }
        if (v.isJsonArray()) {
            for (JsonElement e : v.getAsJsonArray()) {
                if (structure(e, world, pos)) {
                    return true;
                }
            }
            return false;
        }
        String id = v.getAsString();
        if (id.startsWith("#")) {
            Set<String> members = structureTag(id.substring(1), new HashSet<String>());
            if (members.isEmpty()) {
                return ModernPredicates.unread("structure tag " + id);
            }
            boolean testable = false;
            for (String m : members) {
                if (legacyStructure(m) != null || StructureLocate.isInside(world, m, pos) != null) {
                    testable = true;
                    if (structure(new JsonPrimitive(m), world, pos)) {
                        return true;
                    }
                }
            }
            return !testable && ModernPredicates.unread("structure tag " + id);
        }
        Boolean here = StructureLocate.isInside(world, id, pos);
        if (here != null) {
            return here;
        }
        String name = legacyStructure(id);
        if (name == null) {
            return ModernPredicates.unread("structure " + id);
        }
        return ((WorldServer) world).getChunkProvider().isInsideStructure(world, name, pos);
    }

    /** @return the structures a tag holds: a data pack's file, a backport's /locate tag, or 26.1's own */
    private static Set<String> structureTag(String tag, Set<String> seen) {
        String id = ResourceIds.full(tag);
        Set<String> out = new LinkedHashSet<String>();
        if (!seen.add(id)) {
            return out;
        }
        List<String> entries = new ArrayList<String>();
        PackFiles.Found file = PackFiles.find(
                new String[] {"tags/worldgen/structure", "tags/worldgen/structures", "tags/worldgen/configured_structure_feature"}, id);
        JsonObject json = file != null && file.json.isJsonObject() ? file.json.getAsJsonObject() : null;
        if (json != null && json.has("values") && json.get("values").isJsonArray()) {
            for (JsonElement e : json.getAsJsonArray("values")) {
                entries.add(e.isJsonObject() ? ModernLoot.string(e.getAsJsonObject(), "id", "") : e.getAsString());
            }
            if (!json.has("replace") || !json.get("replace").getAsBoolean()) {
                addBuiltIn(id, entries);
            }
        } else {
            addBuiltIn(id, entries);
        }
        for (String e : entries) {
            if (e.startsWith("#")) {
                out.addAll(structureTag(e.substring(1), seen));
            } else if (!e.isEmpty()) {
                out.add(ResourceIds.full(e));
            }
        }
        return out;
    }

    private static void addBuiltIn(String id, List<String> entries) {
        String[] builtIn = STRUCTURE_TAGS.get(id);
        if (builtIn != null) {
            entries.addAll(Arrays.asList(builtIn));
        }
        entries.addAll(StructureLocate.members(id));
    }

    /** What {@link ModernPredicates#legacyStructure} does. */
    @Nullable
    public static String legacyStructure(String id) {
        String name = ModernLoot.name(id);
        if (name.startsWith("village")) {
            return "Village";
        }
        if (name.startsWith("mineshaft")) {
            return "Mineshaft";
        }
        switch (name) {
            case "fortress":
            case "nether_fortress":
                return "Fortress";
            case "stronghold":
                return "Stronghold";
            case "desert_pyramid":
            case "jungle_pyramid":
            case "jungle_temple":
            case "swamp_hut":
            case "igloo":
                return "Temple";
            case "monument":
            case "ocean_monument":
                return "Monument";
            case "mansion":
            case "woodland_mansion":
                return "Mansion";
            case "end_city":
            case "endcity":
                return "EndCity";
            default:
                return null;
        }
    }

    /** What {@link ModernPredicates#dimension} does. */
    public static String dimension(String id) {
        switch (ResourceIds.full(id)) {
            case "minecraft:overworld":
                return "overworld";
            case "minecraft:the_nether":
                return "the_nether";
            case "minecraft:the_end":
                return "the_end";
            default:
                PackDimension pack = PackWorlds.dimension(ResourceIds.full(id));
                return pack == null ? id : pack.slot().getName();
        }
    }

    private static boolean fluid(JsonObject p, World world, BlockPos pos) {
        IBlockState state = Waterlogging.fluidOrReal(world, pos);
        Material m = state.getMaterial();
        String have = m == Material.WATER ? "water" : m == Material.LAVA ? "lava" : "";
        for (Map.Entry<String, JsonElement> e : p.entrySet()) {
            JsonElement v = e.getValue();
            switch (e.getKey()) {
                case "fluids":
                case "fluid":
                case "tag": {
                    boolean any = false;
                    for (JsonElement f : v.isJsonArray() ? v.getAsJsonArray() : ModernPredicates.single(v)) {
                        String n = ModernLoot.name(f.getAsString().replace("#", ""));
                        any |= !have.isEmpty() && (n.equals(have) || n.equals("flowing_" + have) && level(state) > 0);
                    }
                    if (!any) {
                        return false;
                    }
                    break;
                }
                case "state":
                    if (have.isEmpty() || !fluidState(v.getAsJsonObject(), level(state))) {
                        return false;
                    }
                    break;
                default:
                    return ModernPredicates.unread("fluid test " + e.getKey());
            }
        }
        return true;
    }

    /** @return 1.12.2's level: 0 a source, 1 to 7 ever lower, 8 and up falling */
    private static int level(IBlockState state) {
        return state.getPropertyKeys().contains(BlockLiquid.LEVEL) ? state.getValue(BlockLiquid.LEVEL) : 0;
    }

    /** 26.4's {@code source} and {@code level} (8 a source or falling, 1 the lowest); {@code falling} is 26.3's and before. */
    private static boolean fluidState(JsonObject props, int level) {
        for (Map.Entry<String, JsonElement> e : props.entrySet()) {
            JsonElement want = e.getValue();
            if (e.getKey().equals("level")) {
                if (!ModernPredicates.within(want.isJsonPrimitive() ? new JsonPrimitive(want.getAsInt()) : want, level == 0 || level > 7 ? 8 : 8 - level)) {
                    return false;
                }
            } else if (!e.getKey().equals("source") && !e.getKey().equals("falling") || !want.isJsonPrimitive()
                    || want.getAsBoolean() != (e.getKey().equals("source") ? level == 0 : level > 7)) {
                return false;
            }
        }
        return true;
    }

    /** Today's rule: a lit campfire up to five blocks below, with nothing solid between. */
    private static boolean smokey(World world, BlockPos pos) {
        for (int i = 1; i <= 5; i++) {
            IBlockState s = world.getBlockState(pos.down(i));
            String name = String.valueOf(s.getBlock().getRegistryName());
            if (name.endsWith("campfire")) {
                return true;
            }
            if (s.getMaterial().blocksMovement()) {
                return false;
            }
        }
        return false;
    }
}
