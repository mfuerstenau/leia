package io.github.mfuerstenau.leia.protocol.app.convert;

import io.github.mfuerstenau.leia.protocol.convert.ConvertDocValues;
import java.util.List;

/**
 * Params of {@code setConvertDocValues} (ADR 0147, ADR 0166).
 *
 * @param session the convert window's session
 * @param docValues the doc values to derive from fields' terms, all of them; empty for none
 */
public record ConvertDocValuesParams(long session, List<ConvertDocValues> docValues) {

    public ConvertDocValuesParams {
        docValues = List.copyOf(docValues);
    }
}
