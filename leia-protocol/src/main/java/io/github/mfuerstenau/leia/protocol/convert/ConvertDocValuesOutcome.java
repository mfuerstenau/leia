package io.github.mfuerstenau.leia.protocol.convert;

/**
 * What a copy derived for a field (ADR 0166), its deleted documents left out.
 *
 * @param field the field written: the one derived from, or the one named to write them under
 * @param kind what was derived
 * @param documents the documents that got a value
 * @param several the documents with several terms, which got the last in term order
 * @param skipped the terms that weren't numbers of {@code kind}, which gave no value
 */
public record ConvertDocValuesOutcome(
        String field, ConvertDocValuesKind kind, long documents, long several, long skipped) {}
