package com.exiledradio.backportcore.structure;

import com.exiledradio.backportcore.locate.BiomeLocate;
import com.exiledradio.backportcore.tag.BlockTag;
import com.exiledradio.backportcore.tag.Tags;
import com.exiledradio.backportcore.util.ResourceIds;
import com.exiledradio.backportcore.waterlog.Waterlogging;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonPrimitive;

import net.minecraft.block.BlockLiquid;
import net.minecraft.block.material.Material;
import net.minecraft.block.state.IBlockState;
import net.minecraft.init.Blocks;
import net.minecraft.util.EnumFacing;
import net.minecraft.util.math.AxisAlignedBB;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Vec3i;
import net.minecraft.world.World;
import net.minecraft.world.WorldServer;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

/** Today's block predicates, which a feature or a placement modifier asks about the world. */
final class FeatureTests {

    private FeatureTests() {
    }

    /** Today's {@code BlockPredicate}. */
    interface Test {
        boolean test(World world, BlockPos pos);
    }

    static Test test(JsonElement json) {
        JsonObject o = json.getAsJsonObject();
        String type = ResourceIds.full(o.get("type").getAsString());
        Vec3i offset = o.has("offset") ? offset(o.get("offset")) : Vec3i.NULL_VECTOR;
        switch (type) {
            case "minecraft:true":
                return (world, pos) -> true;
            case "minecraft:not": {
                Test not = test(o.get("predicate"));
                return (world, pos) -> !not.test(world, pos);
            }
            case "minecraft:all_of":
            case "minecraft:any_of":
                return several(o, type.endsWith("any_of"));
            case "minecraft:matching_blocks": {
                Blocky blocks = blocks(o.get("blocks"));
                return at(offset, (world, pos) -> blocks.holds(world.getBlockState(pos)));
            }
            case "minecraft:matching_block_tag": {
                Blocky blocks = blocks(new JsonPrimitive("#" + DataFeatures.strip(o.get("tag").getAsString())));
                return at(offset, (world, pos) -> blocks.holds(world.getBlockState(pos)));
            }
            case "minecraft:matching_fluids":
                return fluids(o, offset);
            case "minecraft:matching_biomes": {
                Set<String> biomes = DataTags.biomes(o.get("biomes"));
                return (world, pos) -> {
                    BiomeLocate.Sampler sampler = DecorationRegion.real(world) instanceof WorldServer
                            ? BiomeLocate.sampler((WorldServer) DecorationRegion.real(world)) : null;
                    String id = sampler == null ? null : sampler.biome(pos.getX(), pos.getY(), pos.getZ());
                    return biomes.contains(id == null ? BiomeLocate.id(world.getBiome(pos)) : id);
                };
            }
            case "minecraft:has_sturdy_face": {
                EnumFacing side = DataFeatures.direction(o.get("direction"));
                return at(offset, (world, pos) -> DataFeatures.sturdy(world, pos, side));
            }
            case "minecraft:solid":
                return at(offset, (world, pos) -> world.getBlockState(pos).getMaterial().isSolid());
            case "minecraft:replaceable":
                return at(offset, (world, pos) -> {
                    IBlockState s = world.getBlockState(pos);
                    return s.getMaterial() == Material.AIR || s.getBlock().isReplaceable(world, pos);
                });
            case "minecraft:would_survive": {
                FeatureBlocks.Named block = FeatureBlocks.named(o.get("state"));
                return at(offset, (world, pos) -> {
                    IBlockState state = block.resolve().state;
                    return state != null && DataFeatures.survives(world, pos, state);
                });
            }
            case "minecraft:inside_world_bounds":
                return (world, pos) -> !world.isOutsideBuildHeight(pos.add(offset));
            case "minecraft:unobstructed":
                return at(offset, (world, pos) -> world.checkNoEntityCollision(new AxisAlignedBB(pos)));
            case "minecraft:height_range": {
                HeightProviders.Anchor min = HeightProviders.Anchor.read(o.get("min_inclusive"));
                HeightProviders.Anchor max = HeightProviders.Anchor.read(o.get("max_inclusive"));
                return (world, pos) -> {
                    HeightProviders.Context c = DataStructureStarts.terrain(world);
                    return pos.getY() >= min.resolve(c) && pos.getY() <= max.resolve(c);
                };
            }
            case "minecraft:volume_match":
                return volume(o);
            default:
                throw new DataFeatures.Unsupported("block predicate " + type + " is not read");
        }
    }

