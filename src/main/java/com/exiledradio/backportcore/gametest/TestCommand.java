package com.exiledradio.backportcore.gametest;

import com.exiledradio.backportcore.block.TileEntityTestInstance;

import net.minecraft.command.CommandBase;
import net.minecraft.command.CommandException;
import net.minecraft.command.ICommandSender;
import net.minecraft.command.WrongUsageException;
import net.minecraft.entity.Entity;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.entity.player.EntityPlayerMP;
import net.minecraft.init.Blocks;
import net.minecraft.server.MinecraftServer;
import net.minecraft.tileentity.CommandBlockBaseLogic;
import net.minecraft.tileentity.TileEntity;
import net.minecraft.util.EnumFacing;
import net.minecraft.util.ResourceLocation;
import net.minecraft.util.Rotation;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.MathHelper;
import net.minecraft.util.math.RayTraceResult;
import net.minecraft.util.math.Vec3d;
import net.minecraft.util.text.ITextComponent;
import net.minecraft.util.text.TextComponentString;
import net.minecraft.util.text.TextComponentTranslation;
import net.minecraft.util.text.TextFormatting;
import net.minecraft.util.text.event.ClickEvent;
import net.minecraft.util.text.event.HoverEvent;
import net.minecraft.world.WorldServer;
import net.minecraft.world.gen.structure.StructureBoundingBox;

import javax.annotation.Nullable;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Collections;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Optional;
import java.util.Set;
import java.util.TreeSet;
import java.util.regex.Pattern;

/**
 * 1.21.5's {@code /test} (permission level 2): {@code run <tests> [numberOfTimes [untilFailed [rotationSteps
 * [testsPerRow]]]]}, {@code runmultiple <tests> [amount]}, {@code runthese|runclosest|runthat [numberOfTimes
 * [untilFailed]]}, {@code runfailed [onlyRequiredTests [numberOfTimes [untilFailed [rotationSteps [testsPerRow]]]]]},
 * {@code verify <tests>}, {@code locate <tests>}, {@code resetclosest|resetthese|resetthat},
 * {@code clearthat|clearthese|clearall [radius]}, {@code stop}, {@code pos [var]}, {@code create <id> [width [height
 * depth]]} and, as today's development builds have them, {@code export <test>} and
 * {@code exportclosest|exportthese|exportthat}. {@code <tests>} is a resource selector: {@code *} and {@code ?} match
 * within an id, the namespace defaults to {@code minecraft}. Since Core 1.8.0.
 */
public final class TestCommand extends CommandBase {

    public static final int TEST_NEARBY_SEARCH_RADIUS = 15;
    public static final int TEST_FULL_SEARCH_RADIUS = 200;
    public static final int VERIFY_TEST_GRID_AXIS_SIZE = 10;
    public static final int VERIFY_TEST_BATCH_SIZE = 100;
    private static final int DEFAULT_CLEAR_RADIUS = 200;
    private static final int MAX_CLEAR_RADIUS = 1024;
    private static final int DEFAULT_SIZE = 5;
    private static final int MAX_SIZE = 48;
    static final String REGISTRY = "minecraft:test_instance";

    private static final TestCommand SELF = new TestCommand();

    @Override
    public String getName() {
        return "test";
    }

    @Override
    public int getRequiredPermissionLevel() {
        return 2;
    }

    @Override
    public String getUsage(ICommandSender sender) {
        return "commands.backportcore.test.usage";
    }

