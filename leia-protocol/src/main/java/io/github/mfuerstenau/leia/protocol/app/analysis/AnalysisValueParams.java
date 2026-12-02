package io.github.mfuerstenau.leia.protocol.app.analysis;

/**
 * Params of {@code analyzeAnalysisValue}.
 *
 * @param session the analysis screen's session
 * @param label where the value is from, such as {@code doc 3 · title}
 * @param value the value, cut to the start that the server takes
 */
public record AnalysisValueParams(long session, String label, String value) {}
