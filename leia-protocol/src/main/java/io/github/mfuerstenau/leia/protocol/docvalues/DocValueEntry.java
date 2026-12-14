package io.github.mfuerstenau.leia.protocol.docvalues;

import io.github.mfuerstenau.leia.protocol.document.BytesValue;

/**
 * A value of a sorted field's doc values.
 *
 * @param value the value, text if it is UTF-8 (ADR 0006)
 * @param segments in how many segments it is
 */
public record DocValueEntry(BytesValue value, int segments) {}
