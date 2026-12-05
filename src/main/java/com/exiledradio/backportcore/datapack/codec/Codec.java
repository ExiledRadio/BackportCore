package com.exiledradio.backportcore.datapack.codec;

import com.google.gson.JsonElement;

import java.util.function.Function;

/**
 * Reads one value of a data file. Not Mojang's DataFixerUpper: only decoding, with the path of what failed, which is
 * what the pack report needs. Build them from {@link Codecs}.
 *
 * @param <T> what it reads
 * @since 1.8.0
 */
@FunctionalInterface
public interface Codec<T> {

    /**
     * @param json the value (never null; a missing field is the caller's business)
     * @param path where it is, for errors ({@code ""} at the file's root)
     */
    T decode(JsonElement json, String path) throws DecodeException;

    /** @return this codec, its result passed through {@code f} */
    default <R> Codec<R> map(Function<? super T, ? extends R> f) {
        return (json, path) -> f.apply(this.decode(json, path));
    }

    /** @return this codec, then a check that throws {@link DecodeException} with the path */
    default Codec<T> check(Check<? super T> check) {
        return (json, path) -> {
            T value = this.decode(json, path);
            String problem = check.problem(value);
            if (problem != null) {
                throw new DecodeException(path, problem);
            }
            return value;
        };
    }

    /** A rule on a decoded value. */
    @FunctionalInterface
    interface Check<T> {
        /** @return null when the value is fine, else why not */
        String problem(T value);
    }
}
