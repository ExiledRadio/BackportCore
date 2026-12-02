package com.exiledradio.backportcore.attachment;

import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NBTBase;
import net.minecraft.nbt.NBTPrimitive;
import net.minecraft.nbt.NBTTagByte;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.nbt.NBTTagDouble;
import net.minecraft.nbt.NBTTagFloat;
import net.minecraft.nbt.NBTTagInt;
import net.minecraft.nbt.NBTTagList;
import net.minecraft.nbt.NBTTagLong;
import net.minecraft.nbt.NBTTagString;
import net.minecraft.nbt.NBTUtil;
import net.minecraft.util.ResourceLocation;
import net.minecraft.util.math.BlockPos;
import net.minecraftforge.common.util.INBTSerializable;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import java.util.function.Supplier;

import javax.annotation.Nullable;

/**
 * Writes an attachment's value to NBT and reads it back: saving, death copies and sync all go through it. The
 * constants cover simple values; {@link #list} makes a list codec from any other one.
 *
 * <p>{@link #write} may return null to save nothing (the value comes back as the default). {@link #read} may throw
 * on a tag it does not expect: the holder logs it and uses the default.
 */
public interface NbtCodec<T> {

    @Nullable
    NBTBase write(T value);

    T read(NBTBase nbt);

    NbtCodec<Integer> INT = of(v -> new NBTTagInt(v), n -> ((NBTPrimitive) n).getInt());
    NbtCodec<Long> LONG = of(v -> new NBTTagLong(v), n -> ((NBTPrimitive) n).getLong());
    NbtCodec<Float> FLOAT = of(v -> new NBTTagFloat(v), n -> ((NBTPrimitive) n).getFloat());
    NbtCodec<Double> DOUBLE = of(v -> new NBTTagDouble(v), n -> ((NBTPrimitive) n).getDouble());
    NbtCodec<Boolean> BOOLEAN = of(v -> new NBTTagByte((byte) (v ? 1 : 0)), n -> ((NBTPrimitive) n).getByte() != 0);
    NbtCodec<String> STRING = of(NBTTagString::new, n -> ((NBTTagString) n).getString());
    /** A compound, copied both ways so the holder's value is never shared with a saved tag. */
    NbtCodec<NBTTagCompound> COMPOUND = of(NBTTagCompound::copy, n -> ((NBTTagCompound) n).copy());
    NbtCodec<BlockPos> BLOCK_POS = of(v -> new NBTTagLong(v.toLong()), n -> BlockPos.fromLong(((NBTPrimitive) n).getLong()));
    NbtCodec<UUID> UUID = of(NBTUtil::createUUIDTag, n -> NBTUtil.getUUIDFromTag((NBTTagCompound) n));
    NbtCodec<ResourceLocation> RESOURCE_LOCATION = of(v -> new NBTTagString(v.toString()),
            n -> new ResourceLocation(((NBTTagString) n).getString()));
    NbtCodec<ItemStack> ITEM_STACK = of(v -> v.writeToNBT(new NBTTagCompound()), n -> new ItemStack((NBTTagCompound) n));

    /** A codec from two functions. */
    static <T> NbtCodec<T> of(final java.util.function.Function<T, NBTBase> write, final java.util.function.Function<NBTBase, T> read) {
        return new NbtCodec<T>() {
            @Override
            public NBTBase write(T value) {
                return write.apply(value);
            }

            @Override
            public T read(NBTBase nbt) {
                return read.apply(nbt);
            }
        };
    }

    /** A mutable {@link ArrayList} of values, saved as an NBT list. Null elements are skipped. */
    static <T> NbtCodec<List<T>> list(final NbtCodec<T> element) {
        return new NbtCodec<List<T>>() {
            @Override
            public NBTBase write(List<T> value) {
                NBTTagList list = new NBTTagList();
                for (T t : value) {
                    NBTBase n = t == null ? null : element.write(t);
                    if (n != null) {
                        list.appendTag(n);
                    }
                }
                return list;
            }

            @Override
            public List<T> read(NBTBase nbt) {
                NBTTagList list = (NBTTagList) nbt;
                List<T> out = new ArrayList<T>(list.tagCount());
                for (int i = 0; i < list.tagCount(); i++) {
                    out.add(element.read(list.get(i)));
                }
                return out;
            }
        };
    }

    /** An enum by name; an unknown name reads as an exception (so the default). */
    static <E extends Enum<E>> NbtCodec<E> enumOf(final Class<E> type) {
        return of(v -> new NBTTagString(v.name()), n -> Enum.valueOf(type, ((NBTTagString) n).getString()));
    }

    /**
     * An {@link INBTSerializable} object: written with {@code serializeNBT}, read into a fresh one from
     * {@code factory}.
     */
    @SuppressWarnings("unchecked")
    static <S extends INBTSerializable<N>, N extends NBTBase> NbtCodec<S> serializable(final Supplier<S> factory) {
        return new NbtCodec<S>() {
            @Override
            public NBTBase write(S value) {
                return value.serializeNBT();
            }

            @Override
            public S read(NBTBase nbt) {
                S s = factory.get();
                s.deserializeNBT((N) nbt);
                return s;
            }
        };
    }
}
