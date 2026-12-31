package com.exiledradio.backportcore.pose;

import com.exiledradio.backportcore.BackportCore;
import com.exiledradio.backportcore.CoreConfig;
import com.google.common.collect.MapMaker;

import net.minecraft.block.BlockLiquid;
import net.minecraft.block.material.Material;
import net.minecraft.block.state.IBlockState;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.entity.player.EntityPlayerMP;
import net.minecraft.potion.Potion;
import net.minecraft.server.MinecraftServer;
import net.minecraft.util.ResourceLocation;
import net.minecraft.util.math.BlockPos;
import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.fml.client.event.ConfigChangedEvent;
import net.minecraftforge.fml.common.FMLCommonHandler;
import net.minecraftforge.fml.common.Loader;
import net.minecraftforge.fml.common.LoaderState;
import net.minecraftforge.fml.common.eventhandler.EventPriority;
import net.minecraftforge.fml.common.eventhandler.SubscribeEvent;
import net.minecraftforge.fml.common.gameevent.PlayerEvent;
import net.minecraftforge.fml.relauncher.Side;

import java.util.Collections;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.BooleanSupplier;

/**
 * 1.13's swimming, as one rule any backport can switch on, like {@link Crawling}: a player who sprints with their eyes
 * under water starts swimming, and keeps swimming while sprinting anywhere in water (1.14.4's
 * {@code Entity.updateSwimming}); a swimmer takes the swimming pose (0.6 x 0.6, eyes 0.4), moves 1.13's way in water
 * ({@link SwimMovement}) and sprints by 1.14's rules on their own client ({@code client.SwimmingClient}). Never while
 * flying, riding or in spectator mode.
 *
 * <h2>Who decides</h2>
 * <ul>
 *   <li>A backport calls {@link PoseRules#enableSwimming} in pre-init with its owner id and its switch (Update Aquatic
 *       Backport: {@code swimming.enabled}). <b>With several, swimming is on while any one of their switches is on.</b>
 *       Each switch gives the server's value on a client, and the backport requires itself on both sides.</li>
 *   <li>With no backport asking, Core's own {@code movement.swimming} decides (default on, as every version since
 *       1.13). The server sends its value at login to each client with this library (1.6.1 or later), and only those
 *       players swim: a client without it would be pulled back by every move the server checks against the small
 *       box. A client on a server that has not said does not swim.</li>
 *   <li>An Update Aquatic Backport built before this rule (before 1.4.0) brings its own swimming rules and movement:
 *       this one then stands aside entirely, so nothing is applied twice.</li>
 * </ul>
 */
public final class Swimming {

    /** Core's own switch's owner id, as {@link #on(String)} answers it. */
    public static final String CORE = BackportCore.MOD_ID;

    private static final Map<String, BooleanSupplier> OWNERS = new ConcurrentHashMap<String, BooleanSupplier>();
    /** Players swimming right now, by identity (a world's client and server copies share an entity id). */
    private static final Set<EntityPlayer> SWIMMING = Collections.newSetFromMap(new MapMaker().weakKeys().<EntityPlayer, Boolean>makeMap());
    /** Server: players whose client has this library and was sent Core's switch (they may swim by it). */
    private static final Set<UUID> CORE_CLIENTS = Collections.newSetFromMap(new ConcurrentHashMap<UUID, Boolean>());

    /** Client: the connected server's {@code movement.swimming}; null while not connected. */
    private static volatile Boolean serverSwitch;

    /** @return whether a player is in water, for swimming */
    public static boolean inWater(EntityPlayer player) {
        return wet(player);
    }

    /**
     * 1.12.2 looks for water 0.4 above the feet, which in the 0.6 tall swimming box is its middle: a swimmer at the surface
     * counted as out of the water with the feet still in it, and stood up. Since 1.13 the feet decide.
     */
    private static boolean wet(EntityPlayer player) {
        return player.isInWater() || SWIMMING.contains(player) && feetInWater(player);
    }

