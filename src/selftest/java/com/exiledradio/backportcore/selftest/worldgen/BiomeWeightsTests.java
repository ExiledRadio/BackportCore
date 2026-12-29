package com.exiledradio.backportcore.selftest.worldgen;

import com.exiledradio.backportcore.BackportCore;
import com.exiledradio.backportcore.CoreConfig;
import com.exiledradio.backportcore.config.BiomeWeightsImport;
import com.exiledradio.backportcore.selftest.SelfTestMod;
import com.exiledradio.backportcore.settings.BackportSettings;
import com.exiledradio.backportcore.settings.BiomeWeightsPage;
import com.exiledradio.backportcore.settings.SettingsModel;
import com.exiledradio.backportcore.worldgen.BiomeWeights;

import net.minecraftforge.common.config.Configuration;

import java.io.File;
import java.util.Arrays;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import static com.exiledradio.backportcore.selftest.SelfTestRunner.check;
import static com.exiledradio.backportcore.selftest.SelfTestRunner.then;

/**
 * Core 1.6.0's one {@code biomes.weights} list: reading it ({@link BiomeWeights}), the once-only move of the backports'
 * own lists into it ({@link BiomeWeightsImport}, on files in a folder of its own), and the Biome Weights page, with a
 * test biome registered for this mod.
 */
public final class BiomeWeightsTests {

    static final String BIOME = "test_biome";

    private BiomeWeightsTests() {
    }

    /** The Biome Weights slider's stops: fine near 0, every stop reachable on the 100-pixel slider. */
    private static void sliderStops(double[] s) {
        boolean ascending = s[0] == 0.0D && s[s.length - 1] == BiomeWeightsPage.SLIDER_MAX;
        for (int i = 1; i < s.length; i++) {
            ascending &= s[i] > s[i - 1];
        }
        check("biome weights slider: 0 to 5, ascending", ascending, Arrays.toString(s));
        List<Double> l = new java.util.ArrayList<Double>();
        for (double v : s) {
            l.add(v);
        }
        check("biome weights slider: stops at 0.01, 0.05, 0.25, 0.3, 1, 1.25 and 5, exactly",
                l.containsAll(Arrays.asList(0.01D, 0.05D, 0.25D, 0.3D, 1.0D, 1.25D, 5.0D))
                        && l.contains(0.07D), Arrays.toString(s));
        check("biome weights slider: hundredths to 0.25, twentieths to 1, quarters to 5", s.length == 26 + 15 + 16, s.length);
        boolean round = true;
        for (int i = 0; i < s.length; i++) {
            double f = com.exiledradio.backportcore.settings.SliderStops.fraction(s, s[i]);
            round &= com.exiledradio.backportcore.settings.SliderStops.value(s, f) == s[i];
        }
        check("biome weights slider: every stop maps to its place and back", round);
        check("biome weights slider: a stop at least every pixel of the 92-pixel track", s.length - 1 <= 92, s.length);
        check("biome weights slider: a typed 0.333 sits between 0.3 and 0.35",
                com.exiledradio.backportcore.settings.SliderStops.fraction(s, 0.3D) < com.exiledradio.backportcore.settings.SliderStops.fraction(s, 0.333D)
                        && com.exiledradio.backportcore.settings.SliderStops.fraction(s, 0.333D) < com.exiledradio.backportcore.settings.SliderStops.fraction(s, 0.35D));
        check("biome weights slider: past the end sits at the end",
                com.exiledradio.backportcore.settings.SliderStops.fraction(s, 12.0D) == 1.0D
                        && com.exiledradio.backportcore.settings.SliderStops.value(s, 2.0D) == 5.0D);
    }

    /** From the test mod's constructor, before the settings pages are built. */
    public static void register() {
        if (System.getenv("BACKPORTCORE_SETTINGSSHOTS") != null) {
            return; // the client shots show only real mods
        }
        BiomeWeights.register(SelfTestMod.MOD_ID, BIOME, 1.0D, "minecraft:sapling");
        BiomeWeights.register(SelfTestMod.MOD_ID, NETHER_BIOME, 1.0D, "minecraft:netherrack", BiomeWeights.Dimension.NETHER);
    }

    static final String NETHER_BIOME = "test_nether_biome";

    public static void schedule() {
        then(1, "biome weights: reading", world -> reading());
        then(1, "biome weights: import", world -> importing());
        then(1, "biome weights: page", world -> page());
    }

