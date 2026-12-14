package io.github.mfuerstenau.leia.protocol.docvalues;

/**
 * Params of {@code startDocValuesComparison}: a sorted field's doc values compared with its terms
 * (ADR 0167).
 *
 * @param field a field with {@code SORTED} or {@code SORTED_SET} doc values
 * @param sample how many of the first values only in either side to return, from 0 to {@code
 *     MAX_SAMPLE}
 */
public record StartDocValuesComparisonParams(String field, int sample) {

    /** The largest {@code sample} the server accepts. */
    public static final int MAX_SAMPLE = 100;
}
