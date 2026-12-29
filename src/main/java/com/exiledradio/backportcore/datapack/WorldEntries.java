package com.exiledradio.backportcore.datapack;

import com.exiledradio.backportcore.BackportCore;
import com.exiledradio.backportcore.worldgen.WideBiomes;
import com.exiledradio.backportcore.worldgen.pack.host.PackBiomes;

import net.minecraft.util.ResourceLocation;
import net.minecraft.world.biome.Biome;
import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.event.world.WorldEvent;
import net.minecraftforge.fml.common.Loader;
import net.minecraftforge.fml.common.ModContainer;
import net.minecraftforge.fml.common.eventhandler.EventPriority;
import net.minecraftforge.fml.common.eventhandler.SubscribeEvent;
import net.minecraftforge.registries.ForgeRegistry;
import net.minecraftforge.registries.IForgeRegistry;
import net.minecraftforge.registries.IForgeRegistryEntry;
import net.minecraftforge.registries.RegistryManager;

import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.util.ArrayList;
import java.util.BitSet;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * Registry entries one world's data packs need (enchantments, and the newer blocks its structures use), added while that
 * world is open: what today's game does with its dynamic registries when a world opens.
 *
 * <p>They go in before the world loads. Forge then gives every name in the world's save its saved number, so a number
 * never changes; a name the save does not know yet Forge takes from its frozen copy of startup, which lacks these, so
 * {@link #settle} puts those in again as the overworld loads, before its chunks, at the next free number (saved from
 * then on). When a local world closes, and when a client leaves a server, Forge puts every registry back to startup's
 * by itself.
 *
 * @since 1.9.0
 */
public final class WorldEntries {

    private static final class Entry<V extends IForgeRegistryEntry<V>> {
        final IForgeRegistry<V> registry;
        final V value;

        Entry(IForgeRegistry<V> registry, V value) {
            this.registry = registry;
            this.value = value;
        }

        void settle() {
            if (!this.registry.containsKey(this.value.getRegistryName())) {
                try {
                    put(this.registry, this.value, -1);
                } catch (IllegalStateException e) {
                    if (!(this.value instanceof Biome)) {
                        throw e;
                    }
                    // Numbers the save keeps for mods that are gone count too, and only now are known.
                    PackBiomes.unfit((Biome) this.value);
                }
            }
        }
    }

    private static final List<Entry<?>> ADDED = new ArrayList<Entry<?>>();
    private static Method add;
    private static Field availability;
    private static Field max;

    private WorldEntries() {
    }

    /** Core's pre-init. */
    public static void init() {
        MinecraftForge.EVENT_BUS.register(new Events());
    }

    /**
     * Server, before the world loads: adds an entry for as long as the world is open.
     *
     * @param value named, and not in the registry
     */
    public static synchronized <V extends IForgeRegistryEntry<V>> void add(IForgeRegistry<V> registry, V value) {
        put(registry, value, -1);
        ADDED.add(new Entry<V>(registry, value));
    }

    /**
     * Client: adds a server's entry at the server's number.
     *
     * @return the number it got
     */
    public static synchronized <V extends IForgeRegistryEntry<V>> int addRemote(IForgeRegistry<V> registry, V value, int number) {
        return put(registry, value, number);
    }

    /** The save's numbers are in: every entry Forge dropped, as the save did not know it, goes in again. */
    static synchronized void settle() {
        for (Entry<?> e : ADDED) {
            e.settle();
        }
    }

    /** The world closed: Forge has put (or, on a dedicated server, need not put) the registries back. */
    static synchronized void closed() {
        ADDED.clear();
    }

    /** @return how many entries the open world added */
    public static synchronized int count() {
        return ADDED.size();
    }

