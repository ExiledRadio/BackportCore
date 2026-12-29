package com.exiledradio.backportcore.util;

import com.exiledradio.backportcore.asm.Asm;
import net.minecraft.crash.CrashReport;
import net.minecraft.launchwrapper.Launch;
import net.minecraftforge.fml.common.FMLCommonHandler;
import net.minecraftforge.fml.common.ICrashCallable;
import net.minecraftforge.fml.common.ModContainer;
import org.apache.logging.log4j.Level;

import javax.annotation.Nullable;
import java.io.File;
import java.lang.annotation.Annotation;
import java.lang.reflect.Method;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Collections;
import java.util.IdentityHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.WeakHashMap;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * The "Backport Core" section of every crash report (and the same lines in the log): which mod the crash comes from,
 * by the first frame of its deepest cause that is a mod's code, and whether that is a backport. A frame in code a
 * mixin merged into a vanilla class counts as the mixin's mod. It also says when the crash names a class one of
 * Core's patches changes (a mixin failing on Core's change, as Quark's did on P84), and when the 4096 block id limit
 * was hit. Patch P93 hands this the crash's cause as the report is built; FML calls {@link #call} from the same
 * constructor. Never throws.
 */
public final class CrashCheck implements ICrashCallable {

    private static final ThreadLocal<Throwable> CAUSE = new ThreadLocal<Throwable>();

    private static boolean registered;

    /** Each report's lines by its cause, until it is saved. */
    private static final Map<Throwable, List<String>> LINES =
            Collections.synchronizedMap(new WeakHashMap<Throwable, List<String>>());

    /** A mixin config named in a message: "quark.mixins.json", "mixins.foo.json". */
    private static final Pattern MIXIN_CONFIG = Pattern.compile("([\\w.\\-]*mixins?[\\w.\\-]*\\.json)");

    /** Patch P93's hook, first thing in {@code CrashReport(String, Throwable)}. */
    public static void cause(Throwable cause) {
        try {
            CAUSE.set(cause);
        } catch (Throwable ignored) {
            // never in the way of a crash report
        }
    }

    /**
     * Patch P93's hook, first thing in {@code CrashReport.saveToFile}: only a real crash is saved, and a dedicated
     * server logs the section's lines then (its log does not get the report; a client prints the whole report).
     */
    public static void saved(Object report) {
        try {
            List<String> lines = LINES.remove(((CrashReport) report).getCrashCause());
            if (lines != null && FMLCommonHandler.instance().getSide().isServer()) {
                for (String line : lines) {
                    BackportCheck.LOG.log(Level.ERROR, BackportCheck.PREFIX + line);
                }
            }
        } catch (Throwable t) {
            // never in the way of a crash report, but say why the section's lines are missing from the log
            BackportCheck.failedOnce("crash:saved", "could not log Backport Core's crash report section; the report"
                    + " itself is unaffected.", t);
        }
    }

    /** Adds the section to every crash report from here on. */
    public static synchronized void register() {
        if (registered) {
            return;
        }
        registered = true;
        try {
            FMLCommonHandler.instance().registerCrashCallable(new CrashCheck());
        } catch (Throwable t) {
            BackportCheck.LOG.warn("Could not add Backport Core's crash report section ({}).", t.toString());
        }
    }

    @Override
    public String getLabel() {
        return "Backport Core";
    }

    @Override
    public String call() {
        try {
            Throwable cause = CAUSE.get();
            CAUSE.remove();
            if (cause == null) {
                return "no cause seen (patch P93 not applied)";
            }
            List<String> lines = explain(cause);
            LINES.put(cause, lines);
            StringBuilder out = new StringBuilder();
            for (String line : lines) {
                out.append("\n\t\t").append(BackportCheck.PREFIX).append(line);
            }
            return out.toString();
        } catch (Throwable t) {
            return "could not check this crash (" + t + ")";
        }
    }

