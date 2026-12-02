package io.github.mfuerstenau.leia.protocol.app.search;

/** The similarity the hits are scored with (ADR 0064). */
public enum SearchSimilarityKind {
    BM25,
    CLASSIC,
    BOOLEAN
}
