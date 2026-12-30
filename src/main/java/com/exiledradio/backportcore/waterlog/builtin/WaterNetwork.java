package com.exiledradio.backportcore.waterlog.builtin;

import io.netty.buffer.ByteBuf;
import io.netty.buffer.Unpooled;
import net.minecraft.block.state.IBlockState;
import net.minecraft.entity.player.EntityPlayerMP;
import net.minecraft.server.management.PlayerChunkMapEntry;
import net.minecraft.util.math.BlockPos;
import net.minecraft.world.World;
import net.minecraft.world.WorldServer;
import net.minecraft.world.chunk.Chunk;
import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.common.util.FakePlayer;
import net.minecraftforge.event.world.ChunkWatchEvent;
import net.minecraftforge.fml.common.eventhandler.SubscribeEvent;
import net.minecraftforge.fml.common.gameevent.PlayerEvent;
import net.minecraftforge.fml.common.network.NetworkRegistry;
import net.minecraftforge.fml.common.network.simpleimpl.IMessage;
import net.minecraftforge.fml.common.network.simpleimpl.IMessageHandler;
import net.minecraftforge.fml.common.network.simpleimpl.MessageContext;
import net.minecraftforge.fml.common.network.simpleimpl.SimpleNetworkWrapper;
import net.minecraftforge.fml.relauncher.Side;

import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.Iterator;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.WeakHashMap;
import java.util.function.Consumer;

import javax.annotation.Nullable;

/**
 * The built-in waterlogging's sync: a chunk's water when a player starts watching it, and each change to its
 * watchers. The client works out the water of what its own player places and breaks ({@link WaterHooks#beforeSet});
 * for everything else it takes the server's word.
 *
 * <p>Water that came is told at once, so it is there before its block. Water that went is told after the block that
 * replaced it, whose packet goes out with its chunk's next tick: told first, the old block stood dry for a moment.
 */
public final class WaterNetwork {

    public static final String CHANNEL = "backportcore_water";

    /**
     * The server's {@code waterlogging.builtIn}, at login. Its own channel, so a client without it (Core 1.7.0) never
     * gets a message it cannot read.
     */
    public static final String MODE_CHANNEL = "backportcore_wmode";

    private static SimpleNetworkWrapper channel;
    private static SimpleNetworkWrapper mode;

    /** The client's handler: applies a message to the client world (set by the client side). */
    static volatile Consumer<IMessage> client;

    private WaterNetwork() {
    }

    /** Client side only: what takes the server's messages. */
    public static void setClient(Consumer<IMessage> handler) {
        client = handler;
    }

    /**
     * Both channels, and the login message. Called without Fluidlogged API whatever the setting, so a server with it
     * off still tells its clients, and a client with it off still hears a server with it on.
     */
    public static synchronized void init() {
        if (channel != null) {
            return;
        }
        channel = NetworkRegistry.INSTANCE.newSimpleChannel(CHANNEL);
        channel.registerMessage(new Handler(), ChunkData.class, 0, Side.CLIENT);
        channel.registerMessage(new Handler(), Change.class, 1, Side.CLIENT);
        mode = NetworkRegistry.INSTANCE.newSimpleChannel(MODE_CHANNEL);
        mode.registerMessage(new ModeHandler(), Mode.class, 0, Side.CLIENT);
        LiquidNetwork.init();
        MinecraftForge.EVENT_BUS.register(new Login());
    }

    /** Server: tells each player at login whether this server runs the built-in waterlogging. */
    public static final class Login {
        @SubscribeEvent
        public void login(PlayerEvent.PlayerLoggedInEvent event) {
            if (event.player instanceof EntityPlayerMP && !(event.player instanceof FakePlayer)
                    && ((EntityPlayerMP) event.player).connection != null) {
                mode.sendTo(new Mode(BuiltinWater.active()), (EntityPlayerMP) event.player);
                LiquidNetwork.sendSettings((EntityPlayerMP) event.player);
            }
        }
    }

    /** The server's {@code waterlogging.builtIn} as it runs (false also when an older backport holds it off). */
    public static final class Mode implements IMessage {
        public boolean on;

        public Mode() {
        }

