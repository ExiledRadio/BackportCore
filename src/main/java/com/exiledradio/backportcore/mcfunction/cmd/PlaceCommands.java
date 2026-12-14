package com.exiledradio.backportcore.mcfunction.cmd;

import com.exiledradio.backportcore.brigadier.CommandDispatcher;
import com.exiledradio.backportcore.brigadier.arguments.ArgumentType;
import com.exiledradio.backportcore.brigadier.arguments.FloatArgumentType;
import com.exiledradio.backportcore.brigadier.arguments.IntegerArgumentType;
import com.exiledradio.backportcore.brigadier.arguments.LongArgumentType;
import com.exiledradio.backportcore.brigadier.arguments.StringArgumentType;
import com.exiledradio.backportcore.brigadier.builder.ArgumentBuilder;
import com.exiledradio.backportcore.brigadier.context.CommandContext;
import com.exiledradio.backportcore.brigadier.exceptions.CommandSyntaxException;
import com.exiledradio.backportcore.brigadier.exceptions.DynamicCommandExceptionType;
import com.exiledradio.backportcore.brigadier.exceptions.SimpleCommandExceptionType;
import com.exiledradio.backportcore.locate.BiomeLocate;
import com.exiledradio.backportcore.mcfunction.Errors;
import com.exiledradio.backportcore.mcfunction.Source;
import com.exiledradio.backportcore.mcfunction.arg.Coords;
import com.exiledradio.backportcore.mcfunction.arg.Ids;
import com.exiledradio.backportcore.structure.DataStructures;
import com.exiledradio.backportcore.structure.Jigsaw;
import com.exiledradio.backportcore.structure.JigsawPiece;
import com.exiledradio.backportcore.structure.DataFeatures;
import com.exiledradio.backportcore.structure.JigsawPools;
import com.exiledradio.backportcore.structure.ModernTemplate;
import com.exiledradio.backportcore.structure.TemplatePlacement;
import com.exiledradio.backportcore.tag.Tags;
import com.google.gson.JsonPrimitive;

import net.minecraft.block.BlockPlanks;
import net.minecraft.block.BlockLeaves;
import net.minecraft.block.BlockOldLeaf;
import net.minecraft.block.BlockOldLog;
import net.minecraft.block.state.IBlockState;
import net.minecraft.init.Blocks;
import net.minecraft.util.Mirror;
import net.minecraft.util.ResourceLocation;
import net.minecraft.util.Rotation;
import net.minecraft.util.math.BlockPos;
import net.minecraft.world.WorldServer;
import net.minecraft.world.biome.Biome;
import net.minecraft.world.chunk.Chunk;
import net.minecraft.world.gen.feature.WorldGenBigMushroom;
import net.minecraft.world.gen.feature.WorldGenBigTree;
import net.minecraft.world.gen.feature.WorldGenBirchTree;
import net.minecraft.world.gen.feature.WorldGenBlockBlob;
import net.minecraft.world.gen.feature.WorldGenCanopyTree;
import net.minecraft.world.gen.feature.WorldGenDesertWells;
import net.minecraft.world.gen.feature.WorldGenDungeons;
import net.minecraft.world.gen.feature.WorldGenFossils;
import net.minecraft.world.gen.feature.WorldGenIceSpike;
import net.minecraft.world.gen.feature.WorldGenMegaJungle;
import net.minecraft.world.gen.feature.WorldGenMegaPineTree;
import net.minecraft.world.gen.feature.WorldGenSavannaTree;
import net.minecraft.world.gen.feature.WorldGenSwamp;
import net.minecraft.world.gen.feature.WorldGenTaiga1;
import net.minecraft.world.gen.feature.WorldGenTaiga2;
import net.minecraft.world.gen.feature.WorldGenTrees;
import net.minecraft.world.gen.feature.WorldGenerator;
import net.minecraft.world.gen.structure.StructureBoundingBox;
import net.minecraft.world.gen.structure.StructureComponent;
import net.minecraftforge.fml.common.registry.ForgeRegistries;

