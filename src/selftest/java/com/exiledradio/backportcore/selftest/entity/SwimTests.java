package com.exiledradio.backportcore.selftest.entity;

import com.exiledradio.backportcore.CoreConfig;
import com.exiledradio.backportcore.pose.MovementHooks;
import com.exiledradio.backportcore.pose.Pose;
import com.exiledradio.backportcore.pose.PoseNetwork;
import com.exiledradio.backportcore.pose.PoseRules;
import com.exiledradio.backportcore.pose.Poses;
import com.exiledradio.backportcore.pose.SwimMovement;
import com.exiledradio.backportcore.pose.Swimming;

import io.netty.buffer.ByteBuf;
import io.netty.buffer.Unpooled;

import net.minecraft.entity.player.EntityPlayerMP;
import net.minecraft.init.Blocks;
import net.minecraft.util.math.BlockPos;
import net.minecraft.world.WorldServer;
import net.minecraftforge.fml.common.Loader;

import static com.exiledradio.backportcore.selftest.SelfTestRunner.check;
import static com.exiledradio.backportcore.selftest.SelfTestRunner.then;

/**
 * 1.13's swimming as Core's own rule ({@link Swimming}), with no backport asking for it: Core's
 * {@code movement.swimming} decides. A test player sprinting with their eyes under water swims (0.6 x 0.6, eyes 0.4)
 * and moves 1.13's way while the switch is on; with it off the player is 1.12.2's. A player whose client has no
 * Backport Core never swims by Core's switch. Last, two test owners ask through {@link PoseRules#enableSwimming}: then
 * their switches decide (either one) and Core's no longer counts. Runs only without Update Aquatic Backport, which
 * owns swimming when installed (its own suite tests it through this rule).
 */
public final class SwimTests {

    static final String OWNER_A = "backportcore_selftest_swim_a";
    static final String OWNER_B = "backportcore_selftest_swim_b";

    static boolean aOn;
    static boolean bOn;

    private static BlockPos pool;

    private SwimTests() {
    }

    /** A test player standing in the pool, eyes under, told Core's switch as a 1.6.0 client would be. */
    private static EntityPlayerMP swimmer(WorldServer world, String name, boolean coreClient) {
        EntityPlayerMP p = PoseTests.player(world, name);
        p.setLocationAndAngles(pool.getX() + 0.5D, pool.getY(), pool.getZ() + 0.5D, 0.0F, 0.0F);
        p.motionX = p.motionY = p.motionZ = 0.0D;
        if (coreClient) {
            Swimming.markCoreClient(p);
        }
        p.onUpdateEntity();
        p.setLocationAndAngles(pool.getX() + 0.5D, pool.getY(), pool.getZ() + 0.5D, 0.0F, 0.0F);
        return p;
    }

    private static String size(EntityPlayerMP p) {
        return p.width + " x " + p.height + ", eyes " + p.getEyeHeight() + ", pose " + Poses.get(p)
                + ", swimming " + Swimming.isSwimming(p) + ", in water " + p.isInWater();
    }

    private static boolean swimPose(EntityPlayerMP p) {
        return Swimming.isSwimming(p) && Poses.get(p) == Pose.SWIMMING && p.height == 0.6F
                && Math.abs(p.getEyeHeight() - 0.4F) < 1.0E-6F && !Poses.isCrawling(p);
    }

    private static boolean standing(EntityPlayerMP p) {
        return !Swimming.isSwimming(p) && Poses.get(p) != Pose.SWIMMING && p.height == 1.8F;
    }

