package com.exiledradio.backportcore.locator;

import com.exiledradio.backportcore.BackportCore;

import io.netty.buffer.ByteBuf;
import net.minecraft.entity.Entity;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.entity.player.EntityPlayerMP;
import net.minecraft.init.Blocks;
import net.minecraft.init.Items;
import net.minecraft.init.MobEffects;
import net.minecraft.inventory.EntityEquipmentSlot;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.scoreboard.ScorePlayerTeam;
import net.minecraft.scoreboard.Team;
import net.minecraft.server.MinecraftServer;
import net.minecraft.util.ResourceLocation;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.text.TextFormatting;
import net.minecraft.world.GameRules;
import net.minecraft.world.World;
import net.minecraft.world.WorldServer;
import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.fml.common.FMLCommonHandler;
import net.minecraftforge.fml.common.eventhandler.SubscribeEvent;
import net.minecraftforge.fml.common.gameevent.PlayerEvent;
import net.minecraftforge.fml.common.gameevent.TickEvent;
import net.minecraftforge.fml.common.network.NetworkRegistry;
import net.minecraftforge.fml.common.network.simpleimpl.IMessage;
import net.minecraftforge.fml.common.network.simpleimpl.IMessageHandler;
import net.minecraftforge.fml.common.network.simpleimpl.MessageContext;
import net.minecraftforge.fml.common.network.simpleimpl.SimpleNetworkWrapper;
import net.minecraftforge.fml.relauncher.Side;

import javax.annotation.Nullable;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.function.Consumer;
import java.util.function.Supplier;

/**
 * 1.21.6's locator bar, the server's half: every player is a waypoint ({@code WaypointTransmitter}) the other players in
 * its world track ({@code ServerWaypointManager}). Within the receiver's view distance a waypoint is its block, beyond it
 * its chunk, past 332 blocks only its angle ({@code makeWaypointConnectionWith}); a connection keeps its kind until it
 * breaks, as vanilla's do. A sneaking or invisible player, one wearing a carved pumpkin or a mob head, and a spectator
 * (but to other spectators) are hidden. Nothing is tracked for a player whose world has the {@code locatorBar} game rule
 * false. Unlike vanilla, a player is sent waypoints only after its client asks ({@link Subscribe}), so players without
 * the bar cost nothing. Since Core 1.5.0.
 */
public final class LocatorBar {

    public static final String CHANNEL = "backportcore_locator";
    /** {@code WaypointTransmitter.REALLY_FAR_DISTANCE}. */
    public static final float REALLY_FAR = 332.0F;
    /** 0.5 degrees, in radians: the change an angle waypoint is resent at. */
    static final float ANGLE_STEP = 0.008726646F;

    private static SimpleNetworkWrapper channel;
    /** For the client self-test: players that are waypoints besides the server's own (fake players). */
    @Nullable
    private static volatile Supplier<List<? extends EntityPlayer>> testSources;
    /** The client's handler for a new set of waypoints; null on a server. */
    private static volatile Consumer<List<Waypoint>> onWaypoints;

    private LocatorBar() {
    }

    /** From Core's pre-init, both sides. */
    public static void init() {
        channel = NetworkRegistry.INSTANCE.newSimpleChannel(CHANNEL);
        channel.registerMessage(SubscribeHandler.class, Subscribe.class, 0, Side.SERVER);
        channel.registerMessage(WaypointsHandler.class, Waypoints.class, 1, Side.CLIENT);
        MinecraftForge.EVENT_BUS.register(new Tracker());
    }

    /** @return how many players asked for waypoints (for the self-tests) */
    public static int subscribers() {
        synchronized (RECEIVERS) {
            return RECEIVERS.size();
        }
    }

    /** Client: asks the server for waypoints, or to stop. */
    public static void subscribe(boolean on) {
        if (channel != null) {
            channel.sendToServer(new Subscribe(on));
        }
    }

    // ---- waypoints ----

