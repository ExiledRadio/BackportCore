package com.exiledradio.backportcore.settings;

import com.exiledradio.backportcore.BackportCore;
import com.exiledradio.backportcore.CoreConfig;
import com.exiledradio.backportcore.presentation.Contribution;
import com.exiledradio.backportcore.presentation.GameVersion;
import com.exiledradio.backportcore.presentation.LookArea;
import com.exiledradio.backportcore.presentation.LookVersions;
import com.exiledradio.backportcore.presentation.Presentation;
import com.exiledradio.backportcore.presentation.PanoramaChoice;

import net.minecraftforge.common.config.ConfigCategory;
import net.minecraftforge.common.config.Configuration;
import net.minecraftforge.common.config.Property;

import javax.annotation.Nullable;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.TreeSet;

/**
 * The Look &amp; Feel page of the settings screen: every switch that only changes how the game looks or feels, from Core
 * and every installed backport, in one place. It holds no settings of its own: each row is the same setting as on its
 * mod's page (the same Forge property), so the two always agree.
 *
 * <p>At the top, Core's "Use the newer look and feel" (off: 1.12.2's look everywhere, each switch keeping its choice) and
 * "Newest look" (the version the look stops at). Then one section per part of the game, each with Core's switch for that
 * part ({@link LookArea}) and the backports' switches that belong to it. A backport's field joins with
 * {@link Setting.Look}; the family's existing ones are listed here by name ({@link #KNOWN}).
 */
public final class LookFeelPage {

    /** Its id on the settings screen's side list. Not a mod id. */
    public static final String ID = "backportcore:lookandfeel";

    /** The page's sections, in order. */
    public static final String[] SECTIONS = {"loading", "title", "menus", "video", "chat", "debug", "toasts", "inventory", "music", "world",
            "features", "backports"};

    /**
     * The settings listed here without {@link Setting.Look}: {@code modid/category/field} (the category's last part, in
     * lower case, as in the {@code .cfg}) to section.
     */
    static final Map<String, String> KNOWN = new HashMap<String, String>();

    /** Core's own switch fields, each a part of the look. */
    private static final Map<String, LookArea> CORE_AREAS = new HashMap<String, LookArea>();

    static {
        core("loadingScreens", "loading", LookArea.LOADING);
        core("startupScreen", "loading", LookArea.STARTUP);
        KNOWN.put("backportcore/lookandfeel/forgeStartScreen", "loading");
        core("titleScreen", "title", LookArea.TITLE);
        core("splashes", "title", LookArea.SPLASHES);
        core("menus", "menus", LookArea.MENUS);
        core("optionsScreens", "menus", LookArea.OPTIONS);
        core("videoSettings", "video", LookArea.VIDEO);
        core("chat", "chat", LookArea.CHAT);
        core("debug", "debug", LookArea.DEBUG);
        core("toasts", "toasts", LookArea.TOASTS);
        core("inventory", "inventory", LookArea.INVENTORY);
        KNOWN.put("backportcore/lookandfeel/inventoryEffects", "inventory");
        core("music", "music", LookArea.MUSIC);
        core("sky", "world", LookArea.SKY);
        core("wording", "world", LookArea.WORDING);
        // No look version of its own: each installed backport changes the sounds of its versions (sound/ModernSounds).
        KNOWN.put("backportcore/lookandfeel/sounds", "music");
        KNOWN.put("backportcore/textures/modernTextures", "world");
        CORE_AREAS.put("textures/modernTextures", LookArea.TEXTURES);
        KNOWN.put("backportcore/presentation/panorama", "title");
        CORE_AREAS.put("presentation/panorama", LookArea.TITLE);
        // The top of the page, outside the sections.
        KNOWN.put("backportcore/lookandfeel/newerLook", "");
        KNOWN.put("backportcore/lookandfeel/newestLook", "");
        // HUD switches that follow no look version (hud/HudCompat), beside the single features.
        KNOWN.put("backportcore/lookandfeel/airAfterSurfacing", "features");
        KNOWN.put("backportcore/lookandfeel/hudModsStepAside", "features");
        // Follows no look version: the player's choice.
        KNOWN.put("backportcore/lookandfeel/darkTitleBar", "menus");
        // Not a look version: a way out for mods that crash while the inventory draws the player.
        KNOWN.put("backportcore/lookandfeel/inventoryPlayer", "inventory");

        // The backports' switches as they are today.
        KNOWN.put("trailsandtalesbackport/lookandfeel/enabled", "backports");
        KNOWN.put("trailsandtalesbackport/lookandfeel/gameMusic", "music");
        KNOWN.put("trailsandtalesbackport/lookandfeel/biomeMusic", "music");
        KNOWN.put("trailsandtalesbackport/presentation1205/chunkToasts", "toasts");
        KNOWN.put("trailsandtalesbackport/presentation1205/lowDiskSpace", "toasts");
        KNOWN.put("trailsandtalesbackport/presentation1205/recoverWorld", "menus");
        KNOWN.put("trailsandtalesbackport/presentation1205/viossa", "world");
        KNOWN.put("trailsandtalesbackport/misc/effectParticles", "world");
        KNOWN.put("cavesandcliffsbackport/music/menuMusic", "music");
        KNOWN.put("cavesandcliffsbackport/music/gameMusic", "music");
        KNOWN.put("cavesandcliffsbackport/music/biomeMusic", "music");
        KNOWN.put("netherupdatebackport/music/biomeMusic", "music");
        KNOWN.put("netherupdatebackport/changes/lavaFog", "world");
        KNOWN.put("updateaquaticbackport/water/underwaterFog", "world");
        KNOWN.put("buzzybeesbackport/tweaks/splashTexts", "title");
    }

