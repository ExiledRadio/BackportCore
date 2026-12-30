package com.exiledradio.backportcore.advancement;

import com.exiledradio.backportcore.BackportCore;
import com.exiledradio.backportcore.predicate.ModernPredicates;
import com.exiledradio.backportcore.settings.Family;
import com.exiledradio.backportcore.util.ResourceIds;

import net.minecraft.block.state.IBlockState;
import net.minecraft.entity.Entity;
import net.minecraft.entity.effect.EntityLightningBolt;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.entity.player.EntityPlayerMP;
import net.minecraft.item.ItemStack;
import net.minecraft.tileentity.TileEntity;
import net.minecraft.util.DamageSource;
import net.minecraft.util.math.AxisAlignedBB;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Vec3d;
import net.minecraft.world.Explosion;
import net.minecraft.world.WorldServer;
import net.minecraft.world.storage.loot.ILootContainer;
import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.event.entity.EntityStruckByLightningEvent;
import net.minecraftforge.event.entity.player.FillBucketEvent;
import net.minecraftforge.event.entity.player.PlayerContainerEvent;
import net.minecraftforge.event.entity.player.PlayerInteractEvent;
import net.minecraftforge.event.world.ExplosionEvent;
import net.minecraftforge.fluids.FluidUtil;
import net.minecraftforge.fml.common.ObfuscationReflectionHelper;
import net.minecraftforge.fml.common.eventhandler.Event;
import net.minecraftforge.fml.common.eventhandler.EventPriority;
import net.minecraftforge.fml.common.eventhandler.SubscribeEvent;
import net.minecraftforge.fml.common.gameevent.TickEvent;

import javax.annotation.Nullable;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Collections;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.WeakHashMap;

/**
 * Today's advancement triggers by what fires them, for {@code backportcore:modern} criteria. Core fires those vanilla
 * 1.12.2 can cause ({@code lightning_strike}, {@code filled_bucket} for buckets, {@code ride_entity_in_lava},
 * {@code fall_after_explosion}, {@code player_generates_container_loot}); a backport fires the rest from its own
 * content, after declaring them in pre-init with {@link ModernTrigger#handles}. Each method tests a criterion's
 * conditions the way today's trigger does; a condition it does not read makes the criterion false.
 *
 * @since 1.9.0
 */
public final class ModernTriggers {

    private static final ModernTrigger T = ModernTrigger.INSTANCE;

    private ModernTriggers() {
    }

    /** Core's own: before advancements load. */
    public static void register() {
        ModernTrigger.handles("lightning_strike", "filled_bucket", "ride_entity_in_lava", "fall_after_explosion",
                "player_generates_container_loot", "avoid_vibration");
        MinecraftForge.EVENT_BUS.register(new Events());
        NativeTriggers.register();
    }

    // ---- for backports

    /** Triggers with only a player (and 1.13-1.15's location): {@code voluntary_exile}, {@code hero_of_the_village}, {@code avoid_vibration}. */
    public static void player(EntityPlayerMP player, String trigger) {
        T.fire(player, ResourceIds.full(trigger), i -> i.where(player));
    }

    /** {@code shot_crossbow}, {@code filled_bucket}: the item. */
    public static void item(EntityPlayerMP player, String trigger, ItemStack stack) {
        T.fire(player, ResourceIds.full(trigger), i -> i.only("item") && i.item("item", stack));
    }

    /** {@code filled_bucket}: the filled bucket. */
    public static void filledBucket(EntityPlayerMP player, ItemStack filled) {
        item(player, "minecraft:filled_bucket", filled);
    }

    /** {@code target_hit}: the redstone signal and the projectile. */
    public static void targetHit(EntityPlayerMP player, Entity projectile, int signal) {
        T.fire(player, "minecraft:target_hit", i -> i.only("signal_strength", "projectile")
                && i.ints("signal_strength", signal) && i.entity("projectile", projectile, player));
    }

    /** {@code bee_nest_destroyed}: the block, the tool and how many bees were inside. */
    public static void beeNestDestroyed(EntityPlayerMP player, IBlockState state, ItemStack tool, int bees) {
        T.fire(player, "minecraft:bee_nest_destroyed", i -> i.only("block", "item", "num_bees_inside", "bees_inside")
                && i.block("block", state) && i.item("item", tool) && i.ints("num_bees_inside", bees) && i.ints("bees_inside", bees));
    }

