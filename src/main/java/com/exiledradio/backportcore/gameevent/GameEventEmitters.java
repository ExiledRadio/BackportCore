package com.exiledradio.backportcore.gameevent;

import java.util.function.Predicate;

import com.exiledradio.backportcore.BackportCore;

import net.minecraft.block.state.IBlockState;
import net.minecraft.entity.Entity;
import net.minecraft.item.ItemStack;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Vec3d;
import net.minecraft.world.World;
import net.minecraftforge.event.entity.EntityMountEvent;
import net.minecraftforge.event.entity.ProjectileImpactEvent;
import net.minecraftforge.event.entity.living.LivingDamageEvent;
import net.minecraftforge.event.entity.living.LivingDeathEvent;
import net.minecraftforge.event.entity.living.LivingEquipmentChangeEvent;
import net.minecraftforge.event.entity.living.LivingFallEvent;
import net.minecraftforge.event.entity.living.LivingSpawnEvent;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.fml.common.eventhandler.SubscribeEvent;
import net.minecraftforge.fml.common.gameevent.TickEvent;

/**
 * Emits vanilla's game events from what 1.12.2 tells mods, for every backport (Wild Update Backport's emitters
 * since 1.0.0, moved here). Nothing runs unless {@link GameEvents#active()}. 1.12.2 has no game events, so each one comes from the
 * nearest hook:
 *
 * <table>
 *   <tr><th>Game event</th><th>From</th></tr>
 *   <tr><td>step, swim, flap</td><td>each living entity's update, when its walked distance passes the next whole block
 *       (vanilla's own step-sound rule): in water a swim, flying mobs a flap; the stepped-on block is the context, so
 *       wool and carpets damp steps</td></tr>
 *   <tr><td>splash</td><td>a living entity entering water</td></tr>
 *   <tr><td>elytra_glide</td><td>every 10 ticks of elytra flight</td></tr>
 *   <tr><td>hit_ground</td><td>{@code LivingFallEvent}; any other entity landing (a dropped item, falling sand): P80.
 *       The block landed on is the context, so wool and carpets dampen it</td></tr>
 *   <tr><td>block_place / block_destroy</td><td>Forge's place and break events (player-made); a snow golem's snow and a
 *       villager's planted crop (the new block notifying its neighbors, the mob beside it); {@code World.destroyBlock}
 *       (P82: sheep on tall grass, villagers harvesting, the wither, a trampled last turtle egg)</td></tr>
 *   <tr><td>block_open/close, block_activate/deactivate, block_change, jukebox_play/stop, entity_place</td>
 *       <td>a player's right-click: the block is compared with itself at the end of the tick (doors, trapdoors and
 *       gates open or close, buttons and levers activate, anything else changing is a block change, and so is one
 *       block becoming another with no place or break event: stripping, tilling, paths, a daylight detector); a held
 *       boat, minecart, armor stand, painting, crystal or spawn egg that was used up placed an entity, and so did any
 *       other used item (not a block) beside which an entity appeared that tick (a cushion); bone meal is silent in
 *       1.19 and 1.20.2's item_interact_finish</td></tr>
 *   <tr><td>block_change (more)</td><td>a cauldron filling with rain (P81); an item put in, turned or knocked out of an
 *       item frame</td></tr>
 *   <tr><td>container_open/close</td><td>Forge's container events, at the clicked block or the player</td></tr>
 *   <tr><td>eat, drink, item_interact_start/finish</td><td>Forge's use-item events; item_interact_finish whenever an
 *       entity stops using an item (P83: a bow or crossbow released, a shield lowered)</td></tr>
 *   <tr><td>entity_place (more)</td><td>a spawner's mob ({@code LivingSpawnEvent.SpecialSpawn}); a chicken laying an
 *       egg</td></tr>
 *   <tr><td>teleport (more), projectile_shoot (more)</td><td>chorus fruit, at where the eater stood; an eye of ender
 *       thrown</td></tr>
 *   <tr><td>entity_die, entity_damage (more)</td><td>a player or projectile hitting an entity that has no living
 *       events: paintings, item frames, armor stands and cushions die; boats, minecarts and an armor stand's first
 *       punch are damaged</td></tr>
 *   <tr><td>projectile_shoot / projectile_land</td><td>a new arrow or thrown thing with an owner joining the world;
 *       {@code ProjectileImpactEvent}</td></tr>
 *   <tr><td>entity_damage / entity_die</td><td>{@code LivingDamageEvent} (context: the attacker) / {@code LivingDeathEvent}</td></tr>
 *   <tr><td>explode, note_block_play, teleport, fluid_pickup/place, shear, entity_interact,
 *       equip, prime_fuse, lightning_strike</td><td>the matching Forge events; a new primed TNT, a creeper lighting;
 *       new lightning bolts in the world's weather list</td></tr>
 *   <tr><td>piston_extend / piston_contract</td><td>neighbor notifications around piston bases</td></tr>
 *   <tr><td>entity_action (1.20)</td><td>a wolf starting to shake itself dry</td></tr>
 *   <tr><td>entity_mount / entity_dismount (1.20)</td><td>{@code EntityMountEvent}, at the vehicle, the rider as the
 *       source</td></tr>
 *   <tr><td>equip / unequip (1.20's rules)</td><td>{@code LivingEquipmentChangeEvent}: a player's armor slots, any slot
 *       of a mob; equip when the new item is something worn, else unequip</td></tr>
 *   <tr><td>1.20.2's new sources</td><td>a witch finishing her potion (drink), a sheep eating grass (eat), a rabbit
 *       nibbling a carrot (block_change), a totem saving a player and bone meal (item_interact_finish), evoker fangs
 *       and vexes (entity_place), a water potion putting out fire (block_destroy); vehicles breaking (entity_die)</td></tr>
 * </table>
 * The 1.20 rows run only when {@link GameEvents#isAtLeast GameEvents.isAtLeast("1.20")}; until then equip is 1.19.2's
 * (a worn item going into an armor slot).
 *
 * The work is split by subject: {@link BlockEmitters}, {@link ClickEmitters}, {@link MobEmitters} and {@link EntityEmitters}. This
 * class settles what they gathered as the tick ends.
 *
 * <p>Not emitted here: blocks changed by redstone or other non-player causes, dispense_fail, entity_shake, entity_roar
 * for vanilla mobs, block attach/detach. Other backports' blocks and mobs (turtle eggs, foxes, pandas, camels, waxing,
 * berries) post their own through {@link GameEvents#emit}.
 */