        Mode(boolean on) {
            this.on = on;
        }

        @Override
        public void fromBytes(ByteBuf buf) {
            this.on = buf.readBoolean();
        }

        @Override
        public void toBytes(ByteBuf buf) {
            buf.writeBoolean(this.on);
        }
    }

    public static final class ModeHandler implements IMessageHandler<Mode, IMessage> {
        @Override
        public IMessage onMessage(Mode message, MessageContext ctx) {
            BuiltinWater.serverSaid(message.on);
            return null;
        }
    }

    /** Client: forgets the last server's word (on connecting, before the new one speaks). */
    public static void forgetServer() {
        BuiltinWater.serverSaid(null);
        LiquidSettings.serverSaid(null);
    }

    /** @return the bytes one change message takes on the wire, its discriminator included (for the benchmark) */
    public static int changeSize() {
        ByteBuf buf = Unpooled.buffer();
        new Change(BlockPos.ORIGIN, true).toBytes(buf);
        return buf.readableBytes() + 1;
    }

    /** Positions whose water went, each with whether the world's current tick must end once more before it is told. */
    private static final Map<World, Map<BlockPos, Boolean>> GONE =
            new WeakHashMap<World, Map<BlockPos, Boolean>>();
    /** Worlds in the middle of a tick: a change made now may come after the chunks sent their blocks. */
    private static final Set<World> TICKING =
            Collections.newSetFromMap(new WeakHashMap<World, Boolean>());

    /** Server world tick, start. */
    static void tickStart(World world) {
        synchronized (GONE) {
            TICKING.add(world);
        }
    }

    /** Server world tick, end: tells the water that went before this tick's block packets. */
    static void tickEnd(World world) {
        List<BlockPos> tell = null;
        synchronized (GONE) {
            TICKING.remove(world);
            Map<BlockPos, Boolean> gone = GONE.get(world);
            if (gone == null) {
                return;
            }
            for (Iterator<Map.Entry<BlockPos, Boolean>> it = gone.entrySet().iterator(); it.hasNext(); ) {
                Map.Entry<BlockPos, Boolean> e = it.next();
                if (e.getValue()) {
                    e.setValue(Boolean.FALSE);
                } else {
                    if (tell == null) {
                        tell = new ArrayList<BlockPos>();
                    }
                    tell.add(e.getKey());
                    it.remove();
                }
            }
            if (gone.isEmpty()) {
                GONE.remove(world);
            }
        }
        if (tell != null) {
            for (BlockPos pos : tell) {
                ChunkWater water = WaterStore.of(world, pos);
                if (water != null && water.get(pos) == null) {
                    send(world, pos, null);
                }
            }
        }
    }

    static void unload(World world) {
        synchronized (GONE) {
            GONE.remove(world);
            TICKING.remove(world);
        }
    }

    /**
     * Tells every player watching the position's chunk which liquid it keeps ({@code null}: none), now if it came, after the
     * block if it went.
     */
    static void sendChange(World world, BlockPos pos, @Nullable IBlockState liquid) {
        if (channel == null || !(world instanceof WorldServer)) {
            return;
        }
        if (liquid != null) {
            WorldServer server = (WorldServer) world;
            if (!server.getMinecraftServer().isCallingFromMinecraftThread()) {
                // Population on another thread (Multi-Core's worldgen thread): FML's packet channel and the player
                // chunk map are the server thread's, so it sends this at its next tick.
                BlockPos at = pos.toImmutable();
                server.addScheduledTask(() -> send(world, at, liquid));
                return;
            }
            send(world, pos, liquid);
            return;
        }
        synchronized (GONE) {
            GONE.computeIfAbsent(world, w -> new HashMap<BlockPos, Boolean>()).put(pos.toImmutable(), TICKING.contains(world));
        }
    }

    private static void send(World world, BlockPos pos, @Nullable IBlockState liquid) {
        PlayerChunkMapEntry entry = ((WorldServer) world).getPlayerChunkMap().getEntry(pos.getX() >> 4, pos.getZ() >> 4);
        if (entry == null || !entry.isSentToPlayers()) {
            return;
        }
        for (EntityPlayerMP player : entry.getWatchingPlayers()) {
            sendTo(player, pos, liquid);
        }
    }

