package com.exiledradio.backportcore.selftest.hudshots;

import net.minecraftforge.fml.common.FMLCommonHandler;
import net.minecraftforge.fml.common.Mod;

/**
 * The HUD beside HUD mods, shot in a real instance: {@code gradlew hudShotsJar reobfHudShotsJar -Pselftest=all}, put the
 * jar in the instance's mods beside the backports and one HUD mod (Classic Bars, Better UX, RPG-Hud, Better HUD, or
 * none), create {@code config/backportcore/hudshots.txt} (its first line is the shots' label) and start the game. It
 * opens a superflat survival world and saves {@code screenshots/hud-<label>-*.png}: under water, just surfaced with the
 * air refilling (1.21.2 bubbles, then 1.12.2's), and frozen. The log's "HUD SHOTS" lines count the frames Core's air
 * bubbles and Update Aquatic's refill bar drew in each scene. It quits when done. Delete the jar afterwards.
 */
@Mod(modid = HudShotsMod.MOD_ID, name = "Backport Core HUD shots", version = "1", clientSideOnly = true,
        dependencies = "required-after:backportcore", acceptableRemoteVersions = "*")
public final class HudShotsMod {

    static final String MOD_ID = "backportcore_hudshots";

    public HudShotsMod() {
        if (FMLCommonHandler.instance().getSide().isClient() && ClientHudShots.active()) {
            ClientHudShots.register();
        }
    }
}
