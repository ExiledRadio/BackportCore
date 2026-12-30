package com.exiledradio.backportcore.waterlog;

/** When a bucket fills or empties the block it points at, with Core's own waterlogging (setting {@code waterlogging.bucketUse}). */
public enum BucketUse {
    /** Current Java: always. */
    ALWAYS,
    NOT_SNEAKING,
    SNEAKING
}
