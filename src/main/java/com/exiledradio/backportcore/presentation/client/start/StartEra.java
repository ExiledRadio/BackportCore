package com.exiledradio.backportcore.presentation.client.start;

import com.exiledradio.backportcore.presentation.GameVersion;

/**
 * What the game shows while it starts with that version's Forge, read from Forge's own source for each version
 * (docs/PRESENTATION.md, "The start with Forge"). Plain data: no class of the game is loaded for it.
 */
public enum StartEra {

    /** 1.12.2: Forge's own bars, which Core leaves alone. */
    FORGE_1_12,
    /** 1.13.2: Forge's bars are commented out; the game's white screen with the logo, no text. */
    MOJANG_1_13,
    /** 1.14 and 1.15: lines of small text and the memory in use, on white; the logo and bar join with the resources. */
    TEXT_1_14,
    /** 1.16: the same on red, with the Mojang Studios logo. */
    TEXT_1_16,
    /** 1.17 to 1.19.4: Forge's text is commented out; the Mojang Studios screen only. */
    MOJANG_1_17,
    /** 1.20.1 to 1.21.4: Forge's loading window (memory bar, progress bars, log, anvil), the logo joining later. */
    WINDOW_1_20,
    /** From 1.21.5: Forge's window without the logo, then the plain Mojang Studios screen (its overlay is switched off). */
    WINDOW_1_21_5;

    public static StartEra forVersion(GameVersion v) {
        if (v.isAtLeast("1.21.5")) {
            return WINDOW_1_21_5;
        }
        // Forge 46 for 1.20 itself still had 1.19.4's; 1.20.1 took 1.20's place within days.
        if (v.isAtLeast("1.20")) {
            return WINDOW_1_20;
        }
        if (v.isAtLeast("1.17")) {
            return MOJANG_1_17;
        }
        if (v.isAtLeast("1.16")) {
            return TEXT_1_16;
        }
        if (v.isAtLeast("1.14")) {
            return TEXT_1_14;
        }
        return v.isAtLeast("1.13") ? MOJANG_1_13 : FORGE_1_12;
    }

    /** @return true for the versions whose Forge writes its log and the memory in use over Mojang's screen */
    public boolean text() {
        return this == TEXT_1_14 || this == TEXT_1_16;
    }
}
