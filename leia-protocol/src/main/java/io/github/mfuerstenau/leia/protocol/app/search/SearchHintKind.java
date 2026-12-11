package io.github.mfuerstenau.leia.protocol.app.search;

/** What a {@link SearchHint} says (ADR 0162). */
public enum SearchHintKind {
    /** The index has no such field. */
    NO_FIELD,
    /** The field has no postings: only stored values, doc values, points or vectors. */
    NOT_INDEXED,
    /** A phrase over a field indexed without positions. */
    NO_POSITIONS,
    /** The term is in no document of the field. */
    TERM_NOWHERE,
    /** The document lacks the term but holds one like it. */
    TERM_LIKE,
    /** The document lacks the term, which other documents hold. */
    TERM_LACKING,
    /** The document holds every term of the phrase, though not as the phrase. */
    PHRASE_APART,
    /** The document holds no terms in the field. */
    FIELD_EMPTY,
    /** Something wasn't looked at: a rebuild too large, or too many leaves. */
    NOT_CHECKED
}
