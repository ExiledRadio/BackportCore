package com.exiledradio.backportcore.structure;

import com.exiledradio.backportcore.BackportCore;
import com.exiledradio.backportcore.catalog.Catalog;
import com.exiledradio.backportcore.mcfunction.nbt.Snbt;
import com.exiledradio.backportcore.tag.BlockTag;
import com.exiledradio.backportcore.tag.Tags;
import com.exiledradio.backportcore.util.ResourceIds;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonPrimitive;

import net.minecraft.block.BlockLiquid;
import net.minecraft.block.material.Material;
import net.minecraft.block.state.IBlockState;
import net.minecraft.init.Blocks;
import net.minecraft.nbt.NBTException;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.util.ResourceLocation;
import net.minecraft.util.math.BlockPos;
import net.minecraft.world.World;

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
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.IntBinaryOperator;
import java.util.function.Predicate;

/**
 * Today's structure processors as Mojang's data files write them ({@code worldgen/processor_list}),
 * read into {@link TemplateProcessor}s, plus the ones ruined portals build in code.
 *
 * <p>Each works as 1.16.5's does, random for random: a processor draws from its own random seeded
 * by the block's world position ({@code new Random(Mth.getSeed(pos))}), so the same block always
 * comes out the same, whichever chunk places it. Types read: {@code rule} (with
 * {@code always_true}, {@code block_match}, {@code blockstate_match}, {@code tag_match},
 * {@code random_block_match}, {@code random_blockstate_match} tests and {@code always_true},
 * {@code linear_pos}, {@code axis_aligned_linear_pos} position tests), {@code block_ignore},
 * {@code block_rot}, {@code gravity}, {@code block_age}, {@code blackstone_replace},
 * {@code lava_submerged_block}, {@code protected_blocks}, {@code jigsaw_replacement} and {@code nop} (both of which
 * {@link ModernTemplate} does already). {@code capped} works on a whole piece, so a structure's own code applies it
 * (Trails &amp; Tales' trail ruins). An unknown type is logged once and skipped.
 */
public final class ModernProcessors {

    private static final Map<String, Set<String>> TAGS = new HashMap<String, Set<String>>();
    private static final Set<String> REPORTED = Collections.synchronizedSet(new HashSet<String>());

    static {
        List<String> doors = new ArrayList<String>();
        for (String wood : new String[] {"oak", "spruce", "birch", "jungle", "acacia", "dark_oak", "crimson", "warped"}) {
            doors.add("minecraft:" + wood + "_door");
        }
        doors.add("minecraft:iron_door");
        TAGS.put("minecraft:doors", new HashSet<String>(doors));
    }

    private ModernProcessors() {
    }

    /** Adds block names to a tag that {@code tag_match} tests read (1.16's {@code minecraft:doors} is built in). */
    public static synchronized void tag(String tag, String... modernNames) {
        Set<String> names = TAGS.computeIfAbsent(ResourceIds.full(tag), k -> new HashSet<String>());
        for (String name : modernNames) {
            names.add(ResourceIds.full(name));
        }
    }

    // ---- the processor list

    /** A processor list read from a file: its processors, built per piece (position tests need the structure's pivot). */
    public static final class ProcessorList {
        final List<Spec> specs;
        @Nullable
        final Gravity gravity;
        /** Every processor in the file's order, for data packs' pieces. */
        private final List<StepSpec> steps;

        ProcessorList(List<Spec> specs, @Nullable Gravity gravity) {
            this(specs, gravity, Collections.<StepSpec>emptyList());
        }

        ProcessorList(List<Spec> specs, @Nullable Gravity gravity, List<StepSpec> steps) {
            this.specs = specs;
            this.gravity = gravity;
            this.steps = steps;
        }

        /** @return the list as today's game runs it over a whole piece ({@link ModernTemplate#placeElement}) */
        List<Step> steps(BlockPos pivot) {
            List<Step> out = new ArrayList<Step>(this.steps.size() + 2);
            for (StepSpec s : this.steps) {
                out.add(s.build(pivot));
            }
            return out;
        }

        /**
         * @param pivot today's placement pivot: the middle of the structure's first piece at its floor
         *              ({@code StructureStart.placeInChunk})
         */
        public List<TemplateProcessor> build(BlockPos pivot) {
            List<TemplateProcessor> out = new ArrayList<TemplateProcessor>(this.specs.size());
            for (Spec spec : this.specs) {
                out.add(spec.build(pivot));
            }
            return out;
        }

        /** @return the list's gravity processor ({@code terrain_matching}'s), or null */
        @Nullable
        public Gravity gravity() {
            return this.gravity;
        }

