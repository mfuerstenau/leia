package io.github.mfuerstenau.leia.protocol.app.terms;

/** What Enter does on the focused column of the terms screen. */
public enum TermsOpen {
    /** Nothing. */
    NONE,
    /** Moves the focus one column to the right. */
    FOCUS_RIGHT,
    /** Opens the selected row with {@code openTermsRow}: a cell, a segment or level, a node, or walks on to a neighbour. */
    OPEN,
    /** Shows the view's {@code document} on the documents screen. */
    DOCUMENT
}
