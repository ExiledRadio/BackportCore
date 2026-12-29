package com.exiledradio.backportcore.worldgen.pack.host;

import com.exiledradio.backportcore.BackportCore;
import net.minecraft.world.World;
import net.minecraft.world.chunk.IChunkProvider;
import net.minecraft.world.gen.IChunkGenerator;
import net.minecraftforge.fml.common.IWorldGenerator;
import net.minecraftforge.fml.common.registry.GameRegistry;
import net.minecraftforge.fml.relauncher.ReflectionHelper;

import java.util.Arrays;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Random;
import java.util.Set;

/**
 * Backports' own generators of what the packs' biomes list as features already (copper, geodes, blackstone, sulfur
 * caves ...): they step aside in a dimension packs make, and go on as ever in every other.
 */
final class Steps implements IWorldGenerator {
    private static final String OURS = "com.exiledradio.";
    private static final Set<String> FEATURES = new HashSet<String>(Arrays.asList(
            "netherupdatebackport.blocks.NetherGoldGeneration", "netherupdatebackport.netherite.AncientDebrisGeneration",
            "netherupdatebackport.stone.BlackstoneGeneration",
            "cavesandcliffsbackport.amethyst.GeodeGenerator", "cavesandcliffsbackport.copper.CopperOreGenerator",
            "cavesandcliffsbackport.deepslate.DeepslateLayer", "cavesandcliffsbackport.dripstone.DripstoneCaveGenerator",
            "cavesandcliffsbackport.lush.LushCaveGenerator", "cavesandcliffsbackport.powdersnow.PowderSnowGenerator",
            "wildupdatebackport.deepdark.DeepDarkFeatures",
            "trailsandtalesbackport.smithing.copy.CopperOreGenerator", "trailsandtalesbackport.smithing.copy.GeodeGenerator",
            "trickytrialsbackport.copper.CopperOreGenerator", "trickytrialsbackport.tuff.TuffGenerator",
            "gamedropsbackport.icecaves.IceCavesGen", "gamedropsbackport.sulfurcaves.SulfurCavesGen",
            "villagerbackport.flora.FloraWorldGen", "villagerbackport.fox.BerryBushGenerator"));
    private static boolean done;

    private final IWorldGenerator own;

    private Steps(IWorldGenerator own) {
        this.own = own;
    }

    @Override
    public void generate(Random random, int x, int z, World world, IChunkGenerator generator, IChunkProvider provider) {
        if (!(generator instanceof PackGenerator)) {
            this.own.generate(random, x, z, world, generator, provider);
        }
    }

    /** A world with a pack's terrain opens. Each keeps its weight and its place among the others. */
    @SuppressWarnings("unchecked")
    static synchronized void aside() {
        if (done) {
            return;
        }
        done = true;
        try {
            Set<IWorldGenerator> all = (Set<IWorldGenerator>) ReflectionHelper.findField(GameRegistry.class, "worldGenerators").get(null);
            Map<IWorldGenerator, Integer> weights = (Map<IWorldGenerator, Integer>) ReflectionHelper.findField(GameRegistry.class, "worldGeneratorIndex")
                    .get(null);
            Map<IWorldGenerator, Integer> now = new LinkedHashMap<IWorldGenerator, Integer>();
            for (IWorldGenerator g : all) {
                String name = g.getClass().getName();
                boolean feature = name.startsWith(OURS) && FEATURES.contains(name.substring(OURS.length()));
                now.put(feature ? new Steps(g) : g, weights.get(g));
            }
            all.clear();
            weights.clear();
            for (Map.Entry<IWorldGenerator, Integer> e : now.entrySet()) {
                all.add(e.getKey());
                if (e.getValue() != null) {
                    weights.put(e.getKey(), e.getValue());
                }
            }
            ReflectionHelper.findField(GameRegistry.class, "sortedGeneratorList").set(null, null);
        } catch (IllegalAccessException | RuntimeException e) {
            BackportCore.LOGGER.error("The backports' ore and cave generators can't be told of data pack worlds; those have their ores twice.", e);
        }
    }
}