        public boolean isEmpty() {
            return this.specs.isEmpty() && this.gravity == null;
        }
    }

    /** Today's gravity processor: blocks follow the ground. */
    public static final class Gravity {
        public final String heightmap;
        public final int offset;

        Gravity(String heightmap, int offset) {
            this.heightmap = heightmap;
            this.offset = offset;
        }
    }

    interface Spec {
        TemplateProcessor build(BlockPos pivot);
    }

    interface StepSpec {
        Step build(BlockPos pivot);
    }

    /** A template's block on its way into the world: today's {@code StructureBlockInfo} and its place in the file. */
    static final class Placing {
        final BlockPos local;
        BlockPos pos;
        TemplateBlock block;

        Placing(BlockPos local, BlockPos pos, TemplateBlock block) {
            this.local = local;
            this.pos = pos;
            this.block = block;
        }
    }

    /**
     * Today's {@code StructureProcessor}: changes or moves a block, then, once every block has been through the list,
     * may look at all of them. Processors see what the ones before them made of the block, its position included.
     */
    interface Step {
        /** @return false to leave the block out */
        boolean process(World world, Placing p);

        /** {@code evaluatesEntirePieceState}: the blocks outside the chunk are processed too. */
        default boolean wholePiece() {
            return false;
        }

        /** {@code finalizeProcessing}. */
        default void finish(World world, BlockPos origin, List<Placing> all) {
        }
    }

    /** A processor of the older, block by block kind as a step. */
    private static Step step(TemplateProcessor processor) {
        return (world, p) -> {
            TemplateBlock b = processor.process(world, p.pos, p.block, null);
            if (b == null) {
                return false;
            }
            p.block = b;
            return true;
        };
    }

    /** Today's {@code GravityProcessor}: the block's own height in the file above the heightmap at its column. */
    static Step gravity(IntBinaryOperator surface, int offset) {
        return (world, p) -> {
            p.pos = new BlockPos(p.pos.getX(), surface.applyAsInt(p.pos.getX(), p.pos.getZ()) + offset + p.local.getY(), p.pos.getZ());
            return true;
        };
    }

    /** Today's {@code CappedProcessor}: its delegate changes at most {@code limit} blocks of the piece, picked at random. */
    private static Step capped(Step delegate, DataFeatures.Ints limit) {
        return new Step() {
            @Override
            public boolean process(World world, Placing p) {
                return true;
            }

            @Override
            public boolean wholePiece() {
                return true;
            }

            @Override
            public void finish(World world, BlockPos origin, List<Placing> all) {
                if (all.isEmpty()) {
                    return;
                }
                // RandomSource.create(seed).forkPositional().at(position)
                Random random = new Random(ModernTemplate.positionSeed(origin) ^ new Random(world.getSeed()).nextLong());
                int max = Math.min(limit.sample(random), all.size());
                if (max < 1) {
                    return;
                }
                int[] order = new int[all.size()];
                for (int i = 0; i < order.length; i++) {
                    order[i] = i;
                }
                for (int i = order.length; i > 1; i--) {
                    int j = random.nextInt(i);
                    int was = order[i - 1];
                    order[i - 1] = order[j];
                    order[j] = was;
                }
                int replaced = 0;
                for (int i = 0; i < order.length && replaced < max; i++) {
                    Placing p = all.get(order[i]);
                    Placing copy = new Placing(p.local, p.pos, p.block);
                    if (delegate.process(world, copy) && !(copy.pos.equals(p.pos) && copy.block.same(p.block))) {
                        replaced++;
                        p.pos = copy.pos;
                        p.block = copy.block;
                    }
                }
            }
        };
    }

    static final ProcessorList EMPTY = new ProcessorList(Collections.<Spec>emptyList(), null);

