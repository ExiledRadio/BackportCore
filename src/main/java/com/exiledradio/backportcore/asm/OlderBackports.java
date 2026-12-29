package com.exiledradio.backportcore.asm;

import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Backport jars from before Core 1.4.7 that still patch a method Core's patches P73 to P76 took over
 * ({@link DamageTiltTransformer}, {@link GlintTransformer}, {@link PickBlockTransformer}). Core leaves the method to such
 * a jar, so that it is never patched twice.
 */
final class OlderBackports {

    /** Wild Update Backport's own transformer of P73 to P75. */
    static final String WILD_UPDATE = "com.exiledradio.wildupdatebackport.asm.LookTransformer";
    /** Trails &amp; Tales Backport's own transformer of P76. */
    static final String TRAILS_AND_TALES = "com.exiledradio.trailsandtalesbackport.asm.PickBlockTransformer";

    private static final Map<String, Boolean> PRESENT = new ConcurrentHashMap<String, Boolean>();

    private OlderBackports() {
    }

    /**
     * @return true (and the patch reported skipped) while an older backport jar that still has its own copy of the patch
     *         is on the class path. Looked up as a resource, never loaded; the coremods' jars are on the launch class
     *         loader's path before any Minecraft class is transformed.
     */
    static boolean has(String className, String patch) {
        Boolean known = PRESENT.get(className);
        if (known == null) {
            ClassLoader loader = OlderBackports.class.getClassLoader();
            known = loader != null && loader.getResource(className.replace('.', '/') + ".class") != null;
            PRESENT.put(className, known);
        }
        if (known) {
            Asm.STATE.put(patch, "left to " + className);
            Asm.LOG.info("{}: an older backport jar patches this method itself ({}); Core leaves it to that jar.", patch, className);
        }
        return known;
    }
}
