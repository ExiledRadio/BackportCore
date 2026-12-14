package com.exiledradio.backportcore.mechanics;

import com.exiledradio.backportcore.BackportCore;
import com.exiledradio.backportcore.datapack.registry.JukeboxSongs;
import com.exiledradio.backportcore.gameevent.GameEvent;
import com.exiledradio.backportcore.gameevent.GameEventContext;
import com.exiledradio.backportcore.gameevent.GameEvents;

import com.google.gson.JsonElement;
import com.google.gson.JsonParser;

import io.netty.buffer.ByteBuf;
import net.minecraft.block.BlockJukebox;
import net.minecraft.block.BlockJukebox.TileEntityJukebox;
import net.minecraft.block.state.IBlockState;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.init.Blocks;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.stats.StatList;
import net.minecraft.tileentity.TileEntity;
import net.minecraft.util.EnumActionResult;
import net.minecraft.util.EnumFacing;
import net.minecraft.util.EnumParticleTypes;
import net.minecraft.util.ResourceLocation;
import net.minecraft.util.math.BlockPos;
import net.minecraft.world.IBlockAccess;
import net.minecraft.world.World;
import net.minecraft.world.WorldServer;
import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.common.capabilities.Capability;
import net.minecraftforge.common.capabilities.ICapabilityProvider;
import net.minecraftforge.event.AttachCapabilitiesEvent;
import net.minecraftforge.event.entity.player.PlayerInteractEvent;
import net.minecraftforge.fml.common.eventhandler.Event;
import net.minecraftforge.fml.common.eventhandler.SubscribeEvent;
import net.minecraftforge.fml.common.gameevent.TickEvent;
import net.minecraftforge.fml.common.network.ByteBufUtils;
import net.minecraftforge.fml.common.network.NetworkRegistry;
import net.minecraftforge.fml.common.network.simpleimpl.IMessage;
import net.minecraftforge.fml.common.network.simpleimpl.IMessageHandler;
import net.minecraftforge.fml.common.network.simpleimpl.MessageContext;
import net.minecraftforge.fml.common.network.simpleimpl.SimpleNetworkWrapper;
import net.minecraftforge.fml.relauncher.Side;
import net.minecraftforge.items.CapabilityItemHandler;
import net.minecraftforge.items.IItemHandler;

import javax.annotation.Nonnull;
import javax.annotation.Nullable;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.WeakHashMap;

/**
 * 26.4's jukebox ({@code JukeboxBlockEntity}, {@code JukeboxSongPlayer}) on 1.12.2's block and tile. For
 * {@linkplain JukeboxSongs#custom custom} songs always: any stack with {@code jukebox_playable} goes in, its sound and
 * description reach clients by packet, a note rises every second, the jukebox gives a signal of 15 while the song lasts
 * and stops one second after its length, hoppers put it in and take it out. For 1.12.2's and the backports' own discs
 * only when a backport of 1.19.4 or later asks ({@link #modernDiscs}); else they stay 1.12.2's.
 *
 * <p>1.12.2's tile does not tick: every jukebox is remembered as Forge gathers its capabilities and ticked after its
 * world. The time played is in the tile's Forge data ({@link #KEY}), so it is saved. A disc put in by another mod
 * straight into the tile starts on the next tick; one that loads with the world goes on where it was, or stays silent.
 *
 * @since 1.9.0
 */
public final class Jukeboxes {

    public static final String CHANNEL = "backportcore_song";
    static final String KEY = BackportCore.MOD_ID + ":jukebox";
    /** Wild Update Backport's own state, before it used this class: read once. */
    private static final String OLD_KEY = "wildupdatebackport:jukebox";
    private static final ResourceLocation CAPABILITY = new ResourceLocation(BackportCore.MOD_ID, "jukebox");
    /** 26.4's {@code SONG_END_PADDING_TICKS}. */
    public static final int END_PADDING = 20;
    /** 1.12.2's level event range. */
    private static final double RANGE = 64.0D;

    /** Answers whether a jukebox is in 26.4's playlist mode (Game Drops Backport). */
    public interface Playlist {
        boolean at(World world, BlockPos jukebox);
    }

    /** Asks a backport's setting, each time. */
    public interface Setting {
        boolean on();
    }

