package com.exiledradio.backportcore.structure;

import com.exiledradio.backportcore.BackportCore;
import com.exiledradio.backportcore.mcfunction.cmd.PlaceCommands;
import com.exiledradio.backportcore.terrain.WorldHeights;
import com.exiledradio.backportcore.util.ResourceIds;
import com.exiledradio.backportcore.waterlog.Waterlogging;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.google.gson.JsonPrimitive;

import net.minecraft.block.Block;
import net.minecraft.block.BlockBush;
import net.minecraft.block.BlockChorusFlower;
import net.minecraft.block.BlockDoublePlant;
import net.minecraft.block.BlockLeaves;
import net.minecraft.block.material.Material;
import net.minecraft.block.state.BlockFaceShape;
import net.minecraft.block.state.IBlockState;
import net.minecraft.init.Blocks;
import net.minecraft.util.EnumFacing;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.MathHelper;
import net.minecraft.world.World;
import net.minecraft.world.gen.feature.WorldGenerator;

import javax.annotation.Nullable;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.Set;
import java.util.function.Supplier;

/**
 * Features a data pack writes itself ({@code worldgen/placed_feature}, and {@code worldgen/feature} or, before 26.3,
 * {@code worldgen/configured_feature}), placed where a {@code feature_pool_element} or {@code /place feature} names
 * them. Packs build the feet of pillars, the fill under buildings and the hay in barns this way, so without them a
 * structure stands on air.
 *
 * <p>Each works as 26.3's does, draw for draw. Features read: {@code block_column}, {@code block_pile},
 * {@code simple_block}, {@code chorus_plant}, {@code no_op}, and those that choose others ({@code overlay},
 * {@code sequence}, {@code random_selector}, {@code simple_random_selector}, {@code random_boolean_selector},
 * {@code weighted_random_selector}). Every placement modifier is read but the noise ones, and every block predicate.
 * Block providers: all but the noise ones. A feature of another type (a tree) is the one a backport registered under
 * its id ({@link JigsawPools#feature}) or 1.12.2's own; where there is none it is logged once and left out.
 *
 * @since 1.9.0
 */
public final class DataFeatures {

    private static final int FLAGS = 2 | 16;
    private static final int MAX_DEPTH = 32;
    /** Vanilla's own small features that packs name and no pack holds. */
    private static final Map<String, String> VANILLA = new HashMap<String, String>();
    private static final Map<String, Feature> PLACED = new HashMap<String, Feature>();
    private static final Set<String> NONE = new HashSet<String>();
    private static final Set<String> REPORTED = Collections.synchronizedSet(new HashSet<String>());

    static {
        VANILLA.put("minecraft:pile_hay", "{'type':'block_pile','state_provider':{'type':'rotated','state':{'id':'hay_block','properties':{'axis':'y'}}}}");
        VANILLA.put("minecraft:pile_melon", "{'type':'block_pile','state_provider':{'id':'melon'}}");
        VANILLA.put("minecraft:pile_snow", "{'type':'block_pile','state_provider':{'id':'snow','properties':{'layers':'1'}}}");
        VANILLA.put("minecraft:pile_ice", "{'type':'block_pile','state_provider':{'type':'weighted','entries':["
                + "{'data':'blue_ice','weight':1},{'data':'packed_ice','weight':5}]}}");
        VANILLA.put("minecraft:pile_pumpkin", "{'type':'block_pile','state_provider':{'type':'weighted','entries':["
                + "{'data':'pumpkin','weight':19},{'data':'jack_o_lantern','weight':1}]}}");
        VANILLA.put("minecraft:grass", "{'type':'simple_block','to_place':{'id':'short_grass'}}");
        VANILLA.put("minecraft:tall_grass", "{'type':'simple_block','to_place':{'id':'tall_grass','properties':{'half':'lower'}}}");
        VANILLA.put("minecraft:chorus_plant", "{'type':'chorus_plant'}");
    }

