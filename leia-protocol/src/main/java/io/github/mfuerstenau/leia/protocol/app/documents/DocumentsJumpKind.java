package io.github.mfuerstenau.leia.protocol.app.documents;

/** Where a jump from the documents screen goes (ADR 0052, ADR 0120). */
public enum DocumentsJumpKind {
    /** The selected field on the terms screen: its terms, its BKD tree or its graph node. */
    TERMS,
    /** A search for the documents with the selected field's doc values (ADR 0033). */
    SEARCH,
    /** The selected field's first stored text on the analysis screen (ADR 0014). */
    ANALYSIS,
    /** The document's segment in its commit on the commits screen. */
    COMMIT,
    /** A search for the documents like this one (ADR 0013). */
    SIMILAR,
    /** A search for the documents nearest to the selected field's vector (ADR 0040). */
    NEAREST,
    /**
     * The document explained for the search shown on the search screen, a hit or not (SE-10): the
     * frontend makes it only while its search screen shows a search to explain against.
     */
    EXPLAIN
}
