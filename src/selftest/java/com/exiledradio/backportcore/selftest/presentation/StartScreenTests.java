package com.exiledradio.backportcore.selftest.presentation;

import com.exiledradio.backportcore.presentation.client.start.StartScreenChecks;

import java.io.File;

import static com.exiledradio.backportcore.selftest.SelfTestRunner.check;
import static com.exiledradio.backportcore.selftest.SelfTestRunner.then;

/** The start of the game as each version's Forge shows it: which screen, from which files, what it says. The drawing needs a client. */
public final class StartScreenTests {

    private StartScreenTests() {
    }

    public static void schedule() {
        then(1, "start screen: eras, settings, progress and pictures", world -> {
            StartScreenChecks.Check c = (what, ok, got) -> check(what, ok, got);
            try {
                StartScreenChecks.eras(c);
                StartScreenChecks.look(c, new File("selftest-start"));
                StartScreenChecks.packs(c, new File("selftest-start/packs"));
                StartScreenChecks.progress(c);
                StartScreenChecks.guard(c);
                StartScreenChecks.folder(c, new File("selftest-start/jars"));
                StartScreenChecks.pictures(c);
            } catch (Exception e) {
                check("start: the checks ran", false, e);
            }
        });
    }
}
