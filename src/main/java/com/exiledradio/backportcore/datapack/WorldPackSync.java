package com.exiledradio.backportcore.datapack;

import com.exiledradio.backportcore.BackportCore;
import com.exiledradio.backportcore.datapack.client.PackResourcesClient;
import com.exiledradio.backportcore.datapack.client.WorldPackSyncClient;
import com.exiledradio.backportcore.enchantment.ModernEnchantments;
import com.exiledradio.backportcore.join.ClientViews;
import com.exiledradio.backportcore.recipe.WorldRecipes;
import com.exiledradio.backportcore.supply.SuppliedBlocks;
import com.exiledradio.backportcore.tag.WorldTags;
import com.exiledradio.backportcore.worldgen.pack.host.PackWorlds;

import io.netty.buffer.ByteBuf;
import io.netty.buffer.Unpooled;
import net.minecraft.entity.player.EntityPlayerMP;
import net.minecraft.nbt.CompressedStreamTools;
import net.minecraft.nbt.NBTBase;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.network.NetHandlerPlayServer;
import net.minecraft.network.NetworkManager;
import net.minecraft.server.MinecraftServer;
import net.minecraft.stats.RecipeBook;
import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.common.util.Constants;
import net.minecraftforge.event.entity.EntityJoinWorldEvent;
import net.minecraftforge.fml.common.eventhandler.SubscribeEvent;
import net.minecraftforge.fml.common.gameevent.PlayerEvent;
import net.minecraftforge.fml.common.network.FMLNetworkEvent;
import net.minecraftforge.fml.common.network.NetworkRegistry;
import net.minecraftforge.fml.common.network.handshake.NetworkDispatcher;
import net.minecraftforge.fml.common.network.simpleimpl.IMessage;
import net.minecraftforge.fml.common.network.simpleimpl.IMessageHandler;
import net.minecraftforge.fml.common.network.simpleimpl.MessageContext;
import net.minecraftforge.fml.common.network.simpleimpl.SimpleNetworkWrapper;
import net.minecraftforge.fml.common.versioning.DefaultArtifactVersion;
import net.minecraftforge.fml.relauncher.Side;

import javax.annotation.Nullable;
import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.util.Collections;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.WeakHashMap;

/**
 * Phase 9: what a world's data packs change that a client must also hold, sent to clients with Core 1.9.0 or later
 * (channel {@code backportcore_packs}). A vanilla client, or one without Core, still joins: it never gets this packet,
 * and the server keeps world recipes it cannot know out of its recipe book ({@link WorldRecipes#visible}).
 *
 * <p>One packet per load (world start, {@code /reload}, {@code /datapack enable|disable} of a world pack), compressed
 * NBT: {@code gen}, {@code tags} ({@link WorldTags}), {@code parts} (one compound per {@link #register registered part}),
 * {@code recipes} ({@link WorldRecipes}). The client applies tags, then parts, then recipes, refreshes its recipe book,
 * and answers with the load number; the server then sends that player's unlocked world recipes.
 *
 * <p><b>For other data pack systems</b> (Phase 6a registries a client draws: trims, banner patterns, painting and mob
 * variants, jukebox songs): {@link #register} a part. Its server side writes what the client needs; its client side
 * reads it (on the client thread) and drops it again when the client leaves the server.
 *
 * @since 1.9.0
 */
public final class WorldPackSync {

    public static final String CHANNEL = "backportcore_packs";
    /** The first Core whose client reads this channel. */
    public static final String SINCE = "1.9.0";
    /** The first Core whose client knows packs' dimensions and biomes. */
    public static final String WORLDS_SINCE = "1.9.0";
    /** The largest packet a client accepts (compressed), 16 MiB. */
    static final int MAX_BYTES = 16 << 20;

    /** One system's share of the packet. */
    public interface Part {
        /** Server: what clients need of the world's packs now. */
        NBTTagCompound write();

        /** Client, on the client thread: the server's data, in place of any before. */
        void read(NBTTagCompound tag);

        /** Client: left the server (or a local game's server stopped); drop what {@link #read} put in. */
        void clear();
    }

    private static final Map<String, Part> PARTS = new LinkedHashMap<String, Part>();

    private static SimpleNetworkWrapper channel;
    /** The load number: each world pack load (start, /reload) is a new one. */
    private static volatile int generation;
    /**
     * Per player: the registry ids of world recipes that player's client holds (a placeholder or the recipe), set
     * when it joins and when its client answers a sync.
     */
    private static final Map<UUID, Set<Integer>> KNOWN = new HashMap<UUID, Set<Integer>>();

    /** For the self-test: syncs sent, answers taken. */
    private static volatile int sent;
    private static volatile int answered;

