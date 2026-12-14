package io.github.mfuerstenau.leia.protocol.convert;

/** How many terms a field has in a document, as the segments' term statistics tell (ADR 0166). */
public enum ConvertTermValues {
    /** At most one in every document. */
    SINGLE,
    /** Several in some document. */
    SEVERAL,
    /** The statistics can't tell: a trie field, or a segment before Lucene 4, which keeps none. */
    UNKNOWN
}
