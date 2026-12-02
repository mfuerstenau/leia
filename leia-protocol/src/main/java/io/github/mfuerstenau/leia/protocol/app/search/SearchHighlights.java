package io.github.mfuerstenau.leia.protocol.app.search;

/** Which fields of the hits the query's matches are highlighted in (ADR 0042). */
public enum SearchHighlights {
    /** The stored fields per hit, each with the query's terms in that field. */
    QUERY_FIELDS,
    /** The stored fields per hit, each with the query's terms in any field. */
    ANY_FIELD,
    /** None: the hits show their stored fields. */
    OFF
}