    @Override
    public void execute(MinecraftServer server, ICommandSender sender, String[] args) throws CommandException {
        if (args.length < 1) {
            throw new WrongUsageException(getUsage(sender));
        }
        WorldServer world = (WorldServer) sender.getEntityWorld();
        String sub = args[0];
        switch (sub) {
            case "run": {
                need(args, 2, 6, sender);
                List<GameTestInstance> tests = select(args[1]);
                runWithBuildInfo(sender, world, Collections.<BlockPos>emptyList(), tests, args, 2);
                return;
            }
            case "runmultiple":
                runMultiple(sender, world, args);
                return;
            case "runthese":
            case "runclosest":
            case "runthat":
                runPlaced(sender, world, sub, args);
                return;
            case "runfailed":
                runFailed(sender, world, args);
                return;
            case "verify":
                need(args, 2, 2, sender);
                verify(sender, world, select(args[1]));
                return;
            case "locate":
                need(args, 2, 2, sender);
                locate(sender, world, select(args[1]));
                return;
            case "resetclosest":
                need(args, 1, 1, sender);
                reset(sender, world, nearest(sender, world));
                return;
            case "resetthese":
                need(args, 1, 1, sender);
                reset(sender, world, allNearby(sender, world));
                return;
            case "resetthat":
                need(args, 1, 1, sender);
                reset(sender, world, lookedAt(sender, world));
                return;
            case "clearthat":
                need(args, 1, 1, sender);
                clear(sender, world, lookedAt(sender, world));
                return;
            case "clearthese":
                need(args, 1, 1, sender);
                clear(sender, world, allNearby(sender, world));
                return;
            case "clearall":
                clearAll(sender, world, args);
                return;
            case "stop":
                need(args, 1, 1, sender);
                stopTests();
                return;
            case "pos":
                need(args, 1, 2, sender);
                showPos(sender, world, args.length > 1 ? args[1] : "pos");
                return;
            case "create":
                create(sender, world, args);
                return;
            case "export":
                exportOne(sender, world, args);
                return;
            case "exportclosest":
                need(args, 1, 1, sender);
                export(sender, world, nearest(sender, world));
                return;
            case "exportthese":
                need(args, 1, 1, sender);
                export(sender, world, allNearby(sender, world));
                return;
            case "exportthat":
                need(args, 1, 1, sender);
                export(sender, world, lookedAt(sender, world));
                return;
            default:
                throw new WrongUsageException(getUsage(sender));
        }
    }

    /** Every chosen test so many times over. */
    private void runMultiple(ICommandSender sender, WorldServer world, String[] args) throws CommandException {
        need(args, 2, 3, sender);
        List<GameTestInstance> tests = select(args[1]);
        int amount = args.length > 2 ? parseInt(args[2]) : 1;
        List<GameTestInstance> copies = new ArrayList<GameTestInstance>();
        for (int i = 0; i < amount; i++) {
            copies.addAll(tests);
        }
        run(sender, world, Collections.<BlockPos>emptyList(), copies, GameTestInfo.RetryOptions.noRetries(), 0,
                GameTestRunner.DEFAULT_TESTS_PER_ROW);
    }

    /** The tests that failed last time. */
    private void runFailed(ICommandSender sender, WorldServer world, String[] args) throws CommandException {
        need(args, 1, 6, sender);
        // runfailed [numberOfTimes ...] or runfailed <onlyRequiredTests> [numberOfTimes ...]
        boolean flag = args.length > 1 && ("true".equals(args[1]) || "false".equals(args[1]));
        boolean onlyRequired = flag && parseBoolean(args[1]);
        List<GameTestInstance> failed = new ArrayList<GameTestInstance>();
        for (GameTestInstance t : FailedTestTracker.getLastFailedTests()) {
            if (!onlyRequired || t.required()) {
                failed.add(t);
            }
        }
        runWithBuildInfo(sender, world, Collections.<BlockPos>emptyList(), failed, args, flag ? 2 : 1);
    }

    /** A new test structure of a size. */
    private void create(ICommandSender sender, WorldServer world, String[] args) throws CommandException {
        need(args, 2, 5, sender);
        if (args.length == 4) {
            throw new WrongUsageException(getUsage(sender));
        }
        ResourceLocation id = id(args[1]);
        int w = args.length > 2 ? parseInt(args[2]) : DEFAULT_SIZE;
        int h = args.length > 3 ? parseInt(args[3]) : w;
        int d = args.length > 4 ? parseInt(args[4]) : w;
        createNewStructure(sender, world, id, w, h, d);
    }

