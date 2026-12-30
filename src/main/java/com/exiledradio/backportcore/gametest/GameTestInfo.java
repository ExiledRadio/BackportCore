package com.exiledradio.backportcore.gametest;

import com.exiledradio.backportcore.block.CoreBlocks;
import com.exiledradio.backportcore.block.TileEntityTestInstance;

import com.google.common.base.Stopwatch;
import net.minecraft.entity.Entity;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.tileentity.TileEntity;
import net.minecraft.util.ResourceLocation;
import net.minecraft.util.Rotation;
import net.minecraft.util.math.AxisAlignedBB;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.text.ITextComponent;
import net.minecraft.util.text.TextComponentTranslation;
import net.minecraft.world.WorldServer;
import net.minecraft.world.gen.structure.StructureBoundingBox;

import javax.annotation.Nullable;
import java.util.ArrayList;
import java.util.Collection;
import java.util.IdentityHashMap;
import java.util.Iterator;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.concurrent.TimeUnit;

/**
 * 1.21.5's {@code GameTestInfo}: one run of one test at one test instance block. It places the structure, counts
 * ticks from {@code -(setup_ticks + delay + 1)}, starts the test at tick 0, runs what the test scheduled for each tick
 * and fails it once {@code max_ticks} pass without a result. Since Core 1.8.0.
 */
public final class GameTestInfo {

    private final GameTestInstance test;
    @Nullable
    private BlockPos testBlockPos;
    private final WorldServer level;
    private final Collection<GameTestListener> listeners = new ArrayList<GameTestListener>();
    private final int timeoutTicks;
    /** Action to the tick it runs on; an identity map, as today's (each scheduled action is its own object). */
    private final Map<Runnable, Long> runAtTickTimeMap = new IdentityHashMap<Runnable, Long>();
    private boolean placedStructure;
    private boolean chunksLoaded;
    private int tickCount;
    private boolean started;
    private final RetryOptions retryOptions;
    private final Stopwatch timer = Stopwatch.createUnstarted();
    private boolean done;
    private final Rotation extraRotation;
    @Nullable
    private GameTestException error;
    @Nullable
    private TileEntityTestInstance testInstanceBlockEntity;

    public GameTestInfo(GameTestInstance test, Rotation extraRotation, WorldServer level, RetryOptions retryOptions) {
        this.test = test;
        this.level = level;
        this.retryOptions = retryOptions;
        this.timeoutTicks = test.maxTicks();
        this.extraRotation = extraRotation;
    }

    public void setTestBlockPos(@Nullable BlockPos pos) {
        this.testBlockPos = pos;
    }

    public GameTestInfo startExecution(int delay) {
        this.tickCount = -(this.test.setupTicks() + delay + 1);
        return this;
    }

    public void placeStructure() {
        if (this.placedStructure) {
            return;
        }
        TileEntityTestInstance te = getTestInstanceBlockEntity();
        if (!te.placeStructure()) {
            fail(new TextComponentTranslation("test.error.structure.failure", te.getTestName().getUnformattedText()));
        }
        this.placedStructure = true;
        te.encaseStructure();
        StructureBoundingBox box = te.getStructureBoundingBox();
        StructureUtils.clearTicks(this.level, box);
        this.listeners.forEach(l -> l.testStructureLoaded(this));
    }

    public void tick(GameTestRunner runner) {
        if (isDone()) {
            return;
        }
        if (!this.placedStructure) {
            fail(new TextComponentTranslation("test.error.ticking_without_structure"));
        }
        if (this.testInstanceBlockEntity == null) {
            fail(new TextComponentTranslation("test.error.missing_block_entity"));
        }
        if (this.error != null) {
            finish();
        }
        if (this.chunksLoaded || (this.testInstanceBlockEntity != null && StructureUtils.loaded(this.level,
                this.testInstanceBlockEntity.getStructureBoundingBox()))) {
            this.chunksLoaded = true;
            tickInternal();
            if (isDone()) {
                if (this.error != null) {
                    new ArrayList<GameTestListener>(this.listeners).forEach(l -> l.testFailed(this, runner));
                } else {
                    new ArrayList<GameTestListener>(this.listeners).forEach(l -> l.testPassed(this, runner));
                }
            }
        }
    }