    /**
     * Reads a processor list as a pool element's {@code processors} field has it: a list's id, an
     * object with a {@code processors} array, or the array itself.
     */
    public static ProcessorList parse(@Nullable JsonElement json) {
        if (json == null || json.isJsonNull()) {
            return EMPTY;
        }
        if (json.isJsonPrimitive()) {
            return JigsawPools.processorList(new ResourceLocation(json.getAsString()));
        }
        JsonArray array = json.isJsonArray() ? json.getAsJsonArray()
                : json.getAsJsonObject().has("processors") ? json.getAsJsonObject().getAsJsonArray("processors") : new JsonArray();
        List<Spec> specs = new ArrayList<Spec>();
        List<StepSpec> steps = new ArrayList<StepSpec>();
        Gravity gravity = null;
        for (JsonElement e : array) {
            JsonObject p = e.getAsJsonObject();
            StepSpec step = stepSpec(p);
            if (step != null) {
                steps.add(step);
            }
            String type = ResourceIds.full(string(p, "processor_type", "minecraft:nop"));
            switch (type) {
                case "minecraft:rule":
                    specs.add(rule(p.getAsJsonArray("rules")));
                    break;
                case "minecraft:block_ignore": {
                    Set<String> names = new HashSet<String>();
                    for (JsonElement b : p.getAsJsonArray("blocks")) {
                        names.add(ResourceIds.full(state(b).get("Name").getAsString()));
                    }
                    specs.add(pivot -> (world, pos, block, random) -> names.contains(block.name()) ? null : block);
                    break;
                }
                case "minecraft:block_rot": {
                    float integrity = p.has("integrity") ? p.get("integrity").getAsFloat() : 1.0F;
                    specs.add(pivot -> blockRot(integrity));
                    break;
                }
                case "minecraft:gravity":
                    gravity = new Gravity(string(p, "heightmap", "WORLD_SURFACE_WG"), p.has("offset") ? p.get("offset").getAsInt() : 0);
                    break;
                case "minecraft:block_age": {
                    float mossiness = p.get("mossiness").getAsFloat();
                    specs.add(pivot -> blockAge(mossiness));
                    break;
                }
                case "minecraft:blackstone_replace":
                    specs.add(pivot -> blackstoneReplace());
                    break;
                case "minecraft:lava_submerged_block":
                    specs.add(pivot -> lavaSubmerged());
                    break;
                case "minecraft:protected_blocks": {
                    // What stands in the world there and is in the tag is never replaced (1.18's
                    // ProtectedBlockProcessor). An unloaded position is left to the block: no chunk is loaded for it.
                    BlockTag tag = Tags.block(string(p, "value", "minecraft:features_cannot_replace"));
                    specs.add(pivot -> (world, pos, block, random) ->
                            world.isBlockLoaded(pos) && tag.contains(world.getBlockState(pos)) ? null : block);
                    break;
                }
                case "minecraft:capped":
                    // Applies its delegate to a few of a whole piece's blocks: a step over the piece, which Core's
                    // block-by-block processors cannot take. Trails & Tales applies the trail ruins' own.
                    if (REPORTED.add(type)) {
                        BackportCore.LOGGER.debug("Structure processor {} is left to the structure's own code.", type);
                    }
                    break;
                case "minecraft:jigsaw_replacement":
                case "minecraft:nop":
                    break;
                default:
                    if (REPORTED.add(type)) {
                        BackportCore.LOGGER.warn("Structure processor {} is not supported; it is skipped.", type);
                    }
            }
        }
        return new ProcessorList(specs, gravity, steps);
    }

    /** One processor for {@link ProcessorList#steps}, or null for one with nothing to do. */
    @Nullable
    private static StepSpec stepSpec(JsonObject p) {
        String type = ResourceIds.full(string(p, "processor_type", "minecraft:nop"));
        switch (type) {
            case "minecraft:rule": {
                List<Rule> list = rules(p.getAsJsonArray("rules"));
                return pivot -> (world, b) -> {
                    Random r = new Random(ModernTemplate.positionSeed(b.pos));
                    for (Rule rule : list) {
                        if (rule.input.test(b.block, b.pos, r) && (rule.anywhere || rule.location.test(here(world, b.pos), b.pos, r))
                                && rule.position.test(b.pos, pivot, r)) {
                            b.block = rule.apply(b.block, r);
                            return true;
                        }
                    }
                    return true;
                };
            }
            case "minecraft:capped": {
                StepSpec delegate = stepSpec(p.getAsJsonObject("delegate"));
                DataFeatures.Ints limit = DataFeatures.ints(p.get("limit"));
                return delegate == null ? null : pivot -> capped(delegate.build(pivot), limit);
            }
            case "minecraft:gravity": {
                String heightmap = string(p, "heightmap", "WORLD_SURFACE_WG");
                int offset = p.has("offset") ? p.get("offset").getAsInt() : 0;
                return pivot -> (world, b) -> gravity((x, z) -> FeaturePlacement.height(world, heightmap, new BlockPos(x, 0, z)), offset)
                        .process(world, b);
            }
            case "minecraft:block_rot": {
                float integrity = p.has("integrity") ? p.get("integrity").getAsFloat() : 1.0F;
                Predicate<TemplateBlock> rottable = p.has("rottable_blocks") ? holders(p.get("rottable_blocks")) : b -> true;
                return pivot -> (world, b) -> !rottable.test(b.block)
                        || new Random(ModernTemplate.positionSeed(b.pos)).nextFloat() <= integrity;
            }
            case "minecraft:protected_blocks": {
                // What stands in the world there and is one of them is never replaced.
                FeatureTests.Blocky blocks = FeatureTests.blocks(p.has("value") ? p.get("value")
                        : new JsonPrimitive("#minecraft:features_cannot_replace"));
                return pivot -> (world, b) -> !blocks.holds(here(world, b.pos));
            }
            case "minecraft:block_ignore": {
                Set<String> names = new HashSet<String>();
                for (JsonElement b : p.getAsJsonArray("blocks")) {
                    names.add(ResourceIds.full(state(b).get("Name").getAsString()));
                }
                return pivot -> (world, b) -> !names.contains(b.block.name());
            }
            case "minecraft:block_age": {
                float mossiness = p.get("mossiness").getAsFloat();
                return pivot -> step(blockAge(mossiness));
            }
            case "minecraft:blackstone_replace":
                return pivot -> step(blackstoneReplace());
            case "minecraft:lava_submerged_block":
                return pivot -> (world, b) -> !world.isBlockLoaded(b.pos) || step(lavaSubmerged()).process(world, b);
            default:
                return null;
        }
    }

