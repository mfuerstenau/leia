package io.github.mfuerstenau.leia.protocol.terms;

/**
 * How many documents hold a term in a field (ADR 0159).
 *
 * @param term the term, as asked
 * @param docFreq the documents that hold it, deleted ones counted as Lucene counts them; 0 for a
 *     term the field doesn't have
 */
public record TermDocFreq(String term, int docFreq) {}
