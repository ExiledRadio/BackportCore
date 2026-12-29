package com.exiledradio.backportcore.gameevent;

import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.WeakHashMap;

import com.exiledradio.backportcore.BackportCore;
import com.exiledradio.backportcore.asm.Asm;

import net.minecraft.entity.Entity;
import net.minecraft.entity.EntityLivingBase;
import net.minecraft.entity.IProjectile;
import net.minecraft.entity.effect.EntityLightningBolt;
import net.minecraft.entity.item.EntityArmorStand;
import net.minecraft.entity.item.EntityBoat;
import net.minecraft.entity.item.EntityEnderEye;
import net.minecraft.entity.item.EntityItemFrame;
import net.minecraft.entity.item.EntityMinecart;
import net.minecraft.entity.item.EntityTNTPrimed;
import net.minecraft.entity.monster.EntityEvoker;
import net.minecraft.entity.monster.EntityVex;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.entity.player.EntityPlayerMP;
import net.minecraft.entity.projectile.EntityArrow;
import net.minecraft.entity.projectile.EntityEvokerFangs;
import net.minecraft.entity.projectile.EntityPotion;
import net.minecraft.entity.projectile.EntityThrowable;
import net.minecraft.init.Blocks;
import net.minecraft.init.Items;
import net.minecraft.init.PotionTypes;
import net.minecraft.inventory.EntityEquipmentSlot;
import net.minecraft.item.EnumAction;
import net.minecraft.item.Item;
import net.minecraft.item.ItemArmor;
import net.minecraft.item.ItemElytra;
import net.minecraft.item.ItemShears;
import net.minecraft.item.ItemShield;
import net.minecraft.item.ItemSkull;
import net.minecraft.item.ItemStack;
import net.minecraft.potion.PotionUtils;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.RayTraceResult;
import net.minecraft.util.math.Vec3d;
import net.minecraft.world.World;
import net.minecraft.world.WorldServer;
import net.minecraftforge.common.IShearable;
import net.minecraftforge.event.entity.EntityJoinWorldEvent;
import net.minecraftforge.event.entity.EntityMountEvent;
import net.minecraftforge.event.entity.ProjectileImpactEvent;
import net.minecraftforge.event.entity.living.EnderTeleportEvent;
import net.minecraftforge.event.entity.living.LivingDamageEvent;
import net.minecraftforge.event.entity.living.LivingDeathEvent;
import net.minecraftforge.event.entity.living.LivingEntityUseItemEvent;
import net.minecraftforge.event.entity.living.LivingEquipmentChangeEvent;
import net.minecraftforge.event.entity.living.LivingSpawnEvent;
import net.minecraftforge.event.entity.player.AttackEntityEvent;
import net.minecraftforge.event.entity.player.PlayerInteractEvent;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.fml.common.eventhandler.EventPriority;
import net.minecraftforge.fml.common.eventhandler.SubscribeEvent;
import net.minecraftforge.fml.common.gameevent.TickEvent;

/**
 * Game events of what happens to entities and what they use: damage, death, items used and worn, riding, projectiles,
 * spawning. {@link GameEventEmitters} lists them all.
 */
@Mod.EventBusSubscriber(modid = BackportCore.MOD_ID)
public final class EntityEmitters {

    /** Entities a player or projectile hit this tick that no death event covers (paintings, frames, vehicles, armor stands). */
    private static final List<Hit> HITS = new ArrayList<Hit>();
    /** Mobs a spawner is spawning ({@code LivingSpawnEvent.SpecialSpawn}), until they join the world. */
    private static final Set<Entity> FROM_SPAWNERS = Collections.newSetFromMap(Collections.synchronizedMap(new WeakHashMap<Entity, Boolean>()));
    /** Per entity eating chorus fruit: where it stood the tick it finishes (the teleport's origin). */
    private static final Map<Entity, Vec3d> CHORUS = Collections.synchronizedMap(new WeakHashMap<Entity, Vec3d>());
    /** Players a lethal hit landed on while holding a totem, with the totems in their hands before it. */
    private static final Map<EntityPlayerMP, Integer> TOTEMS = Collections.synchronizedMap(new WeakHashMap<EntityPlayerMP, Integer>());
    /** Fire next to where a water potion broke, checked at the tick's end (1.20.2's extinguishing). */
    private static final List<Doused> DOUSED = new ArrayList<Doused>();
    /** Lightning bolts already emitted. */
    private static final Set<Entity> BOLTS = Collections.newSetFromMap(Collections.synchronizedMap(new WeakHashMap<Entity, Boolean>()));

