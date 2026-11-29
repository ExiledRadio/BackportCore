package com.exiledradio.backportcore.selftest.trimshots;

import net.minecraftforge.fml.common.FMLCommonHandler;
import net.minecraftforge.fml.common.Mod;

/**
 * Trims on other mods' armor, shot in a real instance: {@code gradlew trimShotsJar reobfTrimShotsJar -Pselftest=all},
 * put the jar in the instance's mods beside Backport Core and a mod with smithing templates (Trails &amp; Tales), list
 * armor sets in {@code config/backportcore/trimshots.txt} (one per line: a label, then the helmet, chestplate,
 * leggings and boots ids) and start the game. It opens a superflat creative world, stands each set trimmed on an
 * armor stand, saves {@code screenshots/trims-*.png} with Trims on Modded Armor off and on, logs each icon's fit and
 * quits. Delete the jar afterwards.
 */
@Mod(modid = TrimShotsMod.MOD_ID, name = "Backport Core trim shots", version = "1", clientSideOnly = true,
        dependencies = "required-after:backportcore", acceptableRemoteVersions = "*")
public final class TrimShotsMod {

    static final String MOD_ID = "backportcore_trimshots";

    public TrimShotsMod() {
        if (FMLCommonHandler.instance().getSide().isClient() && ClientTrimCatalog.active()) {
            ClientTrimCatalog.register();
        } else if (FMLCommonHandler.instance().getSide().isClient() && ClientTrimShots.active()) {
            ClientTrimShots.register();
        }
    }
}