    private static void sendTo(EntityPlayerMP player, BlockPos pos, @Nullable IBlockState liquid) {
        if (liquid == null || liquid == LiquidStates.WATER) {
            channel.sendTo(new Change(pos, liquid != null), player);
        } else {
            LiquidNetwork.send(player, pos, liquid);
        }
    }

    /** Tells one player the liquid a position keeps, now. */
    static void tell(EntityPlayerMP player, BlockPos pos, @Nullable IBlockState liquid) {
        if (channel != null && player.connection != null && !(player instanceof FakePlayer)) {
            sendTo(player, pos, liquid);
        }
    }

    /** Sends a whole chunk's water to one player (also when it has none: the client may hold an older copy). */
    static void sendChunk(EntityPlayerMP player, Chunk chunk, ChunkWater water) {
        if (channel != null) {
            channel.sendTo(new ChunkData(chunk.x, chunk.z, water.positions()), player);
        }
    }

    public static final class Events {

        @SubscribeEvent
        public void watch(ChunkWatchEvent.Watch event) {
            Chunk chunk = event.getChunkInstance();
            if (chunk == null || !BuiltinWater.active()) {
                return;
            }
            ChunkWater water = WaterStore.of(chunk);
            if (water != null && water.size() > 0) {
                sendChunk(event.getPlayer(), chunk, water);
            }
            if (water != null && water.liquidCount() > 0) {
                LiquidNetwork.sendChunk(event.getPlayer(), chunk, water);
            }
        }
    }

    /** One chunk's water, every position. */
    public static final class ChunkData implements IMessage {
        public int chunkX;
        public int chunkZ;
        public int[] positions = new int[0];

        public ChunkData() {
        }

        ChunkData(int chunkX, int chunkZ, List<BlockPos> water) {
            this.chunkX = chunkX;
            this.chunkZ = chunkZ;
            this.positions = new int[water.size()];
            for (int i = 0; i < this.positions.length; i++) {
                BlockPos p = water.get(i);
                this.positions[i] = (p.getY() - ChunkWater.MIN_Y) << 8 | (p.getZ() & 15) << 4 | (p.getX() & 15);
            }
        }

        @Override
        public void fromBytes(ByteBuf buf) {
            this.chunkX = buf.readInt();
            this.chunkZ = buf.readInt();
            int n = buf.readInt();
            if (n < 0 || n > 16 * 16 * (ChunkWater.MAX_Y - ChunkWater.MIN_Y)) {
                n = 0;
            }
            this.positions = new int[n];
            for (int i = 0; i < n; i++) {
                this.positions[i] = buf.readInt();
            }
        }

        @Override
        public void toBytes(ByteBuf buf) {
            buf.writeInt(this.chunkX);
            buf.writeInt(this.chunkZ);
            buf.writeInt(this.positions.length);
            for (int p : this.positions) {
                buf.writeInt(p);
            }
        }

        /** Puts this message's water into the chunk's store, replacing what it held. */
        public void applyTo(ChunkWater water) {
            water.clear();
            for (int p : this.positions) {
                water.set(this.chunkX << 4 | (p & 15), (p >> 8) + ChunkWater.MIN_Y, this.chunkZ << 4 | (p >> 4 & 15), true);
            }
        }
    }

    /** One position's water came or went. */
    public static final class Change implements IMessage {
        public long pos;
        public boolean water;

        public Change() {
        }

        Change(BlockPos pos, boolean water) {
            this.pos = pos.toLong();
            this.water = water;
        }

        @Override
        public void fromBytes(ByteBuf buf) {
            this.pos = buf.readLong();
            this.water = buf.readBoolean();
        }

        @Override
        public void toBytes(ByteBuf buf) {
            buf.writeLong(this.pos);
            buf.writeBoolean(this.water);
        }
    }

    public static final class Handler implements IMessageHandler<IMessage, IMessage> {
        @Override
        public IMessage onMessage(IMessage message, MessageContext ctx) {
            Consumer<IMessage> c = client;
            if (c != null) {
                c.accept(message);
            }
            return null;
        }
    }
}
