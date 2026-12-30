package com.exiledradio.backportcore.waterlog.builtin;

import io.netty.buffer.ByteBuf;
import net.minecraft.block.Block;
import net.minecraft.block.state.IBlockState;
import net.minecraft.entity.player.EntityPlayerMP;
import net.minecraft.server.MinecraftServer;
import net.minecraft.util.math.BlockPos;
import net.minecraft.world.chunk.Chunk;
import net.minecraftforge.common.util.FakePlayer;
import net.minecraftforge.fml.common.FMLCommonHandler;
import net.minecraftforge.fml.common.network.NetworkRegistry;
import net.minecraftforge.fml.common.network.simpleimpl.IMessage;
import net.minecraftforge.fml.common.network.simpleimpl.IMessageHandler;
import net.minecraftforge.fml.common.network.simpleimpl.MessageContext;
import net.minecraftforge.fml.common.network.simpleimpl.SimpleNetworkWrapper;
import net.minecraftforge.fml.relauncher.Side;

import java.util.HashMap;
import java.util.Map;

import javax.annotation.Nullable;

/**
 * The messages for kept liquids other than a water source, and for the server's settings about them. They have their own
 * channel: a client with a Core from before 1.9.6 never gets a message it cannot read, and just sees those blocks dry.
 */
public final class LiquidNetwork {

    public static final String CHANNEL = "backportcore_liquid";

    /** The most positions a chunk message can name: every block of the chunk. */
    private static final int MOST = 16 * 16 * (ChunkWater.MAX_Y - ChunkWater.MIN_Y);

    private static SimpleNetworkWrapper channel;

    private LiquidNetwork() {
    }

    static synchronized void init() {
        if (channel == null) {
            channel = NetworkRegistry.INSTANCE.newSimpleChannel(CHANNEL);
            channel.registerMessage(new WaterNetwork.Handler(), ChunkLiquids.class, 0, Side.CLIENT);
            channel.registerMessage(new WaterNetwork.Handler(), Change.class, 1, Side.CLIENT);
            channel.registerMessage(new SettingsHandler(), Settings.class, 2, Side.CLIENT);
        }
    }

    static void sendSettings(EntityPlayerMP player) {
        channel.sendTo(new Settings(LiquidSettings.own()), player);
    }

    static void sendSettingsToAll() {
        MinecraftServer server = FMLCommonHandler.instance().getMinecraftServerInstance();
        if (channel == null || server == null) {
            return;
        }
        server.addScheduledTask(() -> {
            for (EntityPlayerMP player : server.getPlayerList().getPlayers()) {
                if (player.connection != null && !(player instanceof FakePlayer)) {
                    sendSettings(player);
                }
            }
        });
    }

    static void send(EntityPlayerMP player, BlockPos pos, IBlockState liquid) {
        channel.sendTo(new Change(pos, liquid), player);
    }

    static void sendChunk(EntityPlayerMP player, Chunk chunk, ChunkWater store) {
        channel.sendTo(new ChunkLiquids(chunk.x, chunk.z, store.liquids()), player);
    }

    /** @return the liquid of a sent block state id, or null for one that is no liquid here */
    @Nullable
    private static IBlockState liquid(int id) {
        return LiquidStates.of(Block.getStateById(id));
    }

    /** One chunk's liquids other than water sources. */
    public static final class ChunkLiquids implements IMessage {
        public int chunkX;
        public int chunkZ;
        private Map<BlockPos, IBlockState> liquids = new HashMap<BlockPos, IBlockState>();

        public ChunkLiquids() {
        }

        ChunkLiquids(int chunkX, int chunkZ, Map<BlockPos, IBlockState> liquids) {
            this.chunkX = chunkX;
            this.chunkZ = chunkZ;
            this.liquids = liquids;
        }

        @Override
        public void fromBytes(ByteBuf buf) {
            this.chunkX = buf.readInt();
            this.chunkZ = buf.readInt();
            int count = Math.min(buf.readInt(), MOST);
            for (int i = 0; i < count; i++) {
                BlockPos pos = BlockPos.fromLong(buf.readLong());
                IBlockState liquid = liquid(buf.readInt());
                if (liquid != null && pos.getX() >> 4 == this.chunkX && pos.getZ() >> 4 == this.chunkZ) {
                    this.liquids.put(pos, liquid);
                }
            }
        }

        @Override
        public void toBytes(ByteBuf buf) {
            buf.writeInt(this.chunkX);
            buf.writeInt(this.chunkZ);
            buf.writeInt(this.liquids.size());
            for (Map.Entry<BlockPos, IBlockState> e : this.liquids.entrySet()) {
                buf.writeLong(e.getKey().toLong());
                buf.writeInt(Block.getStateId(e.getValue()));
            }
        }

        /** Puts these liquids into the chunk's store, in place of those it held. */
        public void applyTo(ChunkWater store) {
            store.clearLiquids();
            for (Map.Entry<BlockPos, IBlockState> e : this.liquids.entrySet()) {
                store.put(e.getKey(), e.getValue());
                WaterHooks.drawsIn(e.getValue());
            }
        }
    }

    /** One position keeps this liquid now. */
    public static final class Change implements IMessage {
        public long pos;
        private int state;

        public Change() {
        }

        Change(BlockPos pos, IBlockState liquid) {
            this.pos = pos.toLong();
            this.state = Block.getStateId(liquid);
        }

        /** @return the liquid, or null for one that is no liquid here */
        @Nullable
        public IBlockState liquid() {
            return LiquidNetwork.liquid(this.state);
        }

        @Override
        public void fromBytes(ByteBuf buf) {
            this.pos = buf.readLong();
            this.state = buf.readInt();
        }

        @Override
        public void toBytes(ByteBuf buf) {
            buf.writeLong(this.pos);
            buf.writeInt(this.state);
        }
    }

    /** The server's settings, as {@link LiquidSettings#own} packs them. */
    public static final class Settings implements IMessage {
        private int packed;

        public Settings() {
        }

        Settings(int packed) {
            this.packed = packed;
        }

        @Override
        public void fromBytes(ByteBuf buf) {
            this.packed = buf.readInt();
        }

        @Override
        public void toBytes(ByteBuf buf) {
            buf.writeInt(this.packed);
        }
    }

    public static final class SettingsHandler implements IMessageHandler<Settings, IMessage> {
        @Override
        public IMessage onMessage(Settings message, MessageContext ctx) {
            LiquidSettings.serverSaid(message.packed);
            return null;
        }
    }
}