@Mod.EventBusSubscriber(modid = BackportCore.MOD_ID)
public final class GameEventEmitters {

    private GameEventEmitters() {
    }

    /** Adds a backport's entity-placing items (boats and the like, the ones vanilla's classes don't cover). */
    public static void addEntityPlacer(Predicate<ItemStack> items) {
        ClickEmitters.addEntityPlacer(items);
    }

    /**
     * Tells the emitters that a mod has posted its own game event for a block a player's right-click changed this
     * tick, so the end-of-tick comparison posts nothing there (no block change, open, close or swap). For a change
     * vanilla names otherwise: bottling a full beehive is {@code fluid_pickup}, not a block change. Server; only
     * this tick's click at that block is affected.
     */
    public static void alreadyEmitted(World world, BlockPos pos) {
        BlockEmitters.handled(world, pos);
    }

    /** Settles what this tick's clicks, hits, lethal hits and water potions did, as the tick ends. */
    @SubscribeEvent
    public static void serverTick(TickEvent.ServerTickEvent event) {
        if (event.phase == TickEvent.Phase.END) {
            BlockEmitters.forgetPistons();
            ClickEmitters.settle();
            EntityEmitters.settle();
            BlockEmitters.forgetHandled();
        }
    }

    static void emit(World world, GameEvent event, Vec3d pos, Entity source, IBlockState state) {
        GameEvents.emit(world, event, pos, GameEventContext.of(source, state));
    }

    static Vec3d at(Entity e) {
        return new Vec3d(e.posX, e.posY, e.posZ);
    }
}
