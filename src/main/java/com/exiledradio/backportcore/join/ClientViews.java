package com.exiledradio.backportcore.join;

import com.exiledradio.backportcore.BackportCore;
import com.exiledradio.backportcore.datapack.WorldPackSync;

import io.netty.channel.Channel;
import io.netty.channel.ChannelHandlerContext;
import net.minecraft.network.NetHandlerPlayServer;
import net.minecraft.util.ResourceLocation;
import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.fml.common.eventhandler.EventPriority;
import net.minecraftforge.fml.common.eventhandler.SubscribeEvent;
import net.minecraftforge.fml.common.network.FMLNetworkEvent;
import net.minecraftforge.fml.common.network.handshake.NetworkDispatcher;
import net.minecraftforge.registries.ForgeRegistry;

import javax.annotation.Nullable;
import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;
import java.util.TreeSet;

/**
 * Lets players join without Core, or with a Core older than data pack support, while the world's packs add enchantments
 * and blocks: what such a client lacks is kept out of Forge's handshake, and everything sent to it is exchanged for the
 * nearest thing it knows ({@link ClientView}, {@link JoinConnection}). A client with this Core is not touched: it gets
 * the pack entries themselves ({@link WorldPackSync}).
 *
 * @since 1.9.0
 */
public final class ClientViews {

    private static final Map<String, ClientView> VIEWS = new HashMap<String, ClientView>();

    private ClientViews() {
    }

    /** Core's pre-init. */
    public static void init() {
        MinecraftForge.EVENT_BUS.register(new Events());
    }

    /** The world, its packs or its registries are others now. */
    public static synchronized void clear() {
        VIEWS.clear();
    }

    /**
     * @param mods the client's mods and versions, or null for a client without Forge
     * @return what it is shown, or null when it knows all that Core adds
     */
    @Nullable
    public static synchronized ClientView of(@Nullable Map<String, String> mods) {
        ClientView.Kind kind;
        Set<String> absent = Collections.emptySet();
        if (mods == null || mods.isEmpty()) {
            kind = ClientView.Kind.VANILLA;
        } else if (!mods.containsKey(BackportCore.MOD_ID)) {
            kind = ClientView.Kind.FORGE;
            absent = ClientView.absent(mods);
        } else if (!WorldPackSync.readsSince(mods.get(BackportCore.MOD_ID))) {
            kind = ClientView.Kind.OLD_CORE;
        } else {
            return null;
        }
        String key = kind + " " + new TreeSet<String>(absent);
        ClientView view = VIEWS.get(key);
        if (view == null) {
            long start = System.nanoTime();
            view = new ClientView(kind, absent);
            VIEWS.put(key, view);
            BackportCore.LOGGER.info("Players {} see the nearest vanilla things in place of {} (worked out in {} ms)",
                    kind == ClientView.Kind.VANILLA ? "without Forge" : kind == ClientView.Kind.FORGE ? "without Backport Core"
                    : "with a Backport Core before 1.9.0",
                    view.summary(), (System.nanoTime() - start) / 1000000L);
        }
        return view;
    }

    /**
     * Patch P203: Forge's registries as it is about to send them to a joining client, without what that client lacks.
     * Forge refuses a client that lacks one it is told of.
     */
    public static Map<ResourceLocation, ForgeRegistry.Snapshot> handshake(Map<ResourceLocation, ForgeRegistry.Snapshot> all, ChannelHandlerContext ctx) {
        try {
            NetworkDispatcher dispatcher = ctx.channel().attr(NetworkDispatcher.FML_DISPATCHER).get();
            Map<String, String> mods = dispatcher == null ? null : dispatcher.getModList();
            ClientView view = mods == null || mods.isEmpty() ? null : of(new HashMap<String, String>(mods));
            return view == null ? all : view.handshake(all);
        } catch (RuntimeException e) {
            BackportCore.LOGGER.error("Could not fit the registries to a joining client.", e);
            return all;
        }
    }

    /** Puts the translation on a connection whose client needs one. */
    static void attach(NetHandlerPlayServer net) {
        Channel channel = net.getNetworkManager().channel();
        NetworkDispatcher dispatcher = NetworkDispatcher.get(net.getNetworkManager());
        Map<String, String> mods = dispatcher == null || dispatcher.getConnectionType() == NetworkDispatcher.ConnectionType.VANILLA ? null
                : dispatcher.getModList();
        ClientView view = of(mods);
        if (view != null && channel.pipeline().get(JoinConnection.NAME) == null && channel.pipeline().get("encoder") != null) {
            channel.pipeline().addAfter("encoder", JoinConnection.NAME, new JoinConnection(view, net));
        }
    }

    /** @return what this player's client is shown, or null when it knows everything */
    @Nullable
    public static ClientView of(NetHandlerPlayServer net) {
        Channel channel = net.getNetworkManager() == null ? null : net.getNetworkManager().channel();
        JoinConnection c = channel == null ? null : (JoinConnection) channel.pipeline().get(JoinConnection.NAME);
        return c == null ? null : c.view();
    }

    /** Forge calls it right before the first packet of the game. */
    public static final class Events {
        @SubscribeEvent(priority = EventPriority.HIGHEST)
        public void onConnect(FMLNetworkEvent.ServerConnectionFromClientEvent event) {
            if (!event.isLocal() && event.getHandler() instanceof NetHandlerPlayServer) {
                attach((NetHandlerPlayServer) event.getHandler());
            }
        }
    }

    /** For the self-test. */
    static Set<String> keys() {
        synchronized (ClientViews.class) {
            return new HashSet<String>(VIEWS.keySet());
        }
    }
}
