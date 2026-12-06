package com.exiledradio.backportcore.pose;

import com.exiledradio.backportcore.CoreConfig;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.entity.player.EntityPlayerMP;
import net.minecraftforge.fml.common.FMLCommonHandler;
import net.minecraftforge.fml.common.Loader;
import net.minecraftforge.fml.relauncher.Side;

import java.util.Collections;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Core's own crawling and 1.14 short crouch (1.6.1), for games where no backport brings them: Core's
 * {@code movement.crawling} and {@code movement.shortCrouch} (both on by default) decide while Village &amp; Pillage
 * Backport and Update Aquatic Backport are not installed. With either installed, their own settings decide, as before.
 *
 * <p>Both change the player's box, so the server and the player's own client must agree. The server sends its two
 * switches with Core's swimming switch (pose channel message 1) at login, and only players whose client has Core
 * 1.6.1 or later crawl or crouch by them ({@link PoseRules#appliesTo}). A client follows only what its server said:
 * on a server without them, it keeps 1.12.2's moves.
 */
public final class CoreMoves {

    /** The first Core whose clients read the crawl and crouch switches. */
    static final String SINCE = "1.6.1";

    /** Server: players whose client reads the switches. */
    private static final Set<UUID> CLIENTS = Collections.newSetFromMap(new ConcurrentHashMap<UUID, Boolean>());

    /** Client: what the connected server said; null while not connected, false until it says. */
    private static volatile Boolean serverCrawl;
    private static volatile Boolean serverCrouch;
    /** Client: the connected server takes Core's Crawl key (Core 1.8.0 or later on the server). */
    private static volatile boolean serverCrawlKey;

    /** Core's short crouch, as a pose rule of its own. */
    private static final PoseRules CROUCH = new PoseRules() {
        @Override
        public boolean enabled() {
            return crouch();
        }

        @Override
        public boolean shortCrouch() {
            return true;
        }

        @Override
        public boolean appliesTo(EntityPlayer player) {
            return allowed(player);
        }
    };

    private CoreMoves() {
    }

    /** From Backport Core's pre-init, after swimming. */
    public static void init() {
        Crawling.init();
        Poses.register(CROUCH);
    }

    /** @return true if no backport that brings crawling is installed, so Core's {@code movement.crawling} decides */
    static boolean crawlByCore() {
        return !Loader.isModLoaded("villagerbackport") && !Loader.isModLoaded("updateaquaticbackport");
    }

    /** @return true if no backport that brings the short crouch is installed, so Core's switch decides */
    static boolean crouchByCore() {
        return !Loader.isModLoaded("villagerbackport");
    }

    /** @return Core's crawling: deciding and on (the server's, on a client) */
    static boolean crawl() {
        return crawlByCore() && value(CoreConfig.movement.crawling, serverCrawl);
    }

    /** @return Core's short crouch: deciding and on (the server's, on a client) */
    static boolean crouch() {
        return crouchByCore() && value(CoreConfig.movement.shortCrouch, serverCrouch);
    }

    private static boolean value(boolean config, Boolean server) {
        if (FMLCommonHandler.instance().getEffectiveSide() == Side.CLIENT) {
            return server != null && server;
        }
        return config;
    }

    /** @return true if this player moves by Core's switches: always on a client, on a server only with Core 1.6.1+ */
    static boolean allowed(EntityPlayer player) {
        return player.world.isRemote || CLIENTS.contains(player.getUniqueID());
    }

    /** Server: this player's client reads the switches and was sent them. */
    public static void markClient(EntityPlayerMP player) {
        CLIENTS.add(player.getUniqueID());
    }

    /** Server: the player left. */
    public static void forgetClient(EntityPlayer player) {
        CLIENTS.remove(player.getUniqueID());
    }

    /** Client: the server's switches, or null for both when not connected. */
    public static void receivedServerSwitches(Boolean crawl, Boolean crouch) {
        serverCrawl = crawl;
        serverCrouch = crouch;
        serverCrawlKey = false;
    }

    /** Client: whether the server takes the Crawl key, sent after the switches (1.8.0). */
    public static void receivedCrawlKey(boolean takes) {
        serverCrawlKey = takes;
    }

    /** @return true if the client may send the Crawl key: the connected server reads it (pose channel message 2) */
    public static boolean serverTakesCrawlKey() {
        return serverCrawlKey;
    }
}