    /** One test's structure, by its id. */
    private void exportOne(ICommandSender sender, WorldServer world, String[] args) throws CommandException {
        need(args, 2, 2, sender);
        GameTestInstance t = GameTestRegistry.get(id(args[1]));
        if (t == null) {
            throw new CommandException("argument.resource.not_found", args[1], REGISTRY);
        }
        TileEntityTestInstance.export(world, t.structure(), sender::sendMessage);
    }

    /** Removes every test within a radius. */
    private void clearAll(ICommandSender sender, WorldServer world, String[] args) throws CommandException {
        need(args, 1, 2, sender);
        int radius = args.length > 1 ? MathHelper.clamp(parseInt(args[1]), 0, MAX_CLEAR_RADIUS) : DEFAULT_CLEAR_RADIUS;
        clear(sender, world, StructureUtils.findTestBlocks(sender.getPosition(), radius, world));
    }

    /** Tests that stand in the world: all near, the nearest, or the one looked at. */
    private void runPlaced(ICommandSender sender, WorldServer world, String sub, String[] args) throws CommandException {
        need(args, 1, 3, sender);
        List<BlockPos> positions = sub.equals("runthese") ? allNearby(sender, world) : sub.equals("runclosest") ? nearest(sender, world)
                : lookedAt(sender, world);
        run(sender, world, positions, Collections.<GameTestInstance>emptyList(), retry(args, 1), 0, GameTestRunner.DEFAULT_TESTS_PER_ROW);
    }

    private void need(String[] args, int min, int max, ICommandSender sender) throws WrongUsageException {
        if (args.length < min || args.length > max) {
            throw new WrongUsageException(getUsage(sender));
        }
    }

    // ---- arguments

    static ResourceLocation id(String text) throws CommandException {
        int colon = text.indexOf(':');
        String ns = colon < 0 ? "minecraft" : text.substring(0, colon);
        String path = colon < 0 ? text : text.substring(colon + 1);
        if (ns.isEmpty()) {
            ns = "minecraft";
        }
        if (!ns.matches("[a-z0-9_.-]+") || !path.matches("[a-z0-9_./-]+")) {
            throw new CommandException("argument.id.invalid");
        }
        return new ResourceLocation(ns, path);
    }

    /** Today's {@code ResourceSelectorArgument}: the tests whose ids match, {@code *} and {@code ?} as wildcards. */
    static List<GameTestInstance> select(String selector) throws CommandException {
        int colon = selector.indexOf(':');
        String ns = colon < 0 ? "minecraft" : selector.substring(0, colon);
        String path = colon < 0 ? selector : selector.substring(colon + 1);
        Pattern nsPattern = glob(ns);
        Pattern pathPattern = glob(path);
        List<GameTestInstance> out = new ArrayList<GameTestInstance>();
        for (GameTestInstance t : GameTestRegistry.all()) {
            if (nsPattern.matcher(t.id().getNamespace()).matches() && pathPattern.matcher(t.id().getPath()).matches()) {
                out.add(t);
            }
        }
        if (out.isEmpty()) {
            throw new CommandException("argument.resource_selector.not_found", selector, REGISTRY);
        }
        out.sort((a, b) -> a.id().toString().compareTo(b.id().toString()));
        return out;
    }

    private static Pattern glob(String text) {
        StringBuilder b = new StringBuilder();
        for (char c : text.toCharArray()) {
            if (c == '*') {
                b.append(".*");
            } else if (c == '?') {
                b.append('.');
            } else {
                b.append(Pattern.quote(String.valueOf(c)));
            }
        }
        return Pattern.compile(b.toString());
    }

    private static GameTestInfo.RetryOptions retry(String[] args, int from) throws CommandException {
        if (args.length <= from) {
            return GameTestInfo.RetryOptions.noRetries();
        }
        int times = parseInt(args[from], 0);
        boolean untilFailed = args.length > from + 1 && parseBoolean(args[from + 1]);
        return new GameTestInfo.RetryOptions(times, untilFailed);
    }

