package com.exiledradio.backportcore.join;

import io.netty.buffer.ByteBuf;
import io.netty.buffer.Unpooled;
import net.minecraft.network.NetHandlerPlayServer;
import net.minecraft.network.Packet;
import net.minecraft.network.PacketBuffer;
import net.minecraft.network.play.server.SPacketCustomPayload;
import net.minecraftforge.fml.common.network.internal.FMLProxyPacket;

import java.io.IOException;

/**
 * Mods' packets in a world that a player hosts from their own game (Open to LAN, Essential). The host's game and the
 * server are one program there, so a packet reaches the host as it is, and whoever handles it frees its data. A mod
 * that gives one packet to every player around an entity ({@code EntityTracker.sendToTracking} with
 * {@code SimpleNetworkWrapper.getPacketFrom}) then has nothing left for the others: they are disconnected with
 * "IllegalReferenceCountException: refCnt: 0". So the host gets a copy, and the packet the others share is never freed
 * under them. Players over the network get the data written out and free nothing.
 */
public final class HostPackets {

    private HostPackets() {
    }

    /** @return what to send this player: a copy of a mod's packet for the host, anything else as it is */
    public static Packet<?> own(NetHandlerPlayServer to, Packet<?> packet) {
        boolean proxy = packet instanceof FMLProxyPacket;
        if (!proxy && (packet == null || packet.getClass() != SPacketCustomPayload.class)) {
            return packet;
        }
        if (to.netManager == null || !to.netManager.isLocalChannel()) {
            return packet;
        }
        return proxy ? copy((FMLProxyPacket) packet) : copy((SPacketCustomPayload) packet);
    }

    /** Forge's own {@code copy()} shares the data, and its count, with the first. */
    private static Packet<?> copy(FMLProxyPacket packet) {
        ByteBuf data = packet.payload();
        if (data == null || data.refCnt() <= 0) {
            return packet; // freed by the mod itself
        }
        FMLProxyPacket own = new FMLProxyPacket(new PacketBuffer(Unpooled.copiedBuffer(data)), packet.channel());
        own.setTarget(packet.getTarget());
        own.setDispatcher(packet.getDispatcher());
        return own;
    }

    /** Written and read again: the methods that name its channel and data are in the client's game only. */
    private static Packet<?> copy(SPacketCustomPayload packet) {
        try {
            PacketBuffer written = new PacketBuffer(Unpooled.buffer());
            packet.writePacketData(written);
            SPacketCustomPayload own = new SPacketCustomPayload();
            own.readPacketData(written);
            return own;
        } catch (IOException | RuntimeException e) {
            return packet; // the game says what is wrong with it, as it did
        }
    }
}
