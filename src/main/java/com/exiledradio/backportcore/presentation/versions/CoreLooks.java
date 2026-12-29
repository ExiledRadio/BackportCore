package com.exiledradio.backportcore.presentation.versions;

import com.exiledradio.backportcore.presentation.Contribution;
import com.exiledradio.backportcore.presentation.Presentation;
import net.minecraft.util.ResourceLocation;

/**
 * Backport Core's own version-feel pieces (Core 1.4.7): what each update changed beyond its content that is useful
 * whichever backport is installed, moved out of the backport that brought it, so that a backport on its own (Caves &amp;
 * Cliffs alone) still has every earlier version's look and feel (1.13's command suggestions, 1.16's F3 + F4). Each
 * version's pieces are registered with {@code Presentation.core(version)} and apply up to the newest installed
 * version. Since Core 1.5.0 Core also has each version's title panorama and overlay ({@link #panoramas()}), so a pack's
 * Look Version shows the real title screen with no backport installed. Music stays in the backports.
 * {@code docs/CORE_FEEL.md} lists what moved.
 */
public final class CoreLooks {

    private static boolean registered;

    private CoreLooks() {
    }

    /** From Backport Core's construction event, both sides. */
    public static synchronized void register() {
        if (registered) {
            return;
        }
        registered = true;
        Look113.register();
        Look114.register();
        Look115.register();
        Look116.register();
        Look118.register();
        Look119.register();
        Look120.register();
        Look121.register();
        Look264.register();
        panoramas();
    }

    /** The versions whose title panorama vanilla changed, with whether that version has its own overlay. */
    static final String[][] PANORAMAS = {
            {"1.13", "overlay"}, {"1.14", "overlay"}, {"1.15", "overlay"}, {"1.16", "overlay"}, {"1.17", ""},
            {"1.18", "overlay"}, {"1.19", "overlay"}, {"1.20", "overlay"}, {"1.21.11", "overlay"}, {"26.3", "overlay"},
            {"26.4", ""},
    };

    /**
     * Each version's title panorama ({@code look/<version>/textures/gui/title/background/panorama_0} to {@code _5}) and
     * overlay, the same files the backport of that version ships. 1.17's has no overlay of its own (1.16's stays), nor
     * does 26.4's Deep Freeze (26.3's stays). A backport that still registers its own at the same version comes after
     * Core's, with the same faces.
     */
    private static void panoramas() {
        for (String[] p : PANORAMAS) {
            String base = "backportcore:look/" + p[0] + "/textures/gui/title/background/";
            Contribution c = Presentation.core(p[0])
                    .panorama(base + "panorama_");
            if (!p[1].isEmpty()) {
                c.panoramaOverlay(new ResourceLocation(base + "panorama_overlay.png"));
            }
        }
    }
}
