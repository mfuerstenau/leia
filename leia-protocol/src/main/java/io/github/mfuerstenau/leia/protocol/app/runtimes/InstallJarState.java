package io.github.mfuerstenau.leia.protocol.app.runtimes;

/** Where a Lucene jar of an install is. */
public enum InstallJarState {
    WAITING,
    ACTIVE,
    DOWNLOADED,
    /** Copied from a local cache (ADR 0125). */
    COPIED,
    /** There already, and it matches. */
    KEPT,
    FAILED,
    CANCELLED
}
