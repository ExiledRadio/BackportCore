package com.exiledradio.backportcore.gametest;

import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;

/** 1.21.5's {@code FailedTestTracker}: the tests that failed in the last run, for {@code /test runfailed}. Since Core 1.8.0. */
public final class FailedTestTracker {

    private static final Set<GameTestInstance> LAST_FAILED_TESTS = new LinkedHashSet<GameTestInstance>();

    private FailedTestTracker() {
    }

    public static synchronized List<GameTestInstance> getLastFailedTests() {
        return new ArrayList<GameTestInstance>(LAST_FAILED_TESTS);
    }

    public static synchronized void rememberFailedTest(GameTestInstance test) {
        LAST_FAILED_TESTS.add(test);
    }

    public static synchronized void forgetFailedTests() {
        LAST_FAILED_TESTS.clear();
    }
}
