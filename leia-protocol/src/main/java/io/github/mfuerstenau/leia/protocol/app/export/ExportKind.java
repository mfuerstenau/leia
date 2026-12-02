package io.github.mfuerstenau.leia.protocol.app.export;

/** What an export window exports (ADR 0149). */
public enum ExportKind {
    /** The terms of a field, written to a file by the server (ADR 0022). */
    TERMS,
    /** A document as JSON, written to a file or handed out for the clipboard by the client (ADR 0030). */
    DOCUMENT
}
