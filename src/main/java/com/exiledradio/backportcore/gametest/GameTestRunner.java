package com.exiledradio.backportcore.gametest;

import com.exiledradio.backportcore.BackportCore;
import com.exiledradio.backportcore.gametest.GameTestInfo.GameTestListener;

import net.minecraft.util.math.AxisAlignedBB;
import net.minecraft.util.math.BlockPos;
import net.minecraft.world.WorldServer;

import javax.annotation.Nullable;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.stream.Collectors;

/**
 * 1.21.5's {@code GameTestRunner}: runs its tests batch by batch (a batch is up to 50 tests of one environment), sets
 * the environment up before a batch and tears it down after, places each test's structure (where its test instance
 * block is, or on a grid), hands the tests to the {@link GameTestTicker} and starts reruns. Since Core 1.8.0.
 */
public final class GameTestRunner {

    public static final int DEFAULT_TESTS_PER_ROW = 8;

    final WorldServer level;
    private final GameTestTicker testTicker;
    private final List<GameTestInfo> allTestInfos;
    private List<Batch> batches;
    final List<BatchListener> batchListeners = new ArrayList<BatchListener>();
    private final List<GameTestInfo> scheduledForRerun = new ArrayList<GameTestInfo>();
    private final Batcher testBatcher;
    private boolean stopped = true;
    @Nullable
    private TestEnvironment currentEnvironment;
    private final StructureSpawner existingStructureSpawner;
    private final StructureSpawner newStructureSpawner;
    final boolean haltOnError;

    GameTestRunner(Batcher batcher, Collection<Batch> batches, WorldServer level, GameTestTicker ticker, StructureSpawner existing,
                   StructureSpawner fresh, boolean haltOnError) {
        this.level = level;
        this.testTicker = ticker;
        this.testBatcher = batcher;
        this.existingStructureSpawner = existing;
        this.newStructureSpawner = fresh;
        this.batches = new ArrayList<Batch>(batches);
        this.haltOnError = haltOnError;
        this.allTestInfos = new ArrayList<GameTestInfo>();
        for (Batch b : this.batches) {
            this.allTestInfos.addAll(b.infos);
        }
        ticker.setRunner(this);
        this.allTestInfos.forEach(i -> i.addListener(new ReportGameListener()));
    }

    public List<GameTestInfo> getTestInfos() {
        return this.allTestInfos;
    }

    public void start() {
        this.stopped = false;
        runBatch(0);
    }

    public void stop() {
        this.stopped = true;
        if (this.currentEnvironment != null) {
            endCurrentEnvironment();
        }
    }

    public void rerunTest(GameTestInfo info) {
        GameTestInfo copy = info.copyReset();
        info.getListeners().forEach(l -> l.testAddedForRerun(info, copy, this));
        this.allTestInfos.add(copy);
        this.scheduledForRerun.add(copy);
        if (this.stopped) {
            runScheduledRerunTests();
        }
    }

