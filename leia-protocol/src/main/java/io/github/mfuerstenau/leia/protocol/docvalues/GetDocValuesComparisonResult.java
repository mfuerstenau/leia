package io.github.mfuerstenau.leia.protocol.docvalues;

import java.util.Optional;

/**
 * Result of {@code getDocValuesComparison}: the progress of the comparison, and its outcome once it is
 * done.
 *
 * @param read the values and terms read so far
 * @param comparison the outcome; absent while the comparison is running
 */
public record GetDocValuesComparisonResult(long read, Optional<DocValuesComparison> comparison) {}
