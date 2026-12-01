package io.github.mfuerstenau.leia.protocol.app.search;

import io.github.mfuerstenau.leia.protocol.app.documents.DocumentsMatchQuery;
import io.github.mfuerstenau.leia.protocol.filter.StartFilterParams;
import io.github.mfuerstenau.leia.protocol.search.MatchSpan;
import java.util.List;
import java.util.Optional;
import java.util.OptionalInt;

/**
 * What the search screen hands to the documents screen last (ADR 0143 §5). A frontend acts on a
 * serial newer than the one it acted on last: {@code DOCUMENT} through {@code showDocumentsSearchHit},
 * {@code VIEW} through {@code viewDocumentsMatches}, {@code FILTER} through {@code filterDocuments}. Of
 * the rest, only the components its kind needs are there.
 *
 * @param serial new with each hand-off
 * @param kind what it hands over
 * @param docId the document; for {@code FILTER}, the one to start at
 * @param matches the query whose matches the document shows: {@code DOCUMENT} and {@code VIEW}, unless
 *     the search has no terms to match
 * @param field the value's field: {@code VIEW}
 * @param index the value's place among the field's values: {@code VIEW}
 * @param spans where the matches are in the value: {@code VIEW}
 * @param matchCount how many matches the value has: {@code VIEW}
 * @param filter the filter: {@code FILTER}
 * @param label how the filter is named: {@code FILTER}
 */
public record SearchHandOff(
        long serial,
        SearchHandOffKind kind,
        int docId,
        Optional<DocumentsMatchQuery> matches,
        Optional<String> field,
        OptionalInt index,
        List<MatchSpan> spans,
        OptionalInt matchCount,
        Optional<StartFilterParams> filter,
        Optional<String> label) {}
