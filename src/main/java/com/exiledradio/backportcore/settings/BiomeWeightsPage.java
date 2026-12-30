package com.exiledradio.backportcore.settings;

import com.exiledradio.backportcore.BackportCore;
import com.exiledradio.backportcore.CoreConfig;
import com.exiledradio.backportcore.worldgen.BiomeWeights;

import net.minecraftforge.common.config.Configuration;
import net.minecraftforge.common.config.Property;
import net.minecraftforge.fml.common.Loader;

import javax.annotation.Nullable;
import java.util.ArrayList;
import java.util.Iterator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * The Biome Weights page of the settings screen (Core 1.6.0): one slider for each biome an installed backport
 * registered with {@link BiomeWeights}, each with its reset, in a tab per dimension the biome generates in
 * ({@link BiomeWeights.Registered#dimension()}) and grouped by mod within it. The config keeps one list; the tabs are
 * the screen's only. Each row is that biome's line in Core's
 * {@code biomes.weights}, so the page and the {@code .cfg} file always agree; the list itself is left off Core's own
 * page. A Server setting: on a server, operators change it there, as the other server settings.
 */
public final class BiomeWeightsPage {

    /** Its id on the settings screen's side list. Not a mod id. */
    public static final String ID = "backportcore:biomeweights";

    /** Core's category that holds the list, as {@code @Config} writes it. */
    static final String CATEGORY = "general.biomes";
    static final String KEY = "weights";

    /** The slider runs from 0 to this; a larger number typed in the file still shows and works. */
    public static final double SLIDER_MAX = 5.0D;
    /**
     * The slider's stops, evenly spread along it: 0 to 0.25 in steps of 0.01, then to 1 in steps of 0.05, then to
     * {@link #SLIDER_MAX} in steps of 0.25. Rare biomes need the fine end (0.05 is one twentieth); 1 and every quarter
     * above it stay on the slider.
     */
    public static final double[] STOPS = SliderStops.of(new double[] {0.0D, 0.25D, 1.0D, SLIDER_MAX}, new int[] {100, 20, 4});
    /** The highest number the page takes from a server's operator. */
    static final double MAX = 1000.0D;

    private BiomeWeightsPage() {
    }

    /**
     * @param core Core's own page, from which the raw list is removed when this page is built
     * @return the page, or null when no installed mod registered a biome (Core's list then stays on its own page)
     */
    @Nullable
    static SettingsModel.Page build(@Nullable SettingsModel.Page core) {
        Configuration cfg = SettingsModel.configurationOf(BackportCore.MOD_ID, CoreConfig.class);
        if (cfg == null || !cfg.hasCategory(CATEGORY) || !cfg.getCategory(CATEGORY).containsKey(KEY)) {
            return null;
        }
        Property list = cfg.getCategory(CATEGORY).get(KEY);
        SettingsModel.Page page = new SettingsModel.Page(ID);
        Map<String, SettingsModel.Group> groups = new LinkedHashMap<String, SettingsModel.Group>();
        // By dimension (the tabs), then family order, then any other mod's in registration order.
        for (BiomeWeights.Dimension d : BiomeWeights.Dimension.values()) {
            for (Family.Member m : Family.MEMBERS) {
                for (BiomeWeights.Registered r : BiomeWeights.registered()) {
                    if (r.modid.equals(m.modid) && r.dimension() == d) {
                        add(page, groups, list, r);
                    }
                }
            }
            for (BiomeWeights.Registered r : BiomeWeights.registered()) {
                if (Family.get(r.modid) == null && r.dimension() == d) {
                    add(page, groups, list, r);
                }
            }
        }
        if (page.groups.isEmpty()) {
            return null;
        }
        for (SettingsModel.Group g : page.groups) {
            page.entries.addAll(g.all());
        }
        if (core != null) {
            for (Iterator<SettingsModel.Group> it = core.groups.iterator(); it.hasNext(); ) {
                SettingsModel.Group g = it.next();
                if (CATEGORY.equals(g.path)) {
                    core.entries.removeAll(g.all());
                    it.remove();
                }
            }
        }
        return page;
    }

    private static void add(SettingsModel.Page page, Map<String, SettingsModel.Group> groups, Property list, BiomeWeights.Registered r) {
        if (!Loader.isModLoaded(r.modid)) {
            return;
        }
        String path = "biomes." + r.dimension().name().toLowerCase(Locale.ENGLISH) + "." + r.modid;
        SettingsModel.Group g = groups.get(path);
        if (g == null) {
            Family.Member m = Family.get(r.modid);
            String key = m != null ? m.nameKey() : "backportcore.settings.biomes.mod." + r.modid;
            g = new SettingsModel.Group(page, path, key, "", null, r.icon);
            groups.put(path, g);
            page.groups.add(g);
        }
        g.entries.add(entry(g, list, r));
    }

    private static SettingsModel.Entry entry(SettingsModel.Group g, Property list, BiomeWeights.Registered r) {
        // A property of its own for the row's name, range and default; never saved anywhere.
        Property p = new Property(r.modid + ":" + r.biome, BiomeWeights.format(r.defaultWeight), Property.Type.DOUBLE);
        p.setDefaultValue(BiomeWeights.format(r.defaultWeight));
        p.setMinValue(0.0D);
        p.setMaxValue(MAX);
        p.setRequiresWorldRestart(list.requiresWorldRestart());
        p.setComment(list.getComment());
        SettingsModel.Hints hints = new SettingsModel.Hints();
        hints.newChunks = true;
        return new SettingsModel.Entry(g, p, hints, langKey(r), new Line(list, r));
    }

    /** @return the row's lang key: {@code backportcore.settings.biomes.<modid>.<biome>} */
    public static String langKey(BiomeWeights.Registered r) {
        return "backportcore.settings.biomes." + r.modid + "." + r.biome;
    }

    /** @return the tab a group of this page is in */
    public static BiomeWeights.Dimension dimension(SettingsModel.Group g) {
        String[] parts = g.path.split("\\.");
        try {
            return BiomeWeights.Dimension.valueOf(parts[1].toUpperCase(Locale.ENGLISH));
        } catch (RuntimeException e) {
            return BiomeWeights.Dimension.OVERWORLD;
        }
    }

    /** @return the page's tabs: each dimension with a biome, in order */
    public static List<BiomeWeights.Dimension> dimensions(SettingsModel.Page page) {
        List<BiomeWeights.Dimension> out = new ArrayList<BiomeWeights.Dimension>();
        for (SettingsModel.Group g : page.groups) {
            if (!out.contains(dimension(g))) {
                out.add(dimension(g));
            }
        }
        return out;
    }

    /** @return the biome of a row on this page, or null for any other row */
    @Nullable
    public static BiomeWeights.Registered biome(SettingsModel.Entry e) {
        return e.bound instanceof Line ? ((Line) e.bound).biome : null;
    }

    /** A biome's line in Core's list. */
    static final class Line implements SettingsModel.Bound {
        final Property list;
        final BiomeWeights.Registered biome;

        Line(Property list, BiomeWeights.Registered biome) {
            this.list = list;
            this.biome = biome;
        }

        @Override
        public String get() {
            return BiomeWeights.format(BiomeWeights.parse(this.list.getStringList(), this.biome.modid, this.biome.biome,
                    this.biome.defaultWeight, null));
        }

        @Override
        public void set(String value) {
            this.list.set(BiomeWeights.with(this.list.getStringList(), this.biome.modid, this.biome.biome,
                    BiomeWeights.format(Double.parseDouble(value))));
        }

        @Override
        public String owner() {
            return BackportCore.MOD_ID;
        }

        @Override
        public double sliderMax() {
            return SLIDER_MAX;
        }

        @Override
        public double[] sliderStops() {
            return STOPS;
        }
    }
}
