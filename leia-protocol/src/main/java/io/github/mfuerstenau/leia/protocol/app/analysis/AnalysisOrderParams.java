package io.github.mfuerstenau.leia.protocol.app.analysis;

import io.github.mfuerstenau.leia.protocol.app.session.ListColumn;
import java.util.Optional;

/**
 * Params of {@code orderAnalysis} (ADR 0170): the selected step's tokens, and every step's after it,
 * sorted alike.
 *
 * @param session the analysis screen's session
 * @param by the column to sort by ({@code POSITION}, {@code TERM}, {@code DOCS}, {@code OFFSETS}, {@code
 *     TYPE}); empty for the tokens' own order
 * @param descending whether the largest come first
 */
public record AnalysisOrderParams(long session, Optional<ListColumn> by, boolean descending) {}