    void runBatch(int index) {
        if (index >= this.batches.size()) {
            endCurrentEnvironment();
            runScheduledRerunTests();
            return;
        }
        Batch batch = this.batches.get(index);
        this.existingStructureSpawner.onBatchStart(this.level);
        this.newStructureSpawner.onBatchStart(this.level);
        List<GameTestInfo> infos = new ArrayList<GameTestInfo>();
        for (GameTestInfo i : batch.infos) {
            spawn(i).ifPresent(infos::add);
        }
        BackportCore.LOGGER.info("Running test environment '{}' batch {} ({} tests)...", batch.environment.registeredName(), batch.index,
                infos.size());
        if (this.currentEnvironment != batch.environment) {
            endCurrentEnvironment();
            this.currentEnvironment = batch.environment;
            this.currentEnvironment.setup(this.level);
        }
        this.batchListeners.forEach(l -> l.testBatchStarting(batch));
        MultipleTestTracker tracker = new MultipleTestTracker();
        infos.forEach(tracker::addTestToTrack);
        tracker.addListener(new GameTestListener() {
            private void testCompleted() {
                if (tracker.isDone()) {
                    GameTestRunner.this.batchListeners.forEach(l -> l.testBatchFinished(batch));
                    GameTestRunner.this.runBatch(index + 1);
                }
            }

            @Override
            public void testStructureLoaded(GameTestInfo info) {
            }

            @Override
            public void testPassed(GameTestInfo info, GameTestRunner runner) {
                testCompleted();
            }

            @Override
            public void testFailed(GameTestInfo info, GameTestRunner runner) {
                if (GameTestRunner.this.haltOnError) {
                    GameTestRunner.this.endCurrentEnvironment();
                    GameTestTicker.SINGLETON.clear();
                } else {
                    testCompleted();
                }
            }

            @Override
            public void testAddedForRerun(GameTestInfo original, GameTestInfo copy, GameTestRunner runner) {
            }
        });
        infos.forEach(this.testTicker::add);
    }

    void endCurrentEnvironment() {
        if (this.currentEnvironment != null) {
            this.currentEnvironment.teardown(this.level);
            this.currentEnvironment = null;
        }
    }

    private void runScheduledRerunTests() {
        if (!this.scheduledForRerun.isEmpty()) {
            BackportCore.LOGGER.info("Starting re-run of tests: {}",
                    this.scheduledForRerun.stream().map(i -> i.id().toString()).collect(Collectors.joining(", ")));
            this.batches = new ArrayList<Batch>(this.testBatcher.batch(this.scheduledForRerun));
            this.scheduledForRerun.clear();
            this.stopped = false;
            runBatch(0);
        } else {
            this.batches = Collections.emptyList();
            this.stopped = true;
        }
    }

    public void addListener(BatchListener listener) {
        this.batchListeners.add(listener);
    }

    private Optional<GameTestInfo> spawn(GameTestInfo info) {
        return info.getTestBlockPos() == null ? this.newStructureSpawner.spawnStructure(info) : this.existingStructureSpawner.spawnStructure(info);
    }

    // ---- batches

    /** Today's {@code GameTestBatch}. */
    public static final class Batch {
        public final int index;
        public final Collection<GameTestInfo> infos;
        public final TestEnvironment environment;

        Batch(int index, Collection<GameTestInfo> infos, TestEnvironment environment) {
            this.index = index;
            this.infos = infos;
            this.environment = environment;
        }
    }

    public interface Batcher {
        Collection<Batch> batch(Collection<GameTestInfo> infos);
    }

    /** Today's {@code GameTestBatchFactory.fromGameTestInfo}: by environment, then in runs of {@code size}. */
    public static Batcher batcher(int size) {
        return infos -> {
            Map<TestEnvironment, List<GameTestInfo>> byEnv = new LinkedHashMap<TestEnvironment, List<GameTestInfo>>();
            for (GameTestInfo i : infos) {
                if (i != null) {
                    byEnv.computeIfAbsent(i.getTest().batch(), k -> new ArrayList<GameTestInfo>()).add(i);
                }
            }
            List<Batch> out = new ArrayList<Batch>();
            for (Map.Entry<TestEnvironment, List<GameTestInfo>> e : byEnv.entrySet()) {
                List<GameTestInfo> list = e.getValue();
                int index = 0;
                for (int from = 0; from < list.size(); from += size) {
                    out.add(new Batch(index++, new ArrayList<GameTestInfo>(list.subList(from, Math.min(list.size(), from + size))), e.getKey()));
                }
            }
            return out;
        };
    }

    public interface BatchListener {
        void testBatchStarting(Batch batch);

        void testBatchFinished(Batch batch);
    }

    // ---- placing structures

    public interface StructureSpawner {
        /** Today's {@code IN_PLACE}: at the test's own test instance block. */
        StructureSpawner IN_PLACE = info -> Optional.of(info.prepareTestStructure().startExecution(1));
        StructureSpawner NOT_SET = info -> Optional.empty();