    private static void runWithBuildInfo(ICommandSender sender, WorldServer world, List<BlockPos> positions, List<GameTestInstance> tests,
                                         String[] args, int from) throws CommandException {
        int rotationSteps = args.length > from + 2 ? parseInt(args[from + 2]) : 0;
        int perRow = args.length > from + 3 ? parseInt(args[from + 3]) : GameTestRunner.DEFAULT_TESTS_PER_ROW;
        run(sender, world, positions, tests, retry(args, from), rotationSteps, perRow);
    }

    // ---- finders, as today's TestFinder

    private static List<BlockPos> nearest(ICommandSender sender, WorldServer world) {
        Optional<BlockPos> p = StructureUtils.findNearestTest(sender.getPosition(), TEST_NEARBY_SEARCH_RADIUS, world);
        return p.isPresent() ? Collections.singletonList(p.get()) : Collections.<BlockPos>emptyList();
    }

    private static List<BlockPos> allNearby(ICommandSender sender, WorldServer world) {
        return StructureUtils.findTestBlocks(sender.getPosition(), TEST_FULL_SEARCH_RADIUS, world);
    }

    private static List<BlockPos> lookedAt(ICommandSender sender, WorldServer world) throws CommandException {
        Entity e = sender.getCommandSenderEntity();
        if (!(e instanceof EntityPlayerMP)) {
            throw new CommandException("permissions.requires.player");
        }
        return StructureUtils.lookedAtTestPos(sender.getPosition(), e, world);
    }

    // ---- subcommands

    private static int reset(ICommandSender sender, WorldServer world, List<BlockPos> positions) throws CommandException {
        stopTests();
        int count = 0;
        for (GameTestInfo info : toGameTestInfos(sender, world, positions, GameTestInfo.RetryOptions.noRetries())) {
            info.getTestInstanceBlockEntity().resetTest(sender::sendMessage);
            count++;
        }
        if (count == 0) {
            // As today's: the clear command's message.
            throw new CommandException("commands.test.clear.error.no_tests");
        }
        success(sender, true, "commands.test.reset.success", count);
        return count;
    }

    private static int clear(ICommandSender sender, WorldServer world, List<BlockPos> positions) throws CommandException {
        stopTests();
        List<StructureBoundingBox> boxes = new ArrayList<StructureBoundingBox>();
        for (BlockPos p : positions) {
            TileEntity te = world.getTileEntity(p);
            if (te instanceof TileEntityTestInstance) {
                boxes.add(((TileEntityTestInstance) te).getStructureBoundingBox());
            }
        }
        for (StructureBoundingBox b : boxes) {
            StructureUtils.clearSpaceForStructure(b, world);
        }
        if (boxes.isEmpty()) {
            throw new CommandException("commands.test.clear.error.no_tests");
        }
        success(sender, true, "commands.test.clear.success", boxes.size());
        return boxes.size();
    }

    private static int export(ICommandSender sender, WorldServer world, List<BlockPos> positions) throws CommandException {
        int count = 0;
        boolean ok = true;
        for (BlockPos p : positions) {
            TileEntity te = world.getTileEntity(p);
            if (!(te instanceof TileEntityTestInstance)) {
                throw new CommandException("commands.test.error.test_instance_not_found");
            }
            if (!((TileEntityTestInstance) te).exportTest(sender::sendMessage)) {
                ok = false;
            }
            count++;
        }
        if (count == 0) {
            throw new CommandException("Could not find any structures to export");
        }
        sender.sendMessage(new TextComponentString("Exported " + count + " structures"));
        return ok ? 0 : 1;
    }

