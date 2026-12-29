package com.exiledradio.backportcore.selftest.entity;

import com.exiledradio.backportcore.pose.Crawling;
import com.exiledradio.backportcore.pose.Pose;
import com.exiledradio.backportcore.pose.PoseRules;
import com.exiledradio.backportcore.pose.Poses;

import net.minecraft.block.BlockTrapDoor;
import net.minecraft.entity.player.EntityPlayerMP;
import net.minecraft.init.Blocks;
import net.minecraft.util.EnumFacing;
import net.minecraft.util.math.BlockPos;
import net.minecraft.world.WorldServer;

import static com.exiledradio.backportcore.selftest.SelfTestRunner.check;
import static com.exiledradio.backportcore.selftest.SelfTestRunner.then;

/**
 * Crawling through {@link PoseRules#enableCrawling}, with no pose rules of the backport's own: two test owners
 * stand in for two backports. A player under a closed bottom-half trapdoor (1.0 of room) crawls while either
 * owner's switch is on, and stands as in 1.12.2 with both off.
 */
public final class CrawlTests {

    static final String OWNER_A = "backportcore_selftest_a";
    static final String OWNER_B = "backportcore_selftest_b";

    public static boolean aOn;
    public static boolean bOn;

    private static BlockPos base;

    private CrawlTests() {
    }

    public static void register() {
        PoseRules.enableCrawling(OWNER_A, () -> aOn);
        PoseRules.enableCrawling(OWNER_B, () -> bOn);
    }

    /** @return a test player put under the trapdoor, after one tick */
    private static EntityPlayerMP underTrapdoor(WorldServer world, String name) {
        EntityPlayerMP p = PoseTests.player(world, name);
        p.setLocationAndAngles(base.getX() + 0.5D, base.getY(), base.getZ() + 0.5D, 0.0F, 0.0F);
        p.onUpdateEntity();
        return p;
    }

    private static String size(EntityPlayerMP p) {
        return p.width + " x " + p.height + ", eyes " + p.getEyeHeight() + ", pose " + Poses.get(p);
    }

    private static boolean crawling(EntityPlayerMP p) {
        return Poses.get(p) == Pose.SWIMMING && Poses.isCrawling(p) && p.height == 0.6F && Math.abs(p.getEyeHeight() - 0.4F) < 1.0E-6F;
    }

    public static void schedule() {
        then(1, "crawl setup: a closed trapdoor at head height", world -> {
            PoseTests.rulesOn = false;
            PoseTests.crawlOn = false;
            aOn = false;
            bOn = false;
            BlockPos spawn = world.getSpawnPoint();
            base = new BlockPos(spawn.getX() + 24, 180, spawn.getZ() + 96);
            for (BlockPos q : BlockPos.getAllInBox(base.add(-2, -1, -2), base.add(2, 3, 2))) {
                world.setBlockState(q, q.getY() == base.getY() - 1 ? Blocks.STONE.getDefaultState() : Blocks.AIR.getDefaultState(), 2);
            }
            world.setBlockState(base.up(), Blocks.TRAPDOOR.getDefaultState()
                    .withProperty(BlockTrapDoor.FACING, EnumFacing.NORTH)
                    .withProperty(BlockTrapDoor.OPEN, false)
                    .withProperty(BlockTrapDoor.HALF, BlockTrapDoor.DoorHalf.BOTTOM), 2);
            check("crawl owners registered", Crawling.asked(OWNER_A) && Crawling.asked(OWNER_B), "");
            check("both switches off: crawling off, engine inactive", !Crawling.on() && !Poses.active(), "");
        });

        then(1, "crawl: one owner on", world -> {
            aOn = true;
            check("owner A on: crawling on, engine active", Crawling.on() && Crawling.on(OWNER_A) && !Crawling.on(OWNER_B) && Poses.active(), "");
            check("owner A on: the library slows crawlers", Crawling.slowedHere(), "");
            EntityPlayerMP p = underTrapdoor(world, "crawlA");
            check("A only, under a trapdoor: crawls (SWIMMING out of water, 0.6 x 0.6, eyes 0.4)", crawling(p), size(p));
            float start = p.getHealth();
            boolean inside = false;
            for (int i = 0; i < 100; i++) {
                p.onUpdateEntity();
                inside |= p.isEntityInsideOpaqueBlock();
            }
            check("A only, 100 ticks under the trapdoor: still crawling, no damage", crawling(p) && !inside && p.getHealth() >= start, size(p));
            world.setBlockState(base.up(), Blocks.TRAPDOOR.getDefaultState().withProperty(BlockTrapDoor.OPEN, true), 2);
            p.onUpdateEntity();
            check("trapdoor opened: stands, 0.6 x 1.8", Poses.get(p) == Pose.STANDING && p.height == 1.8F, size(p));
            world.setBlockState(base.up(), Blocks.TRAPDOOR.getDefaultState(), 2);

            aOn = false;
            bOn = true;
            EntityPlayerMP q = underTrapdoor(world, "crawlB");
            check("B only, under a trapdoor: crawls", crawling(q), size(q));
        });

        then(1, "crawl: both on, then both off", world -> {
            aOn = true;
            bOn = true;
            EntityPlayerMP p = underTrapdoor(world, "crawlAB");
            check("A and B on, under a trapdoor: crawls", crawling(p), size(p));
            aOn = false;
            p.onUpdateEntity();
            check("A turned off, B still on: still crawls", crawling(p), size(p));
            bOn = false;
            check("both off: crawling off", !Crawling.on(), "");
            EntityPlayerMP q = underTrapdoor(world, "crawlNone");
            check("both off, under a trapdoor: no crawl, vanilla's 1.8 box", Poses.get(q) != Pose.SWIMMING && q.height == 1.8F, size(q));
            p.onUpdateEntity();
            check("both off mid-crawl: back to vanilla's pose", Poses.get(p) == Pose.STANDING, size(p));

            // A backport with its own rules answering crawls() (built before the API) slows its own crawlers.
            aOn = true;
            PoseTests.rulesOn = true;
            PoseTests.crawlOn = true;
            check("legacy crawls() rule on: the library leaves the slowdown to it", !Crawling.slowedHere(), "");
            PoseTests.crawlOn = false;
            check("legacy rule not crawling: the library slows", Crawling.slowedHere(), "");
            PoseTests.rulesOn = false;
            aOn = false;
            for (BlockPos q2 : BlockPos.getAllInBox(base.add(-2, -1, -2), base.add(2, 3, 2))) {
                world.setBlockState(q2, Blocks.AIR.getDefaultState(), 2);
            }
        });
    }
}
