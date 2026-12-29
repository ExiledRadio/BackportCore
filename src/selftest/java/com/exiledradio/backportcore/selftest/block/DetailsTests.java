package com.exiledradio.backportcore.selftest.block;

import com.exiledradio.backportcore.selftest.SelfTestRunner;
import com.exiledradio.backportcore.selftest.details.DetailsCheck;

import java.util.List;

/** {@link DetailsCheck} for this run's mods: Core alone, or with the {@code -PwithMods} ones. */
public final class DetailsTests {

    private DetailsTests() {
    }

    public static void schedule() {
        SelfTestRunner.then(1, "details: what today's blocks and mobs keep here", world -> {
            List<String> problems = DetailsCheck.run(world);
            for (String p : problems) {
                SelfTestRunner.fail("details", p);
            }
            SelfTestRunner.check("details: every loss is accounted for", problems.isEmpty(), problems.size());
        });
    }
}
