package com.exiledradio.backportcore.presentation.client.start;

import com.exiledradio.backportcore.presentation.GameVersion;

import java.awt.image.BufferedImage;
import java.io.File;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;

/** The start screen's rules that need no game window; in its package, for the classes only it uses. Run by {@code StartScreenTests}. */
public final class StartScreenChecks {

    /** Where a result goes: the self-tests' own {@code check}. */
    public interface Check {
        void check(String what, boolean ok, Object got);
    }

    private StartScreenChecks() {
    }

    public static void eras(Check c) {
        for (String[] v : new String[][] {{"FCL_NATIVEDIR", "true"}, {"POJAV_RENDERER", "true"}, {"MOJO_X", "true"}, {"MOD_ANDROID_RUNTIME", "true"}, {"PATH", "false"}, {"JAVA_HOME", "false"}}) {
            c.check("start: " + v[0] + (v[1].equals("true") ? " is" : " is not") + " an Android launcher's", String.valueOf(com.exiledradio.backportcore.asm.StartTick.ofAndroid(v[0])).equals(v[1]), v[1]);
        }
        c.check("start: a mark read back in a phone's fewer shades is the mark, another is not", StartDrawer.near(0xF800F8, 0xFF00FF) && !StartDrawer.near(0xEF323D, 0xFF00FF)
                && !StartDrawer.near(0xBE0003, 0xEF323D), "");
        BufferedImage logo = new BufferedImage(200, 200, BufferedImage.TYPE_INT_ARGB);
        c.check("start: an empty logo has no place to look at", StartDrawer.place(logo, true) == null, "");
        for (int y = 40; y < 60; y++) {
            for (int x = 100; x < 140; x++) {
                logo.setRGB(x, y, 0xFFFFFFFF);
            }
        }
        float[] at = StartDrawer.place(logo, true);
        float[] none = StartDrawer.place(logo, false);
        c.check("start: the empty place to look at is outside the logo's white", none != null && (none[1] * 100 < 40 || none[1] * 100 > 60 || none[0] * 200 < 100 || none[0] * 200 > 140), java.util.Arrays.toString(none));
        c.check("start: the place to look at is within the logo's white", at != null && at[0] * 200 > 100 && at[0] * 200 < 140 && at[1] * 100 > 40 && at[1] * 100 < 60, java.util.Arrays.toString(at));
        String[][] want = {{"1.12.2", "FORGE_1_12"}, {"1.13", "MOJANG_1_13"}, {"1.14", "TEXT_1_14"}, {"1.15.2", "TEXT_1_14"}, {"1.16.4", "TEXT_1_16"},
                {"1.17", "MOJANG_1_17"}, {"1.19.4", "MOJANG_1_17"}, {"1.20", "WINDOW_1_20"}, {"1.20.5", "WINDOW_1_20"}, {"1.21.4", "WINDOW_1_20"},
                {"1.21.5", "WINDOW_1_21_5"}, {"1.21.11", "WINDOW_1_21_5"}, {"26.4", "WINDOW_1_21_5"}};
        for (String[] w : want) {
            StartEra got = StartEra.forVersion(GameVersion.parse(w[0]));
            c.check("start: " + w[0] + " looks as its Forge does", got.name().equals(w[1]), got);
        }
    }

