package io.github.mfuerstenau.leia.protocol.app.analysis;

/** How far the analysis screen got with the components a custom analyzer is built from. */
public enum AnalysisComponentsState {
    /** They are being fetched. */
    LOADING,
    /** They are in {@code components}. */
    LOADED,
    /** They could not be fetched; {@code error} says why. */
    FAILED,
    /** No loaded runtime has analysis (ADR 0071), so there are none; not an error. */
    NO_ANALYSIS
}