    /** The block in the world, for a test: air in a chunk that is not there yet (none is loaded for it). */
    private static IBlockState here(World world, BlockPos pos) {
        return world.isBlockLoaded(pos) ? world.getBlockState(pos) : Blocks.AIR.getDefaultState();
    }

    /** Today's holder set of blocks ({@code #tag}, an id or a list of ids) over a template's blocks. */
    private static Predicate<TemplateBlock> holders(JsonElement json) {
        if (json.isJsonArray()) {
            Set<String> names = new HashSet<String>();
            for (JsonElement e : json.getAsJsonArray()) {
                names.add(ResourceIds.full(e.getAsString()));
            }
            return b -> names.contains(b.name());
        }
        String id = json.getAsString();
        if (id.startsWith("#")) {
            String tag = ResourceIds.full(id.substring(1));
            return b -> inTag(tag, b.name());
        }
        String name = ResourceIds.full(id);
        return b -> b.name().equals(name);
    }

    // ---- rule

    private interface StateTest {
        boolean test(TemplateBlock block, BlockPos pos, Random random);
    }

    private interface WorldTest {
        boolean test(IBlockState state, BlockPos pos, Random random);
    }

    private interface PosTest {
        boolean test(BlockPos global, BlockPos pivot, Random random);
    }

    private static final class Rule {
        final StateTest input;
        final WorldTest location;
        final PosTest position;
        final String output;
        @Nullable
        final NBTTagCompound nbt;
        /** True where {@link #location} looks at nothing, so the world is not read. */
        final boolean anywhere;
        /** Today's {@code block_entity_modifier}, or null for {@code passthrough}. */
        @Nullable
        final JsonObject modifier;

        Rule(StateTest input, WorldTest location, PosTest position, String output, @Nullable NBTTagCompound nbt, boolean anywhere,
             @Nullable JsonObject modifier) {
            this.anywhere = anywhere;
            this.modifier = modifier;
            this.input = input;
            this.location = location;
            this.position = position;
            this.output = output;
            this.nbt = nbt;
        }

        /** The output state and its tile data: today's default keeps what the block had. */
        TemplateBlock apply(TemplateBlock block, Random random) {
            NBTTagCompound tile = this.nbt != null ? this.nbt.copy() : block.tile();
            switch (this.modifier == null ? "" : ResourceIds.full(string(this.modifier, "type", "minecraft:passthrough"))) {
                case "minecraft:clear":
                    tile = new NBTTagCompound();
                    break;
                case "minecraft:append_static":
                    tile = tile == null ? new NBTTagCompound() : tile;
                    JsonElement data = this.modifier.get("data");
                    try {
                        tile.merge(Snbt.ofPack(data.isJsonPrimitive() ? data.getAsString() : data.toString()));
                    } catch (NBTException e) {
                        if (REPORTED.add(data.toString())) {
                            BackportCore.LOGGER.warn("A rule processor's block_entity_modifier could not be read: {}", data, e);
                        }
                    }
                    break;
                case "minecraft:append_loot":
                    tile = tile == null ? new NBTTagCompound() : tile;
                    tile.setString("LootTable", ResourceIds.full(this.modifier.get("loot_table").getAsString()));
                    tile.setLong("LootTableSeed", random.nextLong());
                    break;
                default:
            }
            return block.become(this.output, tile);
        }
    }