    private WorldPackSync() {
    }

    public static void init() {
        channel = NetworkRegistry.INSTANCE.newSimpleChannel(CHANNEL);
        channel.registerMessage(SyncHandler.class, Sync.class, 0, Side.CLIENT);
        channel.registerMessage(AnswerHandler.class, Answer.class, 1, Side.SERVER);
        channel.registerMessage(EntriesHandler.class, Entries.class, 2, Side.CLIENT);
        channel.registerMessage(WorldsHandler.class, Worlds.class, 3, Side.CLIENT);
        channel.registerMessage(ResourcesHandler.class, Resources.class, 4, Side.CLIENT);
        MinecraftForge.EVENT_BUS.register(new Events());
    }

    /**
     * Adds a part to the packet, by a key that stays the same ({@code "trim_patterns"}). Call in pre-init or init, on
     * both sides.
     */
    public static synchronized void register(String key, Part part) {
        PARTS.put(key, part);
    }

    /** @return the load number */
    public static int generation() {
        return generation;
    }

    // ---- server

    /** Server: the world's packs were (re)read; every client with Core gets them again. */
    public static void loaded(@Nullable MinecraftServer server) {
        generation++;
        ClientViews.clear();
        if (server == null) {
            return;
        }
        Sync sync = null;
        for (EntityPlayerMP player : server.getPlayerList().getPlayers()) {
            if (readsSync(player)) {
                if (sync == null) {
                    sync = build();
                }
                channel.sendTo(sync, player);
                sent++;
            }
        }
    }

    /** Server: the packet as it would go out now. */
    public static Sync build() {
        NBTTagCompound root = new NBTTagCompound();
        root.setInteger("gen", generation);
        root.setTag("tags", WorldTags.write());
        NBTTagCompound parts = new NBTTagCompound();
        synchronized (WorldPackSync.class) {
            for (Map.Entry<String, Part> e : PARTS.entrySet()) {
                try {
                    parts.setTag(e.getKey(), e.getValue().write());
                } catch (RuntimeException ex) {
                    BackportCore.LOGGER.error("World pack sync: part {} could not be written.", e.getKey(), ex);
                }
            }
        }
        root.setTag("parts", parts);
        root.setTag("recipes", WorldRecipes.write());
        return new Sync(root);
    }

    /**
     * @return whether the player's client holds world recipe id {@code number} (a recipe added by a /reload after it
     *         joined, which it was not told of, it does not); true for one that just joined
     */
    public static boolean knows(EntityPlayerMP player, int number) {
        synchronized (KNOWN) {
            Set<Integer> known = KNOWN.get(player.getUniqueID());
            return known == null || known.contains(number);
        }
    }

    /** @return true if this player's client reads the sync packet (Core 1.9.0 or later, not the local game's own) */
    public static boolean readsSync(EntityPlayerMP player) {
        return readsSince(player, SINCE);
    }

    /**
     * @return true if what the server sends Core's client reaches this player: a client with Core 1.9.0 or later, or the
     *         local game's own player, which {@link #readsSync} leaves out (it shares the packs, but has a screen)
     */
    public static boolean hasClient(EntityPlayerMP player) {
        NetworkManager manager = player.connection == null ? null : player.connection.getNetworkManager();
        return manager != null && manager.isLocalChannel() || readsSync(player);
    }

    private static boolean readsSince(EntityPlayerMP player, String since) {
        NetworkManager manager = player.connection == null ? null : player.connection.getNetworkManager();
        if (manager == null || manager.channel() == null || manager.isLocalChannel()) {
            return false;
        }
        NetworkDispatcher dispatcher = NetworkDispatcher.get(manager);
        Map<String, String> mods = dispatcher == null ? null : dispatcher.getModList();
        return readsSince(mods == null ? null : mods.get(BackportCore.MOD_ID), since);
    }

    /** @return true for a Core version that reads the packet: 1.9.0 or later, or a dev build (not a number) */
    public static boolean readsSince(@Nullable String version) {
        return readsSince(version, SINCE);
    }

    private static boolean readsSince(@Nullable String version, String since) {
        if (version == null || version.isEmpty()) {
            return false;
        }
        if (!Character.isDigit(version.charAt(0))) {
            return true;
        }
        return new DefaultArtifactVersion(version).compareTo(new DefaultArtifactVersion(since)) >= 0;
    }

    /** Server: a client answered the sync of load {@code gen}. */
    public static void answered(EntityPlayerMP player, int gen) {
        if (gen != generation) {
            // An older load's answer: a newer sync is on its way.
            return;
        }
        answered++;
        synchronized (KNOWN) {
            KNOWN.put(player.getUniqueID(), WorldRecipes.addedNumbers());
        }
        WorldRecipes.sendBook(player);
    }

