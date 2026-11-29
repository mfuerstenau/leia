package io.github.mfuerstenau.leia.protocol.convert;

/** What a conversion is reading or writing (ADR 0134). */
public enum ConvertPhase {
    NORMS,
    POSTINGS,
    DOC_VALUES,
    POINTS,
    VECTORS,
    STORED_FIELDS,
    TERM_VECTORS,
    /** The merge into one segment, for {@link ConvertSegments#ONE}. */
    MERGE,
    COMMIT
}
