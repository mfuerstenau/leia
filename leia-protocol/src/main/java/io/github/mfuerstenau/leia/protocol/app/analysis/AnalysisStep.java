package io.github.mfuerstenau.leia.protocol.app.analysis;

/**
 * A step of the analysis shown: the char filters first, then the tokenizer and the token filters.
 *
 * @param kind what it is
 * @param name the component's name, such as {@code StandardTokenizer}
 * @param tokens how many tokens there are after it; 0 for a char filter
 * @param truncated whether there were more tokens than an analysis keeps
 */
public record AnalysisStep(AnalysisStepKind kind, String name, int tokens, boolean truncated) {}
