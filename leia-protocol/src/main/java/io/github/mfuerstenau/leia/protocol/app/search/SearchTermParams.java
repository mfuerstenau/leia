package io.github.mfuerstenau.leia.protocol.app.search;

import io.github.mfuerstenau.leia.protocol.document.BytesValue;

/**
 * Params of {@code searchTerm}: a term of the overview or the terms screen to search for exactly.
 *
 * @param session the search screen's session
 * @param field the field, one with postings
 * @param term the term
 */
public record SearchTermParams(long session, String field, BytesValue term) {}
