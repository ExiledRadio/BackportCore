package com.exiledradio.backportcore.selftest.fogshots;

import net.minecraftforge.fml.common.FMLCommonHandler;
import net.minecraftforge.fml.common.Mod;

/**
 * Rain fog shots in a real instance: {@code gradlew fogShotsJar reobfFogShotsJar -Pselftest=all}, put the jar in the
 * instance's mods beside the backports, create {@code config/backportcore/fogshots.txt} (its first line is the shots'
 * label) and start the game. It opens a survival world (Caves &amp; Cliffs' world type when installed), sets rain and
 * builds a half-roofed platform and a pool, and saves {@code screenshots/fog-<label>-*.png}: under the roof's edge,
 * deeper under the roof, in the open rain and under water. The log's "FOG SHOT" lines give the terrain fog's mode,
 * start, end and color, the rain level and the sky light at the eyes. It quits when done. Delete the jar afterwards.
 */
@Mod(modid = FogShotsMod.MOD_ID, name = "Backport Core fog shots", version = "1", clientSideOnly = true,
        dependencies = "required-after:backportcore", acceptableRemoteVersions = "*")
public final class FogShotsMod {

    static final String MOD_ID = "backportcore_fogshots";

    public FogShotsMod() {
        if (FMLCommonHandler.instance().getSide().isClient() && ClientFogShots.active()) {
            ClientFogShots.register();
        }
    }
}
