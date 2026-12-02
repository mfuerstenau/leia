package io.github.mfuerstenau.leia.protocol.app.values;

import io.github.mfuerstenau.leia.protocol.search.DocValuesNumber;

/**
 * A raw number of numeric doc values to decode (ADR 0033).
 *
 * @param number as the doc values hold it
 * @param encoding what to read it as
 */
public record FormatNumber(long number, DocValuesNumber encoding) {}
