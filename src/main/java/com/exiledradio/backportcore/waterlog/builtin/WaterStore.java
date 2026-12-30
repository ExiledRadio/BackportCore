package com.exiledradio.backportcore.waterlog.builtin;

import com.exiledradio.backportcore.util.ModIds;

import net.minecraft.block.state.IBlockState;
import net.minecraft.nbt.NBTBase;
import net.minecraft.util.EnumFacing;
import net.minecraft.util.ResourceLocation;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.ChunkPos;
import net.minecraft.world.ChunkCache;
import net.minecraft.world.IBlockAccess;
import net.minecraft.world.World;
import net.minecraft.world.chunk.Chunk;
import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.common.capabilities.Capability;
import net.minecraftforge.common.capabilities.CapabilityInject;
import net.minecraftforge.common.capabilities.CapabilityManager;
import net.minecraftforge.common.capabilities.ICapabilitySerializable;
import net.minecraftforge.event.AttachCapabilitiesEvent;
import net.minecraftforge.event.world.ChunkEvent;
import net.minecraftforge.event.world.WorldEvent;
import net.minecraftforge.fml.common.eventhandler.EventPriority;
import net.minecraftforge.fml.common.eventhandler.SubscribeEvent;

import java.lang.ref.WeakReference;
import java.lang.reflect.Field;
import java.lang.reflect.Modifier;
import java.util.Collections;
import java.util.Map;
import java.util.Set;
import java.util.WeakHashMap;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.Supplier;

import javax.annotation.Nullable;

/**
 * Where the built-in waterlogging lives: a {@link ChunkWater} per chunk, as a Forge chunk capability saved under
 * Fluidlogged API's own key, and an index per world by chunk position, which any thread can read (the client's chunk
 * render threads see the world through a {@link ChunkCache}, or OptiFine's wrapper of one).
 */
public final class WaterStore {

    /** Fluidlogged API's chunk capability key: the same saved entry, read and written by either. */
    public static final ResourceLocation KEY = new ResourceLocation(ModIds.FLUIDLOGGED_API, "fluid_states");

    @CapabilityInject(ChunkWater.class)
    static Capability<ChunkWater> CAPABILITY;

    private static final Map<World, Map<Long, ChunkWater>> WORLDS = new WeakHashMap<World, Map<Long, ChunkWater>>();

    /** The last world asked for (weakly) and its index, read as one. */
    private static volatile Object[] last = new Object[2];

    /** Worlds already unloaded: asked again (a late render thread), they get an empty index that is not kept. */
    private static final Set<World> UNLOADED = Collections.newSetFromMap(new WeakHashMap<World, Boolean>());

    /** The client's world, for a block access that names none (set by the client side). */
    static volatile Supplier<World> clientWorld;

    /**
     * Client side only: where a block access that names no world reads from. The supplier answers null on any thread but
     * the client's own (its main thread, chunk render threads).
     */
    public static void setClientWorld(Supplier<World> world) {
        clientWorld = world;
    }

    private static final Map<Class<?>, Field[]> PATHS = new ConcurrentHashMap<Class<?>, Field[]>();
    private static final Field[] NO_PATH = new Field[0];

    private WaterStore() {
    }

    static void register() {
        CapabilityManager.INSTANCE.register(ChunkWater.class, new Capability.IStorage<ChunkWater>() {
            @Override
            public NBTBase writeNBT(Capability<ChunkWater> capability, ChunkWater instance, EnumFacing side) {
                return instance.serializeForSave();
            }

            @Override
            public void readNBT(Capability<ChunkWater> capability, ChunkWater instance, EnumFacing side, NBTBase nbt) {
                instance.deserialize(nbt);
            }
        }, () -> new ChunkWater(0, 0));
        MinecraftForge.EVENT_BUS.register(new Events());
    }

    /** @return the world's index, made when first asked */
    static Map<Long, ChunkWater> index(World world) {
        Object[] hit = last;
        if (hit[0] != null && ((WeakReference<?>) hit[0]).get() == world) {
            @SuppressWarnings("unchecked")
            Map<Long, ChunkWater> i = (Map<Long, ChunkWater>) hit[1];
            return i;
        }
        synchronized (WORLDS) {
            if (UNLOADED.contains(world)) {
                return new ConcurrentHashMap<Long, ChunkWater>();
            }
            Map<Long, ChunkWater> index = WORLDS.get(world);
            if (index == null) {
                index = new ConcurrentHashMap<Long, ChunkWater>();
                WORLDS.put(world, index);
            }
            last = new Object[] {new WeakReference<World>(world), index};
            return index;
        }
    }

    /** @return the chunk's store, or null when the chunk is not loaded */
    @Nullable
    public static ChunkWater of(World world, int chunkX, int chunkZ) {
        return index(world).get(ChunkPos.asLong(chunkX, chunkZ));
    }

    /** @return the store of the chunk holding the position, or null when that chunk is not loaded */
    @Nullable
    public static ChunkWater of(World world, BlockPos pos) {
        return of(world, pos.getX() >> 4, pos.getZ() >> 4);
    }

    /** @return the chunk's own store (attached to every chunk while the built-in waterlogging is on) */
    @Nullable
    public static ChunkWater of(Chunk chunk) {
        return CAPABILITY == null ? null : chunk.getCapability(CAPABILITY, null);
    }

