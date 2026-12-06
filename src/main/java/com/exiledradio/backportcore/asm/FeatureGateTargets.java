package com.exiledradio.backportcore.asm;

import java.util.Collections;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;

/**
 * The class names {@link FeatureGateTransformer} patches, and which it did. Kept apart from the runtime gate
 * ({@code spacing.FeatureGates}) so the transformer loads no game class.
 */
public final class FeatureGateTargets {

    private static final Set<String> TARGETS = Collections.newSetFromMap(new ConcurrentHashMap<String, Boolean>());
    private static final Set<String> PATCHED = Collections.newSetFromMap(new ConcurrentHashMap<String, Boolean>());

    private FeatureGateTargets() {
    }

    public static void add(String className) {
        TARGETS.add(className);
    }

    public static boolean isTarget(String className) {
        return !TARGETS.isEmpty() && TARGETS.contains(className);
    }

    static void patched(String className) {
        PATCHED.add(className);
    }

    public static boolean wasPatched(String className) {
        return PATCHED.contains(className);
    }
}
