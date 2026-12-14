package io.github.mfuerstenau.leia.protocol.docvalues;

import java.util.Optional;

/**
 * Result of {@code getDocValuesStats}: the progress of the count, and its outcome once it is done.
 *
 * @param documentsRead the documents read so far
 * @param stats the outcome; absent while the count is running
 */
public record GetDocValuesStatsResult(long documentsRead, Optional<DocValuesStats> stats) {}
