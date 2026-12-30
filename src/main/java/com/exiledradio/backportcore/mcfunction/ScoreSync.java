package com.exiledradio.backportcore.mcfunction;

import com.exiledradio.backportcore.mcfunction.cmd.ScoreCommands;

import io.netty.buffer.ByteBuf;
import net.minecraft.entity.player.EntityPlayerMP;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.server.MinecraftServer;
import net.minecraftforge.fml.common.eventhandler.SubscribeEvent;
import net.minecraftforge.fml.common.gameevent.PlayerEvent;
import net.minecraftforge.fml.common.network.ByteBufUtils;
import net.minecraftforge.fml.common.network.NetworkRegistry;
import net.minecraftforge.fml.common.network.simpleimpl.IMessage;
import net.minecraftforge.fml.common.network.simpleimpl.IMessageHandler;
import net.minecraftforge.fml.common.network.simpleimpl.MessageContext;
import net.minecraftforge.fml.common.network.simpleimpl.SimpleNetworkWrapper;
import net.minecraftforge.fml.relauncher.Side;

/**
 * Sends today's score extras (number formats, score display names; {@link ScoreCommands.Extras}) to clients with Core
 * 1.9.0+, which draw them in the sidebar, the tab list and below names (patch P165). Clients without Core draw plain
 * numbers, as before. The whole set goes on login and once a tick after a change: it is small.
 *
 * @since 1.9.0
 */
public final class ScoreSync {

    public static final String CHANNEL = "backportcore_sb";

    private static SimpleNetworkWrapper channel;
    private static boolean changed;

    /** What the server last sent, on a client (objective stand-in names as keys). */
    private static volatile NBTTagCompound client = new NBTTagCompound();

    private ScoreSync() {
    }

    static void init() {
        channel = NetworkRegistry.INSTANCE.newSimpleChannel(CHANNEL);
        channel.registerMessage(Packet.Handler.class, Packet.class, 0, Side.CLIENT);
    }

    /** The extras changed: send them at the end of this tick. */
    public static void changed() {
        changed = true;
    }

    static void flush(MinecraftServer server) {
        if (!changed || channel == null) {
            return;
        }
        changed = false;
        channel.sendToAll(new Packet(ScoreCommands.Extras.snapshot(server)));
    }

    static void serverStopped() {
        changed = false;
    }

    /** Sends the extras to a player who joins. */
    public static final class Events {
        @SubscribeEvent
        public void login(PlayerEvent.PlayerLoggedInEvent event) {
            if (channel != null && event.player instanceof EntityPlayerMP && ModernFunctions.on()) {
                channel.sendTo(new Packet(ScoreCommands.Extras.snapshot(((EntityPlayerMP) event.player).server)), (EntityPlayerMP) event.player);
            }
        }
    }

    public static final class Packet implements IMessage {
        NBTTagCompound data;

        public Packet() {
        }

        Packet(NBTTagCompound data) {
            this.data = data;
        }

        @Override
        public void fromBytes(ByteBuf buf) {
            data = ByteBufUtils.readTag(buf);
        }

        @Override
        public void toBytes(ByteBuf buf) {
            ByteBufUtils.writeTag(buf, data);
        }

        public static final class Handler implements IMessageHandler<Packet, IMessage> {
            @Override
            public IMessage onMessage(Packet message, MessageContext ctx) {
                client = message.data == null ? new NBTTagCompound() : message.data;
                return null;
            }
        }
    }

    public static NBTTagCompound client() {
        return client;
    }
}
