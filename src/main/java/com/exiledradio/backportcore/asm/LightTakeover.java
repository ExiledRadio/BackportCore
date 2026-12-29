package com.exiledradio.backportcore.asm;

import net.minecraft.launchwrapper.Launch;
import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;

import java.io.File;
import java.io.IOException;
import java.lang.reflect.InvocationHandler;
import java.lang.reflect.Method;
import java.lang.reflect.Proxy;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Iterator;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.zip.ZipFile;

/**
 * Patch P127 (docs/PATCHES.md): with {@code lighting.engine} on, Core's light engine takes over from Alfheim, Phosphor
 * and Hesperus. Their mixin configs ({@code mixins.alfheim.json}, {@code mixins.phosphor.json}) are switched off
 * before the mixin system reads them, so none of their changes to {@code World}, {@code Chunk} and the renderer
 * apply, and nothing is half-applied. Their jars still load (mods may check for them, and their API classes stay on
 * the class path).
 *
 * <p>Runs in the coremod's constructor: every coremod is built before any of them queues its mixin configs. Nothing of
 * the mixin system is touched unless a mod jar holds one of those configs ({@link #installedConfigs}). Two ways,
 * by reflection (Core has no mixin dependency): MixinBooter's {@code Config.blacklist(name)} (Forge), and Cleanroom's
 * {@code Config.registerConfigModifier(modifier, name)} with a modifier that drops the config. If neither exists,
 * {@link PhosphorOffTransformer} switches Phosphor off in its own config plugin. If that does not work either, or
 * a config was already read, their mixins apply as before and the engine steps aside at startup
 * ({@code light/LightEngine.init}); nothing crashes either way.
 *
 * <p>The setting is read from {@code config/backportcore.cfg} directly: Forge's config system does not run this
 * early.
 */
public final class LightTakeover {

    private static final Logger LOGGER = LogManager.getLogger("Backport Core");

    /** The mixin configs switched off: only those of a mod that is installed. */
    public static final List<String> OFF = new ArrayList<String>();

    static final String PHOSPHOR = "mixins.phosphor.json";

    /** Configs of installed mods that this mixin version has no way to drop: {@link PhosphorOffTransformer}'s. */
    static final List<String> LEFT_ON = new ArrayList<String>();

    private LightTakeover() {
    }

    static void early() {
        try {
            if (!engineOn()) {
                return;
            }
            // Only for a config one of the mod jars holds: loading mixin's classes here, before MixinTweaker has set
            // mixin up, is the likely cause of a silent exit on a launcher that loads mixin on two class loaders
            // (1.9.0, GravitLauncher). With neither mod installed nothing of mixin is loaded at all. The mods folders are
            // looked through by file, since the jars join the class path one by one, in no set order, and a jar after
            // this one is not there yet.
            List<String> found = installedConfigs(new String[] {"mixins.alfheim.json", PHOSPHOR});
            LEFT_ON.addAll(found);
            for (String config : found) {
                if (off(config)) {
                    LEFT_ON.remove(config);
                    OFF.add(config);
                }
            }
        } catch (Throwable t) {
            LOGGER.warn("Light engine: could not switch off other light engines' mixins; they light the world.", t);
        }
    }

    /**
     * The given mixin configs that a mod jar holds, found without loading a class: on the class path already, or in a
     * jar Forge will load (the mods folder, {@code mods/1.12.2}, {@code --mods} and the mod lists, as
     * {@code LibraryManager.gatherLegacyCanidates} gathers them).
     */
    static List<String> installedConfigs(String[] configs) {
        List<String> found = new ArrayList<String>();
        List<String> left = new ArrayList<String>();
        for (String config : configs) {
            if (Launch.classLoader != null && Launch.classLoader.getResource(config) != null) {
                found.add(config);
            } else {
                left.add(config);
            }
        }
        if (left.isEmpty()) {
            return found;
        }
        for (File jar : modJars()) {
            if (left.isEmpty()) {
                break;
            }
            try (ZipFile zip = new ZipFile(jar)) {
                for (Iterator<String> it = left.iterator(); it.hasNext(); ) {
                    String config = it.next();
                    if (zip.getEntry(config) != null) {
                        LOGGER.debug("Light engine: {} is in {}.", config, jar.getName());
                        found.add(config);
                        it.remove();
                    }
                }
            } catch (IOException | RuntimeException e) {
                LOGGER.debug("Light engine: could not look in {}: {}", jar, e.toString());
            }
        }
        return found;
    }

