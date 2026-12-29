package com.exiledradio.backportcore.selftest.entity;

import com.exiledradio.backportcore.asm.Asm;
import com.exiledradio.backportcore.pearl.EnderPearls;
import com.exiledradio.backportcore.pearl.ThrowableHooks;

import net.minecraft.block.BlockTallGrass;
import net.minecraft.entity.item.EntityEnderPearl;
import net.minecraft.entity.projectile.EntitySnowball;
import net.minecraft.entity.projectile.EntityThrowable;
import net.minecraft.init.Blocks;
import net.minecraft.util.math.BlockPos;
import net.minecraft.world.WorldServer;

import static com.exiledradio.backportcore.selftest.SelfTestRunner.check;
import static com.exiledradio.backportcore.selftest.SelfTestRunner.then;

/**
 * Today's thrown projectiles and ender pearls without a bubble column (pearl/ThrowableHooks and pearl/EnderPearls,
 * patches P180 and P181): both patches in place, gravity and drag in today's order in air and water, blocks without a
 * collision box passed through, and 1.12.2's behavior with the switch off. Update Aquatic's PearlSelfTest covers the
 * columns, the stasis chamber, relogging, a server stop and another dimension.
 */
public final class PearlTests {

    static boolean on;
    private static final BlockPos AT = new BlockPos(4800, 120, 4700);

    private PearlTests() {
    }

    private static void tick(EntityThrowable e, int n) {
        for (int i = 0; i < n && !e.isDead; i++) {
            e.ticksExisted++;
            e.onUpdate();
        }
    }

    private static EntityThrowable rest(EntityThrowable e, double x, double y, double z) {
        e.setPosition(x, y, z);
        e.motionX = e.motionY = e.motionZ = 0.0D;
        e.world.spawnEntity(e);
        return e;
    }

    public static void schedule() {
        then(1, "ender pearls: P180, P181, today's motion", world -> {
            EnderPearls.require(() -> on);
            check("P180 applied when EntityThrowable loaded", "applied".equals(Asm.state("P180")), Asm.state("P180"));
            check("P181 applied when EntityEnderPearl loaded", "applied".equals(Asm.state("P181")), Asm.state("P181"));
            on = false;
            check("switched off (no 1.16.2 backport in Core's own run): 1.12.2's throwables", !ThrowableHooks.blocksAct() && !ThrowableHooks.modernMotion());
            pool(world);
            double x = AT.getX() + 0.5D;
            double z = AT.getZ() + 0.5D;

            EntityThrowable old = rest(new EntitySnowball(world), x, AT.getY() + 30.0D, z);
            double y0 = old.posY;
            tick(old, 1);
            check("off, a resting snowball's first tick does not move it (1.12.2 moves, then falls)", old.posY == y0, old.posY - y0);
            old.setDead();

            on = true;
            EntityThrowable snow = rest(new EntitySnowball(world), x, AT.getY() + 30.0D, z);
            y0 = snow.posY;
            tick(snow, 1);
            check("on, gravity and drag come before the move: -0.0297", Math.abs(snow.posY - y0 + 0.0297D) < 1.0E-6D, snow.posY - y0);
            snow.setDead();

            // A mod's throwable (TT's wind charge is one) keeps its own tick: no drag before the move.
            EntityThrowable mod = new EntityThrowable(world) {
                @Override
                protected void onImpact(net.minecraft.util.math.RayTraceResult result) {
                }

                @Override
                protected float getGravityVelocity() {
                    return 0.0F;
                }
            };
            rest(mod, x + 40.0D, AT.getY() + 30.0D, z);
            mod.motionX = 1.5D;
            double x0 = mod.posX;
            tick(mod, 1);
            check("on, a mod's own throwable is not one of today's: it moves 1.5, then 1.12.2's drag", !ThrowableHooks.vanilla(mod)
                    && Math.abs(mod.posX - x0 - 1.5D) < 1.0E-6D && Math.abs(mod.motionX - 1.485D) < 1.0E-6D, mod.posX - x0);
            mod.setDead();

            EntityThrowable sink = rest(new EntityEnderPearl(world), x, AT.getY() + 9.5D, z);
            tick(sink, 30);
            double s0 = sink.posY;
            tick(sink, 5);
            double speed = (sink.posY - s0) / 5.0D;
            check("in still water a pearl sinks at today's 0.12 a tick", !sink.isDead && Math.abs(speed + 0.12D) < 0.002D, speed);
            sink.setDead();

            // Tall grass on stone, outside the pool: today's pearl falls through the grass and lands on the stone.
            BlockPos grass = AT.add(20, 0, 0);
            world.setBlockState(grass.down(), Blocks.STONE.getDefaultState(), 2);
            world.setBlockState(grass, Blocks.TALLGRASS.getDefaultState().withProperty(BlockTallGrass.TYPE, BlockTallGrass.EnumType.GRASS), 2);
            EntityThrowable through = rest(new EntitySnowball(world), grass.getX() + 0.5D, grass.getY() + 3.0D, grass.getZ() + 0.5D);
            double last = through.posY;
            for (int i = 0; i < 60 && !through.isDead; i++) {
                last = through.posY;
                tick(through, 1);
            }
            check("a snowball falls through tall grass (no collision box) to the stone", through.isDead && last < grass.getY() + 0.75D, last);
            on = false;
            EntityThrowable stopped = rest(new EntitySnowball(world), grass.getX() + 0.5D, grass.getY() + 3.0D, grass.getZ() + 0.5D);
            last = stopped.posY;
            for (int i = 0; i < 60 && !stopped.isDead; i++) {
                last = stopped.posY;
                tick(stopped, 1);
            }
            check("off, 1.12.2's snowball stops on the grass", stopped.isDead && last > grass.getY() + 0.75D, last);
            world.setBlockToAir(grass);
            world.setBlockToAir(grass.down());
        });
    }

    /** A 5x5 still-water pool 10 deep under {@link #AT}, its column at the middle. */
    private static void pool(WorldServer world) {
        for (int dx = -3; dx <= 3; dx++) {
            for (int dz = -3; dz <= 3; dz++) {
                for (int y = -1; y <= 10; y++) {
                    boolean wall = Math.abs(dx) == 3 || Math.abs(dz) == 3 || y == -1;
                    world.setBlockState(AT.add(dx, y, dz), wall ? Blocks.STONE.getDefaultState() : Blocks.WATER.getDefaultState(), 2);
                }
            }
        }
    }
}