    private EntityEmitters() {
    }

    @SubscribeEvent(priority = EventPriority.LOWEST)
    public static void interactEntity(PlayerInteractEvent.EntityInteract event) {
        if (event.isCanceled() || event.getWorld().isRemote) {
            return;
        }
        Entity target = event.getTarget();
        ItemStack held = event.getItemStack();
        if (held.getItem() instanceof ItemShears && target instanceof IShearable
                && ((IShearable) target).isShearable(held, event.getWorld(), new BlockPos(target))) {
            GameEventEmitters.emit(event.getWorld(), GameEvent.SHEAR, GameEventEmitters.at(target), event.getEntityPlayer(), null);
        } else if (target instanceof EntityItemFrame) {
            // 1.19's ItemFrame.interact: putting an item in or turning it is a block change; an empty hand at an
            // empty frame does nothing.
            if (!held.isEmpty() || !((EntityItemFrame) target).getDisplayedItem().isEmpty()) {
                GameEventEmitters.emit(event.getWorld(), GameEvent.BLOCK_CHANGE, GameEventEmitters.at(target), event.getEntityPlayer(), null);
            }
        } else {
            GameEventEmitters.emit(event.getWorld(), GameEvent.ENTITY_INTERACT, GameEventEmitters.at(target), event.getEntityPlayer(), null);
        }
    }

    @SubscribeEvent(priority = EventPriority.LOWEST)
    public static void attack(AttackEntityEvent event) {
        if (!event.isCanceled()) {
            hit(event.getTarget(), event.getEntityPlayer());
        }
    }

    @SubscribeEvent(priority = EventPriority.LOWEST)
    public static void damage(LivingDamageEvent event) {
        EntityLivingBase e = event.getEntityLiving();
        if (!event.isCanceled() && event.getAmount() > 0.0F && !e.world.isRemote) {
            GameEventEmitters.emit(e.world, GameEvent.ENTITY_DAMAGE, GameEventEmitters.at(e), event.getSource().getTrueSource(), null);
            if (e instanceof EntityPlayerMP && event.getAmount() >= e.getHealth() && totemsHeld(e) > 0 && GameEvents.isAtLeast("1.20")) {
                // Whether the totem saved them is known once the hit is over (settleTotems()).
                TOTEMS.put((EntityPlayerMP) e, totemsHeld(e));
            }
        }
    }

    @SubscribeEvent(priority = EventPriority.LOWEST)
    public static void death(LivingDeathEvent event) {
        EntityLivingBase e = event.getEntityLiving();
        if (!event.isCanceled() && !e.world.isRemote) {
            GameEventEmitters.emit(e.world, GameEvent.ENTITY_DIE, GameEventEmitters.at(e), e, null);
        }
    }

    @SubscribeEvent
    public static void useStart(LivingEntityUseItemEvent.Start event) {
        EntityLivingBase e = event.getEntityLiving();
        if (!e.world.isRemote) {
            GameEventEmitters.emit(e.world, GameEvent.ITEM_INTERACT_START, GameEventEmitters.at(e), e, null);
        }
    }

    /** Where an entity finishing chorus fruit stands before 1.12.2 teleports it, the same tick. */
    @SubscribeEvent
    public static void useTick(LivingEntityUseItemEvent.Tick event) {
        EntityLivingBase e = event.getEntityLiving();
        if (!e.world.isRemote && event.getDuration() <= 1 && event.getItem().getItem() == Items.CHORUS_FRUIT && GameEvents.active()) {
            CHORUS.put(e, GameEventEmitters.at(e));
        }
    }

    @SubscribeEvent
    public static void useFinish(LivingEntityUseItemEvent.Finish event) {
        EntityLivingBase e = event.getEntityLiving();
        if (e.world.isRemote) {
            return;
        }
        EnumAction action = event.getItem().getItemUseAction();
        if (action == EnumAction.EAT) {
            GameEventEmitters.emit(e.world, GameEvent.EAT, GameEventEmitters.at(e), e, null);
        } else if (action == EnumAction.DRINK) {
            GameEventEmitters.emit(e.world, GameEvent.DRINK, GameEventEmitters.at(e), e, null);
        }
        if (event.getItem().getItem() == Items.CHORUS_FRUIT) {
            // 1.19's ChorusFruitItem: teleport at where the eater stood, when the teleport worked.
            Vec3d from = CHORUS.remove(e);
            if (from != null && from.squareDistanceTo(GameEventEmitters.at(e)) > 1.0E-6D) {
                GameEventEmitters.emit(e.world, GameEvent.TELEPORT, from, e, null);
            }
        }
        if (!"applied".equals(Asm.state("P83"))) {
            // Without P83 only finished uses are heard (P83 posts it for every stop, as 1.19 does).
            GameEventEmitters.emit(e.world, GameEvent.ITEM_INTERACT_FINISH, GameEventEmitters.at(e), e, null);
        }
    }