    /** Set by the client: plays a song at a jukebox. */
    public interface ClientHandler {
        void play(BlockPos pos, String sound, @Nullable JsonElement description);
    }

    public static volatile ClientHandler client;

    private static SimpleNetworkWrapper channel;
    private static volatile Setting modern;
    private static volatile Playlist playlist;
    /** A custom song was played in this game, with no pack to say one could be. */
    private static volatile boolean seen;

    private static final Set<TileEntityJukebox> TILES = Collections.synchronizedSet(
            Collections.newSetFromMap(new WeakHashMap<TileEntityJukebox, Boolean>()));
    /** The stack each jukebox held when last looked at (server thread). */
    private static final Map<TileEntityJukebox, ItemStack> LAST = new WeakHashMap<TileEntityJukebox, ItemStack>();

    private Jukeboxes() {
    }

    /** Core's pre-init. */
    public static void init() {
        channel = NetworkRegistry.INSTANCE.newSimpleChannel(CHANNEL);
        channel.registerMessage(Play.Handler.class, Play.class, 0, Side.CLIENT);
        MinecraftForge.EVENT_BUS.register(new Events());
    }

    /** A backport of 1.19.4 or later: 1.12.2's discs and the backports' get the whole jukebox too, while {@code on}. */
    public static void modernDiscs(Setting on) {
        modern = on;
    }

    /** The backport with 26.4's playlists: where the note rises a block higher. */
    public static void playlists(Playlist p) {
        playlist = p;
    }

    private static boolean modern() {
        Setting s = modern;
        return s != null && s.on();
    }

    /** @return true when this class runs the jukebox for this stack */
    private static boolean mine(ItemStack stack) {
        return modern() || JukeboxSongs.custom(stack);
    }

    // ---- what plays

    private static NBTTagCompound data(TileEntityJukebox te) {
        NBTTagCompound forge = te.getTileData();
        if (!forge.hasKey(KEY, 10)) {
            NBTTagCompound d = new NBTTagCompound();
            if (forge.hasKey(OLD_KEY, 10)) {
                NBTTagCompound old = forge.getCompoundTag(OLD_KEY);
                d.setBoolean("Playing", old.getBoolean("IsPlaying"));
                d.setLong("Ticks", Math.max(0L, old.getLong("TickCount") - old.getLong("RecordStartTick")));
                forge.removeTag(OLD_KEY);
            }
            forge.setTag(KEY, d);
        }
        return forge.getCompoundTag(KEY);
    }

    /** {@code JukeboxSongPlayer.isPlaying}: true until the song's length is over. */
    public static boolean isPlaying(@Nullable TileEntity te) {
        return te instanceof TileEntityJukebox && !((TileEntityJukebox) te).getRecord().isEmpty()
                && mine(((TileEntityJukebox) te).getRecord()) && data((TileEntityJukebox) te).getBoolean("Playing");
    }

    /** @return the ticks the song has played ({@code ticks_since_song_started}) */
    public static long ticks(TileEntityJukebox te) {
        return data(te).getLong("Ticks");
    }

    /**
     * {@code JukeboxBlockEntity.setTheItem} with a disc: puts one of the stack in and plays it from its start, for every
     * client near. What was in is gone (a playlist has taken it).
     */
    public static void insert(World world, BlockPos pos, ItemStack stack) {
        insert(world, pos, stack, false);
    }

    /** @param used by a player's click, whose game event {@code GameEventEmitters} sends */
    private static void insert(World world, BlockPos pos, ItemStack stack, boolean used) {
        TileEntity tile = world.getTileEntity(pos);
        IBlockState state = world.getBlockState(pos);
        if (!(tile instanceof TileEntityJukebox) || state.getBlock() != Blocks.JUKEBOX) {
            return;
        }
        ItemStack one = stack.copy();
        one.setCount(1);
        ((BlockJukebox) Blocks.JUKEBOX).insertRecord(world, pos, state, one);
        TileEntityJukebox te = (TileEntityJukebox) tile;
        LAST.put(te, te.getRecord());
        sound(world, pos, one);
        if (mine(one)) {
            start(te);
            if (!used) {
                GameEvents.emit(world, GameEvent.JUKEBOX_PLAY, pos, GameEventContext.of(world.getBlockState(pos)));
            }
        }
    }

