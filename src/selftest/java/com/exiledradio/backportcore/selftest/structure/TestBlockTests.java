package com.exiledradio.backportcore.selftest.structure;

import com.exiledradio.backportcore.block.BlockTestBlock;
import com.exiledradio.backportcore.block.CoreBlocks;
import com.exiledradio.backportcore.block.ItemTestBlock;
import com.exiledradio.backportcore.block.TestBlockMode;
import com.exiledradio.backportcore.block.TestBlocksNetwork;
import com.exiledradio.backportcore.block.TileEntityTestBlock;
import com.exiledradio.backportcore.block.TileEntityTestInstance;
import com.exiledradio.backportcore.gametest.GameTestRegistry;
import com.exiledradio.backportcore.gametest.StructureUtils;
import com.exiledradio.backportcore.gametest.TestStructures;

import net.minecraft.block.state.IBlockState;
import net.minecraft.command.ICommandSender;
import net.minecraft.entity.Entity;
import net.minecraft.init.Blocks;
import net.minecraft.item.ItemStack;
import net.minecraft.server.MinecraftServer;
import net.minecraft.tileentity.TileEntity;
import net.minecraft.util.EnumActionResult;
import net.minecraft.util.EnumFacing;
import net.minecraft.util.EnumHand;
import net.minecraft.util.ResourceLocation;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Vec3d;
import net.minecraft.util.text.ITextComponent;
import net.minecraft.util.text.TextComponentTranslation;
import net.minecraft.world.World;
import net.minecraft.world.WorldServer;
import net.minecraftforge.common.DimensionManager;

import javax.annotation.Nullable;
import java.io.File;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.ArrayList;
import java.util.List;

import static com.exiledradio.backportcore.selftest.SelfTestRunner.check;
import static com.exiledradio.backportcore.selftest.SelfTestRunner.then;

/**
 * 1.21.5's test blocks ({@code block.BlockTestBlock}, {@code block.BlockTestInstance}) and {@code /test}: operator-only
 * placing, the screen's mode and message packet (with its operator check), the start block's power, and a passing, a
 * failing and a timed-out block-based test run by {@code /test run} from a world data pack, each checked by its chat
 * summary and its test instance block's status.
 */
public final class TestBlockTests {

    private static final String NS = "bcst";

    private TestBlockTests() {
    }

    /** A command source that keeps what it is told, standing where the tests are built. */
    static final class Listener implements ICommandSender {
        final WorldServer world;
        final BlockPos pos;
        final List<ITextComponent> said = new ArrayList<ITextComponent>();

        Listener(WorldServer world, BlockPos pos) {
            this.world = world;
            this.pos = pos;
        }

        @Override
        public String getName() {
            return "[BCTestRunner]";
        }

        @Override
        public void sendMessage(ITextComponent component) {
            this.said.add(component);
        }

        @Override
        public boolean canUseCommand(int permLevel, String commandName) {
            return true;
        }

        @Override
        public BlockPos getPosition() {
            return this.pos;
        }

        @Override
        public Vec3d getPositionVector() {
            return new Vec3d(this.pos.getX() + 0.5, this.pos.getY(), this.pos.getZ() + 0.5);
        }

        @Override
        public World getEntityWorld() {
            return this.world;
        }

        @Nullable
        @Override
        public Entity getCommandSenderEntity() {
            return null;
        }

        @Nullable
        @Override
        public MinecraftServer getServer() {
            return this.world.getMinecraftServer();
        }

        boolean saidKey(String key) {
            for (ITextComponent c : this.said) {
                if (c instanceof TextComponentTranslation && key.equals(((TextComponentTranslation) c).getKey())) {
                    return true;
                }
            }
            return false;
        }

        String text() {
            StringBuilder b = new StringBuilder();
            for (ITextComponent c : this.said) {
                b.append(c instanceof TextComponentTranslation ? ((TextComponentTranslation) c).getKey() : c.getUnformattedText()).append(" | ");
            }
            return b.toString();
        }
    }

