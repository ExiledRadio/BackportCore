package com.exiledradio.backportcore.util;

import com.exiledradio.backportcore.settings.Family;

import net.minecraft.launchwrapper.Launch;
import net.minecraftforge.fml.common.Loader;
import net.minecraftforge.fml.common.ModContainer;

import javax.annotation.Nullable;
import java.io.File;
import java.io.IOException;
import java.net.URL;
import java.net.URLDecoder;
import java.security.CodeSource;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * Which mod a class, a class name or a file in a jar comes from, written for the log: "mod quark, Quark r1.6-180,
 * Quark-r1.6-180.jar". A class name is looked up as a resource, so nothing is loaded (a mixin class cannot be). A jar
 * with no mod of its own (a coremod alone) is named by its file. Never throws.
 */
public final class ModOwner {

    /** Class name prefixes of Minecraft, Forge, Java and the libraries they ship: never a mod's own code. */
    private static final String[] PLATFORM = {
            "java.", "javax.", "sun.", "jdk.", "com.sun.", "net.minecraft.", "net.minecraftforge.", "cpw.mods.",
            "com.google.", "org.apache.", "io.netty.", "it.unimi.", "org.lwjgl.", "paulscode.", "com.mojang.",
            "org.objectweb.", "org.spongepowered.", "zone.rong.mixinbooter.", "LZMA.", "scala.", "kotlin.",
            "com.typesafe.", "oshi.", "com.ibm.", "org.slf4j.", "gnu.trove.", "joptsimple.", "org.jline.",
            "top.outlands.", "com.cleanroommc.boot.", "$wrapper.", "jdk.internal.", "org.openjdk.",
    };

    private static final String[] PLATFORM_MODS = {"minecraft", "mcp", "FML", "forge", "mixinbooter", "cleanroom"};

    private static Map<File, ModContainer> bySource;
    private static int modCount = -1;

    private ModOwner() {
    }

    /** @return true for Minecraft, Forge, Java and library classes */
    public static boolean isPlatform(String className) {
        for (String p : PLATFORM) {
            if (className.startsWith(p)) {
                return true;
            }
        }
        return false;
    }

    /** @return true for a mod id that is Minecraft or Forge itself */
    public static boolean isPlatformMod(@Nullable ModContainer mod) {
        if (mod == null) {
            return false;
        }
        for (String id : PLATFORM_MODS) {
            if (id.equalsIgnoreCase(mod.getModId())) {
                return true;
            }
        }
        return false;
    }

    /** @return true for Backport Core and the backports (any mod in com.exiledradio) */
    public static boolean isFamily(@Nullable ModContainer mod) {
        if (mod == null) {
            return false;
        }
        Object instance;
        try {
            instance = mod.getMod();
        } catch (RuntimeException e) {
            instance = null;
        }
        return instance != null && instance.getClass().getName().startsWith("com.exiledradio.")
                || "backportcore".equals(mod.getModId()) || Family.get(mod.getModId()) != null
                || "dtbackport".equals(mod.getModId());
    }

    /** "mod id, Name version, jar". */
    public static String describe(ModContainer mod) {
        File f = mod.getSource();
        return "mod " + mod.getModId() + ", " + mod.getName() + " " + mod.getVersion() + (f == null ? "" : ", " + f.getName());
    }

    /** The mod (id, name, version, jar) by its id, or the bare id when it is not installed. */
    public static String ofMod(String modid) {
        ModContainer mod = Loader.instance().getIndexedModList().get(modid);
        return mod == null ? "mod " + modid : describe(mod);
    }

    /** The mod (id, name, version) whose jar or folder a class was loaded from, or that jar's name. */
    public static String ofClass(Class<?> c) {
        File source = sourceOf(c);
        return source == null ? ofClassName(c.getName()) : ofFile(source, c.getName());
    }

    /** The same for a class by its name, without loading it. */
    public static String ofClassName(String className) {
        File source = sourceOfResource(className.replace('.', '/') + ".class");
        return source == null ? "unknown jar" : ofFile(source, className);
    }

    /** The same for any file in a jar (a mixin config, say), by its path in the jar. */
    public static String ofResource(String path) {
        File source = sourceOfResource(path);
        return source == null ? "unknown jar" : ofFile(source, null);
    }

    /** The mod a class comes from, or null for a jar with no mod (or an unknown one). */
    @Nullable
    public static ModContainer containerOfClassName(String className) {
        File source = sourceOfResource(className.replace('.', '/') + ".class");
        return source == null ? null : container(source, className);
    }

    private static String ofFile(File source, @Nullable String className) {
        ModContainer mod = container(source, className);
        return mod == null ? source.getName() : describe(mod);
    }

    /** A jar can hold several mods; the one owning the class's package wins, else the first. */
    @Nullable
    private static synchronized ModContainer container(File source, @Nullable String className) {
        List<ModContainer> mods = Loader.instance().getModList();
        if (mods == null) {
            return null;
        }
        if (bySource == null || modCount != mods.size()) {
            bySource = new HashMap<File, ModContainer>();
            modCount = mods.size();
        }
        File key = canonical(source);
        String pkg = className == null || className.lastIndexOf('.') < 0 ? null : className.substring(0, className.lastIndexOf('.'));
        ModContainer first = null;
        for (ModContainer mod : mods) {
            File f = mod.getSource();
            if (f == null || !canonical(f).equals(key)) {
                continue;
            }
            if (pkg != null) {
                try {
                    if (mod.getOwnedPackages().contains(pkg)) {
                        return mod;
                    }
                } catch (RuntimeException ignored) {
                    // not every container lists its packages
                }
            }
            if (first == null) {
                first = mod;
            }
        }
        return first;
    }

    private static File canonical(File f) {
        try {
            return f.getCanonicalFile();
        } catch (IOException e) {
            return f.getAbsoluteFile();
        }
    }

    @Nullable
    private static File sourceOf(Class<?> c) {
        try {
            CodeSource cs = c.getProtectionDomain().getCodeSource();
            URL url = cs == null ? null : cs.getLocation();
            return url == null ? null : fileOf(url, null);
        } catch (Exception e) {
            // Only names a mod in a message: unknown is an answer.
            return null;
        }
    }

    @Nullable
    private static File sourceOfResource(String path) {
        try {
            ClassLoader loader = Launch.classLoader;
            if (loader == null) {
                loader = ModOwner.class.getClassLoader();
            }
            URL url = loader.getResource(path);
            return url == null ? null : fileOf(url, path);
        } catch (Throwable e) {
            // Only names a mod in a message: unknown is an answer.
            return null;
        }
    }

    /** The jar of a jar URL, or for a plain file the folder it is under (resource path removed). */
    @Nullable
    private static File fileOf(URL url, @Nullable String resource) throws Exception {
        String path = url.toString();
        if (path.startsWith("jar:")) {
            path = path.substring(4);
            int bang = path.indexOf("!/");
            if (bang >= 0) {
                path = path.substring(0, bang);
            }
        } else if (resource != null && path.endsWith(resource)) {
            path = path.substring(0, path.length() - resource.length());
        }
        if (!path.startsWith("file:")) {
            return null;
        }
        return new File(URLDecoder.decode(new URL(path).getPath(), "UTF-8"));
    }
}
