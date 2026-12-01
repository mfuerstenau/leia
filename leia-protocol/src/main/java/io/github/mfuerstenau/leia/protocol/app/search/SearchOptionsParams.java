package io.github.mfuerstenau.leia.protocol.app.search;

import io.github.mfuerstenau.leia.protocol.search.DocValuesNumber;
import io.github.mfuerstenau.leia.protocol.search.QueryOperator;

/**
 * Params of {@code setSearchOptions}: the search screen's toggles, each an absolute value.
 *
 * @param session the search screen's session
 * @param operator the default operator of a parsed query
 * @param exactCount whether the hits are counted exactly
 * @param highlights which fields of the hits the matches are highlighted in
 * @param caseInsensitive whether the regex scan ignores case
 * @param includeDeleted whether the regex scan reads deleted documents too
 * @param knnExact whether a KNN query scores every document with a vector
 * @param number how the doc values mode reads numbers
 * @param hex whether the doc values mode reads bytes as hex
 */
public record SearchOptionsParams(
        long session,
        QueryOperator operator,
        boolean exactCount,
        SearchHighlights highlights,
        boolean caseInsensitive,
        boolean includeDeleted,
        boolean knnExact,
        DocValuesNumber number,
        boolean hex) {}
