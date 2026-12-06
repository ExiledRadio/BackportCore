package com.exiledradio.backportcore.gametest;

import com.exiledradio.backportcore.gametest.GameTestInfo.GameTestListener;

import java.util.ArrayList;
import java.util.Collection;
import java.util.function.Consumer;

/** 1.21.5's {@code MultipleTestTracker}: counts what a set of tests did. Since Core 1.8.0. */
public final class MultipleTestTracker {

    private final Collection<GameTestInfo> tests = new ArrayList<GameTestInfo>();
    private final Collection<GameTestListener> listeners = new ArrayList<GameTestListener>();

    public MultipleTestTracker() {
    }

    public MultipleTestTracker(Collection<GameTestInfo> tests) {
        this.tests.addAll(tests);
    }

    public void addTestToTrack(GameTestInfo info) {
        this.tests.add(info);
        this.listeners.forEach(info::addListener);
    }

    public void addListener(GameTestListener listener) {
        this.listeners.add(listener);
        this.tests.forEach(t -> t.addListener(listener));
    }

    public void addFailureListener(Consumer<GameTestInfo> onFailure) {
        addListener(new GameTestListener() {
            @Override
            public void testStructureLoaded(GameTestInfo info) {
            }

            @Override
            public void testPassed(GameTestInfo info, GameTestRunner runner) {
            }

            @Override
            public void testFailed(GameTestInfo info, GameTestRunner runner) {
                onFailure.accept(info);
            }

            @Override
            public void testAddedForRerun(GameTestInfo original, GameTestInfo copy, GameTestRunner runner) {
            }
        });
    }

    public int getFailedRequiredCount() {
        return (int) this.tests.stream().filter(GameTestInfo::hasFailed).filter(GameTestInfo::isRequired).count();
    }

    public int getFailedOptionalCount() {
        return (int) this.tests.stream().filter(GameTestInfo::hasFailed).filter(GameTestInfo::isOptional).count();
    }

    public int getDoneCount() {
        return (int) this.tests.stream().filter(GameTestInfo::isDone).count();
    }

    public boolean hasFailedRequired() {
        return getFailedRequiredCount() > 0;
    }

    public boolean hasFailedOptional() {
        return getFailedOptionalCount() > 0;
    }

    public int getTotalCount() {
        return this.tests.size();
    }

    public boolean isDone() {
        return getDoneCount() == getTotalCount();
    }
}