    /** One of the listed fluids, water in a block included. */
    private static Test fluids(JsonObject o, Vec3i offset) {
        Set<String> fluids = new HashSet<String>();
        for (JsonElement e : o.get("fluids").isJsonArray() ? o.getAsJsonArray("fluids") : DataFeatures.single(o.get("fluids"))) {
            fluids.add(ResourceIds.full(DataFeatures.strip(e.getAsString())).replace("flowing_", ""));
        }
        return at(offset, (world, pos) -> {
            Material m = world.getBlockState(pos).getMaterial();
            String fluid = m == Material.LAVA ? "minecraft:lava"
                    : m == Material.WATER || Waterlogging.hasWaterSource(world, pos) ? "minecraft:water" : "minecraft:empty";
            return fluids.contains(fluid);
        });
    }

    /** All of the tests, or any of them. */
    private static Test several(JsonObject o, boolean any) {
        List<Test> all = new ArrayList<Test>();
        for (JsonElement e : o.getAsJsonArray("predicates")) {
            all.add(test(e));
        }
        return (world, pos) -> {
            for (Test t : all) {
                if (t.test(world, pos) == any) {
                    return any;
                }
            }
            return !any;
        };
    }

    /** The same test in every block of a box. */
    private static Test volume(JsonObject o) {
        BlockPos min = new BlockPos(offset(o.get("min")));
        BlockPos max = new BlockPos(offset(o.get("max")));
        Test match = test(o.get("match"));
        return (world, pos) -> {
            for (BlockPos p : BlockPos.getAllInBox(min, max)) {
                if (!match.test(world, pos.add(p))) {
                    return false;
                }
            }
            return true;
        };
    }

    /** A test on the block at an offset; false in a chunk that isn't there yet, so nothing loads one. */
    private static Test at(Vec3i offset, Test test) {
        return (world, pos) -> {
            BlockPos p = pos.add(offset);
            return (world.isOutsideBuildHeight(p) || world.isBlockLoaded(p, false)) && test.test(world, p);
        };
    }

    /** Blocks as a file lists them: an id, a {@code #tag} or a list of ids. */
    interface Blocky {
        boolean holds(IBlockState state);
    }

    static Blocky blocks(JsonElement json) {
        if (json.isJsonArray()) {
            List<Blocky> all = new ArrayList<Blocky>();
            for (JsonElement e : json.getAsJsonArray()) {
                all.add(blocks(e));
            }
            return state -> {
                for (Blocky b : all) {
                    if (b.holds(state)) {
                        return true;
                    }
                }
                return false;
            };
        }
        String id = json.getAsString();
        if (id.startsWith("#")) {
            BlockTag tag = Tags.block(ResourceIds.full(DataFeatures.strip(id)));
            return state -> tag.contains(still(state));
        }
        String name = ResourceIds.full(id);
        return state -> ModernProcessors.sameBlock(state, name);
    }

    /** 1.12.2 keeps flowing liquids as blocks of their own; today's water and lava are one block each. */
    private static IBlockState still(IBlockState state) {
        if (state.getBlock() instanceof BlockLiquid) {
            return (state.getMaterial() == Material.LAVA ? Blocks.LAVA : Blocks.WATER).getDefaultState();
        }
        return state;
    }

    static Vec3i offset(JsonElement json) {
        JsonArray a = json.getAsJsonArray();
        return new Vec3i(a.get(0).getAsInt(), a.get(1).getAsInt(), a.get(2).getAsInt());
    }
}
