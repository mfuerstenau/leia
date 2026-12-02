package io.github.mfuerstenau.leia.protocol.app.open;

/** Where an open window is (ADR 0150). */
public enum OpenWindowState {
    /** The path and the options, to open from; after a failed open, with the view's {@code error}. */
    FORM,
    /** The path is being opened, or the statistics of the index it opened read: a frontend shows it busy. */
    OPENING,
    /**
     * The index is open, as the view's {@code opened} says: a frontend starts the screens it shows,
     * and closes the session.
     */
    OPENED
}