    private static boolean feetInWater(EntityPlayer player) {
        double feet = player.getEntityBoundingBox().minY + 0.001D;
        BlockPos pos = new BlockPos(player.posX, feet, player.posZ);
        IBlockState state = player.world.getBlockState(pos);
        if (state.getMaterial() != Material.WATER) {
            return false;
        }
        if (!(state.getBlock() instanceof BlockLiquid) || player.world.getBlockState(pos.up()).getMaterial() == Material.WATER) {
            return true;
        }
        return feet < pos.getY() + 1.0D - BlockLiquid.getLiquidHeightPercent(state.getValue(BlockLiquid.LEVEL));
    }

    private static Boolean legacy;
    private static Potion dolphinsGrace;
    private static Potion slowFalling;

    private static final PoseRules RULES = new PoseRules() {
        @Override
        public boolean enabled() {
            return on();
        }

        @Override
        public void tick(EntityPlayer player) {
            boolean can = allowed(player) && player.isSprinting() && wet(player) && !player.isRiding()
                    && !player.capabilities.isFlying && !player.isSpectator();
            boolean now = SWIMMING.contains(player) ? can : can && eyesInWater(player);
            if (now) {
                SWIMMING.add(player);
            } else {
                SWIMMING.remove(player);
            }
        }

        @Override
        public boolean isSwimming(EntityPlayer player) {
            return SWIMMING.contains(player);
        }
    };

    private Swimming() {
    }

    /** From Backport Core's pre-init: the rule and its movement go to the engine, off until someone's switch is on. */
    public static void init() {
        Poses.register(RULES);
        Poses.registerMovement(new SwimMovement());
        MinecraftForge.EVENT_BUS.register(new Events());
    }

    /** From Backport Core's post-init: the effects that change swimming, when Update Aquatic Backport has them. */
    public static void postInit() {
        dolphinsGrace = uaEffect("dolphins_grace");
        slowFalling = uaEffect("slow_falling");
    }

    /** Update Aquatic's effect: {@code minecraft:<name>}, or {@code updateaquaticbackport:<name>} from an older jar. */
    private static Potion uaEffect(String name) {
        Potion p = Potion.REGISTRY.getObject(new ResourceLocation("minecraft", name));
        return p != null ? p : Potion.REGISTRY.getObject(new ResourceLocation("updateaquaticbackport", name));
    }

    static synchronized void enable(String owner, BooleanSupplier on) {
        if (owner == null || on == null) {
            throw new IllegalArgumentException("Backport Core: swimming needs an owner and a switch");
        }
        OWNERS.put(owner, on);
    }

    // ------------------------------------------------------------------------------------------------
    // Switches
    // ------------------------------------------------------------------------------------------------

    /**
     * @return true while swimming is on: some backport that asked for it has its switch on, or none asked and Core's
     * own switch is on (the server's, on a client). Off while an older Update Aquatic Backport swims by its own rules.
     */
    public static boolean on() {
        if (legacy()) {
            return false;
        }
        if (OWNERS.isEmpty()) {
            return coreSwitch();
        }
        for (BooleanSupplier on : OWNERS.values()) {
            if (on.getAsBoolean()) {
                return true;
            }
        }
        return false;
    }

    /** @return true if this owner's switch is on now; {@link #CORE} answers whether Core's own switch is deciding and on */
    public static boolean on(String owner) {
        if (CORE.equals(owner)) {
            return byCore() && coreSwitch();
        }
        BooleanSupplier on = OWNERS.get(owner);
        return on != null && on.getAsBoolean();
    }

    /** @return true if this owner asked for swimming (whatever its switch says) */
    public static boolean asked(String owner) {
        return OWNERS.containsKey(owner);
    }

    /** @return true if Core's own {@code movement.swimming} decides: no backport asked and none swims by its own rules */
    public static boolean byCore() {
        return OWNERS.isEmpty() && !legacy();
    }

    /** @return Core's switch: on a client's own thread the connected server's value (off until it says), else the config */
    private static boolean coreSwitch() {
        Boolean server = serverSwitch;
        if (server != null && FMLCommonHandler.instance().getEffectiveSide() == Side.CLIENT) {
            return server;
        }
        return CoreConfig.movement.swimming;
    }

