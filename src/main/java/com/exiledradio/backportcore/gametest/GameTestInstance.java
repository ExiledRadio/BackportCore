package com.exiledradio.backportcore.gametest;

import com.exiledradio.backportcore.block.BlockTestBlock;
import com.exiledradio.backportcore.block.TestBlockMode;
import com.exiledradio.backportcore.block.TileEntityTestBlock;

import com.google.gson.JsonObject;
import net.minecraft.block.state.IBlockState;
import net.minecraft.util.ResourceLocation;
import net.minecraft.util.Rotation;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.text.ITextComponent;
import net.minecraft.util.text.TextComponentString;
import net.minecraft.util.text.TextComponentTranslation;
import net.minecraft.util.text.TextFormatting;

import javax.annotation.Nullable;
import java.util.ArrayList;
import java.util.List;
import java.util.function.Consumer;
import java.util.function.Function;

/**
 * 1.21.5's {@code GameTestInstance} ({@code data/<ns>/test_instance/<path>.json}): a {@code block_based} test, run by the
 * test blocks of its structure, or a {@code function} test (only {@code minecraft:always_pass}, as the game has
 * outside its development builds), with its {@code TestData}: environment, structure, {@code max_ticks},
 * {@code setup_ticks}, {@code required}, {@code rotation}, {@code manual_only}, {@code max_attempts},
 * {@code required_successes} and {@code sky_access}. Since Core 1.8.0.
 */
public final class GameTestInstance {

    public static final ResourceLocation ALWAYS_PASS = new ResourceLocation("minecraft", "always_pass");

    final ResourceLocation id;
    @Nullable
    final ResourceLocation function;
    final TestEnvironment environment;
    final ResourceLocation structure;
    final int maxTicks;
    final int setupTicks;
    final boolean required;
    final Rotation rotation;
    final boolean manualOnly;
    final int maxAttempts;
    final int requiredSuccesses;
    final boolean skyAccess;

    GameTestInstance(ResourceLocation id, @Nullable ResourceLocation function, TestEnvironment environment, ResourceLocation structure,
                     int maxTicks, int setupTicks, boolean required, Rotation rotation, boolean manualOnly, int maxAttempts,
                     int requiredSuccesses, boolean skyAccess) {
        this.id = id;
        this.function = function;
        this.environment = environment;
        this.structure = structure;
        this.maxTicks = maxTicks;
        this.setupTicks = setupTicks;
        this.required = required;
        this.rotation = rotation;
        this.manualOnly = manualOnly;
        this.maxAttempts = maxAttempts;
        this.requiredSuccesses = requiredSuccesses;
        this.skyAccess = skyAccess;
    }

    /** Reads one file; throws on a bad one. */
    static GameTestInstance read(ResourceLocation id, JsonObject o, Function<ResourceLocation, TestEnvironment> environments) {
        String type = new ResourceLocation(o.get("type").getAsString()).toString();
        ResourceLocation function = null;
        if ("minecraft:function".equals(type)) {
            function = new ResourceLocation(o.get("function").getAsString());
        } else if (!"minecraft:block_based".equals(type)) {
            throw new IllegalArgumentException("Unknown test instance type " + type);
        }
        TestEnvironment env = TestEnvironment.read(o.get("environment"), environments);
        if (env == null) {
            throw new IllegalArgumentException("Unknown test environment " + o.get("environment"));
        }
        int maxTicks = positive(o, "max_ticks", -1);
        return new GameTestInstance(id, function, env, new ResourceLocation(o.get("structure").getAsString()), maxTicks,
                o.has("setup_ticks") ? Math.max(0, o.get("setup_ticks").getAsInt()) : 0,
                !o.has("required") || o.get("required").getAsBoolean(),
                o.has("rotation") ? rotation(o.get("rotation").getAsString()) : Rotation.NONE,
                o.has("manual_only") && o.get("manual_only").getAsBoolean(),
                positive(o, "max_attempts", 1), positive(o, "required_successes", 1),
                o.has("sky_access") && o.get("sky_access").getAsBoolean());
    }

    private static int positive(JsonObject o, String key, int fallback) {
        if (!o.has(key)) {
            if (fallback < 0) {
                throw new IllegalArgumentException("Missing " + key);
            }
            return fallback;
        }
        int v = o.get(key).getAsInt();
        if (v <= 0) {
            throw new IllegalArgumentException(key + " must be positive: " + v);
        }
        return v;
    }

    /** Today's {@code Rotation} names. */
    public static Rotation rotation(String name) {
        switch (name) {
            case "none": return Rotation.NONE;
            case "clockwise_90": return Rotation.CLOCKWISE_90;
            case "180": return Rotation.CLOCKWISE_180;
            case "counterclockwise_90": return Rotation.COUNTERCLOCKWISE_90;
            default: throw new IllegalArgumentException("Unknown rotation " + name);
        }
    }