import javax.annotation.Nullable;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Random;
import java.util.function.Supplier;

import static com.exiledradio.backportcore.mcfunction.Engine.argument;
import static com.exiledradio.backportcore.mcfunction.Engine.literal;
import static com.exiledradio.backportcore.mcfunction.cmd.Commands.level;
import static com.exiledradio.backportcore.mcfunction.cmd.Commands.msg;

/**
 * Today's {@code /place} (1.19) on Core's jigsaw, template and structure readers, and {@code /fillbiome} (1.19.3) on
 * 1.12.2's biome columns. A feature is placed by the placer a backport registered for it ({@link JigsawPools#feature}),
 * else by 1.12.2's own generator of that feature where it has one.
 *
 * @since 1.9.0
 */
public final class PlaceCommands {

    static final DynamicCommandExceptionType FEATURE_FAILED = Errors.dynamic("Failed to place feature %s");
    static final DynamicCommandExceptionType JIGSAW_FAILED = Errors.dynamic("Failed to generate jigsaw %s");
    static final DynamicCommandExceptionType STRUCTURE_FAILED = Errors.dynamic("Failed to place structure %s");
    static final DynamicCommandExceptionType TEMPLATE_FAILED = Errors.dynamic("Failed to place template %s");
    static final DynamicCommandExceptionType UNKNOWN_FEATURE = Errors.dynamic("There is no feature with type \"%s\"");
    static final DynamicCommandExceptionType UNKNOWN_STRUCTURE = Errors.dynamic("There is no structure with type \"%s\"");
    static final DynamicCommandExceptionType UNKNOWN_POOL = Errors.dynamic("There is no template pool with type \"%s\"");
    static final DynamicCommandExceptionType UNKNOWN_BIOME = Errors.dynamic("There is no biome with type \"%s\"");

    /** 1.12.2's generators for today's configured features. */
    private static final Map<String, Supplier<WorldGenerator>> VANILLA = new HashMap<String, Supplier<WorldGenerator>>();

    static {
        IBlockState jungleLog = Blocks.LOG.getDefaultState().withProperty(BlockOldLog.VARIANT, BlockPlanks.EnumType.JUNGLE);
        IBlockState jungleLeaves = Blocks.LEAVES.getDefaultState().withProperty(BlockOldLeaf.VARIANT, BlockPlanks.EnumType.JUNGLE)
                .withProperty(BlockLeaves.CHECK_DECAY, false);
        VANILLA.put("minecraft:oak", () -> new WorldGenTrees(true));
        VANILLA.put("minecraft:fancy_oak", () -> new WorldGenBigTree(true));
        VANILLA.put("minecraft:birch", () -> new WorldGenBirchTree(true, false));
        VANILLA.put("minecraft:super_birch_bees_0002", () -> new WorldGenBirchTree(true, true));
        VANILLA.put("minecraft:spruce", () -> new WorldGenTaiga2(true));
        VANILLA.put("minecraft:pine", WorldGenTaiga1::new);
        VANILLA.put("minecraft:mega_spruce", () -> new WorldGenMegaPineTree(true, false));
        VANILLA.put("minecraft:mega_pine", () -> new WorldGenMegaPineTree(true, true));
        VANILLA.put("minecraft:jungle_tree", () -> new WorldGenTrees(true, 4 + new Random().nextInt(7), jungleLog, jungleLeaves, true));
        VANILLA.put("minecraft:mega_jungle_tree", () -> new WorldGenMegaJungle(true, 10, 20, jungleLog, jungleLeaves));
        VANILLA.put("minecraft:dark_oak", () -> new WorldGenCanopyTree(true));
        VANILLA.put("minecraft:acacia", () -> new WorldGenSavannaTree(true));
        VANILLA.put("minecraft:swamp_oak", WorldGenSwamp::new);
        VANILLA.put("minecraft:huge_brown_mushroom", () -> new WorldGenBigMushroom(Blocks.BROWN_MUSHROOM_BLOCK));
        VANILLA.put("minecraft:huge_red_mushroom", () -> new WorldGenBigMushroom(Blocks.RED_MUSHROOM_BLOCK));
        VANILLA.put("minecraft:desert_well", WorldGenDesertWells::new);
        VANILLA.put("minecraft:ice_spike", WorldGenIceSpike::new);
        VANILLA.put("minecraft:monster_room", WorldGenDungeons::new);
        VANILLA.put("minecraft:fossil_coal", WorldGenFossils::new);
        VANILLA.put("minecraft:forest_rock", () -> new WorldGenBlockBlob(Blocks.MOSSY_COBBLESTONE, 0));
    }

