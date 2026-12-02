package io.github.mfuerstenau.leia.protocol.app.analysis;

/**
 * Params of {@code selectAnalysisStep} and {@code selectAnalysisToken}.
 *
 * @param session the analysis screen's session
 * @param row the step, or the token among all of the selected step's, clamped to them
 */
public record AnalysisRowParams(long session, int row) {}
