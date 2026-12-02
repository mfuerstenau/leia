package io.github.mfuerstenau.leia.protocol.app.documents;

/** Where the rebuild of a field stands (ADR 0029). */
public enum DocumentsRebuildState {
    /** Asked for; the job hasn't started yet. */
    STARTING,
    RUNNING,
    DONE,
    FAILED
}