    /** {@code slide_down_block}: the block and its state. */
    public static void slideDownBlock(EntityPlayerMP player, IBlockState state) {
        T.fire(player, "minecraft:slide_down_block", i -> i.only("block", "state") && i.block("block", state));
    }

    /** Kill triggers ({@code kill_mob_near_sculk_catalyst}): the entity killed and the killing blow. */
    public static void killed(EntityPlayerMP player, String trigger, Entity killed, DamageSource source) {
        T.fire(player, ResourceIds.full(trigger), i -> i.only("entity", "killing_blow")
                && i.entity("entity", killed, player) && i.damage("killing_blow", source, player));
    }

    /** Item-on-location triggers ({@code allay_drop_item_on_block}): where, and the item. */
    public static void itemOnLocation(EntityPlayerMP player, String trigger, BlockPos pos, ItemStack stack) {
        T.fire(player, ResourceIds.full(trigger), i -> i.only("location", "item")
                && i.location("location", player, player.world, pos, stack) && i.item("item", stack));
    }

    /** {@code thrown_item_picked_up_by_entity}: the thrower, the item and the entity that picked it up. */
    public static void thrownItemPickedUpByEntity(EntityPlayerMP thrower, ItemStack stack, Entity by) {
        T.fire(thrower, "minecraft:thrown_item_picked_up_by_entity", i -> i.only("item", "entity")
                && i.item("item", stack) && i.entity("entity", by, thrower));
    }

    /** Distance triggers ({@code ride_entity_in_lava}): where it started and how far. */
    public static void travelled(EntityPlayerMP player, String trigger, Vec3d start) {
        T.fire(player, ResourceIds.full(trigger), i -> i.only("start_position", "distance") && fromStart(i, player, start));
    }

    /** {@code fall_after_explosion}: where the explosion hit, how far the fall went, and what exploded. */
    public static void fallAfterExplosion(EntityPlayerMP player, Vec3d impact, @Nullable Entity cause) {
        T.fire(player, "minecraft:fall_after_explosion", i -> i.only("start_position", "distance", "cause")
                && fromStart(i, player, impact) && i.entity("cause", cause, player));
    }

    /** {@code spear_mobs}: how many mobs one lunge hit. */
    public static void spearMobs(EntityPlayerMP player, int count) {
        T.fire(player, "minecraft:spear_mobs", i -> i.only("count")
                && (!i.conditions.has("count") || i.conditions.get("count").isJsonPrimitive() && i.conditions.get("count").getAsInt() == count));
    }

    /** {@code channeled_lightning}: the entities a bolt hit. Core fires it for a bolt given a {@link #lightningCause}. */
    public static void channeledLightning(EntityPlayerMP player, Collection<? extends Entity> victims) {
        T.fire(player, "minecraft:channeled_lightning", i -> i.only("victims") && i.entities("victims", victims, player));
    }

    /** {@code recipe_crafted}-style triggers ({@code crafter_recipe_crafted}): the recipe and what went in. */
    public static void recipeCrafted(EntityPlayerMP player, String trigger, @Nullable String recipe, List<ItemStack> inputs) {
        T.fire(player, ResourceIds.full(trigger), i -> ModernTrigger.Events.crafted(i, recipe == null ? "" : recipe, inputs));
    }

    /** {@code player_generates_container_loot}: the loot table a player opened (brushed blocks, a backport's containers). */
    public static void containerLoot(EntityPlayerMP player, String table) {
        String id = ResourceIds.full(table);
        T.fire(player, "minecraft:player_generates_container_loot", i -> i.only("loot_table")
                && i.conditions.has("loot_table") && sameTable(id, ResourceIds.full(i.conditions.get("loot_table").getAsString())));
    }

    /** A backport's own copy of today's table ({@code trailsandtalesbackport:archaeology/desert_well}) is today's. */
    private static boolean sameTable(String have, String want) {
        if (have.equals(want)) {
            return true;
        }
        int c = have.indexOf(':');
        return want.startsWith("minecraft:") && Family.get(have.substring(0, c)) != null
                && have.substring(c + 1).equals(want.substring("minecraft:".length()));
    }

