package com.exiledradio.backportcore.selftest.holdshots;

import net.minecraftforge.fml.common.FMLCommonHandler;
import net.minecraftforge.fml.common.Mod;

/**
 * First-person held-item shots in a real instance (Item My Hold - Reforged compat):
 * {@code gradlew holdShotsJar reobfHoldShotsJar -Pselftest=all}, put the jar in the instance's mods beside the
 * backports, create {@code config/backportcore/holdshots.txt} (first line: the shots' label; further lines, if any:
 * the item ids to shoot, otherwise every unstackable backport item plus a few vanilla references) and start the
 * game. It opens a creative flat world with a stone floor and a pool, and for each item saves
 * {@code screenshots/hold-<label>-<item>-<stand|use|swim>.png}: held still, held while the use key is down, and
 * swimming under water. The log's "HOLD SHOT" lines name the shots and the order of the hand-render listeners. It
 * quits when done. Delete the jar afterwards.
 */
@Mod(modid = HoldShotsMod.MOD_ID, name = "Backport Core hold shots", version = "1", clientSideOnly = true, acceptableRemoteVersions = "*")
public final class HoldShotsMod {

    static final String MOD_ID = "backportcore_holdshots";

    public HoldShotsMod() {
        if (FMLCommonHandler.instance().getSide().isClient() && ClientHoldShots.active()) {
            ClientHoldShots.register();
        }
    }
}
