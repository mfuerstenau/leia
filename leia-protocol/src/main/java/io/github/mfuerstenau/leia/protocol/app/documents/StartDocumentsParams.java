package io.github.mfuerstenau.leia.protocol.app.documents;

import java.util.OptionalInt;
import org.jspecify.annotations.Nullable;

/**
 * Params of {@code startDocumentsScreen}.
 *
 * @param docId the document to show first; the first document of the index if empty
 */
public record StartDocumentsParams(OptionalInt docId) {

    /** From the first document. */
    public StartDocumentsParams() {
        this(OptionalInt.empty());
    }

    /** From {@code docId}, or the first document if null. */
    public StartDocumentsParams(@Nullable Integer docId) {
        this(docId == null ? OptionalInt.empty() : OptionalInt.of(docId));
    }
}
