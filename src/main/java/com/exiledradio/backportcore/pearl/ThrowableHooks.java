package com.exiledradio.backportcore.pearl;

import com.exiledradio.backportcore.presentation.Presentation;

import net.minecraft.block.Block;
import net.minecraft.block.state.IBlockState;
import net.minecraft.entity.Entity;
import net.minecraft.entity.item.EntityEnderPearl;
import net.minecraft.entity.item.EntityExpBottle;
import net.minecraft.entity.projectile.EntityEgg;
import net.minecraft.entity.projectile.EntityPotion;
import net.minecraft.entity.projectile.EntitySnowball;
import net.minecraft.entity.projectile.EntityThrowable;
import net.minecraft.init.Blocks;
import net.minecraft.util.ResourceLocation;
import net.minecraft.util.math.AxisAlignedBB;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.RayTraceResult;
import net.minecraft.util.math.Vec3d;
import net.minecraft.world.World;
import net.minecraftforge.fml.common.ObfuscationReflectionHelper;

import java.lang.reflect.Method;

/**
 * Patch P180 (docs/PATCHES.md), {@code EntityThrowable.onUpdate}: today's thrown snowballs, eggs, potions, bottles o'
 * enchanting and ender pearls ({@code ThrowableProjectile.tick}).
 * <ul>
 *   <li><b>Blocks they are in</b> act on them after they move ({@code applyEffectsFromBlocks}), as on every other
 *       entity: a bubble column carries an ender pearl up and holds it there (1.16.2), a nether portal takes it.
 *       1.12.2's throwables never ran their blocks' {@code onEntityCollision}.</li>
 *   <li><b>Blocks without a collision box</b> (grass, flowers, signs, torches) are passed through
 *       ({@code ClipContext.Block.COLLIDER}); 1.12.2's ray trace stopped on them. An end gateway is still hit, which
 *       is how 1.12.2 sends a pearl's owner through it.</li>
 *   <li><b>Gravity, then drag, then the move</b> (1.21.2's {@code applyGravity}, {@code applyInertia}): 1.12.2 moved
 *       first and then applied drag and then gravity, so in water a pearl sank at 0.15 a tick against today's 0.12, and a
 *       push from a bubble column took effect a tick early and undamped.</li>
 * </ul>
 * The first two are on while a backport of 1.16.2 or later is installed, the third with the rest of today's pearls
 * ({@link EnderPearls#on}); with neither, the patched tick is 1.12.2's. A switch given to {@link EnderPearls#require}
 * decides all three.
 *
 * @since 1.9.0
 */
public final class ThrowableHooks {

    /** 26.x {@code ThrowableProjectile.applyInertia}: in water. */
    public static final float WATER_INERTIA = 0.8F;
    /** 26.x {@code ThrowableProjectile.getAirDrag}. */
    public static final float AIR_INERTIA = 0.99F;

    private static Method gravity;
    private static Method blockCollisions;

    private ThrowableHooks() {
    }

    /** @return true while blocks act on throwables and those without a box are passed through (1.16.2) */
    public static boolean blocksAct() {
        return EnderPearls.on() || !EnderPearls.switched() && Presentation.installedNewest().isAtLeast("1.16.2");
    }

    /** @return true while throwables apply gravity and drag before they move (1.21.2) */
    public static boolean modernMotion() {
        return EnderPearls.on();
    }

    /**
     * P180, before {@code onUpdate}'s ray trace (after its ground check): 26.x's {@code handleFirstTickBubbleColumn},
     * then {@code applyGravity} and {@code applyInertia}, so the trace and the move use the new motion.
     */
    public static void beforeMove(EntityThrowable e) {
        if (!vanilla(e)) {
            return;
        }
        if (e.ticksExisted <= 1 && blocksAct()) {
            firstTickColumns(e);
        }
        if (!modernMotion()) {
            return;
        }
        float inertia = e.isInWater() ? WATER_INERTIA : AIR_INERTIA;
        if (!e.hasNoGravity()) {
            e.motionY -= gravity(e);
        }
        e.motionX *= inertia;
        e.motionY *= inertia;
        e.motionZ *= inertia;
    }

