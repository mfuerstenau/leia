package io.github.mfuerstenau.leia.protocol.app.overview;

import java.util.Optional;

/**
 * Params of {@code sortOverview}.
 *
 * @param session the overview's screen session
 * @param sort what to sort the table of fields by
 * @param descending whether the other way; if empty, the direction {@code sort} starts in: the
 *     largest counts first, the numbers and names ascending
 */
public record OverviewSortParams(long session, OverviewSort sort, Optional<Boolean> descending) {}