    /** Server stopped: forget every player. */
    public static void serverStopped() {
        ClientViews.clear();
        synchronized (KNOWN) {
            KNOWN.clear();
        }
    }

    // ---- client

    /** Client: every part, the tags and the recipes go (left the server). */
    public static void clearClient() {
        synchronized (WorldPackSync.class) {
            for (Part p : PARTS.values()) {
                try {
                    p.clear();
                } catch (RuntimeException e) {
                    BackportCore.LOGGER.error("World pack sync: a part could not be cleared.", e);
                }
            }
        }
        SuppliedBlocks.clearRemote();
        PackWorlds.clearRemote();
        WorldTags.clear();
        WorldRecipes.leftServer();
    }

    /**
     * Client, on the client thread: applies a packet (tags, parts, recipes) and answers. {@code book} is the player's
     * recipe book (or null); the recipe book table is rebuilt by the caller.
     */
    public static void applyClient(NBTTagCompound root, @Nullable RecipeBook book) {
        WorldTags.read(root.getCompoundTag("tags"));
        NBTTagCompound parts = root.getCompoundTag("parts");
        synchronized (WorldPackSync.class) {
            for (Map.Entry<String, Part> e : PARTS.entrySet()) {
                try {
                    if (parts.hasKey(e.getKey())) {
                        e.getValue().read(parts.getCompoundTag(e.getKey()));
                    } else {
                        e.getValue().clear();
                    }
                } catch (RuntimeException ex) {
                    BackportCore.LOGGER.error("World pack sync: part {} could not be read.", e.getKey(), ex);
                }
            }
        }
        WorldRecipes.readClient(root.getCompoundTag("recipes"), book);
    }

    /** Client: tells the server the packet of load {@code gen} is in. */
    public static void answer(int gen) {
        channel.sendToServer(new Answer(gen));
    }

    // ---- messages

    /** Server to client: the world's packs' data. */
    public static class Sync implements IMessage {
        public NBTTagCompound root = new NBTTagCompound();
        private byte[] bytes;

        public Sync() {
        }

        Sync(NBTTagCompound root) {
            this.root = root;
        }

        @Override
        public void fromBytes(ByteBuf buf) {
            int n = buf.readInt();
            if (n < 0 || n > MAX_BYTES) {
                throw new IllegalArgumentException("world pack sync too large: " + n);
            }
            byte[] b = new byte[n];
            buf.readBytes(b);
            try {
                this.root = CompressedStreamTools.readCompressed(new ByteArrayInputStream(b));
            } catch (IOException e) {
                throw new IllegalArgumentException("world pack sync does not read", e);
            }
        }

        @Override
        public void toBytes(ByteBuf buf) {
            if (this.bytes == null) {
                ByteArrayOutputStream out = new ByteArrayOutputStream();
                try {
                    CompressedStreamTools.writeCompressed(this.root, out);
                } catch (IOException e) {
                    throw new IllegalStateException(e);
                }
                this.bytes = out.toByteArray();
            }
            buf.writeInt(this.bytes.length);
            buf.writeBytes(this.bytes);
        }

        /** @return the compressed size (for the self-test) */
        public int size() {
            toBytes(Unpooled.buffer());
            return this.bytes.length;
        }
    }

    /** Server to client, as it joins and before its first chunk: the registry entries of the world's packs. */
    public static final class Entries extends Sync {
        public Entries() {
        }

        Entries(NBTTagCompound root) {
            super(root);
        }
    }

    public static final class EntriesHandler implements IMessageHandler<Entries, IMessage> {
        @Override
        public IMessage onMessage(Entries message, MessageContext ctx) {
            WorldPackSyncClient.receiveEntries(message.root);
            return null;
        }
    }

    /** Server to client, before it joins: the dimensions and biomes of the world's packs. Since 1.9.0. */
    public static final class Worlds extends Sync {
        public Worlds() {
        }

        Worlds(NBTTagCompound root) {
            super(root);
        }
    }

    public static final class WorldsHandler implements IMessageHandler<Worlds, IMessage> {
        @Override
        public IMessage onMessage(Worlds message, MessageContext ctx) {
            WorldPackSyncClient.receiveWorlds(message.root);
            return null;
        }
    }

    /** The data packs that need a resource pack ({@link PackResources}). */
    public static final class Resources extends Sync {
        public Resources() {
        }

        Resources(NBTTagCompound root) {
            super(root);
        }
    }

    public static final class ResourcesHandler implements IMessageHandler<Resources, IMessage> {
        @Override
        public IMessage onMessage(Resources message, MessageContext ctx) {
            PackResourcesClient.receive(message.root);
            return null;
        }
    }