    private static List<Rule> rules(JsonArray rules) {
        List<Rule> list = new ArrayList<Rule>();
        for (JsonElement e : rules) {
            JsonObject r = e.getAsJsonObject();
            NBTTagCompound nbt = null;
            if (r.has("output_nbt")) {
                try {
                    JsonElement n = r.get("output_nbt");
                    nbt = Snbt.ofPack(n.isJsonPrimitive() ? n.getAsString() : n.toString());
                } catch (Exception ex) {
                    BackportCore.LOGGER.warn("A rule processor's output_nbt could not be read: {}", r.get("output_nbt"), ex);
                }
            }
            list.add(new Rule(stateTest(r.getAsJsonObject("input_predicate")), worldTest(r.getAsJsonObject("location_predicate")),
                    posTest(r.has("position_predicate") ? r.getAsJsonObject("position_predicate") : null),
                    stateText(state(r.get("output_state"))), nbt,
                    "minecraft:always_true".equals(ResourceIds.full(string(r.getAsJsonObject("location_predicate"), "predicate_type",
                            "minecraft:always_true"))), r.has("block_entity_modifier") ? r.getAsJsonObject("block_entity_modifier") : null));
        }
        return list;
    }

    private static Spec rule(JsonArray rules) {
        List<Rule> list = rules(rules);
        return pivot -> (world, pos, block, random) -> {
            // Today's RuleProcessor: one random per block, from its position; the world block where it goes.
            Random r = new Random(ModernTemplate.positionSeed(pos));
            IBlockState here = world.getBlockState(pos);
            for (Rule rule : list) {
                if (rule.input.test(block, pos, r) && rule.location.test(here, pos, r) && rule.position.test(pos, pivot, r)) {
                    TemplateBlock out = block.replacedBy(rule.output);
                    return rule.nbt == null ? out : out.withTile(rule.nbt);
                }
            }
            return block;
        };
    }

    private static boolean within(JsonObject p, BlockPos pos) {
        return p.get("min_inclusive").getAsInt() <= pos.getY() && pos.getY() <= p.get("max_inclusive").getAsInt();
    }

    private static StateTest stateTest(JsonObject p) {
        String type = ResourceIds.full(string(p, "predicate_type", "minecraft:always_true"));
        switch (type) {
            case "minecraft:all_of":
            case "minecraft:any_of": {
                List<StateTest> all = new ArrayList<StateTest>();
                for (JsonElement e : p.getAsJsonArray("rules")) {
                    all.add(stateTest(e.getAsJsonObject()));
                }
                boolean any = type.endsWith("any_of");
                return (b, pos, r) -> {
                    for (StateTest t : all) {
                        if (t.test(b, pos, r) == any) {
                            return any;
                        }
                    }
                    return !any;
                };
            }
            case "minecraft:not": {
                StateTest not = stateTest(p.getAsJsonObject("rule"));
                return (b, pos, r) -> !not.test(b, pos, r);
            }
            case "minecraft:height_match":
                return (b, pos, r) -> within(p, pos);
            case "minecraft:block_match": {
                String name = ResourceIds.full(p.get("block").getAsString());
                return (b, pos, r) -> b.name().equals(name);
            }
            case "minecraft:random_block_match": {
                String name = ResourceIds.full(p.get("block").getAsString());
                float chance = p.get("probability").getAsFloat();
                return (b, pos, r) -> b.name().equals(name) && r.nextFloat() < chance;
            }
            case "minecraft:blockstate_match": {
                JsonObject s = state(p.get("block_state"));
                String name = ResourceIds.full(s.get("Name").getAsString());
                Map<String, String> props = props(s);
                return (b, pos, r) -> b.name().equals(name) && sameProps(b.props(), props);
            }
            case "minecraft:random_blockstate_match": {
                JsonObject s = state(p.get("block_state"));
                String name = ResourceIds.full(s.get("Name").getAsString());
                Map<String, String> props = props(s);
                float chance = p.get("probability").getAsFloat();
                return (b, pos, r) -> b.name().equals(name) && sameProps(b.props(), props) && r.nextFloat() < chance;
            }
            case "minecraft:tag_match": {
                String tag = ResourceIds.full(p.get("tag").getAsString());
                return (b, pos, r) -> inTag(tag, b.name());
            }
            case "minecraft:always_true":
                return (b, pos, r) -> true;
            default:
                unknown(type);
                return (b, pos, r) -> false;
        }
    }

