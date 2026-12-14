package io.github.mfuerstenau.leia.protocol.app.terms;

import io.github.mfuerstenau.leia.protocol.search.DocValuesNumber;

/**
 * Params of {@code numberTermsDocValues}.
 *
 * @param session the terms screen's session
 * @param number how a numeric field's doc values show their numbers
 */
public record TermsNumberParams(long session, DocValuesNumber number) {}
