package io.github.mfuerstenau.leia.protocol.app.terms;

/** What a row of the HNSW graphs on the terms screen is (ADR 0085). */
public enum KnnGraphRowKind {
    /** A segment, which expands to its entry node and its levels. */
    SEGMENT,
    /** The entry node of a segment's graph. */
    ENTRY,
    /** A level, which expands to its nodes. */
    LEVEL,
    /** A node of a level. */
    NODE,
    /** The row after the last fetched node of a level that has more. */
    MORE
}
