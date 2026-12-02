package io.github.mfuerstenau.leia.protocol.app.check;

/** Where the listing of the indexes and segments to mark is (ADR 0146). */
public enum CheckListing {
    NOT_LOADED,
    LOADING,
    LOADED,
    /** It failed; the view's {@code listing} says why. */
    FAILED
}