    private static void core(String field, String section, LookArea area) {
        KNOWN.put("backportcore/lookandfeel/" + field, section);
        CORE_AREAS.put("lookandfeel/" + field, area);
    }

    @Nullable
    private static SettingsModel.Page page;

    private LookFeelPage() {
    }

    /** @return the last part of a category path ({@code general.lookandfeel} to {@code lookandfeel}) */
    private static String last(String path) {
        int dot = path.lastIndexOf('.');
        return (dot < 0 ? path : path.substring(dot + 1)).toLowerCase(Locale.ENGLISH);
    }

    /** @return the section of a setting listed by name, or null */
    @Nullable
    static String knownSection(String modid, String path, String name) {
        return KNOWN.get(modid + "/" + last(path) + "/" + name);
    }

    /** @return the part of the look a Core switch turns on and off, or null for any other setting */
    @Nullable
    public static LookArea area(SettingsModel.Entry e) {
        if (!BackportCore.MOD_ID.equals(e.group.page.modid)) {
            return null;
        }
        return CORE_AREAS.get(last(e.group.path) + "/" + e.name);
    }

    /** @return the single feature a Core {@code features} row sets, or null for any other setting */
    @Nullable
    public static com.exiledradio.backportcore.presentation.Feature feature(SettingsModel.Entry e) {
        if (!BackportCore.MOD_ID.equals(e.group.page.modid) || !"features".equals(last(e.group.path))) {
            return null;
        }
        for (com.exiledradio.backportcore.presentation.Feature f : com.exiledradio.backportcore.presentation.Feature.values()) {
            if (f.field().equals(e.name)) {
                return f;
            }
        }
        return null;
    }

    /** @return true for the master switch, "Use the newer look and feel" */
    public static boolean isMaster(SettingsModel.Entry e) {
        return BackportCore.MOD_ID.equals(e.group.page.modid) && "lookandfeel".equals(last(e.group.path)) && "newerLook".equals(e.name);
    }

    /**
     * @return the version text of a row on the page: the versions that change that part with what is installed
     *         ("1.13–1.21.9"), a backport's own version, or null for none
     */
    @Nullable
    public static String versions(SettingsModel.Entry e) {
        if (e.lookSection == null || e.lookSection.isEmpty()) {
            return null;
        }
        LookArea area = area(e);
        if (area != null) {
            String r = LookVersions.range(LookVersions.of(area));
            return r.isEmpty() ? null : r;
        }
        com.exiledradio.backportcore.presentation.Feature feature = feature(e);
        if (feature != null) {
            return feature.since().toString();
        }
        Family.Member m = Family.get(e.group.page.modid);
        return m != null && !m.version.isEmpty() ? m.version : null;
    }

    /** @return the versions that change a Core switch's part, for its info line ("1.13, 1.14, 1.16"), or empty */
    public static String versionList(SettingsModel.Entry e) {
        LookArea area = area(e);
        if (area == null) {
            return "";
        }
        StringBuilder b = new StringBuilder();
        for (GameVersion v : LookVersions.of(area)) {
            if (b.length() > 0) {
                b.append(", ");
            }
            b.append(v);
        }
        return b.toString();
    }

    /**
     * Before the pages are built (both sides): the choices of Core's "Newest look" (LATEST and each installed version)
     * and of the panorama (LATEST, CUSTOM when a mod or the config folder has one, ROTATE, 1.12.2 and each installed
     * version with one), so the screen cycles them.
     */
    static void prepare() {
        Configuration cfg = SettingsModel.configurationOf(BackportCore.MOD_ID, CoreConfig.class);
        if (cfg == null) {
            return;
        }
        TreeSet<GameVersion> installed = new TreeSet<GameVersion>();
        TreeSet<GameVersion> panoramas = new TreeSet<GameVersion>();
        for (Contribution c : Presentation.installed()) {
            installed.add(c.version());
            if (LookVersions.hasPanorama(c)) {
                panoramas.add(c.version());
            }
        }
        choices(cfg, "lookandfeel", "newestLook", new String[] {"LATEST"}, installed);
        boolean custom = Presentation.customPanorama() != null || PanoramaChoice.folderHasFaces();
        choices(cfg, "presentation", "panorama", custom ? new String[] {"LATEST", "CUSTOM", "ROTATE", "1.12.2"}
                : new String[] {"LATEST", "ROTATE", "1.12.2"}, panoramas);
    }

