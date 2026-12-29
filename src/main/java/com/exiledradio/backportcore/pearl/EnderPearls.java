package com.exiledradio.backportcore.pearl;

import com.exiledradio.backportcore.BackportCore;
import com.exiledradio.backportcore.presentation.Presentation;

import net.minecraft.entity.Entity;
import net.minecraft.entity.EntityList;
import net.minecraft.entity.EntityLivingBase;
import net.minecraft.entity.item.EntityEnderPearl;
import net.minecraft.entity.monster.EntityEndermite;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.entity.player.EntityPlayerMP;
import net.minecraft.entity.projectile.EntityThrowable;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.nbt.NBTTagList;
import net.minecraft.server.MinecraftServer;
import net.minecraft.tileentity.TileEntityEndGateway;
import net.minecraft.util.DamageSource;
import net.minecraft.util.math.ChunkPos;
import net.minecraft.util.math.RayTraceResult;
import net.minecraft.world.EnumDifficulty;
import net.minecraft.world.World;
import net.minecraft.world.WorldServer;
import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.common.util.Constants;
import net.minecraftforge.common.util.ITeleporter;
import net.minecraftforge.event.entity.EntityJoinWorldEvent;
import net.minecraftforge.event.entity.ProjectileImpactEvent;
import net.minecraftforge.event.entity.living.EnderTeleportEvent;
import net.minecraftforge.event.world.WorldEvent;
import net.minecraftforge.fml.common.FMLCommonHandler;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.fml.common.ObfuscationReflectionHelper;
import net.minecraftforge.fml.common.eventhandler.EventPriority;
import net.minecraftforge.fml.common.eventhandler.SubscribeEvent;
import net.minecraftforge.fml.common.gameevent.PlayerEvent;
import net.minecraftforge.fml.common.gameevent.TickEvent;
import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;

import java.lang.reflect.Field;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.IdentityHashMap;
import java.util.Iterator;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.function.BooleanSupplier;

/**
 * Today's thrown ender pearl (26.x {@code ThrownEnderpearl}, from 1.21.2), the parts a stasis chamber needs:
 * <ul>
 *   <li><b>The owner by UUID.</b> 1.12.2 keeps the thrower by object and saves only its name, so a pearl loses its owner
 *       when it is reloaded in another dimension than the owner's. The owner's UUID is kept in the pearl's own data
 *       ({@value #OWNER}) and the owner is found in any dimension ({@code findOwnerIncludingDeadPlayer}).</li>
 *   <li><b>Owner death.</b> A pearl whose owner is dead vanishes only while {@code enderPearlsVanishOnDeath} is on
 *       (1.20.2), and not while the owner is leaving the End through its credits ({@code wonGame}); patch P181.</li>
 *   <li><b>Landing.</b> The owner is teleported from any dimension ({@code isAllowedToTeleportOwner}: in the pearl's
 *       dimension a living owner that is not asleep, from another one any living owner), keeping its rotation, with
 *       today's 5% endermite (monsters spawning, not peaceful), portal cooldown and 5 damage.</li>
 *   <li><b>Saved with the player.</b> When the owner logs out, or the server stops, the owner's pearls leave the world
 *       and are saved in the player's data ({@value #STASH}, 1.21.2's {@code ender_pearls}); logging in puts them
 *       back where they were, in their dimension, and loads their chunks.</li>
 *   <li><b>Chunk loading.</b> While its owner is online, a pearl keeps the 3 by 3 chunks around it loaded and ticking
 *       (1.21.2's {@code ender_pearl} ticket, radius 2: entity-ticking at the pearl, block-ticking around it), as a
 *       Forge ticket that ends 40 ticks after the pearl last renewed it, and keeps its dimension loaded.</li>
 * </ul>
 * The rest of the pearl's tick (today's drag and gravity order, bubble columns, blocks without a collision box) is in
 * {@link ThrowableHooks}, patch P180.
 *
 * <p>On while a backport of 1.21.2 or later is installed, or while a switch given to {@link #require} is on.
 *
 * @since 1.9.0
 */
@Mod.EventBusSubscriber(modid = BackportCore.MOD_ID)
public final class EnderPearls {

    private static final Logger LOG = LogManager.getLogger("Backport Core");

