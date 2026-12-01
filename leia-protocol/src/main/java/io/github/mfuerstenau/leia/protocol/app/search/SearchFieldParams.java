package io.github.mfuerstenau.leia.protocol.app.search;

/**
 * Params of {@code setSearchField}.
 *
 * @param session the search screen's session
 * @param field the field of the mode shown: a doc values field, a vector field, or one with postings
 */
public record SearchFieldParams(long session, String field) {}
