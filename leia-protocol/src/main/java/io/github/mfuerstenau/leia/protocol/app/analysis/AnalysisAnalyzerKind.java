package io.github.mfuerstenau.leia.protocol.app.analysis;

/** Which of an {@link AnalysisAnalyzer}'s analyzers is used (ADR 0014, ADR 0015). */
public enum AnalysisAnalyzerKind {
    /** Lucene's {@code StandardAnalyzer}. */
    STANDARD,
    /** An analyzer by class name, with its options. */
    PRESET,
    /** A {@code CustomAnalyzer} of char filters, a tokenizer and token filters. */
    CUSTOM
}
