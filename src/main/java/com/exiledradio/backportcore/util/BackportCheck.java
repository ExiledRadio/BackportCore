package com.exiledradio.backportcore.util;

import org.apache.logging.log4j.Level;
import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;

import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/**
 * The family's diagnostic log lines (docs/TROUBLESHOOTING.md). Each starts with {@link #PREFIX} and a fixed phrase, so
 * a player can search their log for "Backport check" (every line) or the phrase (one kind) and send us that line
 * instead of the whole log. Each names the mod, its version and jar, and says what to do. A line is logged once per
 * change: the same text under the same key is not repeated. A check that fails itself logs one warning and carries on.
 * Backports use these too.
 */
public final class BackportCheck {

    public static final String PREFIX = "Backport check: ";

    static final Logger LOG = LogManager.getLogger("Backport Core");

    private static final Map<String, String> LAST = new ConcurrentHashMap<String, String>();

    private BackportCheck() {
    }

    /** Logs {@code PREFIX + line} unless this key last logged the same text. */
    public static void log(Level level, String key, String line) {
        String text = PREFIX + line;
        if (text.equals(LAST.put(key, text))) {
            return;
        }
        LOG.log(level, text);
    }

    /**
     * Logs a failure that a feature falls back from, once per key for the whole run, at WARN with the exception, so a
     * feature that stops working says why without repeating itself.
     */
    public static void failedOnce(String key, String line, Throwable t) {
        if (LAST.putIfAbsent("failed-once:" + key, line) == null) {
            LOG.log(Level.WARN, PREFIX + line, t);
        }
    }

    /** Runs a check; a failure is logged once (by what) and never reaches the caller. */
    public static void run(String what, Runnable check) {
        try {
            check.run();
        } catch (Throwable t) {
            log(Level.WARN, "failed:" + what, "could not check " + what + " (" + t + "). This is harmless.");
        }
    }
}