    private static void reading() {
        String[] lines = {"trailsandtalesbackport:cherry_grove=2", "pale_garden=0.5", "wildupdatebackport:mangrove_swamp=x",
                "gamedropsbackport:ice_caves=-1", "nothing", "trickytrialsbackport:pale_garden=3"};
        check("biome weights: a namespaced line", BiomeWeights.parse(lines, "trailsandtalesbackport", "cherry_grove", 1.0D, null) == 2.0D);
        check("biome weights: another mod's line doesn't count",
                BiomeWeights.parse(lines, "gamedropsbackport", "cherry_grove", 1.0D, null) == 1.0D);
        check("biome weights: a bare line counts for every mod, the last line wins",
                BiomeWeights.parse(lines, "trickytrialsbackport", "pale_garden", 1.0D, null) == 3.0D
                        && BiomeWeights.parse(lines, "gamedropsbackport", "pale_garden", 1.0D, null) == 0.5D);
        check("biome weights: an unreadable number is the default",
                BiomeWeights.parse(lines, "wildupdatebackport", "mangrove_swamp", 1.0D, null) == 1.0D);
        check("biome weights: a negative number is the default", BiomeWeights.parse(lines, "gamedropsbackport", "ice_caves", 1.0D, null) == 1.0D);
        check("biome weights: a missing line is the registered default",
                BiomeWeights.parse(new String[0], "x", "y", 0.75D, null) == 0.75D);
        check("biome weights: every family biome is in the defaults at 1", CoreConfig.biomes.weights.length >= 8
                && Arrays.asList(new CoreConfig.BiomeSettings().weights).contains("trailsandtalesbackport:cherry_grove=1"));
        java.util.List<String> defaults = Arrays.asList(new CoreConfig.BiomeSettings().weights);
        check("biome weights: deep dark, the seven oceans and the bamboo jungle are in the defaults",
                defaults.containsAll(Arrays.asList("wildupdatebackport:deep_dark=1", "updateaquaticbackport:warm_ocean=1",
                        "updateaquaticbackport:lukewarm_ocean=1", "updateaquaticbackport:deep_lukewarm_ocean=1",
                        "updateaquaticbackport:cold_ocean=1", "updateaquaticbackport:deep_cold_ocean=1",
                        "updateaquaticbackport:frozen_ocean=1", "updateaquaticbackport:deep_frozen_ocean=1",
                        "villagerbackport:bamboo_jungle=1")), defaults);
        langKeys(defaults);
        String[] set = BiomeWeights.with(new String[] {"a:b=1", "cherry_grove=4", "trailsandtalesbackport:cherry_grove=5", "c:d=2"},
                "trailsandtalesbackport", "cherry_grove", "2");
        check("biome weights: with() replaces the first line for the biome and drops the rest",
                Arrays.equals(set, new String[] {"a:b=1", "trailsandtalesbackport:cherry_grove=2", "c:d=2"}), Arrays.toString(set));
        set = BiomeWeights.with(new String[] {"a:b=1"}, "m", "n", "0");
        check("biome weights: with() adds a missing line at the end", Arrays.equals(set, new String[] {"a:b=1", "m:n=0"}), Arrays.toString(set));
        check("biome weights: numbers as the list writes them", "2".equals(BiomeWeights.format(2.0D)) && "0.5".equals(BiomeWeights.format(0.5D))
                && "1.25".equals(BiomeWeights.format(1.25D)) && "0".equals(BiomeWeights.format(0.0D)));
        String[] saved = CoreConfig.biomes.weights;
        try {
            CoreConfig.biomes.weights = new String[] {SelfTestMod.MOD_ID + ":" + BIOME + "=2"};
            check("biome weights: a mod reads its line in Core's list", BiomeWeights.of(SelfTestMod.MOD_ID).get(BIOME) == 2.0D);
            CoreConfig.biomes.weights = new String[] {SelfTestMod.MOD_ID + ":" + BIOME + "=0"};
            check("biome weights: a config sync's new array is read (no stale cache)", BiomeWeights.of(SelfTestMod.MOD_ID).get(BIOME) == 0.0D);
        } finally {
            CoreConfig.biomes.weights = saved;
        }
        check("biome weights: the hit rule at 1 is the roll", BiomeWeights.hit(true, 38, 1.0D, 0.99D) && !BiomeWeights.hit(false, 38, 1.0D, 0.0D));
        check("biome weights: the hit rule at 0 is never", !BiomeWeights.hit(true, 38, 0.0D, 0.0D));
        try {
            CoreConfig.biomes.weights = new String[] {"crimson_forest=0.3", SelfTestMod.MOD_ID + ":crimson_forest=nope", "x:crimson_forest=9"};
            check("biome weights: text() is the last valid line's own number text", "0.3".equals(BiomeWeights.of(SelfTestMod.MOD_ID).text("crimson_forest")));
            check("biome weights: text() is null with no line", BiomeWeights.of(SelfTestMod.MOD_ID).text("basalt_deltas") == null);
        } finally {
            CoreConfig.biomes.weights = saved;
        }
        check("biome weights: the dimension is read from the registered biome",
                BiomeWeights.dimensionOf("minecraft", "hell") == BiomeWeights.Dimension.NETHER
                        && BiomeWeights.dimensionOf("minecraft", "sky") == BiomeWeights.Dimension.END
                        && BiomeWeights.dimensionOf("minecraft", "plains") == BiomeWeights.Dimension.OVERWORLD
                        && BiomeWeights.dimensionOf("nomod", "nothing") == BiomeWeights.Dimension.OVERWORLD);
        check("biome weights: Nether Update's five nether biomes are in the defaults",
                Arrays.asList(new CoreConfig.BiomeSettings().weights).contains("netherupdatebackport:basalt_deltas=1"));
    }

