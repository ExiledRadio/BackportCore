package com.exiledradio.backportcore.selftest.iconcheck;

import net.minecraftforge.fml.common.FMLCommonHandler;
import net.minecraftforge.fml.common.Mod;

/**
 * Icons, names and placed blocks in a real client with any of the backports' features switched off:
 * {@code gradlew iconCheckJar reobfIconCheckJar -Pselftest=all}, put the jar in the instance's mods beside the
 * backports, create {@code config/backportcore/iconcheck.txt} (first line: the run's label; a line {@code world} also
 * places every backport block in a flat world, looks at it and uses it) and start the game. At the title screen every
 * subtype of every registered item is drawn into a buffer as the hotbar draws it. {@code iconcheck/<label>.txt} in the
 * game folder lists each item with its creative tabs, and each failure; the log's last line is
 * {@code ICONCHECK DONE pass=N fail=M}. It quits when done. {@code tools/iconcheck/iconcheck.py} runs it with every
 * feature on, every feature off, and each one off. Delete the jar afterwards.
 */
@Mod(modid = IconCheckMod.MOD_ID, name = "Backport Core icon check", version = "1", clientSideOnly = true, acceptableRemoteVersions = "*")
public final class IconCheckMod {

    static final String MOD_ID = "backportcore_iconcheck";

    public IconCheckMod() {
        if (FMLCommonHandler.instance().getSide().isClient() && ClientIconCheck.active()) {
            ClientIconCheck.register();
        }
    }
}
