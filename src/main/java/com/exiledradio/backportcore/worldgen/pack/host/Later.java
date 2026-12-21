package com.exiledradio.backportcore.worldgen.pack.host;

import com.exiledradio.backportcore.BackportCore;
import com.exiledradio.backportcore.waterlog.Waterlogging;
import com.exiledradio.backportcore.worldgen.pack.block.Pos;
import net.minecraft.block.Block;
import net.minecraft.block.BlockBush;
import net.minecraft.block.BlockDynamicLiquid;
import net.minecraft.block.BlockLiquid;
import net.minecraft.block.BlockSnow;
import net.minecraft.block.material.Material;
import net.minecraft.block.state.IBlockState;
import net.minecraft.init.Blocks;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.util.math.BlockPos;
import net.minecraft.world.WorldServer;
import net.minecraft.world.chunk.Chunk;
import net.minecraft.world.gen.ChunkProviderServer;
import net.minecraftforge.event.world.ChunkDataEvent;
import net.minecraftforge.event.world.ChunkEvent;
import net.minecraftforge.fml.common.eventhandler.SubscribeEvent;
import net.minecraftforge.fml.common.gameevent.TickEvent;

import java.util.ArrayList;
import java.util.Collections;
import java.util.Iterator;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.WeakHashMap;

/**
 * The blocks of a new chunk the game looks over once every chunk around it is there: water and lava start to flow,
 * plants with nothing under them go, blocks take the shape their neighbors give them. They wait in the chunk's save.
 */
public final class Later {
    private static final String KEY = "PackLater";
    private static final Map<Chunk, int[]> WAITING = Collections.synchronizedMap(new WeakHashMap<Chunk, int[]>());
    private static final Set<Chunk> LOOK = Collections.synchronizedSet(Collections.newSetFromMap(new WeakHashMap<Chunk, Boolean>()));

    static void put(Chunk chunk, List<Pos> places, int low, int high) {
        if (places.isEmpty()) {
            return;
        }
        Set<Integer> out = new LinkedHashSet<Integer>();
        for (Pos p : places) {
            if (p.y >= low && p.y < high) {
                out.add((p.y + 2048) << 8 | (p.x & 15) << 4 | p.z & 15);
            }
        }
        if (out.isEmpty()) {
            return;
        }
        int[] packed = new int[out.size()];
        int n = 0;
        for (int v : out) {
            packed[n++] = v;
        }
        WAITING.put(chunk, packed);
    }

    @SubscribeEvent
    public void onRead(ChunkDataEvent.Load event) {
        NBTTagCompound own = event.getData().getCompoundTag(BackportCore.MOD_ID);
        if (!event.getWorld().isRemote && own.hasKey(KEY)) {
            WAITING.put(event.getChunk(), own.getIntArray(KEY));
        }
    }

    @SubscribeEvent
    public void onWrite(ChunkDataEvent.Save event) {
        int[] places = WAITING.get(event.getChunk());
        if (places != null) {
            NBTTagCompound own = event.getData().getCompoundTag(BackportCore.MOD_ID);
            own.setIntArray(KEY, places);
            event.getData().setTag(BackportCore.MOD_ID, own);
        }
    }

    @SubscribeEvent
    public void onLoad(ChunkEvent.Load event) {
        if (event.getWorld().isRemote) {
            return;
        }
        ChunkProviderServer provider = ((WorldServer) event.getWorld()).getChunkProvider();
        if (provider != null && provider.chunkGenerator instanceof PackGenerator) {
            ((PackGenerator) provider.chunkGenerator).loaded(event.getChunk());
        }
        if (WAITING.isEmpty()) {
            return;
        }
        Chunk at = event.getChunk();
        for (int dx = -1; dx <= 1; dx++) {
            for (int dz = -1; dz <= 1; dz++) {
                Chunk c = dx == 0 && dz == 0 ? at : provider.getLoadedChunk(at.x + dx, at.z + dz);
                if (c != null && WAITING.containsKey(c)) {
                    LOOK.add(c);
                }
            }
        }
    }

    @SubscribeEvent
    public void onTick(TickEvent.WorldTickEvent event) {
        if (event.phase == TickEvent.Phase.END && !event.world.isRemote && !LOOK.isEmpty()) {
            run((WorldServer) event.world);
        }
    }

    /** Goes over the chunks that are ready. */
    public static void run(WorldServer world) {
        List<Chunk> ready = new ArrayList<Chunk>();
        synchronized (LOOK) {
            for (Iterator<Chunk> it = LOOK.iterator(); it.hasNext(); ) {
                Chunk c = it.next();
                if (c.getWorld() != world) {
                    continue;
                }
                it.remove();
                if (c.isLoaded() && ready(world, c)) {
                    ready.add(c);
                }
            }
        }
        for (Chunk c : ready) {
            int[] places = WAITING.remove(c);
            if (places != null) {
                for (int v : places) {
                    over(world, new BlockPos((c.x << 4) + (v >> 4 & 15), (v >> 8) - 2048, (c.z << 4) + (v & 15)));
                }
                c.markDirty();
            }
        }
    }

    /** Whether the chunks around are loaded and those whose populating reaches in have done it. */
    private static boolean ready(WorldServer world, Chunk c) {
        for (int dx = -1; dx <= 1; dx++) {
            for (int dz = -1; dz <= 1; dz++) {
                Chunk n = world.getChunkProvider().getLoadedChunk(c.x + dx, c.z + dz);
                if (n == null || dx <= 0 && dz <= 0 && !n.isTerrainPopulated()) {
                    return false;
                }
            }
        }
        return true;
    }

    static void over(WorldServer world, BlockPos pos) {
        IBlockState state = world.getBlockState(pos);
        Block block = state.getBlock();
        if (block instanceof BlockLiquid) {
            BlockDynamicLiquid flowing = BlockLiquid.getFlowingBlock(state.getMaterial());
            if (block != flowing) {
                state = flowing.getDefaultState().withProperty(BlockLiquid.LEVEL, state.getValue(BlockLiquid.LEVEL));
                world.setBlockState(pos, state, 2);
            }
            flowing.updateTick(world, pos, state, world.rand);
            return;
        }
        if (state.getMaterial() == Material.AIR) {
            return;
        }
        if (Waterlogging.isAvailable() && Waterlogging.hasWaterSource(world, pos)) {
            Waterlogging.flow(world, pos);
            state = world.getBlockState(pos);
            block = state.getBlock();
        }
        if (block instanceof BlockBush) {
            if (!((BlockBush) block).canBlockStay(world, pos, state)) {
                world.setBlockState(pos, Blocks.AIR.getDefaultState(), 2);
            }
        } else if (block instanceof BlockSnow) {
            // By itself, as today's game looks these blocks over. 1.12.2's own check tells the neighbors, whose snow goes
            // too and tells theirs: over a field of snow that ran the server out of stack.
            if (!block.canPlaceBlockAt(world, pos)) {
                world.setBlockState(pos, Blocks.AIR.getDefaultState(), 2);
            }
        } else {
            state.neighborChanged(world, pos, Blocks.AIR, pos);
        }
    }
}