    /** @param dir a folder of the test's own */
    public static void look(Check c, File dir) throws Exception {
        List<String> none = Collections.<String>emptyList();
        StartLook empty = StartLook.read(new File(dir, "not-there"));
        c.check("start: without files it is on, bright, and not known yet", empty.enabled() && !empty.dark() && !empty.known() && empty.version(null) == null, empty.version(null));
        c.check("start: the first start goes by the family's mods", "1.20.5".equals(String.valueOf(empty.version(Arrays.asList("minecraft",
                "trailsandtalesbackport", "netherupdatebackport")))) && GameVersion.BASE.equals(empty.version(none)), empty.version(none));
        StartLook saved = written(dir, "", "backportcore:start_top:1.21.11\nbackportcore:monochrome_logo:true\n");
        c.check("start: the last start's version is used, and the dark logo", saved.known() && saved.dark() && "1.21.11".equals(String.valueOf(saved.version(null))), saved.version(null));
        StartLook capped = written(dir, "lookandfeel {\n    S:newestLook=1.16\n}\n", "backportcore:start_top:1.21.11\n");
        c.check("start: Newest Look caps it", "1.16".equals(String.valueOf(capped.version(null))), capped.version(null));
        StartLook latest = written(dir, "lookandfeel {\n    S:newestLook=LATEST\n}\n\npresentation {\n    S:lookVersion=1.20.1\n}\n", "backportcore:start_top:1.16.4\n");
        c.check("start: a pack's lookVersion raises it, LATEST caps nothing", "1.20.1".equals(String.valueOf(latest.version(null))), latest.version(null));
        for (String off : new String[] {"newerLook", "startupScreen", "forgeStartScreen"}) {
            StartLook l = written(dir, "lookandfeel {\n    B:" + off + "=false\n}\n", "backportcore:start_top:26.4\n");
            c.check("start: " + off + " off leaves Forge's bars", !l.enabled() && GameVersion.BASE.equals(l.version(null)), l.version(null));
        }
        StartLook elsewhere = written(dir, "other {\n    B:startupScreen=false\n}\n", "backportcore:start_top:nonsense\n");
        c.check("start: another category's setting and a broken version are passed over", elsewhere.enabled() && !elsewhere.known(), elsewhere.version(null));
    }

    /** A pack's own start screen is told from Forge's. @param dir a folder of the test's own */
    public static void packs(Check c, File dir) throws Exception {
        List<String> none = Collections.<String>emptyList();
        String standard = "background=0xFFFFFF\nmemoryGood=0x78CB34\nfont=0x0\nbarBackground=0xffffff\nbarBorder=0xC0C0C0\nmemoryLow=0xE42F2F\nrotate=false\n"
                + "memoryWarn=0xE6E84A\nshowMemory=true\nbar=0xCB3D35\nenabled=true\nresourcePackPath=resources\nlogoOffset=0\n"
                + "forgeTexture=fml\\:textures/gui/forge.png\nfontTexture=textures/font/ascii.png\n";
        File plain = new File(dir, "plain");
        c.check("start: no files at all is Forge's screen", PackScreen.reason(new File(dir, "not-there"), none) == null, null);
        put(plain, "config/splash.properties", standard);
        c.check("start: Forge's own splash.properties is Forge's screen", PackScreen.reason(plain, none) == null, PackScreen.reason(plain, none));
        String[][] changes = {{"background=0xFFFFFF", "background=0x001020"}, {"fml\\:textures/gui/forge.png", "fml\\:textures/gui/dragon2f.gif"},
                {"bar=0xCB3D35", "bar=red"}, {"textures/font/ascii.png", "textures/font/mine.png"}, {"logoOffset=0", "logoOffset=20"}};
        for (String[] ch : changes) {
            File changed = new File(dir, "changed");
            put(changed, "config/splash.properties", standard.replace(ch[0], ch[1]));
            c.check("start: " + ch[1] + " is the pack's screen", PackScreen.reason(changed, none) != null, PackScreen.reason(changed, none));
        }
        File off = new File(dir, "off");
        put(off, "config/splash.properties", standard.replace("enabled=true", "enabled=false"));
        c.check("start: Forge's screen turned off (Android launchers) is not a pack's screen", PackScreen.off(off) && !PackScreen.off(plain)
                && PackScreen.reason(off, none) == null, PackScreen.reason(off, none));
        put(off, "config/splash.properties", standard.replace("enabled=true", "enabled=false").replace("background=0xFFFFFF", "background=0x001020"));
        c.check("start: turned off with a pack's colors is the pack's screen", PackScreen.reason(off, none) != null, PackScreen.reason(off, none));
        for (String path : new String[] {"assets/minecraft/textures/gui/title/mojang.png", "assets/fml/textures/gui/forge.png", "assets/minecraft/textures/font/ascii.png"}) {
            File own = new File(dir, "own-" + path.hashCode());
            put(own, "resources/" + path, "x");
            c.check("start: resources/" + path + " is the pack's screen", PackScreen.reason(own, none) != null, PackScreen.reason(own, none));
        }
        File rp = new File(dir, "packs");
        put(rp, "resourcepacks/Logo [1.12]/assets/minecraft/textures/gui/title/mojang.png", "x");
        put(rp, "resourcepacks/Logo [1.12]/assets/minecraft/textures/gui/title/mojangstudios.png", "x");
        put(rp, "resourcepacks/Logo [1.12]/assets/fml/textures/gui/forge.png", "x");
        put(rp, "resourcepacks/Logo [1.12]/assets/minecraft/textures/font/ascii.png", "x");
        put(rp, "options.txt", "resourcePacks:[\"Logo [1.12]\"]\n");
        c.check("start: a texture pack with logos and a font (Faithful) is not a start screen", PackScreen.reason(rp, none) == null, PackScreen.reason(rp, none));
        for (String t : new String[] {"$wrapper.alexiil.mc.mod.load.coremod.ClsTransformer", "gkappa.modernsplash.asm.ReplaceSplashTransformer",
                "some.mod.SimpleLoadingScreenTransformer"}) {
            c.check("start: " + t + " is a mod's screen", PackScreen.reason(plain, Collections.singletonList(t)) != null, t);
        }
        String own = PackScreen.reason(plain, Arrays.asList("$wrapper.com.exiledradio.backportcore.asm.StartScreenTransformer", "com.cleanroommc.fugue.SplashFix",
                "$wrapper.git.jbredwards.fluidlogged_api.Transformer"));
        c.check("start: other transformers are not", own == null, own);
    }

