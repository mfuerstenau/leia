package io.github.mfuerstenau.leia.protocol.app.export;

import io.github.mfuerstenau.leia.protocol.terms.TermDelimiter;
import io.github.mfuerstenau.leia.protocol.terms.TermExportFormat;
import java.util.Optional;

/**
 * Params of {@code setExportOptions} (ADR 0149): each option absolute, an absent one unchanged.
 *
 * @param session the export window's session
 * @param delimiter what separates the columns of the terms; only for the terms
 * @param format Luke's columns, or the full ones; only for the terms
 * @param indexedTerms whether the document's indexed terms and points are rebuilt; only for a
 *     document, and on only where the index rebuilds them
 */
public record ExportOptionsParams(
        long session,
        Optional<TermDelimiter> delimiter,
        Optional<TermExportFormat> format,
        Optional<Boolean> indexedTerms) {

    /** The options of the terms. */
    public static ExportOptionsParams terms(long session, TermDelimiter delimiter, TermExportFormat format) {
        return new ExportOptionsParams(session, Optional.of(delimiter), Optional.of(format), Optional.empty());
    }

    /** The option of a document. */
    public static ExportOptionsParams document(long session, boolean indexedTerms) {
        return new ExportOptionsParams(session, Optional.empty(), Optional.empty(), Optional.of(indexedTerms));
    }
}
