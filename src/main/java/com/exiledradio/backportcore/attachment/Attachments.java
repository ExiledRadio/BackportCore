package com.exiledradio.backportcore.attachment;

import net.minecraft.entity.Entity;
import net.minecraft.nbt.NBTBase;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.tileentity.TileEntity;
import net.minecraft.util.EnumFacing;
import net.minecraft.util.ResourceLocation;
import net.minecraft.world.World;
import net.minecraft.world.chunk.Chunk;
import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.common.capabilities.Capability;
import net.minecraftforge.common.capabilities.CapabilityInject;
import net.minecraftforge.common.capabilities.CapabilityManager;
import net.minecraftforge.common.capabilities.ICapabilityProvider;

import java.util.Collection;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.function.UnaryOperator;

import javax.annotation.Nullable;

/**
 * Data attachments, in the spirit of NeoForge's: a mod declares a typed value once and keeps it on entities
 * (players too), chunks, worlds and tile entities. Core saves it with the holder, copies it to a respawned player
 * when the type asks, and sends it to clients when the type syncs. Under the hood it is one Forge capability,
 * {@link #CAPABILITY}, attached to every holder through {@code AttachCapabilitiesEvent}, so other mods can reach it
 * the usual way.
 *
 * <pre>{@code
 * public static final AttachmentType<Integer> MANA = Attachments.register(
 *         new ResourceLocation("mymod", "mana"),
 *         AttachmentType.ofInt(0).copyOnDeath().sync(SyncMode.OWNER));
 *
 * int mana = MANA.get(player);
 * MANA.set(player, mana - 5);
 * }</pre>
 */
public final class Attachments {

    /** Core's capability on every entity, tile entity, chunk and world. */
    @CapabilityInject(AttachmentHolder.class)
    public static Capability<AttachmentHolder> CAPABILITY = null;

    /** The capability's key in each holder's {@code ForgeCaps}. */
    public static final ResourceLocation KEY = new ResourceLocation("backportcore", "attachments");

    private static final Map<ResourceLocation, AttachmentType<?>> TYPES = new LinkedHashMap<ResourceLocation, AttachmentType<?>>();

    private Attachments() {
    }

    /**
     * Declares a type under {@code id}. Any time is fine (a static field is usual): saved values are read when they
     * are first asked for. An id can be registered once.
     */
    public static synchronized <T> AttachmentType<T> register(ResourceLocation id, AttachmentType<T> type) {
        if (id == null || type == null) {
            throw new IllegalArgumentException("attachment id and type must not be null");
        }
        if (TYPES.containsKey(id)) {
            throw new IllegalStateException("attachment " + id + " is already registered");
        }
        type.setId(id);
        TYPES.put(id, type);
        return type;
    }

    public static <T> AttachmentType<T> register(ResourceLocation id, AttachmentType.Builder<T> builder) {
        return register(id, builder.build());
    }

    /** {@code register(new ResourceLocation(id), ...)}, for {@code "mymod:mana"}. */
    public static <T> AttachmentType<T> register(String id, AttachmentType.Builder<T> builder) {
        return register(new ResourceLocation(id), builder.build());
    }

    @Nullable
    public static AttachmentType<?> type(ResourceLocation id) {
        return TYPES.get(id);
    }

    public static Collection<AttachmentType<?>> types() {
        return Collections.unmodifiableCollection(TYPES.values());
    }

    static ResourceLocation idOf(AttachmentType<?> type) {
        ResourceLocation id = type.id();
        if (id == null) {
            throw new IllegalStateException("attachment type used before Attachments.register");
        }
        return id;
    }

    // ---- holders ---------------------------------------------------------------------------------------------

    /**
     * The attachments on an entity, tile entity, chunk or world; null for anything else (item stacks have no
     * attachments) or before Core's pre-init.
     */
    @Nullable
    public static AttachmentHolder holder(@Nullable ICapabilityProvider provider) {
        if (provider == null || CAPABILITY == null) {
            return null;
        }
        return provider.getCapability(CAPABILITY, null);
    }

    static AttachmentHolder require(ICapabilityProvider provider) {
        AttachmentHolder h = holder(provider);
        if (h == null) {
            throw new IllegalArgumentException("not an attachment holder: " + provider);
        }
        return h;
    }

    public static <T> T get(ICapabilityProvider holder, AttachmentType<T> type) {
        return type.get(holder);
    }

    @Nullable
    public static <T> T set(ICapabilityProvider holder, AttachmentType<T> type, T value) {
        return type.set(holder, value);
    }

    public static boolean has(ICapabilityProvider holder, AttachmentType<?> type) {
        return type.has(holder);
    }

    @Nullable
    public static <T> T remove(ICapabilityProvider holder, AttachmentType<T> type) {
        return type.remove(holder);
    }

    public static <T> T update(ICapabilityProvider holder, AttachmentType<T> type, UnaryOperator<T> fn) {
        return type.update(holder, fn);
    }

    @Nullable
    static World worldOf(Object owner) {
        if (owner instanceof Entity) {
            return ((Entity) owner).world;
        }
        if (owner instanceof TileEntity) {
            return ((TileEntity) owner).getWorld();
        }
        if (owner instanceof Chunk) {
            return ((Chunk) owner).getWorld();
        }
        if (owner instanceof World) {
            return (World) owner;
        }
        return null;
    }

    // ---- setup -----------------------------------------------------------------------------------------------

    /** Core's pre-init: the capability, the events and the channel. */
    public static void init() {
        CapabilityManager.INSTANCE.register(AttachmentHolder.class, new Capability.IStorage<AttachmentHolder>() {
            @Override
            public NBTBase writeNBT(Capability<AttachmentHolder> capability, AttachmentHolder instance, EnumFacing side) {
                return instance.serializeNBT();
            }

            @Override
            public void readNBT(Capability<AttachmentHolder> capability, AttachmentHolder instance, EnumFacing side, NBTBase nbt) {
                if (nbt instanceof NBTTagCompound) {
                    instance.deserializeNBT((NBTTagCompound) nbt);
                }
            }
        }, () -> new AttachmentHolder(null));
        AttachmentSync.init();
        MinecraftForge.EVENT_BUS.register(new AttachmentEvents());
    }
}
