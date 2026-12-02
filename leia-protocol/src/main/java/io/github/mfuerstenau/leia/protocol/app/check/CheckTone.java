package io.github.mfuerstenau.leia.protocol.app.check;

/** How the status line of the check reads (ADR 0146). */
public enum CheckTone {
    PLAIN,
    /** A check that found no problems. */
    OK,
    /** A check that found problems, or failed. */
    BAD
}