    /**
     * P180, before {@code onUpdate}'s last {@code setPosition}: 1.12.2 has just applied drag and gravity after the move,
     * which {@link #beforeMove} has already done, so that is undone; then the blocks it is in act on it.
     */
    public static void afterMove(EntityThrowable e) {
        if (!vanilla(e)) {
            return;
        }
        if (modernMotion()) {
            float inertia = e.isInWater() ? WATER_INERTIA : AIR_INERTIA;
            if (!e.hasNoGravity()) {
                e.motionY += gravity(e);
            }
            e.motionX /= inertia;
            e.motionY /= inertia;
            e.motionZ /= inertia;
        }
        if (blocksAct() && !e.isDead) {
            e.setPosition(e.posX, e.posY, e.posZ);
            blockCollisions(e);
        }
    }

    /**
     * P180, the result of {@code onUpdate}'s {@code world.rayTraceBlocks(from, to)}: today's trace passes blocks without
     * a collision box. An end gateway 1.12.2's trace meets is still returned; a nether portal, which 1.12.2's trace also
     * stopped on, now takes the throwable through its block collision.
     *
     * @param old what 1.12.2's trace hit, or what another mod's mixin on that call made of it
     */
    public static RayTraceResult rayTrace(RayTraceResult old, EntityThrowable e, Vec3d from, Vec3d to) {
        return throughBlocks(old, e.world, from, to);
    }

    private static RayTraceResult throughBlocks(RayTraceResult old, World world, Vec3d from, Vec3d to) {
        if (!blocksAct() || old == null || old.typeOfHit != RayTraceResult.Type.BLOCK) {
            return old;
        }
        IBlockState hit = world.getBlockState(old.getBlockPos());
        if (hit.getBlock() == Blocks.END_GATEWAY || hit.getCollisionBoundingBox(world, old.getBlockPos()) != Block.NULL_AABB) {
            return old;
        }
        return world.rayTraceBlocks(from, to, false, true, false);
    }

    /**
     * The whole trace, 1.12.2's included.
     *
     * @deprecated the patch leaves 1.12.2's trace in place and calls {@link #rayTrace(RayTraceResult, EntityThrowable, Vec3d, Vec3d)}
     */
    @Deprecated
    public static RayTraceResult rayTrace(World world, Vec3d from, Vec3d to) {
        return throughBlocks(world.rayTraceBlocks(from, to), world, from, to);
    }

    /**
     * @return true for the throwables that are 26.x {@code ThrowableProjectile}s (snowball, egg, potion, bottle o'
     *         enchanting, ender pearl) and their subclasses. Mods' own throwables keep their tick: a backport's wind
     *         charge, a 26.x {@code AbstractHurtingProjectile}, has its own motion.
     */
    public static boolean vanilla(EntityThrowable e) {
        return e instanceof EntityEnderPearl || e instanceof EntitySnowball
                || e instanceof EntityEgg || e instanceof EntityPotion
                || e instanceof EntityExpBottle;
    }

    /** 26.x {@code handleFirstTickBubbleColumn}: a throwable starting in a bubble column is pushed before it moves. */
    private static void firstTickColumns(EntityThrowable e) {
        AxisAlignedBB box = e.getEntityBoundingBox();
        BlockPos min = new BlockPos(box.minX + 0.001D, box.minY + 0.001D, box.minZ + 0.001D);
        BlockPos max = new BlockPos(box.maxX - 0.001D, box.maxY - 0.001D, box.maxZ - 0.001D);
        for (BlockPos p : BlockPos.getAllInBoxMutable(min, max)) {
            IBlockState state = e.world.getBlockState(p);
            ResourceLocation id = state.getBlock().getRegistryName();
            if (id != null && "bubble_column".equals(id.getPath())) {
                state.getBlock().onEntityCollision(e.world, p.toImmutable(), state, e);
            }
        }
    }

    /** {@code EntityThrowable.getGravityVelocity}, protected. */
    static float gravity(EntityThrowable e) {
        try {
            if (gravity == null) {
                gravity = ObfuscationReflectionHelper.findMethod(EntityThrowable.class, "func_70185_h", float.class);
            }
            return (Float) gravity.invoke(e);
        } catch (Exception ex) {
            // Vanilla's gravity for whatever is thrown.
            return 0.03F;
        }
    }

    /** {@code Entity.doBlockCollisions}, protected. */
    static void blockCollisions(Entity e) {
        try {
            if (blockCollisions == null) {
                blockCollisions = ObfuscationReflectionHelper.findMethod(Entity.class, "func_145775_I", void.class);
            }
            blockCollisions.invoke(e);
        } catch (Exception ex) {
            throw new IllegalStateException("Entity.doBlockCollisions", ex);
        }
    }
}
