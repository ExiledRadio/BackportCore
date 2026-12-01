package com.exiledradio.backportcore.settings;

import com.exiledradio.backportcore.BackportCore;
import com.exiledradio.backportcore.worldgen.BiomeWeights;

import net.minecraftforge.common.config.Configuration;
import net.minecraftforge.common.config.Property;
import net.minecraftforge.fml.common.Loader;

import javax.annotation.Nullable;
import java.util.Iterator;
import java.util.LinkedHashMap;
import java.util.Map;

/**
 * The Biome Weights page of the settings screen (Core 1.6.0): one slider for each biome an installed backport
 * registered with {@link BiomeWeights}, grouped by mod, each with its reset. Each row is that biome's line in Core's
 * {@code biomes.weights}, so the page and the {@code .cfg} file always agree; the list itself is left off Core's own
 * page. A Server setting: on a server, operators change it there, as the other server settings.
 */
public final class BiomeWeightsPage {

    /** Its id on the settings screen's side list. Not a mod id. */
    public static final String ID = "backportcore:biomeweights";

    /** Core's category that holds the list, as {@code @Config} writes it. */
    static final String CATEGORY = "general.biomes";
    static final String KEY = "weights";

    /** The slider runs from 0 to this, in {@link #STEP}s; a larger number typed in the file still shows and works. */
    public static final double SLIDER_MAX = 5.0D;
    public static final double STEP = 0.25D;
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
        Configuration cfg = SettingsModel.configurationOf(BackportCore.MOD_ID, com.exiledradio.backportcore.CoreConfig.class);
        if (cfg == null || !cfg.hasCategory(CATEGORY) || !cfg.getCategory(CATEGORY).containsKey(KEY)) {
            return null;
        }
        Property list = cfg.getCategory(CATEGORY).get(KEY);
        SettingsModel.Page page = new SettingsModel.Page(ID);
        Map<String, SettingsModel.Group> groups = new LinkedHashMap<String, SettingsModel.Group>();
        // Family order on the page, then any other mod's in registration order.
        for (Family.Member m : Family.MEMBERS) {
            for (BiomeWeights.Registered r : BiomeWeights.registered()) {
                if (r.modid.equals(m.modid)) {
                    add(page, groups, list, r);
                }
            }
        }
        for (BiomeWeights.Registered r : BiomeWeights.registered()) {
            if (Family.get(r.modid) == null) {
                add(page, groups, list, r);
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
        SettingsModel.Group g = groups.get(r.modid);
        if (g == null) {
            Family.Member m = Family.get(r.modid);
            String key = m != null ? m.nameKey() : "backportcore.settings.biomes.mod." + r.modid;
            g = new SettingsModel.Group(page, "biomes." + r.modid, key, "", null, r.icon);
            groups.put(r.modid, g);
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
        public double sliderStep() {
            return STEP;
        }
    }
}