    /** 1.12.2's generator for one of today's feature ids (a tree), or null. */
    @javax.annotation.Nullable
    public static Supplier<WorldGenerator> vanillaFeature(String id) {
        return VANILLA.get(id);
    }

    private PlaceCommands() {
    }

    public static void register(CommandDispatcher<Source> d) {
        com.exiledradio.backportcore.brigadier.builder.LiteralArgumentBuilder<Source> place = literal("place");
        place.requires(level(2));
        place.then(literal("feature").then(argument("feature", Ids.id())
                .executes(ctx -> feature(ctx, Ids.id(ctx, "feature"), here(ctx)))
                .then(argument("pos", Coords.blockPos()).executes(ctx -> feature(ctx, Ids.id(ctx, "feature"), Coords.loadedBlockPos(ctx, "pos"))))));
        place.then(literal("jigsaw").then(argument("pool", Ids.id()).then(argument("target", Ids.id())
                .then(argument("max_depth", IntegerArgumentType.integer(1, 20))
                        .executes(ctx -> jigsaw(ctx, here(ctx)))
                        .then(argument("position", Coords.blockPos()).executes(ctx -> jigsaw(ctx, Coords.loadedBlockPos(ctx, "position"))))))));
        place.then(literal("structure").then(argument("structure", Ids.id())
                .executes(ctx -> structure(ctx, here(ctx)))
                .then(argument("pos", Coords.blockPos()).executes(ctx -> structure(ctx, Coords.loadedBlockPos(ctx, "pos"))))));
        ArgumentBuilder<Source, ?> seed = argument("seed", LongArgumentType.longArg())
                .executes(ctx -> template(ctx, LongArgumentType.getLong(ctx, "seed")))
                .then(literal("strict").executes(ctx -> template(ctx, LongArgumentType.getLong(ctx, "seed"))));
        ArgumentBuilder<Source, ?> integrity = argument("integrity", FloatArgumentType.floatArg(0, 1))
                .executes(ctx -> template(ctx, 0L)).then(seed);
        ArgumentBuilder<Source, ?> mirror = argument("mirror", StringArgumentType.word()).executes(ctx -> template(ctx, 0L)).then(integrity);
        ArgumentBuilder<Source, ?> rotation = argument("rotation", StringArgumentType.word()).executes(ctx -> template(ctx, 0L)).then(mirror);
        place.then(literal("template").then(argument("template", Ids.id())
                .executes(ctx -> template(ctx, 0L))
                .then(argument("pos", Coords.blockPos()).executes(ctx -> template(ctx, 0L)).then(rotation))));
        d.register(place);

        ArgumentBuilder<Source, ?> biome = argument("biome", Ids.id()).executes(ctx -> fillbiome(ctx, null));
        biome.then(literal("replace").then(argument("filter", tagOrId()).executes(ctx -> fillbiome(ctx, ctx.getArgument("filter", String.class)))));
        d.register(literal("fillbiome").requires(level(2)).then(argument("from", Coords.blockPos()).then(argument("to", Coords.blockPos()).then(biome))));
    }

    private static ArgumentType<String> tagOrId() {
        return r -> {
            boolean tag = r.canRead() && r.peek() == '#';
            if (tag) {
                r.skip();
            }
            return (tag ? "#" : "") + Ids.read(r);
        };
    }