    /** The section's lines for a crash with this cause. */
    public static List<String> explain(Throwable top) {
        List<Throwable> chain = chain(top);
        List<String> lines = new ArrayList<String>();
        String messages = messages(chain);

        // The mod, from the deepest cause outwards.
        String culprit = null;
        boolean family = false;
        Set<String> mods = new LinkedHashSet<String>();
        for (int i = chain.size() - 1; i >= 0; i--) {
            for (StackTraceElement frame : chain.get(i).getStackTrace()) {
                Frame f = frame(frame);
                if (f == null) {
                    continue;
                }
                if (culprit == null) {
                    culprit = f.owner + " (" + f.where + ")";
                    family = f.family;
                }
                if (mods.size() < 6) {
                    mods.add(f.owner);
                }
            }
            if (culprit != null) {
                break;
            }
        }
        // A mixin that failed to apply names its config; its mod is where the crash comes from.
        String mixinOwner = null;
        Matcher m = MIXIN_CONFIG.matcher(messages);
        while (mixinOwner == null && m.find()) {
            if (!m.group(1).contains("refmap")) {
                mixinOwner = ModOwner.ofResource(m.group(1)) + " (mixin config " + m.group(1) + ")";
            }
        }
        if (mixinOwner != null && (culprit == null || messages.contains("Mixin"))) {
            lines.add("crash comes from a mixin of " + mixinOwner + ". Report it to that mod first, with this crash "
                    + "report; if a class named below is one Backport Core patches, report it to the backports too.");
        } else if (culprit != null) {
            lines.add("crash comes from " + culprit + ". " + (family
                    ? "That is a backport: report it to the backports with this crash report."
                    : "That is not a backport: report it to that mod first, or try the game without it."));
            if (mods.size() > 1) {
                lines.add("mods in the crash's stack trace: " + String.join("; ", mods) + ".");
            }
        } else {
            lines.add("crash comes from Minecraft or Forge code: no mod's code is in its stack trace. The lines just "
                    + "above it in the log usually say what went wrong.");
        }

        // Classes Core patches that the crash names (in a message, or where its deepest cause was thrown).
        Set<String> patched = new LinkedHashSet<String>();
        for (String c : Asm.patchedClasses()) {
            if (messages.contains(c) || messages.contains(c.replace('.', '/'))) {
                patched.add(c);
            }
        }
        StackTraceElement[] deepest = chain.get(chain.size() - 1).getStackTrace();
        if (deepest.length > 0 && !Asm.patchesOn(deepest[0].getClassName()).isEmpty()) {
            patched.add(deepest[0].getClassName());
        }
        for (String c : patched) {
            lines.add("this crash names " + c + ", which Backport Core patches (" + String.join(", ", sorted(Asm.patchesOn(c)))
                    + "). If another mod changes that class too, send this line to the backports as well.");
        }

        // The 4096 block id limit.
        if (messages.contains("maximum id range exceeded")) {
            lines.add("the block or item id limit was hit. Most blocks: " + IdUsage.topBlocks(5)
                    + ". Install JEID (or REID) to lift the limit, or remove a mod with many blocks.");
        }
        return lines;
    }

    private static List<Throwable> chain(Throwable top) {
        List<Throwable> out = new ArrayList<Throwable>();
        Set<Throwable> seen = Collections.newSetFromMap(new IdentityHashMap<Throwable, Boolean>());
        for (Throwable t = top; t != null && out.size() < 20 && seen.add(t); t = t.getCause()) {
            out.add(t);
        }
        return out;
    }

    private static String messages(List<Throwable> chain) {
        StringBuilder out = new StringBuilder();
        for (Throwable t : chain) {
            out.append(t.getClass().getName()).append(": ").append(t.getMessage()).append('\n');
        }
        return out.toString();
    }

    private static List<String> sorted(Set<String> ids) {
        List<String> out = new ArrayList<String>(ids);
        Collections.sort(out);
        return out;
    }

    /** A frame in a mod's code, with its mod. */
    private static final class Frame {
        final String owner;
        final String where;
        final boolean family;

        Frame(String owner, String where, boolean family) {
            this.owner = owner;
            this.where = where;
            this.family = family;
        }
    }

    /** The frame's mod, or null for Minecraft, Forge, Java or a library (unless a mixin merged the method in). */
    @Nullable
    private static Frame frame(StackTraceElement frame) {
        String c = frame.getClassName();
        String where = c + "." + frame.getMethodName();
        if (ModOwner.isPlatform(c)) {
            String mixin = c.startsWith("net.minecraft.") && frame.getMethodName().indexOf('$') >= 0
                    ? mixinOf(c, frame.getMethodName()) : null;
            if (mixin == null) {
                return null;
            }
            ModContainer mod = ModOwner.containerOfClassName(mixin);
            return new Frame(ModOwner.ofClassName(mixin), where + ", mixin " + mixin, ModOwner.isFamily(mod));
        }
        // A lambda or generated inner class is looked up by its outer class.
        String outer = c.indexOf('$') > 0 ? c.substring(0, c.indexOf('$')) : c;
        ModContainer mod = ModOwner.containerOfClassName(outer);
        if (ModOwner.isPlatformMod(mod)) {
            return null;
        }
        String owner = mod == null ? ModOwner.ofClassName(outer) : ModOwner.describe(mod);
        if ("unknown jar".equals(owner) || owner.startsWith("minecraft") || owner.startsWith("forge-")) {
            return null;
        }
        return new Frame(owner, where, ModOwner.isFamily(mod) || c.startsWith("com.exiledradio."));
    }

