package com.exiledradio.backportcore.attachment;

import com.exiledradio.backportcore.attachment.client.AttachmentClient;

import io.netty.buffer.ByteBuf;

import net.minecraft.entity.Entity;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.entity.player.EntityPlayerMP;
import net.minecraft.nbt.NBTBase;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.server.MinecraftServer;
import net.minecraft.tileentity.TileEntity;
import net.minecraft.util.math.BlockPos;
import net.minecraft.world.World;
import net.minecraft.world.WorldServer;
import net.minecraft.world.chunk.Chunk;
import net.minecraftforge.common.util.FakePlayer;
import net.minecraftforge.fml.common.FMLCommonHandler;
import net.minecraftforge.fml.common.network.ByteBufUtils;
import net.minecraftforge.fml.common.network.NetworkRegistry;
import net.minecraftforge.fml.common.network.simpleimpl.IMessage;
import net.minecraftforge.fml.common.network.simpleimpl.IMessageHandler;
import net.minecraftforge.fml.common.network.simpleimpl.MessageContext;
import net.minecraftforge.fml.common.network.simpleimpl.SimpleNetworkWrapper;
import net.minecraftforge.fml.relauncher.Side;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

import javax.annotation.Nullable;

/**
 * Sends synced attachments to clients on Core's attachment channel: changes once per server tick (several sets of
 * one value in a tick send it once), and everything a client needs when it logs in, changes dimension, respawns,
 * starts tracking an entity or starts watching a chunk.
 */
public final class AttachmentSync {

    public static final String CHANNEL = "backportcore_att";

    static final byte ENTITY = 0;
    static final byte TILE = 1;
    static final byte CHUNK = 2;
    static final byte WORLD = 3;

    private static SimpleNetworkWrapper channel;
    private static final Map<AttachmentHolder, Set<AttachmentType<?>>> QUEUE = new LinkedHashMap<AttachmentHolder, Set<AttachmentType<?>>>();
    private static int sent;

    private AttachmentSync() {
    }

    static void init() {
        channel = NetworkRegistry.INSTANCE.newSimpleChannel(CHANNEL);
        channel.registerMessage(Packet.Handler.class, Packet.class, 0, Side.CLIENT);
    }

    /** Packets sent since start, for tests. */
    public static int sentCount() {
        return sent;
    }

    /** Changes waiting for the end of the tick, for tests. */
    public static int queuedCount() {
        int n = 0;
        for (Set<AttachmentType<?>> s : QUEUE.values()) {
            n += s.size();
        }
        return n;
    }

    static void queue(AttachmentHolder holder, AttachmentType<?> type) {
        MinecraftServer server = FMLCommonHandler.instance().getMinecraftServerInstance();
        if (server == null || !server.isCallingFromMinecraftThread()) {
            // Off-thread sets (a chunk loading) have nobody watching yet; the watch sends them.
            return;
        }
        Set<AttachmentType<?>> types = QUEUE.get(holder);
        if (types == null) {
            types = new LinkedHashSet<AttachmentType<?>>(2);
            QUEUE.put(holder, types);
        }
        types.add(type);
    }

    /** Sends every queued change (the end of each server tick). */
    public static void flush() {
        if (QUEUE.isEmpty()) {
            return;
        }
        List<Map.Entry<AttachmentHolder, Set<AttachmentType<?>>>> work = new ArrayList<Map.Entry<AttachmentHolder, Set<AttachmentType<?>>>>(QUEUE.entrySet());
        QUEUE.clear();
        for (Map.Entry<AttachmentHolder, Set<AttachmentType<?>>> e : work) {
            AttachmentHolder holder = e.getKey();
            World world = Attachments.worldOf(holder.owner);
            if (!(world instanceof WorldServer) || (holder.owner instanceof Entity && ((Entity) holder.owner).isDead
                    && !(holder.owner instanceof EntityPlayer))) {
                continue;
            }
            List<AttachmentType<?>> tracking = new ArrayList<AttachmentType<?>>();
            List<AttachmentType<?>> all = new ArrayList<AttachmentType<?>>(e.getValue());
            for (AttachmentType<?> t : e.getValue()) {
                if (t.syncMode() == SyncMode.TRACKING) {
                    tracking.add(t);
                }
            }
            sendChanges(holder, (WorldServer) world, tracking, all);
        }
    }

