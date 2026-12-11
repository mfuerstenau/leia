package io.github.mfuerstenau.leia.protocol.app.search;

import java.util.List;

/**
 * The pinned explanation compared with the one shown (ADR 0161), once both are in and of different
 * documents. The values are Lucene's, as the explanations write them, and data: a frontend shows them
 * as they are.
 *
 * @param pinnedDoc the pinned document
 * @param shownDoc the document explained now
 * @param pinnedScore the pinned document's score
 * @param shownScore the shown document's score
 * @param difference {@code pinnedScore − shownScore}, with a {@code +} when positive
 * @param clauses a row per top-level clause of the query, matched by its label: the pinned
 *     explanation's in its order, then the shown one's new ones
 */
public record SearchComparison(
        int pinnedDoc,
        int shownDoc,
        String pinnedScore,
        String shownScore,
        String difference,
        List<SearchClauseComparison> clauses) {

    public SearchComparison {
        clauses = List.copyOf(clauses);
    }
}
