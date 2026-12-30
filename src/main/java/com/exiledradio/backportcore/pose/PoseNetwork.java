package com.exiledradio.backportcore.pose;

import com.exiledradio.backportcore.BackportCore;
import com.exiledradio.backportcore.CoreConfig;
import com.exiledradio.backportcore.pose.client.PoseClient;

import io.netty.buffer.ByteBuf;

import net.minecraft.network.NetworkManager;
import net.minecraftforge.common.util.FakePlayer;
import net.minecraftforge.fml.common.network.handshake.NetworkDispatcher;
import net.minecraftforge.fml.common.versioning.DefaultArtifactVersion;

import java.util.Map;

import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.entity.player.EntityPlayerMP;
import net.minecraftforge.fml.common.network.NetworkRegistry;
import net.minecraftforge.fml.common.network.simpleimpl.IMessage;
import net.minecraftforge.fml.common.network.simpleimpl.IMessageHandler;
import net.minecraftforge.fml.common.network.simpleimpl.MessageContext;
import net.minecraftforge.fml.common.network.simpleimpl.SimpleNetworkWrapper;
import net.minecraftforge.fml.relauncher.Side;

/**
 * Backport Core's network channel, used only by the pose engine: the server tells the players who can see a
 * player when that player's pose changes (1.14 syncs its pose as entity data). A client works out its own
 * player's pose itself, as 1.14's does, so nothing is sent to the player whose pose it is. Since 1.6.0 it also
 * carries Core's own swimming switch (message 1), only to clients with 1.6.1 or later.
 *
 * <p>Nothing is sent while the engine is inactive. A backport that turns poses on requires itself on both
 * sides, so a client that gets these always has the library.
 */
public final class PoseNetwork {

    public static final String CHANNEL = "backportcore";

    private static SimpleNetworkWrapper channel;

    private PoseNetwork() {
    }

    public static void init() {
        channel = NetworkRegistry.INSTANCE.newSimpleChannel(CHANNEL);
        channel.registerMessage(PosePacket.Handler.class, PosePacket.class, 0, Side.CLIENT);
        channel.registerMessage(SwimSwitchPacket.Handler.class, SwimSwitchPacket.class, 1, Side.CLIENT);
        channel.registerMessage(CrawlKeyPacket.Handler.class, CrawlKeyPacket.class, 2, Side.SERVER);
    }

    /** The first version whose clients read {@link SwimSwitchPacket}; an older one has no message 1 on this channel. */
    static final String SWIM_SWITCH_SINCE = "1.6.1";

    /**
     * Server: Core's {@code movement.swimming} to a player, at login or when it changes, if their client has this
     * library new enough to read it (then they may swim by it, see {@link Swimming}).
     */
    static void sendSwimSwitch(EntityPlayerMP player) {
        if (channel == null || player instanceof FakePlayer || player.connection == null
                || player.connection.getNetworkManager() == null || player.connection.getNetworkManager().channel() == null) {
            return;
        }
        if (!clientReadsSwimSwitch(player)) {
            return;
        }
        Swimming.markCoreClient(player);
        if (clientReadsMoves(player)) {
            CoreMoves.markClient(player);
        }
        channel.sendTo(new SwimSwitchPacket(CoreConfig.movement.swimming, CoreConfig.movement.crawling,
                CoreConfig.movement.shortCrouch), player);
    }

    /** @return true if the player's client has Backport Core 1.6.1 or later (a local game's client always does) */
    static boolean clientReadsSwimSwitch(EntityPlayerMP player) {
        NetworkManager manager = player.connection.getNetworkManager();
        if (manager.isLocalChannel()) {
            return true;
        }
        NetworkDispatcher dispatcher = NetworkDispatcher.get(manager);
        Map<String, String> mods = dispatcher == null ? null : dispatcher.getModList();
        return readsSwimSwitch(mods == null ? null : mods.get(BackportCore.MOD_ID));
    }

    /** @return true if the player's client has Backport Core 1.6.1 or later (crawl and crouch switches) */
    static boolean clientReadsMoves(EntityPlayerMP player) {
        NetworkManager manager = player.connection.getNetworkManager();
        if (manager.isLocalChannel()) {
            return true;
        }
        NetworkDispatcher dispatcher = NetworkDispatcher.get(manager);
        Map<String, String> mods = dispatcher == null ? null : dispatcher.getModList();
        return readsSince(mods == null ? null : mods.get(BackportCore.MOD_ID), CoreMoves.SINCE);
    }

    /** @return true if a client with this Core version is at least {@code since}, or a dev build; false for none */
    static boolean readsSince(String version, String since) {
        if (version == null || version.isEmpty()) {
            return false;
        }
        if (!Character.isDigit(version.charAt(0))) {
            return true;
        }
        return new DefaultArtifactVersion(version).compareTo(new DefaultArtifactVersion(since)) >= 0;
    }