    private DataFeatures() {
    }

    /** A feature, placed or configured. */
    interface Feature {
        boolean place(World world, Random random, BlockPos origin);
    }

    /** Today's {@code IntProvider}. */
    interface Ints {
        int sample(Random random);
    }

    /** A type this reader has no code for. */
    static final class Unsupported extends IllegalArgumentException {
        Unsupported(String what) {
            super(what);
        }
    }

    /** Forgets every feature read ({@link JigsawPools#clearCache}). */
    static void clearCache() {
        synchronized (JigsawPools.class) {
            PLACED.clear();
            NONE.clear();
        }
    }

    /**
     * Places what a pool element or {@code /place feature} names.
     *
     * @param feature a placed (or configured) feature's id, or the feature written out
     * @return true if something was placed; null when nothing installed has the feature, or it can't be read
     */
    @Nullable
    public static Boolean place(World world, BlockPos pos, Random random, JsonElement feature) {
        Feature f = find(feature);
        return f == null ? null : Boolean.valueOf(f.place(world, random, pos));
    }

    /** @return true if a pack's file (or one of vanilla's small ones) gives this feature and it can be read */
    public static boolean has(String id) {
        return find(new JsonPrimitive(id)) != null;
    }

    @Nullable
    private static Feature find(JsonElement feature) {
        // JigsawPools' lock, which its own clearCache holds when it calls ours.
        synchronized (JigsawPools.class) {
            String key = feature.isJsonPrimitive() ? ResourceIds.full(feature.getAsString()) : feature.toString();
            Feature known = PLACED.get(key);
            if (known != null || NONE.contains(key)) {
                return known;
            }
            Feature f = null;
            try {
                f = placed(feature, 0);
            } catch (RuntimeException e) {
                BackportCore.LOGGER.warn("Feature {} can't be placed: {}", key, e.getMessage());
            }
            if (f == null) {
                NONE.add(key);
            } else {
                PLACED.put(key, f);
            }
            return f;
        }
    }

    /** A placed feature: an id, or {@code feature} with its {@code placement}; null when no file has the id. */
    @Nullable
    private static Feature placed(JsonElement json, int depth) {
        if (depth > MAX_DEPTH) {
            throw new IllegalArgumentException("it includes itself");
        }
        if (json.isJsonPrimitive()) {
            String id = ResourceIds.full(json.getAsString());
            JsonObject file = JigsawPools.featureFile("worldgen/placed_feature", id);
            return file == null ? configured(json, depth + 1) : placed(file, depth + 1);
        }
        JsonObject o = json.getAsJsonObject();
        if (!o.has("feature")) {
            return configured(o, depth + 1);
        }
        Feature feature = configured(o.get("feature"), depth + 1);
        if (feature == null) {
            throw new Unsupported("no feature " + o.get("feature"));
        }
        JsonArray placement = o.has("placement") ? o.getAsJsonArray("placement") : new JsonArray();
        if (placement.size() == 0) {
            return feature;
        }
        List<FeaturePlacement.Modifier> modifiers = new ArrayList<FeaturePlacement.Modifier>();
        for (JsonElement e : placement) {
            modifiers.add(FeaturePlacement.modifier(e.getAsJsonObject()));
        }
        return (world, random, origin) -> through(world, random, origin, modifiers, 0, feature);
    }

    /** Today's {@code FeaturePlacer}: a place goes through every later modifier before the next one is taken. */
    private static boolean through(World world, Random random, BlockPos pos, List<FeaturePlacement.Modifier> modifiers, int at, Feature feature) {
        List<BlockPos> out = new ArrayList<BlockPos>();
        modifiers.get(at).modify(world, random, pos, out::add);
        boolean any = false;
        for (BlockPos p : out) {
            any |= at + 1 == modifiers.size() ? feature.place(world, random, p) : through(world, random, p, modifiers, at + 1, feature);
        }
        return any;
    }

