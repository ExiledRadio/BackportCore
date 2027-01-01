package com.exiledradio.backportcore.presentation.versions;

import com.exiledradio.backportcore.presentation.Contribution;
import com.exiledradio.backportcore.presentation.Feature;
import com.exiledradio.backportcore.presentation.Presentation;
import com.exiledradio.backportcore.presentation.option.OptionScreen;
import com.exiledradio.backportcore.presentation.option.ToggleOption;
import net.minecraft.util.ResourceLocation;

/**
 * 26.4's (Deep Freeze's) look and feel that Backport Core owns, applying while 26.4 is the newest installed version
 * (Game Drops Backport registers it). Built on 26.4 Pre-Release 1. Both sides, plain data; the client code is
 * {@code client.Look264Client} (screens in {@code look264.client}).
 *
 * <ul>
 *   <li>Improved Fog (Video Settings, after Anisotropic Filtering; on, off in the Fast preset): the edge of the
 *       terrain fades into the sky that is behind it instead of a solid band ({@code TerrainFog}, with Modern Fog).</li>
 *   <li>Repeat Recipe/Trade (R, Inventory): places the recipe book's last recipe again (with Shift, as many as fit).</li>
 *   <li>The recipe book's tooltips: "Recipe Book" on its button, each tab's name.</li>
 *   <li>Other Players (P, and the pause menu's icon): the players in this world, muting chat from one.</li>
 * </ul>
 * Since Core 1.5.0, also 26.2 to 26.4's look assets that Game Drops Backport brought, so Look Version reaches them with
 * no backport ({@link #assets()}): 26.2's title and pause icon rows and system toast sprites and splashes, 26.3's check
 * boxes, splashes, wording and High Contrast pack, 26.4's Other Players icon and wording. The panoramas are
 * {@code CoreLooks}'. Game Drops keeps the jukebox model, the sign textures, the credits and the menu music.
 */
public final class Look264 {

    /** 26.4's {@code improvedFog}: on, off in the Fast preset. */
    public static final ToggleOption IMPROVED_FOG = new ToggleOption("backportcore:improved_fog", "options.improvedFog",
            OptionScreen.VIDEO, true);

    private Look264() {
    }

    static void register() {
        IMPROVED_FOG.tooltip("options.improvedFog.tooltip");
        Presentation.core("26.4").option(IMPROVED_FOG.feature(Feature.IMPROVED_FOG));
        assets();
    }

    /** 26.2's title-screen and pause-menu icon rows (Core lays both out from these) and the system toast. */
    static final String[] SPRITES_26_2 = {"pause_menu/bug", "pause_menu/social_interactions", "friends/friends",
            "pause_menu/player_reporting", "toast/system", "icon/language", "icon/accessibility"};

    /** 26.3's {@code widget/checkbox} sprites (Core draws 1.20.2's check box from them). */
    static final String[] SPRITES_26_3 = {"widget/checkbox", "widget/checkbox_highlighted", "widget/checkbox_selected",
            "widget/checkbox_selected_highlighted"};

    private static void assets() {
        Contribution v262 = Presentation.core("26.2").addSplashes(rl("26.2", "texts/splashes_added.txt"));
        sprites(v262, "26.2", SPRITES_26_2);
        Contribution v263 = Presentation.core("26.3").addSplashes(rl("26.3", "texts/splashes_added.txt"))
                .removeSplashes(rl("26.3", "texts/splashes_removed.txt"))
                .vanillaText(rl("26.3", "vanilla_text"))
                .highContrast(rl("26.3", "high_contrast"));
        sprites(v263, "26.3", SPRITES_26_3);
        Contribution v264 = Presentation.core("26.4").vanillaText(rl("26.4", "vanilla_text"));
        sprites(v264, "26.4", "pause_menu/other_players");
    }

    private static void sprites(Contribution c, String version, String... names) {
        for (String n : names) {
            String path = "textures/gui/sprites/" + n + ".png";
            c.replaceAsset(path, rl(version, path));
        }
    }

    private static ResourceLocation rl(String version, String path) {
        return new ResourceLocation("backportcore", "look/" + version + "/" + path);
    }
}