    /**
     * @return true if an Update Aquatic Backport from before this rule is installed: it registers its own swimming
     * rules and movement, and never asks here
     */
    static boolean legacy() {
        Boolean known = legacy;
        if (known != null) {
            return known;
        }
        boolean now = Loader.isModLoaded("updateaquaticbackport") && !OWNERS.containsKey("updateaquaticbackport");
        if (Loader.instance().hasReachedState(LoaderState.POSTINITIALIZATION)) {
            legacy = now;
            if (now) {
                BackportCore.LOGGER.info("Swimming: an older Update Aquatic Backport swims by its own rules; Backport Core's stand aside.");
            }
        }
        return now;
    }

    /** @return true if this player may swim by these rules: always with a backport's switch, else only with Core on their client */
    static boolean allowed(EntityPlayer player) {
        if (!byCore() || player.world.isRemote) {
            return true;
        }
        return CORE_CLIENTS.contains(player.getUniqueID());
    }

    // ------------------------------------------------------------------------------------------------
    // The connection
    // ------------------------------------------------------------------------------------------------

    /** Server: this player's client has the library and was told Core's switch. */
    public static void markCoreClient(EntityPlayerMP player) {
        CORE_CLIENTS.add(player.getUniqueID());
    }

    /** Server: the player left. */
    public static void forgetClient(EntityPlayer player) {
        CORE_CLIENTS.remove(player.getUniqueID());
    }

    /** Client: the server's {@code movement.swimming}, or null when not connected (Core's own config counts again). */
    public static void receivedServerSwitch(Boolean on) {
        serverSwitch = on;
    }

    // ------------------------------------------------------------------------------------------------
    // The state
    // ------------------------------------------------------------------------------------------------

    /** @return 1.13's swimming state for this player on this side (false while swimming is off) */
    public static boolean isSwimming(EntityPlayer player) {
        return SWIMMING.contains(player) && on() && !Poses.turned(player);
    }

    /**
     * @return true if the player's eyes are under water: 1.14's {@code areEyesInFluid(WATER)}, through 1.12.2's own
     * test, which Fluidlogged API extends to water held in other blocks
     */
    public static boolean eyesInWater(EntityPlayer player) {
        return player.isInsideOfMaterial(Material.WATER);
    }

    /** @return 1.14's {@code canSwim}: in water with the eyes under too */
    public static boolean canSwim(EntityPlayer player) {
        return player.isInWater() && eyesInWater(player);
    }

    /** @return true while these rules move this player: swimming is on and they may swim by it */
    static boolean moves(EntityPlayer player) {
        return on() && allowed(player);
    }

    /** Core's switch to each player at login, and again when it changes in a game this side hosts. */
    public static final class Events {

        @SubscribeEvent
        public void onLogin(PlayerEvent.PlayerLoggedInEvent event) {
            if (event.player instanceof EntityPlayerMP) {
                PoseNetwork.sendSwimSwitch((EntityPlayerMP) event.player);
            }
        }

        @SubscribeEvent
        public void onLogout(PlayerEvent.PlayerLoggedOutEvent event) {
            forgetClient(event.player);
            CoreMoves.forgetClient(event.player);
        }

        /** After {@code CoreConfig}'s own sync (normal priority). */
        @SubscribeEvent(priority = EventPriority.LOW)
        public void onConfigChanged(ConfigChangedEvent.OnConfigChangedEvent event) {
            MinecraftServer server = FMLCommonHandler.instance().getMinecraftServerInstance();
            if (BackportCore.MOD_ID.equals(event.getModID()) && server != null) {
                server.addScheduledTask(() -> {
                    for (EntityPlayerMP player : server.getPlayerList().getPlayers()) {
                        PoseNetwork.sendSwimSwitch(player);
                    }
                });
            }
        }
    }

    static Potion dolphinsGrace() {
        return dolphinsGrace;
    }

    static Potion slowFalling() {
        return slowFalling;
    }
}
