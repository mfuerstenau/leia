package io.github.mfuerstenau.leia.protocol.app.runtimes;

/** What a row of the runtimes window is (ADR 0081, ADR 0133, ADR 0148). */
public enum RuntimesRowKind {
    /** A runtime that is missing or incomplete, offered for download. */
    OFFERED,
    /** A runtime that is there already, loaded, to be loaded on a restart, or refused: only shown. */
    PRESENT,
    /** A file or folder of {@code runtimes/} that no runtime lists, proposed for removal. */
    UNUSED
}