    /** {@code splitTheItem}: takes the disc out without dropping it, and the song stops. */
    public static ItemStack extract(World world, BlockPos pos) {
        TileEntity tile = world.getTileEntity(pos);
        if (!(tile instanceof TileEntityJukebox) || ((TileEntityJukebox) tile).getRecord().isEmpty()) {
            return ItemStack.EMPTY;
        }
        TileEntityJukebox te = (TileEntityJukebox) tile;
        ItemStack out = te.getRecord();
        te.setRecord(ItemStack.EMPTY);
        LAST.put(te, ItemStack.EMPTY);
        boolean playing = data(te).getBoolean("Playing");
        IBlockState state = world.getBlockState(pos);
        if (state.getBlock() == Blocks.JUKEBOX) {
            world.setBlockState(pos, state.withProperty(BlockJukebox.HAS_RECORD, false), 2);
        }
        if (!playing) {
            silence(world, pos); // 1.12.2 does not know whether a disc is still heard
        }
        stop(te, playing);
        return out;
    }

    /** Level event 1010 with a song: to the clients near, the stack's own sound. */
    public static void sound(World world, BlockPos pos, ItemStack stack) {
        if (!JukeboxSongs.custom(stack)) {
            world.playEvent(null, 1010, pos, Item.getIdFromItem(stack.getItem()));
            return;
        }
        JukeboxSongs.Song song = JukeboxSongs.song(stack);
        if (song == null) {
            silence(world, pos);
            return;
        }
        seen = true;
        channel.sendToAllAround(new Play(pos, song.soundEvent.toString(), song.description),
                new NetworkRegistry.TargetPoint(world.provider.getDimension(), pos.getX(), pos.getY(), pos.getZ(), RANGE));
        com.exiledradio.backportcore.join.JoinSongs.play(world, pos, song, RANGE);
    }

    /** Level event 1011: the clients near stop the song, and parrots stop dancing. */
    private static void silence(World world, BlockPos pos) {
        world.playEvent(1010, pos, 0);
        com.exiledradio.backportcore.join.JoinSongs.stop(world, pos);
    }

    private static void start(TileEntityJukebox te) {
        NBTTagCompound d = data(te);
        d.setBoolean("Playing", true);
        d.setLong("Ticks", 0L);
        changed(te);
    }

    private static void stop(TileEntityJukebox te, boolean over) {
        com.exiledradio.backportcore.join.JoinSongs.stop(te.getWorld(), te.getPos());
        if (!over && !te.getTileData().hasKey(KEY, 10) && !te.getTileData().hasKey(OLD_KEY, 10)) {
            return; // 1.12.2's own disc: nothing kept
        }
        NBTTagCompound d = data(te);
        boolean was = d.getBoolean("Playing");
        d.setBoolean("Playing", false);
        d.setLong("Ticks", 0L);
        if (over) {
            GameEvents.emit(te.getWorld(), GameEvent.JUKEBOX_STOP_PLAY, te.getPos(),
                    GameEventContext.of(te.getWorld().getBlockState(te.getPos())));
            silence(te.getWorld(), te.getPos());
        }
        if (was) {
            changed(te);
        }
    }

    /** {@code onSongChanged}. */
    private static void changed(TileEntityJukebox te) {
        te.getWorld().notifyNeighborsOfStateChange(te.getPos(), Blocks.JUKEBOX, false);
        te.markDirty();
    }

    /** One tick of {@code JukeboxSongPlayer.tick}. */
    public static void tick(TileEntityJukebox te) {
        ItemStack record = te.getRecord();
        ItemStack before = LAST.put(te, record);
        if (before != null && before != record) {
            // Another mod, or 1.12.2's own code, put it in or took it out.
            if (!record.isEmpty() && mine(record) && JukeboxSongs.playable(record)) {
                start(te);
            } else {
                stop(te, false);
            }
        }
        if (record.isEmpty() || !mine(record) || !data(te).getBoolean("Playing")) {
            return;
        }
        World world = te.getWorld();
        NBTTagCompound d = data(te);
        long ticks = d.getLong("Ticks");
        int length = JukeboxSongs.lengthTicks(record);
        if (length >= 0 && ticks >= length + END_PADDING) {
            stop(te, true);
            return;
        }
        if (ticks % 20L == 0L) {
            if (ticks > 0L) {
                // The first came with the disc.
                GameEvents.emit(world, GameEvent.JUKEBOX_PLAY, te.getPos(), GameEventContext.of(world.getBlockState(te.getPos())));
            }
            note(world, te.getPos());
            world.markChunkDirty(te.getPos(), te);
        }
        d.setLong("Ticks", ticks + 1L);
    }

