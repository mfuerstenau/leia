package io.github.mfuerstenau.leia.protocol.app.overview;

/** What the overview's table of fields is sorted by. */
public enum OverviewSort {
    /** The field number. */
    NUMBER,
    /** The field name. */
    NAME,
    /** The unique term count; fields without one come last in either direction. */
    TERMS,
    /** The live documents with a stored value; fields without a count come last in either direction. */
    STORED,
    /** What the postings hold: none, documents, frequencies, positions, offsets (ADR 0169). */
    POSTINGS,
    /** The doc values' type, none first (ADR 0169). */
    DOC_VALUES,
    /** The points' dimensions, then the vectors' (ADR 0169). */
    POINTS_VECTOR
}