    private void tickInternal() {
        this.tickCount++;
        if (this.tickCount < 0) {
            return;
        }
        if (!this.started) {
            startTest();
        }
        Iterator<Map.Entry<Runnable, Long>> it = this.runAtTickTimeMap.entrySet().iterator();
        List<Runnable> due = new ArrayList<Runnable>();
        while (it.hasNext()) {
            Map.Entry<Runnable, Long> e = it.next();
            if (e.getValue() <= (long) this.tickCount) {
                due.add(e.getKey());
                it.remove();
            }
        }
        for (Runnable r : due) {
            try {
                r.run();
            } catch (GameTestException e) {
                fail(e);
            } catch (Exception e) {
                fail(new GameTestException.Unknown(e));
            }
        }
        if (this.tickCount > this.timeoutTicks) {
            fail(new GameTestException.Timeout(new TextComponentTranslation("test.error.timeout.no_result", this.test.maxTicks())));
        }
    }

    private void startTest() {
        if (this.started) {
            return;
        }
        this.started = true;
        this.timer.start();
        getTestInstanceBlockEntity().setRunning();
        try {
            this.test.run(new GameTestHelper(this));
        } catch (GameTestException e) {
            fail(e);
        } catch (Exception e) {
            fail(new GameTestException.Unknown(e));
        }
    }

    void setRunAtTickTime(long tick, Runnable action) {
        // A new object per tick, as today's method reference is: each is its own entry.
        Runnable own = action::run;
        this.runAtTickTimeMap.put(own, tick);
    }

    public ResourceLocation id() {
        return this.test.id();
    }

    @Nullable
    public BlockPos getTestBlockPos() {
        return this.testBlockPos;
    }

    public BlockPos getTestOrigin() {
        return this.testInstanceBlockEntity.getStartCorner();
    }

    public AxisAlignedBB getStructureBounds() {
        return getTestInstanceBlockEntity().getStructureBounds();
    }

    public TileEntityTestInstance getTestInstanceBlockEntity() {
        if (this.testInstanceBlockEntity == null) {
            if (this.testBlockPos == null) {
                throw new IllegalStateException("This GameTestInfo has no position");
            }
            TileEntity te = this.level.getTileEntity(this.testBlockPos);
            if (te instanceof TileEntityTestInstance) {
                this.testInstanceBlockEntity = (TileEntityTestInstance) te;
            }
            if (this.testInstanceBlockEntity == null) {
                throw new IllegalStateException("Could not find a test instance block entity at the given coordinate " + this.testBlockPos);
            }
        }
        return this.testInstanceBlockEntity;
    }

    public WorldServer getLevel() {
        return this.level;
    }

    public boolean hasSucceeded() {
        return this.done && this.error == null;
    }

    public boolean hasFailed() {
        return this.error != null;
    }

    public boolean hasStarted() {
        return this.started;
    }

    public boolean isDone() {
        return this.done;
    }

    public long getRunTime() {
        return this.timer.elapsed(TimeUnit.MILLISECONDS);
    }

    private void finish() {
        if (!this.done) {
            this.done = true;
            if (this.timer.isRunning()) {
                this.timer.stop();
            }
        }
    }

    /** 1.21.5's {@code succeed}: done, and every entity but players in and around the structure is removed. */
    public void succeed() {
        if (this.error == null) {
            finish();
            AxisAlignedBB box = getStructureBounds().grow(1.0);
            for (Entity e : this.level.getEntitiesWithinAABB(Entity.class, box, e -> !(e instanceof EntityPlayer))) {
                e.setDead();
            }
        }
    }