    private static BlockPos here(CommandContext<Source> ctx) {
        return new BlockPos(ctx.getSource().pos);
    }

    private static String at(BlockPos p) {
        return p.getX() + ", " + p.getY() + ", " + p.getZ();
    }

    /**
     * Today's rule for all of {@code /place}: nothing is placed where a chunk isn't loaded. Packs count on it: the
     * Backrooms' level 237 ends in a marker that places the next one, which only the edge of the loaded chunks stops.
     */
    private static void loaded(WorldServer w, int minX, int minZ, int maxX, int maxZ) throws CommandSyntaxException {
        for (int x = minX >> 4; x <= maxX >> 4; x++) {
            for (int z = minZ >> 4; z <= maxZ >> 4; z++) {
                if (w.getChunkProvider().getLoadedChunk(x, z) == null) {
                    throw Errors.POS_UNLOADED.create();
                }
            }
        }
    }

    // ---- feature

    private static int feature(CommandContext<Source> ctx, ResourceLocation id, BlockPos pos) throws CommandSyntaxException {
        Source s = ctx.getSource();
        String full = id.toString();
        JigsawPools.FeaturePlacer placer = JigsawPools.placer(full);
        Supplier<WorldGenerator> gen = VANILLA.get(full);
        loaded(s.world, pos.getX() - 16, pos.getZ() - 16, pos.getX() + 16, pos.getZ() + 16);
        if (placer != null) {
            placer.place(s.world, pos, s.world.rand, new JsonPrimitive(full));
        } else if (DataFeatures.has(full)) {
            // A pack's own feature (since 1.9.0).
            if (!Boolean.TRUE.equals(DataFeatures.place(s.world, pos, s.world.rand, new JsonPrimitive(full)))) {
                throw FEATURE_FAILED.create(full);
            }
        } else if (gen == null) {
            throw UNKNOWN_FEATURE.create(full);
        } else if (!gen.get().generate(s.world, s.world.rand, pos)) {
            throw FEATURE_FAILED.create(full);
        }
        s.success(msg("Placed feature \"%s\" at %s", full, at(pos)), true);
        return 1;
    }

    // ---- pieces

    /** Builds pieces chunk by chunk over their whole box, as a structure start places itself. */
    private static void build(WorldServer w, List<? extends StructureComponent> pieces, Random random) {
        if (pieces.isEmpty()) {
            return;
        }
        StructureBoundingBox all = StructureBoundingBox.getNewBoundingBox();
        for (StructureComponent p : pieces) {
            all.expandTo(p.getBoundingBox());
        }
        for (int cx = all.minX >> 4; cx <= all.maxX >> 4; cx++) {
            for (int cz = all.minZ >> 4; cz <= all.maxZ >> 4; cz++) {
                StructureBoundingBox chunk = new StructureBoundingBox(cx << 4, 0, cz << 4, (cx << 4) + 15, 255, (cz << 4) + 15);
                for (StructureComponent p : pieces) {
                    if (p.getBoundingBox().intersectsWith(chunk)) {
                        p.addComponentParts(w, random, chunk);
                    }
                }
            }
        }
    }

    private static int jigsaw(CommandContext<Source> ctx, BlockPos pos) throws CommandSyntaxException {
        Source s = ctx.getSource();
        ResourceLocation pool = Ids.id(ctx, "pool");
        if (JigsawPools.pool(pool) == null) {
            throw UNKNOWN_POOL.create(pool);
        }
        loaded(s.world, pos.getX(), pos.getZ(), pos.getX(), pos.getZ());
        Random random = new Random(s.world.rand.nextLong());
        List<JigsawPiece> pieces = Jigsaw.of(pool).target(Ids.id(ctx, "target").toString())
                .maxDepth(IntegerArgumentType.getInteger(ctx, "max_depth")).assemble(s.world, pos, random);
        if (pieces.isEmpty()) {
            throw JIGSAW_FAILED.create(pool);
        }
        build(s.world, pieces, random);
        s.success(msg("Jigsaw generated at %s", at(pos)), true);
        return 1;
    }

