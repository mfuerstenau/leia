package io.github.mfuerstenau.leia.protocol.app.search;

/** What the search screen hands to the documents screen (ADR 0143 §5). */
public enum SearchHandOffKind {
    /** A document to show, with the search's matches. */
    DOCUMENT,
    /** A stored value to view with its matches marked. */
    VIEW,
    /** A filter to browse the documents through. */
    FILTER
}