    /** The player a bolt was called down by (a channeling trident): Core fires {@code channeled_lightning} as it strikes. */
    public static void lightningCause(EntityLightningBolt bolt, EntityPlayerMP player) {
        synchronized (BOLTS) {
            bolt(bolt).cause = player;
        }
    }

    private static boolean fromStart(ModernTrigger.Instance i, EntityPlayerMP player, Vec3d start) {
        return (!i.conditions.has("start_position") || i.conditions.get("start_position").isJsonObject()
                && ModernPredicates.location(i.conditions.getAsJsonObject("start_position"), player.world, new BlockPos(start), i.format))
                && (!i.conditions.has("distance") || i.conditions.get("distance").isJsonObject()
                && ModernPredicates.distance(i.conditions.getAsJsonObject("distance"), start, new Vec3d(player.posX, player.posY, player.posZ)));
    }

    // ---- lightning

    /** What Core knows of a living bolt. */
    private static final class Bolt {
        final Set<Entity> struck = Collections.newSetFromMap(Collections.synchronizedMap(new WeakHashMap<Entity, Boolean>()));
        final List<Entity> hitNow = new ArrayList<Entity>();
        @Nullable
        EntityPlayerMP cause;
    }

    /** Where an explosion last pushed a player, what exploded, and the tick. */
    private static final Map<EntityPlayerMP, Object[]> BLASTS = Collections.synchronizedMap(new WeakHashMap<EntityPlayerMP, Object[]>());

    /**
     * An explosion a backport makes without 1.12.2's {@code Explosion} (a wind charge's burst) pushed this player:
     * a fall that starts at or below here fires {@code fall_after_explosion}.
     */
    public static void explosionHit(EntityPlayerMP player, @Nullable Entity cause) {
        if (!player.isSpectator() && T.waiting(player, "minecraft:fall_after_explosion")) {
            BLASTS.put(player, new Object[] {new Vec3d(player.posX, player.posY, player.posZ), cause, player.ticksExisted});
        }
    }

    private static final Map<EntityLightningBolt, Bolt> BOLTS = Collections.synchronizedMap(new WeakHashMap<EntityLightningBolt, Bolt>());

    private static Bolt bolt(EntityLightningBolt bolt) {
        Bolt b = BOLTS.get(bolt);
        if (b == null) {
            b = new Bolt();
            BOLTS.put(bolt, b);
            ModernPredicates.STRUCK.put(bolt, b.struck);
        }
        return b;
    }

    /** The events behind Core's own triggers. */
    public static final class Events {

        /** Bucket uses waiting a tick: the player, the hand's slot and the inventory as it was. */
        private final Map<EntityPlayerMP, ItemStack[]> buckets = Collections.synchronizedMap(new WeakHashMap<EntityPlayerMP, ItemStack[]>());
        private final Map<EntityPlayerMP, Vec3d> falling = Collections.synchronizedMap(new WeakHashMap<EntityPlayerMP, Vec3d>());
        private final Map<EntityPlayerMP, Vec3d> lava = Collections.synchronizedMap(new WeakHashMap<EntityPlayerMP, Vec3d>());
        /** A loot container a player just used, and its table. */
        private final Map<EntityPlayerMP, Object[]> opening = Collections.synchronizedMap(new WeakHashMap<EntityPlayerMP, Object[]>());

        // -- lightning_strike, channeled_lightning

        @SubscribeEvent(priority = EventPriority.LOWEST, receiveCanceled = false)
        public void onStruck(EntityStruckByLightningEvent event) {
            if (event.getLightning() != null && !event.getEntity().world.isRemote) {
                synchronized (BOLTS) {
                    Bolt b = bolt(event.getLightning());
                    b.struck.add(event.getEntity());
                    b.hitNow.add(event.getEntity());
                }
            }
        }

