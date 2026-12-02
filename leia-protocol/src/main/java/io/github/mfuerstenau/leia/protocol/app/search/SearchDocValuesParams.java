package io.github.mfuerstenau.leia.protocol.app.search;

import io.github.mfuerstenau.leia.protocol.search.DocValuesNumber;
import java.util.List;

/**
 * Params of {@code searchDocValues}: doc values of the documents screen to search for (ADR 0033).
 *
 * @param session the search screen's session
 * @param field the field, one with doc values
 * @param number how its numbers are written in {@code values}
 * @param hex whether its bytes are written as hex in {@code values}
 * @param values the values
 */
public record SearchDocValuesParams(
        long session, String field, DocValuesNumber number, boolean hex, List<String> values) {}
