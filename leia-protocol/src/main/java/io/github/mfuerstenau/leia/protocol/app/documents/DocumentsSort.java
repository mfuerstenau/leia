package io.github.mfuerstenau.leia.protocol.app.documents;

/** What the documents screen's rows are sorted by. */
public enum DocumentsSort {
    /** The field's number in the index; a field the index doesn't know comes last. */
    NUMBER,
    /** The field's name. */
    NAME,
    /** The field's flags, as the row shows them (ADR 0169). */
    FLAGS,
    /** The document's norm in the field; a field without one comes last (ADR 0169). */
    NORM,
    /** The field's first value, stored or else doc values; numbers first, none last (ADR 0169). */
    VALUE
}
