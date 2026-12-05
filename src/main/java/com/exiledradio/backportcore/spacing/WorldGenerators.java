package com.exiledradio.backportcore.spacing;

import com.exiledradio.backportcore.BackportCore;
import net.minecraft.world.World;
import net.minecraft.world.chunk.IChunkProvider;
import net.minecraft.world.gen.IChunkGenerator;
import net.minecraftforge.fml.common.IWorldGenerator;
import net.minecraftforge.fml.common.registry.GameRegistry;

import javax.annotation.Nullable;
import java.lang.reflect.Field;
import java.util.ArrayList;
import java.util.IdentityHashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.Set;

/**
 * Other mods' {@link IWorldGenerator}s, each run through a {@link Gate} when one is registered for its class.
 *
 * <p>No coremod: once every mod has registered its generators, each gated generator in Forge's
 * {@code GameRegistry} (its set, its weight index and the sorted list) is swapped for a {@link Gated} wrapper that
 * keeps its weight. Forge seeds the random again for every generator of a chunk, so a generator that is skipped
 * shifts no other generator's random. A generator without a gate is left as it is.
 *
 * <p>Caves &amp; Cliffs' own runner (its modded ore heights) calls each generator in the same list, so it calls the
 * wrapper too; {@link #unwrap} gives the mod's own generator back, for code that looks at its class.
 *
 * @since 1.8.0
 */
public final class WorldGenerators {

    /** What runs in place of a gated generator for one chunk. */
    @FunctionalInterface
    public interface Gate {
        /**
         * Called where Forge would call {@code generator.generate} for the chunk. Run it, skip it, or build in its
         * place.
         *
         * @param generator the mod's own generator
         */
        void generate(IWorldGenerator generator, Random random, int chunkX, int chunkZ, World world,
                      IChunkGenerator chunkGenerator, IChunkProvider chunkProvider);
    }

    /** The wrapper that stands in Forge's lists for a gated generator. */
    public static final class Gated implements IWorldGenerator {
        private final IWorldGenerator generator;
        private final Gate gate;

        Gated(IWorldGenerator generator, Gate gate) {
            this.generator = generator;
            this.gate = gate;
        }

        public IWorldGenerator generator() {
            return this.generator;
        }

        @Override
        public void generate(Random random, int chunkX, int chunkZ, World world, IChunkGenerator chunkGenerator,
                             IChunkProvider chunkProvider) {
            this.gate.generate(this.generator, random, chunkX, chunkZ, world, chunkGenerator, chunkProvider);
        }

        @Override
        public String toString() {
            return "Gated[" + this.generator.getClass().getName() + "]";
        }
    }

    /** Generator class name -> its gate. */
    private static final Map<String, Gate> GATES = new LinkedHashMap<String, Gate>();
    private static boolean failed;

    private WorldGenerators() {
    }

    /**
     * Gates every generator of this class (its exact class name). Takes effect at load complete, or at once when
     * called later; a second gate for the same class replaces the first.
     */
    public static synchronized void gate(String generatorClass, Gate gate) {
        GATES.put(generatorClass, gate);
        if (wrapped) {
            apply();
        }
    }

    /** @return the mod's own generator behind a wrapper, else the generator itself */
    public static IWorldGenerator unwrap(IWorldGenerator generator) {
        return generator instanceof Gated ? ((Gated) generator).generator : generator;
    }

    /** @return the registered generator of this class (the mod's own, not a wrapper), or null */
    @Nullable
    public static IWorldGenerator find(String className) {
        List<IWorldGenerator> sorted = sorted();
        if (sorted != null) {
            for (IWorldGenerator g : sorted) {
                if (unwrap(g).getClass().getName().equals(className)) {
                    return unwrap(g);
                }
            }
        }
        return null;
    }

    /** @return every registered generator's class name (the mod's own, not a wrapper's), in Forge's run order */
    public static List<String> classNames() {
        List<String> out = new ArrayList<String>();
        List<IWorldGenerator> sorted = sorted();
        if (sorted != null) {
            for (IWorldGenerator g : sorted) {
                out.add(unwrap(g).getClass().getName());
            }
        }
        return out;
    }

    private static boolean wrapped;

    /** From Core's load complete, after every mod registered its generators; again as a server starts. */
    public static synchronized void apply() {
        wrapped = true;
        if (failed || GATES.isEmpty()) {
            return;
        }
        try {
            Set<IWorldGenerator> set = field("worldGenerators");
            Map<IWorldGenerator, Integer> index = field("worldGeneratorIndex");
            Map<IWorldGenerator, IWorldGenerator> swaps = new IdentityHashMap<IWorldGenerator, IWorldGenerator>();
            for (IWorldGenerator g : set) {
                IWorldGenerator own = unwrap(g);
                Gate gate = GATES.get(own.getClass().getName());
                if (gate == null || g instanceof Gated && ((Gated) g).gate == gate) {
                    continue;
                }
                swaps.put(g, new Gated(own, gate));
            }
            if (swaps.isEmpty()) {
                return;
            }
            for (Map.Entry<IWorldGenerator, IWorldGenerator> e : swaps.entrySet()) {
                Integer weight = index.remove(e.getKey());
                set.remove(e.getKey());
                set.add(e.getValue());
                index.put(e.getValue(), weight == null ? 0 : weight);
                BackportCore.LOGGER.info("Structure spacing: {} now runs through its structure sets' gate.",
                        unwrap(e.getKey()).getClass().getName());
            }
            // Forge sorts again on the next chunk.
            Field sorted = GameRegistry.class.getDeclaredField("sortedGeneratorList");
            sorted.setAccessible(true);
            sorted.set(null, null);
        } catch (Throwable t) {
            failed = true;
            BackportCore.LOGGER.error("Structure spacing is off: Forge's world generator list could not be changed.", t);
        }
    }

    @Nullable
    @SuppressWarnings("unchecked")
    private static List<IWorldGenerator> sorted() {
        try {
            Field f = GameRegistry.class.getDeclaredField("sortedGeneratorList");
            f.setAccessible(true);
            List<IWorldGenerator> list = (List<IWorldGenerator>) f.get(null);
            if (list == null) {
                java.lang.reflect.Method m = GameRegistry.class.getDeclaredMethod("computeSortedGeneratorList");
                m.setAccessible(true);
                m.invoke(null);
                list = (List<IWorldGenerator>) f.get(null);
            }
            return list;
        } catch (Throwable t) {
            return null;
        }
    }

    @SuppressWarnings("unchecked")
    private static <T> T field(String name) throws ReflectiveOperationException {
        Field f = GameRegistry.class.getDeclaredField(name);
        f.setAccessible(true);
        return (T) f.get(null);
    }
}
