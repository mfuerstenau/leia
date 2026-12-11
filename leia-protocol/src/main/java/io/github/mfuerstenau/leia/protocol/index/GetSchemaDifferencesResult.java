package io.github.mfuerstenau.leia.protocol.index;

import java.util.List;

/**
 * Result of {@code getSchemaDifferences} (ADR 0160).
 *
 * @param indexes what differs in each index directory of the open path, in the order of {@code
 *     getIndexStats}; one for a path that is one index
 */
public record GetSchemaDifferencesResult(List<IndexSchemaDifferences> indexes) {

    public GetSchemaDifferencesResult {
        indexes = List.copyOf(indexes);
    }
}
