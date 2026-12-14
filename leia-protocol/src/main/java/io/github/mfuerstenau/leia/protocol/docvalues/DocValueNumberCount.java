package io.github.mfuerstenau.leia.protocol.docvalues;

/**
 * A value of a numeric field, and the live documents that have it.
 *
 * @param value raw, as Lucene keeps it, which {@code formatValues} decodes as DO-3 does
 */
public record DocValueNumberCount(long value, long documents) {}
