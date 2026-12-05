package com.exiledradio.backportcore.light.client;

import com.exiledradio.backportcore.light.LightEngine;
import net.minecraft.block.Block;
import net.minecraft.block.BlockFarmland;
import net.minecraft.block.BlockGrassPath;
import net.minecraft.block.BlockSlab;
import net.minecraft.block.BlockStairs;
import net.minecraft.block.state.IBlockState;
import net.minecraft.util.EnumFacing;
import net.minecraft.util.math.BlockPos;
import net.minecraft.world.ChunkCache;
import net.minecraft.world.EnumSkyBlock;
import net.minecraft.world.World;

/**
 * Patch P126 (asm/LightShapesTransformer): how the client lights blocks that are not full cubes and hold no light of
 * their own (slabs, stairs, farmland, paths; 1.12.2's "use neighbor brightness" blocks), with the light engine on.
 *
 * <p>1.12.2 gives such a block the brightest light of all six neighbors, at full strength. Light comes through faces
 * that are full too, so a bottom slab on a lit floor or a stair against a lit wall takes light from the wrong side,
 * and the open side of a slab under an overhang shows the wrong shade. From 1.14 on light flows into these blocks
 * through their open faces and loses one level on the way, as into any other block. This does the same for the
 * render: light from each open face, one level less (sky light at 15 straight down keeps 15), never below the
 * block's own stored light. Alfheim, which the engine takes over, did this as well.
 *
 * <p>Render only: {@code ChunkCache.getLightForExt} (chunk meshes) and {@code World.getLightFromNeighborsFor} (entity
 * and particle brightness) are client methods. Game rules (spawning, growth) read light as before.
 */
public final class LightShapes {

    private static final EnumFacing[] FACES = EnumFacing.values();

    private LightShapes() {
    }

    /** ChunkCache.getLightForExt: the light, or -1 for 1.12.2's own code. */
    public static int cache(ChunkCache cache, EnumSkyBlock type, BlockPos pos) {
        if (!LightEngine.active()) {
            return -1;
        }
        net.minecraft.client.multiplayer.WorldClient w = net.minecraft.client.Minecraft.getMinecraft().world;
        if (type == EnumSkyBlock.SKY && (w == null || !w.provider.hasSkyLight())) {
            return -1;
        }
        IBlockState state = cache.getBlockState(pos);
        return state.useNeighborBrightness() ? rule(cache, state, type, pos) : -1;
    }

    /** World.getLightFromNeighborsFor: the light, or -1 for 1.12.2's own code. */
    public static int world(World world, EnumSkyBlock type, BlockPos pos) {
        if (!LightEngine.active() || type == EnumSkyBlock.SKY && !world.provider.hasSkyLight()
                || !world.isBlockLoaded(pos)) {
            return -1;
        }
        IBlockState state = world.getBlockState(pos);
        return state.useNeighborBrightness() ? rule(world, state, type, pos) : -1;
    }

    private static int rule(Object access, IBlockState state, EnumSkyBlock type, BlockPos pos) {
        int light = raw(access, type, pos);
        Block block = state.getBlock();
        for (int i = 0; i < FACES.length && light < 15; i++) {
            EnumFacing face = FACES[i];
            if (!open(state, block, face)) {
                continue;
            }
            int n = raw(access, type, pos.offset(face));
            light = Math.max(light, type == EnumSkyBlock.SKY && face == EnumFacing.UP && n == 15 ? 15 : n - 1);
        }
        return light;
    }

    private static int raw(Object access, EnumSkyBlock type, BlockPos pos) {
        return access instanceof ChunkCache ? ((ChunkCache) access).getLightFor(type, pos)
                : ((World) access).getLightFor(type, pos);
    }

    /** Whether light comes in through this face: not through the full face of a slab, stair, farmland or path. */
    private static boolean open(IBlockState state, Block block, EnumFacing face) {
        if (block instanceof BlockSlab) {
            if (((BlockSlab) block).isDouble() || !state.getPropertyKeys().contains(BlockSlab.HALF)) {
                return face.getAxis() != EnumFacing.Axis.Y;
            }
            return face.getAxis() != EnumFacing.Axis.Y
                    || face == (state.getValue(BlockSlab.HALF) == BlockSlab.EnumBlockHalf.TOP ? EnumFacing.DOWN : EnumFacing.UP);
        }
        if (block instanceof BlockStairs) {
            if (!state.getPropertyKeys().contains(BlockStairs.HALF)) {
                return face.getAxis() != EnumFacing.Axis.Y;
            }
            return face.getAxis() != EnumFacing.Axis.Y
                    || face == (state.getValue(BlockStairs.HALF) == BlockStairs.EnumHalf.TOP ? EnumFacing.DOWN : EnumFacing.UP);
        }
        if (block instanceof BlockFarmland || block instanceof BlockGrassPath) {
            return face != EnumFacing.DOWN;
        }
        // Other blocks marked this way let light through (glass, leaves, modded shapes): every side.
        return true;
    }
}
