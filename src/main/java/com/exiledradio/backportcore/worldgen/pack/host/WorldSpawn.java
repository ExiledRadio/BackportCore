package com.exiledradio.backportcore.worldgen.pack.host;

import com.exiledradio.backportcore.BackportCore;
import com.exiledradio.backportcore.terrain.WorldHeights;
import com.exiledradio.backportcore.worldgen.pack.world.Level;
import net.minecraft.block.material.Material;
import net.minecraft.block.state.IBlockState;
import net.minecraft.util.math.AxisAlignedBB;
import net.minecraft.util.math.BlockPos;
import net.minecraft.world.World;
import net.minecraft.world.WorldServer;
import net.minecraft.world.chunk.Chunk;
import net.minecraftforge.event.world.WorldEvent;
import net.minecraftforge.fml.common.ObfuscationReflectionHelper;
import net.minecraftforge.fml.common.eventhandler.EventPriority;
import net.minecraftforge.fml.common.eventhandler.SubscribeEvent;

import javax.annotation.Nullable;

/** The first spawn of a world a pack makes, found as today's game finds it. */
public final class WorldSpawn {
    private static final int RANGE = 5;

    WorldSpawn() {
    }

    @SubscribeEvent(priority = EventPriority.HIGH)
    public void onSpawn(WorldEvent.CreateSpawnPosition event) {
        PackGenerator g = PackWorlds.generator(event.getWorld());
        if (g == null) {
            return;
        }
        WorldServer world = (WorldServer) event.getWorld();
        world.getWorldInfo().setSpawn(find(world, g.level));
        event.setCanceled(true);
        if (event.getSettings().isBonusChestEnabled()) {
            try {
                ObfuscationReflectionHelper.findMethod(WorldServer.class, "func_73047_i", void.class).invoke(world);
            } catch (ReflectiveOperationException e) {
                BackportCore.LOGGER.error("The bonus chest can't be placed.", e);
            }
        }
    }

    private static BlockPos find(WorldServer world, Level level) {
        if (level.debug) {
            return new BlockPos(0, 80, 0);
        }
        boolean ceiling = PackWorlds.dimension(world.provider.getDimension()).ceiling();
        int[] origin = level.origin();
        int x = 0;
        int z = 0;
        int stepX = 0;
        int stepZ = -1;
        for (int i = 0; i < (2 * RANGE + 1) * (2 * RANGE + 1); i++) {
            BlockPos found = inChunk(world, level, ceiling, world.getChunk(origin[0] + x, origin[1] + z));
            if (found != null) {
                return found;
            }
            if (x == z || x < 0 && x == -z || x > 0 && x == 1 - z) {
                int was = stepX;
                stepX = -stepZ;
                stepZ = was;
            }
            x += stepX;
            z += stepZ;
        }
        int midX = (origin[0] << 4) + 8;
        int midZ = (origin[1] << 4) + 8;
        int y = level.spawnHeight();
        if (y < lowest(world, level)) {
            y = top(world.getChunk(origin[0], origin[1]), level, midX, midZ, 0);
        }
        return new BlockPos(midX, y, midZ);
    }

    @Nullable
    private static BlockPos inChunk(WorldServer world, Level level, boolean ceiling, Chunk chunk) {
        for (int x = chunk.x << 4; x < (chunk.x << 4) + 16; x++) {
            for (int z = chunk.z << 4; z < (chunk.z << 4) + 16; z++) {
                BlockPos found = inColumn(world, level, ceiling, chunk, x, z);
                if (found != null) {
                    return found;
                }
            }
        }
        return null;
    }

    @Nullable
    private static BlockPos inColumn(WorldServer world, Level level, boolean ceiling, Chunk chunk, int x, int z) {
        int from = ceiling ? level.spawnHeight() : top(chunk, level, x, z, 1);
        if (from < lowest(world, level)) {
            return null;
        }
        int surface = top(chunk, level, x, z, 0);
        if (surface <= from && surface > top(chunk, level, x, z, 2)) {
            return null;
        }
        BlockPos.MutableBlockPos pos = new BlockPos.MutableBlockPos();
        for (int y = from + 1; y >= lowest(world, level); y--) {
            IBlockState state = world.getBlockState(pos.setPos(x, y, z));
            if (state.getMaterial().isLiquid()) {
                return null;
            }
            AxisAlignedBB box = state.getCollisionBoundingBox(world, pos);
            if (box != null && box.maxY == 1.0D && box.minX == 0.0D && box.minZ == 0.0D && box.maxX == 1.0D && box.maxZ == 1.0D) {
                return new BlockPos(x, y + 1, z);
            }
        }
        return null;
    }

    /** The lowest block of the dimension this world has. */
    private static int lowest(World world, Level level) {
        return Math.max(level.minY, WorldHeights.minY(world));
    }

    /** One above the highest block (0) of any kind, (1) that stops a body or flows, (2) that stops a body. */
    private static int top(Chunk chunk, Level level, int x, int z, int kind) {
        for (int y = Math.min(level.minY + level.height, WorldHeights.maxYExclusive(chunk.getWorld())) - 1; y >= lowest(chunk.getWorld(), level); y--) {
            Material m = chunk.getBlockState(x, y, z).getMaterial();
            if (m != Material.AIR && (kind == 0 || m.blocksMovement() || kind == 1 && m.isLiquid())) {
                return y + 1;
            }
        }
        return lowest(chunk.getWorld(), level);
    }
}
