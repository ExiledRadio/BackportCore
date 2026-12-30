package com.exiledradio.backportcore.gameevent;

import java.lang.reflect.Field;
import java.util.Collections;
import java.util.Map;
import java.util.Set;
import java.util.WeakHashMap;

import com.exiledradio.backportcore.BackportCore;

import net.minecraft.block.BlockCarrot;
import net.minecraft.block.material.Material;
import net.minecraft.block.state.IBlockState;
import net.minecraft.entity.Entity;
import net.minecraft.entity.EntityFlying;
import net.minecraft.entity.EntityLivingBase;
import net.minecraft.entity.monster.EntityCreeper;
import net.minecraft.entity.monster.EntityWitch;
import net.minecraft.entity.passive.EntityBat;
import net.minecraft.entity.passive.EntityChicken;
import net.minecraft.entity.passive.EntityParrot;
import net.minecraft.entity.passive.EntityRabbit;
import net.minecraft.entity.passive.EntitySheep;
import net.minecraft.entity.passive.EntityWolf;
import net.minecraft.util.math.BlockPos;
import net.minecraft.world.World;
import net.minecraftforge.event.entity.living.LivingEvent;
import net.minecraftforge.event.entity.living.LivingFallEvent;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.fml.common.ObfuscationReflectionHelper;
import net.minecraftforge.fml.common.eventhandler.EventPriority;
import net.minecraftforge.fml.common.eventhandler.SubscribeEvent;

/**
 * Game events of what living entities do in their own update: steps, swimming, eggs laid, grass eaten and the like, and
 * landing. {@link GameEventEmitters} lists them all.
 */
@Mod.EventBusSubscriber(modid = BackportCore.MOD_ID)
public final class MobEmitters {

    private static final Field TICKS_ELYTRA_FLYING =
            ObfuscationReflectionHelper.findField(EntityLivingBase.class, "field_184629_bo");
    /** Per living entity: the whole blocks walked so far, and whether it was in water, as of last tick. */
    private static final Map<Entity, int[]> WALKED = Collections.synchronizedMap(new WeakHashMap<Entity, int[]>());
    /** Creepers that have started to swell. */
    private static final Set<Entity> SWELLING = Collections.newSetFromMap(Collections.synchronizedMap(new WeakHashMap<Entity, Boolean>()));
    /** Wolves shaking themselves dry (1.20's entity_action). */
    private static final Set<Entity> SHAKING = Collections.newSetFromMap(Collections.synchronizedMap(new WeakHashMap<Entity, Boolean>()));
    /** Witches drinking a potion (1.20.2's drink as they finish). */
    private static final Set<Entity> DRINKING = Collections.newSetFromMap(Collections.synchronizedMap(new WeakHashMap<Entity, Boolean>()));
    /** Per rabbit: its carrot timer as of last tick (0 until it eats). */
    private static final Map<Entity, int[]> CARROTS = Collections.synchronizedMap(new WeakHashMap<Entity, int[]>());
    /** {@code EntitySheep.sheepTimer} and {@code EntityRabbit.carrotTicks}, private. */
    private static Field sheepTimer;
    private static Field carrotTicks;
    /** {@code EntityWolf.isShaking}, private. */
    private static Field wolfShaking;

    private MobEmitters() {
    }

    @SubscribeEvent
    public static void livingUpdate(LivingEvent.LivingUpdateEvent event) {
        EntityLivingBase e = event.getEntityLiving();
        World world = e.world;
        if (world.isRemote || !GameEvents.active()) {
            return;
        }
        int walked = (int) e.distanceWalkedOnStepModified;
        boolean inWater = e.isInWater();
        int[] last = WALKED.get(e);
        if (last == null) {
            last = new int[] {walked, inWater ? 1 : 0};
            WALKED.put(e, last);
        }
        if (inWater && last[1] == 0 && e.ticksExisted > 1) {
            GameEventEmitters.emit(world, GameEvent.SPLASH, GameEventEmitters.at(e), e, null);
        }
        last[1] = inWater ? 1 : 0;
        if (walked > last[0]) {
            last[0] = walked;
            if (!e.isRiding()) {
                if (e instanceof EntityFlying || e instanceof EntityBat || (e instanceof EntityParrot && !e.onGround)) {
                    GameEventEmitters.emit(world, GameEvent.FLAP, GameEventEmitters.at(e), e, null);
                } else if (inWater) {
                    GameEventEmitters.emit(world, GameEvent.SWIM, GameEventEmitters.at(e), e, null);
                } else if (e.onGround) {
                    BlockPos below = new BlockPos(e.posX, e.posY - 0.2D, e.posZ);
                    IBlockState ground = world.getBlockState(below);
                    if (ground.getMaterial() != Material.AIR) {
                        GameEventEmitters.emit(world, GameEvent.STEP, GameEventEmitters.at(e), e, ground);
                    }
                }
            }
        } else if (walked < last[0]) {
            last[0] = walked;
        }
        if (e.isElytraFlying() && ticksElytraFlying(e) % 10 == 0) {
            GameEventEmitters.emit(world, GameEvent.ELYTRA_GLIDE, GameEventEmitters.at(e), e, null);
        }
        if (e instanceof EntityWolf && GameEvents.isAtLeast("1.20")) {
            boolean shaking = wolfShaking(e);
            if (shaking && SHAKING.add(e)) {
                // 1.20's Wolf.tick: entity_action as the shake starts (shakeAnim 0).
                GameEventEmitters.emit(world, GameEvent.ENTITY_ACTION, GameEventEmitters.at(e), e, null);
            } else if (!shaking) {
                SHAKING.remove(e);
            }
        }
        if (e instanceof EntityCreeper) {
            boolean swelling = ((EntityCreeper) e).getCreeperState() > 0;
            if (swelling && SWELLING.add(e)) {
                GameEventEmitters.emit(world, GameEvent.PRIME_FUSE, GameEventEmitters.at(e), e, null);
            } else if (!swelling) {
                SWELLING.remove(e);
            }
        }
        if (e instanceof EntityChicken) {
            chicken((EntityChicken) e);
        }
        if (GameEvents.isAtLeast("1.20")) {
            if (e instanceof EntityWitch) {
                witch((EntityWitch) e);
            } else if (e instanceof EntitySheep) {
                sheep((EntitySheep) e);
            } else if (e instanceof EntityRabbit) {
                rabbit((EntityRabbit) e);
            }
        }
    }