    /** The owner's UUID in the pearl's {@code ForgeData}. */
    public static final String OWNER = "backportcore:ender_pearl_owner";
    /** The player's pearls in the player's {@code ForgeData}, while the player is away. */
    public static final String STASH = "backportcore:ender_pearls";
    /** A stashed pearl's dimension. */
    public static final String DIMENSION = "backportcore:ender_pearl_dimension";
    /** The game rule (1.20.2, Tricky Trials' rule table). */
    public static final String VANISH_RULE = "enderPearlsVanishOnDeath";
    /** 26.x {@code TicketType.ENDER_PEARL}'s timeout. */
    public static final int TICKET_TICKS = 40;

    private static final List<BooleanSupplier> SWITCHES = new CopyOnWriteArrayList<BooleanSupplier>();
    /** Each online owner's pearls ({@code ServerPlayer.enderPearls}). */
    private static final Map<UUID, Set<EntityEnderPearl>> PEARLS = new HashMap<UUID, Set<EntityEnderPearl>>();

    private static Field thrower;
    private static Field perlThrower;
    private static Field invulnerableDimensionChange;
    private static Field queuedEndExit;

    private EnderPearls() {
    }

    /**
     * Puts today's pearls behind a mod's own switch (a backport's setting, or a test). Once any mod has, they are on
     * while one of the switches is on.
     */
    public static void require(BooleanSupplier enabled) {
        SWITCHES.add(enabled);
    }

    /** @return true once a mod has given a switch ({@link #require}) */
    public static boolean switched() {
        return !SWITCHES.isEmpty();
    }

    /** @return true while today's pearls are on: a required switch is on, or with none, a backport of 1.21.2 or later is installed */
    public static boolean on() {
        if (SWITCHES.isEmpty()) {
            return Presentation.installedNewest().isAtLeast("1.21.2");
        }
        for (BooleanSupplier s : SWITCHES) {
            if (s.getAsBoolean()) {
                return true;
            }
        }
        return false;
    }

    // ------------------------------------------------------------------------------------------
    // The owner
    // ------------------------------------------------------------------------------------------

    /** @return the owner's UUID kept in the pearl, or null */
    public static UUID ownerId(EntityThrowable pearl) {
        NBTTagCompound data = pearl.getEntityData();
        return data.hasUniqueId(OWNER) ? data.getUniqueId(OWNER) : null;
    }

    /**
     * The owner in any dimension, dead players included ({@code findOwnerIncludingDeadPlayer}).
     *
     * @return the owner, or null when it is offline or gone
     */
    public static Entity owner(EntityThrowable pearl) {
        UUID id = ownerId(pearl);
        if (id == null || pearl.world.isRemote) {
            return pearl.getThrower();
        }
        MinecraftServer server = pearl.world.getMinecraftServer();
        if (server == null) {
            return null;
        }
        EntityPlayerMP player = server.getPlayerList().getPlayerByUUID(id);
        return player != null ? player : server.getEntityFromUuid(id);
    }

    /** A new pearl keeps its thrower's UUID; one already owned (loaded, or through a portal) keeps its own. */
    @SubscribeEvent
    public static void joinWorld(EntityJoinWorldEvent event) {
        if (event.getWorld().isRemote || !(event.getEntity() instanceof EntityEnderPearl)) {
            return;
        }
        EntityEnderPearl pearl = (EntityEnderPearl) event.getEntity();
        if (ownerId(pearl) == null) {
            EntityLivingBase t = pearl.getThrower();
            if (t != null) {
                pearl.getEntityData().setUniqueId(OWNER, t.getUniqueID());
            }
        }
    }

    /**
     * P181, {@code EntityEnderPearl.onUpdate}'s {@code getThrower()}. 1.12.2 then removes the pearl when that is a dead
     * player. Today: the owner is found by UUID wherever it is, and a dead owner removes the pearl only under
     * {@code enderPearlsVanishOnDeath}; a living owner online renews the pearl's chunk ticket.
     *
     * @return a dead player to remove the pearl, else null so it ticks on (switched off: 1.12.2's thrower)
     */
    public static EntityLivingBase throwerForTick(EntityEnderPearl pearl) {
        if (pearl.world.isRemote || !on()) {
            return pearl.getThrower();
        }
        Entity owner = owner(pearl);
        if (owner instanceof EntityLivingBase) {
            setThrower(pearl, (EntityLivingBase) owner);
        }
        if (owner instanceof EntityPlayerMP) {
            EntityPlayerMP player = (EntityPlayerMP) owner;
            if (!player.isEntityAlive() && !leavingEnd(player) && vanishOnDeath(player.world)) {
                return player;
            }
            if (!pearl.isDead) {
                register(player.getUniqueID(), pearl);
                PearlTickets.renew((WorldServer) pearl.world, pearl);
            }
        }
        return null;
    }

