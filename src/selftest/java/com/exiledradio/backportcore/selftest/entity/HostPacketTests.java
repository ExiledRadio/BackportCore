package com.exiledradio.backportcore.selftest.entity;

import com.exiledradio.backportcore.asm.Asm;

import com.mojang.authlib.GameProfile;
import io.netty.buffer.Unpooled;
import net.minecraft.network.EnumPacketDirection;
import net.minecraft.network.NetHandlerPlayServer;
import net.minecraft.network.NetworkManager;
import net.minecraft.network.Packet;
import net.minecraft.network.PacketBuffer;
import net.minecraft.network.play.server.SPacketCustomPayload;
import net.minecraft.network.play.server.SPacketHeldItemChange;
import net.minecraft.world.WorldServer;
import net.minecraftforge.common.util.FakePlayer;
import net.minecraftforge.fml.common.network.internal.FMLProxyPacket;
import net.minecraftforge.fml.relauncher.Side;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

import static com.exiledradio.backportcore.selftest.SelfTestRunner.check;
import static com.exiledradio.backportcore.selftest.SelfTestRunner.then;

/** P471: one packet given to the host and to friends stays whole for the friends once the host's game freed its own. */
public final class HostPacketTests {

    private HostPacketTests() {
    }

    public static void schedule() {
        then(1, "packets", HostPacketTests::run);
    }

    /** A player's connection that keeps what it is told to send. */
    private static final class Line extends NetworkManager {
        final boolean local;
        final List<Packet<?>> sent = new ArrayList<>();

        Line(boolean local) {
            super(EnumPacketDirection.SERVERBOUND);
            this.local = local;
        }

        @Override
        public boolean isLocalChannel() {
            return local;
        }

        @Override
        public void sendPacket(Packet<?> packet) {
            sent.add(packet);
        }
    }

    private static NetHandlerPlayServer player(WorldServer world, Line line) {
        return new NetHandlerPlayServer(world.getMinecraftServer(), line,
                new FakePlayer(world, new GameProfile(UUID.randomUUID(), line.local ? "host" : "friend")));
    }

    private static void run(WorldServer world) {
        check("packets: P471 applied", "applied".equals(Asm.state("P471")), "" + Asm.state("P471"));
        Line hostLine = new Line(true), friendLine = new Line(false);
        NetHandlerPlayServer host = player(world, hostLine), friend = player(world, friendLine);

        PacketBuffer data = new PacketBuffer(Unpooled.buffer());
        data.writeInt(471).writeByte(7);
        FMLProxyPacket shared = new FMLProxyPacket(data, "selftest");
        shared.setTarget(Side.CLIENT);
        host.sendPacket(shared);
        friend.sendPacket(shared);
        FMLProxyPacket own = (FMLProxyPacket) hostLine.sent.get(0);
        check("packets: the host gets a packet of its own, same channel and side", own != shared && "selftest".equals(own.channel()) && own.getTarget() == Side.CLIENT, "");
        check("packets: with the same data", own.payload().readableBytes() == 5 && own.payload().readInt() == 471 && own.payload().readByte() == 7, "");
        own.payload().release();
        check("packets: a friend over the network gets the packet itself", friendLine.sent.get(0) == shared, "");
        check("packets: whole after the host's game read and freed its own", shared.payload().refCnt() == 1 && shared.payload().readableBytes() == 5, "count "
                + shared.payload().refCnt() + ", bytes " + shared.payload().readableBytes());
        boolean written;
        try {
            written = shared.toS3FPackets().size() == 1;
        } catch (Exception e) {
            written = false;
        }
        check("packets: and Forge can write it out for the friend", written, "");

        PacketBuffer freed = new PacketBuffer(Unpooled.buffer());
        freed.writeByte(1);
        freed.release();
        FMLProxyPacket gone = new FMLProxyPacket(freed, "selftest");
        host.sendPacket(gone);
        check("packets: a packet the mod freed itself goes on as it is, no crash here", hostLine.sent.get(1) == gone, "");

        PacketBuffer plain = new PacketBuffer(Unpooled.buffer());
        plain.writeInt(12);
        SPacketCustomPayload vanilla = new SPacketCustomPayload("MC|Test", plain);
        host.sendPacket(vanilla);
        friend.sendPacket(vanilla);
        SPacketCustomPayload ownVanilla = (SPacketCustomPayload) hostLine.sent.get(2);
        PacketBuffer out = new PacketBuffer(Unpooled.buffer());
        try {
            ownVanilla.writePacketData(out);
        } catch (java.io.IOException e) {
            out.clear();
        }
        check("packets: the game's own custom packet too", ownVanilla != vanilla && friendLine.sent.get(1) == vanilla, "");
        check("packets: same channel and data, the first untouched", out.isReadable() && "MC|Test".equals(out.readString(20)) && out.readInt() == 12 && plain.readableBytes() == 4, "");

        SPacketHeldItemChange other = new SPacketHeldItemChange(3);
        host.sendPacket(other);
        check("packets: every other packet goes on as it is", hostLine.sent.get(3) == other, "");
    }
}