    /** Server: to everyone who is on, once the packs are read. */
    static void sendResources(MinecraftServer server, NBTTagCompound root) {
        for (EntityPlayerMP player : server.getPlayerList().getPlayers()) {
            sendResources(player, root);
        }
    }

    private static void sendResources(EntityPlayerMP player, @Nullable NBTTagCompound root) {
        if (root == null || !readsSince(player, WORLDS_SINCE)) {
            return;
        }
        NBTTagCompound out = root.copy();
        for (NBTBase one : out.getTagList("packs", Constants.NBT.TAG_COMPOUND)) {
            ((NBTTagCompound) one).removeTag("file");
        }
        channel.sendTo(new Resources(out), player);
    }

    /** Server: what {@link Entries} holds now. */
    public static NBTTagCompound buildEntries() {
        NBTTagCompound root = new NBTTagCompound();
        root.setTag("enchantments", ModernEnchantments.writeNumbers());
        root.setTag("blocks", SuppliedBlocks.write());
        return root;
    }

    /** Client, on the client thread. */
    public static void applyEntries(NBTTagCompound root) {
        ModernEnchantments.readNumbers(root.getCompoundTag("enchantments"));
        SuppliedBlocks.read(root.getCompoundTag("blocks"));
    }

    /** Client to server: the sync of this load is in. */
    public static final class Answer implements IMessage {
        int gen;

        public Answer() {
        }

        Answer(int gen) {
            this.gen = gen;
        }

        @Override
        public void fromBytes(ByteBuf buf) {
            this.gen = buf.readInt();
        }

        @Override
        public void toBytes(ByteBuf buf) {
            buf.writeInt(this.gen);
        }
    }

    public static final class SyncHandler implements IMessageHandler<Sync, IMessage> {
        @Override
        public IMessage onMessage(Sync message, MessageContext ctx) {
            WorldPackSyncClient.receive(message.root);
            return null;
        }
    }

    public static final class AnswerHandler implements IMessageHandler<Answer, IMessage> {
        @Override
        public IMessage onMessage(final Answer message, MessageContext ctx) {
            final EntityPlayerMP player = ctx.getServerHandler().player;
            final MinecraftServer server = player.getServer();
            if (server != null) {
                server.addScheduledTask(() -> answered(player, message.gen));
            }
            return null;
        }
    }

    /** Joins and leaves. */
    public static final class Events {
        /** Before the join packet, which may name a pack's dimension: the client makes its world by this. */
        @SubscribeEvent
        public void onConnection(FMLNetworkEvent.ServerConnectionFromClientEvent event) {
            if (!(event.getHandler() instanceof NetHandlerPlayServer)) {
                return;
            }
            EntityPlayerMP player = ((NetHandlerPlayServer) event.getHandler()).player;
            if (player != null && readsSince(player, WORLDS_SINCE) && PackWorlds.told()) {
                channel.sendTo(new Worlds(PackWorlds.write()), player);
            }
        }

        /** The connections that have the entries: a player joins a world again when it respawns or changes dimension. */
        private final Set<NetworkManager> told = Collections.newSetFromMap(new WeakHashMap<NetworkManager, Boolean>());

        /** A joining player is put in its world, then gets its chunks, then is logged in: this is before the chunks. */
        @SubscribeEvent
        public void onJoin(EntityJoinWorldEvent event) {
            if (event.getWorld().isRemote || !(event.getEntity() instanceof EntityPlayerMP)) {
                return;
            }
            EntityPlayerMP player = (EntityPlayerMP) event.getEntity();
            if (readsSync(player) && this.told.add(player.connection.getNetworkManager())) {
                channel.sendTo(new Entries(buildEntries()), player);
            }
        }

        @SubscribeEvent
        public void onLogin(PlayerEvent.PlayerLoggedInEvent event) {
            if (!(event.player instanceof EntityPlayerMP)) {
                return;
            }
            EntityPlayerMP player = (EntityPlayerMP) event.player;
            synchronized (KNOWN) {
                // It joined with the registry as it is now: a placeholder at each world recipe's id.
                KNOWN.put(player.getUniqueID(), Collections.unmodifiableSet(WorldRecipes.addedNumbers()));
            }
            if (PackRepository.active() && readsSync(player)) {
                channel.sendTo(build(), player);
                sent++;
            }
            sendResources(player, PackResources.current());
        }

        @SubscribeEvent
        public void onLogout(PlayerEvent.PlayerLoggedOutEvent event) {
            synchronized (KNOWN) {
                KNOWN.remove(event.player.getUniqueID());
            }
        }
    }

    public static int sent() {
        return sent;
    }

    public static int answered() {
        return answered;
    }
}
