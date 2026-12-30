package com.exiledradio.backportcore.presentation.client.start;

import com.exiledradio.backportcore.presentation.GameVersion;

import javax.annotation.Nullable;
import java.io.File;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Scanner;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.zip.ZipEntry;
import java.util.zip.ZipFile;

/**
 * Which look the start of the game has, known before any mod is made: the settings are read from Core's files, and the
 * newest installed version is the one the last start saved ({@link #TOP_ID}). On the first start there is none yet; the
 * family's mods in Forge's mod list then say it.
 */
final class StartLook {

    /** In {@code config/backportcore/options.txt}: the newest version of the installed backports and requested looks. */
    static final String TOP_ID = "backportcore:start_top";
    private static final String DARK_ID = "backportcore:monochrome_logo";

    private final Map<String, String> config;
    private final Map<String, String> options;

    StartLook(Map<String, String> config, Map<String, String> options) {
        this.config = config;
        this.options = options;
    }

    static StartLook read(File configDir) {
        Map<String, String> config = new HashMap<String, String>();
        Map<String, String> options = new HashMap<String, String>();
        // A config line is "B:name=value" inside its category; the names asked for are in one category each.
        String category = "";
        for (String line : lines(new File(configDir, "backportcore.cfg"))) {
            String t = line.trim();
            if (t.endsWith("{")) {
                category = t.substring(0, t.length() - 1).trim().replace("\"", "");
            } else if (t.startsWith("B:") || t.startsWith("S:")) {
                int eq = t.indexOf('=');
                if (eq > 0) {
                    config.put(category + "/" + t.substring(2, eq).replace("\"", ""), t.substring(eq + 1).trim());
                }
            }
        }
        for (String line : lines(new File(configDir, "backportcore/options.txt"))) {
            int first = line.indexOf(':');
            int second = first < 0 ? -1 : line.indexOf(':', first + 1);
            if (second > 0) {
                options.put(line.substring(0, second), line.substring(second + 1).trim());
            }
        }
        return new StartLook(config, options);
    }

    private static Collection<String> lines(File f) {
        if (f.isFile()) {
            try {
                return Files.readAllLines(f.toPath(), StandardCharsets.UTF_8);
            } catch (IOException e) {
                // The defaults, as without the file.
            }
        }
        return Collections.<String>emptyList();
    }

    private boolean on(String name) {
        return !"false".equalsIgnoreCase(this.config.get("lookandfeel/" + name));
    }

    /** @return true while the settings let Core draw the start at all */
    boolean enabled() {
        return on("newerLook") && on("startupScreen") && on("forgeStartScreen");
    }

    /** @return true for 1.17's Monochrome Logo */
    boolean dark() {
        return "true".equalsIgnoreCase(this.options.get(DARK_ID));
    }

    /** @return true when the last start saved what is installed */
    boolean known() {
        return parse(this.options.get(TOP_ID)) != null;
    }

    /**
     * @param mods the ids of the installed mods, or null while Forge has not listed them; asked only on a first start
     * @return the version the start looks like, or null while that is not known
     */
    @Nullable
    GameVersion version(@Nullable Collection<String> mods) {
        if (!enabled()) {
            return GameVersion.BASE;
        }
        GameVersion top = parse(this.options.get(TOP_ID));
        if (top == null) {
            if (mods == null) {
                return null;
            }
            top = ofFamily(mods);
        }
        GameVersion asked = parse(this.config.get("presentation/lookVersion"));
        if (asked != null && asked.isAtLeast("1.13") && asked.compareTo(top) > 0) {
            top = asked;
        }
        GameVersion cap = parse(this.config.get("lookandfeel/newestLook"));
        return cap != null && top.compareTo(cap) > 0 ? cap : top;
    }

    /** @return the newest version one of the family's mods brings, or 1.12.2 */
    static GameVersion ofFamily(Collection<String> mods) {
        String[][] family = {{"gamedropsbackport", "26.4"}, {"trickytrialsbackport", "1.21.11"}, {"trailsandtalesbackport", "1.20.5"},
                {"wildupdatebackport", "1.19.4"}, {"cavesandcliffsbackport", "1.18.2"}, {"netherupdatebackport", "1.16.4"},
                {"buzzybeesbackport", "1.15.2"}, {"villagerbackport", "1.14"}, {"updateaquaticbackport", "1.13"}};
        for (String[] mod : family) {
            if (mods.contains(mod[0])) {
                return GameVersion.parse(mod[1]);
            }
        }
        return GameVersion.BASE;
    }

    private static final Pattern MOD_ID = Pattern.compile("\"modid\"\\s*:\\s*\"([a-z0-9_]+)\"");

    /** @return the ids of the mods in the folder's jars with "backport" in their name, as their mcmod.info has them */
    static Collection<String> inFolder(File mods) {
        List<String> ids = new ArrayList<String>();
        for (File folder : new File[] {mods, new File(mods, "1.12.2")}) {
            File[] files = folder.listFiles();
            for (File f : files == null ? new File[0] : files) {
                String name = f.getName().toLowerCase(Locale.ROOT);
                if (!name.contains("backport") || !name.endsWith(".jar")) {
                    continue;
                }
                try (ZipFile zip = new ZipFile(f)) {
                    ZipEntry info = zip.getEntry("mcmod.info");
                    if (info != null) {
                        try (Scanner in = new Scanner(zip.getInputStream(info), "UTF-8").useDelimiter("\\A")) {
                            Matcher m = MOD_ID.matcher(in.hasNext() ? in.next() : "");
                            while (m.find()) {
                                ids.add(m.group(1));
                            }
                        }
                    }
                } catch (IOException e) {
                    // Forge says so itself when it gets there.
                }
            }
        }
        return ids;
    }

    @Nullable
    private static GameVersion parse(@Nullable String text) {
        try {
            return text == null || text.isEmpty() ? null : GameVersion.parse(text);
        } catch (RuntimeException e) {
            return null; // LATEST, or not a version
        }
    }
}