    /** The jars Forge looks through for mods; never a class of the mixin system. */
    private static Set<File> modJars() {
        File home = Launch.minecraftHome != null ? Launch.minecraftHome : new File(".");
        Set<File> jars = new LinkedHashSet<File>();
        Map<?, ?> args = Launch.blackboard != null && Launch.blackboard.get("forgeLaunchArgs") instanceof Map
                ? (Map<?, ?>) Launch.blackboard.get("forgeLaunchArgs") : Collections.emptyMap();
        Object extra = args.get("--mods");
        if (extra instanceof String) {
            for (String mod : ((String) extra).split(",")) {
                if (!mod.trim().isEmpty()) {
                    jars.add(new File(home, mod.trim()));
                }
            }
        }
        File mods = new File(home, "mods");
        for (File dir : new File[] {mods, new File(mods, "1.12.2")}) {
            File[] files = dir.listFiles();
            if (files == null) {
                continue;
            }
            for (File f : files) {
                String name = f.getName().toLowerCase(Locale.ROOT);
                if (f.isFile() && (name.endsWith(".jar") || name.endsWith(".zip"))) {
                    jars.add(f);
                }
            }
        }
        try {
            // mod_list.json and --modListFile: maven artifacts in a repository folder (Forge only; FML's relauncher
            // classes, not mixin's).
            Class<?> lm = Class.forName("net.minecraftforge.fml.relauncher.libraries.LibraryManager", false,
                    LightTakeover.class.getClassLoader());
            Class<?> repo = Class.forName("net.minecraftforge.fml.relauncher.libraries.Repository", false,
                    LightTakeover.class.getClassLoader());
            Class<?> artifact = Class.forName("net.minecraftforge.fml.relauncher.libraries.Artifact", false,
                    LightTakeover.class.getClassLoader());
            Method resolve = repo.getMethod("resolveAll", artifact);
            Method file = artifact.getMethod("getFile");
            for (Object a : (List<?>) lm.getMethod("flattenLists", File.class).invoke(null, home)) {
                Object r = resolve.invoke(null, a);
                Object f = r == null ? null : file.invoke(r);
                if (f instanceof File) {
                    jars.add((File) f);
                }
            }
        } catch (Throwable t) {
            LOGGER.debug("Light engine: no mod lists read: {}", t.toString());
        }
        jars.removeIf(f -> !f.isFile());
        return jars;
    }

    /** Alfheim installed and its mixins off: {@code World} gets the field mods set through reflection (class load time). */
    public static boolean alfheim() {
        return OFF.contains("mixins.alfheim.json") && Launch.classLoader != null
                && Launch.classLoader.getResource("dev/redstudio/alfheim/asm/AlfheimPlugin.class") != null;
    }

    /** {@code B:engine} inside the {@code lighting} category of Core's config file; on (its default) when not there. */
    private static boolean engineOn() throws IOException {
        File home = Launch.minecraftHome != null ? Launch.minecraftHome : new File(".");
        File cfg = new File(new File(home, "config"), "backportcore.cfg");
        if (!cfg.isFile()) {
            return true;
        }
        boolean inLighting = false;
        for (String line : Files.readAllLines(cfg.toPath(), StandardCharsets.UTF_8)) {
            String t = line.trim();
            if (t.startsWith("lighting {")) {
                inLighting = true;
            } else if (inLighting && t.equals("}")) {
                inLighting = false;
            } else if (inLighting && t.startsWith("B:engine=")) {
                return t.substring("B:engine=".length()).trim().equalsIgnoreCase("true");
            }
        }
        return true;
    }

    private static boolean off(String config) throws ReflectiveOperationException {
        // Through the loader mixin runs from, never LaunchClassLoader: MixinTweaker has not yet told it to leave mixin
        // to its parent, so it would define a second copy of mixin's classes (a LinkageError later, and a blacklist
        // nobody reads). On Forge that parent has mixin because FML adds tweaker jars to it; behind a launcher that
        // relaunches (Essential, GravitLauncher) it is their loader, which has mixin; on Cleanroom it is the app loader.
        ClassLoader mixinLoader = Launch.class.getClassLoader();
        Class<?> c;
        try {
            c = Class.forName("org.spongepowered.asm.mixin.transformer.Config", false, mixinLoader);
        } catch (ClassNotFoundException e) {
            // No mixin where it can be reached safely: their mixins apply and LightEngine.init steps aside.
            LOGGER.debug("Light engine: mixin not reachable outside LaunchClassLoader; {} stays on.", config);
            return false;
        }
        try {
            // MixinBooter (Forge): a blacklisted config is never created.
            Method blacklist = c.getMethod("blacklist", String.class);
            blacklist.invoke(null, config);
            LOGGER.debug("Light engine: {} switched off (MixinBooter).", config);
            return true;
        } catch (NoSuchMethodException ignored) {
            // Not MixinBooter's mixin.
        }
        Class<?> modifier;
        try {
            modifier = Class.forName("org.spongepowered.asm.mixin.extensibility.IMixinConfigModifier", false, c.getClassLoader());
        } catch (ClassNotFoundException e) {
            LOGGER.debug("Light engine: this mixin version cannot switch off {}.", config);
            return false;
        }
        // Cleanroom: a modifier that keeps the config from being added, with no mixins in it if it is.
        InvocationHandler drop = (proxy, method, args) -> {
            switch (method.getName()) {
                case "shouldAddMixinConfig":
                    return false;
                case "modifyMixinClasses":
                case "modifyMixinClassesClient":
                case "modifyMixinClassesServer":
                    return Collections.emptyList();
                case "modifyEnvironment":
                    return args[0];
                case "hashCode":
                    return System.identityHashCode(proxy);
                case "equals":
                    return proxy == args[0];
                case "toString":
                    return "Backport Core light engine: drop " + config;
                default:
                    return null;
            }
        };
        Object m = Proxy.newProxyInstance(modifier.getClassLoader(), new Class<?>[] {modifier}, drop);
        c.getMethod("registerConfigModifier", modifier, String[].class).invoke(null, m, new String[] {config});
        LOGGER.debug("Light engine: {} switched off (Cleanroom).", config);
        return true;
    }
}
