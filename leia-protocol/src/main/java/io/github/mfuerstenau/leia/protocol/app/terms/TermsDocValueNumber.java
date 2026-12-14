package io.github.mfuerstenau.leia.protocol.app.terms;

/**
 * A number of a numeric field's doc values that many documents have, as the row shows its numbers.
 *
 * @param value the number as Lucene keeps it
 * @param text the number in the row's {@code number} format, as the documents screen writes it (DO-3)
 * @param documents the live documents that have it
 */
public record TermsDocValueNumber(long value, String text, long documents) {}
