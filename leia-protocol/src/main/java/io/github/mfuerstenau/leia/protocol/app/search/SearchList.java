package io.github.mfuerstenau.leia.protocol.app.search;

/** A list of the search screen that a row is selected in. */
public enum SearchList {
    /** The hits of the search. */
    HITS,
    /** The hits of the regex scan. */
    SCAN,
    /** The rows of the recall check: its worst targets, or the documents its target missed. */
    RECALL
}
