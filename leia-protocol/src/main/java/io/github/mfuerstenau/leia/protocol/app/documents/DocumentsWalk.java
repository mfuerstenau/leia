package io.github.mfuerstenau.leia.protocol.app.documents;

/** Which documents {@code [} and {@code ]} step through, on another screen (ADR 0142). */
public enum DocumentsWalk {
    /** The postings of the term hit, on the terms screen. */
    TERM_DOCS,
    /** The hits of the search screen. */
    SEARCH_HITS
}
