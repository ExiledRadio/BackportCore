package com.exiledradio.backportcore.selftest.packshots;

import net.minecraftforge.fml.common.FMLCommonHandler;
import net.minecraftforge.fml.common.Mod;

/**
 * A world of data packs in a real instance: {@code gradlew packShotsJar reobfPackShotsJar -Pselftest=all}, put the jar in
 * the instance's mods beside the backports and the packs' zips in {@code config/backportcore/packshots}. It makes a world
 * through Create New World's Data Packs button, walks and flies in all three dimensions, looks at the biomes named in
 * {@code biomes.txt} there ({@code <dimension> <biome>} a line), saves, reopens and quits. Screenshots:
 * {@code screenshots/packworld-*.png}; the log's "PACK WORLD" lines give the checks, frame times and tick times.
 */
@Mod(modid = PackShotsMod.MOD_ID, name = "Backport Core pack world shots", version = "1", clientSideOnly = true,
        dependencies = "required-after:backportcore", acceptableRemoteVersions = "*")
public final class PackShotsMod {

    static final String MOD_ID = "backportcore_packshots";

    public PackShotsMod() {
        if (FMLCommonHandler.instance().getSide().isClient() && ClientPackShots.active()) {
            ClientPackShots.register();
        }
    }
}
