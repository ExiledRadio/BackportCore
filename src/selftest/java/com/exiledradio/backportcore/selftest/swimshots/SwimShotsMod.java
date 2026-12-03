package com.exiledradio.backportcore.selftest.swimshots;

import net.minecraftforge.fml.common.FMLCommonHandler;
import net.minecraftforge.fml.common.Mod;

/**
 * Swimming shots in a real instance (OptiFine and shaders, no Update Aquatic Backport): {@code gradlew swimShotsJar
 * reobfSwimShotsJar -Pselftest=all}, put the jar in the instance's mods beside Backport Core, create
 * {@code config/backportcore/swimshots.txt} (its first line is the shots' label) and start the game. It opens a world,
 * builds a pool, sprints the player forward under water with the GUI hidden and saves
 * {@code screenshots/swim-<label>-*.png} in third person from behind and from the front. The log's "SWIM SHOT" lines
 * give the pose, size and swimming state on the client and the server. It quits when done. Delete the jar afterwards.
 */
@Mod(modid = SwimShotsMod.MOD_ID, name = "Backport Core swim shots", version = "1", clientSideOnly = true,
        dependencies = "required-after:backportcore", acceptableRemoteVersions = "*")
public final class SwimShotsMod {

    static final String MOD_ID = "backportcore_swimshots";

    public SwimShotsMod() {
        if (FMLCommonHandler.instance().getSide().isClient() && ClientSwimShots.active()) {
            ClientSwimShots.register();
        }
    }
}
