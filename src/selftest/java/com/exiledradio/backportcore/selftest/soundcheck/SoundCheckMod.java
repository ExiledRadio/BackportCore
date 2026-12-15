package com.exiledradio.backportcore.selftest.soundcheck;

import com.exiledradio.backportcore.CoreConfig;

import net.minecraft.server.MinecraftServer;
import net.minecraft.util.ResourceLocation;
import net.minecraft.util.SoundEvent;
import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.event.RegistryEvent;
import net.minecraftforge.fml.client.event.ConfigChangedEvent;
import net.minecraftforge.fml.common.FMLCommonHandler;
import net.minecraftforge.fml.common.Loader;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.fml.common.eventhandler.SubscribeEvent;
import net.minecraftforge.fml.common.gameevent.TickEvent;

import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;

/**
 * Vanilla's sounds as the installed backports change them ({@code sound.ModernSounds}), beside release jars: {@code gradlew
 * soundCheckJar reobfSoundCheckJar -Pselftest=all}, put the jar in a server's or client's mods. It checks only what the
 * installed mods should change, so it runs with one backport or all of them. A dedicated server runs {@link ServerSounds}
 * and stops; a client opens a world, runs {@link ServerSounds} in it and {@link ClientSounds} after, and quits.
 * {@code SOUNDCHECK DONE} in the log.
 */
@Mod(modid = SoundCheckMod.MOD_ID, name = "Backport Core sound check", version = "1", dependencies = "required-after:backportcore;after:*",
        acceptableRemoteVersions = "*")
@Mod.EventBusSubscriber(modid = SoundCheckMod.MOD_ID)
public final class SoundCheckMod {

    static final String MOD_ID = "backportcore_soundcheck";
    static final Logger LOG = LogManager.getLogger("SOUNDCHECK");

    static int pass;
    static int fail;
    private static int serverTicks;

    /** The backports by the owners' names in expected.json. */
    static boolean has(String owner) {
        return Loader.isModLoaded(modId(owner));
    }

    static String modId(String owner) {
        switch (owner) {
            case "ua": return "updateaquaticbackport";
            case "vp": return "villagerbackport";
            case "bb": return "buzzybeesbackport";
            case "nu": return "netherupdatebackport";
            case "cc": return "cavesandcliffsbackport";
            case "tt": return "trailsandtalesbackport";
            case "tr": return "trickytrialsbackport";
            case "gd": return "gamedropsbackport";
            default: throw new IllegalArgumentException(owner);
        }
    }

    public SoundCheckMod() {
        if (FMLCommonHandler.instance().getSide().isClient() && !net.minecraftforge.fml.common.Loader.isModLoaded("backportcore_selftest")) {
            try {
                Class.forName("com.exiledradio.backportcore.selftest.soundcheck.ClientSounds").getMethod("register").invoke(null);
            } catch (ReflectiveOperationException e) {
                throw new IllegalStateException(e);
            }
        }
    }

    static void check(String what, boolean ok, Object detail) {
        if (ok) {
            pass++;
        } else {
            fail++;
        }
        LOG.info("SOUNDCHECK {} {} ({})", ok ? "PASS" : "FAIL", what, detail);
    }

    static void done(String where) {
        LOG.info("SOUNDCHECK DONE {}: {} pass, {} fail", where, pass, fail);
    }

    /** The switch, as the settings screen sets it. */
    static void sounds(boolean on) {
        CoreConfig.lookAndFeel.sounds = on;
        MinecraftForge.EVENT_BUS.post(new ConfigChangedEvent.PostConfigChangedEvent("backportcore", null, true, false));
    }

    /** Another mod's event that plays one of vanilla's quieter files: it must stay as it is. */
    @SubscribeEvent
    public static void registerSounds(RegistryEvent.Register<SoundEvent> event) {
        if (net.minecraftforge.fml.common.Loader.isModLoaded("backportcore_selftest")) {
            return; // dev self-test run: an extra sound would show up in the join checks
        }
        ResourceLocation id = new ResourceLocation(MOD_ID, "grass");
        event.getRegistry().register(new SoundEvent(id).setRegistryName(id));
    }

    @SubscribeEvent
    public static void serverTick(TickEvent.ServerTickEvent event) {
        MinecraftServer server = FMLCommonHandler.instance().getMinecraftServerInstance();
        // In a dev run the whole self-test source set is loaded: the main suite runs and stops the server, not this.
        if (net.minecraftforge.fml.common.Loader.isModLoaded("backportcore_selftest")) {
            return;
        }
        if (event.phase != TickEvent.Phase.END || server == null || !server.isDedicatedServer() || ++serverTicks != 60) {
            return;
        }
        ServerSounds.run(server);
        done("server");
        server.initiateShutdown();
    }
}
