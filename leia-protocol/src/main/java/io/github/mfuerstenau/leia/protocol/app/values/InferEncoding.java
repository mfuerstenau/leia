package io.github.mfuerstenau.leia.protocol.app.values;

import io.github.mfuerstenau.leia.protocol.document.StoredValue;
import io.github.mfuerstenau.leia.protocol.index.DocValuesType;
import java.util.List;

/**
 * The raw numbers of a field's doc values in a document, and the values the same field stores there,
 * to find the encoding in which they agree (ADR 0033).
 *
 * @param type {@code NUMERIC} or {@code SORTED_NUMERIC}, which orders the candidates
 * @param numbers the raw numbers
 * @param stored the stored values of the field in the document
 */
public record InferEncoding(DocValuesType type, List<Long> numbers, List<StoredValue> stored) {}