    private static int verify(ICommandSender sender, WorldServer world, List<GameTestInstance> tests) {
        stopTests();
        BlockPos at = createTestPositionAround(sender, world);
        FailedTestTracker.forgetFailedTests();
        List<GameTestRunner.Batch> batches = new ArrayList<GameTestRunner.Batch>();
        for (GameTestInfo base : toGameTestInfo(sender, tests, world, GameTestInfo.RetryOptions.noRetries(), 0)) {
            for (Rotation r : Rotation.values()) {
                List<GameTestInfo> copies = new ArrayList<GameTestInfo>();
                for (int i = 0; i < VERIFY_TEST_BATCH_SIZE; i++) {
                    GameTestInfo info = new GameTestInfo(base.getTest(), r, world, new GameTestInfo.RetryOptions(1, true));
                    info.setTestBlockPos(base.getTestBlockPos());
                    copies.add(info);
                }
                batches.add(new GameTestRunner.Batch(r.ordinal(), copies, base.getTest().batch()));
            }
        }
        GameTestRunner.GridSpawner spawner = new GameTestRunner.GridSpawner(at, VERIFY_TEST_GRID_AXIS_SIZE, true);
        GameTestRunner runner = GameTestRunner.Builder.fromBatches(batches, world).batcher(GameTestRunner.batcher(VERIFY_TEST_BATCH_SIZE))
                .newStructureSpawner(spawner).existingStructureSpawner(spawner).haltOnError(true).build();
        return trackAndStartRunner(sender, runner);
    }

    private static int run(ICommandSender sender, WorldServer world, List<BlockPos> positions, List<GameTestInstance> tests,
                           GameTestInfo.RetryOptions retry, int rotationSteps, int perRow) {
        stopTests();
        BlockPos at = createTestPositionAround(sender, world);
        List<GameTestInfo> infos = new ArrayList<GameTestInfo>(toGameTestInfos(sender, world, positions, retry));
        infos.addAll(toGameTestInfo(sender, tests, world, retry, rotationSteps));
        if (infos.isEmpty()) {
            success(sender, false, "commands.test.no_tests");
            return 0;
        }
        FailedTestTracker.forgetFailedTests();
        success(sender, false, "commands.test.run.running", infos.size());
        GameTestRunner runner = GameTestRunner.Builder.fromInfo(infos, world)
                .newStructureSpawner(new GameTestRunner.GridSpawner(at, perRow, false)).build();
        return trackAndStartRunner(sender, runner);
    }

    private static int locate(ICommandSender sender, WorldServer world, List<GameTestInstance> tests) throws CommandException {
        sender.sendMessage(new TextComponentTranslation("commands.test.locate.started"));
        BlockPos from = sender.getPosition();
        int count = 0;
        Set<ResourceLocation> wanted = new HashSet<ResourceLocation>();
        for (GameTestInstance t : tests) {
            wanted.add(t.id());
        }
        // Today's searches every chunk for the selected tests' blocks; here, the loaded ones.
        List<TileEntityTestInstance> found = new ArrayList<TileEntityTestInstance>();
        for (TileEntity te : new ArrayList<TileEntity>(world.loadedTileEntityList)) {
            if (te instanceof TileEntityTestInstance && !te.isInvalid() && wanted.contains(((TileEntityTestInstance) te).test())) {
                found.add((TileEntityTestInstance) te);
            }
        }
        for (TileEntityTestInstance te : found) {
            BlockPos p = te.getPos();
            EnumFacing facing = te.getRotation().rotate(EnumFacing.NORTH);
            BlockPos stand = p.offset(facing, 2);
            int yaw = (int) facing.getOpposite().getHorizontalAngle();
            String tp = String.format(Locale.ROOT, "/tp @s %d %d %d %d 0", stand.getX(), stand.getY(), stand.getZ(), yaw);
            int dx = from.getX() - p.getX();
            int dz = from.getZ() - p.getZ();
            int distance = MathHelper.floor(MathHelper.sqrt((float) (dx * dx + dz * dz)));
            ITextComponent coords = new TextComponentString("[").appendSibling(new TextComponentTranslation("chat.coordinates", p.getX(), p.getY(),
                    p.getZ())).appendText("]");
            coords.getStyle().setColor(TextFormatting.GREEN).setClickEvent(new ClickEvent(ClickEvent.Action.SUGGEST_COMMAND, tp))
                    .setHoverEvent(new HoverEvent(HoverEvent.Action.SHOW_TEXT, new TextComponentTranslation("chat.coordinates.tooltip")));
            success(sender, false, "commands.test.locate.found", coords, distance);
            count++;
        }
        if (count == 0) {
            throw new CommandException("commands.test.error.no_test_instances");
        }
        success(sender, true, "commands.test.locate.done", count);
        return count;
    }

