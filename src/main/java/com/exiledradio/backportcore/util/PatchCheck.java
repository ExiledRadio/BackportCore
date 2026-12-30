package com.exiledradio.backportcore.util;

import com.exiledradio.backportcore.asm.Asm;
import net.minecraft.launchwrapper.IClassTransformer;
import net.minecraft.launchwrapper.Launch;
import net.minecraftforge.fml.common.FMLCommonHandler;
import net.minecraftforge.fml.common.asm.transformers.deobf.FMLDeobfuscatingRemapper;
import org.apache.logging.log4j.Level;
import org.apache.logging.log4j.Logger;

import java.lang.reflect.Method;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collection;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.Function;

/**
 * A Core patch that found its target looking different (another coremod or a mixin changed it first) is skipped, and
 * the feature falls back to 1.12.2's behavior. This names who else changes that class: the other mods' transformers
 * that change it before Core's (or, if that cannot be worked out, all that run before Core's), and the mixin configs
 * aimed at it. Logged at load complete and when a server starts, so the
 * mods are known by then; one line per skipped patch.
 *
 * <p>Also the backports' release-jar check ({@link #verifyPatchedClasses}), which loads every class a coremod patches.
 */
public final class PatchCheck {

    /** Patches already reported: each class is put through the other transformers once. */
    private static final Set<String> DONE = Collections.newSetFromMap(
            new ConcurrentHashMap<String, Boolean>());

    private PatchCheck() {
    }

    public static void check() {
        BackportCheck.run("skipped patches", () -> {
            for (Map.Entry<String, String[]> e : Asm.skippedPatches().entrySet()) {
                if (DONE.contains(e.getKey())) {
                    continue;
                }
                DONE.add(e.getKey());
                String[] skip = e.getValue();
                String c = skip[0];
                List<String> changed = changedBefore(c);
                String who = changed != null && !changed.isEmpty()
                        ? "Changed first by: " + String.join("; ", changed)
                        : "Other mods changing classes before Backport Core: " + orNone(transformersBeforeCore());
                BackportCheck.log(Level.WARN, "patch:" + e.getKey(), "patch " + e.getKey() + " skipped on " + c + " ("
                        + skip[1] + ": " + skip[2] + "). That feature keeps 1.12.2's behavior. " + who
                        + ". Mixin configs aimed at it: " + orNone(mixinConfigsFor(c)) + ". Send this line to the backports.");
            }
        });
    }

    /**
     * The release-jar check behind each backport's {@code tools/release/boot-server.sh}: with
     * {@code -D<modId>.loadPatched=true} it loads and initializes every class that mod's coremod patches, so the JVM
     * verifies each one, and logs {@code PATCHCHECK ok <n>} or one {@code PATCHCHECK FAIL} line per class through the
     * mod's own logger. Call it once the server has started. Without the property it does nothing.
     *
     * <p>Why: Mojang's classes that Forge does not patch keep ProGuard's stack-map frames, which mark a local TOP once
     * vanilla stops reading it. A patch that loads such a local is a VerifyError only in the real game, and only once
     * the class loads: the dev runs recompile Minecraft with javac and never show it, and some targets may never load
     * during a short boot.
     *
     * @param targets  the mod's patched classes on a side (true for the client)
     * @param optional other mods' patched classes, checked only when their bytes are on the class path
     * @param note     added after the side in the ok line (", extended height on"), or ""
     * @since 1.6.0
     */
    public static void verifyPatchedClasses(String modId, Logger log,
                                            Function<Boolean, List<String>> targets,
                                            List<String> optional, String note) {
        if (!Boolean.getBoolean(modId + ".loadPatched")) {
            return;
        }
        boolean client = FMLCommonHandler.instance().getSide().isClient();
        ClassLoader loader = PatchCheck.class.getClassLoader();
        int failed = 0;
        int loaded = 0;
        List<String> all = new ArrayList<String>(targets.apply(client));
        for (String target : optional) {
            // Ask for the bytes without loading: an absent mod is not a failure.
            if (loader.getResource(target.replace('.', '/') + ".class") != null) {
                all.add(target);
            }
        }
        for (String target : all) {
            try {
                Class.forName(target, true, loader);
                loaded++;
            } catch (Throwable t) {
                failed++;
                log.error("PATCHCHECK FAIL {}: {}", target, t.toString().split("\n")[0], t);
            }
        }
        if (failed == 0) {
            log.info("PATCHCHECK ok {} patched classes loaded and verified ({}{}).", loaded, client ? "client" : "server", note);
        }
    }

    /**
     * {@link #verifyPatchedClasses(String, org.apache.logging.log4j.Logger, java.util.function.Function, List, String)}
     * with no other mods' classes and no note.
     */
    public static void verifyPatchedClasses(String modId, Logger log,
                                            Function<Boolean, List<String>> targets) {
        verifyPatchedClasses(modId, log, targets, Collections.<String>emptyList(), "");
    }

    private static String orNone(List<String> list) {
        return list.isEmpty() ? "none" : String.join("; ", list);
    }