    private static BlockPos base(WorldServer world) {
        BlockPos spawn = world.getSpawnPoint();
        return new BlockPos(spawn.getX() + 40, 200, spawn.getZ() - 60);
    }

    /** Where /test runs (its grid starts three blocks south of here, on the surface). */
    private static BlockPos runAt(WorldServer world, int lane) {
        BlockPos spawn = world.getSpawnPoint();
        return new BlockPos(spawn.getX() + 40 + lane * 16, 100, spawn.getZ() + 40);
    }

    private static TileEntityTestBlock testBlock(WorldServer world, BlockPos pos, TestBlockMode mode, String message) {
        world.setBlockState(pos, CoreBlocks.testBlock.getDefaultState().withProperty(BlockTestBlock.MODE, mode), 2);
        TileEntityTestBlock te = (TileEntityTestBlock) world.getTileEntity(pos);
        te.setMode(mode);
        te.setMessage(message);
        te.markDirty();
        return te;
    }

    /** Builds a row of test blocks (null: air) on a stone floor, saves it as {@code bcst:<name>} and writes its test instance. */
    private static void makeTest(WorldServer world, BlockPos at, String name, int maxTicks, TestBlockMode... row) throws Exception {
        for (int x = 0; x < row.length; x++) {
            for (int y = 0; y < 2; y++) {
                world.setBlockToAir(at.add(x, y, 0));
            }
            world.setBlockState(at.add(x, -1, 0), Blocks.STONE.getDefaultState());
        }
        for (int x = 0; x < row.length; x++) {
            if (row[x] != null) {
                testBlock(world, at.add(x, 0, 0), row[x], row[x] == TestBlockMode.FAIL ? "selftest boom" : "");
            }
        }
        // Today's tests stand on their own floor: the saved box takes one layer of floor too.
        ResourceLocation structure = new ResourceLocation(NS, "bcst_" + name);
        check("testblocks: Save Structure writes " + structure,
                TestStructures.save(world, structure, at.down(), new BlockPos(row.length, 3, 1), true), structure);
        File dir = new File(DimensionManager.getCurrentSaveRootDirectory(), "datapacks/bcselftest/data/" + NS + "/test_instance");
        if (!dir.isDirectory() && !dir.mkdirs()) {
            throw new IllegalStateException("could not make " + dir);
        }
        String json = "{\"type\":\"minecraft:block_based\",\"environment\":\"minecraft:default\",\"structure\":\"" + structure
                + "\",\"max_ticks\":" + maxTicks + "}";
        Files.write(new File(dir, name + ".json").toPath(), json.getBytes(StandardCharsets.UTF_8));
        File pack = new File(DimensionManager.getCurrentSaveRootDirectory(), "datapacks/bcselftest/pack.mcmeta");
        Files.write(pack.toPath(), "{\"pack\":{\"pack_format\":71,\"description\":\"\"}}".getBytes(StandardCharsets.UTF_8));
    }

    @Nullable
    private static TileEntityTestInstance instanceNear(WorldServer world, BlockPos at) {
        for (BlockPos p : StructureUtils.findTestBlocks(at, 15, world)) {
            TileEntity te = world.getTileEntity(p);
            if (te instanceof TileEntityTestInstance) {
                return (TileEntityTestInstance) te;
            }
        }
        return null;
    }

    private static final Listener[] RUNS = new Listener[3];

    private static void run(WorldServer world, int lane, String test) {
        Listener l = new Listener(world, runAt(world, lane));
        RUNS[lane] = l;
        world.getMinecraftServer().getCommandManager().executeCommand(l, "test run " + NS + ":" + test);
    }