    private static void sendChanges(AttachmentHolder holder, WorldServer world, List<AttachmentType<?>> tracking, List<AttachmentType<?>> all) {
        Object owner = holder.owner;
        if (owner instanceof Entity) {
            Entity entity = (Entity) owner;
            if (!tracking.isEmpty()) {
                Packet p = packet(holder, tracking);
                for (EntityPlayer viewer : world.getEntityTracker().getTrackingPlayers(entity)) {
                    if (viewer != entity && viewer instanceof EntityPlayerMP) {
                        sendTo((EntityPlayerMP) viewer, p);
                    }
                }
            }
            if (entity instanceof EntityPlayerMP) {
                sendTo((EntityPlayerMP) entity, packet(holder, all));
            }
            return;
        }
        if (tracking.isEmpty()) {
            return; // OWNER on a chunk, tile entity or world: there is no owner
        }
        Packet p = packet(holder, tracking);
        if (owner instanceof World) {
            for (EntityPlayer player : world.playerEntities) {
                if (player instanceof EntityPlayerMP) {
                    sendTo((EntityPlayerMP) player, p);
                }
            }
            return;
        }
        int cx;
        int cz;
        if (owner instanceof Chunk) {
            cx = ((Chunk) owner).x;
            cz = ((Chunk) owner).z;
        } else {
            BlockPos pos = ((TileEntity) owner).getPos();
            cx = pos.getX() >> 4;
            cz = pos.getZ() >> 4;
        }
        for (EntityPlayer player : world.playerEntities) {
            if (player instanceof EntityPlayerMP && world.getPlayerChunkMap().isPlayerWatchingChunk((EntityPlayerMP) player, cx, cz)) {
                sendTo((EntityPlayerMP) player, p);
            }
        }
    }

    // ---- full sends ------------------------------------------------------------------------------------------

    /** The player's own synced values (tracking and owner) and the world's. */
    static void sendOwnAndWorld(EntityPlayerMP player) {
        AttachmentHolder own = Attachments.holder(player);
        if (own != null) {
            List<AttachmentType<?>> types = own.syncedTypes();
            if (!types.isEmpty()) {
                sendTo(player, packet(own, types));
            }
        }
        AttachmentHolder world = Attachments.holder(player.world);
        if (world != null) {
            List<AttachmentType<?>> types = tracking(world.syncedTypes());
            if (!types.isEmpty()) {
                sendTo(player, packet(world, types));
            }
        }
    }

    static void sendEntityTo(Entity entity, EntityPlayerMP player) {
        AttachmentHolder h = Attachments.holder(entity);
        if (h == null) {
            return;
        }
        List<AttachmentType<?>> types = entity == player ? h.syncedTypes() : tracking(h.syncedTypes());
        if (!types.isEmpty()) {
            sendTo(player, packet(h, types));
        }
    }

    static void sendChunkTo(Chunk chunk, EntityPlayerMP player) {
        AttachmentHolder h = Attachments.holder(chunk);
        if (h != null) {
            List<AttachmentType<?>> types = tracking(h.syncedTypes());
            if (!types.isEmpty()) {
                sendTo(player, packet(h, types));
            }
        }
        for (TileEntity te : chunk.getTileEntityMap().values()) {
            AttachmentHolder th = Attachments.holder(te);
            if (th != null) {
                List<AttachmentType<?>> types = tracking(th.syncedTypes());
                if (!types.isEmpty()) {
                    sendTo(player, packet(th, types));
                }
            }
        }
    }

    private static List<AttachmentType<?>> tracking(List<AttachmentType<?>> types) {
        List<AttachmentType<?>> out = new ArrayList<AttachmentType<?>>(types.size());
        for (AttachmentType<?> t : types) {
            if (t.syncMode() == SyncMode.TRACKING) {
                out.add(t);
            }
        }
        return out;
    }

