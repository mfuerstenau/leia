package io.github.mfuerstenau.leia.protocol.search;

/** What a {@link QueryLeaf} is (ADR 0162). */
public enum QueryLeafKind {
    /** One term; each term of a synonym group is a leaf of its own, optional. */
    TERM,
    /** The terms of a phrase, in order. */
    PHRASE,
    /** A wildcard, prefix, fuzzy, regexp or range query: a text, without terms. */
    PATTERN
}