        @SubscribeEvent
        public void onWorldTick(TickEvent.WorldTickEvent event) {
            if (event.phase != TickEvent.Phase.END || !(event.world instanceof WorldServer)) {
                return;
            }
            WorldServer world = (WorldServer) event.world;
            List<EntityLightningBolt> ended = new ArrayList<EntityLightningBolt>();
            synchronized (BOLTS) {
                for (Entity e : world.weatherEffects) {
                    if (e instanceof EntityLightningBolt && !e.isDead) {
                        bolt((EntityLightningBolt) e);
                    }
                }
                for (Map.Entry<EntityLightningBolt, Bolt> b : BOLTS.entrySet()) {
                    if (b.getKey().world != world) {
                        continue;
                    }
                    if (b.getValue().cause != null && !b.getValue().hitNow.isEmpty()) {
                        channeledLightning(b.getValue().cause, new ArrayList<Entity>(b.getValue().hitNow));
                    }
                    b.getValue().hitNow.clear();
                    if (b.getKey().isDead) {
                        ended.add(b.getKey());
                    }
                }
            }
            for (EntityLightningBolt bolt : ended) {
                strike(world, bolt);
                synchronized (BOLTS) {
                    BOLTS.remove(bolt);
                    ModernPredicates.STRUCK.remove(bolt);
                }
            }
        }

        /** As today's bolt ends: each player within 256 blocks, with the living entities near it that it did not hit. */
        private static void strike(WorldServer world, EntityLightningBolt bolt) {
            List<EntityPlayerMP> near = new ArrayList<EntityPlayerMP>();
            for (EntityPlayer p : world.playerEntities) {
                if (p instanceof EntityPlayerMP && p.getDistance(bolt) < 256.0F && T.waiting((EntityPlayerMP) p, "minecraft:lightning_strike")) {
                    near.add((EntityPlayerMP) p);
                }
            }
            if (near.isEmpty()) {
                return;
            }
            Set<Entity> struck;
            synchronized (BOLTS) {
                Bolt b = BOLTS.get(bolt);
                struck = b == null ? Collections.<Entity>emptySet() : new HashSet<Entity>(b.struck);
            }
            List<Entity> bystanders = new ArrayList<Entity>();
            AxisAlignedBB box = new AxisAlignedBB(bolt.posX - 15, bolt.posY - 15, bolt.posZ - 15, bolt.posX + 15, bolt.posY + 6 + 15, bolt.posZ + 15);
            for (Entity e : world.getEntitiesWithinAABBExcludingEntity(bolt, box)) {
                if (!e.isDead && !struck.contains(e)) {
                    bystanders.add(e);
                }
            }
            for (EntityPlayerMP player : near) {
                T.fire(player, "minecraft:lightning_strike", i -> i.only("lightning", "bystander")
                        && i.entity("lightning", bolt, player) && (!i.conditions.has("bystander") || anyOf(i, bystanders, player)));
            }
        }

        private static boolean anyOf(ModernTrigger.Instance i, List<Entity> entities, EntityPlayerMP player) {
            for (Entity e : entities) {
                if (i.entity("bystander", e, player)) {
                    return true;
                }
            }
            return false;
        }

        // -- filled_bucket

        @SubscribeEvent(priority = EventPriority.LOWEST, receiveCanceled = false)
        public void onBucket(FillBucketEvent event) {
            if (!(event.getEntityPlayer() instanceof EntityPlayerMP) || event.getWorld().isRemote) {
                return;
            }
            EntityPlayerMP player = (EntityPlayerMP) event.getEntityPlayer();
            if (!T.waiting(player, "minecraft:filled_bucket")) {
                return;
            }
            if (event.getResult() == Event.Result.ALLOW) {
                if (!event.getFilledBucket().isEmpty()) {
                    filledBucket(player, event.getFilledBucket());
                }
                return;
            }
            // Vanilla's bucket fills after the event: compare the inventory next tick.
            ItemStack[] before = new ItemStack[player.inventory.getSizeInventory()];
            for (int s = 0; s < before.length; s++) {
                before[s] = player.inventory.getStackInSlot(s).copy();
            }
            this.buckets.put(player, before);
        }

        // -- ride_entity_in_lava, fall_after_explosion, filled_bucket (next tick)