    /**
     * Which of the other mods' transformers that run before Core's change this class: the class's own bytes are put
     * through each transformer before Core's again, in order, and those whose output differs from their input are
     * named. Mixin's transformer is left out (it applies mixins once). Only run for a skipped patch's class, once.
     *
     * @return the transformers that changed it, with their mods; null when its bytes cannot be read
     */
    static List<String> changedBefore(String className) {
        if (Launch.classLoader == null) {
            return null;
        }
        String internal = className.replace('.', '/');
        String untransformed;
        try {
            untransformed = FMLDeobfuscatingRemapper.INSTANCE
                    .unmap(internal).replace('/', '.');
        } catch (Throwable t) {
            // The name as it is, then.
            untransformed = className;
        }
        byte[] bytes;
        try {
            bytes = Launch.classLoader.getClassBytes(untransformed);
        } catch (Throwable t) {
            // No bytes to check: the caller takes it as not there.
            return null;
        }
        if (bytes == null) {
            return null;
        }
        List<String> out = new ArrayList<String>();
        for (IClassTransformer t : Launch.classLoader.getTransformers()) {
            String name = transformerName(t);
            if (name.startsWith("com.exiledradio.backportcore.asm.")) {
                break;
            }
            if (name.contains("spongepowered") || name.contains("mixin")) {
                continue;
            }
            try {
                byte[] next = t.transform(untransformed, className, bytes);
                if (next != null && next != bytes && !Arrays.equals(next, bytes) && !ModOwner.isPlatform(name)) {
                    out.add(ModOwner.ofClassName(name) + " (" + name + ")");
                }
                if (next != null) {
                    bytes = next;
                }
            } catch (Throwable ex) {
                // that transformer keeps its secrets: it is left out of the list, the rest still run
                BackportCheck.failedOnce("patch:transform:" + name, "could not run " + name + " again on " + className
                        + " to see whether it changes it; it is left out of the skipped-patch report.", ex);
            }
        }
        return out;
    }

    /**
     * The mods whose transformers run before Core's first one (other than Minecraft's, Forge's and Mixin's), each with
     * its transformer, or how many it has.
     */
    static List<String> transformersBeforeCore() {
        Map<String, List<String>> byMod = new LinkedHashMap<String, List<String>>();
        if (Launch.classLoader == null) {
            return new ArrayList<String>();
        }
        for (IClassTransformer t : Launch.classLoader.getTransformers()) {
            String name = transformerName(t);
            if (name.startsWith("com.exiledradio.backportcore.asm.")) {
                break;
            }
            if (ModOwner.isPlatform(name)) {
                continue;
            }
            byMod.computeIfAbsent(ModOwner.ofClassName(name), k -> new ArrayList<String>()).add(name);
        }
        List<String> out = new ArrayList<String>();
        for (Map.Entry<String, List<String>> e : byMod.entrySet()) {
            List<String> names = e.getValue();
            out.add(e.getKey() + " (" + (names.size() == 1 ? names.get(0) : names.size() + " transformers") + ")");
        }
        return out;
    }

    /** FML wraps each coremod's transformer in a generated class; the wrapped class's name. */
    private static String transformerName(IClassTransformer t) {
        String name = t.getClass().getName();
        try {
            Method parent = findMethod(t.getClass(), "getParentClass");
            if (parent != null) {
                parent.setAccessible(true);
                return String.valueOf(parent.invoke(t));
            }
        } catch (Throwable ex) {
            // a wrapper that would not name its class: report the wrapper's own name
            BackportCheck.failedOnce("patch:wrapper:" + name, "could not read which transformer " + name
                    + " wraps; the skipped-patch report names the wrapper instead.", ex);
        }
        return name.startsWith("$wrapper.") ? name.substring("$wrapper.".length()) : name;
    }

    private static Method findMethod(Class<?> c, String name) {
        for (Class<?> k = c; k != null; k = k.getSuperclass()) {
            for (Method m : k.getDeclaredMethods()) {
                if (m.getName().equals(name) && m.getParameterTypes().length == 0) {
                    return m;
                }
            }
        }
        return null;
    }

    /** Mixin configs whose targets include this class, with their mods (empty without Mixin). */
    static List<String> mixinConfigsFor(String className) {
        List<String> out = new ArrayList<String>();
        try {
            Class<?> mixins;
            try {
                mixins = Class.forName("org.spongepowered.asm.mixin.Mixins", false, Launch.classLoader);
            } catch (ClassNotFoundException e) {
                return out; // no Mixin
            }
            Collection<?> configs = (Collection<?>) mixins.getMethod("getConfigs").invoke(null);
            for (Object config : configs) {
                Object info = config.getClass().getMethod("getConfig").invoke(config);
                Collection<?> targets = (Collection<?>) findMethod(info.getClass(), "getTargets").invoke(info);
                if (targets != null && (targets.contains(className) || targets.contains(className.replace('.', '/')))) {
                    String name = String.valueOf(config.getClass().getMethod("getName").invoke(config));
                    out.add(name + " (" + ModOwner.ofResource(name) + ")");
                }
            }
        } catch (Throwable ex) {
            // another version of Mixin's API: the configs found so far are reported
            BackportCheck.failedOnce("patch:mixinConfigs", "could not list Mixin's configs for the skipped-patch"
                    + " report; mixin configs aimed at a skipped patch's class may be missing from it.", ex);
        }
        return out;
    }
}
