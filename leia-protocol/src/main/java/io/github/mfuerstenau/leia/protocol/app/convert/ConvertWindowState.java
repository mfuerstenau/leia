package io.github.mfuerstenau.leia.protocol.app.convert;

/** Where the convert window is (ADR 0147). */
public enum ConvertWindowState {
    /** Waiting for the runtimes that can write a copy. */
    LOADING,
    /** The runtime, the folder, the options and the plan, to start the copy from. */
    FORM,
    /** Asked to start the copy. */
    STARTING,
    /** The copy runs; the session polls it. */
    RUNNING,
    /** Stopped by the frontend or by a reopen of the index; nothing of the copy is left. */
    STOPPED,
    /** Written: the view's {@code result} says where. */
    DONE,
    /** The copy failed; the view's {@code error} says why. */
    FAILED
}
