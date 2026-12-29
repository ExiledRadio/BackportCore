package com.exiledradio.backportcore.structure;

import com.exiledradio.backportcore.terrain.WorldHeights;
import com.exiledradio.backportcore.util.ResourceIds;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;

import net.minecraft.block.BlockLeaves;
import net.minecraft.block.material.Material;
import net.minecraft.block.state.IBlockState;
import net.minecraft.util.EnumFacing;
import net.minecraft.util.math.BlockPos;
import net.minecraft.world.World;

import java.util.ArrayList;
import java.util.List;
import java.util.Random;
import java.util.function.Consumer;

/** Today's placement modifiers ({@code count}, {@code in_square}, {@code heightmap}...): where a placed feature goes, and how often. */
final class FeaturePlacement {

    private FeaturePlacement() {
    }

    /** Today's {@code PlacementModifier}. */
    interface Modifier {
        void modify(World world, Random random, BlockPos origin, Consumer<BlockPos> output);
    }

    static Modifier modifier(JsonObject o) {
        String type = ResourceIds.full(o.get("type").getAsString());
        switch (type) {
            case "minecraft:block_predicate_filter": {
                FeatureTests.Test test = FeatureTests.test(o.get("predicate"));
                return filter((world, random, pos) -> test.test(world, pos));
            }
            case "minecraft:rarity_filter": {
                int chance = o.get("chance").getAsInt();
                return filter((world, random, pos) -> random.nextFloat() < 1.0F / chance);
            }
            case "minecraft:random_chance": {
                float chance = o.get("chance").getAsFloat();
                return filter((world, random, pos) -> random.nextFloat() < chance);
            }
            case "minecraft:biome":
                // Asks if the biome holds the feature, which only a biome's own list can answer.
                return filter((world, random, pos) -> true);
            case "minecraft:surface_relative_threshold_filter":
                return nearSurface(o);
            case "minecraft:surface_water_depth_filter": {
                int max = o.get("max_water_depth").getAsInt();
                return filter((world, random, pos) -> height(world, "WORLD_SURFACE", pos) - height(world, "OCEAN_FLOOR", pos) <= max);
            }
            case "minecraft:count": {
                DataFeatures.Ints count = DataFeatures.ints(o.get("count"));
                return (world, random, pos, out) -> {
                    for (int i = count.sample(random); i > 0; i--) {
                        out.accept(pos);
                    }
                };
            }
            case "minecraft:environment_scan":
                return scan(o);
            case "minecraft:heightmap": {
                String map = o.get("heightmap").getAsString();
                return (world, random, pos, out) -> {
                    int y = height(world, map, pos);
                    if (y > WorldHeights.minY(world)) {
                        out.accept(new BlockPos(pos.getX(), y, pos.getZ()));
                    }
                };
            }
            case "minecraft:height_range": {
                HeightProviders.Height height = HeightProviders.read(o.get("height"));
                return (world, random, pos, out) ->
                        out.accept(new BlockPos(pos.getX(), height.sample(random, DataStructureStarts.terrain(world)), pos.getZ()));
            }
            case "minecraft:in_square":
                return (world, random, pos, out) -> {
                    int x = random.nextInt(16) + pos.getX();
                    int z = random.nextInt(16) + pos.getZ();
                    out.accept(new BlockPos(x, pos.getY(), z));
                };
            case "minecraft:offset": {
                DataFeatures.Ints x = DataFeatures.ints(o.get("x"));
                DataFeatures.Ints y = DataFeatures.ints(o.get("y"));
                DataFeatures.Ints z = DataFeatures.ints(o.get("z"));
                return (world, random, pos, out) -> {
                    int dx = x.sample(random);
                    int dy = y.sample(random);
                    out.accept(pos.add(dx, dy, z.sample(random)));
                };
            }
            case "minecraft:random_offset": {
                // Before 26.3.
                DataFeatures.Ints xz = DataFeatures.ints(o.get("xz_spread"));
                DataFeatures.Ints y = DataFeatures.ints(o.get("y_spread"));
                return (world, random, pos, out) -> {
                    int dx = xz.sample(random);
                    int dy = y.sample(random);
                    out.accept(pos.add(dx, dy, xz.sample(random)));
                };
            }
            case "minecraft:cuboid":
                return cuboid(DataFeatures.ints(o.get("xz_size")), DataFeatures.ints(o.get("y_size")), !o.has("include_edges")
                        || o.get("include_edges").getAsBoolean(),
                        !o.has("include_interior") || o.get("include_interior").getAsBoolean());
            case "minecraft:randomly_selected": {
                List<Modifier> all = new ArrayList<Modifier>();
                for (JsonElement e : o.getAsJsonArray("placements")) {
                    all.add(modifier(e.getAsJsonObject()));
                }
                return (world, random, pos, out) -> all.get(random.nextInt(all.size())).modify(world, random, pos, out);
            }
            case "minecraft:fixed_placement":
                return fixed(o);
            default:
                throw new DataFeatures.Unsupported("placement " + type + " is not read");
        }
    }