    private static int structure(CommandContext<Source> ctx, BlockPos pos) throws CommandSyntaxException {
        Source s = ctx.getSource();
        ResourceLocation id = Ids.id(ctx, "structure");
        DataStructures.JigsawDef def = DataStructures.structures().get(id);
        if (def == null) {
            throw UNKNOWN_STRUCTURE.create(id);
        }
        DataStructures.Choice c = DataStructures.startAnywhere(def, s.world, pos.getX() >> 4, pos.getZ() >> 4);
        if (c == null) {
            throw STRUCTURE_FAILED.create(id);
        }
        List<DataStructures.Piece> pieces = DataStructures.assemble(c, s.world);
        if (pieces.isEmpty()) {
            throw STRUCTURE_FAILED.create(id);
        }
        StructureBoundingBox box = StructureBoundingBox.getNewBoundingBox();
        for (StructureComponent p : pieces) {
            box.expandTo(p.getBoundingBox());
        }
        loaded(s.world, box.minX, box.minZ, box.maxX, box.maxZ);
        build(s.world, pieces, new Random(s.world.getSeed() ^ ((long) pos.getX() << 32) ^ pos.getZ()));
        s.success(msg("Generated %s at %s", id, at(c.position)), true);
        return 1;
    }

    // ---- template

    private static int template(CommandContext<Source> ctx, long seed) throws CommandSyntaxException {
        Source s = ctx.getSource();
        ResourceLocation id = Ids.id(ctx, "template");
        BlockPos pos = has(ctx, "pos") ? Coords.loadedBlockPos(ctx, "pos") : here(ctx);
        Rotation rotation = Rotation.NONE;
        Mirror mirror = Mirror.NONE;
        if (has(ctx, "rotation")) {
            switch (StringArgumentType.getString(ctx, "rotation")) {
                case "none":
                    break;
                case "clockwise_90":
                    rotation = Rotation.CLOCKWISE_90;
                    break;
                case "180":
                    rotation = Rotation.CLOCKWISE_180;
                    break;
                case "counterclockwise_90":
                    rotation = Rotation.COUNTERCLOCKWISE_90;
                    break;
                default:
                    throw Errors.dynamic("Invalid rotation '%s'").create(StringArgumentType.getString(ctx, "rotation"));
            }
        }
        if (has(ctx, "mirror")) {
            switch (StringArgumentType.getString(ctx, "mirror")) {
                case "none":
                    break;
                case "left_right":
                    mirror = Mirror.LEFT_RIGHT;
                    break;
                case "front_back":
                    mirror = Mirror.FRONT_BACK;
                    break;
                default:
                    throw Errors.dynamic("Invalid mirror '%s'").create(StringArgumentType.getString(ctx, "mirror"));
            }
        }
        float integrity = has(ctx, "integrity") ? FloatArgumentType.getFloat(ctx, "integrity") : 1F;
        ModernTemplate t = ModernTemplate.load(com.exiledradio.backportcore.structure.JigsawPools.templateId(id));
        // Today's game asks for the template as it lies unturned, whatever the rotation.
        loaded(s.world, pos.getX(), pos.getZ(), pos.getX() + t.size().getX(), pos.getZ() + t.size().getZ());
        TemplatePlacement placement = TemplatePlacement.of(rotation, mirror).integrity(integrity).seed(seed);
        if (t.place(s.world, pos, placement) == 0) {
            throw TEMPLATE_FAILED.create(id);
        }
        s.success(msg("Placed template %s at %s", id, at(pos)), true);
        return 1;
    }

    private static boolean has(CommandContext<Source> ctx, String name) {
        try {
            ctx.getArgument(name, Object.class);
            return true;
        } catch (IllegalArgumentException e) {
            return false;
        }
    }

    // ---- fillbiome