    /**
     * The mixin class a merged method came from, by Mixin's {@code @MixinMerged(mixin = ...)} on it, or null. Only a
     * class Mixin says it applied mixins to is reflected on: {@code getDeclaredMethods()} resolves every method's types,
     * which on a dedicated server can reach a client-only class (Forge refuses it), so most frames never get there.
     */
    @Nullable
    private static String mixinOf(String className, String method) {
        Boolean mixed = hasAppliedMixins(className);
        if (mixed != null && !mixed) {
            return null;
        }
        try {
            Class<?> c = Class.forName(className, false, Launch.classLoader);
            for (Method m : c.getDeclaredMethods()) {
                if (!m.getName().equals(method)) {
                    continue;
                }
                for (Annotation a : m.getDeclaredAnnotations()) {
                    if (a.annotationType().getName().endsWith(".MixinMerged")) {
                        return (String) a.annotationType().getMethod("mixin").invoke(a);
                    }
                }
            }
        } catch (ClassNotFoundException e) {
            // not a class this loader knows: no mixin to name
        } catch (Throwable t) {
            BackportCheck.failedOnce("crash:mixinOf", "could not read the mixins merged into " + className
                    + " for a crash report; frames in mixin code there are not credited to their mod.", t);
        }
        return null;
    }

    /**
     * Whether Mixin applied any mixin to this class, from its own class cache ({@code ClassInfo.getAppliedMixins()}):
     * false without Mixin or for a class it never changed, null when its cache could not be read.
     */
    @Nullable
    private static Boolean hasAppliedMixins(String className) {
        Class<?> classInfo;
        try {
            classInfo = Class.forName("org.spongepowered.asm.mixin.transformer.ClassInfo", false,
                    Launch.classLoader);
        } catch (Throwable e) {
            // No Mixin library, so none applied.
            return false;
        }
        try {
            Object info = classInfo.getMethod("fromCache", String.class).invoke(null, className.replace('.', '/'));
            if (info == null) {
                return false;
            }
            Collection<?> applied = (Collection<?>) classInfo.getMethod("getAppliedMixins").invoke(info);
            return applied != null && !applied.isEmpty();
        } catch (Throwable t) {
            BackportCheck.failedOnce("crash:mixinCache", "could not read Mixin's class cache for a crash report;"
                    + " falling back to reading the class's methods.", t);
            return null;
        }
    }

    /**
     * {@code -Dbackportcore.check.testcrash=mod,mixin,backport,vanilla,ids}: once a server has started, builds a crash
     * report (without crashing) for each made-up crash named and logs it, to test this section against the mods
     * installed. Each frame or message names a real class: Quark's, Core's, vanilla's.
     */
    public static void selfTest() {
        String which = System.getProperty("backportcore.check.testcrash");
        if (which == null) {
            return;
        }
        for (String kind : which.split(",")) {
            Throwable t;
            switch (kind.trim()) {
                case "mod":
                    t = fake(new RuntimeException("test crash in a mod"), "vazkii.quark.base.Quark", "net.minecraft.world.World");
                    break;
                case "mixin":
                    t = new RuntimeException("wrapped", fake(new IllegalStateException("Critical injection failure: Callback method "
                            + "quark_canPushTileEntity in mixins.quark.json:pistonsmovetes.BlockPistonBaseMixin failed injection check. "
                            + "Using refmap mixins.quark.refmap.json, target net.minecraft.block.BlockPistonBase"),
                            "org.spongepowered.asm.mixin.transformer.MixinProcessor"));
                    break;
                case "backport":
                    t = fake(new NullPointerException(), "com.exiledradio.backportcore.util.IdUsage", "vazkii.quark.base.Quark");
                    break;
                case "vanilla":
                    t = fake(new IllegalArgumentException("test crash in vanilla"), "net.minecraft.world.World", "java.lang.Thread");
                    break;
                case "ids":
                    t = fake(new IllegalArgumentException("Invalid id 4096 - maximum id range exceeded."),
                            "net.minecraftforge.registries.ForgeRegistry", "net.minecraftforge.registries.GameData");
                    break;
                default:
                    continue;
            }
            try {
                CrashReport report = new CrashReport("Backport check test: " + kind, t);
                BackportCheck.LOG.info("Test crash report ({}):\n{}", kind, report.getCompleteReport());
                File file = File.createTempFile("backportcheck", ".txt");
                report.saveToFile(file);
                file.delete();
            } catch (Throwable e) {
                BackportCheck.LOG.warn("Test crash report {} failed: {}", kind, e.toString());
            }
        }
    }

    private static Throwable fake(Throwable t, String... classes) {
        StackTraceElement[] frames = new StackTraceElement[classes.length];
        for (int i = 0; i < classes.length; i++) {
            frames[i] = new StackTraceElement(classes[i], "test", null, -1);
        }
        t.setStackTrace(frames);
        return t;
    }
}
