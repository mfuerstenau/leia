package io.github.mfuerstenau.leia.protocol.convert;

/** How the segments of the open index become those of the copy (ADR 0134). */
public enum ConvertSegments {
    /** A segment for each segment of the open index, in the same order. */
    KEEP,
    /** One segment, merged at the end. */
    ONE
}
