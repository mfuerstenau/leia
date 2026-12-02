package io.github.mfuerstenau.leia.protocol.app.documents;

import java.util.Optional;
import org.jspecify.annotations.Nullable;

/**
 * Params of {@code showDocumentsSearchHit}: shows a hit of the search screen; {@code [} and {@code
 * ]} step through its hits then.
 *
 * @param session the documents screen's session
 * @param docId the hit's document
 * @param matches the search to find the matches of in it, unless they are found already (ADR 0043)
 */
public record DocumentsSearchHitParams(long session, int docId, Optional<DocumentsMatchQuery> matches) {

    /** With {@code matches}, or none if null. */
    public DocumentsSearchHitParams(long session, int docId, @Nullable DocumentsMatchQuery matches) {
        this(session, docId, Optional.ofNullable(matches));
    }
}
