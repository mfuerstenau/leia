package io.github.mfuerstenau.leia.protocol.app.search;

import java.util.List;

/**
 * The More-Like-This settings, as the search screen's popup edits them (ADR 0028, ADR 0143 §3).
 *
 * @param fields the fields the terms come from, among the view's {@code likeFields}
 * @param minTermFreq how often a term must occur in the source
 * @param minDocFreq in how many documents a term must occur
 * @param maxDocFreq in how many documents a term may occur at most; 0 for no limit
 * @param maxQueryTerms the most terms the query takes
 * @param boost whether the terms are boosted by their score
 * @param minWordLen the shortest term; 0 for no limit
 * @param maxWordLen the longest term; 0 for no limit
 * @param stopWords the terms left out
 */
public record SearchLike(
        List<String> fields,
        int minTermFreq,
        int minDocFreq,
        int maxDocFreq,
        int maxQueryTerms,
        boolean boost,
        int minWordLen,
        int maxWordLen,
        List<String> stopWords) {}
