package io.github.mfuerstenau.leia.protocol.app.search;

import io.github.mfuerstenau.leia.protocol.app.session.ListColumn;
import java.util.Optional;

/**
 * Params of {@code orderSearch} (ADR 0170).
 *
 * @param session the search screen's session
 * @param list the list sorted: the hits ({@code RANK}, {@code DOC}, {@code SCORE}, {@code SORT_VALUES},
 *     {@code MATCHES}) or the regex scan's ({@code DOC}, {@code FIELD}, {@code VALUE}); the recall
 *     check's rows come whole, and the frontend sorts them
 * @param by the column to sort by; empty for the list's own order, which also stops a sort that loads
 *     the list
 * @param descending whether the largest come first
 */
public record SearchOrderParams(long session, SearchList list, Optional<ListColumn> by, boolean descending) {}