    @SubscribeEvent(priority = EventPriority.LOWEST)
    public static void equip(LivingEquipmentChangeEvent event) {
        EntityLivingBase e = event.getEntityLiving();
        if (e.world.isRemote || e.ticksExisted < 2) {
            return;
        }
        if (GameEvents.isAtLeast("1.20")) {
            equip120(e, event.getSlot(), event.getFrom(), event.getTo());
            return;
        }
        if (event.getSlot().getSlotType() != EntityEquipmentSlot.Type.ARMOR || event.getTo().isEmpty()) {
            return;
        }
        GameEventEmitters.emit(e.world, GameEvent.EQUIP, GameEventEmitters.at(e), e, null);
    }

    /** 1.20.6's {@code LivingEntity.onEquipItem} (players: {@code doesEmitEquipEvent} only for armor). */
    private static void equip120(EntityLivingBase e, EntityEquipmentSlot slot, ItemStack from, ItemStack to) {
        if ((from.isEmpty() && to.isEmpty()) || ItemStack.areItemStacksEqual(from, to)) {
            return;
        }
        if (e instanceof EntityPlayer && (((EntityPlayer) e).isSpectator() || slot.getSlotType() != EntityEquipmentSlot.Type.ARMOR)) {
            return;
        }
        GameEventEmitters.emit(e.world, isWorn(to) ? GameEvent.EQUIP : GameEvent.UNEQUIP, GameEventEmitters.at(e), e, null);
    }

    /** 1.20's {@code Equipable.get(stack) != null}: armor, elytra, a carved pumpkin, heads, a shield. */
    private static boolean isWorn(ItemStack stack) {
        if (stack.isEmpty()) {
            return false;
        }
        Item item = stack.getItem();
        return item instanceof ItemArmor || item instanceof ItemElytra || item instanceof ItemSkull || item instanceof ItemShield
                || item == Item.getItemFromBlock(Blocks.PUMPKIN)
                || item.getEquipmentSlot(stack) != null;
    }

    /** 1.20's {@code Entity.addPassenger} / {@code removePassenger}: at the vehicle, the rider as the source. */
    @SubscribeEvent(priority = EventPriority.LOWEST)
    public static void mount(EntityMountEvent event) {
        World world = event.getWorldObj();
        if (event.isCanceled() || world == null || world.isRemote || !GameEvents.isAtLeast("1.20")
                || event.getEntityBeingMounted() == null) {
            return;
        }
        GameEventEmitters.emit(world, event.isMounting() ? GameEvent.ENTITY_MOUNT : GameEvent.ENTITY_DISMOUNT,
                GameEventEmitters.at(event.getEntityBeingMounted()),
                event.getEntityMounting(), null);
    }

    @SubscribeEvent(priority = EventPriority.LOWEST)
    public static void teleport(EnderTeleportEvent event) {
        EntityLivingBase e = event.getEntityLiving();
        if (!event.isCanceled() && !e.world.isRemote) {
            GameEventEmitters.emit(e.world, GameEvent.TELEPORT, GameEventEmitters.at(e), e, null);
        }
    }

    /** A spawner's mob, before it joins the world (join() posts its entity_place). */
    @SubscribeEvent(priority = EventPriority.LOWEST)
    public static void spawnerSpawn(LivingSpawnEvent.SpecialSpawn event) {
        if (event.getSpawner() != null && !event.getWorld().isRemote && GameEvents.active()) {
            FROM_SPAWNERS.add(event.getEntityLiving());
        }
    }

