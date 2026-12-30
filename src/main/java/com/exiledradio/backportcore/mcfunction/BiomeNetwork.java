package com.exiledradio.backportcore.mcfunction;

import com.exiledradio.backportcore.join.ClientViews;
import com.exiledradio.backportcore.mcfunction.client.BiomeClient;
import com.exiledradio.backportcore.worldgen.pack.host.Chunk112;

import io.netty.buffer.ByteBuf;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.entity.player.EntityPlayerMP;
import net.minecraft.server.management.PlayerChunkMap;
import net.minecraft.world.WorldServer;
import net.minecraft.world.chunk.Chunk;
import net.minecraftforge.fml.common.network.NetworkRegistry;
import net.minecraftforge.fml.common.network.simpleimpl.IMessage;
import net.minecraftforge.fml.common.network.simpleimpl.IMessageHandler;
import net.minecraftforge.fml.common.network.simpleimpl.MessageContext;
import net.minecraftforge.fml.common.network.simpleimpl.SimpleNetworkWrapper;
import net.minecraftforge.fml.relauncher.Side;

/**
 * 1.19.4's {@code ClientboundChunksBiomesPacket}: a chunk's biomes alone, after {@code /fillbiome}. 1.12.2 only sends
 * biomes with a whole chunk, and a whole chunk makes the client start that chunk again: what other mods keep in it (the
 * water in waterlogged blocks, with Fluidlogged API) was lost until it was next loaded.
 *
 * @since 1.9.0
 */
public final class BiomeNetwork {

    public static final String CHANNEL = "backportcore_biomes";

    private static SimpleNetworkWrapper channel;

    private BiomeNetwork() {
    }

    public static void init() {
        channel = NetworkRegistry.INSTANCE.newSimpleChannel(CHANNEL);
        channel.registerMessage(Biomes.Handler.class, Biomes.class, 0, Side.CLIENT);
    }

    /** To every player who has the chunk. */
    public static void send(WorldServer world, Chunk chunk) {
        if (!world.getMinecraftServer().isCallingFromMinecraftThread()) {
            // A chunk generated on another thread (Multi-Core's worldgen thread): FML's packet channel, the player list
            // and the player chunk map are the server thread's, so it sends this at its next tick.
            world.addScheduledTask(() -> send(world, chunk));
            return;
        }
        PlayerChunkMap map = world.getPlayerChunkMap();
        for (EntityPlayer p : world.playerEntities) {
            if (p instanceof EntityPlayerMP && ((EntityPlayerMP) p).connection != null && map.isPlayerWatchingChunk((EntityPlayerMP) p, chunk.x, chunk.z)) {
                channel.sendTo(new Biomes(chunk.x, chunk.z, Chunk112.ids(chunk)), (EntityPlayerMP) p);
            }
        }
    }

    /** To one who was just sent the chunk. A client that lacks packs' biomes has its nearest in the chunk's bytes. */
    public static void send(EntityPlayerMP player, Chunk chunk) {
        if (channel != null && player.connection != null && ClientViews.of(player.connection) == null) {
            channel.sendTo(new Biomes(chunk.x, chunk.z, Chunk112.ids(chunk)), player);
        }
    }

    public static final class Biomes implements IMessage {

        public int x;
        public int z;
        /** Their numbers; those past 255 (Roughly Enough IDs) follow the bytes older clients read. */
        public int[] biomes = new int[0];

        public Biomes() {
        }

        public Biomes(int x, int z, int[] biomes) {
            this.x = x;
            this.z = z;
            this.biomes = biomes;
        }

        @Override
        public void fromBytes(ByteBuf buf) {
            x = buf.readInt();
            z = buf.readInt();
            biomes = new int[Math.min(256, buf.readableBytes())];
            for (int i = 0; i < biomes.length; i++) {
                biomes[i] = buf.readUnsignedByte();
            }
            for (int i = 0; i < biomes.length && buf.readableBytes() > 0; i++) {
                biomes[i] |= buf.readUnsignedByte() << 8;
            }
        }

        @Override
        public void toBytes(ByteBuf buf) {
            buf.writeInt(x);
            buf.writeInt(z);
            boolean wide = false;
            for (int b : biomes) {
                buf.writeByte(b);
                wide |= b > 255;
            }
            if (wide) {
                for (int b : biomes) {
                    buf.writeByte(b >> 8);
                }
            }
        }

        public static final class Handler implements IMessageHandler<Biomes, IMessage> {
            @Override
            public IMessage onMessage(Biomes message, MessageContext ctx) {
                BiomeClient.receive(message);
                return null;
            }
        }
    }
}