    /** A feature: an id, or its {@code type} and settings ({@code config} before 26.3); null when nothing has the id. */
    @Nullable
    private static Feature configured(JsonElement json, int depth) {
        if (depth > MAX_DEPTH) {
            throw new IllegalArgumentException("it includes itself");
        }
        if (json.isJsonPrimitive()) {
            return byId(json, depth);
        }
        JsonObject root = json.getAsJsonObject();
        String type = ResourceIds.full(root.get("type").getAsString());
        JigsawPools.FeaturePlacer byType = JigsawPools.placer(type);
        if (byType != null) {
            return (world, random, pos) -> {
                byType.place(world, pos, random, json);
                return true;
            };
        }
        JsonObject o = root.has("config") && root.get("config").isJsonObject() ? root.getAsJsonObject("config") : root;
        switch (type) {
            case "minecraft:block_column":
                return column(o);
            case "minecraft:block_pile":
                return pile(FeatureBlocks.provider(o.get("state_provider")));
            case "minecraft:simple_block":
                return simpleBlock(FeatureBlocks.provider(o.get("to_place")), o.has("schedule_tick") && o.get("schedule_tick").getAsBoolean());
            case "minecraft:chorus_plant":
                return (world, random, pos) -> {
                    if (!world.isAirBlock(pos) || world.getBlockState(pos.down()).getBlock() != Blocks.END_STONE) {
                        return false;
                    }
                    BlockChorusFlower.generatePlant(world, pos, random, 8);
                    return true;
                };
            case "minecraft:no_op":
                return (world, random, pos) -> true;
            case "minecraft:overlay": {
                List<Feature> all = list(o.get("features"), depth);
                return (world, random, pos) -> {
                    boolean any = false;
                    for (Feature f : all) {
                        any |= f.place(world, random, pos);
                    }
                    return any;
                };
            }
            case "minecraft:sequence": {
                List<Feature> all = list(o.get("features"), depth);
                return (world, random, pos) -> {
                    for (Feature f : all) {
                        if (!f.place(world, random, pos)) {
                            return false;
                        }
                    }
                    return true;
                };
            }
            case "minecraft:random_selector":
                return randomSelector(o, depth);
            case "minecraft:simple_random_selector": {
                List<Feature> all = list(o.get("features"), depth);
                return (world, random, pos) -> all.get(random.nextInt(all.size())).place(world, random, pos);
            }
            case "minecraft:random_boolean_selector": {
                Feature yes = need(o.get("feature_true"), depth);
                Feature no = need(o.get("feature_false"), depth);
                return (world, random, pos) -> (random.nextBoolean() ? yes : no).place(world, random, pos);
            }
            case "minecraft:weighted_random_selector": {
                FeatureBlocks.Weights<Feature> all = new FeatureBlocks.Weights<Feature>();
                for (JsonElement e : o.getAsJsonArray("features")) {
                    all.add(need(e.getAsJsonObject().get("data"), depth), FeatureBlocks.weight(e.getAsJsonObject()));
                }
                return (world, random, pos) -> all.pick(random).place(world, random, pos);
            }
            default:
                throw new Unsupported("features of type " + type + " are not read");
        }
    }

    /** A feature by its name: a mod's own, a data pack's file, vanilla's, or the nearest 1.12.2 has. */
    @Nullable
    private static Feature byId(JsonElement json, int depth) {
        String id = ResourceIds.full(json.getAsString());
        JigsawPools.FeaturePlacer placer = JigsawPools.placer(id);
        if (placer != null) {
            return (world, random, pos) -> {
                placer.place(world, pos, random, json);
                return true;
            };
        }
        JsonObject file = JigsawPools.featureFile("worldgen/feature", id);
        if (file == null) {
            file = JigsawPools.featureFile("worldgen/configured_feature", id);
        }
        if (file == null && VANILLA.containsKey(id)) {
            file = new JsonParser().parse(VANILLA.get(id).replace('\'', '"')).getAsJsonObject();
        }
        if (file != null) {
            try {
                return configured(file, depth + 1);
            } catch (Unsupported e) {
                Feature own = legacy(id);
                if (own == null) {
                    throw e;
                }
                return own;
            }
        }
        return legacy(id);
    }