    private static void importing() throws Exception {
        File dir = new File("selftest-biomeweights");
        deleteTree(dir);
        dir.mkdirs();
        // As the released backports wrote them: each its own list, in its own file.
        oldFile(dir, "trailsandtalesbackport", new String[] {"cherry_grove=2"});
        oldFile(dir, "cavesandcliffsbackport", new String[] {"lush_caves=0.5", "cavesandcliffsbackport:dripstone_caves=0", "nonsense"});
        oldFile(dir, "gamedropsbackport", new String[] {"dappled_forest=1", "sulfur_caves=3", "ice_caves=1"});
        oldFile(dir, "wildupdatebackport", new String[] {"mangrove_swamp=0"});
        // Nether Update's list skipped namespaced lines: that one stays out.
        oldFile(dir, "netherupdatebackport", new String[] {"crimson_forest=2.5", "netherupdatebackport:warped_forest=3", "basalt_deltas=0"});
        // Core's file already there (Core 1.5.x), with a line a player set by hand.
        Configuration core = new Configuration(new File(dir, "backportcore.cfg"));
        core.get("general.textures", "modernTextures", false);
        String[] defaults = new CoreConfig.BiomeSettings().weights;
        core.get("general.biomes", "weights", defaults).set(BiomeWeights.with(defaults, "trickytrialsbackport", "pale_garden", "4"));
        core.save();

        // Wild Update is still the old version: its list stays its own.
        List<String> moved = BiomeWeightsImport.run(dir, Arrays.asList("trailsandtalesbackport", "cavesandcliffsbackport",
                "gamedropsbackport", "trickytrialsbackport", "netherupdatebackport"));
        check("biome weights import: the four old lists of updated mods moved",
                moved.equals(Arrays.asList("trailsandtalesbackport", "cavesandcliffsbackport", "gamedropsbackport", "netherupdatebackport")), moved);
        String[] list = read(dir, "backportcore").getCategory("general.biomes").get("weights").getStringList();
        List<String> l = Arrays.asList(list);
        check("biome weights import: cherry_grove=2 is Core's", l.contains("trailsandtalesbackport:cherry_grove=2"), l);
        check("biome weights import: C&C's 0.5 and a namespaced 0", l.contains("cavesandcliffsbackport:lush_caves=0.5")
                && l.contains("cavesandcliffsbackport:dripstone_caves=0"), l);
        check("biome weights import: Nether Update's lines, the namespaced one left out", l.contains("netherupdatebackport:crimson_forest=2.5")
                && l.contains("netherupdatebackport:basalt_deltas=0") && l.contains("netherupdatebackport:warped_forest=1")
                && !hasOld(dir, "netherupdatebackport"), l);
        check("biome weights import: Game Drops' three", l.contains("gamedropsbackport:sulfur_caves=3")
                && l.contains("gamedropsbackport:dappled_forest=1") && l.contains("gamedropsbackport:ice_caves=1"), l);
        check("biome weights import: one line per biome", count(l, "cavesandcliffsbackport:lush_caves") == 1
                && count(l, "trailsandtalesbackport:cherry_grove") == 1, l);
        check("biome weights import: the player's own line in Core's list is kept", l.contains("trickytrialsbackport:pale_garden=4"), l);
        check("biome weights import: an old version's list is left alone", l.contains("wildupdatebackport:mangrove_swamp=1")
                && hasOld(dir, "wildupdatebackport"), l);
        check("biome weights import: Core's other settings are kept",
                !read(dir, "backportcore").getCategory("general.textures").get("modernTextures").getBoolean(true));
        check("biome weights import: the old keys are gone", !hasOld(dir, "trailsandtalesbackport") && !hasOld(dir, "cavesandcliffsbackport")
                && !hasOld(dir, "gamedropsbackport"));
        check("biome weights import: the backports' other settings are kept",
                read(dir, "trailsandtalesbackport").getCategory("general.other").get("kept").getInt() == 7);
        check("biome weights import: the parsed weights match the old ones",
                BiomeWeights.parse(list, "trailsandtalesbackport", "cherry_grove", 1.0D, null) == BiomeWeights.parse(new String[] {"cherry_grove=2"}, "cherry_grove", null)
                        && BiomeWeights.parse(list, "cavesandcliffsbackport", "lush_caves", 1.0D, null) == 0.5D
                        && BiomeWeights.parse(list, "cavesandcliffsbackport", "dripstone_caves", 1.0D, null) == 0.0D);

        // A player then changes Core's line; the next start must not take anything again.
        Configuration again = read(dir, "backportcore");
        again.getCategory("general.biomes").get("weights").set(BiomeWeights.with(list, "trailsandtalesbackport", "cherry_grove", "0"));
        again.save();
        moved = BiomeWeightsImport.run(dir, Arrays.asList("trailsandtalesbackport", "cavesandcliffsbackport", "gamedropsbackport"));
        check("biome weights import: only once", moved.isEmpty(), moved);
        check("biome weights import: a later change in Core's list stays", Arrays.asList(read(dir, "backportcore")
                .getCategory("general.biomes").get("weights").getStringList()).contains("trailsandtalesbackport:cherry_grove=0"));

        // Wild Update updated later: its list moves then.
        moved = BiomeWeightsImport.run(dir, Collections.singletonList("wildupdatebackport"));
        check("biome weights import: a backport updated later moves then", moved.equals(Collections.singletonList("wildupdatebackport"))
                && Arrays.asList(read(dir, "backportcore").getCategory("general.biomes").get("weights").getStringList())
                .contains("wildupdatebackport:mangrove_swamp=0") && !hasOld(dir, "wildupdatebackport"), moved);

        // A first start with no Core file yet: it is made with Core's defaults and the old values.
        File fresh = new File(dir, "fresh");
        fresh.mkdirs();
        oldFile(fresh, "trickytrialsbackport", new String[] {"pale_garden=2"});
        BiomeWeightsImport.run(fresh, Collections.singletonList("trickytrialsbackport"));
        List<String> f = Arrays.asList(read(fresh, "backportcore").getCategory("general.biomes").get("weights").getStringList());
        check("biome weights import: no Core file yet", f.contains("trickytrialsbackport:pale_garden=2") && f.contains("trailsandtalesbackport:cherry_grove=1")
                && f.size() == CoreConfig.biomes.weights.length, f);

        check("biome weights import: versions that read Core's list", !BiomeWeightsImport.readsCore("1.0.7", "1.1.0")
                && BiomeWeightsImport.readsCore("1.1.0", "1.1.0") && BiomeWeightsImport.readsCore("1.1.1", "1.1.0")
                && BiomeWeightsImport.readsCore("1.10.0", "1.2.0") && !BiomeWeightsImport.readsCore("", "1.1.0"));
        deleteTree(dir);
    }

