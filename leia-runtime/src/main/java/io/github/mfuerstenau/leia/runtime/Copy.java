package io.github.mfuerstenau.leia.runtime;

import java.io.IOException;

/**
 * The segments of an open index, read forward for a copy written by another runtime's {@link Writer}
 * (ADR 0134). Everything crosses the class loaders as JDK types and the records of this package.
 */
public interface Copy {

    /** The segments of every directory, in document order, as {@link RuntimeIndex.IndexStats#segments()}. */
    int segments();

    /**
     * Segment {@code segment} of {@link #segments()}. The source reads through the open reader and
     * stays valid while the index is open.
     */
    SegmentSource segment(int segment) throws IOException;
}
