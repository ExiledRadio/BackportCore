package com.exiledradio.backportcore.selftest.presentation;

import com.exiledradio.backportcore.presentation.Contribution;
import com.exiledradio.backportcore.presentation.MenuMusic;
import com.exiledradio.backportcore.presentation.Presentation;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

import static com.exiledradio.backportcore.selftest.SelfTestRunner.check;
import static com.exiledradio.backportcore.selftest.SelfTestRunner.then;

/**
 * The menu's music: tracks with a volume, tracks a later version removes by path or by full name. And 1.21.6's and
 * 1.21.9's options as a server sees them: Music Frequency, Music Toast, the hold or toggle keys, UI volume.
 */
public final class MenuMusicTests {

    private MenuMusicTests() {
    }

    public static void schedule() {
        then(1, "menu tracks", world -> {
            List<MenuMusic.Track> base = new ArrayList<MenuMusic.Track>();
            base.add(new MenuMusic.Track("minecraft:music/menu/menu1", 1));
            Contribution older = Presentation.detached("1.18").addMenuMusic("cavesandcliffsbackport:music/game/wending", 1);
            Contribution newer = Presentation.detached("1.21.6").removeMenuMusic("music/game/wending")
                    .addMenuMusic("x:music/game/lilypad", 1, 0.4F);
            List<MenuMusic.Track> pool = MenuMusic.pool(base, Arrays.asList(older, newer));
            List<String> names = new ArrayList<String>();
            for (MenuMusic.Track t : pool) {
                names.add(t.soundName);
            }
            check("menu: a path removes another mod's track", names.equals(Arrays.asList("minecraft:music/menu/menu1", "x:music/game/lilypad")), names);
            check("menu: a track keeps its volume", Math.abs(pool.get(1).volume - 0.4F) < 1e-6, pool.get(1).volume);
            Contribution exact = Presentation.detached("1.21.6").removeMenuMusic("x:music/game/wending");
            check("menu: a full name removes only that mod's",
                    MenuMusic.pool(MenuMusic.pool(base, Arrays.asList(older)), Arrays.asList(exact)).size() == 2);
        });
    }

    public static void scheduleOptions() {
        then(1, "1.21 presentation options", world -> {
            java.util.Random r = new java.util.Random(1);
            int game = MenuMusic.frequencyDelay("default", 12000, 24000, r);
            check("frequency: Default keeps 1.12.2's game wait", game >= 12000 && game <= 24000, game);
            check("frequency: Frequent caps at 10 minutes", MenuMusic.frequencyDelay("frequent", 12000, 24000, r) == 12000);
            check("frequency: Constant is 5 seconds", MenuMusic.frequencyDelay("constant", 12000, 24000, r) == 100);
            int menu = MenuMusic.frequencyDelay("frequent", 20, 600, r);
            check("frequency: a short wait stays its own", menu >= 20 && menu <= 600, menu);
            check("options: Music Frequency since 1.21.6", "1.21.6".equals(String.valueOf(Presentation.MUSIC_FREQUENCY.since())));
            check("options: Music Toast tooltip per value", "options.musicToast.never.tooltip".equals(Presentation.MUSIC_TOAST.tooltipKey()),
                    Presentation.MUSIC_TOAST.tooltipKey());
            Presentation.MUSIC_TOAST.set("pause_menu");
            check("options: Music Toast tooltip follows its value", "options.musicToast.pauseMenu.tooltip".equals(Presentation.MUSIC_TOAST.tooltipKey()));
            Presentation.MUSIC_TOAST.set("never");
            check("options: toggles since 1.21.9", "1.21.9".equals(String.valueOf(Presentation.TOGGLE_ATTACK.since()))
                    && "hold".equals(Presentation.TOGGLE_USE.get()));
            check("options: UI volume registered", Presentation.option("backportcore:ui_volume") == Presentation.UI_VOLUME);
        });
    }
}
