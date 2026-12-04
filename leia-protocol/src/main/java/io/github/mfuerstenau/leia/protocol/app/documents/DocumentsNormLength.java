package io.github.mfuerstenau.leia.protocol.app.documents;

/**
 * The field lengths a norm stands for, if Lucene's similarities wrote it (ADR 0142): the number of
 * terms, exact below 40 and a range above, from Lucene 7 on; before 7, the norm holds the
 * index-time boost over the root of the length, and the lengths are those at boost 1.
 *
 * @param low the shortest length the norm stands for
 * @param high the longest length the norm stands for; {@code low} if it is exact
 * @param atBoost whether the lengths are those at boost 1, in an index created before Lucene 7
 */
public record DocumentsNormLength(long low, long high, boolean atBoost) {}