    private static int createNewStructure(ICommandSender sender, WorldServer world, ResourceLocation id, int w, int h, int d)
            throws CommandException {
        if (w > MAX_SIZE || h > MAX_SIZE || d > MAX_SIZE) {
            throw new CommandException("commands.test.error.too_large", MAX_SIZE);
        }
        BlockPos at = createTestPositionAround(sender, world);
        TileEntityTestInstance te = StructureUtils.createNewEmptyTest(id, at, new BlockPos(w, h, d), Rotation.NONE, world);
        BlockPos start = te.getStructurePos();
        BlockPos end = start.add(w - 1, 0, d - 1);
        for (BlockPos p : BlockPos.getAllInBox(start, end)) {
            world.setBlockState(p, Blocks.BEDROCK.getDefaultState());
        }
        success(sender, true, "commands.test.create.success", te.getTestName());
        return 1;
    }

    private static int showPos(ICommandSender sender, WorldServer world, String var) throws CommandException {
        Entity e = sender.getCommandSenderEntity();
        if (!(e instanceof EntityPlayer)) {
            throw new CommandException("permissions.requires.player");
        }
        // Today's pick(10, 1, false): the block looked at, else the point 10 blocks out.
        Vec3d eye = e.getPositionEyes(1.0F);
        Vec3d end = eye.add(e.getLookVec().scale(10.0));
        RayTraceResult hit = world.rayTraceBlocks(eye, end, false, false, true);
        BlockPos looked = hit != null && hit.typeOfHit == RayTraceResult.Type.BLOCK ? hit.getBlockPos() : new BlockPos(end);
        Optional<BlockPos> test = StructureUtils.findTestContainingPos(looked, TEST_NEARBY_SEARCH_RADIUS, world);
        if (!test.isPresent()) {
            test = StructureUtils.findTestContainingPos(looked, TEST_FULL_SEARCH_RADIUS, world);
        }
        if (!test.isPresent()) {
            throw new CommandException("commands.test.error.no_test_containing_pos", looked.getX(), looked.getY(), looked.getZ());
        }
        TileEntity te = world.getTileEntity(test.get());
        if (!(te instanceof TileEntityTestInstance)) {
            throw new CommandException("commands.test.error.test_instance_not_found");
        }
        BlockPos rel = looked.subtract(((TileEntityTestInstance) te).getStructurePos());
        String text = rel.getX() + ", " + rel.getY() + ", " + rel.getZ();
        ITextComponent coords = new TextComponentTranslation("commands.test.coordinates", rel.getX(), rel.getY(), rel.getZ());
        // 1.12.2 has no copy-to-clipboard click: suggesting the line puts it in the chat box to copy.
        coords.getStyle().setBold(true).setColor(TextFormatting.GREEN)
                .setHoverEvent(new HoverEvent(HoverEvent.Action.SHOW_TEXT, new TextComponentTranslation("commands.test.coordinates.copy")))
                .setClickEvent(new ClickEvent(ClickEvent.Action.SUGGEST_COMMAND, "final BlockPos " + var + " = new BlockPos(" + text + ");"));
        success(sender, false, "commands.test.relative_position", ((TileEntityTestInstance) te).getTestName().getUnformattedText(), coords);
        return 1;
    }

    static int stopTests() {
        GameTestTicker.SINGLETON.clear();
        return 1;
    }