    @SubscribeEvent(priority = EventPriority.LOWEST)
    public static void join(EntityJoinWorldEvent event) {
        Entity e = event.getEntity();
        World world = event.getWorld();
        if (event.isCanceled() || world.isRemote || e.ticksExisted > 0) {
            return;
        }
        if (FROM_SPAWNERS.remove(e)) {
            // 1.19's BaseSpawner: entity_place at the mob it spawned.
            GameEventEmitters.emit(world, GameEvent.ENTITY_PLACE, GameEventEmitters.at(e), e, null);
        }
        if (GameEvents.active()) {
            ClickEmitters.entityJoined(e);
        }
        if (e instanceof EntityEnderEye) {
            // 1.19's EnderEyeItem.use: projectile_shoot at the thrower (1.12.2's eye has no owner; it starts at
            // the thrower's middle).
            EntityPlayer thrower = world.getClosestPlayer(e.posX, e.posY, e.posZ, 2.0D, false);
            if (thrower != null) {
                GameEventEmitters.emit(world, GameEvent.PROJECTILE_SHOOT, GameEventEmitters.at(thrower), thrower, null);
            }
        } else if (e instanceof EntityEvokerFangs || e instanceof EntityVex) {
            // 1.20.2's Evoker spells: entity_place for each fang and vex, the evoker as the source.
            Entity caster = e instanceof EntityVex ? ((EntityVex) e).getOwner() : ((EntityEvokerFangs) e).getCaster();
            if (caster instanceof EntityEvoker && GameEvents.isAtLeast("1.20")) {
                GameEventEmitters.emit(world, GameEvent.ENTITY_PLACE, GameEventEmitters.at(e), caster, null);
            }
        }
        if (e instanceof IProjectile) {
            Entity owner = e instanceof EntityArrow ? ((EntityArrow) e).shootingEntity
                    : e instanceof EntityThrowable ? ((EntityThrowable) e).getThrower() : null;
            if (owner != null) {
                GameEventEmitters.emit(world, GameEvent.PROJECTILE_SHOOT, GameEventEmitters.at(e), owner, null);
            }
        } else if (e instanceof EntityTNTPrimed && ((EntityTNTPrimed) e).getFuse() >= 79) {
            GameEventEmitters.emit(world, GameEvent.PRIME_FUSE, GameEventEmitters.at(e), ((EntityTNTPrimed) e).getTntPlacedBy(), null);
        }
    }

    @SubscribeEvent(priority = EventPriority.LOWEST)
    public static void impact(ProjectileImpactEvent event) {
        Entity e = event.getEntity();
        if (!event.isCanceled() && !e.world.isRemote && event.getRayTraceResult() != null) {
            RayTraceResult result = event.getRayTraceResult();
            Vec3d hit = result.hitVec;
            GameEventEmitters.emit(e.world, GameEvent.PROJECTILE_LAND, hit != null ? hit : GameEventEmitters.at(e), e, null);
            if (result.typeOfHit == RayTraceResult.Type.ENTITY) {
                hit(result.entityHit, owner(e));
            } else if (result.typeOfHit == RayTraceResult.Type.BLOCK && e instanceof EntityPotion && isWater((EntityPotion) e)
                    && GameEvents.isAtLeast("1.20")) {
                // 1.12.2's EntityPotion.onImpact puts out fire at the block it hit, and beside it.
                BlockPos at = result.getBlockPos().offset(result.sideHit);
                for (BlockPos p : new BlockPos[] {at, at.north(), at.south(), at.east(), at.west()}) {
                    if (e.world.getBlockState(p).getBlock() == Blocks.FIRE) {
                        DOUSED.add(new Doused(e.world, p, e));
                    }
                }
            }
        }
    }

    @SubscribeEvent
    public static void worldTick(TickEvent.WorldTickEvent event) {
        if (event.phase != TickEvent.Phase.START || !(event.world instanceof WorldServer) || event.world.weatherEffects.isEmpty()) {
            return;
        }
        for (Entity bolt : event.world.weatherEffects) {
            if (bolt instanceof EntityLightningBolt && BOLTS.add(bolt)) {
                GameEventEmitters.emit(event.world, GameEvent.LIGHTNING_STRIKE, GameEventEmitters.at(bolt), null, null);
            }
        }
    }

    /** Settles what this tick's hits, lethal hits and water potions did. */
    static void settle() {
        if (!HITS.isEmpty()) {
            settleHits();
        }
        if (!TOTEMS.isEmpty()) {
            settleTotems();
        }
        if (!DOUSED.isEmpty()) {
            settleDoused();
        }
    }

    private static void hit(Entity target, Entity attacker) {
        if (target != null && !target.isDead && !target.world.isRemote && followsHits(target) && GameEvents.active()) {
            HITS.add(new Hit(target, attacker));
        }
    }

    /** Entities a hit is followed for: those without {@code LivingDamageEvent} and {@code LivingDeathEvent}. */
    private static boolean followsHits(Entity e) {
        return !(e instanceof EntityLivingBase) || e instanceof EntityArmorStand;
    }