    /** Tests on the block already in the world, a 1.12.2 state: compared with the test's block as Core reads it. */
    private static WorldTest worldTest(JsonObject p) {
        String type = ResourceIds.full(string(p, "predicate_type", "minecraft:always_true"));
        switch (type) {
            case "minecraft:all_of":
            case "minecraft:any_of": {
                List<WorldTest> all = new ArrayList<WorldTest>();
                for (JsonElement e : p.getAsJsonArray("rules")) {
                    all.add(worldTest(e.getAsJsonObject()));
                }
                boolean any = type.endsWith("any_of");
                return (s, pos, r) -> {
                    for (WorldTest t : all) {
                        if (t.test(s, pos, r) == any) {
                            return any;
                        }
                    }
                    return !any;
                };
            }
            case "minecraft:not": {
                WorldTest not = worldTest(p.getAsJsonObject("rule"));
                return (s, pos, r) -> !not.test(s, pos, r);
            }
            case "minecraft:height_match":
                return (s, pos, r) -> within(p, pos);
            case "minecraft:tag_match": {
                FeatureTests.Blocky blocks = FeatureTests.blocks(new JsonPrimitive(
                        "#" + ResourceIds.full(p.get("tag").getAsString())));
                return (s, pos, r) -> blocks.holds(s);
            }
            case "minecraft:always_true":
                return (s, pos, r) -> true;
            case "minecraft:block_match":
            case "minecraft:random_block_match": {
                String name = ResourceIds.full(p.get("block").getAsString());
                float chance = p.has("probability") ? p.get("probability").getAsFloat() : 2.0F;
                return (s, pos, r) -> sameBlock(s, name) && (chance > 1.0F || r.nextFloat() < chance);
            }
            case "minecraft:blockstate_match":
            case "minecraft:random_blockstate_match": {
                String text = stateText(state(p.get("block_state")));
                float chance = p.has("probability") ? p.get("probability").getAsFloat() : 2.0F;
                return (s, pos, r) -> {
                    IBlockState want = ModernPalette.state(text);
                    return want != null && s == want && (chance > 1.0F || r.nextFloat() < chance);
                };
            }
            default:
                unknown(type);
                return (s, pos, r) -> false;
        }
    }

    static boolean sameBlock(IBlockState state, String modernName) {
        switch (modernName) {
            case "minecraft:air":
            case "minecraft:cave_air":
            case "minecraft:void_air":
                return state.getMaterial() == Material.AIR;
            case "minecraft:water":
                return state.getMaterial() == Material.WATER && state.getBlock() instanceof BlockLiquid;
            case "minecraft:lava":
                return state.getMaterial() == Material.LAVA && state.getBlock() instanceof BlockLiquid;
            default:
                IBlockState want = ModernPalette.state(modernName);
                return want != null && want.getBlock() == state.getBlock();
        }
    }

    private static PosTest posTest(@Nullable JsonObject p) {
        if (p == null) {
            return (g, pv, r) -> true;
        }
        String type = ResourceIds.full(string(p, "predicate_type", "minecraft:always_true"));
        switch (type) {
            case "minecraft:always_true":
                return (g, pv, r) -> true;
            case "minecraft:linear_pos": {
                float minChance = f(p, "min_chance", 0.0F);
                float maxChance = f(p, "max_chance", 0.0F);
                int minDist = p.has("min_dist") ? p.get("min_dist").getAsInt() : 0;
                int maxDist = p.has("max_dist") ? p.get("max_dist").getAsInt() : 0;
                return (g, pv, r) -> {
                    int d = Math.abs(g.getX() - pv.getX()) + Math.abs(g.getY() - pv.getY()) + Math.abs(g.getZ() - pv.getZ());
                    return r.nextFloat() <= clampedLerp(minChance, maxChance, inverseLerp(d, minDist, maxDist));
                };
            }
            case "minecraft:axis_aligned_linear_pos": {
                float minChance = f(p, "min_chance", 0.0F);
                float maxChance = f(p, "max_chance", 0.0F);
                int minDist = p.has("min_dist") ? p.get("min_dist").getAsInt() : 0;
                int maxDist = p.has("max_dist") ? p.get("max_dist").getAsInt() : 0;
                String axis = string(p, "axis", "y");
                return (g, pv, r) -> {
                    int d = "x".equals(axis) ? Math.abs(g.getX() - pv.getX())
                            : "z".equals(axis) ? Math.abs(g.getZ() - pv.getZ()) : Math.abs(g.getY() - pv.getY());
                    return r.nextFloat() <= clampedLerp(minChance, maxChance, inverseLerp(d, minDist, maxDist));
                };
            }
            default:
                unknown(type);
                return (g, pv, r) -> false;
        }
    }

    private static double inverseLerp(double value, double min, double max) {
        return (value - min) / (max - min);
    }

    private static double clampedLerp(double a, double b, double t) {
        return t < 0.0D ? a : t > 1.0D ? b : a + t * (b - a);
    }

    // ---- processors built in code (ruined portals)

    /** Today's {@code block_rot}: each block kept with this chance, from its position's random. */
    public static TemplateProcessor blockRot(float integrity) {
        return (world, pos, block, random) -> {
            Random r = new Random(ModernTemplate.positionSeed(pos));
            return integrity < 1.0F && !(r.nextFloat() <= integrity) ? null : block;
        };
    }

