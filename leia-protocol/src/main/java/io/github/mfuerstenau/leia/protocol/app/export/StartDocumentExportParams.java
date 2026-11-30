package io.github.mfuerstenau.leia.protocol.app.export;

import java.util.Optional;
import org.jspecify.annotations.Nullable;

/**
 * Params of {@code startDocumentExport} (ADR 0030).
 *
 * @param docId the document, deleted or not
 * @param indexedTerms whether to rebuild the terms and points it was indexed with (ADR 0029, ADR
 *     0041), which takes a backend job
 * @param file the absolute path to write the JSON to, never in or below an index directory of the
 *     open path (AGENTS.md, rule 1); absent to answer the text instead, such as for a clipboard
 * @param overwrite whether a file that is there may be replaced
 */
public record StartDocumentExportParams(int docId, boolean indexedTerms, Optional<String> file, boolean overwrite) {

    /** The export as text. */
    public StartDocumentExportParams(int docId, boolean indexedTerms) {
        this(docId, indexedTerms, Optional.empty(), false);
    }

    public StartDocumentExportParams(int docId, boolean indexedTerms, @Nullable String file, boolean overwrite) {
        this(docId, indexedTerms, Optional.ofNullable(file), overwrite);
    }
}
