package io.github.mfuerstenau.leia.protocol.app.documents;

import io.github.mfuerstenau.leia.protocol.search.MatchSpan;
import java.util.List;
import java.util.Optional;
import org.jspecify.annotations.Nullable;

/**
 * Params of {@code viewDocumentsMatches}: shows a hit of the search screen, as {@code
 * showDocumentsSearchHit} does, and asks to view a stored value of it with its matches marked, which
 * the view's {@code valueToOpen} carries once the document is shown (ADR 0027, ADR 0042).
 *
 * @param session the documents screen's session
 * @param docId the hit's document
 * @param matches the search to find the matches of in it, unless they are found already
 * @param field the value's field
 * @param index the value's place among the field's stored values
 * @param spans where the matches are in the value
 * @param matchCount how many matches the value has
 */
public record DocumentsViewMatchesParams(
        long session,
        int docId,
        Optional<DocumentsMatchQuery> matches,
        String field,
        int index,
        List<MatchSpan> spans,
        int matchCount) {

    /** With {@code matches}, or none if null. */
    public DocumentsViewMatchesParams(
            long session,
            int docId,
            @Nullable DocumentsMatchQuery matches,
            String field,
            int index,
            List<MatchSpan> spans,
            int matchCount) {
        this(session, docId, Optional.ofNullable(matches), field, index, spans, matchCount);
    }
}