    private static final String[] HORIZONTAL = {"north", "east", "south", "west"};
    private static final String[] HALVES = {"top", "bottom"};

    /** Today's {@code block_age} (ruined portals' mossiness): cracked and mossy stone, crying obsidian. */
    public static TemplateProcessor blockAge(float mossiness) {
        return (world, pos, block, random) -> {
            Random r = new Random(ModernTemplate.positionSeed(pos));
            String name = block.name();
            String out = null;
            if (name.equals("minecraft:stone_bricks") || name.equals("minecraft:stone") || name.equals("minecraft:chiseled_stone_bricks")) {
                if (r.nextFloat() < 0.5F) {
                    String[] plain = {"minecraft:cracked_stone_bricks", randomStairs(r, "minecraft:stone_brick_stairs")};
                    String[] mossy = {"minecraft:mossy_stone_bricks", randomStairs(r, "minecraft:mossy_stone_brick_stairs")};
                    out = pick(r, mossiness, plain, mossy);
                }
            } else if (name.endsWith("_stairs")) {
                String facing = block.props().get("facing");
                String half = block.props().get("half");
                if (r.nextFloat() < 0.5F) {
                    String[] plain = {"minecraft:stone_slab", "minecraft:stone_brick_slab"};
                    String[] mossy = {"minecraft:mossy_stone_brick_stairs[facing=" + (facing == null ? "north" : facing) + ",half="
                            + (half == null ? "bottom" : half) + "]", "minecraft:mossy_stone_brick_slab"};
                    out = pick(r, mossiness, plain, mossy);
                }
            } else if (name.endsWith("_slab")) {
                out = r.nextFloat() < mossiness ? "minecraft:mossy_stone_brick_slab" : null;
            } else if (name.endsWith("_wall")) {
                out = r.nextFloat() < mossiness ? "minecraft:mossy_stone_brick_wall" : null;
            } else if (name.equals("minecraft:obsidian")) {
                out = r.nextFloat() < 0.15F ? "minecraft:crying_obsidian" : null;
            }
            return out == null ? block : block.replacedBy(out);
        };
    }

    private static String randomStairs(Random r, String name) {
        String facing = HORIZONTAL[r.nextInt(4)];
        String half = HALVES[r.nextInt(2)];
        return name + "[facing=" + facing + ",half=" + half + "]";
    }

    private static String pick(Random r, float mossiness, String[] plain, String[] mossy) {
        String[] from = r.nextFloat() < mossiness ? mossy : plain;
        return from[r.nextInt(from.length)];
    }

    private static final Map<String, String> BLACKSTONE = new HashMap<String, String>();

    static {
        String[][] pairs = {
                {"cobblestone", "blackstone"}, {"mossy_cobblestone", "blackstone"}, {"stone", "polished_blackstone"},
                {"stone_bricks", "polished_blackstone_bricks"}, {"mossy_stone_bricks", "polished_blackstone_bricks"},
                {"cobblestone_stairs", "blackstone_stairs"}, {"mossy_cobblestone_stairs", "blackstone_stairs"},
                {"stone_stairs", "polished_blackstone_stairs"}, {"stone_brick_stairs", "polished_blackstone_brick_stairs"},
                {"mossy_stone_brick_stairs", "polished_blackstone_brick_stairs"}, {"cobblestone_slab", "blackstone_slab"},
                {"mossy_cobblestone_slab", "blackstone_slab"}, {"smooth_stone_slab", "polished_blackstone_slab"},
                {"stone_slab", "polished_blackstone_slab"}, {"stone_brick_slab", "polished_blackstone_brick_slab"},
                {"mossy_stone_brick_slab", "polished_blackstone_brick_slab"}, {"stone_brick_wall", "polished_blackstone_brick_wall"},
                {"mossy_stone_brick_wall", "polished_blackstone_brick_wall"}, {"cobblestone_wall", "blackstone_wall"},
                {"mossy_cobblestone_wall", "blackstone_wall"}, {"chiseled_stone_bricks", "chiseled_polished_blackstone"},
                {"cracked_stone_bricks", "cracked_polished_blackstone_bricks"}, {"iron_bars", "chain"}};
        for (String[] pair : pairs) {
            BLACKSTONE.put("minecraft:" + pair[0], "minecraft:" + pair[1]);
        }
    }

