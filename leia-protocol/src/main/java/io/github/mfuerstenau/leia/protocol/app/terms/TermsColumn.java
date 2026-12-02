package io.github.mfuerstenau.leia.protocol.app.terms;

/** A column of the terms screen, from left to right. */
public enum TermsColumn {
    /** The fields. */
    FIELDS,
    /** The terms of the selected field, or its BKD tree's cells, or its HNSW graphs' rows. */
    TERMS,
    /** The postings of the selected term, or a leaf's points, or a node's neighbours. */
    POSTINGS
}
