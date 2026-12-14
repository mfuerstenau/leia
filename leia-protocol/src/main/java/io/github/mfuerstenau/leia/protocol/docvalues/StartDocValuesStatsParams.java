package io.github.mfuerstenau.leia.protocol.docvalues;

/**
 * Params of {@code startDocValuesStats}: a field's doc values counted over the live documents (ADR
 * 0167).
 *
 * @param field a field with doc values of any type
 * @param topN how many of the values that most documents have to return, from 0 to {@code MAX_TOP_N}
 */
public record StartDocValuesStatsParams(String field, int topN) {

    /** The largest {@code topN} the server accepts. */
    public static final int MAX_TOP_N = 100;
}