    /** Today's {@code blackstone_replace} (nether ruined portals): stone to blackstone, iron bars to chains. */
    public static TemplateProcessor blackstoneReplace() {
        return (world, pos, block, random) -> {
            String to = BLACKSTONE.get(block.name());
            if (to == null) {
                return block;
            }
            List<String> keep = new ArrayList<String>();
            for (String key : Arrays.asList("facing", "half", "type")) {
                String v = block.props().get(key);
                if (v != null) {
                    keep.add(key + "=" + v);
                }
            }
            return block.replacedBy(keep.isEmpty() ? to : to + "[" + String.join(",", keep) + "]");
        };
    }

    /** Today's {@code lava_submerged_block}: a block that is not a full cube, placed into lava, is lava. */
    public static TemplateProcessor lavaSubmerged() {
        return (world, pos, block, random) -> {
            IBlockState here = world.getBlockState(pos);
            boolean lava = here.getMaterial() == Material.LAVA && here.getBlock() instanceof BlockLiquid;
            IBlockState state = block.state();
            boolean full = state != null && state.isFullCube();
            return lava && !full ? block.replacedBy("minecraft:lava") : block;
        };
    }

    // ---- helpers

    /** Vanilla's block tags by today's names ({@code minecraft:deepslate_bricks}). */
    private static final Map<String, Set<String>> VANILLA_TAGS = new ConcurrentHashMap<String, Set<String>>();

    /** @return true if today's block of this name, as a structure file has it, is in the tag */
    private static boolean inTag(String tag, String name) {
        synchronized (ModernProcessors.class) {
            Set<String> names = TAGS.get(tag);
            if (names != null && names.contains(name)) {
                return true;
            }
        }
        // Core's own tag files list 1.12.2's blocks, so vanilla's members by today's names come from the catalog.
        if (VANILLA_TAGS.computeIfAbsent(tag, t -> Catalog.today().tag("block", t)).contains(name)) {
            return true;
        }
        // Today's own file or a pack's (since 1.9.0).
        return DataTags.members("block", tag).contains(name);
    }

    private static boolean sameProps(Map<String, String> have, Map<String, String> want) {
        for (Map.Entry<String, String> e : want.entrySet()) {
            if (!e.getValue().equals(have.get(e.getKey()))) {
                return false;
            }
        }
        return true;
    }

    /**
     * A block state as any version writes it: {@code {"Name", "Properties"}} (to 26.2), 26.3's {@code {"id",
     * "properties"}} or a bare id. Since 1.9.0.
     *
     * @return the state as {@code {"Name", "Properties"}}
     */
    public static JsonObject state(JsonElement e) {
        if (e.isJsonPrimitive()) {
            JsonObject o = new JsonObject();
            o.addProperty("Name", e.getAsString());
            return o;
        }
        JsonObject in = e.getAsJsonObject();
        if (in.has("Name") || !in.has("id")) {
            return in;
        }
        JsonObject o = new JsonObject();
        o.add("Name", in.get("id"));
        if (in.has("properties")) {
            o.add("Properties", in.get("properties"));
        }
        return o;
    }

    private static Map<String, String> props(JsonObject state) {
        Map<String, String> out = new LinkedHashMap<String, String>();
        JsonObject properties = state.has("Properties") ? state.getAsJsonObject("Properties")
                : state.has("properties") ? state.getAsJsonObject("properties") : null;
        if (properties != null) {
            for (Map.Entry<String, JsonElement> e : properties.entrySet()) {
                out.put(e.getKey(), e.getValue().getAsString());
            }
        }
        return out;
    }

    /** @return a state's block id: {@code Name} as 1.21 writes it, {@code id} as newer packs do */
    static String stateName(JsonObject state) {
        JsonElement n = state.has("Name") ? state.get("Name") : state.get("id");
        if (n == null) {
            throw new IllegalArgumentException("block state has no Name or id: " + state);
        }
        return n.getAsString();
    }

    /** @return {@code minecraft:name[key=value,...]} for a state as the files write it */
    static String stateText(JsonObject state) {
        String name = ResourceIds.full(stateName(state));
        Map<String, String> props = props(state);
        if (props.isEmpty()) {
            return name;
        }
        StringBuilder out = new StringBuilder(name).append('[');
        boolean first = true;
        for (Map.Entry<String, String> e : props.entrySet()) {
            if (!first) {
                out.append(',');
            }
            first = false;
            out.append(e.getKey()).append('=').append(e.getValue());
        }
        return out.append(']').toString();
    }

    private static String string(JsonObject o, String key, String fallback) {
        return o.has(key) ? o.get(key).getAsString() : fallback;
    }

    private static float f(JsonObject o, String key, float fallback) {
        return o.has(key) ? o.get(key).getAsFloat() : fallback;
    }

    private static void unknown(String type) {
        if (REPORTED.add(type)) {
            BackportCore.LOGGER.warn("Structure rule test {} is not supported; it never matches.", type);
        }
    }
}