    public static void schedule() {
        if (Loader.isModLoaded("updateaquaticbackport")) {
            return;
        }
        then(1, "swim setup: a pool four deep", world -> {
            PoseTests.rulesOn = false;
            PoseTests.crawlOn = false;
            CrawlTests.aOn = false;
            CrawlTests.bOn = false;
            CoreConfig.movement.swimming = false;
            BlockPos spawn = world.getSpawnPoint();
            BlockPos base = new BlockPos(spawn.getX() + 48, 180, spawn.getZ() + 96);
            for (BlockPos q : BlockPos.getAllInBox(base.add(-4, -1, -4), base.add(4, 6, 4))) {
                boolean wall = q.getY() == base.getY() - 1 || Math.abs(q.getX() - base.getX()) == 4 || Math.abs(q.getZ() - base.getZ()) == 4;
                world.setBlockState(q, wall && q.getY() < base.getY() + 4 ? Blocks.STONE.getDefaultState()
                        : q.getY() < base.getY() + 4 ? Blocks.WATER.getDefaultState() : Blocks.AIR.getDefaultState(), 2);
            }
            pool = base;
            check("swim: no backport asked, so Core's own switch decides", Swimming.byCore() && !Swimming.asked("updateaquaticbackport"), "");
            check("swim: movement.swimming off: swimming off, engine inactive", !Swimming.on() && !Swimming.on(Swimming.CORE) && !Poses.active(), "");
            EntityPlayerMP p = swimmer(world, "swimOff", true);
            p.setSprinting(true);
            p.onUpdateEntity();
            check("swim off: sprinting under water: no swim, vanilla's 1.8", standing(p) && p.isInWater() && Swimming.eyesInWater(p), size(p));
            p.setSprinting(true);
            check("swim off: sprinting in water keeps vanilla's 0.8 slowdown and 0.02 pull",
                    MovementHooks.waterSlowDown(0.8F, p) == 0.8F && MovementHooks.waterGravity(p) == MovementHooks.WATER_GRAVITY, "");
        });

        then(1, "swim: Core's switch on", world -> {
            CoreConfig.movement.swimming = true;
            check("swim on: swimming on, engine active", Swimming.on() && Swimming.on(Swimming.CORE) && Poses.active(), "");
            EntityPlayerMP p = swimmer(world, "swimOn", true);
            check("under water, not sprinting: stands, not swimming", standing(p) && Swimming.canSwim(p), size(p));
            p.setSprinting(true);
            p.onUpdateEntity();
            check("sprinting with eyes under water: swims, 0.6 x 0.6, eyes 0.4", swimPose(p), size(p));
            check("swimming box is 0.6 tall", Math.abs(p.getEntityBoundingBox().maxY - p.getEntityBoundingBox().minY - 0.6D) < 1.0E-6D, p.getEntityBoundingBox());
            check("sprinting: 1.13's 0.9 slowdown in water", MovementHooks.waterSlowDown(0.8F, p) == SwimMovement.SPRINT_SLOWDOWN, MovementHooks.waterSlowDown(0.8F, p));
            check("sprinting: no pull down in water", MovementHooks.waterGravity(p) == 0.0D, MovementHooks.waterGravity(p));
            p.setSprinting(false);
            check("not sprinting: 1.13's pull, 0.08 / 16", Math.abs(MovementHooks.waterGravity(p) - 0.005D) < 1.0E-9D, MovementHooks.waterGravity(p));
            p.onUpdateEntity();
            check("sprint stops: swimming stops, stands (room above)", standing(p), size(p));

            p.setSprinting(true);
            p.onUpdateEntity();
            p.capabilities.isFlying = true;
            p.onUpdateEntity();
            check("flying: no swim", !Swimming.isSwimming(p), size(p));
            p.capabilities.isFlying = false;

            // A player whose client has no Backport Core (or one before 1.6.0) is never sent the switch: no swim.
            EntityPlayerMP v = swimmer(world, "swimVanillaClient", false);
            v.setSprinting(true);
            v.onUpdateEntity();
            check("client without Core: sprinting under water: no swim", standing(v), size(v));
            check("client without Core: vanilla's 0.8 and 0.02", MovementHooks.waterSlowDown(0.8F, v) == 0.8F
                    && MovementHooks.waterGravity(v) == MovementHooks.WATER_GRAVITY, "");

            // Switched off mid-swim: back to vanilla's pose.
            EntityPlayerMP q = swimmer(world, "swimToggle", true);
            q.setSprinting(true);
            q.onUpdateEntity();
            check("toggle: swimming", swimPose(q), size(q));
            CoreConfig.movement.swimming = false;
            q.onUpdateEntity();
            check("switch off mid-swim: vanilla's 0.6 x 1.8, no swim", standing(q) && !Poses.active(), size(q));
            CoreConfig.movement.swimming = true;
            Swimming.forgetClient(q);
            Swimming.forgetClient(p);
        });

        then(1, "swim: the switch packet", world -> {
            ByteBuf buf = Unpooled.buffer();
            new PoseNetwork.SwimSwitchPacket(true).toBytes(buf);
            PoseNetwork.SwimSwitchPacket back = new PoseNetwork.SwimSwitchPacket();
            back.fromBytes(buf);
            check("swim switch packet: round trip", back.on() && buf.readableBytes() == 0, buf.readableBytes());
            check("swim switch: 1.6.1 and later clients read it", PoseNetwork.readsSwimSwitch("1.6.1") && PoseNetwork.readsSwimSwitch("1.6.2")
                    && PoseNetwork.readsSwimSwitch("1.10.0") && PoseNetwork.readsSwimSwitch("@VERSION@"), "");
            check("swim switch: older or missing clients do not", !PoseNetwork.readsSwimSwitch("1.6.0") && !PoseNetwork.readsSwimSwitch("1.5.2") && !PoseNetwork.readsSwimSwitch("1.5.10")
                    && !PoseNetwork.readsSwimSwitch(null), "");
            // A client's copy of the server's value never reaches the server thread's own decision.
            Swimming.receivedServerSwitch(Boolean.FALSE);
            check("server thread follows its own config, not a client's copy", Swimming.on(), "");
            Swimming.receivedServerSwitch(null);
        });

        then(1, "moves: Core's crawl and crouch switches (1.6.1)", world -> {
            ByteBuf buf = Unpooled.buffer();
            new PoseNetwork.SwimSwitchPacket(true, true, false).toBytes(buf);
            PoseNetwork.SwimSwitchPacket back = new PoseNetwork.SwimSwitchPacket();
            back.fromBytes(buf);
            check("moves packet: three switches round trip", back.on() && back.crawl() && !back.crouch() && buf.readableBytes() == 0, buf.readableBytes());
            ByteBuf old = Unpooled.buffer();
            old.writeBoolean(true);
            PoseNetwork.SwimSwitchPacket fromOld = new PoseNetwork.SwimSwitchPacket();
            fromOld.fromBytes(old);
            check("moves packet: a 1.6.0 server's one byte leaves crawl and crouch off", fromOld.on() && !fromOld.crawl() && !fromOld.crouch(), "");
            EntityPlayerMP n = PoseTests.player(world, "movesCrouch");
            CoreConfig.movement.shortCrouch = true;
            check("short crouch by Core: not for a player without Core 1.6.1", !com.exiledradio.backportcore.pose.Poses.shortCrouch(n), "");
            com.exiledradio.backportcore.pose.CoreMoves.markClient(n);
            check("short crouch by Core: on for a player with Core 1.6.1", com.exiledradio.backportcore.pose.Poses.shortCrouch(n)
                    && com.exiledradio.backportcore.pose.Poses.height(n, com.exiledradio.backportcore.pose.Pose.SNEAKING) == 1.5F, "");
            CoreConfig.movement.shortCrouch = false;
            check("short crouch by Core: off with its switch off", !com.exiledradio.backportcore.pose.Poses.shortCrouch(n), "");
            com.exiledradio.backportcore.pose.CoreMoves.forgetClient(n);
            check("version gate: 1.6.0 clients get no swim switch", !PoseNetwork.readsSwimSwitch("1.6.0") && PoseNetwork.readsSwimSwitch("1.6.1"), "");
        });

        then(1, "swim: backports ask (either switch), Core's no longer counts", world -> {
            PoseRules.enableSwimming(OWNER_A, () -> aOn);
            PoseRules.enableSwimming(OWNER_B, () -> bOn);
            aOn = false;
            bOn = false;
            check("owners asked: Core's switch no longer decides", !Swimming.byCore() && Swimming.asked(OWNER_A) && !Swimming.on(Swimming.CORE), "");
            check("both owners off, Core's on: swimming off", CoreConfig.movement.swimming && !Swimming.on(), "");
            EntityPlayerMP n = swimmer(world, "swimNone", false);
            n.setSprinting(true);
            n.onUpdateEntity();
            check("both off: no swim", standing(n), size(n));
            aOn = true;
            check("A on: swimming on", Swimming.on() && Swimming.on(OWNER_A) && !Swimming.on(OWNER_B), "");
            // With a backport's switch, which it requires on both sides, every player swims.
            EntityPlayerMP p = swimmer(world, "swimA", false);
            p.setSprinting(true);
            p.onUpdateEntity();
            check("A only: swims", swimPose(p), size(p));
            aOn = false;
            bOn = true;
            p.onUpdateEntity();
            check("B only: still swims", swimPose(p), size(p));
            CoreConfig.movement.swimming = false;
            check("Core's switch off changes nothing while an owner is on", Swimming.on(), "");
            bOn = false;
            p.onUpdateEntity();
            check("both off mid-swim: vanilla's pose", standing(p), size(p));
            CoreConfig.movement.swimming = true;
            for (BlockPos q : BlockPos.getAllInBox(pool.add(-4, -1, -4), pool.add(4, 6, 4))) {
                world.setBlockState(q, Blocks.AIR.getDefaultState(), 2);
            }
        });
    }
}
