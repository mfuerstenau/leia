package io.github.mfuerstenau.leia.protocol.app.analysis;

/**
 * Params of {@code submitAnalysis}.
 *
 * @param session the analysis screen's session
 * @param text the text to analyze, at most {@code AnalyzeParams.MAX_TEXT_LENGTH} UTF-16 code units
 */
public record AnalysisSubmitParams(long session, String text) {}