    /** {@code spawnMusicParticles}: one note, its color one of four. */
    private static void note(World world, BlockPos p) {
        if (world instanceof WorldServer) {
            Playlist list = playlist;
            double y = p.getY() + 1.2F + (list != null && list.at(world, p) ? 1.0D : 0.0D);
            float color = (float) world.rand.nextInt(4) / 24.0F;
            ((WorldServer) world).spawnParticle(EnumParticleTypes.NOTE, p.getX() + 0.5D, y, p.getZ() + 0.5D, 0, color, 0.0D, 0.0D, 1.0D);
        }
    }

    // ---- the signal (patch P192)

    /** {@code BlockJukebox.canProvidePower}: 1.12.2's answer until a song of today's can play. */
    public static boolean isSource(boolean given) {
        return given || modern() || seen || JukeboxSongs.packSongs();
    }

    /**
     * {@code BlockJukebox.getWeakPower}: 15 while a song plays. A source is no "normal cube" in 1.12.2 and would stop
     * passing on the power that reaches it; today's jukebox still does.
     */
    public static int power(int given, IBlockAccess world, BlockPos pos) {
        if (!isSource(false)) {
            return given;
        }
        int conducted = world instanceof World ? ((World) world).getStrongPower(pos) : 0;
        return Math.max(Math.max(given, conducted), isPlaying(world.getTileEntity(pos)) ? 15 : 0);
    }

    /** {@code BlockJukebox.isSideSolid}: a source's sides are not solid to Forge; a jukebox's stay so. */
    public static boolean sideSolid(boolean given) {
        return given || isSource(false);
    }

    // ---- events

    public static final class Events {

        @SubscribeEvent
        public void attach(AttachCapabilitiesEvent<TileEntity> event) {
            if (event.getObject() instanceof TileEntityJukebox) {
                TileEntityJukebox te = (TileEntityJukebox) event.getObject();
                TILES.add(te);
                event.addCapability(CAPABILITY, new Provider(te));
            }
        }

        @SubscribeEvent
        public void tick(TickEvent.WorldTickEvent event) {
            if (event.phase != TickEvent.Phase.END || event.world.isRemote) {
                return;
            }
            List<TileEntityJukebox> tiles;
            synchronized (TILES) {
                if (TILES.isEmpty()) {
                    return;
                }
                tiles = new ArrayList<TileEntityJukebox>(TILES);
            }
            for (TileEntityJukebox te : tiles) {
                if (te.isInvalid() && te.getWorld() == event.world && com.exiledradio.backportcore.join.JoinSongs.any()) {
                    com.exiledradio.backportcore.join.JoinSongs.stop(event.world, te.getPos());
                }
                if (te.getWorld() == event.world && !te.isInvalid() && event.world.isBlockLoaded(te.getPos())
                        && event.world.getTileEntity(te.getPos()) == te) {
                    Jukeboxes.tick(te);
                }
            }
        }

        /** {@code JukeboxPlayable.tryInsertIntoJukebox}. A disc of 1.12.2's own song is its item's to put in. */
        @SubscribeEvent
        public void use(PlayerInteractEvent.RightClickBlock event) {
            World world = event.getWorld();
            ItemStack stack = event.getItemStack();
            if (stack.isEmpty() || !JukeboxSongs.custom(stack) || event.getUseBlock() == Event.Result.DENY
                    || event.getEntityPlayer().isSpectator()) {
                return;
            }
            IBlockState state = world.getBlockState(event.getPos());
            if (state.getBlock() != Blocks.JUKEBOX || state.getValue(BlockJukebox.HAS_RECORD)) {
                return;
            }
            EntityPlayer player = event.getEntityPlayer();
            if (player.isSneaking() || !JukeboxSongs.playable(stack)) {
                // 26.4 asks no block of a sneaking player with an item; 1.12.2's disc would put itself in.
                if (stack.getItem() instanceof net.minecraft.item.ItemRecord) {
                    event.setUseItem(Event.Result.DENY);
                }
                return;
            }
            if (!world.isRemote) {
                insert(world, event.getPos(), stack, true);
                if (!player.capabilities.isCreativeMode) {
                    stack.shrink(1);
                }
                player.addStat(StatList.RECORD_PLAYED);
            }
            event.setCanceled(true);
            event.setCancellationResult(EnumActionResult.SUCCESS);
        }
    }