    @SubscribeEvent(priority = EventPriority.LOWEST)
    public static void fall(LivingFallEvent event) {
        EntityLivingBase e = event.getEntityLiving();
        if (!event.isCanceled() && event.getDistance() > 0.0F && !e.world.isRemote) {
            // 1.19 skips the event on wool; 1.20 passes the block landed on, which wool and carpets dampen.
            IBlockState ground = e.world.getBlockState(new BlockPos(e.posX, e.posY - 0.2D, e.posZ));
            GameEventEmitters.emit(e.world, GameEvent.HIT_GROUND, GameEventEmitters.at(e), e, ground.getMaterial() == Material.AIR ? null : ground);
        }
    }

    /**
     * 1.19's {@code Chicken.aiStep}: laying an egg is {@code entity_place}. 1.12.2 lays it later this tick when
     * {@code --timeUntilNextEgg <= 0}, under the same conditions.
     */
    private static void chicken(EntityChicken c) {
        if (!c.isChild() && !c.isChickenJockey() && c.timeUntilNextEgg <= 1) {
            GameEventEmitters.emit(c.world, GameEvent.ENTITY_PLACE, GameEventEmitters.at(c), c, null);
        }
    }

    /** 1.20.2's {@code Witch.aiStep}: drink when a witch finishes drinking her potion (1.12.2 clears the flag then). */
    private static void witch(EntityWitch w) {
        if (w.isDrinkingPotion()) {
            DRINKING.add(w);
        } else if (DRINKING.remove(w)) {
            GameEventEmitters.emit(w.world, GameEvent.DRINK, GameEventEmitters.at(w), w, null);
        }
    }

    /**
     * 1.20.2's {@code EatBlockGoal}: eat as a sheep eats grass. 1.12.2's goal eats when its timer reaches 4, and
     * the sheep copies the timer at the end of its AI update, so it reads 4 for exactly the tick after.
     */
    private static void sheep(EntitySheep sheep) {
        try {
            if (sheepTimer == null) {
                sheepTimer = ObfuscationReflectionHelper.findField(EntitySheep.class, "field_70899_e");
            }
            if (sheepTimer.getInt(sheep) == 4) {
                GameEventEmitters.emit(sheep.world, GameEvent.EAT, GameEventEmitters.at(sheep), sheep, null);
            }
        } catch (RuntimeException | IllegalAccessException ex) {
            // the sheep eats unheard: a mod changed the field, and it is asked every tick
        }
    }

    /**
     * 1.20.2's {@code Rabbit.RaidGardenGoal}: a rabbit nibbling a carrot that keeps a stage is a block change at the
     * carrot (eating the last stage leaves air, and 1.12.2's {@code destroyBlock} of that air does nothing, as in
     * vanilla). 1.12.2 sets the rabbit's carrot timer from 0 to 40 as it eats.
     */
    private static void rabbit(EntityRabbit rabbit) {
        int ticks;
        try {
            if (carrotTicks == null) {
                carrotTicks = ObfuscationReflectionHelper.findField(EntityRabbit.class, "field_175541_bs");
            }
            ticks = carrotTicks.getInt(rabbit);
        } catch (RuntimeException | IllegalAccessException ex) {
            return; // as for the sheep
        }
        int[] last = CARROTS.get(rabbit);
        if (last == null) {
            CARROTS.put(rabbit, new int[] {ticks});
            return;
        }
        boolean ate = last[0] == 0 && ticks > 0;
        last[0] = ticks;
        if (!ate) {
            return;
        }
        BlockPos feet = new BlockPos(rabbit);
        for (BlockPos p : BlockPos.getAllInBox(feet.add(-1, -1, -1), feet.add(1, 1, 1))) {
            IBlockState state = rabbit.world.getBlockState(p);
            if (state.getBlock() instanceof BlockCarrot && rabbit.getDistanceSqToCenter(p) <= 1.0D) {
                GameEvents.emit(rabbit.world, GameEvent.BLOCK_CHANGE, p.toImmutable(), GameEventContext.of(rabbit, state));
                return;
            }
        }
    }

    private static boolean wolfShaking(Entity wolf) {
        try {
            if (wolfShaking == null) {
                wolfShaking = ObfuscationReflectionHelper.findField(
                        EntityWolf.class, "field_70928_h");
            }
            return wolfShaking.getBoolean(wolf);
        } catch (RuntimeException | IllegalAccessException e) {
            return false; // as for the sheep
        }
    }

    /**
     * {@code ticksElytraFlying}, read from the field: its getter {@code getTicksElytraFlying} is client-only, and calling
     * it on a dedicated server threw NoSuchMethodError and kicked every player who opened an elytra.
     */
    private static int ticksElytraFlying(EntityLivingBase e) {
        try {
            return TICKS_ELYTRA_FLYING.getInt(e);
        } catch (IllegalAccessException ex) {
            return 0;
        }
    }
}
