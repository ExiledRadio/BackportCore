package com.exiledradio.backportcore.selftest.packfx;

import com.exiledradio.backportcore.selftest.client.ClientPackFxTests;

import net.minecraft.client.Minecraft;
import net.minecraft.util.MouseHelper;
import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.fml.common.FMLCommonHandler;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.fml.common.eventhandler.SubscribeEvent;
import net.minecraftforge.fml.common.gameevent.TickEvent;

/**
 * {@link ClientPackFxTests} beside a release jar: {@code gradlew packFxJar reobfPackFxJar -Pselftest=all}, put the jar in the
 * instance's mods and set BACKPORTCORE_PACKFX ({@code versions}: packs of every version, tools/shaders/version_packs.py).
 */
@Mod(modid = PackFxMod.MOD_ID, name = "Backport Core pack effects check", version = "1", clientSideOnly = true,
        dependencies = "required-after:backportcore", acceptableRemoteVersions = "*")
public final class PackFxMod {

    static final String MOD_ID = "backportcore_packfx";

    public PackFxMod() {
        if (FMLCommonHandler.instance().getSide().isClient() && ClientPackFxTests.active()) {
            ClientPackFxTests.register();
            MinecraftForge.EVENT_BUS.register(this);
        }
    }

    /** The mouse is left alone. */
    @SubscribeEvent
    public void still(TickEvent.ClientTickEvent event) {
        if (!(Minecraft.getMinecraft().mouseHelper instanceof Still)) {
            Minecraft.getMinecraft().mouseHelper = new Still();
        }
    }

    private static final class Still extends MouseHelper {
        @Override
        public void grabMouseCursor() {
        }

        @Override
        public void ungrabMouseCursor() {
        }

        @Override
        public void mouseXYChange() {
        }
    }
}
