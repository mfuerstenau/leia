package io.github.mfuerstenau.leia.protocol.app.terms;

/** What on the terms screen points at a document. */
public enum TermsDocumentKind {
    /** A posting of a term; the view's {@code hit} has it. */
    POSTING,
    /** A point of a BKD tree's leaf. */
    POINT,
    /** A node of an HNSW graph, or a neighbour of one. */
    VECTOR
}
