package com.exiledradio.backportcore.selftest.worldgen;

import net.minecraft.entity.Entity;
import net.minecraft.util.math.BlockPos;
import net.minecraft.entity.EntityLiving;
import net.minecraft.entity.passive.AbstractHorse;
import net.minecraft.init.Biomes;
import net.minecraft.world.WorldEntitySpawner;
import net.minecraft.world.WorldServer;

import java.util.ArrayList;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;
import java.util.Random;

import static com.exiledradio.backportcore.selftest.SelfTestRunner.check;
import static com.exiledradio.backportcore.selftest.SelfTestRunner.then;

/**
 * P124 (asm/WorldGenSpawnRoomTransformer): mobs placed at chunk generation get room for their box. Generates an area
 * far from spawn, then runs chunk generation's spawning with the plains list (horses) over every chunk of it again, and
 * counts the mobs from those runs whose box starts inside a block.
 */
public final class WorldGenSpawnTests {

    private static final int CX = 4000;
    private static final int CZ = 4000;
    private static final int SIZE = 16;

    private WorldGenSpawnTests() {
    }

    public static void schedule() {
        then(20, "worldgen spawning: room for the mob's box", WorldGenSpawnTests::run);
    }

    private static void run(WorldServer world) {
        // The whole area first: later chunks' trees can grow over mobs placed while the area was generating.
        for (int x = 0; x <= SIZE + 1; x++) {
            for (int z = 0; z <= SIZE + 1; z++) {
                world.getChunkProvider().provideChunk(CX + x, CZ + z);
            }
        }
        Map<Entity, Boolean> before = new IdentityHashMap<Entity, Boolean>();
        for (Entity e : world.loadedEntityList) {
            before.put(e, Boolean.TRUE);
        }
        Random random = new Random(124L);
        for (int round = 0; round < 6; round++) {
            for (int x = 0; x < SIZE; x++) {
                for (int z = 0; z < SIZE; z++) {
                    WorldEntitySpawner.performWorldGenSpawning(world, Biomes.PLAINS, (CX + x) * 16 + 8, (CZ + z) * 16 + 8, 16, 16, random);
                }
            }
        }
        int mobs = 0;
        int horses = 0;
        List<String> inside = new ArrayList<String>();
        for (Entity e : new ArrayList<Entity>(world.loadedEntityList)) {
            if (before.containsKey(e) || !(e instanceof EntityLiving)) {
                continue;
            }
            mobs++;
            if (e instanceof AbstractHorse) {
                horses++;
            }
            if (!world.getCollisionBoxes(null, e.getEntityBoundingBox()).isEmpty()) {
                inside.add(e.getName() + "@" + e.getPosition());
            }
        }
        // The seed is random: the area may be sea, where plains' horses have nowhere to stand.
        int land = 0;
        for (int x = 0; x < SIZE; x++) {
            for (int z = 0; z < SIZE; z++) {
                BlockPos top = world.getTopSolidOrLiquidBlock(new BlockPos((CX + x) * 16 + 8, 0, (CZ + z) * 16 + 8));
                land += world.getBlockState(top).getMaterial().isLiquid() ? 0 : 1;
            }
        }
        check("worldgen spawning placed mobs, horses among them", land < SIZE * SIZE / 2 || mobs > 50 && horses > 5,
                mobs + " mobs, " + horses + " horses, " + land + "/" + SIZE * SIZE + " land chunks");
        check("worldgen spawning: no mob starts inside a block", inside.isEmpty(),
                inside.size() + " of " + mobs + " " + (inside.size() > 12 ? inside.subList(0, 12) : inside));
        for (Entity e : new ArrayList<Entity>(world.loadedEntityList)) {
            if (!before.containsKey(e) && e instanceof EntityLiving) {
                e.setDead();
            }
        }
    }
}
