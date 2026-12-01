package io.github.mfuerstenau.leia.protocol.app.documents;

import io.github.mfuerstenau.leia.protocol.search.MatchSpan;
import java.util.List;

/**
 * A stored value to view with its matches marked, as {@code viewDocumentsMatches} asked, once its
 * document is shown with its field selected (ADR 0027, ADR 0142). It is asked for once: a frontend
 * opens its viewer on a serial newer than the one it opened last.
 *
 * @param serial new with each value asked for
 * @param docId the document
 * @param field the field, which is selected
 * @param index the value's place among the field's stored values
 * @param spans where the matches are in the value
 * @param matchCount how many matches the value has, some of which {@code spans} may leave out
 */
public record DocumentsValueOpen(
        long serial, int docId, String field, int index, List<MatchSpan> spans, int matchCount) {}