    /** {@code TrackedWaypoint.Type}'s three kinds with data. */
    public enum Type {
        /** Its block ({@code Vec3iWaypoint}). */
        BLOCK,
        /** Its chunk ({@code ChunkWaypoint}). */
        CHUNK,
        /** Only its angle from the receiver ({@code AzimuthWaypoint}). */
        ANGLE
    }

    /** One tracked waypoint as sent. */
    public static final class Waypoint {
        public final UUID id;
        public final Type type;
        /** Block x, y, z; chunk x, z (y unused). */
        public final int x, y, z;
        /** Radians, as vanilla's {@code atan2} of the receiver's offset turned clockwise. */
        public final float angle;
        /** The team's RGB color, or -1 for none (the dot then takes the id's color). */
        public final int color;

        public Waypoint(UUID id, Type type, int x, int y, int z, float angle, int color) {
            this.id = id;
            this.type = type;
            this.x = x;
            this.y = y;
            this.z = z;
            this.angle = angle;
            this.color = color;
        }

        @Override
        public boolean equals(Object o) {
            if (!(o instanceof Waypoint)) {
                return false;
            }
            Waypoint w = (Waypoint) o;
            return this.id.equals(w.id) && this.type == w.type && this.x == w.x && this.y == w.y && this.z == w.z
                    && Float.compare(this.angle, w.angle) == 0 && this.color == w.color;
        }

        @Override
        public int hashCode() {
            return this.id.hashCode() * 31 + this.type.ordinal();
        }

        public void write(ByteBuf buf) {
            buf.writeLong(this.id.getMostSignificantBits());
            buf.writeLong(this.id.getLeastSignificantBits());
            buf.writeByte(this.type.ordinal());
            buf.writeInt(this.color);
            switch (this.type) {
                case BLOCK:
                    buf.writeInt(this.x);
                    buf.writeInt(this.y);
                    buf.writeInt(this.z);
                    break;
                case CHUNK:
                    buf.writeInt(this.x);
                    buf.writeInt(this.z);
                    break;
                default:
                    buf.writeFloat(this.angle);
            }
        }

        public static Waypoint read(ByteBuf buf) {
            UUID id = new UUID(buf.readLong(), buf.readLong());
            Type type = Type.values()[buf.readByte() % Type.values().length];
            int color = buf.readInt();
            switch (type) {
                case BLOCK:
                    return new Waypoint(id, type, buf.readInt(), buf.readInt(), buf.readInt(), 0.0F, color);
                case CHUNK:
                    int cx = buf.readInt();
                    return new Waypoint(id, type, cx, 0, buf.readInt(), 0.0F, color);
                default:
                    return new Waypoint(id, type, 0, 0, 0, buf.readFloat(), color);
            }
        }
    }

    // ---- vanilla's rules ----

    /** @return the {@code locatorBar} game rule (true when no backport registered it) */
    public static boolean ruleOn(World world) {
        GameRules rules = world.getGameRules();
        return !rules.hasRule("locatorBar") || rules.getBoolean("locatorBar");
    }

    /**
     * @return true while the player shows on other players' bars ({@code isTransmittingWaypoint}): its transmit range is
     *         cut to 0 while crouching (on the ground, not flying), while invisible and while it wears a carved pumpkin
     *         or a mob head ({@code Waypoint.addHideAttribute})
     */
    public static boolean transmits(EntityPlayer p) {
        if (p.isSneaking() && !p.capabilities.isFlying && !p.isElytraFlying()) {
            return false;
        }
        return !p.isPotionActive(MobEffects.INVISIBILITY) && !hidesOnHead(p.getItemStackFromSlot(EntityEquipmentSlot.HEAD));
    }

    /** The items vanilla gives {@code waypoint_transmit_range_hide}, by name in any namespace (the backports' heads). */
    private static final Set<String> HIDING = new HashSet<String>(Arrays.asList("carved_pumpkin", "skeleton_skull",
            "wither_skeleton_skull", "player_head", "zombie_head", "creeper_head", "dragon_head", "piglin_head"));

