package com.exiledradio.backportcore.selftest.lightscenes;

import net.minecraftforge.fml.common.FMLCommonHandler;
import net.minecraftforge.fml.common.Mod;

/**
 * P3 step 2's client light scenes and frame times in a real instance, beside whatever light engine it has (vanilla,
 * Core's, Alfheim): {@code gradlew lightScenesJar reobfLightScenesJar -Pselftest=all}, put the jar in the instance's
 * mods, write a run name in {@code config/backportcore/lightscenes.txt} and start the game. It makes a fresh world,
 * runs {@link ClientLightScenes}, logs {@code LIGHTSCENES} lines and quits. Delete the jar afterwards.
 */
@Mod(modid = LightScenesMod.MOD_ID, name = "Backport Core light scenes", version = "1", clientSideOnly = true,
        acceptableRemoteVersions = "*")
public final class LightScenesMod {

    static final String MOD_ID = "backportcore_lightscenes";

    public LightScenesMod() {
        if (FMLCommonHandler.instance().getSide().isClient() && ClientLightScenes.run() != null) {
            ClientLightScenes.register();
        }
    }
}