        @SubscribeEvent
        public void onPlayerTick(TickEvent.PlayerTickEvent event) {
            if (event.phase != TickEvent.Phase.END || !(event.player instanceof EntityPlayerMP)) {
                return;
            }
            EntityPlayerMP player = (EntityPlayerMP) event.player;
            ItemStack[] before = this.buckets.remove(player);
            if (before != null) {
                for (int s = 0; s < before.length && s < player.inventory.getSizeInventory(); s++) {
                    ItemStack now = player.inventory.getStackInSlot(s);
                    if (!now.isEmpty() && FluidUtil.getFluidContained(now) != null
                            && (!ItemStack.areItemStacksEqual(now, before[s]))) {
                        filledBucket(player, now);
                        break;
                    }
                }
            }
            Vec3d here = new Vec3d(player.posX, player.posY, player.posZ);
            Entity vehicle = player.getRidingEntity();
            if (vehicle != null && vehicle.isInLava()) {
                Vec3d start = this.lava.get(player);
                if (start == null) {
                    this.lava.put(player, here);
                } else {
                    travelled(player, "minecraft:ride_entity_in_lava", start);
                }
            } else {
                this.lava.remove(player);
            }
            Object[] blast = BLASTS.get(player);
            if (player.fallDistance > 0.0F) {
                if (!this.falling.containsKey(player)) {
                    this.falling.put(player, here);
                    if (blast != null && ((Vec3d) blast[0]).y <= here.y) {
                        fallAfterExplosion(player, (Vec3d) blast[0], (Entity) blast[1]);
                    }
                }
            } else if (player.onGround || player.isInWater() || player.capabilities.isFlying) {
                this.falling.remove(player);
                if (blast != null && player.ticksExisted > (Integer) blast[2]) {
                    BLASTS.remove(player);
                }
            }
        }

        @SubscribeEvent(priority = EventPriority.LOWEST, receiveCanceled = false)
        public void onExplosion(ExplosionEvent.Detonate event) {
            Entity cause = exploder(event.getExplosion());
            for (Entity e : event.getAffectedEntities()) {
                if (e instanceof EntityPlayerMP) {
                    explosionHit((EntityPlayerMP) e, cause);
                }
            }
        }

        // -- player_generates_container_loot

        @SubscribeEvent(priority = EventPriority.LOWEST, receiveCanceled = false)
        public void onUseBlock(PlayerInteractEvent.RightClickBlock event) {
            if (event.getEntityPlayer() instanceof EntityPlayerMP && !event.getWorld().isRemote) {
                TileEntity te = event.getWorld().getTileEntity(event.getPos());
                remember((EntityPlayerMP) event.getEntityPlayer(), te);
            }
        }

        @SubscribeEvent(priority = EventPriority.LOWEST, receiveCanceled = false)
        public void onUseEntity(PlayerInteractEvent.EntityInteract event) {
            if (event.getEntityPlayer() instanceof EntityPlayerMP && !event.getWorld().isRemote) {
                remember((EntityPlayerMP) event.getEntityPlayer(), event.getTarget());
            }
        }

        private void remember(EntityPlayerMP player, @Nullable Object container) {
            if (container instanceof ILootContainer && ((ILootContainer) container).getLootTable() != null
                    && T.waiting(player, "minecraft:player_generates_container_loot")) {
                this.opening.put(player, new Object[] {container, ((ILootContainer) container).getLootTable().toString()});
            }
        }

        @SubscribeEvent
        public void onOpen(PlayerContainerEvent.Open event) {
            if (!(event.getEntityPlayer() instanceof EntityPlayerMP)) {
                return;
            }
            EntityPlayerMP player = (EntityPlayerMP) event.getEntityPlayer();
            Object[] o = this.opening.remove(player);
            if (o != null && ((ILootContainer) o[0]).getLootTable() == null) {
                containerLoot(player, (String) o[1]);
            }
        }
    }

    @Nullable
    private static Entity exploder(Explosion explosion) {
        try {
            return ObfuscationReflectionHelper.getPrivateValue(Explosion.class, explosion, "field_77283_e");
        } catch (RuntimeException e) {
            BackportCore.LOGGER.debug("Explosion source not read", e);
            return null;
        }
    }
}