    static boolean vanishOnDeath(World world) {
        return !world.getGameRules().hasRule(VANISH_RULE) || world.getGameRules().getBoolean(VANISH_RULE);
    }

    /** 1.12.2's {@code queuedEndExit}, today's {@code wonGame}: the player is in the End's credits. */
    private static boolean leavingEnd(EntityPlayerMP player) {
        try {
            if (queuedEndExit == null) {
                queuedEndExit = ObfuscationReflectionHelper.findField(EntityPlayerMP.class, "field_193110_cw");
            }
            return queuedEndExit.getBoolean(player);
        } catch (Exception e) {
            // Unknown counts as not leaving.
            return false;
        }
    }

    private static void setThrower(EntityThrowable pearl, EntityLivingBase owner) {
        try {
            if (thrower == null) {
                thrower = ObfuscationReflectionHelper.findField(EntityThrowable.class, "field_70192_c");
                perlThrower = ObfuscationReflectionHelper.findField(EntityEnderPearl.class, "field_181555_c");
            }
            if (thrower.get(pearl) != owner) {
                thrower.set(pearl, owner);
            }
            if (pearl instanceof EntityEnderPearl && perlThrower.get(pearl) != null && perlThrower.get(pearl) != owner) {
                perlThrower.set(pearl, owner);
            }
        } catch (Exception e) {
            LOG.warn("Ender pearls: cannot set a pearl's thrower", e);
        }
    }

    private static void register(UUID owner, EntityEnderPearl pearl) {
        Set<EntityEnderPearl> set = PEARLS.get(owner);
        if (set == null) {
            set = Collections.newSetFromMap(new IdentityHashMap<EntityEnderPearl, Boolean>());
            PEARLS.put(owner, set);
        }
        if (set.add(pearl) && set.size() > 8) {
            // Pearls that landed or unloaded since: nothing tells the set they are gone.
            set.removeIf(p -> p.isDead || !p.isAddedToWorld());
        }
    }

    /** @return the player's pearls in the world now ({@code ServerPlayer.getEnderPearls}) */
    public static List<EntityEnderPearl> pearlsOf(EntityPlayerMP player) {
        List<EntityEnderPearl> out = new ArrayList<EntityEnderPearl>();
        Set<EntityEnderPearl> set = PEARLS.get(player.getUniqueID());
        if (set == null) {
            return out;
        }
        for (Iterator<EntityEnderPearl> it = set.iterator(); it.hasNext(); ) {
            EntityEnderPearl p = it.next();
            if (p.isDead || !p.isAddedToWorld() || !player.getUniqueID().equals(ownerId(p))) {
                it.remove();
            } else {
                out.add(p);
            }
        }
        return out;
    }

    // ------------------------------------------------------------------------------------------
    // Landing
    // ------------------------------------------------------------------------------------------

    /**
     * 26.x {@code ThrownEnderpearl.onHit} on the server, in place of 1.12.2's {@code onImpact} (whose own
     * {@link EnderTeleportEvent} is still posted). An end gateway hit is left to 1.12.2, as is the client.
     */
    @SubscribeEvent(priority = EventPriority.LOWEST)
    public static void impact(ProjectileImpactEvent.Throwable event) {
        if (!(event.getThrowable() instanceof EntityEnderPearl) || event.getThrowable().world.isRemote || !on()) {
            return;
        }
        EntityEnderPearl pearl = (EntityEnderPearl) event.getThrowable();
        RayTraceResult hit = event.getRayTraceResult();
        if (hit.typeOfHit == RayTraceResult.Type.BLOCK && pearl.world.getTileEntity(hit.getBlockPos()) instanceof TileEntityEndGateway) {
            return;
        }
        Entity owner = owner(pearl);
        if (hit.entityHit != null) {
            // 1.12.2's pearl passes through its thrower.
            if (hit.entityHit == owner) {
                event.setCanceled(true);
                return;
            }
            hit.entityHit.attackEntityFrom(DamageSource.causeThrownDamage(pearl, owner instanceof EntityLivingBase ? (EntityLivingBase) owner : null), 0.0F);
        }
        event.setCanceled(true);
        land(pearl, owner);
    }

