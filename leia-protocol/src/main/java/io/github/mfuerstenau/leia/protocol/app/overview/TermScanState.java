package io.github.mfuerstenau.leia.protocol.app.overview;

/** Where a field's term scan is. */
public enum TermScanState {
    /** No scan was asked for, or it was cancelled. */
    NOT_SCANNED,
    /** It waits for the scan that runs. */
    QUEUED,
    /** It runs: {@code termsScanned} says how far it got. */
    RUNNING,
    /** It is done: {@code uniqueTerms} counts the field's terms. */
    DONE,
    /** It failed: {@code error} says why. */
    FAILED
}
