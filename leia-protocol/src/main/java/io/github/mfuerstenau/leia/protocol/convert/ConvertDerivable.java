package io.github.mfuerstenau.leia.protocol.convert;

/**
 * A field that a copy can derive doc values from (ADR 0166): indexed, and with no doc values in any
 * segment.
 *
 * @param field the field
 * @param encoding how its terms hold their values, as the first term of its first segment tells
 * @param values how many terms it has in a document
 */
public record ConvertDerivable(String field, ConvertTermEncoding encoding, ConvertTermValues values) {}