    private static void page() {
        SettingsModel.Page page = BackportSettings.page(BiomeWeightsPage.ID);
        if (!check("biome weights page: built (a test biome is registered)", page != null)) {
            return;
        }
        SettingsModel.Entry e = null;
        for (SettingsModel.Entry x : page.entries) {
            if (BiomeWeightsPage.biome(x) != null && BIOME.equals(BiomeWeightsPage.biome(x).biome)) {
                e = x;
            }
        }
        if (!check("biome weights page: the test biome has a row", e != null)) {
            return;
        }
        check("biome weights page: a tab per dimension, overworld first", BiomeWeightsPage.dimensions(page).equals(
                Arrays.asList(BiomeWeights.Dimension.OVERWORLD, BiomeWeights.Dimension.NETHER)), BiomeWeightsPage.dimensions(page));
        check("biome weights page: the unregistered test biome is in the overworld tab, the nether one in the nether tab",
                BiomeWeightsPage.dimension(e.group) == BiomeWeights.Dimension.OVERWORLD && nether(page) == BiomeWeights.Dimension.NETHER);
        check("biome weights page: a server setting for new chunks", e.side == SettingsModel.Side.SERVER && e.newChunks && e.worldRestart);
        check("biome weights page: the row has a slider", e.bound != null && e.bound.sliderMax() > 1.0D && e.bound.sliderStops().length > 2);
        sliderStops(e.bound.sliderStops());
        check("biome weights page: default 1", "1".equals(e.defaults()[0]) && e.isDefault(e.get()), e.get()[0]);
        check("biome weights page: 0.5 is fine, -1 and words are not", e.check(new String[] {"0.5"}) == null
                && e.check(new String[] {"-1"}) != null && e.check(new String[] {"lots"}) != null);
        SettingsModel.Page core = BackportSettings.page(BackportCore.MOD_ID);
        boolean raw = false;
        for (SettingsModel.Entry x : core.entries) {
            raw |= x.name.equals("weights") && x.group.path.equals("general.biomes");
        }
        check("biome weights page: the raw list is not also on Core's page", !raw);
        check("biome weights page: the row is reachable by its id (the server path)", BackportSettings.entry(e.id) == e, e.id);

        String[] saved = CoreConfig.biomes.weights;
        Map<SettingsModel.Entry, String[]> change = new LinkedHashMap<SettingsModel.Entry, String[]>();
        change.put(e, new String[] {"2"});
        BackportSettings.apply(change, true);
        String line = SelfTestMod.MOD_ID + ":" + BIOME + "=2";
        check("biome weights page: a change sets the biome's line in Core's field", Arrays.asList(CoreConfig.biomes.weights).contains(line),
                Arrays.toString(CoreConfig.biomes.weights));
        check("biome weights page: and the mod reads it", BiomeWeights.of(SelfTestMod.MOD_ID).get(BIOME) == 2.0D);
        check("biome weights page: the row shows it", "2".equals(e.get()[0]));
        check("biome weights page: the other lines are kept", Arrays.equals(CoreConfig.biomes.weights,
                BiomeWeights.with(saved, SelfTestMod.MOD_ID, BIOME, "2")), Arrays.toString(CoreConfig.biomes.weights));
        File file = new File(net.minecraftforge.fml.common.Loader.instance().getConfigDir(), BackportCore.MOD_ID + ".cfg");
        check("biome weights page: and Core's file", Arrays.asList(new Configuration(file).getCategory("general.biomes").get("weights")
                .getStringList()).contains(line));
        change.put(e, e.defaults());
        BackportSettings.apply(change, true);
        check("biome weights page: reset is 1 again", "1".equals(e.get()[0]) && BiomeWeights.of(SelfTestMod.MOD_ID).get(BIOME) == 1.0D);
    }

