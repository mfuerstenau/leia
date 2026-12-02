package io.github.mfuerstenau.leia.protocol.app.runtimes;

/** Where the runtimes window is (ADR 0148). */
public enum RuntimesWindowState {
    /** Reading {@code runtimes/}: the runtimes' states, then their plans. */
    PLANNING,
    /** The plan failed; the view's {@code planError} says why. */
    PLAN_FAILED,
    /** The rows, to check what to download and what to remove. */
    CHOOSE,
    /** The install runs; the session polls it, and the view's {@code progress} says how far it is. */
    INSTALLING,
    /** A download failed, and the install waits for the mirror to retry from: the view's {@code retry}. */
    RETRY,
    /** The install has ended, and the backend loads the new runtimes. */
    LOADING,
    /** Done: the view's {@code outcome}, {@code summary} and {@code loadLines} say what came of it. */
    DONE
}