    /** The 1.12.2 biome that answers to today's id: by registry name first, then by the id Core gives it. */
    @Nullable
    public static Biome biome(String today) {
        String full = today.indexOf(':') < 0 ? "minecraft:" + today : today;
        Biome named = ForgeRegistries.BIOMES.getValue(com.exiledradio.backportcore.util.ResourceIds.of(full));
        if (named != null && ForgeRegistries.BIOMES.containsKey(com.exiledradio.backportcore.util.ResourceIds.of(full))) {
            return named;
        }
        for (Biome b : ForgeRegistries.BIOMES) {
            if (full.equals(BiomeLocate.id(b))) {
                return b;
            }
        }
        return null;
    }

    private static int fillbiome(CommandContext<Source> ctx, @Nullable String filter) throws CommandSyntaxException {
        Source s = ctx.getSource();
        BlockPos a = Coords.loadedBlockPos(ctx, "from");
        BlockPos b = Coords.loadedBlockPos(ctx, "to");
        ResourceLocation id = Ids.id(ctx, "biome");
        Biome biome = biome(id.toString());
        if (biome == null) {
            throw UNKNOWN_BIOME.create(id);
        }
        int minX = Math.min(a.getX(), b.getX()), maxX = Math.max(a.getX(), b.getX());
        int minY = Math.min(a.getY(), b.getY()), maxY = Math.max(a.getY(), b.getY());
        int minZ = Math.min(a.getZ(), b.getZ()), maxZ = Math.max(a.getZ(), b.getZ());
        // 26.4 has a biome for every block
        long volume = (long) (maxX - minX + 1) * (maxY - minY + 1) * (maxZ - minZ + 1);
        if (volume > WorldCommands.limit(s)) {
            throw Errors.dynamic2("Too many blocks in the specified volume (maximum %s, but specified %s)").create(WorldCommands.limit(s), volume);
        }
        if (com.exiledradio.backportcore.worldgen.pack.host.PackWorlds.generator(s.world) != null) {
            int filled = com.exiledradio.backportcore.worldgen.pack.host.PackFill.fill(s.world, new BlockPos(minX, minY, minZ), new BlockPos(maxX, maxY, maxZ),
                    biome, filter == null ? null : was -> matches(filter, was));
            s.success(msg("%s biome entry/entries set between %s, %s, %s and %s, %s, %s", filled, minX, minY, minZ, maxX, maxY, maxZ), true);
            return filled;
        }
        int to = Biome.getIdForBiome(biome);
        // today's count is every block the filter lets through, already that biome or not
        int matched = 0;
        List<Chunk> touched = new ArrayList<Chunk>();
        for (int x = minX; x <= maxX; x++) {
            for (int z = minZ; z <= maxZ; z++) {
                Chunk c = s.world.getChunk(x >> 4, z >> 4);
                int[] array = com.exiledradio.backportcore.worldgen.pack.host.Chunk112.ids(c);
                int i = (z & 15) << 4 | (x & 15);
                Biome was = Biome.getBiome(array[i]);
                if (filter != null && !matches(filter, was)) {
                    continue;
                }
                matched++;
                if (array[i] != to) {
                    array[i] = to;
                    com.exiledradio.backportcore.worldgen.pack.host.Chunk112.change(c, array);
                    if (!touched.contains(c)) {
                        touched.add(c);
                    }
                }
            }
        }
        for (Chunk c : touched) {
            c.markDirty();
            com.exiledradio.backportcore.mcfunction.BiomeNetwork.send(s.world, c);
        }
        // 1.12.2's biomes are columns: every block of a matched column counts
        int count = matched * (maxY - minY + 1);
        s.success(msg("%s biome entry/entries set between %s, %s, %s and %s, %s, %s", count, minX, minY, minZ, maxX, maxY, maxZ), true);
        return count;
    }

    private static boolean matches(String filter, @Nullable Biome b) {
        if (b == null) {
            return false;
        }
        if (filter.startsWith("#")) {
            return Tags.biome(filter.substring(1)).contains(b);
        }
        Biome want = biome(filter);
        return want == b;
    }

    static String lower(String s) {
        return s.toLowerCase(Locale.ROOT);
    }
}
