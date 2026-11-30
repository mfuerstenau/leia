package io.github.mfuerstenau.leia.protocol.app.overview;

/** What the overview's table of fields is sorted by. */
public enum OverviewSort {
    /** The field number. */
    NUMBER,
    /** The field name. */
    NAME,
    /** The unique term count; fields without one come last in either direction. */
    TERMS,
    /** The live documents with a stored value; fields without a count come last in either direction. */
    STORED
}
