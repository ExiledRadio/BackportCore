package com.exiledradio.backportcore.entity;

import net.minecraft.entity.EntityCreature;
import net.minecraft.entity.EntityLiving;
import net.minecraft.entity.ai.EntityAIHurtByTarget;
import net.minecraft.entity.ai.EntityAINearestAttackableTarget;
import net.minecraft.entity.ai.EntityAITarget;
import net.minecraft.entity.ai.EntityAITasks;
import net.minecraft.entity.monster.EntityIronGolem;
import net.minecraft.util.math.BlockPos;
import net.minecraftforge.event.entity.EntityJoinWorldEvent;
import net.minecraftforge.fml.common.eventhandler.SubscribeEvent;
import net.minecraftforge.fml.relauncher.ReflectionHelper;

import java.lang.reflect.Field;

/**
 * Iron golems fight as soon and as far as today's do (patch P185 and their monster search).
 *
 * <ul>
 *   <li><b>Far from the village's middle</b>: 1.12.2's golem lives within 0.6 of the radius of any village within 64
 *       blocks (19 blocks for a small one) and ignores whatever stands outside, also a player hitting it. Golems have
 *       had no such home since 1.14: here it no longer limits whom they fight, only where they go back to.</li>
 *   <li><b>Hit by what they do not see</b> (the wall over a doorway between the eyes): 1.14's
 *       {@code HurtByTargetGoal} ignores line of sight.</li>
 *   <li><b>The next monster</b>: 1.14's search runs at chance 5 ({@code reducedTickDelay}: 1 in 3) every 2 ticks
 *       and asks for no path. 1.12.2's runs at 1 in 10 every 3 ticks, and one monster out of reach hides the others;
 *       1 in 2 every 3 ticks takes the same 6 ticks.</li>
 *   <li><b>The next blow</b>: 1.12.2 counts the second between blows only while the golem fights, so after a kill it
 *       stands a second before its first blow, however long ago the kill was.</li>
 * </ul>
 * Golems of other mods keep tasks of their own: only vanilla's, with vanilla's numbers, are changed.
 *
 * @since 1.9.0
 */
public final class GolemFight {

    /** Off for a self-test's comparison with 1.12.2. */
    private static volatile boolean on = true;

    private static final int VANILLA_CHANCE = 10;
    private static final int CHANCE = 2;

    private static final Field TARGET_CLASS = ReflectionHelper.findField(EntityAINearestAttackableTarget.class, "targetClass", "field_75307_b");
    private static final Field TARGET_CHANCE = ReflectionHelper.findField(EntityAINearestAttackableTarget.class, "targetChance", "field_75308_c");
    private static final Field NEARBY_ONLY = ReflectionHelper.findField(EntityAITarget.class, "nearbyOnly", "field_75303_a");

    @SubscribeEvent
    public void onJoin(EntityJoinWorldEvent event) {
        if (on && !event.getWorld().isRemote && event.getEntity() instanceof EntityIronGolem) {
            searchOften((EntityIronGolem) event.getEntity());
        }
    }

    private static void searchOften(EntityIronGolem golem) {
        try {
            for (EntityAITasks.EntityAITaskEntry entry : golem.targetTasks.taskEntries) {
                if (entry.action.getClass() == EntityAINearestAttackableTarget.class && TARGET_CLASS.get(entry.action) == EntityLiving.class
                        && TARGET_CHANCE.getInt(entry.action) == VANILLA_CHANCE) {
                    TARGET_CHANCE.setInt(entry.action, CHANCE);
                    NEARBY_ONLY.setBoolean(entry.action, false);
                }
            }
        } catch (IllegalAccessException e) {
            throw new IllegalStateException(e);
        }
    }

    /** P185, {@code EntityAITarget.isSuitableTarget} and {@code EntityAIAttackMelee.shouldContinueExecuting}. */
    public static boolean within(EntityCreature mob, BlockPos target) {
        return on && mob instanceof EntityIronGolem || mob.isWithinHomeDistanceFromPosition(target);
    }

    /** P185, {@code EntityAITarget.isSuitableTarget}: whether a new target has to be in sight. */
    public static boolean sight(boolean check, EntityAITarget task, EntityCreature mob) {
        return check && !(on && task instanceof EntityAIHurtByTarget && mob instanceof EntityIronGolem);
    }

    /** P185, {@code EntityAIAttackMelee.resetTask}. */
    public static int age(EntityCreature mob) {
        return mob.ticksExisted;
    }

    /** P185, {@code EntityAIAttackMelee.startExecuting}: what is left of the second between blows since it stopped. */
    public static int cooldown(int left, EntityCreature mob, int stopped) {
        return on && left > 0 && mob instanceof EntityIronGolem ? Math.max(0, left - Math.max(0, mob.ticksExisted - stopped)) : left;
    }

    public static void setOn(boolean value) {
        on = value;
    }
}
