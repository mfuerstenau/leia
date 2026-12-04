package io.github.mfuerstenau.leia.protocol.app.analysis;

/**
 * Params of {@code scrollAnalysis} (ADR 0153).
 *
 * @param session the analysis screen's session
 * @param list the id of the tokens' list scrolled, as the view's {@code tokens} gave it; a scroll of a
 *     list no longer shown changes nothing
 * @param row the last token the frontend shows, among all of the selected step's; one beyond either end
 *     is the nearest there is
 */
public record AnalysisScrollParams(long session, long list, int row) {}
