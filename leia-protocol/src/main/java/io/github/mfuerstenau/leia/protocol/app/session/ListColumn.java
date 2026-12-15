package io.github.mfuerstenau.leia.protocol.app.session;

/**
 * A column a list of a view sorts by (ADR 0170): each list takes the ones it shows, and refuses the
 * others with {@code INVALID_PARAMS}.
 */
public enum ListColumn {
    /** A term's text, as the terms and the analysis's tokens show it. */
    TERM,
    /** The documents a term is in. */
    DOC_FREQ,
    /** A term's occurrences; a field without frequencies has none, which sort last. */
    TOTAL_TERM_FREQ,
    /** A document's id. */
    DOC,
    /** A posting's frequency in its document. */
    FREQ,
    /** A value: a sorted field's doc value, a point's, or a stored value the regex scan matched. */
    VALUE,
    /** The segments a doc value is in. */
    SEGMENTS,
    /** A BKD tree's cell, siblings under their parent. */
    CELL,
    /** The points of a BKD tree's cell. */
    POINTS,
    /** An HNSW graph's row, siblings under their parent. */
    NODE,
    /** A hit's rank in the search's own order. */
    RANK,
    /** A hit's score. */
    SCORE,
    /** A hit's values of the search's sort, as text. */
    SORT_VALUES,
    /** What a hit matched, as text. */
    MATCHES,
    /** The field of a value the regex scan matched. */
    FIELD,
    /** A token's position. */
    POSITION,
    /** A token's offsets. */
    OFFSETS,
    /** A token's type. */
    TYPE,
    /** The documents of the shown field that have a token's term. */
    DOCS
}