    /** @return true for a carved pumpkin or a mob head */
    public static boolean hidesOnHead(ItemStack stack) {
        if (stack.isEmpty()) {
            return false;
        }
        Item item = stack.getItem();
        if (item == Items.SKULL || item == Item.getItemFromBlock(Blocks.PUMPKIN)) {
            return true;
        }
        ResourceLocation name = item.getRegistryName();
        return name != null && HIDING.contains(name.getPath());
    }

    /** {@code doesSourceIgnoreReceiver}: a spectator sees everyone; a spectator, and the vehicle a receiver rides, are not seen. */
    public static boolean ignores(EntityPlayer source, EntityPlayer receiver) {
        if (receiver.isSpectator()) {
            return false;
        }
        return source.isSpectator() || source.getRecursivePassengers().contains(receiver);
    }

    /** @return the team's color as {@code cloneAndAssignStyle} picks it (black is 0x303030), or -1 */
    public static int teamColor(EntityPlayer p) {
        Team team = p.getTeam();
        if (!(team instanceof ScorePlayerTeam)) {
            return -1;
        }
        TextFormatting f = ((ScorePlayerTeam) team).getColor();
        int rgb = rgb(f);
        return rgb == 0 ? 0x303030 : rgb;
    }

    /** @return {@code ChatFormatting.getColor()}: a color's RGB, or -1 for a format or reset */
    static int rgb(@Nullable TextFormatting f) {
        if (f == null || !f.isColor()) {
            return -1;
        }
        switch (f) {
            case BLACK: return 0;
            case DARK_BLUE: return 0x0000AA;
            case DARK_GREEN: return 0x00AA00;
            case DARK_AQUA: return 0x00AAAA;
            case DARK_RED: return 0xAA0000;
            case DARK_PURPLE: return 0xAA00AA;
            case GOLD: return 0xFFAA00;
            case GRAY: return 0xAAAAAA;
            case DARK_GRAY: return 0x555555;
            case BLUE: return 0x5555FF;
            case GREEN: return 0x55FF55;
            case AQUA: return 0x55FFFF;
            case RED: return 0xFF5555;
            case LIGHT_PURPLE: return 0xFF55FF;
            case YELLOW: return 0xFFFF55;
            case WHITE: return 0xFFFFFF;
            default: return -1;
        }
    }

    /** @return the receiver's offset from the source, turned clockwise, as {@code atan2} (radians) */
    static float angle(Entity source, Entity receiver) {
        double dx = receiver.posX - source.posX;
        double dz = receiver.posZ - source.posZ;
        // Vec3.rotateClockwise90: (x, y, z) to (-z, y, x); atan2(z', x').
        return (float) Math.atan2(dx, -dz);
    }

    // ---- server tracking ----

    /** One receiver's connection to one source: its kind and what was last sent. */
    static final class Connection {
        Waypoint sent;

        Connection(Waypoint sent) {
            this.sent = sent;
        }
    }

    /** Players who asked for waypoints, by id, with their connections by source id. */
    static final Map<UUID, Map<UUID, Connection>> RECEIVERS = new HashMap<UUID, Map<UUID, Connection>>();
    /** The set each receiver was sent last; none after a subscribe, so the next is sent even when empty. Under RECEIVERS' lock. */
    static final Map<UUID, List<Waypoint>> LAST_SENT = new HashMap<UUID, List<Waypoint>>();