    // ---- hoppers

    private static final class Provider implements ICapabilityProvider {

        private final TileEntityJukebox te;
        private final Slot slot;

        Provider(TileEntityJukebox te) {
            this.te = te;
            this.slot = new Slot(te);
        }

        @Override
        public boolean hasCapability(@Nonnull Capability<?> capability, @Nullable EnumFacing facing) {
            return capability == CapabilityItemHandler.ITEM_HANDLER_CAPABILITY
                    && (modern() || JukeboxSongs.packSongs() || JukeboxSongs.custom(this.te.getRecord()));
        }

        @Nullable
        @Override
        public <T> T getCapability(@Nonnull Capability<T> capability, @Nullable EnumFacing facing) {
            return hasCapability(capability, facing) ? CapabilityItemHandler.ITEM_HANDLER_CAPABILITY.cast(this.slot) : null;
        }
    }

    /** One slot: a disc goes in when it is empty ({@code canPlaceItem}) and plays; taking it out stops it. */
    private static final class Slot implements IItemHandler {

        private final TileEntityJukebox te;

        Slot(TileEntityJukebox te) {
            this.te = te;
        }

        @Override
        public int getSlots() {
            return 1;
        }

        @Nonnull
        @Override
        public ItemStack getStackInSlot(int slot) {
            return mine(this.te.getRecord()) ? this.te.getRecord() : ItemStack.EMPTY;
        }

        @Nonnull
        @Override
        public ItemStack insertItem(int slot, @Nonnull ItemStack stack, boolean simulate) {
            World world = this.te.getWorld();
            if (slot != 0 || world == null || !isItemValid(slot, stack) || !this.te.getRecord().isEmpty()
                    || world.getBlockState(this.te.getPos()).getBlock() != Blocks.JUKEBOX) {
                return stack;
            }
            if (!simulate) {
                insert(world, this.te.getPos(), stack);
            }
            ItemStack rest = stack.copy();
            rest.shrink(1);
            return rest;
        }

        @Nonnull
        @Override
        public ItemStack extractItem(int slot, int amount, boolean simulate) {
            if (slot != 0 || amount <= 0 || this.te.getWorld() == null || getStackInSlot(0).isEmpty()) {
                return ItemStack.EMPTY;
            }
            return simulate ? this.te.getRecord().copy() : extract(this.te.getWorld(), this.te.getPos());
        }

        @Override
        public int getSlotLimit(int slot) {
            return 1;
        }

        @Override
        public boolean isItemValid(int slot, @Nonnull ItemStack stack) {
            return mine(stack) && JukeboxSongs.playable(stack);
        }
    }

    // ---- network

    /** Level event 1010 for a song no 1.12.2 item stands for. */
    public static final class Play implements IMessage {
        BlockPos pos = BlockPos.ORIGIN;
        String sound = "";
        String description = "";

        public Play() {
        }

        Play(BlockPos pos, String sound, @Nullable JsonElement description) {
            this.pos = pos;
            this.sound = sound;
            this.description = description == null ? "" : description.toString();
        }

        @Override
        public void fromBytes(ByteBuf buf) {
            this.pos = BlockPos.fromLong(buf.readLong());
            this.sound = ByteBufUtils.readUTF8String(buf);
            this.description = ByteBufUtils.readUTF8String(buf);
        }

        @Override
        public void toBytes(ByteBuf buf) {
            buf.writeLong(this.pos.toLong());
            ByteBufUtils.writeUTF8String(buf, this.sound);
            ByteBufUtils.writeUTF8String(buf, this.description);
        }

        public static final class Handler implements IMessageHandler<Play, IMessage> {
            @Override
            public IMessage onMessage(Play message, MessageContext ctx) {
                ClientHandler handler = client;
                if (handler != null) {
                    JsonElement d = message.description.isEmpty() ? null : new JsonParser().parse(message.description);
                    handler.play(message.pos, message.sound, d);
                }
                return null;
            }
        }
    }
}