    private static void sendTo(EntityPlayerMP player, Packet msg) {
        // Fake players, and players whose connection goes nowhere, have no channel to write to.
        if (channel == null || msg == null || player instanceof FakePlayer || player.connection == null
                || player.connection.netManager.channel() == null) {
            return;
        }
        channel.sendTo(msg, player);
        sent++;
    }

    @Nullable
    static Packet packet(AttachmentHolder holder, List<AttachmentType<?>> types) {
        Object owner = holder.owner;
        World world = Attachments.worldOf(owner);
        if (world == null) {
            return null;
        }
        Packet p = new Packet();
        p.dimension = world.provider.getDimension();
        if (owner instanceof Entity) {
            p.kind = ENTITY;
            p.a = ((Entity) owner).getEntityId();
        } else if (owner instanceof TileEntity) {
            p.kind = TILE;
            p.pos = ((TileEntity) owner).getPos().toLong();
        } else if (owner instanceof Chunk) {
            p.kind = CHUNK;
            p.a = ((Chunk) owner).x;
            p.b = ((Chunk) owner).z;
        } else {
            p.kind = WORLD;
        }
        for (AttachmentType<?> t : types) {
            p.ids.add(Attachments.idOf(t).toString());
            p.values.add(holder.syncTag(t));
        }
        return p;
    }

    /** Server to client: one holder, some of its values (a null value is a removal). */
    public static final class Packet implements IMessage {

        public byte kind;
        public int dimension;
        public int a;
        public int b;
        public long pos;
        public final List<String> ids = new ArrayList<String>();
        public final List<NBTBase> values = new ArrayList<NBTBase>();

        public Packet() {
        }

        @Override
        public void fromBytes(ByteBuf buf) {
            this.kind = buf.readByte();
            this.dimension = buf.readInt();
            switch (this.kind) {
                case ENTITY:
                    this.a = ByteBufUtils.readVarInt(buf, 5);
                    break;
                case TILE:
                    this.pos = buf.readLong();
                    break;
                case CHUNK:
                    this.a = buf.readInt();
                    this.b = buf.readInt();
                    break;
                default:
                    break;
            }
            int n = ByteBufUtils.readVarInt(buf, 5);
            for (int i = 0; i < n; i++) {
                this.ids.add(ByteBufUtils.readUTF8String(buf));
                NBTTagCompound wrap = ByteBufUtils.readTag(buf);
                this.values.add(wrap != null && wrap.hasKey("v") ? wrap.getTag("v") : null);
            }
        }

        @Override
        public void toBytes(ByteBuf buf) {
            buf.writeByte(this.kind);
            buf.writeInt(this.dimension);
            switch (this.kind) {
                case ENTITY:
                    ByteBufUtils.writeVarInt(buf, this.a, 5);
                    break;
                case TILE:
                    buf.writeLong(this.pos);
                    break;
                case CHUNK:
                    buf.writeInt(this.a);
                    buf.writeInt(this.b);
                    break;
                default:
                    break;
            }
            ByteBufUtils.writeVarInt(buf, this.ids.size(), 5);
            for (int i = 0; i < this.ids.size(); i++) {
                ByteBufUtils.writeUTF8String(buf, this.ids.get(i));
                NBTTagCompound wrap = new NBTTagCompound();
                NBTBase v = this.values.get(i);
                if (v != null) {
                    wrap.setTag("v", v);
                }
                ByteBufUtils.writeTag(buf, wrap);
            }
        }

        /** Names no client type: the work is in the client class, which only a client loads. */
        public static final class Handler implements IMessageHandler<Packet, IMessage> {
            @Override
            public IMessage onMessage(final Packet message, MessageContext ctx) {
                FMLCommonHandler.instance().getWorldThread(ctx.netHandler).addScheduledTask(
                        () -> AttachmentClient.receive(message));
                return null;
            }
        }
    }
}