    /** 1.21.5's {@code trackAndStartRunner}: says when each batch starts and, when all are done, how they went. */
    public static int trackAndStartRunner(ICommandSender sender, GameTestRunner runner) {
        runner.addListener(new GameTestRunner.BatchListener() {
            @Override
            public void testBatchStarting(GameTestRunner.Batch batch) {
                success(sender, true, "commands.test.batch.starting", batch.environment.registeredName(), batch.index);
            }

            @Override
            public void testBatchFinished(GameTestRunner.Batch batch) {
            }
        });
        MultipleTestTracker tracker = new MultipleTestTracker(runner.getTestInfos());
        tracker.addListener(new SummaryDisplayer(sender, tracker));
        tracker.addFailureListener(info -> FailedTestTracker.rememberFailedTest(info.getTest()));
        runner.start();
        return 1;
    }

    /** 1.21.5's {@code TestSummaryDisplayer}. */
    static final class SummaryDisplayer implements GameTestInfo.GameTestListener {
        private final ICommandSender sender;
        private final MultipleTestTracker tracker;

        SummaryDisplayer(ICommandSender sender, MultipleTestTracker tracker) {
            this.sender = sender;
            this.tracker = tracker;
        }

        @Override
        public void testStructureLoaded(GameTestInfo info) {
        }

        @Override
        public void testPassed(GameTestInfo info, GameTestRunner runner) {
            showIfAllDone();
        }

        @Override
        public void testFailed(GameTestInfo info, GameTestRunner runner) {
            showIfAllDone();
        }

        @Override
        public void testAddedForRerun(GameTestInfo original, GameTestInfo copy, GameTestRunner runner) {
            this.tracker.addTestToTrack(copy);
        }

        private void showIfAllDone() {
            if (!this.tracker.isDone()) {
                return;
            }
            success(this.sender, true, TextFormatting.WHITE, "commands.test.summary", this.tracker.getTotalCount());
            if (this.tracker.hasFailedRequired()) {
                failure(this.sender, new TextComponentTranslation("commands.test.summary.failed", this.tracker.getFailedRequiredCount()));
            } else {
                success(this.sender, true, TextFormatting.GREEN, "commands.test.summary.all_required_passed");
            }
            if (this.tracker.hasFailedOptional()) {
                this.sender.sendMessage(new TextComponentTranslation("commands.test.summary.optional_failed", this.tracker.getFailedOptionalCount()));
            }
        }
    }

    // ---- making GameTestInfos

    private static List<GameTestInfo> toGameTestInfos(ICommandSender sender, WorldServer world, List<BlockPos> positions,
                                                      GameTestInfo.RetryOptions retry) {
        List<GameTestInfo> out = new ArrayList<GameTestInfo>();
        for (BlockPos p : positions) {
            GameTestInfo info = createGameTestInfo(p, sender, world, retry);
            if (info != null) {
                out.add(info);
            }
        }
        return out;
    }

    private static List<GameTestInfo> toGameTestInfo(ICommandSender sender, List<GameTestInstance> tests, WorldServer world,
                                                     GameTestInfo.RetryOptions retry, int rotationSteps) {
        List<GameTestInfo> out = new ArrayList<GameTestInfo>();
        for (GameTestInstance t : tests) {
            if (verifyStructureExists(sender, t.structure())) {
                out.add(new GameTestInfo(t, StructureUtils.rotationForSteps(rotationSteps), world, retry));
            }
        }
        return out;
    }

    @Nullable
    private static GameTestInfo createGameTestInfo(BlockPos pos, ICommandSender sender, WorldServer world, GameTestInfo.RetryOptions retry) {
        TileEntity te = world.getTileEntity(pos);
        if (!(te instanceof TileEntityTestInstance)) {
            failure(sender, new TextComponentTranslation("commands.test.error.test_instance_not_found.position", pos.getX(), pos.getY(), pos.getZ()));
            return null;
        }
        TileEntityTestInstance block = (TileEntityTestInstance) te;
        GameTestInstance test = GameTestRegistry.get(block.test());
        if (test == null) {
            failure(sender, new TextComponentTranslation("commands.test.error.non_existant_test", block.getTestName()));
            return null;
        }
        GameTestInfo info = new GameTestInfo(test, block.getRotation(), world, retry);
        info.setTestBlockPos(pos);
        return verifyStructureExists(sender, info.getStructure()) ? info : null;
    }

