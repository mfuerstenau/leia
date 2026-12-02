package io.github.mfuerstenau.leia.protocol.app.check;

/** Where the check is (ADR 0146). */
public enum CheckState {
    /** No check yet. */
    IDLE,
    /** Asked to start, or running. */
    RUNNING,
    /** Done: its outcome is joined to the indexes and segments. */
    DONE,
    /** It failed; the view's {@code status} says why. */
    FAILED,
    /** Cancelled, or stopped by a reopen of the index. */
    STOPPED
}
