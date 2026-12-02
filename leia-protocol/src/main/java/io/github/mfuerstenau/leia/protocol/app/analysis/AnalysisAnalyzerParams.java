package io.github.mfuerstenau.leia.protocol.app.analysis;

/**
 * Params of {@code tryAnalysisAnalyzer}.
 *
 * @param session the analysis screen's session
 * @param analyzer the analyzer for the shown field, or the default one for no field
 */
public record AnalysisAnalyzerParams(long session, AnalysisAnalyzer analyzer) {}