    /**
     * @return true if a client with this Backport Core version reads the swim switch: 1.6.1 or later, or a version that
     * does not start with a number (a dev build); false for none
     */
    public static boolean readsSwimSwitch(String version) {
        if (version == null || version.isEmpty()) {
            return false;
        }
        if (!Character.isDigit(version.charAt(0))) {
            return true;
        }
        return new DefaultArtifactVersion(version).compareTo(new DefaultArtifactVersion(SWIM_SWITCH_SINCE)) >= 0;
    }

    /**
     * Client: the Crawl key went down or up (1.8.0). Only to a server that said it takes it
     * ({@link SwimSwitchPacket#crawlKey}): an older server has no message 2 on this channel.
     */
    public static void sendCrawlKey(boolean down) {
        if (channel != null && CoreMoves.serverTakesCrawlKey()) {
            channel.sendToServer(new CrawlKeyPacket(down));
        }
    }

    static void sendToTrackers(EntityPlayer player, Pose pose) {
        if (channel != null) {
            channel.sendToAllTracking(new PosePacket(player.getEntityId(), pose), player);
        }
    }

    static void sendTo(EntityPlayerMP to, EntityPlayer whose, Pose pose) {
        if (channel != null) {
            channel.sendTo(new PosePacket(whose.getEntityId(), pose), to);
        }
    }

    /**
     * Server to client: Core's {@code movement.swimming}, then (1.6.1) {@code movement.crawling} and
     * {@code movement.shortCrouch}, one byte each, which the client follows while connected. A 1.6.0 client reads the
     * first and ignores the rest; from a 1.6.0 server the last two are missing and count as off.
     */
    public static final class SwimSwitchPacket implements IMessage {

        boolean on;
        boolean crawl;
        boolean crouch;
        /** 1.8.0: the server takes the Crawl key (message 2). Always true when sent; missing from older servers. */
        boolean crawlKey = true;

        public SwimSwitchPacket() {
        }

        public SwimSwitchPacket(boolean on) {
            this(on, false, false);
        }

        public SwimSwitchPacket(boolean on, boolean crawl, boolean crouch) {
            this.on = on;
            this.crawl = crawl;
            this.crouch = crouch;
        }

        @Override
        public void fromBytes(ByteBuf buf) {
            this.on = buf.readBoolean();
            this.crawl = buf.isReadable() && buf.readBoolean();
            this.crouch = buf.isReadable() && buf.readBoolean();
            this.crawlKey = buf.isReadable() && buf.readBoolean();
        }

        @Override
        public void toBytes(ByteBuf buf) {
            buf.writeBoolean(this.on);
            buf.writeBoolean(this.crawl);
            buf.writeBoolean(this.crouch);
            buf.writeBoolean(this.crawlKey);
        }

        public boolean on() {
            return this.on;
        }

        public boolean crawl() {
            return this.crawl;
        }

        public boolean crouch() {
            return this.crouch;
        }

        public static final class Handler implements IMessageHandler<SwimSwitchPacket, IMessage> {
            @Override
            public IMessage onMessage(SwimSwitchPacket message, MessageContext ctx) {
                Swimming.receivedServerSwitch(message.on);
                CoreMoves.receivedServerSwitches(message.crawl, message.crouch);
                CoreMoves.receivedCrawlKey(message.crawlKey);
                return null;
            }
        }
    }

    /** Client to server (1.8.0): the player's Crawl key is down (or toggled on) or not, one byte. */
    public static final class CrawlKeyPacket implements IMessage {

        boolean down;

        public CrawlKeyPacket() {
        }

        public CrawlKeyPacket(boolean down) {
            this.down = down;
        }

        @Override
        public void fromBytes(ByteBuf buf) {
            this.down = buf.readBoolean();
        }

        @Override
        public void toBytes(ByteBuf buf) {
            buf.writeBoolean(this.down);
        }

        public static final class Handler implements IMessageHandler<CrawlKeyPacket, IMessage> {
            @Override
            public IMessage onMessage(CrawlKeyPacket message, MessageContext ctx) {
                EntityPlayerMP player = ctx.getServerHandler().player;
                boolean down = message.down;
                player.getServerWorld().addScheduledTask(() -> Poses.setCrawlKey(player, down));
                return null;
            }
        }
    }

    /** Server to client: a player's pose (entity id, then the pose's ordinal as a byte). */
    public static final class PosePacket implements IMessage {

        int entityId;
        Pose pose = Pose.STANDING;

        public PosePacket() {
        }

        public PosePacket(int entityId, Pose pose) {
            this.entityId = entityId;
            this.pose = pose;
        }

        @Override
        public void fromBytes(ByteBuf buf) {
            this.entityId = buf.readInt();
            this.pose = Pose.byId(buf.readByte());
        }

        @Override
        public void toBytes(ByteBuf buf) {
            buf.writeInt(this.entityId);
            buf.writeByte(this.pose.ordinal());
        }

        public int entityId() {
            return this.entityId;
        }

        public Pose pose() {
            return this.pose;
        }

        /** Names no client type; the client work is reached through a call that names none either. */
        public static final class Handler implements IMessageHandler<PosePacket, IMessage> {
            @Override
            public IMessage onMessage(PosePacket message, MessageContext ctx) {
                PoseClient.receive(message.entityId, message.pose.ordinal());
                return null;
            }
        }
    }
}