    public void fail(ITextComponent message) {
        fail(new GameTestException.Assert(message, this.tickCount));
    }

    public void fail(GameTestException e) {
        this.error = e;
    }

    @Nullable
    public GameTestException getError() {
        return this.error;
    }

    @Override
    public String toString() {
        return id().toString();
    }

    public void addListener(GameTestListener listener) {
        this.listeners.add(listener);
    }

    /** Places the test instance block (test, size of the structure, the extra rotation) and the structure. */
    public GameTestInfo prepareTestStructure() {
        this.testInstanceBlockEntity = createTestInstanceBlock(Objects.requireNonNull(this.testBlockPos), this.extraRotation, this.level);
        placeStructure();
        return this;
    }

    private TileEntityTestInstance createTestInstanceBlock(BlockPos pos, Rotation rotation, WorldServer world) {
        world.setBlockState(pos, CoreBlocks.testInstanceBlock.getDefaultState());
        TileEntityTestInstance te = (TileEntityTestInstance) Objects.requireNonNull(world.getTileEntity(pos));
        BlockPos size = TestStructures.size(world, this.test.id());
        te.set(new TileEntityTestInstance.Data(this.test.id(), size == null ? new BlockPos(1, 1, 1) : size, rotation, false,
                TileEntityTestInstance.Status.CLEARED, null));
        return te;
    }

    int getTick() {
        return this.tickCount;
    }

    public boolean isRequired() {
        return this.test.required();
    }

    public boolean isOptional() {
        return !this.test.required();
    }

    public ResourceLocation getStructure() {
        return this.test.structure();
    }

    /** The test's own rotation turned by the run's. */
    public Rotation getRotation() {
        return this.test.rotation().add(this.extraRotation);
    }

    public GameTestInstance getTest() {
        return this.test;
    }

    public int getTimeoutTicks() {
        return this.timeoutTicks;
    }

    public boolean isFlaky() {
        return this.test.maxAttempts() > 1;
    }

    public int maxAttempts() {
        return this.test.maxAttempts();
    }

    public int requiredSuccesses() {
        return this.test.requiredSuccesses();
    }

    public RetryOptions retryOptions() {
        return this.retryOptions;
    }

    Collection<GameTestListener> getListeners() {
        return new ArrayList<GameTestListener>(this.listeners);
    }

    public GameTestInfo copyReset() {
        GameTestInfo copy = new GameTestInfo(this.test, this.extraRotation, this.level, this.retryOptions);
        if (this.testBlockPos != null) {
            copy.setTestBlockPos(this.testBlockPos);
        }
        return copy;
    }

    /** Today's {@code GameTestListener}. */
    public interface GameTestListener {
        void testStructureLoaded(GameTestInfo info);

        void testPassed(GameTestInfo info, GameTestRunner runner);

        void testFailed(GameTestInfo info, GameTestRunner runner);

        void testAddedForRerun(GameTestInfo original, GameTestInfo copy, GameTestRunner runner);
    }

    /** Today's {@code RetryOptions}. */
    public static final class RetryOptions {
        private static final RetryOptions NO_RETRIES = new RetryOptions(1, true);
        final int numberOfTries;
        final boolean haltOnFailure;

        public RetryOptions(int numberOfTries, boolean haltOnFailure) {
            this.numberOfTries = numberOfTries;
            this.haltOnFailure = haltOnFailure;
        }

        public static RetryOptions noRetries() {
            return NO_RETRIES;
        }

        boolean unlimitedTries() {
            return this.numberOfTries < 1;
        }

        boolean hasTriesLeft(int attempts, int successes) {
            boolean failed = attempts != successes;
            boolean left = unlimitedTries() || attempts < this.numberOfTries;
            return left && (!failed || !this.haltOnFailure);
        }

        boolean hasRetries() {
            return this.numberOfTries != 1;
        }
    }
}