    /**
     * @return the waypoint {@code source} makes for {@code receiver} this tick ({@code makeWaypointConnectionWith} and
     *         each connection's {@code update} and {@code isBroken}), or null when it is not seen
     */
    @Nullable
    public static Waypoint connect(EntityPlayer source, EntityPlayer receiver, @Nullable Waypoint last, ChunkView view) {
        if (source == receiver || source.ticksExisted <= 1 || !transmits(source) || ignores(source, receiver)) {
            return null;
        }
        int color = teamColor(source);
        BlockPos pos = new BlockPos(source);
        int cx = pos.getX() >> 4;
        int cz = pos.getZ() >> 4;
        boolean far = source.getDistance(receiver) > REALLY_FAR;
        if (last != null && last.color == color) {
            switch (last.type) {
                case BLOCK:
                    // Broken when the source moved more than a block in a tick (a teleport).
                    if (Math.abs(pos.getX() - last.x) + Math.abs(pos.getY() - last.y) + Math.abs(pos.getZ() - last.z) <= 1) {
                        return new Waypoint(source.getUniqueID(), Type.BLOCK, pos.getX(), pos.getY(), pos.getZ(), 0.0F, color);
                    }
                    break;
                case CHUNK:
                    if (Math.max(Math.abs(cx - last.x), Math.abs(cz - last.z)) <= 1 && !view.visible(receiver, last.x, last.z)) {
                        return new Waypoint(source.getUniqueID(), Type.CHUNK, cx, 0, cz, 0.0F, color);
                    }
                    break;
                default:
                    if (!view.visible(receiver, cx, cz) && far) {
                        float a = angle(source, receiver);
                        return new Waypoint(source.getUniqueID(), Type.ANGLE, 0, 0, 0, Math.abs(a - last.angle) > ANGLE_STEP ? a : last.angle, color);
                    }
            }
        }
        if (far) {
            return new Waypoint(source.getUniqueID(), Type.ANGLE, 0, 0, 0, angle(source, receiver), color);
        }
        if (!view.visible(receiver, cx, cz)) {
            return new Waypoint(source.getUniqueID(), Type.CHUNK, cx, 0, cz, 0.0F, color);
        }
        return new Waypoint(source.getUniqueID(), Type.BLOCK, pos.getX(), pos.getY(), pos.getZ(), 0.0F, color);
    }

    /** Whether a chunk is in a receiver's view ({@code isChunkVisible}). */
    public interface ChunkView {
        boolean visible(EntityPlayer receiver, int cx, int cz);
    }

    /** The server's view: the chunks its player chunk map sends the receiver. */
    static final ChunkView SERVER_VIEW = (receiver, cx, cz) -> receiver instanceof EntityPlayerMP && receiver.world instanceof WorldServer
            && ((WorldServer) receiver.world).getPlayerChunkMap().isPlayerWatchingChunk((EntityPlayerMP) receiver, cx, cz);

    /** @return the waypoints {@code receiver} sees now, updating its connections */
    static List<Waypoint> update(EntityPlayerMP receiver, Map<UUID, Connection> connections, List<? extends EntityPlayer> players) {
        Map<UUID, Connection> next = new LinkedHashMap<UUID, Connection>();
        List<Waypoint> out = new ArrayList<Waypoint>();
        if (ruleOn(receiver.world)) {
            for (EntityPlayer source : players) {
                if (source.world != receiver.world) {
                    continue;
                }
                Connection c = connections.get(source.getUniqueID());
                Waypoint w = connect(source, receiver, c == null ? null : c.sent, SERVER_VIEW);
                if (w != null) {
                    next.put(w.id, new Connection(w));
                    out.add(w);
                }
            }
        }
        connections.clear();
        connections.putAll(next);
        return out;
    }

    /** Sends each subscribed player its waypoints when they change. */
    public static final class Tracker {

        @SubscribeEvent
        public void tick(TickEvent.ServerTickEvent event) {
            if (event.phase != TickEvent.Phase.END || RECEIVERS.isEmpty()) {
                return;
            }
            MinecraftServer server = FMLCommonHandler.instance().getMinecraftServerInstance();
            if (server == null) {
                return;
            }
            List<EntityPlayerMP> players = server.getPlayerList().getPlayers();
            List<EntityPlayer> sources = new ArrayList<EntityPlayer>(players);
            Supplier<List<? extends EntityPlayer>> extra = testSources;
            if (extra != null) {
                sources.addAll(extra.get());
            }
            synchronized (RECEIVERS) {
                for (EntityPlayerMP receiver : players) {
                    Map<UUID, Connection> connections = RECEIVERS.get(receiver.getUniqueID());
                    if (connections == null) {
                        LAST_SENT.remove(receiver.getUniqueID());
                        continue;
                    }
                    List<Waypoint> now = update(receiver, connections, sources);
                    List<Waypoint> before = LAST_SENT.get(receiver.getUniqueID());
                    // The first set after a subscribe is always sent, even empty: it is the client's answer.
                    if (before == null || !now.equals(before)) {
                        LAST_SENT.put(receiver.getUniqueID(), now);
                        channel.sendTo(new Waypoints(now), receiver);
                    }
                }
            }
        }