    /** @return whether the position holds built-in water, read from any block access */
    public static boolean has(IBlockAccess access, BlockPos pos) {
        ChunkWater water = of(access, pos);
        return water != null && water.has(pos);
    }

    /** @return the store of the chunk holding the position, read from any block access; null when it cannot be told */
    @Nullable
    static ChunkWater of(IBlockAccess access, BlockPos pos) {
        World world = worldOf(access);
        return world == null ? null : of(world, pos);
    }

    /** @return the liquid kept at the position, read from any block access; null for none */
    @Nullable
    public static IBlockState get(IBlockAccess access, BlockPos pos) {
        ChunkWater water = of(access, pos);
        return water == null ? null : water.get(pos);
    }

    /** @return the world a block access reads, or null when it cannot be told */
    @Nullable
    public static World worldOf(IBlockAccess access) {
        if (access instanceof World) {
            return (World) access;
        }
        if (access == null) {
            return null;
        }
        Object at = access;
        for (int hop = 0; hop < 4 && at != null; hop++) {
            if (at instanceof World) {
                return (World) at;
            }
            Field[] path = PATHS.computeIfAbsent(at.getClass(), WaterStore::path);
            if (path.length == 0) {
                break;
            }
            try {
                at = path[0].get(at);
            } catch (IllegalAccessException e) {
                break;
            }
        }
        // The client's world, only for the client's own threads (its supplier answers null elsewhere): never for the
        // integrated server, which would read the client's copy of the water.
        Supplier<World> client = clientWorld;
        return client != null ? client.get() : null;
    }

    /** The first field (walking up the class) holding a World, a ChunkCache, or another block access. */
    private static Field[] path(Class<?> type) {
        Field fallback = null;
        for (Class<?> c = type; c != null && c != Object.class; c = c.getSuperclass()) {
            for (Field f : c.getDeclaredFields()) {
                if (Modifier.isStatic(f.getModifiers())) {
                    continue;
                }
                Class<?> t = f.getType();
                if (World.class.isAssignableFrom(t) || ChunkCache.class.isAssignableFrom(t)) {
                    f.setAccessible(true);
                    return new Field[] {f};
                }
                if (fallback == null && IBlockAccess.class.isAssignableFrom(t)) {
                    fallback = f;
                }
            }
        }
        if (fallback != null) {
            fallback.setAccessible(true);
            return new Field[] {fallback};
        }
        return NO_PATH;
    }

    /** Attaches each chunk's store, and keeps each world's index of its loaded chunks. */
    public static final class Events {

        @SubscribeEvent
        public void attach(AttachCapabilitiesEvent<Chunk> event) {
            if (!BuiltinWater.active()) {
                return;
            }
            Chunk chunk = event.getObject();
            final ChunkWater water = new ChunkWater(chunk.x, chunk.z);
            event.addCapability(KEY, new ICapabilitySerializable<NBTBase>() {
                @Override
                public boolean hasCapability(Capability<?> capability, @Nullable EnumFacing facing) {
                    return capability == CAPABILITY;
                }

                @Override
                @SuppressWarnings("unchecked")
                public <T> T getCapability(Capability<T> capability, @Nullable EnumFacing facing) {
                    return capability == CAPABILITY ? (T) water : null;
                }

                @Override
                public NBTBase serializeNBT() {
                    return water.serializeForSave();
                }

                @Override
                public void deserializeNBT(NBTBase nbt) {
                    water.deserialize(nbt);
                }
            });
        }

        /**
         * A full-chunk packet for a chunk the client already holds (a big {@code /fill}, an explosion) makes a new
         * Chunk with an empty store, and no watch event follows: the old store's water carries over. Changes sent
         * before that packet are already in it.
         */
        @SubscribeEvent(priority = EventPriority.HIGHEST)
        public void load(ChunkEvent.Load event) {
            Chunk chunk = event.getChunk();
            ChunkWater water = of(chunk);
            if (water != null && chunk.getWorld() != null) {
                ChunkWater before = index(chunk.getWorld()).put(ChunkPos.asLong(chunk.x, chunk.z), water);
                if (before != null && before != water && chunk.getWorld().isRemote) {
                    before.answeredAll();
                    water.copyFrom(before);
                }
            }
        }

        @SubscribeEvent(priority = EventPriority.LOWEST)
        public void unload(ChunkEvent.Unload event) {
            Chunk chunk = event.getChunk();
            if (chunk.getWorld() != null) {
                ChunkWater water = of(chunk);
                Map<Long, ChunkWater> index = index(chunk.getWorld());
                long key = ChunkPos.asLong(chunk.x, chunk.z);
                if (water == null || index.get(key) == water) {
                    index.remove(key);
                }
            }
        }

        @SubscribeEvent
        public void worldUnload(WorldEvent.Unload event) {
            synchronized (WORLDS) {
                WORLDS.remove(event.getWorld());
                UNLOADED.add(event.getWorld());
                Object[] hit = last;
                if (hit[0] != null && ((WeakReference<?>) hit[0]).get() == event.getWorld()) {
                    last = new Object[2];
                }
            }
        }
    }
}
