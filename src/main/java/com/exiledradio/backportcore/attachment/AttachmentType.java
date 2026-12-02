package com.exiledradio.backportcore.attachment;

import net.minecraft.nbt.NBTBase;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.util.ResourceLocation;
import net.minecraftforge.common.capabilities.ICapabilityProvider;
import net.minecraftforge.common.util.INBTSerializable;

import java.util.ArrayList;
import java.util.List;
import java.util.function.Supplier;
import java.util.function.UnaryOperator;

import javax.annotation.Nullable;

/**
 * One kind of data a mod keeps on entities, players, chunks, worlds and tile entities: a default, an
 * {@link NbtCodec}, and whether it survives death and which clients see it. Declared once with
 * {@link Attachments#register}; read and written with {@link #get}, {@link #set}, {@link #has} and
 * {@link #remove} (or the same methods on an {@link AttachmentHolder}).
 *
 * <pre>{@code
 * public static final AttachmentType<Integer> MANA = Attachments.register(
 *         new ResourceLocation("mymod", "mana"),
 *         AttachmentType.ofInt(0).copyOnDeath().sync(SyncMode.OWNER));
 * }</pre>
 */
public final class AttachmentType<T> {

    private final Supplier<T> defaultValue;
    private final NbtCodec<T> codec;
    private final boolean copyOnDeath;
    private final SyncMode sync;
    private ResourceLocation id;

    private AttachmentType(Builder<T> b) {
        this.defaultValue = b.defaultValue;
        this.codec = b.codec;
        this.copyOnDeath = b.copyOnDeath;
        this.sync = b.sync;
    }

    // ---- builders --------------------------------------------------------------------------------------------

    /** Any value: a fresh default from {@code defaultValue} each time a holder first reads it. */
    public static <T> Builder<T> builder(Supplier<T> defaultValue, NbtCodec<T> codec) {
        return new Builder<T>(defaultValue, codec);
    }

    public static Builder<Integer> ofInt(final int defaultValue) {
        return builder(() -> defaultValue, NbtCodec.INT);
    }

    public static Builder<Long> ofLong(final long defaultValue) {
        return builder(() -> defaultValue, NbtCodec.LONG);
    }

    public static Builder<Float> ofFloat(final float defaultValue) {
        return builder(() -> defaultValue, NbtCodec.FLOAT);
    }

    public static Builder<Double> ofDouble(final double defaultValue) {
        return builder(() -> defaultValue, NbtCodec.DOUBLE);
    }

    public static Builder<Boolean> ofBoolean(final boolean defaultValue) {
        return builder(() -> defaultValue, NbtCodec.BOOLEAN);
    }

    public static Builder<String> ofString(final String defaultValue) {
        return builder(() -> defaultValue, NbtCodec.STRING);
    }

    /** A compound tag, empty by default; mutate it in place, then {@link #markChanged} if it syncs. */
    public static Builder<NBTTagCompound> ofNbt() {
        return builder(NBTTagCompound::new, NbtCodec.COMPOUND);
    }

    /** A mutable list, empty by default. */
    public static <E> Builder<List<E>> ofList(NbtCodec<E> element) {
        return builder(ArrayList::new, NbtCodec.list(element));
    }

    /** An object that saves itself ({@link INBTSerializable}), a fresh one from {@code factory} by default. */
    public static <S extends INBTSerializable<N>, N extends NBTBase> Builder<S> ofSerializable(Supplier<S> factory) {
        return builder(factory, NbtCodec.serializable(factory));
    }

    public static final class Builder<T> {
        private final Supplier<T> defaultValue;
        private final NbtCodec<T> codec;
        private boolean copyOnDeath;
        private SyncMode sync = SyncMode.NONE;

        private Builder(Supplier<T> defaultValue, NbtCodec<T> codec) {
            if (defaultValue == null || codec == null) {
                throw new IllegalArgumentException("an attachment needs a default and a codec");
            }
            this.defaultValue = defaultValue;
            this.codec = codec;
        }

        /** A player's value carries over to the respawned player (other clones, like leaving the End, always copy). */
        public Builder<T> copyOnDeath() {
            this.copyOnDeath = true;
            return this;
        }

        /** Which clients get the value, sent when it changes and when they come to see the holder. */
        public Builder<T> sync(SyncMode mode) {
            this.sync = mode == null ? SyncMode.NONE : mode;
            return this;
        }

        public AttachmentType<T> build() {
            return new AttachmentType<T>(this);
        }
    }

    // ---- what it is ------------------------------------------------------------------------------------------

    /** The registered id; null until {@link Attachments#register}. */
    @Nullable
    public ResourceLocation id() {
        return this.id;
    }

    void setId(ResourceLocation id) {
        if (this.id != null) {
            throw new IllegalStateException("attachment type already registered as " + this.id);
        }
        this.id = id;
    }

    public T createDefault() {
        return this.defaultValue.get();
    }

    public NbtCodec<T> codec() {
        return this.codec;
    }

    public boolean copiesOnDeath() {
        return this.copyOnDeath;
    }

    public SyncMode syncMode() {
        return this.sync;
    }

    // ---- shortcuts on a holder -------------------------------------------------------------------------------

    /** The value on {@code holder}, its default stored first if it has none (see {@link AttachmentHolder#get}). */
    public T get(ICapabilityProvider holder) {
        return Attachments.require(holder).get(this);
    }

    /** The value, or null if {@code holder} has none (or cannot hold attachments); stores nothing. */
    @Nullable
    public T getExisting(ICapabilityProvider holder) {
        AttachmentHolder h = Attachments.holder(holder);
        return h == null ? null : h.getExisting(this);
    }

    /** Sets the value and returns the old one (null if none). */
    @Nullable
    public T set(ICapabilityProvider holder, T value) {
        return Attachments.require(holder).set(this, value);
    }

    public boolean has(ICapabilityProvider holder) {
        AttachmentHolder h = Attachments.holder(holder);
        return h != null && h.has(this);
    }

    /** Removes the value (reads return the default again) and returns it, or null if there was none. */
    @Nullable
    public T remove(ICapabilityProvider holder) {
        AttachmentHolder h = Attachments.holder(holder);
        return h == null ? null : h.remove(this);
    }

    /** {@code set(holder, fn(get(holder)))}; returns the new value. */
    public T update(ICapabilityProvider holder, UnaryOperator<T> fn) {
        return Attachments.require(holder).update(this, fn);
    }

    /** After changing a mutable value in place: saves it with its holder and, if it syncs, sends it. */
    public void markChanged(ICapabilityProvider holder) {
        Attachments.require(holder).markChanged(this);
    }

    @Override
    public String toString() {
        return "AttachmentType[" + this.id + "]";
    }
}
