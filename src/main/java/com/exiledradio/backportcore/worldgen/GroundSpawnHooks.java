package com.exiledradio.backportcore.worldgen;

import com.exiledradio.backportcore.waterlog.Waterlogging;

import net.minecraft.block.state.IBlockState;
import net.minecraft.entity.EntityLiving;
import net.minecraft.util.math.AxisAlignedBB;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.MathHelper;
import net.minecraft.world.World;
import net.minecraft.world.WorldEntitySpawner;
import net.minecraft.world.biome.Biome;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Patch P37's hooks (asm/GroundSpawnTransformer): 1.13's on-ground spawn spot holds no fluid.
 *
 * <p>1.12.2 asks only that the two blocks a mob stands in are not liquid material. A block that holds water (kelp,
 * seagrass, any block Fluidlogged API waterlogs) is not, so mobs that spawn on the ground (at chunk generation every
 * animal, Lycanites' included) were placed on the sea floor. Current Java's {@code NaturalSpawner.isValidEmptySpawnBlock}
 * also asks for an empty fluid state.
 */
public final class GroundSpawnHooks {

    private GroundSpawnHooks() {
    }

    /** The feet block: vanilla's answer, and no water held there. */
    public static boolean feet(boolean valid, World world, BlockPos pos) {
        return valid && !Waterlogging.hasWater(world, pos);
    }

    /** The head block (the one above the feet): vanilla's answer, and no water held there. */
    public static boolean head(boolean valid, World world, BlockPos pos) {
        return valid && !Waterlogging.hasWater(world, pos.up());
    }

    /** P124: each mob class's box (width, height) as its constructor sets it; built once from the spawn list entry. */
    private static final Map<Class<?>, float[]> SIZES = new ConcurrentHashMap<Class<?>, float[]>();
    private static final float[] UNKNOWN = new float[0];

    /**
     * P124 (asm/WorldGenSpawnRoomTransformer), in place of {@code performWorldGenSpawning}'s spot check: vanilla's
     * answer, and false when the mob's box, standing in the middle of the spot, hits a block (current Java's {@code
     * noCollision}). A wide mob (a horse is 1.4 blocks) no longer starts inside a hill step or a tree trunk and
     * suffocates, and the spawner moves on to the next spot as it does for any refused spot. Blocks in chunks that are
     * not loaded count as empty, so the check never generates a chunk.
     */
    public static boolean worldGenSpot(EntityLiving.SpawnPlacementType type, World world, BlockPos pos, Biome.SpawnListEntry entry) {
        if (!WorldEntitySpawner.canCreatureTypeSpawnAtLocation(type, world, pos)) {
            return false;
        }
        float[] size = entry == null ? UNKNOWN : size(entry, world);
        return size == UNKNOWN || !collides(world, pos.getX() + 0.5D, pos.getY(), pos.getZ() + 0.5D, size[0], size[1]);
    }

    private static float[] size(Biome.SpawnListEntry entry, World world) {
        float[] size = SIZES.get(entry.entityClass);
        if (size == null) {
            try {
                EntityLiving mob = entry.newInstance(world);
                size = mob == null ? UNKNOWN : new float[] {mob.width, mob.height};
            } catch (Exception e) {
                size = UNKNOWN; // performWorldGenSpawning reports the same failure itself
            }
            SIZES.put(entry.entityClass, size);
        }
        return size;
    }

    /** @return true if a box this size, standing at this spot, overlaps a block's collision box in a loaded chunk */
    static boolean collides(World world, double x, double y, double z, float width, float height) {
        double half = width / 2.0D;
        AxisAlignedBB box = new AxisAlignedBB(x - half, y, z - half, x + half, y + height, z + half);
        List<AxisAlignedBB> hits = new ArrayList<AxisAlignedBB>(2);
        BlockPos.MutableBlockPos pos = new BlockPos.MutableBlockPos();
        int maxX = MathHelper.ceil(box.maxX);
        int maxY = MathHelper.ceil(box.maxY);
        int maxZ = MathHelper.ceil(box.maxZ);
        // One block lower than the box too: fences and walls reach up into it.
        for (int bx = MathHelper.floor(box.minX); bx < maxX; bx++) {
            for (int bz = MathHelper.floor(box.minZ); bz < maxZ; bz++) {
                for (int by = MathHelper.floor(box.minY) - 1; by < maxY; by++) {
                    pos.setPos(bx, by, bz);
                    if (!world.isBlockLoaded(pos, false)) {
                        continue;
                    }
                    IBlockState state = world.getBlockState(pos);
                    state.addCollisionBoxToList(world, pos, box, hits, null, false);
                    if (!hits.isEmpty()) {
                        return true;
                    }
                }
            }
        }
        return false;
    }
}
