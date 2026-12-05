package com.exiledradio.backportcore.datapack.codec;

/**
 * A data file that does not read: where in the file ({@code pools[2].entries[0].name}) and why.
 *
 * @since 1.8.0
 */
public final class DecodeException extends Exception {

    private static final long serialVersionUID = 1L;

    private final String path;
    private final String reason;

    public DecodeException(String path, String reason) {
        super(path.isEmpty() ? reason : path + ": " + reason);
        this.path = path;
        this.reason = reason;
    }

    /** @return where in the file, {@code ""} for the file itself */
    public String path() {
        return this.path;
    }

    /** @return why, without the path */
    public String reason() {
        return this.reason;
    }
}