        @SubscribeEvent
        public void loggedOut(PlayerEvent.PlayerLoggedOutEvent event) {
            synchronized (RECEIVERS) {
                RECEIVERS.remove(event.player.getUniqueID());
                LAST_SENT.remove(event.player.getUniqueID());
            }
        }

        @SubscribeEvent
        public void changedDimension(PlayerEvent.PlayerChangedDimensionEvent event) {
            // The client's world, and with it its waypoints, is new: send them again.
            synchronized (RECEIVERS) {
                LAST_SENT.remove(event.player.getUniqueID());
            }
        }

        @SubscribeEvent
        public void respawn(PlayerEvent.PlayerRespawnEvent event) {
            synchronized (RECEIVERS) {
                LAST_SENT.remove(event.player.getUniqueID());
            }
        }
    }

    // ---- packets ----

    /** Client to server: send me waypoints (or stop). */
    public static final class Subscribe implements IMessage {
        boolean on;

        public Subscribe() {
        }

        Subscribe(boolean on) {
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

    /** Server to client: every waypoint the player sees now. */
    public static final class Waypoints implements IMessage {
        List<Waypoint> waypoints;

        public Waypoints() {
        }

        Waypoints(List<Waypoint> waypoints) {
            this.waypoints = waypoints;
        }

        @Override
        public void fromBytes(ByteBuf buf) {
            int n = Math.min(buf.readUnsignedShort(), 4096);
            this.waypoints = new ArrayList<Waypoint>(n);
            for (int i = 0; i < n; i++) {
                this.waypoints.add(Waypoint.read(buf));
            }
        }

        @Override
        public void toBytes(ByteBuf buf) {
            int n = Math.min(this.waypoints.size(), 4096);
            buf.writeShort(n);
            for (int i = 0; i < n; i++) {
                this.waypoints.get(i).write(buf);
            }
        }
    }

    public static final class SubscribeHandler implements IMessageHandler<Subscribe, IMessage> {
        @Override
        public IMessage onMessage(Subscribe message, MessageContext ctx) {
            EntityPlayerMP player = ctx.getServerHandler().player;
            UUID id = player.getUniqueID();
            synchronized (RECEIVERS) {
                if (message.on) {
                    if (!RECEIVERS.containsKey(id)) {
                        RECEIVERS.put(id, new HashMap<UUID, Connection>());
                    }
                } else {
                    RECEIVERS.remove(id);
                }
                // Answered on the next tick, even with nothing to show.
                LAST_SENT.remove(id);
            }
            BackportCore.LOGGER.debug("Locator bar: {} {}", player.getName(), message.on ? "subscribed" : "unsubscribed");
            return null;
        }
    }

    public static final class WaypointsHandler implements IMessageHandler<Waypoints, IMessage> {
        @Override
        public IMessage onMessage(Waypoints message, MessageContext ctx) {
            Consumer<List<Waypoint>> handler = onWaypoints;
            if (handler != null) {
                handler.accept(message.waypoints);
            }
            return null;
        }
    }

    /** For Core's self-tests: {@link #testSources}. */
    public static void setSourcesForTests(Supplier<List<? extends EntityPlayer>> value) {
        testSources = value;
    }

    /** The client's locator bar takes the waypoints the server sends. */
    public static void setWaypointHandler(Consumer<List<Waypoint>> value) {
        onWaypoints = value;
    }
}
