package com.exiledradio.backportcore.attachment;

import com.exiledradio.backportcore.BackportCore;

import net.minecraft.entity.Entity;
import net.minecraft.nbt.NBTBase;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.tileentity.TileEntity;
import net.minecraft.util.ResourceLocation;
import net.minecraft.world.World;
import net.minecraft.world.chunk.Chunk;
import net.minecraftforge.common.util.INBTSerializable;

import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.function.UnaryOperator;

import javax.annotation.Nullable;

/**
 * The attachments on one entity, chunk, world or tile entity: Core's capability ({@link Attachments#CAPABILITY}),
 * one per holder whatever mods register. Values are read from NBT the first time they are asked for, so a type
 * registered late still finds its saved value, and saved values of types nobody registers (a mod removed) are kept
 * and written back unchanged.
 */
public final class AttachmentHolder implements INBTSerializable<NBTTagCompound> {

    /** The entity, tile entity, chunk or world this belongs to. */
    final Object owner;
    @Nullable
    private Map<ResourceLocation, Object> values;
    /** Saved values not read yet, by id. */
    @Nullable
    private NBTTagCompound unread;

    AttachmentHolder(Object owner) {
        this.owner = owner;
    }

    public Object owner() {
        return this.owner;
    }

    // ---- reading and writing ---------------------------------------------------------------------------------

    /**
     * The value. With none yet, the type's default is created and stored (so a mutable default, like a list, can be
     * changed in place and kept).
     */
    @SuppressWarnings("unchecked")
    public <T> T get(AttachmentType<T> type) {
        ResourceLocation id = Attachments.idOf(type);
        Object v = readIn(type, id);
        if (v == null) {
            v = type.createDefault();
            if (v != null) {
                values().put(id, v);
                dirty(null);
            }
        }
        return (T) v;
    }

    @Nullable
    @SuppressWarnings("unchecked")
    public <T> T getExisting(AttachmentType<T> type) {
        return (T) readIn(type, Attachments.idOf(type));
    }

    public boolean has(AttachmentType<?> type) {
        return readIn(type, Attachments.idOf(type)) != null;
    }

    /** Sets the value (null removes it) and returns the old one. */
    @Nullable
    @SuppressWarnings("unchecked")
    public <T> T set(AttachmentType<T> type, @Nullable T value) {
        if (value == null) {
            return remove(type);
        }
        ResourceLocation id = Attachments.idOf(type);
        Object old = readIn(type, id);
        values().put(id, value);
        changed(type);
        return (T) old;
    }

    @Nullable
    @SuppressWarnings("unchecked")
    public <T> T remove(AttachmentType<T> type) {
        ResourceLocation id = Attachments.idOf(type);
        Object old = readIn(type, id);
        if (old == null) {
            return null;
        }
        this.values.remove(id);
        changed(type);
        return (T) old;
    }

    public <T> T update(AttachmentType<T> type, UnaryOperator<T> fn) {
        T next = fn.apply(get(type));
        set(type, next);
        return next;
    }

    /** After changing a mutable value in place: saves it with the holder and, if it syncs, sends it. */
    public void markChanged(AttachmentType<?> type) {
        changed(type);
    }

    /** The ids that have a value here (read or not yet read), registered or not. */
    public List<ResourceLocation> ids() {
        List<ResourceLocation> out = new ArrayList<ResourceLocation>();
        if (this.values != null) {
            out.addAll(this.values.keySet());
        }
        if (this.unread != null) {
            for (String key : this.unread.getKeySet()) {
                ResourceLocation id = new ResourceLocation(key);
                if (!out.contains(id)) {
                    out.add(id);
                }
            }
        }
        return Collections.unmodifiableList(out);
    }

    private Map<ResourceLocation, Object> values() {
        if (this.values == null) {
            this.values = new LinkedHashMap<ResourceLocation, Object>(4);
        }
        return this.values;
    }

    /** The value in memory, reading it from the saved tag first if it is still there. */
    @Nullable
    private Object readIn(AttachmentType<?> type, ResourceLocation id) {
        if (this.values != null) {
            Object v = this.values.get(id);
            if (v != null) {
                return v;
            }
        }
        if (this.unread != null) {
            String key = id.toString();
            if (this.unread.hasKey(key)) {
                NBTBase nbt = this.unread.getTag(key);
                this.unread.removeTag(key);
                if (this.unread.isEmpty()) {
                    this.unread = null;
                }
                Object v = decode(type, nbt);
                if (v != null) {
                    values().put(id, v);
                }
                return v;
            }
        }
        return null;
    }

    @Nullable
    static <T> T decode(AttachmentType<T> type, NBTBase nbt) {
        try {
            return type.codec().read(nbt);
        } catch (RuntimeException e) {
            BackportCore.LOGGER.warn("Attachment {}: could not read {}, using the default ({})", type.id(), nbt, e.toString());
            return null;
        }
    }

