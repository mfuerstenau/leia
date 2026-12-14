package io.github.mfuerstenau.leia.protocol.app.terms;

import io.github.mfuerstenau.leia.protocol.search.DocValuesNumber;
import java.util.List;

/**
 * The doc value that a search from the terms screen looks for (ADR 0167): the params of {@code
 * searchDocValues} but the search screen's session.
 *
 * @param field the field
 * @param number how its numbers are written in {@code values}
 * @param hex whether its bytes are written as hex in {@code values}
 * @param values the value, as the search screen writes it
 */
public record TermsDocValueSearch(String field, DocValuesNumber number, boolean hex, List<String> values) {}