    /** @return the names the open world's packs added, by registry ({@code join/ClientView}) */
    public static synchronized Map<ResourceLocation, Set<ResourceLocation>> names() {
        Map<ResourceLocation, Set<ResourceLocation>> out = new HashMap<ResourceLocation, Set<ResourceLocation>>();
        for (Entry<?> e : ADDED) {
            ResourceLocation registry = RegistryManager.ACTIVE.getName(e.registry);
            Set<ResourceLocation> names = out.get(registry);
            if (names == null) {
                names = new HashSet<ResourceLocation>();
                out.put(registry, names);
            }
            names.add(e.value.getRegistryName());
        }
        return out;
    }

    private static <V extends IForgeRegistryEntry<V>> int put(IForgeRegistry<V> registry, V value, int number) {
        ForgeRegistry<V> reg = (ForgeRegistry<V>) registry;
        ResourceLocation id = value.getRegistryName();
        if (reg.containsKey(id)) {
            return reg.getID(id);
        }
        boolean locked = reg.isLocked();
        ModContainer before = Loader.instance().activeModContainer();
        try {
            if (locked) {
                reg.unfreeze();
            }
            if (number >= 0 && reg.getRaw(number) == null) {
                // Forge marks the number of a name this side lacked as taken.
                bits(reg).clear(number);
            }
            Loader.instance().setActiveModContainer(Loader.instance().getIndexedModList().get(BackportCore.MOD_ID));
            if (add == null) {
                add = ForgeRegistry.class.getDeclaredMethod("add", int.class, IForgeRegistryEntry.class, String.class);
                add.setAccessible(true);
            }
            return (Integer) add.invoke(reg, number < 0 ? wanted(reg, value) : number, value, BackportCore.MOD_ID);
        } catch (ReflectiveOperationException e) {
            throw new IllegalStateException("cannot add " + id + " to its registry", e);
        } finally {
            Loader.instance().setActiveModContainer(before);
            if (locked) {
                reg.freeze();
            }
        }
    }

    /**
     * The biomes of packs may have numbers past 255 from here on (worldgen.WideBiomes), only while this world is open:
     * a mod's, which know nothing of it, still may not.
     */
    public static synchronized void wide(IForgeRegistry<?> registry) {
        room(registry, 0);
        try {
            if (max.getInt(registry) < 65535) {
                max.setInt(registry, 65535);
            }
        } catch (IllegalAccessException e) {
            throw new IllegalStateException(e);
        }
    }

    /** The number a new entry asks for: a biome's is one no mod will need, where there are such. */
    private static int wanted(IForgeRegistry<?> registry, IForgeRegistryEntry<?> value) throws ReflectiveOperationException {
        if (!(value instanceof Biome) || !WideBiomes.on()) {
            return -1;
        }
        return bits((ForgeRegistry<?>) registry).nextClearBit(WideBiomes.FIRST);
    }

    /** @return the last number a registry has */
    public static synchronized int highest(IForgeRegistry<?> registry) {
        room(registry, 0);
        try {
            return max.getInt(registry);
        } catch (IllegalAccessException e) {
            throw new IllegalStateException(e);
        }
    }

    /** How many more entries a registry has numbers for. */
    public static synchronized int room(IForgeRegistry<?> registry, int highest) {
        try {
            if (max == null) {
                max = ForgeRegistry.class.getDeclaredField("max");
                max.setAccessible(true);
            }
            int last = Math.min(highest, max.getInt(registry));
            return last + 1 - bits((ForgeRegistry<?>) registry).get(0, last + 1).cardinality();
        } catch (ReflectiveOperationException e) {
            throw new IllegalStateException("the numbers left in a registry can't be counted", e);
        }
    }

    private static BitSet bits(ForgeRegistry<?> reg) throws ReflectiveOperationException {
        if (availability == null) {
            availability = ForgeRegistry.class.getDeclaredField("availabilityMap");
            availability.setAccessible(true);
        }
        return (BitSet) availability.get(reg);
    }

    /** The overworld's load: after the save's numbers, before its first chunk is asked for. */
    public static final class Events {
        @SubscribeEvent(priority = EventPriority.HIGHEST)
        public void onLoad(WorldEvent.Load event) {
            if (!event.getWorld().isRemote && event.getWorld().provider.getDimension() == 0) {
                settle();
            }
        }
    }
}