    @Nullable
    static <T> NBTBase encode(AttachmentType<T> type, Object value) {
        @SuppressWarnings("unchecked")
        T t = (T) value;
        try {
            return type.codec().write(t);
        } catch (RuntimeException e) {
            BackportCore.LOGGER.warn("Attachment {}: could not write {} ({})", type.id(), value, e.toString());
            return null;
        }
    }

    private void changed(AttachmentType<?> type) {
        dirty(type);
    }

    /** Marks the holder for saving and, for a synced {@code type} on a server, queues the send. */
    private void dirty(@Nullable AttachmentType<?> type) {
        World world = Attachments.worldOf(this.owner);
        if (world == null || world.isRemote) {
            return;
        }
        if (this.owner instanceof TileEntity) {
            TileEntity te = (TileEntity) this.owner;
            if (te.hasWorld() && te.getWorld().isBlockLoaded(te.getPos())) {
                te.getWorld().markChunkDirty(te.getPos(), te);
            }
        } else if (this.owner instanceof Chunk) {
            ((Chunk) this.owner).markDirty();
        }
        // Entities save their capabilities every time; a world's are always saved (WorldCapabilityData is always dirty).
        if (type != null && type.syncMode() != SyncMode.NONE) {
            AttachmentSync.queue(this, type);
        }
    }

    // ---- saving ----------------------------------------------------------------------------------------------

    @Override
    public NBTTagCompound serializeNBT() {
        NBTTagCompound tag = this.unread == null ? new NBTTagCompound() : this.unread.copy();
        if (this.values != null) {
            for (Map.Entry<ResourceLocation, Object> e : this.values.entrySet()) {
                AttachmentType<?> type = Attachments.type(e.getKey());
                if (type == null) {
                    continue;
                }
                NBTBase nbt = encode(type, e.getValue());
                if (nbt != null) {
                    tag.setTag(e.getKey().toString(), nbt);
                }
            }
        }
        return tag;
    }

    @Override
    public void deserializeNBT(NBTTagCompound nbt) {
        this.values = null;
        this.unread = nbt.isEmpty() ? null : nbt.copy();
    }

    /**
     * A player's attachments onto the player that replaces it: on death only the types that copy on death, otherwise
     * (leaving the End) everything, saved values of unregistered types too. Each value is copied through its codec.
     */
    void copyFrom(AttachmentHolder old, boolean death) {
        for (ResourceLocation id : old.ids()) {
            AttachmentType<?> type = Attachments.type(id);
            if (type == null) {
                if (!death && old.unread != null && old.unread.hasKey(id.toString())) {
                    if (this.unread == null) {
                        this.unread = new NBTTagCompound();
                    }
                    this.unread.setTag(id.toString(), old.unread.getTag(id.toString()).copy());
                }
                continue;
            }
            if (death && !type.copiesOnDeath()) {
                continue;
            }
            copyOne(old, type);
        }
    }

    private <T> void copyOne(AttachmentHolder old, AttachmentType<T> type) {
        T v = old.getExisting(type);
        if (v == null) {
            return;
        }
        NBTBase nbt = encode(type, v);
        T copy = nbt == null ? null : decode(type, nbt);
        if (copy != null) {
            set(type, copy);
        }
    }

    /** The synced types that have a value here, for a full send. */
    List<AttachmentType<?>> syncedTypes() {
        List<AttachmentType<?>> out = new ArrayList<AttachmentType<?>>();
        for (ResourceLocation id : ids()) {
            AttachmentType<?> type = Attachments.type(id);
            if (type != null && type.syncMode() != SyncMode.NONE && has(type)) {
                out.add(type);
            }
        }
        return out;
    }

    /** What a sync packet carries for {@code type}: the value's tag, or null when removed. */
    @Nullable
    NBTBase syncTag(AttachmentType<?> type) {
        Object v = readIn(type, Attachments.idOf(type));
        return v == null ? null : encode(type, v);
    }

    /** Core's client applying a server's value: no saving, no queueing. Not for mods. */
    public <T> void applyFromServer(AttachmentType<T> type, @Nullable NBTBase nbt) {
        ResourceLocation id = Attachments.idOf(type);
        if (nbt == null) {
            if (this.values != null) {
                this.values.remove(id);
            }
            return;
        }
        T v = decode(type, nbt);
        if (v != null) {
            values().put(id, v);
        }
    }

    @Override
    public String toString() {
        String what = this.owner instanceof Entity ? "entity " + ((Entity) this.owner).getEntityId()
                : this.owner == null ? "null" : this.owner.getClass().getSimpleName();
        return "AttachmentHolder[" + what + "]";
    }
}
