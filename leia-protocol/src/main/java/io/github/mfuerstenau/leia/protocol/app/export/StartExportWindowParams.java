package io.github.mfuerstenau.leia.protocol.app.export;

import java.util.Optional;
import java.util.OptionalInt;

/**
 * Params of {@code startExportWindow} (ADR 0149): exactly one of the two.
 *
 * @param field the field whose terms are exported
 * @param docId the document that is exported as JSON
 */
public record StartExportWindowParams(Optional<String> field, OptionalInt docId) {

    /** The export of the terms of {@code field}. */
    public static StartExportWindowParams terms(String field) {
        return new StartExportWindowParams(Optional.of(field), OptionalInt.empty());
    }

    /** The export of document {@code docId}. */
    public static StartExportWindowParams document(int docId) {
        return new StartExportWindowParams(Optional.empty(), OptionalInt.of(docId));
    }
}