    public static String rotationName(Rotation r) {
        switch (r) {
            case CLOCKWISE_90: return "clockwise_90";
            case CLOCKWISE_180: return "180";
            case COUNTERCLOCKWISE_90: return "counterclockwise_90";
            default: return "none";
        }
    }

    public ResourceLocation id() {
        return this.id;
    }

    public ResourceLocation structure() {
        return this.structure;
    }

    public int maxTicks() {
        return this.maxTicks;
    }

    public int setupTicks() {
        return this.setupTicks;
    }

    public boolean required() {
        return this.required;
    }

    public Rotation rotation() {
        return this.rotation;
    }

    public boolean manualOnly() {
        return this.manualOnly;
    }

    public int maxAttempts() {
        return this.maxAttempts;
    }

    public int requiredSuccesses() {
        return this.requiredSuccesses;
    }

    public boolean skyAccess() {
        return this.skyAccess;
    }

    public TestEnvironment batch() {
        return this.environment;
    }

    /** 1.21.5's {@code run}: a function test calls its function; a block-based one is run by its test blocks. */
    void run(GameTestHelper helper) {
        if (this.function != null) {
            if (!ALWAYS_PASS.equals(this.function)) {
                throw new IllegalStateException("Trying to access missing test function: " + this.function);
            }
            helper.succeed();
            return;
        }
        runBlockBased(helper);
    }

    /** 1.21.5's {@code BlockBasedTestInstance.run}. */
    private static void runBlockBased(GameTestHelper helper) {
        BlockPos start = findStartBlock(helper);
        TileEntityTestBlock startBlock = helper.getTestBlock(start);
        startBlock.trigger();
        helper.onEachTick(() -> {
            List<BlockPos> accept = findTestBlocks(helper, TestBlockMode.ACCEPT);
            if (accept.isEmpty()) {
                helper.fail(new TextComponentTranslation("test_block.error.missing", TestBlockMode.ACCEPT.displayName()));
            }
            boolean accepted = false;
            for (BlockPos p : accept) {
                if (helper.getTestBlock(p).hasTriggered()) {
                    accepted = true;
                    break;
                }
            }
            if (accepted) {
                helper.succeed();
            } else {
                forAllTriggered(helper, TestBlockMode.FAIL, b -> helper.fail(new TextComponentString(b.getMessage())));
                forAllTriggered(helper, TestBlockMode.LOG, TileEntityTestBlock::trigger);
            }
        });
    }

    private static void forAllTriggered(GameTestHelper helper, TestBlockMode mode, Consumer<TileEntityTestBlock> action) {
        for (BlockPos p : findTestBlocks(helper, mode)) {
            TileEntityTestBlock b = helper.getTestBlock(p);
            if (b.hasTriggered()) {
                action.accept(b);
                b.reset();
            }
        }
    }

    private static BlockPos findStartBlock(GameTestHelper helper) {
        List<BlockPos> found = findTestBlocks(helper, TestBlockMode.START);
        if (found.isEmpty()) {
            helper.fail(new TextComponentTranslation("test_block.error.missing", TestBlockMode.START.displayName()));
        }
        if (found.size() != 1) {
            helper.fail(new TextComponentTranslation("test_block.error.too_many", TestBlockMode.START.displayName()));
        }
        return found.get(0);
    }

    private static List<BlockPos> findTestBlocks(GameTestHelper helper, TestBlockMode mode) {
        List<BlockPos> out = new ArrayList<BlockPos>();
        helper.forEveryBlockInStructure(rel -> {
            IBlockState state = helper.getBlockState(rel);
            if (state.getBlock() instanceof BlockTestBlock && state.getValue(BlockTestBlock.MODE) == mode) {
                out.add(rel.toImmutable());
            }
        });
        return out;
    }

    /** 1.21.5's {@code describe}: type, function (for a function test), structure and batch, one row each. */
    public ITextComponent describe() {
        ITextComponent out = row("test_instance.description.type",
                new TextComponentTranslation(this.function != null ? "test_instance.type.function" : "test_instance.type.block_based"));
        if (this.function != null) {
            out.appendSibling(row("test_instance.description.function", new TextComponentString(this.function.toString())));
        }
        out.appendSibling(row("test_instance.description.structure", new TextComponentString(this.structure.toString())));
        out.appendSibling(row("test_instance.description.batch", new TextComponentString(this.environment.registeredName())));
        return out;
    }

    private static ITextComponent row(String key, ITextComponent value) {
        value.getStyle().setColor(TextFormatting.BLUE);
        ITextComponent r = new TextComponentTranslation(key, value);
        r.appendSibling(new TextComponentString("\n"));
        return r;
    }

    @Override
    public String toString() {
        return this.id.toString();
    }
}
