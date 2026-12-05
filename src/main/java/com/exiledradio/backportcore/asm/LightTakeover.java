package com.exiledradio.backportcore.asm;

import net.minecraft.launchwrapper.Launch;
import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;

import java.io.File;
import java.lang.reflect.InvocationHandler;
import java.lang.reflect.Method;
import java.lang.reflect.Proxy;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/**
 * Patch P127 (docs/PATCHES.md): with {@code lighting.engine} on, Core's light engine takes over from Alfheim, Phosphor
 * and Hesperus. Their mixin configs ({@code mixins.alfheim.json}, {@code mixins.phosphor.json}) are switched off
 * before the mixin system reads them, so none of their changes to {@code World}, {@code Chunk} and the renderer
 * apply, and nothing is half-applied. Their jars still load (mods may check for them, and their API classes stay on
 * the class path).
 *
 * <p>Runs in the coremod's constructor: every coremod is built before any of them queues its mixin configs. Two ways,
 * by reflection (Core has no mixin dependency): MixinBooter's {@code Config.blacklist(name)} (Forge), and Cleanroom's
 * {@code Config.registerConfigModifier(modifier, name)} with a modifier that drops the config. If neither exists, or
 * a config was already read, their mixins apply as before and the engine steps aside at startup
 * ({@code light/LightEngine.init}); nothing crashes either way.
 *
 * <p>The setting is read from {@code config/backportcore.cfg} directly: Forge's config system does not run this
 * early.
 */
public final class LightTakeover {

    private static final Logger LOGGER = LogManager.getLogger("Backport Core");

    /** The mixin configs switched off (whether or not their mod is installed). */
    public static final List<String> OFF = new ArrayList<String>();

    private LightTakeover() {
    }

    static void early() {
        try {
            if (!engineOn()) {
                return;
            }
            // Whether or not those mods are installed: the jars of the mods folder join the class path one by one, in
            // no set order, so a jar after this one is not there yet. A config nobody adds is never read.
            for (String config : new String[] {"mixins.alfheim.json", "mixins.phosphor.json"}) {
                if (off(config)) {
                    OFF.add(config);
                }
            }
        } catch (Throwable t) {
            LOGGER.warn("Light engine: could not switch off other light engines' mixins; they light the world.", t);
        }
    }

    /** Alfheim installed and its mixins off: {@code World} gets the field mods set through reflection (class load time). */
    public static boolean alfheim() {
        return OFF.contains("mixins.alfheim.json") && Launch.classLoader != null
                && Launch.classLoader.getResource("dev/redstudio/alfheim/asm/AlfheimPlugin.class") != null;
    }

    /** {@code B:engine} inside the {@code lighting} category of Core's config file; on (its default) when not there. */
    private static boolean engineOn() throws java.io.IOException {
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
        Class<?> c;
        try {
            c = Class.forName("org.spongepowered.asm.mixin.transformer.Config", true, Launch.classLoader);
        } catch (ClassNotFoundException e) {
            // No mixin at all (plain Forge): no other light engine can be there either.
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
            modifier = Class.forName("org.spongepowered.asm.mixin.extensibility.IMixinConfigModifier", true, Launch.classLoader);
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
        Object m = Proxy.newProxyInstance(Launch.classLoader, new Class<?>[] {modifier}, drop);
        c.getMethod("registerConfigModifier", modifier, String[].class).invoke(null, m, new String[] {config});
        LOGGER.debug("Light engine: {} switched off (Cleanroom).", config);
        return true;
    }
}
