package io.github.mfuerstenau.leia.protocol.app.overview;

/** Where the scan of the stored fields is (ADR 0113). */
public enum StoredFieldsScanState {
    /** It runs: {@code docsScanned} says how far it got. */
    RUNNING,
    /** It is done: {@code fields} has what it found. */
    DONE,
    /** It failed: {@code error} says why. */
    FAILED
}