    /** The first feature whose chance comes up, or the default. */
    private static Feature randomSelector(JsonObject o, int depth) {
        List<Feature> all = new ArrayList<Feature>();
        List<Float> chances = new ArrayList<Float>();
        for (JsonElement e : o.getAsJsonArray("features")) {
            all.add(need(e.getAsJsonObject().get("feature"), depth));
            chances.add(e.getAsJsonObject().get("chance").getAsFloat());
        }
        Feature fallback = need(o.get("default"), depth);
        return (world, random, pos) -> {
            for (int i = 0; i < all.size(); i++) {
                if (random.nextFloat() < chances.get(i)) {
                    return all.get(i).place(world, random, pos);
                }
            }
            return fallback.place(world, random, pos);
        };
    }

    /** 1.12.2's own generator for a configured feature's id (a tree). */
    @Nullable
    private static Feature legacy(String id) {
        Supplier<WorldGenerator> gen =
                PlaceCommands.vanillaFeature(id);
        return gen == null ? null : (world, random, pos) -> gen.get().generate(world, random, pos);
    }

    private static Feature need(JsonElement json, int depth) {
        Feature f = placed(json, depth + 1);
        if (f == null) {
            throw new Unsupported("no feature " + json);
        }
        return f;
    }

    /**
     * Placed features, one or a list. One that can't be placed here is logged and takes its turn doing nothing, so the
     * others still place.
     */
    private static List<Feature> list(JsonElement json, int depth) {
        List<Feature> out = new ArrayList<Feature>();
        for (JsonElement e : json.isJsonArray() ? json.getAsJsonArray() : single(json)) {
            try {
                out.add(need(e, depth));
            } catch (Unsupported ex) {
                if (REPORTED.add(e.toString())) {
                    BackportCore.LOGGER.warn("Part of a feature is left out: {}", ex.getMessage());
                }
                out.add((world, random, pos) -> false);
            }
        }
        if (out.isEmpty()) {
            throw new IllegalArgumentException("no features");
        }
        return out;
    }

    private static Feature column(JsonObject o) {
        List<Ints> heights = new ArrayList<Ints>();
        List<FeatureBlocks.Provider> blocks = new ArrayList<FeatureBlocks.Provider>();
        for (JsonElement e : o.getAsJsonArray("layers")) {
            heights.add(ints(e.getAsJsonObject().get("height")));
            blocks.add(FeatureBlocks.provider(e.getAsJsonObject().get("provider")));
        }
        EnumFacing direction = direction(o.get("direction"));
        FeatureTests.Test allowed = FeatureTests.test(o.get("allowed_placement"));
        boolean tip = o.get("prioritize_tip").getAsBoolean();
        return (world, random, origin) -> {
            int[] layers = new int[heights.size()];
            int total = 0;
            for (int i = 0; i < layers.length; i++) {
                layers[i] = heights.get(i).sample(random);
                total += layers[i];
            }
            if (total == 0) {
                return false;
            }
            BlockPos next = origin.offset(direction);
            for (int y = 0; y < total; y++) {
                if (world.isOutsideBuildHeight(next) || !allowed.test(world, next)) {
                    truncate(layers, total, y, tip);
                    break;
                }
                next = next.offset(direction);
            }
            BlockPos pos = origin;
            for (int i = 0; i < layers.length; i++) {
                for (int y = 0; y < layers[i]; y++) {
                    set(world, pos, blocks.get(i).get(world, random, pos));
                    pos = pos.offset(direction);
                }
            }
            return true;
        };
    }

