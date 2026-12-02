package io.github.mfuerstenau.leia.protocol.app.analysis;

/** What a step of an analysis is. */
public enum AnalysisStepKind {
    /** A char filter, which changes the text before any token. */
    CHAR_FILTER,
    /** The tokenizer or a token filter, after which there are tokens. */
    STAGE
}
