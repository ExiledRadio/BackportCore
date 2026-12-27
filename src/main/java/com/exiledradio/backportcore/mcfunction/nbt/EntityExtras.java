package com.exiledradio.backportcore.mcfunction.nbt;

import com.exiledradio.backportcore.BackportCore;

import net.minecraft.entity.Entity;
import net.minecraft.entity.EntityCreature;
import net.minecraft.entity.EntityLiving;
import net.minecraft.entity.item.EntityMinecartTNT;
import net.minecraft.entity.item.EntityTNTPrimed;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.util.math.BlockPos;
import net.minecraft.world.Explosion;
import net.minecraftforge.event.entity.EntityJoinWorldEvent;
import net.minecraftforge.event.entity.living.LivingEvent;
import net.minecraftforge.event.world.ExplosionEvent;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.fml.common.eventhandler.SubscribeEvent;
import net.minecraftforge.fml.relauncher.ReflectionHelper;

import java.lang.reflect.Field;
import java.util.Collections;
import java.util.Set;
import java.util.WeakHashMap;

/**
 * What today's entity data asks of a mob or of TNT that 1.12.2 can do but does not save: the place a mob stays near
 * ({@code home_pos}, {@code home_radius}), TNT's {@code explosion_power}, the time it cannot be hurt, and a lead tied to
 * a fence on a mob saved before it first moved, as in a chunk just generated. Kept in the Forge data.
 *
 * @since 1.9.0
 */
@Mod.EventBusSubscriber(modid = BackportCore.MOD_ID)
public final class EntityExtras {

    static final String HOME = "backportcore:home_pos";
    static final String HOME_RADIUS = "backportcore:home_radius";
    static final String POWER = "backportcore:explosion_power";
    static final String SPEED_FACTOR = "backportcore:explosion_speed_factor";
    static final String INVULNERABLE = "backportcore:invulnerable_time";
    static final String DANGEROUS = "backportcore:dangerous";
    static final String LEASH = "backportcore:leash";

    private static final Field LEASH_TAG = field(EntityLiving.class, "leashNBTTag", "field_110170_bx");
    private static final Field LEASHED = field(EntityLiving.class, "isLeashed", "field_110169_bv");
    /** Forge's own: null until something asks for it, and asking makes every entity save an empty one. */
    private static final Field DATA = field(Entity.class, "customEntityData", "customEntityData");
    private static final Field EXPLODER = field(Explosion.class, "exploder", "field_77283_e");
    private static final Field SIZE = field(Explosion.class, "size", "field_77280_f");

    /** Mobs whose lead is still only data. */
    private static final Set<EntityLiving> TIED = Collections.newSetFromMap(Collections.synchronizedMap(new WeakHashMap<EntityLiving, Boolean>()));

    private EntityExtras() {
    }

    private static Field field(Class<?> owner, String name, String srg) {
        return ReflectionHelper.findField(owner, name, srg);
    }

    @SubscribeEvent
    public static void onJoin(EntityJoinWorldEvent event) {
        if (!event.getWorld().isRemote) {
            apply(event.getEntity());
            if (event.getEntity() instanceof EntityLiving) {
                tie((EntityLiving) event.getEntity());
            }
        }
    }

    /** Puts what the Forge data holds into effect. */
    static void apply(Entity e) {
        if (!hasData(e)) {
            return;
        }
        NBTTagCompound forge = e.getEntityData();
        if (e instanceof EntityCreature && forge.hasKey(HOME_RADIUS, 99)) {
            int[] at = forge.getIntArray(HOME);
            if (at.length == 3) {
                ((EntityCreature) e).setHomePosAndDistance(new BlockPos(at[0], at[1], at[2]), forge.getInteger(HOME_RADIUS));
            }
        }
        if (e instanceof net.minecraft.entity.projectile.EntityWitherSkull && forge.hasKey(DANGEROUS, 99)) {
            ((net.minecraft.entity.projectile.EntityWitherSkull) e).setInvulnerable(forge.getBoolean(DANGEROUS)); // the blue one
        }
        if (forge.hasKey(INVULNERABLE, 99)) {
            e.hurtResistantTime = forge.getInteger(INVULNERABLE);
            forge.removeTag(INVULNERABLE);
        }
    }

    private static boolean hasData(Entity e) {
        try {
            return DATA.get(e) != null;
        } catch (IllegalAccessException ex) {
            throw new IllegalStateException(ex);
        }
    }

    /** 1.12.2 saves a lead only once the mob has moved and holds it. */
    private static void tie(EntityLiving mob) {
        NBTTagCompound forge;
        try {
            NBTTagCompound tag = (NBTTagCompound) LEASH_TAG.get(mob);
            if (tag == null && !hasData(mob)) {
                return;
            }
            forge = mob.getEntityData();
            if (tag != null) {
                forge.setTag(LEASH, tag.copy());
            } else if (forge.hasKey(LEASH, 10) && !mob.getLeashed()) {
                LEASH_TAG.set(mob, forge.getCompoundTag(LEASH).copy());
                LEASHED.setBoolean(mob, true);
            }
        } catch (IllegalAccessException e) {
            throw new IllegalStateException(e);
        }
        if (forge.hasKey(LEASH, 10)) {
            TIED.add(mob);
        }
    }

    @SubscribeEvent
    public static void onUpdate(LivingEvent.LivingUpdateEvent event) {
        if (!TIED.isEmpty() && !event.getEntityLiving().world.isRemote && event.getEntityLiving().ticksExisted > 2
                && TIED.remove(event.getEntityLiving())) {
            event.getEntityLiving().getEntityData().removeTag(LEASH);
        }
    }

    @SubscribeEvent
    public static void onExplosion(ExplosionEvent.Start event) {
        try {
            Entity source = (Entity) EXPLODER.get(event.getExplosion());
            if (!(source instanceof EntityTNTPrimed) && !(source instanceof EntityMinecartTNT)) {
                return;
            }
            NBTTagCompound forge = source.getEntityData();
            if (!forge.hasKey(POWER, 99) && !forge.hasKey(SPEED_FACTOR, 99)) {
                return;
            }
            // Four here, and for a cart more the faster it was.
            float extra = SIZE.getFloat(event.getExplosion()) - 4.0F;
            float power = forge.hasKey(POWER, 99) ? Math.max(0.0F, Math.min(128.0F, forge.getFloat(POWER))) : 4.0F;
            float factor = forge.hasKey(SPEED_FACTOR, 99) ? Math.max(0.0F, Math.min(128.0F, forge.getFloat(SPEED_FACTOR))) : 1.0F;
            SIZE.setFloat(event.getExplosion(), power + extra * factor);
        } catch (IllegalAccessException e) {
            throw new IllegalStateException(e);
        }
    }
}
