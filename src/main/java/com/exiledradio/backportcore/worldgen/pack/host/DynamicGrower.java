package com.exiledradio.backportcore.worldgen.pack.host;

import com.exiledradio.backportcore.compat.DynamicTrees;
import com.exiledradio.backportcore.worldgen.pack.biome.PackBiome;
import com.exiledradio.backportcore.worldgen.pack.feature.Region;
import net.minecraft.world.World;
import net.minecraft.world.biome.Biome;

import javax.annotation.Nullable;
import java.util.IdentityHashMap;
import java.util.Map;

/**
 * Where Dynamic Trees grows a pack world's trees, by its own list of biomes: it does so after the chunk is made, so the
 * pack's trees stood in them. As today's Dynamic Trees, which takes the trees out of the biomes it grows its own in,
 * packs' too. A biome it leaves alone keeps the pack's.
 */
final class DynamicGrower implements Region.Grower {
    private final World world;
    /** A bit for each plant, asked once for a biome: the threads that make chunks ask for every tree. */
    private final Map<PackBiome, Integer> known = new IdentityHashMap<PackBiome, Integer>();
    private int changes;

    private DynamicGrower(World world) {
        this.world = world;
    }

    @Nullable
    static Region.Grower of(World world) {
        return DynamicTrees.loaded() ? new DynamicGrower(world) : null;
    }

    @Override
    public synchronized boolean grows(int plant, PackBiome in) {
        if (this.changes != PackBiomes.changes) {
            this.changes = PackBiomes.changes;
            this.known.clear();
        }
        Integer all = this.known.get(in);
        if (all == null) {
            Biome biome = PackBiomes.biome(in.id);
            all = (DynamicTrees.replacesTrees(this.world, biome) ? 1 << Region.TREE : 0)
                    | (DynamicTrees.replacesCactus(this.world, biome) ? 1 << Region.CACTUS : 0)
                    | (DynamicTrees.replacesFungi(this.world, biome) ? 1 << Region.FUNGUS : 0);
            this.known.put(in, all);
        }
        return (all >> plant & 1) != 0;
    }
}
