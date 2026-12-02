package io.github.mfuerstenau.leia.protocol.app.runtimes;

/** How a runtime's install ended. */
public enum InstallResultKind {
    /** Its folder is complete. */
    INSTALLED,
    FAILED,
    /** Cancelled before it was done, or before it began. */
    CANCELLED
}