    private static boolean verifyStructureExists(ICommandSender sender, ResourceLocation structure) {
        if (TestStructures.get(structure) == null) {
            failure(sender, new TextComponentTranslation("commands.test.error.structure_not_found", structure.toString()));
            return false;
        }
        return true;
    }

    private static BlockPos createTestPositionAround(ICommandSender sender, WorldServer world) {
        BlockPos p = sender.getPosition();
        int surface = world.getHeight(p).getY();
        return new BlockPos(p.getX(), surface, p.getZ() + 3);
    }

    // ---- messages, as a command source's sendSuccess and sendFailure

    static void success(ICommandSender sender, boolean broadcast, String key, Object... args) {
        success(sender, broadcast, null, key, args);
    }

    /**
     * Today's {@code sendSuccess}: to the source (when command feedback is on), and with {@code broadcast} to the other
     * operators as an admin line, as 1.12.2's {@code notifyCommandListener} sends it.
     */
    static void success(ICommandSender sender, boolean broadcast, @Nullable TextFormatting color, String key, Object... args) {
        if (broadcast) {
            // Flag 1: not back to the sender (it gets the colored line below), except the server's log.
            notifyCommandListener(sender, SELF, 1, key, args);
        }
        if (sender instanceof MinecraftServer && broadcast) {
            return;
        }
        // As 1.12.2's notifyListener tells the sender: by the sendCommandFeedback rule, a command block by its output.
        boolean feedback = sender instanceof CommandBlockBaseLogic
                ? ((CommandBlockBaseLogic) sender).shouldTrackOutput()
                : sender.getServer() == null || sender.getServer().worlds[0].getGameRules().getBoolean("sendCommandFeedback");
        if (feedback) {
            ITextComponent c = new TextComponentTranslation(key, args);
            if (color != null) {
                c.getStyle().setColor(color);
            }
            sender.sendMessage(c);
        }
    }

    /** Today's {@code sendFailure}: red, to the source only. */
    static void failure(ICommandSender sender, ITextComponent message) {
        message.getStyle().setColor(TextFormatting.RED);
        sender.sendMessage(message);
    }

    // ---- completion

    private static final String[] SUBCOMMANDS = {"clearall", "clearthat", "clearthese", "create", "export", "exportclosest", "exportthat",
            "exportthese", "locate", "pos", "resetclosest", "resetthat", "resetthese", "run", "runclosest", "runfailed", "runmultiple", "runthat",
            "runthese", "stop", "verify"};

    @Override
    public List<String> getTabCompletions(MinecraftServer server, ICommandSender sender, String[] args, @Nullable BlockPos targetPos) {
        if (args.length == 1) {
            return getListOfStringsMatchingLastWord(args, SUBCOMMANDS);
        }
        String sub = args[0];
        if (args.length == 2 && (sub.equals("run") || sub.equals("runmultiple") || sub.equals("verify") || sub.equals("locate")
                || sub.equals("export") || sub.equals("create"))) {
            TreeSet<String> ids = new TreeSet<String>();
            for (GameTestInstance t : GameTestRegistry.all()) {
                ids.add(t.id().toString());
            }
            return getListOfStringsMatchingLastWord(args, ids);
        }
        boolean retryAt2 = sub.equals("runthese") || sub.equals("runclosest") || sub.equals("runthat");
        if ((retryAt2 && args.length == 3) || (sub.equals("run") && args.length == 4) || (sub.equals("runfailed") && (args.length == 2
                || args.length == 4))) {
            return getListOfStringsMatchingLastWord(args, "true", "false");
        }
        return Collections.<String>emptyList();
    }
}
