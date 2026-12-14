package com.exiledradio.backportcore.selftest.packfx;

import com.exiledradio.backportcore.selftest.ClientPackFxTests;

import net.minecraftforge.fml.common.FMLCommonHandler;
import net.minecraftforge.fml.common.Mod;

/**
 * {@link ClientPackFxTests} beside a release jar: {@code gradlew packFxJar reobfPackFxJar -Pselftest=all}, put the jar in the
 * instance's mods and set BACKPORTCORE_PACKFX ({@code fetch} times the frames while vanilla's shader files are on their way).
 */
@Mod(modid = PackFxMod.MOD_ID, name = "Backport Core pack effects check", version = "1", clientSideOnly = true,
        dependencies = "required-after:backportcore", acceptableRemoteVersions = "*")
public final class PackFxMod {

    static final String MOD_ID = "backportcore_packfx";

    public PackFxMod() {
        if (FMLCommonHandler.instance().getSide().isClient() && ClientPackFxTests.active()) {
            ClientPackFxTests.register();
        }
    }
}
