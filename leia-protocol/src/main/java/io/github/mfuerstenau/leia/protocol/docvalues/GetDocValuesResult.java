package io.github.mfuerstenau.leia.protocol.docvalues;

import io.github.mfuerstenau.leia.protocol.document.BytesValue;
import io.github.mfuerstenau.leia.protocol.index.DocValuesType;
import java.util.List;
import java.util.Optional;

/**
 * Result of {@code getDocValues}: a page of a sorted field's doc values, in byte order across the
 * segments, each value once (ADR 0167).
 *
 * @param type the field's doc values type, {@code SORTED} or {@code SORTED_SET}
 * @param values the values of the page, after the values before {@code from} if they were asked for
 * @param next the value after the page, the {@code from} of the next page; absent after the last
 * @param before how many of {@code values} come before {@code from}
 */
public record GetDocValuesResult(
        DocValuesType type, List<DocValueEntry> values, Optional<BytesValue> next, int before) {}