    /**
     * What hitting an entity that no damage or death event covers did: 1.19's {@code Entity.kill} posts entity_die
     * (paintings, item frames, armor stands, cushions); an item frame losing its item is a block change; boats,
     * minecarts and an armor stand's first punch are entity_damage. Vehicles post entity_die only from 1.20.3's
     * {@code VehicleEntity}.
     */
    private static void settleHits() {
        List<Hit> hits = new ArrayList<Hit>(HITS);
        HITS.clear();
        Set<Entity> done = Collections.newSetFromMap(new IdentityHashMap<Entity, Boolean>());
        for (Hit h : hits) {
            Entity t = h.target;
            if (!done.add(t)) {
                continue;
            }
            boolean vehicle = t instanceof EntityBoat || t instanceof EntityMinecart;
            if (vehicle) {
                GameEventEmitters.emit(t.world, GameEvent.ENTITY_DAMAGE, GameEventEmitters.at(t), h.attacker, null);
                if (t.isDead && GameEvents.isAtLeast("1.20")) {
                    GameEventEmitters.emit(t.world, GameEvent.ENTITY_DIE, GameEventEmitters.at(t), t, null);
                }
            } else if (t.isDead) {
                GameEventEmitters.emit(t.world, GameEvent.ENTITY_DIE, GameEventEmitters.at(t), t, null);
            } else if (h.framed && ((EntityItemFrame) t).getDisplayedItem().isEmpty()) {
                GameEventEmitters.emit(t.world, GameEvent.BLOCK_CHANGE, GameEventEmitters.at(t), h.attacker, null);
            } else if (t instanceof EntityArmorStand) {
                GameEventEmitters.emit(t.world, GameEvent.ENTITY_DAMAGE, GameEventEmitters.at(t), h.attacker, null);
            }
        }
    }

    /** 1.20.2's {@code LivingEntity.checkTotemDeathProtection}: a player saved by a totem posts item_interact_finish. */
    private static void settleTotems() {
        Map<EntityPlayerMP, Integer> pending = new HashMap<EntityPlayerMP, Integer>(TOTEMS);
        TOTEMS.clear();
        for (Map.Entry<EntityPlayerMP, Integer> en : pending.entrySet()) {
            EntityPlayerMP p = en.getKey();
            if (!p.isDead && p.getHealth() > 0.0F && totemsHeld(p) < en.getValue()) {
                GameEventEmitters.emit(p.world, GameEvent.ITEM_INTERACT_FINISH, GameEventEmitters.at(p), p, null);
            }
        }
    }

    /** Totems in both hands: 1.12.2's {@code checkTotemDeathProtection} uses one up when it saves the player. */
    private static int totemsHeld(EntityLivingBase e) {
        int n = 0;
        for (ItemStack s : new ItemStack[] {e.getHeldItemMainhand(), e.getHeldItemOffhand()}) {
            if (s.getItem() == Items.TOTEM_OF_UNDYING) {
                n += s.getCount();
            }
        }
        return n;
    }

    /** 1.20.2's {@code ThrownPotion.dowseFire}: fire a water potion put out is a block destroyed, the potion its source. */
    private static void settleDoused() {
        List<Doused> doused = new ArrayList<Doused>(DOUSED);
        DOUSED.clear();
        for (Doused d : doused) {
            if (d.world.getBlockState(d.pos).getBlock() != Blocks.FIRE) {
                GameEvents.emit(d.world, GameEvent.BLOCK_DESTROY, d.pos, GameEventContext.of(d.potion,
                        Blocks.FIRE.getDefaultState()));
            }
        }
    }

    private static boolean isWater(EntityPotion potion) {
        ItemStack stack = potion.getPotion();
        return PotionUtils.getPotionFromItem(stack) == PotionTypes.WATER
                && PotionUtils.getEffectsFromStack(stack).isEmpty();
    }

    private static Entity owner(Entity projectile) {
        return projectile instanceof EntityArrow ? ((EntityArrow) projectile).shootingEntity
                : projectile instanceof EntityThrowable ? ((EntityThrowable) projectile).getThrower() : projectile;
    }

    private static final class Hit {
        final Entity target;
        final Entity attacker;
        final boolean framed;

        Hit(Entity target, Entity attacker) {
            this.target = target;
            this.attacker = attacker;
            this.framed = target instanceof EntityItemFrame && !((EntityItemFrame) target).getDisplayedItem().isEmpty();
        }
    }

    private static final class Doused {
        final World world;
        final BlockPos pos;
        final Entity potion;

        Doused(World world, BlockPos pos, Entity potion) {
            this.world = world;
            this.pos = pos;
            this.potion = potion;
        }
    }
}