        Optional<GameTestInfo> spawnStructure(GameTestInfo info);

        default void onBatchStart(WorldServer world) {
        }
    }

    /** Today's {@code StructureGridSpawner}: tests in rows, 5 blocks apart, 6 between rows. */
    public static final class GridSpawner implements StructureSpawner {
        private final int testsPerRow;
        private int currentRowCount;
        @Nullable
        private AxisAlignedBB rowBounds;
        private BlockPos.MutableBlockPos next;
        private final BlockPos first;
        private final boolean clearOnBatch;
        private final Collection<GameTestInfo> testInLastBatch = new ArrayList<GameTestInfo>();

        public GridSpawner(BlockPos first, int testsPerRow, boolean clearOnBatch) {
            this.testsPerRow = testsPerRow;
            this.next = new BlockPos.MutableBlockPos(first);
            this.rowBounds = new AxisAlignedBB(first);
            this.first = first;
            this.clearOnBatch = clearOnBatch;
        }

        @Override
        public void onBatchStart(WorldServer world) {
            if (this.clearOnBatch) {
                this.testInLastBatch.forEach(i -> StructureUtils.clearSpaceForStructure(i.getTestInstanceBlockEntity().getStructureBoundingBox(), world));
                this.testInLastBatch.clear();
                this.rowBounds = new AxisAlignedBB(this.first);
                this.next.setPos(this.first);
            }
        }

        @Override
        public Optional<GameTestInfo> spawnStructure(GameTestInfo info) {
            BlockPos at = this.next.toImmutable();
            info.setTestBlockPos(at);
            info.prepareTestStructure().startExecution(1);
            AxisAlignedBB box = info.getTestInstanceBlockEntity().getStructureBounds();
            this.rowBounds = this.rowBounds.union(box);
            this.next.setPos(this.next.getX() + (int) (box.maxX - box.minX) + 5, this.next.getY(), this.next.getZ());
            if (++this.currentRowCount >= this.testsPerRow) {
                this.currentRowCount = 0;
                this.next.setPos(this.first.getX(), this.next.getY(), this.next.getZ() + (int) (this.rowBounds.maxZ - this.rowBounds.minZ) + 6);
                this.rowBounds = new AxisAlignedBB(this.next.toImmutable());
            }
            this.testInLastBatch.add(info);
            return Optional.of(info);
        }
    }

    // ---- building

    public static final class Builder {
        private final WorldServer level;
        private Batcher batcher = GameTestRunner.batcher(50);
        private StructureSpawner existing = StructureSpawner.IN_PLACE;
        private StructureSpawner fresh = StructureSpawner.NOT_SET;
        private final Collection<Batch> batches;
        private boolean haltOnError;

        private Builder(Collection<Batch> batches, WorldServer level) {
            this.batches = batches;
            this.level = level;
        }

        public static Builder fromBatches(Collection<Batch> batches, WorldServer level) {
            return new Builder(batches, level);
        }

        public static Builder fromInfo(Collection<GameTestInfo> infos, WorldServer level) {
            return fromBatches(GameTestRunner.batcher(50).batch(infos), level);
        }

        public Builder haltOnError(boolean halt) {
            this.haltOnError = halt;
            return this;
        }

        public Builder newStructureSpawner(StructureSpawner spawner) {
            this.fresh = spawner;
            return this;
        }

        public Builder existingStructureSpawner(StructureSpawner spawner) {
            this.existing = spawner;
            return this;
        }

        public Builder batcher(Batcher batcher) {
            this.batcher = batcher;
            return this;
        }

        public GameTestRunner build() {
            return new GameTestRunner(this.batcher, this.batches, this.level, GameTestTicker.SINGLETON, this.existing, this.fresh,
                    this.haltOnError);
        }
    }
}
