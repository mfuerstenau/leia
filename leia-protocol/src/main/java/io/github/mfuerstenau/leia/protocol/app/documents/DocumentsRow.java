package io.github.mfuerstenau.leia.protocol.app.documents;

import io.github.mfuerstenau.leia.protocol.document.DocumentField;
import io.github.mfuerstenau.leia.protocol.index.IndexField;
import java.util.Optional;

/**
 * A row of the documents screen: a field of the document shown.
 *
 * @param field what the document has in the field
 * @param indexed how the index has the field, if it knows it
 * @param flags the field's flags, such as {@code IN-S----} (indexed, norms, stored)
 * @param empty whether the document has nothing in the field that {@code getDocument} reports; it may
 *     still have postings there
 * @param matched whether the matches of the search hit shown are in the field (ADR 0043)
 * @param normLength the field lengths the document's norm stands for; empty without a norm, or for
 *     one that Lucene's similarities didn't write
 */
public record DocumentsRow(
        DocumentField field,
        Optional<IndexField> indexed,
        String flags,
        boolean empty,
        boolean matched,
        Optional<DocumentsNormLength> normLength) {}
