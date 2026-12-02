package io.github.mfuerstenau.leia.protocol.app.analysis;

import java.util.List;
import java.util.OptionalDouble;
import java.util.OptionalInt;

/**
 * Params of {@code startAnalysisStopWords}, as those of {@code startAutoStopWords} (ADR 0039): exactly
 * one of {@code maxDocFreq} and {@code maxPercentDocs} is present.
 *
 * @param session the analysis screen's session
 * @param fields the indexed fields to scan; none for every indexed field
 * @param maxDocFreq a term in more documents than this, at least 0, is a stop word
 * @param maxPercentDocs a term in more than this fraction of the documents, from 0 to 1, is a stop word
 */
public record AnalysisStopWordsParams(
        long session, List<String> fields, OptionalInt maxDocFreq, OptionalDouble maxPercentDocs) {}
