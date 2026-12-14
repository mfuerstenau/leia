package io.github.mfuerstenau.leia.protocol.app.terms;

/** What a row of the fields column shows of its field. */
public enum TermsRowKind {
    /** Its terms and postings. */
    TERMS,
    /** Its BKD tree (ADR 0041). */
    POINTS,
    /** Its HNSW graphs (ADR 0085). */
    GRAPH,
    /** Its doc values as a whole (ADR 0167). */
    DOC_VALUES
}
