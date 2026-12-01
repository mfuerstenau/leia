package io.github.mfuerstenau.leia.protocol.app.search;

/** What a sort level sorts by. */
public enum SearchSortTarget {
    SCORE,
    DOC,
    /** A field's doc values. */
    FIELD
}
