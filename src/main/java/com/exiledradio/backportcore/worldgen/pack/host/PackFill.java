package com.exiledradio.backportcore.worldgen.pack.host;

import com.exiledradio.backportcore.mcfunction.BiomeNetwork;
import com.exiledradio.backportcore.terrain.WorldHeights;
import com.exiledradio.backportcore.worldgen.UndergroundBiomes;
import net.minecraft.util.math.BlockPos;
import net.minecraft.world.WorldServer;
import net.minecraft.world.biome.Biome;
import net.minecraft.world.chunk.Chunk;

import javax.annotation.Nullable;
import java.util.function.Predicate;

/** {@code /fillbiome} where packs make the world: block by block, as in 26.4. */
public final class PackFill {
    private PackFill() {
    }

    /** @return how many blocks the filter let through */
    public static int fill(WorldServer world, BlockPos min, BlockPos max, Biome biome, @Nullable Predicate<Biome> filter) {
        int low = WorldHeights.minY(world);
        int high = WorldHeights.maxYExclusive(world);
        int fromY = Math.max(low, min.getY());
        int toY = Math.min(high, max.getY() + 1);
        int blocks = 0;
        Biome[] column = new Biome[high - low];
        for (int cx = min.getX() >> 4; cx <= max.getX() >> 4; cx++) {
            for (int cz = min.getZ() >> 4; cz <= max.getZ() >> 4; cz++) {
                Chunk chunk = world.getChunk(cx, cz);
                int[] ids = null;
                for (int x = Math.max(cx << 4, min.getX()); x <= Math.min(cx << 4 | 15, max.getX()); x++) {
                    for (int z = Math.max(cz << 4, min.getZ()); z <= Math.min(cz << 4 | 15, max.getZ()); z++) {
                        BlockPos.MutableBlockPos pos = new BlockPos.MutableBlockPos(x, 0, z);
                        Biome whole = chunk.getBiome(pos, world.getBiomeProvider());
                        for (int y = low; y < high; y++) {
                            Biome under = UndergroundBiomes.at(world, pos.setPos(x, y, z));
                            column[y - low] = under == null ? whole : under;
                        }
                        boolean changed = false;
                        for (int y = fromY; y < toY; y++) {
                            if (filter != null && !filter.test(column[y - low])) {
                                continue;
                            }
                            blocks++;
                            changed |= column[y - low] != biome;
                            column[y - low] = biome;
                        }
                        if (!changed) {
                            continue;
                        }
                        // The column's own is what its top block is in: rain, spawns and 1.12.2's mods read that one.
                        Biome top = column[Math.max(0, Math.min(high - low - 1, chunk.getHeightValue(x & 15, z & 15) - 1 - low))];
                        UndergroundBiomes.set(world, x, z, low, high, null);
                        int from = 0;
                        for (int y = 1; y <= column.length; y++) {
                            if (y == column.length || column[y] != column[from]) {
                                if (column[from] != top) {
                                    UndergroundBiomes.set(world, x, z, from + low, y + low, column[from]);
                                }
                                from = y;
                            }
                        }
                        if (top != whole) {
                            ids = ids == null ? Chunk112.ids(chunk) : ids;
                            ids[(z & 15) << 4 | x & 15] = Biome.getIdForBiome(top);
                        }
                    }
                }
                if (ids != null) {
                    Chunk112.change(chunk, ids);
                    chunk.markDirty();
                    BiomeNetwork.send(world, chunk);
                }
            }
        }
        return blocks;
    }
}
