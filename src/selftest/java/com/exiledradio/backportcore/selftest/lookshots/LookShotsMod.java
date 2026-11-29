package com.exiledradio.backportcore.selftest.lookshots;

import net.minecraftforge.fml.common.FMLCommonHandler;
import net.minecraftforge.fml.common.Mod;

/**
 * The look gallery's shots on their own, for a real instance beside Backport Core and the pack's other mods (does
 * Core's layout get along with them): {@code gradlew lookShotsJar reobfLookShotsJar -Pselftest=all}, put the jar in
 * the instance's mods, write the shot name in {@code config/backportcore/lookshots.txt} ({@code cfg-<name>} to keep
 * the pack's own Look Version) and start the game; it saves {@code screenshots/look-<name>-*.png} and quits. Delete
 * the jar afterwards. In this repository's dev runs the self-test mod's {@code SelfTestMod} registers the same class.
 */
@Mod(modid = LookShotsMod.MOD_ID, name = "Backport Core look shots", version = "1", clientSideOnly = true,
        dependencies = "required-after:backportcore", acceptableRemoteVersions = "*")
public final class LookShotsMod {

    static final String MOD_ID = "backportcore_lookshots";

    public LookShotsMod() {
        if (FMLCommonHandler.instance().getSide().isClient() && ClientLookShots.active() && !SELFTEST) {
            ClientLookShots.register();
        }
    }

    /** True when the self-test mod is in the same jar (dev runs), which registers the shots itself. */
    private static final boolean SELFTEST = LookShotsMod.class.getClassLoader()
            .getResource("com/exiledradio/backportcore/selftest/SelfTestMod.class") != null;
}
