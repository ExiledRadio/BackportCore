package com.exiledradio.backportcore.util;

import net.minecraft.block.state.IBlockState;
import net.minecraft.util.math.BlockPos;
import net.minecraft.world.World;
import net.minecraft.world.chunk.Chunk;

/**
 * Block reads around one position, for handlers that look at a changed block's neighbors on every block change
 * (world generators place thousands with updates): a neighbor in the same chunk is read from that chunk, without
 * looking the chunk up again; one in another chunk is read the world's way. The state is the same either way
 * ({@code World.getBlockState} reads the chunk the same way after its height check, which the chunk repeats).
 */
public final class NearStates {

    private NearStates() {
    }

    /** The chunk to pass to {@link #state}: the one holding {@code pos}, already loaded since a block there changed. */
    public static Chunk chunk(World world, BlockPos pos) {
        return world.getChunk(pos);
    }

    public static IBlockState state(World world, Chunk chunk, BlockPos pos) {
        if (pos.getX() >> 4 == chunk.x && pos.getZ() >> 4 == chunk.z && !world.isOutsideBuildHeight(pos)) {
            return chunk.getBlockState(pos);
        }
        return world.getBlockState(pos);
    }
}