    private static void put(File dir, String path, String text) throws Exception {
        File f = new File(dir, path);
        f.getParentFile().mkdirs();
        Files.write(f.toPath(), text.getBytes(StandardCharsets.UTF_8));
    }

    private static StartLook written(File dir, String config, String options) throws Exception {
        File sub = new File(dir, "backportcore");
        sub.mkdirs();
        Files.write(new File(dir, "backportcore.cfg").toPath(), config.getBytes(StandardCharsets.UTF_8));
        Files.write(new File(sub, "options.txt").toPath(), options.getBytes(StandardCharsets.UTF_8));
        return StartLook.read(dir);
    }

    public static void progress(Check c) {
        StartProgress p = new StartProgress();
        p.update(Collections.<StartProgress.Bar>emptyList(), 0L);
        c.check("start: no bars, no progress", p.current() == null && p.whole() == 0F && !p.game() && p.lines().isEmpty(), p.whole());
        p.update(Arrays.asList(bar("Loading", "Constructing Mods", 1, 7), bar("Construction", "Backport Core", 5, 10)), 10L);
        c.check("start: a bar counts inside the step around it", Math.abs(p.whole() - 0.4F / 7F) < 0.001F && !p.game(), p.whole());
        c.check("start: the innermost bar is the one shown", "Construction".equals(p.current().title) && p.current().part() == 0.5F, p.current().title);
        c.check("start: the log has the step, then the mod", p.lines().size() == 2 && "Construction: Backport Core".equals(p.lines().get(0).text)
                && "Constructing Mods".equals(p.lines().get(1).text), p.lines().get(0).text);
        p.update(Arrays.asList(bar("Loading", "Constructing Mods", 1, 7), bar("Construction", "Backport Core", 5, 10)), 20L);
        c.check("start: nothing new, no new line", p.lines().size() == 2 && p.lines().get(0).time == 10L, p.lines().size());
        p.update(Arrays.asList(bar("Loading", "Initializing Minecraft Engine", 3, 7)), 30L);
        c.check("start: the game's part begins with Forge's third step", p.game() && p.gamePart() == 0F, p.gamePart());
        float before = p.whole();
        p.update(Arrays.asList(bar("Loading", "Initializing Minecraft Engine", 3, 7), bar("Empty", "", 0, 0)), 40L);
        c.check("start: it never goes back, and a bar without steps is no error", p.whole() >= before && p.current().part() == 0F, p.whole());
        p.done();
        c.check("start: loaded is full", p.whole() == 1F && p.gamePart() == 1F && p.current() == null, p.gamePart());
        String cut = StartProgress.ascii("\u00a7aGreen \u4e2d" + String.join("", Collections.nCopies(50, "x")), 20);
        c.check("start: text is cut to letters the font has", cut.length() == 20 && cut.startsWith("Green x") && cut.endsWith("~"), cut);
    }

