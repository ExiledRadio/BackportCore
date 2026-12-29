package com.exiledradio.backportcore.spacing;

import com.exiledradio.backportcore.BackportCore;
import net.minecraft.world.World;
import net.minecraft.world.chunk.IChunkProvider;
import net.minecraft.world.gen.IChunkGenerator;
import net.minecraftforge.fml.common.IWorldGenerator;
import net.minecraftforge.fml.common.registry.GameRegistry;

import javax.annotation.Nullable;
import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.util.ArrayList;
import java.util.IdentityHashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;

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
         * @param generator  the mod's own generator
         * @param registered what Forge had in the list: the mod's generator, or another mod's wrapper around it
         *                   (RLTweaker's), which is what runs where nothing is built in its place
         */
        void generate(IWorldGenerator generator, IWorldGenerator registered, Random random, int chunkX, int chunkZ,
                      World world, IChunkGenerator chunkGenerator, IChunkProvider chunkProvider);
    }

    /** The wrapper that stands in Forge's lists for a gated generator. */
    public static final class Gated implements IWorldGenerator {
        private final IWorldGenerator generator;
        private final IWorldGenerator registered;
        private final Gate gate;

        Gated(IWorldGenerator generator, IWorldGenerator registered, Gate gate) {
            this.generator = generator;
            this.registered = registered;
            this.gate = gate;
        }

        public IWorldGenerator generator() {
            return this.generator;
        }

        @Override
        public void generate(Random random, int chunkX, int chunkZ, World world, IChunkGenerator chunkGenerator,
                             IChunkProvider chunkProvider) {
            this.gate.generate(this.generator, this.registered, random, chunkX, chunkZ, world, chunkGenerator,
                    chunkProvider);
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
     * Gates every generator of this class (its exact class name). Takes effect as a server starts, or at once when
     * called later; a second gate for the same class replaces the first.
     */
    public static synchronized void gate(String generatorClass, Gate gate) {
        GATES.put(generatorClass, gate);
        if (wrapped) {
            apply();
        }
    }

    /**
     * @return the mod's own generator behind a wrapper, else the generator itself. Sees through Core's own wrapper and
     * through another mod's that hands its generator out by {@code getWrappedGenerator()} (RLTweaker wraps Battle
     * Towers and others that way).
     */
    public static IWorldGenerator unwrap(IWorldGenerator generator) {
        IWorldGenerator g = generator;
        for (int depth = 0; depth < 8; depth++) {
            IWorldGenerator inner = g instanceof Gated ? ((Gated) g).generator : foreignInner(g);
            if (inner == null || inner == g) {
                return g;
            }
            g = inner;
        }
        return g;
    }

    /** Class -> its {@code getWrappedGenerator()}, or null where it has none. */
    private static final Map<Class<?>, Method> WRAPPED_GETTERS =
            new ConcurrentHashMap<Class<?>, Method>();
    private static final Method NONE;

    static {
        try {
            NONE = Object.class.getMethod("toString");
        } catch (NoSuchMethodException e) {
            throw new ExceptionInInitializerError(e);
        }
    }

    @Nullable
    private static IWorldGenerator foreignInner(IWorldGenerator g) {
        Method m = WRAPPED_GETTERS.get(g.getClass());
        if (m == null) {
            m = NONE;
            try {
                Method found = g.getClass().getMethod("getWrappedGenerator");
                if (IWorldGenerator.class.isAssignableFrom(found.getReturnType())) {
                    found.setAccessible(true);
                    m = found;
                }
            } catch (NoSuchMethodException | SecurityException ignored) {
                // Not a wrapper.
            }
            WRAPPED_GETTERS.put(g.getClass(), m);
        }
        if (m == NONE) {
            return null;
        }
        try {
            return (IWorldGenerator) m.invoke(g);
        } catch (ReflectiveOperationException | RuntimeException e) {
            return null;
        }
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

    /**
     * As a server starts, once every mod registered its generators and any other mod (RLTweaker at its load
     * complete) wrapped them. Not before: a mod that looks a generator up by its class would no longer find it.
     */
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
                IWorldGenerator registered = g instanceof Gated ? ((Gated) g).registered : g;
                swaps.put(g, new Gated(own, registered, gate));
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
                Method m = GameRegistry.class.getDeclaredMethod("computeSortedGeneratorList");
                m.setAccessible(true);
                m.invoke(null);
                list = (List<IWorldGenerator>) f.get(null);
            }
            return list;
        } catch (Throwable t) {
            // Forge's list cannot be read: the caller leaves the order alone.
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