    /** {@code BlockColumnFeature.truncate}: which layers lose the blocks there was no room for. */
    static void truncate(int[] layers, int total, int height, boolean tip) {
        int remove = total - height;
        int step = tip ? 1 : -1;
        for (int i = tip ? 0 : layers.length - 1; i >= 0 && i < layers.length && remove > 0; i += step) {
            int off = Math.min(layers[i], remove);
            remove -= off;
            layers[i] -= off;
        }
    }

    private static Feature pile(FeatureBlocks.Provider provider) {
        return (world, random, origin) -> {
            if (origin.getY() < WorldHeights.minY(world) + 5) {
                return false;
            }
            int xr = 2 + random.nextInt(2);
            int zr = 2 + random.nextInt(2);
            // Today's BlockPos.betweenClosed: x fastest, then y, then z.
            for (int z = -zr; z <= zr; z++) {
                for (int y = 0; y <= 1; y++) {
                    for (int x = -xr; x <= xr; x++) {
                        boolean near = x * x + z * z <= random.nextFloat() * 10.0F - random.nextFloat() * 6.0F;
                        if (near || random.nextFloat() < 0.031) {
                            BlockPos pos = origin.add(x, y, z);
                            if (loaded(world, pos) && world.isAirBlock(pos) && onto(world, pos.down(), random)) {
                                set(world, pos, provider.get(world, random, pos));
                            }
                        }
                    }
                }
            }
            return true;
        };
    }

    private static boolean onto(World world, BlockPos below, Random random) {
        IBlockState state = world.getBlockState(below);
        return state.getBlock() == Blocks.GRASS_PATH ? random.nextBoolean() : sturdy(world, below, EnumFacing.UP);
    }

    private static Feature simpleBlock(FeatureBlocks.Provider provider, boolean tick) {
        return (world, random, pos) -> {
            if (!loaded(world, pos)) {
                return false;
            }
            FeatureBlocks.Named named = provider.get(world, random, pos);
            IBlockState state = named == null ? null : named.resolve().state;
            if (state == null || !survives(world, pos, state)) {
                return false;
            }
            if (state.getBlock() instanceof BlockDoublePlant) {
                IBlockState above = world.getBlockState(pos.up());
                if (above.getMaterial() != Material.AIR && !above.getBlock().isReplaceable(world, pos.up())) {
                    return false;
                }
                ((BlockDoublePlant) state.getBlock()).placeAt(world, pos, state.getValue(BlockDoublePlant.VARIANT), FLAGS);
            } else {
                set(world, pos, named);
            }
            if (tick) {
                world.scheduleUpdate(pos, world.getBlockState(pos).getBlock(), 1);
            }
            return true;
        };
    }

    private static boolean loaded(World world, BlockPos pos) {
        return !world.isOutsideBuildHeight(pos) && world.isBlockLoaded(pos, false);
    }

    private static void set(World world, BlockPos pos, @Nullable FeatureBlocks.Named block) {
        if (block == null || !loaded(world, pos)) {
            return;
        }
        ModernPalette.Resolved r = block.resolve();
        if (r.state == null) {
            return;
        }
        if (r.water && !r.state.getMaterial().isLiquid()) {
            Waterlogging.placeWithWater(world, pos, r.state, FLAGS);
        } else {
            Waterlogging.placeDry(world, pos, r.state, FLAGS);
        }
    }

    /** Today's {@code isFaceSturdy}. */
    static boolean sturdy(World world, BlockPos pos, EnumFacing side) {
        IBlockState state = world.getBlockState(pos);
        // A leaves block's shape is full, but today's leaves hold nothing up.
        return !(state.getBlock() instanceof BlockLeaves)
                && (state.isSideSolid(world, pos, side) || state.getBlockFaceShape(world, pos, side) == BlockFaceShape.SOLID);
    }