    /** The note that turns the game's thread's window off when the game does not get past it. */
    public static void guard(Check c) throws Exception {
        java.io.File f = java.io.File.createTempFile("startguard", ".txt");
        f.delete();
        c.check("start guard: a first start shows it, one that gets through leaves nothing", start(f, "1", true) && !f.exists(), f.exists());
        c.check("start guard: two starts that end early still show it", start(f, "1", false) && start(f, "1", false), "");
        c.check("start guard: the third goes without", !start(f, "1", true), "");
        c.check("start guard: that one got through, so it stays off", !start(f, "1", true) && !start(f, "1", true), "");
        c.check("start guard: a new version tries again", start(f, "2", false) && start(f, "2", false) && !start(f, "2", false), "");
        c.check("start guard: when the start without it ended early too, something else is to blame", start(f, "2", true) && !f.exists(), f.exists());
        f.delete();
    }

    /** A first start: what is installed is read from the jars while Forge has no list yet. */
    public static void folder(Check c, java.io.File mods) throws Exception {
        mods.mkdirs();
        java.io.File jar = new java.io.File(mods, "Backport-Test.jar");
        try (java.util.zip.ZipOutputStream out = new java.util.zip.ZipOutputStream(new java.io.FileOutputStream(jar))) {
            out.putNextEntry(new java.util.zip.ZipEntry("mcmod.info"));
            out.write("[{\"modid\": \"trickytrialsbackport\", \"dependencies\": [\"backportcore\"]}]".getBytes("UTF-8"));
        }
        java.nio.file.Files.write(new java.io.File(mods, "a-backport-broken.jar").toPath(), new byte[] {1, 2});
        java.util.Collection<String> ids = StartLook.inFolder(mods);
        c.check("start folder: the backports in the jars, and a broken one is passed over", ids.size() == 1 && ids.contains("trickytrialsbackport"), ids);
        c.check("start folder: none without the folder", StartLook.inFolder(new java.io.File(mods, "nothing")).isEmpty(), "");
    }

    private static boolean start(java.io.File f, String version, boolean through) {
        StartGuard g = new StartGuard(f, version);
        boolean shown = g.begin();
        if (through) {
            g.started();
        }
        return shown;
    }

    private static StartProgress.Bar bar(String title, String message, int step, int steps) {
        return new StartProgress.Bar(title, message, step, steps);
    }

    public static void pictures(Check c) throws Exception {
        for (String v : new String[] {"1.13", "1.14", "1.16", "1.19", "1.21.11"}) {
            String path = StartDrawer.logoOf(GameVersion.parse(v));
            boolean there = StartScreenChecks.class.getResource(path) != null || v.equals("1.13"); // 1.13's is the game's, not on a server
            c.check("start: the logo for " + v + " is there", there, path);
        }
        BufferedImage anvil = StartDrawer.image("/assets/backportcore/textures/gui/start/forge_anvil.png");
        BufferedImage font = StartDrawer.image("/assets/backportcore/textures/gui/start/monocraft.png");
        c.check("start: the anvil has 32 pictures and the font its size", anvil.getWidth() == 128 && anvil.getHeight() == 4096 && font.getWidth() == 256
                && font.getHeight() == 128, anvil.getHeight());
        BufferedImage two = new BufferedImage(512, 512, BufferedImage.TYPE_INT_ARGB);
        two.setRGB(0, 0, 0xFFFFFFFF);
        two.setRGB(0, 256, 0xFF0000FF);
        BufferedImage wide = StartDrawer.sideBySide(two);
        c.check("start: the logo's lower half goes to the right of the upper", wide.getWidth() == 512 && wide.getHeight() == 128
                && wide.getRGB(0, 0) == 0x3F3F3F3F && wide.getRGB(256, 0) == 0x3F00003F && wide.getRGB(1, 1) == 0, Integer.toHexString(wide.getRGB(256, 0)));
        c.check("start: GUI scale as the game's", StartDrawer.scale(1920, 1080, 0) == 4 && StartDrawer.scale(1920, 1080, 2) == 2
                && StartDrawer.scale(854, 480, 0) == 2 && StartDrawer.scale(200, 100, 3) == 1, StartDrawer.scale(1920, 1080, 0));
    }
}