    private static void choices(Configuration cfg, String category, String name, String[] first, TreeSet<GameVersion> versions) {
        Property p = null;
        for (String cat : cfg.getCategoryNames()) {
            if (last(cat).equals(category)) {
                ConfigCategory c = cfg.getCategory(cat);
                if (c.containsKey(name)) {
                    p = c.get(name);
                }
            }
        }
        if (p == null) {
            return;
        }
        List<String> values = new ArrayList<String>();
        for (String f : first) {
            values.add(f);
        }
        for (GameVersion v : versions) {
            values.add(v.toString());
        }
        String current = p.getString();
        boolean found = false;
        for (String v : values) {
            found |= v.equals(current);
        }
        if (!found) {
            // A saved value that names no installed version (or in other case) stays choosable, as it was saved.
            values.add(current);
        }
        p.setValidValues(values.toArray(new String[0]));
    }

    @Nullable
    private static SettingsModel.Page family;

    /**
     * @return the Family page: Core's own settings that are not part of the look, then this page's sections (Core's
     *         look switches appear once, in their section). Built once.
     */
    public static synchronized SettingsModel.Page familyPage() {
        if (family == null) {
            SettingsModel.Page core = BackportSettings.page(BackportCore.MOD_ID);
            SettingsModel.Page p = new SettingsModel.Page(BackportCore.MOD_ID);
            if (core != null) {
                for (SettingsModel.Group g : core.groups) {
                    SettingsModel.Group c = new SettingsModel.Group(g.page, g.path, g.langKey, g.comment, g.parentLangKey, g.icon);
                    if (g.toggle != null && g.toggle.lookSection == null) {
                        c.toggle = g.toggle;
                    }
                    for (SettingsModel.Entry e : g.entries) {
                        if (e.lookSection == null) {
                            c.entries.add(e);
                        }
                    }
                    if (c.toggle != null || !c.entries.isEmpty()) {
                        p.groups.add(c);
                    }
                }
            }
            p.groups.addAll(page().groups);
            // Biome Weights last, inside the Family page (1.6.0): its groups keep their own page, so they stay open.
            SettingsModel.Page biomes = BackportSettings.page(BiomeWeightsPage.ID);
            if (biomes != null) {
                p.groups.addAll(biomes.groups);
            }
            for (SettingsModel.Group g : p.groups) {
                p.entries.addAll(g.all());
            }
            family = p;
        }
        return family;
    }

    /** @return the page, built once from the other pages' settings */
    public static synchronized SettingsModel.Page page() {
        if (page == null) {
            page = build();
        }
        return page;
    }

    private static SettingsModel.Page build() {
        SettingsModel.Page p = new SettingsModel.Page(ID);
        Map<String, List<SettingsModel.Entry>> sections = new LinkedHashMap<String, List<SettingsModel.Entry>>();
        for (String s : SECTIONS) {
            sections.put(s, new ArrayList<SettingsModel.Entry>());
        }
        SettingsModel.Entry master = null;
        List<SettingsModel.Entry> top = new ArrayList<SettingsModel.Entry>();
        for (SettingsModel.Page other : BackportSettings.pages()) {
            for (SettingsModel.Entry e : other.entries) {
                if (e.lookSection == null) {
                    continue;
                }
                if (isMaster(e)) {
                    master = e;
                } else if (e.lookSection.isEmpty()) {
                    top.add(e);
                } else {
                    List<SettingsModel.Entry> list = sections.get(e.lookSection);
                    if (list == null) {
                        list = sections.get("backports");
                    }
                    list.add(e);
                }
            }
        }
        SettingsModel.Group head = new SettingsModel.Group(p, "lookandfeel", "backportcore.settings.look.master", "", null, "minecraft:item_frame");
        head.toggle = master;
        head.entries.addAll(top);
        p.groups.add(head);
        for (Map.Entry<String, List<SettingsModel.Entry>> s : sections.entrySet()) {
            if (s.getValue().isEmpty()) {
                continue;
            }
            SettingsModel.Group g = new SettingsModel.Group(p, "lookandfeel." + s.getKey(), "backportcore.settings.look." + s.getKey(), "", null,
                    icon(s.getKey()));
            g.entries.addAll(s.getValue());
            p.groups.add(g);
        }
        for (SettingsModel.Group g : p.groups) {
            p.entries.addAll(g.all());
        }
        return p;
    }

    private static String icon(String section) {
        switch (section) {
            case "loading":
                return "minecraft:clock";
            case "title":
                return "minecraft:painting";
            case "menus":
                return "minecraft:stone_button";
            case "video":
                return "minecraft:ender_eye";
            case "chat":
                return "minecraft:writable_book";
            case "debug":
                return "minecraft:command_block";
            case "toasts":
                return "minecraft:bread";
            case "inventory":
                return "minecraft:chest";
            case "music":
                return "minecraft:jukebox";
            case "world":
                return "minecraft:grass";
            case "features":
                return "minecraft:compass";
            default:
                return "minecraft:book";
        }
    }
}