    /** The teleport and the pearl's end, once it has hit something. */
    static void land(EntityEnderPearl pearl, Entity owner) {
        WorldServer world = (WorldServer) pearl.world;
        double x = pearl.posX;
        double y = pearl.posY;
        double z = pearl.posZ;
        if (owner != null && allowedToTeleport(owner, world)) {
            if (owner instanceof EntityPlayerMP) {
                EntityPlayerMP player = (EntityPlayerMP) owner;
                if (player.connection != null && player.connection.getNetworkManager().isChannelOpen()) {
                    EnderTeleportEvent event = new EnderTeleportEvent(player, x, y, z, 5.0F);
                    if (!MinecraftForge.EVENT_BUS.post(event)) {
                        if (world.rand.nextFloat() < 0.05F && world.getGameRules().getBoolean("doMobSpawning")
                                && world.getDifficulty() != EnumDifficulty.PEACEFUL) {
                            // Today's endermite: in the pearl's world, where the owner stood.
                            EntityEndermite mite = new EntityEndermite(world);
                            mite.setSpawnedByPlayer(true);
                            mite.setLocationAndAngles(player.posX, player.posY, player.posZ, player.rotationYaw, player.rotationPitch);
                            world.spawnEntity(mite);
                        }
                        if (pearl.timeUntilPortal > 0) {
                            player.timeUntilPortal = player.getPortalCooldown();
                        }
                        teleport(player, world, event.getTargetX(), event.getTargetY(), event.getTargetZ());
                        player.fallDistance = 0.0F;
                        hurtThroughDimensionChange(player, event.getAttackDamage());
                    }
                }
            } else if (owner.world == world) {
                owner.setPositionAndUpdate(x, y, z);
                owner.fallDistance = 0.0F;
            }
        }
        pearl.setDead();
    }

    /** {@code ThrownEnderpearl.isAllowedToTeleportOwner}. */
    static boolean allowedToTeleport(Entity owner, World to) {
        if (owner.world.provider.getDimension() == to.provider.getDimension()) {
            return owner instanceof EntityLivingBase
                    ? owner.isEntityAlive() && !(owner instanceof EntityPlayer && ((EntityPlayer) owner).isPlayerSleeping())
                    : owner.isEntityAlive();
        }
        return owner.isEntityAlive();
    }

    /** Today's {@code TeleportTransition} with {@code Relative.ROTATION}: the player keeps where it looks. */
    static void teleport(EntityPlayerMP player, WorldServer to, double x, double y, double z) {
        if (player.isRiding()) {
            player.dismountRidingEntity();
        }
        int dim = to.provider.getDimension();
        if (player.dimension != dim) {
            final float yaw = player.rotationYaw;
            final float pitch = player.rotationPitch;
            player.changeDimension(dim, new ITeleporter() {
                @Override
                public void placeEntity(World world, Entity entity, float y0) {
                    entity.setLocationAndAngles(x, y, z, yaw, pitch);
                    entity.motionX = entity.motionY = entity.motionZ = 0.0D;
                }
            });
        }
        player.connection.setPlayerLocation(x, y, z, player.rotationYaw, player.rotationPitch);
    }

    /** Today's pearl damage reaches a player changing dimension ({@code isInvulnerableTo}'s ender pearl exception). */
    private static void hurtThroughDimensionChange(EntityPlayerMP player, float damage) {
        boolean was = false;
        try {
            if (invulnerableDimensionChange == null) {
                invulnerableDimensionChange = ObfuscationReflectionHelper.findField(EntityPlayerMP.class, "field_184851_cj");
            }
            was = invulnerableDimensionChange.getBoolean(player);
            invulnerableDimensionChange.setBoolean(player, false);
        } catch (Exception ignored) {
            // the damage is then only lost while the player changes dimension, as in 1.12.2
        }
        try {
            player.attackEntityFrom(DamageSource.FALL, damage);
        } finally {
            if (was) {
                try {
                    invulnerableDimensionChange.setBoolean(player, true);
                } catch (Exception ignored) {
                    // set above
                }
            }
        }
    }

    // ------------------------------------------------------------------------------------------
    // Saved with the player
    // ------------------------------------------------------------------------------------------

    /** Runs before 1.12.2 writes the player's data ({@code PlayerList.playerLoggedOut}). */
    @SubscribeEvent
    public static void loggedOut(PlayerEvent.PlayerLoggedOutEvent event) {
        if (event.player instanceof EntityPlayerMP && on()) {
            stash((EntityPlayerMP) event.player);
        }
    }