    /** Walks up or down until the wanted block is found. */
    private static Modifier scan(JsonObject o) {
        EnumFacing way = DataFeatures.direction(o.get("direction_of_search"));
        FeatureTests.Test target = FeatureTests.test(o.get("target_condition"));
        FeatureTests.Test allowed = o.has("allowed_search_condition") ? FeatureTests.test(o.get("allowed_search_condition")) : (world, pos) -> true;
        int steps = o.get("max_steps").getAsInt();
        return (world, random, origin, out) -> {
            BlockPos pos = origin;
            if (!allowed.test(world, pos)) {
                return;
            }
            for (int i = 0; i < steps; i++) {
                if (target.test(world, pos)) {
                    out.accept(pos);
                    return;
                }
                pos = pos.offset(way);
                if (world.isOutsideBuildHeight(pos)) {
                    return;
                }
                if (!allowed.test(world, pos)) {
                    break;
                }
            }
            if (target.test(world, pos)) {
                out.accept(pos);
            }
        };
    }

    /** The listed positions that lie in the chunk. */
    private static Modifier fixed(JsonObject o) {
        List<BlockPos> all = new ArrayList<BlockPos>();
        for (JsonElement e : o.getAsJsonArray("positions")) {
            all.add(new BlockPos(FeatureTests.offset(e)));
        }
        return (world, random, pos, out) -> {
            for (BlockPos p : all) {
                if (p.getX() >> 4 == pos.getX() >> 4 && p.getZ() >> 4 == pos.getZ() >> 4) {
                    out.accept(p);
                }
            }
        };
    }

    /** Between two heights measured from the surface. */
    private static Modifier nearSurface(JsonObject o) {
        String map = o.get("heightmap").getAsString();
        long min = o.has("min_inclusive") ? o.get("min_inclusive").getAsInt() : Integer.MIN_VALUE;
        long max = o.has("max_inclusive") ? o.get("max_inclusive").getAsInt() : Integer.MAX_VALUE;
        return filter((world, random, pos) -> {
            long surface = height(world, map, pos);
            return surface + min <= pos.getY() && pos.getY() <= surface + max;
        });
    }

    private static Modifier cuboid(DataFeatures.Ints xz, DataFeatures.Ints tall, boolean edges, boolean inside) {
        return (world, random, pos, out) -> {
            int h = tall.sample(random);
            int w = xz.sample(random);
            int l = xz.sample(random);
            for (int x = 0; x <= w; x++) {
                for (int y = 0; y <= h; y++) {
                    for (int z = 0; z <= l; z++) {
                        int sides = (x == 0 || x == w ? 1 : 0) + (y == 0 || y == h ? 1 : 0) + (z == 0 || z == l ? 1 : 0);
                        if ((edges || sides < 2) && (inside || sides > 0)) {
                            out.accept(pos.add(x, y, z));
                        }
                    }
                }
            }
        };
    }

    private static Modifier filter(DataFeatures.Feature keep) {
        return (world, random, pos, out) -> {
            if (keep.place(world, random, pos)) {
                out.accept(pos);
            }
        };
    }

    /** Today's heightmaps, read from the blocks: one above the highest block of the kind, or the world's bottom. */
    static int height(World world, String map, BlockPos column) {
        int bottom = WorldHeights.minY(world);
        if (!world.isBlockLoaded(new BlockPos(column.getX(), 64, column.getZ()), false)) {
            return bottom;
        }
        BlockPos.MutableBlockPos pos = new BlockPos.MutableBlockPos();
        Integer ground = map.endsWith("_WG") || world instanceof DecorationRegion
                ? StructureSteps.groundAt(world, map, column.getX(), column.getZ()) : null;
        if (ground != null) {
            return ground;
        }
        for (int y = WorldHeights.topOfFilledSections(world, world.getChunk(column)); y >= bottom; y--) {
            IBlockState state = world.getBlockState(pos.setPos(column.getX(), y, column.getZ()));
            Material m = state.getMaterial();
            if (m == Material.AIR) {
                continue;
            }
            boolean counts;
            if (map.startsWith("WORLD_SURFACE")) {
                counts = true;
            } else if (map.startsWith("OCEAN_FLOOR")) {
                counts = m.blocksMovement();
            } else {
                counts = (m.blocksMovement() || m.isLiquid()) && !(map.endsWith("NO_LEAVES") && state.getBlock() instanceof BlockLeaves);
            }
            if (counts) {
                return y + 1;
            }
        }
        return bottom;
    }
}