    /** Today's {@code canSurvive}: 1.12.2 asks it together with "may this spot be built over". */
    static boolean survives(World world, BlockPos pos, IBlockState state) {
        Block block = state.getBlock();
        if (block instanceof BlockDoublePlant) {
            IBlockState soil = world.getBlockState(pos.down());
            return soil.getBlock().canSustainPlant(soil, world, pos.down(), EnumFacing.UP, (BlockBush) block);
        }
        if (block instanceof BlockBush) {
            return ((BlockBush) block).canBlockStay(world, pos, state);
        }
        return !world.getBlockState(pos).getBlock().isReplaceable(world, pos) || block.canPlaceBlockAt(world, pos);
    }

    /** Today's {@code IntProvider}: a number, or a {@code type} (its settings under {@code value} before 1.20.5). */
    static Ints ints(JsonElement json) {
        if (json.isJsonPrimitive()) {
            int value = json.getAsInt();
            return random -> value;
        }
        JsonObject root = json.getAsJsonObject();
        String type = ResourceIds.full(root.get("type").getAsString());
        JsonObject o = root.has("value") && root.get("value").isJsonObject() ? root.getAsJsonObject("value") : root;
        if ("minecraft:constant".equals(type)) {
            int value = o.get("value").getAsInt();
            return random -> value;
        }
        if ("minecraft:weighted_list".equals(type)) {
            FeatureBlocks.Weights<Ints> all = new FeatureBlocks.Weights<Ints>();
            for (JsonElement e : o.getAsJsonArray("distribution")) {
                all.add(ints(e.getAsJsonObject().get("data")), FeatureBlocks.weight(e.getAsJsonObject()));
            }
            return random -> all.pick(random).sample(random);
        }
        // trapezoid writes min and max, the others min_inclusive and max_inclusive.
        int min = (o.has("min_inclusive") ? o.get("min_inclusive") : o.get("min")).getAsInt();
        int max = (o.has("max_inclusive") ? o.get("max_inclusive") : o.get("max")).getAsInt();
        if (max < min) {
            throw new IllegalArgumentException("max is below min in " + json);
        }
        switch (type) {
            case "minecraft:uniform":
                return random -> HeightProviders.betweenInclusive(random, min, max);
            case "minecraft:biased_to_bottom":
                return random -> min + random.nextInt(random.nextInt(max - min + 1) + 1);
            case "minecraft:clamped": {
                Ints source = ints(o.get("source"));
                return random -> MathHelper.clamp(source.sample(random), min, max);
            }
            case "minecraft:clamped_normal": {
                float mean = o.get("mean").getAsFloat();
                float deviation = o.get("deviation").getAsFloat();
                return random -> (int) MathHelper.clamp(mean + (float) random.nextGaussian() * deviation, min, max);
            }
            case "minecraft:trapezoid": {
                int plateau = o.has("plateau") ? o.get("plateau").getAsInt() : 0;
                int range = max - min;
                if (plateau == 0 && max == -min) {
                    return random -> random.nextInt(max + 1) - random.nextInt(max + 1);
                }
                if (plateau == range) {
                    return random -> HeightProviders.betweenInclusive(random, min, max);
                }
                int start = (range - plateau) / 2;
                int end = range - start;
                return random -> min + HeightProviders.betweenInclusive(random, 0, end) + HeightProviders.betweenInclusive(random, 0, start);
            }
            default:
                throw new Unsupported("number provider " + type + " is not read");
        }
    }

    static EnumFacing direction(JsonElement json) {
        EnumFacing way = EnumFacing.byName(json.getAsString());
        if (way == null) {
            throw new IllegalArgumentException("no direction " + json);
        }
        return way;
    }

    static List<JsonElement> single(JsonElement json) {
        return Arrays.asList(json);
    }

    static String strip(String tag) {
        return tag.startsWith("#") ? tag.substring(1) : tag;
    }
}
