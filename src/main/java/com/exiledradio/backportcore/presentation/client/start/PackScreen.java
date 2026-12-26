package com.exiledradio.backportcore.presentation.client.start;

import com.exiledradio.backportcore.asm.StartScreenTransformer;

import com.google.gson.JsonParser;
import net.minecraft.client.Minecraft;
import net.minecraft.launchwrapper.IClassTransformer;
import net.minecraft.launchwrapper.Launch;
import net.minecraftforge.fml.client.FMLClientHandler;
import net.minecraftforge.fml.relauncher.Side;
import net.minecraftforge.fml.relauncher.SideOnly;
import org.apache.logging.log4j.LogManager;

import javax.annotation.Nullable;
import java.io.File;
import java.io.FileInputStream;
import java.io.IOException;
import java.io.InputStreamReader;
import java.io.Reader;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.ArrayList;
import java.util.Collection;
import java.util.List;
import java.util.Locale;
import java.util.Properties;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.zip.ZipFile;

/**
 * Whether the pack or a mod brings its own start screen, as RLCraft does (colors in {@code config/splash.properties} and a
 * dragon in {@code resources}). Core then draws nothing at the start nor when a load ends: theirs shows as it does without
 * Core. In doubt it is the pack's.
 */
public final class PackScreen {

    /** Forge 1.12.2's and Cleanroom's own values. */
    private static final String[][] DEFAULTS = {{"enabled", "true"}, {"rotate", "false"}, {"showMemory", "true"}, {"logoOffset", "0"},
            {"background", "0xFFFFFF"}, {"font", "0x0"}, {"barBorder", "0xC0C0C0"}, {"bar", "0xCB3D35"}, {"barBackground", "0xFFFFFF"},
            {"memoryGood", "0x78CB34"}, {"memoryWarn", "0xE6E84A"}, {"memoryLow", "0xE42F2F"}, {"fontTexture", "textures/font/ascii.png"},
            {"forgeTexture", "fml:textures/gui/forge.png"}};
    private static final String[] LOGOS = {"assets/minecraft/textures/gui/title/mojang.png", "assets/minecraft/textures/gui/title/mojangstudios.png",
            "assets/fml/textures/gui/forge.png"};
    private static final String FONT = "assets/minecraft/textures/font/ascii.png";
    /** Mods that change Forge's screen with a transformer whose name does not say so. */
    private static final String[] MODS = {"alexiil.", "pl.asie.splashanimation.", "gkappa.modernsplash.", "com.blamejared.waitingtime.",
            "me.modmuss50.loadingtips."};

    private static boolean looked;
    private static boolean own;

    private PackScreen() {
    }

    /** @return true when the start screen is the pack's; looked up once, on the splash thread or at the end of the start */
    @SideOnly(Side.CLIENT)
    public static synchronized boolean own() {
        if (!looked) {
            looked = true;
            String why;
            try {
                List<String> transformers = new ArrayList<String>();
                for (IClassTransformer t : new ArrayList<IClassTransformer>(Launch.classLoader.getTransformers())) {
                    transformers.add(t.getClass().getName());
                }
                why = StartScreenTransformer.foreign != null ? "drawn by " + StartScreenTransformer.foreign : reason(Minecraft.getMinecraft().gameDir, transformers);
                if (why == null && !ForgeStartScreen.called && !FMLClientHandler.instance().hasOptifine()) {
                    // Forge's is on (OptiFine turns it off) and yet drew nothing: a mod put its own in its place.
                    why = "Forge's never drew";
                }
            } catch (Exception e) {
                why = "it could not be told: " + e;
            }
            own = why != null;
            if (own) {
                LogManager.getLogger("Backport Core").info("The pack's own start screen stays, Core's is off ({}).", why);
            }
        }
        return own;
    }

    /** @return what makes the start screen the pack's own, or null when it is Forge's */
    @Nullable
    static String reason(File gameDir, Collection<String> transformers) throws IOException {
        for (String t : transformers) {
            // FML wraps a coremod's transformer in a class named "$wrapper.<its name>".
            String name = t.startsWith("$wrapper.") ? t.substring("$wrapper.".length()) : t;
            String simple = name.substring(name.lastIndexOf('.') + 1).toLowerCase(Locale.ROOT);
            boolean ours = name.startsWith("com.exiledradio.") || name.startsWith("com.cleanroommc.") || name.startsWith("net.minecraftforge.");
            boolean named = !ours && (simple.contains("splash") || simple.contains("loadingscreen"));
            for (String mod : MODS) {
                named |= name.startsWith(mod);
            }
            if (named) {
                return "the mod with " + name;
            }
        }
        Properties p = new Properties();
        File file = new File(gameDir, "config/splash.properties");
        if (file.isFile()) {
            try (Reader r = new InputStreamReader(new FileInputStream(file), StandardCharsets.UTF_8)) {
                p.load(r);
            }
        }
        for (String[] d : DEFAULTS) {
            String set = p.getProperty(d[0]);
            if (set != null && !same(set.trim(), d[1])) {
                return "config/splash.properties: " + d[0] + "=" + set.trim();
            }
        }
        File resources = new File(gameDir, p.getProperty("resourcePackPath", "resources"));
        String found = first(resources, LOGOS);
        if (found == null) {
            found = first(resources, FONT);
        }
        if (found != null) {
            return resources.getName() + "/" + found;
        }
        for (String pack : enabledPacks(new File(gameDir, "options.txt"))) {
            // Most texture packs have a font, which Forge's screen does not take from them.
            found = first(new File(gameDir, "resourcepacks/" + pack), LOGOS);
            if (found != null) {
                return "resource pack " + pack + ": " + found;
            }
        }
        return null;
    }

    private static boolean same(String set, String standard) {
        if (standard.startsWith("0x") || standard.equals("0")) {
            try {
                return Integer.decode(set).equals(Integer.decode(standard));
            } catch (NumberFormatException e) {
                return false;
            }
        }
        return set.equalsIgnoreCase(standard);
    }

    @Nullable
    private static String first(File pack, String... paths) {
        if (pack.isDirectory()) {
            for (String path : paths) {
                if (new File(pack, path).isFile()) {
                    return path;
                }
            }
        } else if (pack.isFile()) {
            try (ZipFile zip = new ZipFile(pack)) {
                for (String path : paths) {
                    if (zip.getEntry(path) != null) {
                        return path;
                    }
                }
            } catch (IOException e) {
                // The game cannot read it either.
            }
        }
        return null;
    }

    /** The names in the game options' {@code resourcePacks:["a.zip","b"]}. */
    private static List<String> enabledPacks(File options) throws IOException {
        List<String> out = new ArrayList<String>();
        if (options.isFile()) {
            for (String line : new String(Files.readAllBytes(options.toPath()), StandardCharsets.UTF_8).split("\r?\n")) {
                if (line.startsWith("resourcePacks:")) {
                    Matcher m = Pattern.compile("\"((?:[^\"\\\\]|\\\\.)*)\"").matcher(line);
                    while (m.find()) {
                        out.add(new JsonParser().parse(m.group()).getAsString());
                    }
                }
            }
        }
        return out;
    }
}