    /** Before the server saves its players and worlds: every online player's pearls go with the player. */
    public static void serverStopping() {
        MinecraftServer server = FMLCommonHandler.instance().getMinecraftServerInstance();
        if (server != null && on()) {
            for (EntityPlayerMP player : new ArrayList<EntityPlayerMP>(server.getPlayerList().getPlayers())) {
                stash(player);
            }
        }
        PEARLS.clear();
        PearlTickets.clear();
    }

    /**
     * 1.21.2's {@code saveEnderPearls} and {@code PlayerList.remove}: the player's pearls are written to its data and
     * leave their worlds.
     *
     * @return how many pearls were stashed
     */
    public static int stash(EntityPlayerMP player) {
        List<EntityEnderPearl> pearls = pearlsOf(player);
        if (pearls.isEmpty()) {
            return 0;
        }
        NBTTagCompound data = player.getEntityData();
        NBTTagList list = data.getTagList(STASH, Constants.NBT.TAG_COMPOUND);
        int n = 0;
        for (EntityEnderPearl pearl : pearls) {
            NBTTagCompound tag = new NBTTagCompound();
            if (pearl.writeToNBTOptional(tag)) {
                tag.setInteger(DIMENSION, pearl.world.provider.getDimension());
                list.appendTag(tag);
                n++;
            }
            pearl.world.removeEntity(pearl);
        }
        PEARLS.remove(player.getUniqueID());
        if (list.tagCount() > 0) {
            data.setTag(STASH, list);
        }
        return n;
    }

    /** 1.21.2's {@code loadAndSpawnEnderPearls}, after the player has joined. */
    @SubscribeEvent
    public static void loggedIn(PlayerEvent.PlayerLoggedInEvent event) {
        if (event.player instanceof EntityPlayerMP) {
            restore((EntityPlayerMP) event.player);
        }
    }

    /** @return how many pearls came back into their worlds */
    public static int restore(EntityPlayerMP player) {
        NBTTagCompound data = player.getEntityData();
        if (!data.hasKey(STASH)) {
            return 0;
        }
        NBTTagList list = data.getTagList(STASH, Constants.NBT.TAG_COMPOUND);
        data.removeTag(STASH);
        MinecraftServer server = player.getServer();
        int n = 0;
        for (int i = 0; i < list.tagCount(); i++) {
            NBTTagCompound tag = list.getCompoundTagAt(i);
            int dim = tag.getInteger(DIMENSION);
            WorldServer world = server == null ? null : server.getWorld(dim);
            if (world == null) {
                LOG.warn("Ender pearls: no dimension {} for {}'s pearl, skipped", dim, player.getName());
                continue;
            }
            NBTTagList pos = tag.getTagList("Pos", Constants.NBT.TAG_DOUBLE);
            ChunkPos chunk = new ChunkPos((int) Math.floor(pos.getDoubleAt(0)) >> 4, (int) Math.floor(pos.getDoubleAt(2)) >> 4);
            // 1.12.2 only spawns into a loaded chunk: today's order (spawn, then ticket) the other way round.
            PearlTickets.place(world, chunk, tag.getUniqueId("UUID"));
            Entity pearl = EntityList.createEntityFromNBT(tag, world);
            Entity same = pearl == null ? null : world.getEntityFromUuid(pearl.getUniqueID());
            if (same != null && same.isDead) {
                // The stashed pearl itself, removed at logout but not yet swept from the world (a relog within a tick).
                world.removeEntityDangerously(same);
                same = null;
            }
            if (pearl == null || same != null || !world.spawnEntity(pearl)) {
                LOG.warn("Ender pearls: failed to spawn {}'s pearl in dimension {}, skipped", player.getName(), dim);
                continue;
            }
            if (pearl instanceof EntityEnderPearl) {
                register(player.getUniqueID(), (EntityEnderPearl) pearl);
                setThrower((EntityThrowable) pearl, player);
            }
            n++;
        }
        return n;
    }

    @SubscribeEvent
    public static void worldTick(TickEvent.WorldTickEvent event) {
        if (event.phase == TickEvent.Phase.END && !event.world.isRemote) {
            PearlTickets.expire((WorldServer) event.world);
        }
    }

    @SubscribeEvent
    public static void worldUnload(WorldEvent.Unload event) {
        if (!event.getWorld().isRemote) {
            PearlTickets.unload((WorldServer) event.getWorld());
        }
    }
}