    private static BiomeWeights.Dimension nether(SettingsModel.Page page) {
        for (SettingsModel.Entry x : page.entries) {
            if (BiomeWeightsPage.biome(x) != null && NETHER_BIOME.equals(BiomeWeightsPage.biome(x).biome)) {
                return BiomeWeightsPage.dimension(x.group);
            }
        }
        return null;
    }

    private static int count(List<String> lines, String key) {
        int n = 0;
        for (String s : lines) {
            n += s.startsWith(key + "=") ? 1 : 0;
        }
        return n;
    }

    private static void oldFile(File dir, String modid, String[] weights) {
        Configuration c = new Configuration(new File(dir, modid + ".cfg"));
        c.get("general.biomes", "weights", weights);
        c.get("general.other", "kept", 7);
        c.save();
    }

    private static boolean hasOld(File dir, String modid) {
        Configuration c = read(dir, modid);
        return c.hasCategory("general.biomes") && c.getCategory("general.biomes").containsKey("weights");
    }

    private static Configuration read(File dir, String modid) {
        return new Configuration(new File(dir, modid + ".cfg"));
    }

    private static void deleteTree(File f) {
        File[] children = f.listFiles();
        if (children != null) {
            for (File c : children) {
                deleteTree(c);
            }
        }
        f.delete();
    }

    /** Every default line's biome has a page name and line in Core's English lang. */
    private static void langKeys(java.util.List<String> defaults) {
        java.util.Properties lang = new java.util.Properties();
        try (java.io.InputStream in = BiomeWeightsTests.class.getResourceAsStream("/assets/backportcore/lang/en_us.lang")) {
            lang.load(new java.io.InputStreamReader(in, java.nio.charset.StandardCharsets.UTF_8));
        } catch (Exception e) {
            check("biome weights: Core's English lang reads", false, e.toString());
            return;
        }
        java.util.List<String> missing = new java.util.ArrayList<String>();
        for (String line : defaults) {
            String key = "backportcore.settings.biomes." + line.substring(0, line.indexOf('=')).replace(':', '.');
            if (!lang.containsKey(key) || !lang.containsKey(key + ".short")) {
                missing.add(key);
            }
        }
        check("biome weights: every default biome has a name and a line in Core's lang", missing.isEmpty(), missing);
    }
}