    public static void schedule() {
        then(1, "testblocks: placing and modes", world -> {
            BlockPos base = base(world);
            world.getChunk(base);
            JigsawBlockTests.Player op = new JigsawBlockTests.Player(world, "[BCTestOp]", true);
            JigsawBlockTests.Player non = new JigsawBlockTests.Player(world, "[BCTestCreative]", false);
            for (int i = 0; i < 6; i++) {
                world.setBlockState(base.add(i * 2, 0, 0), Blocks.STONE.getDefaultState());
                world.setBlockToAir(base.add(i * 2, 1, 0));
            }
            non.setHeldItem(EnumHand.MAIN_HAND, ItemTestBlock.stack(TestBlockMode.LOG));
            EnumActionResult r = non.getHeldItemMainhand().onItemUse(non, world, base, EnumHand.MAIN_HAND, EnumFacing.UP, 0.5F, 1.0F, 0.5F);
            check("testblocks: a creative player who is not an operator cannot place a test block", r == EnumActionResult.FAIL
                    && world.isAirBlock(base.up()), r);

            TestBlockMode[] modes = TestBlockMode.values();
            for (int i = 0; i < modes.length; i++) {
                BlockPos floor = base.add(i * 2, 0, 0);
                op.setHeldItem(EnumHand.MAIN_HAND, ItemTestBlock.stack(modes[i]));
                EnumActionResult placed = op.getHeldItemMainhand().onItemUse(op, world, floor, EnumHand.MAIN_HAND, EnumFacing.UP, 0.5F, 1.0F, 0.5F);
                IBlockState s = world.getBlockState(floor.up());
                TileEntity te = world.getTileEntity(floor.up());
                check("testblocks: an operator places the " + modes[i].getName() + " test block", placed == EnumActionResult.SUCCESS
                        && s.getBlock() == CoreBlocks.testBlock && s.getValue(BlockTestBlock.MODE) == modes[i]
                        && te instanceof TileEntityTestBlock && ((TileEntityTestBlock) te).getMode() == modes[i], placed + " " + s);
            }
            BlockPos instanceFloor = base.add(8, 0, 0);
            op.setHeldItem(EnumHand.MAIN_HAND, new ItemStack(CoreBlocks.testInstanceItem));
            EnumActionResult placed = op.getHeldItemMainhand().onItemUse(op, world, instanceFloor, EnumHand.MAIN_HAND, EnumFacing.UP, 0.5F, 1.0F, 0.5F);
            check("testblocks: an operator places the test instance block", placed == EnumActionResult.SUCCESS
                    && world.getTileEntity(instanceFloor.up()) instanceof TileEntityTestInstance, placed);
            IBlockState logState = world.getBlockState(base.add(2, 1, 0));
            check("testblocks: unbreakable, no drops", logState.getBlockHardness(world, base.add(2, 1, 0)) < 0
                    && logState.getBlock().getDrops(world, base.add(2, 1, 0), logState, 0).isEmpty(), "");

            // The screen's Done: mode and message, from an operator only.
            BlockPos logPos = base.add(2, 1, 0);
            boolean refused = !TestBlocksNetwork.apply(non, new TestBlocksNetwork.SetTestBlock(logPos, TestBlockMode.FAIL, "nope"));
            TileEntityTestBlock logBlock = (TileEntityTestBlock) world.getTileEntity(logPos);
            check("testblocks: a non-operator's mode packet is refused", refused && logBlock.getMode() == TestBlockMode.LOG, logBlock.getMode());
            boolean took = TestBlocksNetwork.apply(op, new TestBlocksNetwork.SetTestBlock(logPos, TestBlockMode.FAIL, "hello"));
            logBlock = (TileEntityTestBlock) world.getTileEntity(logPos);
            check("testblocks: an operator's packet switches log to fail and sets the message", took && logBlock.getMode() == TestBlockMode.FAIL
                    && world.getBlockState(logPos).getValue(BlockTestBlock.MODE) == TestBlockMode.FAIL && "hello".equals(logBlock.getMessage()),
                    logBlock.getMode() + " " + logBlock.getMessage());
            TestBlocksNetwork.apply(op, new TestBlocksNetwork.SetTestBlock(logPos, TestBlockMode.ACCEPT, ""));
            check("testblocks: and on to accept", ((TileEntityTestBlock) world.getTileEntity(logPos)).getMode() == TestBlockMode.ACCEPT,
                    world.getBlockState(logPos));

            // A powered start block gives 15 on every side; an unpowered one nothing.
            BlockPos startPos = base.up();
            TileEntityTestBlock start = (TileEntityTestBlock) world.getTileEntity(startPos);
            int before = world.getRedstonePower(startPos, EnumFacing.WEST);
            start.trigger();
            int after = world.getRedstonePower(startPos, EnumFacing.WEST);
            check("testblocks: a triggered start block powers its neighbors (15)", before == 0 && start.isPowered() && after == 15
                    && world.isBlockPowered(startPos.east()), before + " -> " + after);
            start.reset();
        });

        then(2, "testblocks: writing tests", world -> {
            BlockPos at = base(world).add(0, 0, 6);
            makeTest(world, at, "pass", 40, TestBlockMode.START, TestBlockMode.ACCEPT);
            makeTest(world, at.add(0, 0, 4), "fail", 40, TestBlockMode.FAIL, TestBlockMode.START, null, TestBlockMode.ACCEPT);
            makeTest(world, at.add(0, 0, 8), "timeout", 20, TestBlockMode.START, null, TestBlockMode.ACCEPT);
            GameTestRegistry.reload();
            check("testblocks: the world data pack's three test instances and the built-in always_pass are known",
                    GameTestRegistry.get(new ResourceLocation(NS, "pass")) != null && GameTestRegistry.get(new ResourceLocation(NS, "fail")) != null
                            && GameTestRegistry.get(new ResourceLocation(NS, "timeout")) != null
                            && GameTestRegistry.get(new ResourceLocation("minecraft", "always_pass")) != null, GameTestRegistry.all().size());
            run(world, 0, "pass");
            check("testblocks: /test run says it is running one test", RUNS[0].saidKey("commands.test.run.running"), RUNS[0].text());
        });

        then(60, "testblocks: the passing test", world -> {
            Listener l = RUNS[0];
            check("testblocks: /test run of [start][accept] passes", l.saidKey("commands.test.summary") && l.saidKey("commands.test.summary.all_required_passed")
                    && !l.saidKey("commands.test.summary.failed"), l.text());
            TileEntityTestInstance te = instanceNear(world, l.pos);
            check("testblocks: its test instance block is finished with no error", te != null && te.status() == TileEntityTestInstance.Status.FINISHED
                    && te.errorMessage() == null, te == null ? "no block" : te.status() + " " + te.errorMessage());
            run(world, 1, "fail");
        });

        then(60, "testblocks: the failing test", world -> {
            Listener l = RUNS[1];
            check("testblocks: /test run of [fail][start][ ][accept] fails", l.saidKey("commands.test.summary.failed")
                    && !l.saidKey("commands.test.summary.all_required_passed"), l.text());
            TileEntityTestInstance te = instanceNear(world, l.pos);
            String error = te == null || te.errorMessage() == null ? "" : te.errorMessage().getUnformattedText();
            check("testblocks: its test instance block has the fail block's message", te != null && te.status() == TileEntityTestInstance.Status.FINISHED
                    && error.contains("selftest boom"), error);
            run(world, 2, "timeout");
        });

        then(60, "testblocks: the timed-out test", world -> {
            Listener l = RUNS[2];
            check("testblocks: /test run of [start][ ][accept] times out and fails", l.saidKey("commands.test.summary.failed"), l.text());
            TileEntityTestInstance te = instanceNear(world, l.pos);
            ITextComponent e = te == null ? null : te.errorMessage();
            // The error is test.error.tick around test.error.timeout.no_result, as today's.
            String json = e == null ? "" : ITextComponent.Serializer.componentToJson(e);
            check("testblocks: its error is the timeout", json.contains("test.error.timeout.no_result"), json);

            Listener bad = new Listener(world, runAt(world, 0));
            world.getMinecraftServer().getCommandManager().executeCommand(bad, "test run " + NS + ":nothing_*");
            check("testblocks: an unmatched selector is refused", !bad.said.isEmpty() && bad.said.get(0) instanceof TextComponentTranslation
                    && "argument.resource_selector.not_found".equals(((TextComponentTranslation) bad.said.get(0)).getKey()), bad.text());
            com.exiledradio.backportcore.gametest.GameTestTicker.SINGLETON.clear();
        });
    }
}
