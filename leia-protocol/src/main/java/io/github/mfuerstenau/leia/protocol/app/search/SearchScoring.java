package io.github.mfuerstenau.leia.protocol.app.search;

import java.util.List;

/**
 * The similarity and the sort, as the search screen's popup edits them (ADR 0064, ADR 0143 §3).
 *
 * @param similarity the similarity
 * @param k1 BM25's {@code k1} in hundredths, such as 120 for 1.2
 * @param b BM25's {@code b} in hundredths
 * @param levels the sort levels, at most two; none sorts by score
 */
public record SearchScoring(SearchSimilarityKind similarity, int k1, int b, List<SearchSortLevel> levels) {}
