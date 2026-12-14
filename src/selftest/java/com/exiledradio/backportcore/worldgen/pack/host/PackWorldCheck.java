package com.exiledradio.backportcore.worldgen.pack.host;

import com.exiledradio.backportcore.terrain.WorldHeights;
import com.exiledradio.backportcore.worldgen.pack.block.State;
import com.exiledradio.backportcore.worldgen.pack.world.Pipeline;
import com.exiledradio.backportcore.worldgen.pack.world.Proto;
import net.minecraft.block.state.IBlockState;
import net.minecraft.world.World;
import net.minecraft.world.chunk.Chunk;
import net.minecraft.world.chunk.storage.ExtendedBlockStorage;

import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/** For the self-test: a generator's chunks against the engine's own. */
public final class PackWorldCheck {
    private PackWorldCheck() {
    }

    /** @return the first blocks that differ, or null */
    public static String compare(PackGenerator g, int chunkX, int chunkZ, int side) {
        ExecutorService one = Executors.newFixedThreadPool(4);
        World world = null;
        int wrong = 0;
        StringBuilder out = new StringBuilder();
        try {
            Pipeline again = new Pipeline(g.level(), one, g.building, (f, e) -> { }, null, 2000);
            for (int x = chunkX; x < chunkX + side; x++) {
                for (int z = chunkZ; z < chunkZ + side; z++) {
                    Proto p = again.finish(x, z);
                    Chunk c = g.generateChunk(x, z);
                    world = c.getWorld();
                    ExtendedBlockStorage[] slots = c.getBlockStorageArray();
                    for (int i = 0; i < 256 * p.blocks.height; i++) {
                        int column = i / p.blocks.height;
                        int y = p.blocks.minY + i % p.blocks.height;
                        State s = p.blocks.at(i);
                        ExtendedBlockStorage slot = slots[WorldHeights.storageIndex(world, y)];
                        IBlockState is = slot == null ? net.minecraft.init.Blocks.AIR.getDefaultState() : slot.get(column >> 4, y & 15, column & 15);
                        IBlockState want = States.to(s).state;
                        if (is != want && wrong++ < 5) {
                            out.append(s).append(" at ").append((x << 4) + (column >> 4)).append(' ').append(y).append(' ').append((z << 4) + (column & 15))
                                    .append(" is ").append(is).append("; ");
                        }
                    }
                }
            }
        } finally {
            one.shutdownNow();
        }
        return wrong == 0 ? null : wrong + " differ: " + out;
    }

    /** Writes where every structure set starts something: id, chunk x, chunk z a line. @return how many */
    public static int starts(PackGenerator g, int radius, java.io.File to) throws java.io.IOException {
        java.util.List<String> out = new java.util.ArrayList<String>();
        Starts s = g.starts();
        for (Starts.Group group : s.groups.values()) {
            for (int x = -radius; x <= radius; x++) {
                for (int z = -radius; z <= radius; z++) {
                    String id = group.at(x, z);
                    if (id != null) {
                        out.add(id + " " + x + " " + z);
                    }
                }
            }
        }
        java.util.Collections.sort(out);
        java.nio.file.Files.write(to.toPath(), out, java.nio.charset.StandardCharsets.UTF_8);
        return out.size();
    }
}
