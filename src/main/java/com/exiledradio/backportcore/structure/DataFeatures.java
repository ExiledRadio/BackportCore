package com.exiledradio.backportcore.structure;

import com.exiledradio.backportcore.BackportCore;
import com.exiledradio.backportcore.locate.BiomeLocate;
import com.exiledradio.backportcore.mcfunction.cmd.PlaceCommands;
import com.exiledradio.backportcore.tag.BlockTag;
import com.exiledradio.backportcore.tag.Tags;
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
import net.minecraft.block.BlockLiquid;
import net.minecraft.block.material.Material;
import net.minecraft.block.properties.IProperty;
import net.minecraft.block.state.BlockFaceShape;
import net.minecraft.block.state.IBlockState;
import net.minecraft.init.Blocks;
import net.minecraft.util.EnumFacing;
import net.minecraft.util.math.AxisAlignedBB;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.MathHelper;
import net.minecraft.util.math.Vec3i;
import net.minecraft.world.World;
import net.minecraft.world.WorldServer;
import net.minecraft.world.gen.feature.WorldGenerator;

import javax.annotation.Nullable;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.Set;
import java.util.function.Consumer;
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

    /** A feature, placed or configured. */
    interface Feature {
        boolean place(World world, Random random, BlockPos origin);
    }

    /** Today's {@code BlockPredicate}. */
    interface Test {
        boolean test(World world, BlockPos pos);
    }

    /** Today's {@code IntProvider}. */
    interface Ints {
        int sample(Random random);
    }

    /** Today's {@code PlacementModifier}. */
    interface Modifier {
        void modify(World world, Random random, BlockPos origin, Consumer<BlockPos> output);
    }

    /** Today's {@code BlockStateProvider}; null where it has no block for the place. */
    interface Provider {
        @Nullable
        Named get(World world, Random random, BlockPos pos);
    }

    /** A block by today's name and properties. */
    static final class Named {
        final String name;
        final Map<String, String> props;

        Named(String name, Map<String, String> props) {
            this.name = name;
            this.props = props;
        }

        Named with(String key, String value) {
            Map<String, String> p = new LinkedHashMap<String, String>(this.props);
            p.put(key, value);
            return new Named(this.name, p);
        }

        ModernPalette.Resolved resolve() {
            return ModernPalette.resolveUpToDate(this.name, this.props);
        }
    }

    /** A type this reader has no code for. */
    private static final class Unsupported extends IllegalArgumentException {
        Unsupported(String what) {
            super(what);
        }
    }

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

    // ---- features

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
        List<Modifier> modifiers = new ArrayList<Modifier>();
        for (JsonElement e : placement) {
            modifiers.add(modifier(e.getAsJsonObject()));
        }
        return (world, random, origin) -> through(world, random, origin, modifiers, 0, feature);
    }

    /** Today's {@code FeaturePlacer}: a place goes through every later modifier before the next one is taken. */
    private static boolean through(World world, Random random, BlockPos pos, List<Modifier> modifiers, int at, Feature feature) {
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
                return pile(provider(o.get("state_provider")));
            case "minecraft:simple_block":
                return simpleBlock(provider(o.get("to_place")), o.has("schedule_tick") && o.get("schedule_tick").getAsBoolean());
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
            case "minecraft:random_selector": {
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
                Weights<Feature> all = new Weights<Feature>();
                for (JsonElement e : o.getAsJsonArray("features")) {
                    all.add(need(e.getAsJsonObject().get("data"), depth), weight(e.getAsJsonObject()));
                }
                return (world, random, pos) -> all.pick(random).place(world, random, pos);
            }
            default:
                throw new Unsupported("features of type " + type + " are not read");
        }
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
        List<Provider> blocks = new ArrayList<Provider>();
        for (JsonElement e : o.getAsJsonArray("layers")) {
            heights.add(ints(e.getAsJsonObject().get("height")));
            blocks.add(provider(e.getAsJsonObject().get("provider")));
        }
        EnumFacing direction = direction(o.get("direction"));
        Test allowed = test(o.get("allowed_placement"));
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

    private static Feature pile(Provider provider) {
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

    private static Feature simpleBlock(Provider provider, boolean tick) {
        return (world, random, pos) -> {
            if (!loaded(world, pos)) {
                return false;
            }
            Named named = provider.get(world, random, pos);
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

    // ---- the world

    private static boolean loaded(World world, BlockPos pos) {
        return !world.isOutsideBuildHeight(pos) && world.isBlockLoaded(pos, false);
    }

    private static void set(World world, BlockPos pos, @Nullable Named block) {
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
    private static boolean sturdy(World world, BlockPos pos, EnumFacing side) {
        IBlockState state = world.getBlockState(pos);
        // A leaves block's shape is full, but today's leaves hold nothing up.
        return !(state.getBlock() instanceof BlockLeaves)
                && (state.isSideSolid(world, pos, side) || state.getBlockFaceShape(world, pos, side) == BlockFaceShape.SOLID);
    }

    /** Today's {@code canSurvive}: 1.12.2 asks it together with "may this spot be built over". */
    private static boolean survives(World world, BlockPos pos, IBlockState state) {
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

    // ---- placement

    private static Modifier modifier(JsonObject o) {
        String type = ResourceIds.full(o.get("type").getAsString());
        switch (type) {
            case "minecraft:block_predicate_filter": {
                Test test = test(o.get("predicate"));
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
            case "minecraft:surface_relative_threshold_filter": {
                String map = o.get("heightmap").getAsString();
                long min = o.has("min_inclusive") ? o.get("min_inclusive").getAsInt() : Integer.MIN_VALUE;
                long max = o.has("max_inclusive") ? o.get("max_inclusive").getAsInt() : Integer.MAX_VALUE;
                return filter((world, random, pos) -> {
                    long surface = height(world, map, pos);
                    return surface + min <= pos.getY() && pos.getY() <= surface + max;
                });
            }
            case "minecraft:surface_water_depth_filter": {
                int max = o.get("max_water_depth").getAsInt();
                return filter((world, random, pos) -> height(world, "WORLD_SURFACE", pos) - height(world, "OCEAN_FLOOR", pos) <= max);
            }
            case "minecraft:count": {
                Ints count = ints(o.get("count"));
                return (world, random, pos, out) -> {
                    for (int i = count.sample(random); i > 0; i--) {
                        out.accept(pos);
                    }
                };
            }
            case "minecraft:environment_scan": {
                EnumFacing way = direction(o.get("direction_of_search"));
                Test target = test(o.get("target_condition"));
                Test allowed = o.has("allowed_search_condition") ? test(o.get("allowed_search_condition")) : (world, pos) -> true;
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
                        out.accept(new BlockPos(pos.getX(), height.sample(random, DataStructures.terrain(world)), pos.getZ()));
            }
            case "minecraft:in_square":
                return (world, random, pos, out) -> {
                    int x = random.nextInt(16) + pos.getX();
                    int z = random.nextInt(16) + pos.getZ();
                    out.accept(new BlockPos(x, pos.getY(), z));
                };
            case "minecraft:offset": {
                Ints x = ints(o.get("x"));
                Ints y = ints(o.get("y"));
                Ints z = ints(o.get("z"));
                return (world, random, pos, out) -> {
                    int dx = x.sample(random);
                    int dy = y.sample(random);
                    out.accept(pos.add(dx, dy, z.sample(random)));
                };
            }
            case "minecraft:random_offset": {
                // Before 26.3.
                Ints xz = ints(o.get("xz_spread"));
                Ints y = ints(o.get("y_spread"));
                return (world, random, pos, out) -> {
                    int dx = xz.sample(random);
                    int dy = y.sample(random);
                    out.accept(pos.add(dx, dy, xz.sample(random)));
                };
            }
            case "minecraft:cuboid":
                return cuboid(ints(o.get("xz_size")), ints(o.get("y_size")), !o.has("include_edges") || o.get("include_edges").getAsBoolean(),
                        !o.has("include_interior") || o.get("include_interior").getAsBoolean());
            case "minecraft:randomly_selected": {
                List<Modifier> all = new ArrayList<Modifier>();
                for (JsonElement e : o.getAsJsonArray("placements")) {
                    all.add(modifier(e.getAsJsonObject()));
                }
                return (world, random, pos, out) -> all.get(random.nextInt(all.size())).modify(world, random, pos, out);
            }
            case "minecraft:fixed_placement": {
                List<BlockPos> all = new ArrayList<BlockPos>();
                for (JsonElement e : o.getAsJsonArray("positions")) {
                    all.add(new BlockPos(offset(e)));
                }
                return (world, random, pos, out) -> {
                    for (BlockPos p : all) {
                        if (p.getX() >> 4 == pos.getX() >> 4 && p.getZ() >> 4 == pos.getZ() >> 4) {
                            out.accept(p);
                        }
                    }
                };
            }
            default:
                throw new Unsupported("placement " + type + " is not read");
        }
    }

    private static Modifier cuboid(Ints xz, Ints tall, boolean edges, boolean inside) {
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

    private static Modifier filter(Feature keep) {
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

    // ---- predicates

    private static Test test(JsonElement json) {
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
            case "minecraft:any_of": {
                List<Test> all = new ArrayList<Test>();
                for (JsonElement e : o.getAsJsonArray("predicates")) {
                    all.add(test(e));
                }
                boolean any = type.endsWith("any_of");
                return (world, pos) -> {
                    for (Test t : all) {
                        if (t.test(world, pos) == any) {
                            return any;
                        }
                    }
                    return !any;
                };
            }
            case "minecraft:matching_blocks": {
                Blocky blocks = blocks(o.get("blocks"));
                return at(offset, (world, pos) -> blocks.holds(world.getBlockState(pos)));
            }
            case "minecraft:matching_block_tag": {
                Blocky blocks = blocks(new JsonPrimitive("#" + strip(o.get("tag").getAsString())));
                return at(offset, (world, pos) -> blocks.holds(world.getBlockState(pos)));
            }
            case "minecraft:matching_fluids": {
                Set<String> fluids = new HashSet<String>();
                for (JsonElement e : o.get("fluids").isJsonArray() ? o.getAsJsonArray("fluids") : single(o.get("fluids"))) {
                    fluids.add(ResourceIds.full(strip(e.getAsString())).replace("flowing_", ""));
                }
                return at(offset, (world, pos) -> {
                    Material m = world.getBlockState(pos).getMaterial();
                    String fluid = m == Material.LAVA ? "minecraft:lava"
                            : m == Material.WATER || Waterlogging.hasWaterSource(world, pos) ? "minecraft:water" : "minecraft:empty";
                    return fluids.contains(fluid);
                });
            }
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
                EnumFacing side = direction(o.get("direction"));
                return at(offset, (world, pos) -> sturdy(world, pos, side));
            }
            case "minecraft:solid":
                return at(offset, (world, pos) -> world.getBlockState(pos).getMaterial().isSolid());
            case "minecraft:replaceable":
                return at(offset, (world, pos) -> {
                    IBlockState s = world.getBlockState(pos);
                    return s.getMaterial() == Material.AIR || s.getBlock().isReplaceable(world, pos);
                });
            case "minecraft:would_survive": {
                Named block = named(o.get("state"));
                return at(offset, (world, pos) -> {
                    IBlockState state = block.resolve().state;
                    return state != null && survives(world, pos, state);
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
                    HeightProviders.Context c = DataStructures.terrain(world);
                    return pos.getY() >= min.resolve(c) && pos.getY() <= max.resolve(c);
                };
            }
            case "minecraft:volume_match": {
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
            default:
                throw new Unsupported("block predicate " + type + " is not read");
        }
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
            BlockTag tag = Tags.block(ResourceIds.full(strip(id)));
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

    // ---- block providers

    private static Provider provider(JsonElement json) {
        if (json.isJsonPrimitive() || !json.getAsJsonObject().has("type")) {
            Named block = named(json);
            return (world, random, pos) -> block;
        }
        JsonObject o = json.getAsJsonObject();
        String type = ResourceIds.full(o.get("type").getAsString());
        // 26.3 shortened every name.
        switch (type.replace("_block_state_provider", "").replace("_state_provider", "").replace("_block_provider", "")
                .replace("_provider", "")) {
            case "minecraft:simple": {
                Named block = named(o.get("state"));
                return (world, random, pos) -> block;
            }
            case "minecraft:weighted": {
                Weights<Named> all = new Weights<Named>();
                for (JsonElement e : o.getAsJsonArray("entries")) {
                    all.add(named(e.getAsJsonObject().get("data")), weight(e.getAsJsonObject()));
                }
                return (world, random, pos) -> all.pick(random);
            }
            case "minecraft:rotated": {
                Provider of = provider(o.get("state"));
                EnumFacing fixed = o.has("direction") ? direction(o.get("direction")) : null;
                return (world, random, pos) -> {
                    EnumFacing way = fixed != null ? fixed : EnumFacing.VALUES[random.nextInt(6)];
                    Named block = of.get(world, random, pos);
                    if (block == null) {
                        return null;
                    }
                    if (!block.props.containsKey("facing")) {
                        block = block.with("axis", way.getAxis().getName());
                    }
                    return block.props.containsKey("axis") && !block.props.containsKey("facing") ? block : block.with("facing", way.getName());
                };
            }
            case "minecraft:random_block":
            case "minecraft:random": {
                List<Named> all = new ArrayList<Named>();
                for (JsonElement e : o.get("blocks").isJsonArray() ? o.getAsJsonArray("blocks") : single(o.get("blocks"))) {
                    if (e.getAsString().startsWith("#")) {
                        throw new Unsupported("a random block of a tag is not read");
                    }
                    all.add(named(e));
                }
                return (world, random, pos) -> all.get(random.nextInt(all.size()));
            }
            case "minecraft:randomized_int": {
                Provider of = provider(o.get("source"));
                String property = o.get("property").getAsString();
                Ints values = ints(o.get("values"));
                return (world, random, pos) -> {
                    Named block = of.get(world, random, pos);
                    return block == null ? null : block.with(property, String.valueOf(values.sample(random)));
                };
            }
            case "minecraft:rule_based": {
                List<Test> tests = new ArrayList<Test>();
                List<Provider> then = new ArrayList<Provider>();
                for (JsonElement e : o.getAsJsonArray("rules")) {
                    tests.add(test(e.getAsJsonObject().get("if_true")));
                    then.add(provider(e.getAsJsonObject().get("then")));
                }
                Provider fallback = o.has("fallback") ? provider(o.get("fallback")) : null;
                return (world, random, pos) -> {
                    for (int i = 0; i < tests.size(); i++) {
                        if (tests.get(i).test(world, pos)) {
                            Named block = then.get(i).get(world, random, pos);
                            if (block != null) {
                                return block;
                            }
                        }
                    }
                    return fallback == null ? null : fallback.get(world, random, pos);
                };
            }
            case "minecraft:copy_properties": {
                Provider of = provider(o.get("source"));
                return (world, random, pos) -> {
                    Named block = of.get(world, random, pos);
                    if (block != null) {
                        for (Map.Entry<IProperty<?>, Comparable<?>> e : world.getBlockState(pos).getProperties().entrySet()) {
                            block = block.with(e.getKey().getName(), String.valueOf(e.getValue()));
                        }
                    }
                    return block;
                };
            }
            default:
                throw new Unsupported("block provider " + type + " is not read");
        }
    }

    private static Named named(JsonElement json) {
        JsonObject state = ModernProcessors.state(json);
        String name = ResourceIds.full(ModernProcessors.stateName(state));
        Map<String, String> props = new LinkedHashMap<String, String>();
        JsonObject p = state.has("Properties") ? state.getAsJsonObject("Properties") : null;
        if (p != null) {
            for (Map.Entry<String, JsonElement> e : p.entrySet()) {
                props.put(e.getKey(), e.getValue().getAsString());
            }
        }
        return new Named(name, props);
    }

    // ---- numbers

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
            Weights<Ints> all = new Weights<Ints>();
            for (JsonElement e : o.getAsJsonArray("distribution")) {
                all.add(ints(e.getAsJsonObject().get("data")), weight(e.getAsJsonObject()));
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

    /** Today's {@code WeightedList}: one draw. */
    private static final class Weights<T> {
        private final List<T> values = new ArrayList<T>();
        private final List<Integer> weights = new ArrayList<Integer>();
        private int total;

        void add(T value, int weight) {
            this.values.add(value);
            this.weights.add(weight);
            this.total += weight;
        }

        T pick(Random random) {
            int at = random.nextInt(this.total);
            for (int i = 0; i < this.values.size(); i++) {
                at -= this.weights.get(i);
                if (at < 0) {
                    return this.values.get(i);
                }
            }
            throw new IllegalStateException();
        }
    }

    private static int weight(JsonObject o) {
        return o.has("weight") ? o.get("weight").getAsInt() : 1;
    }

    private static EnumFacing direction(JsonElement json) {
        EnumFacing way = EnumFacing.byName(json.getAsString());
        if (way == null) {
            throw new IllegalArgumentException("no direction " + json);
        }
        return way;
    }

    private static Vec3i offset(JsonElement json) {
        JsonArray a = json.getAsJsonArray();
        return new Vec3i(a.get(0).getAsInt(), a.get(1).getAsInt(), a.get(2).getAsInt());
    }

    private static List<JsonElement> single(JsonElement json) {
        return Arrays.asList(json);
    }

    private static String strip(String tag) {
        return tag.startsWith("#") ? tag.substring(1) : tag;
    }
}
