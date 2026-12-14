package io.github.mfuerstenau.leia.runtime;

import io.github.mfuerstenau.leia.runtime.RuntimeIndex.DocValuesType;
import java.io.IOException;
import java.util.List;
import java.util.function.LongConsumer;
import org.jspecify.annotations.Nullable;

/**
 * A field's doc values as a whole (ADR 0167): the values of a sorted field in byte order, and the
 * doc values of any type counted. A page of values reads the segments' sorted dictionaries forward,
 * only as far as it needs, so it needs no job; the count reads every live document's values, and is
 * one.
 */
public interface DocValuesBrowse {

    /** The most values {@link #values} returns at once. */
    int MAX_LIMIT = 1000;

    /** The distinct values {@link #stats} counts of a numeric or binary field, after which it is cut. */
    int DISTINCT_CAP = 1 << 20;

    /**
     * Up to {@code limit} distinct values of the {@code SORTED} or {@code SORTED_SET} doc values of
     * {@code field}, in byte order across the segments, from {@code from} on (or from the first).
     * Deleted documents' values are among them, as they are among a segment's.
     *
     * @throws IllegalArgumentException if the field has no sorted doc values in any segment
     */
    ValuesPage values(String field, byte @Nullable [] from, int limit) throws IOException;

    /**
     * Counts the doc values of {@code field} over the live documents, with the {@code topN} values
     * that most documents have, ties keeping the earlier value.
     *
     * @param progress receives the documents read so far, from time to time and at the end; it may
     *     throw to stop the count, which then throws what it threw
     * @throws IllegalArgumentException if the field has no doc values in any segment
     */
    Stats stats(String field, int topN, LongConsumer progress) throws IOException;

    /**
     * A value of a sorted field.
     *
     * @param segments in how many segments it is
     */
    // Never compared, hashed or used as a key (ADR 0088)
    @SuppressWarnings("java:S6218")
    record ValueEntry(byte[] value, int segments) {}

    /**
     * A page of values.
     *
     * @param next the value the next page starts from; null after the last
     */
    // Never compared, hashed or used as a key (ADR 0088)
    @SuppressWarnings("java:S6218")
    record ValuesPage(List<ValueEntry> values, byte @Nullable [] next) {}

    /** A value of a sorted or binary field, and the live documents that have it. */
    // Never compared, hashed or used as a key (ADR 0088)
    @SuppressWarnings("java:S6218")
    record ValueCount(byte[] value, long documents) {}

    /** A value of a numeric field, raw as Lucene keeps it, and the live documents that have it. */
    record NumberCount(long value, long documents) {}

    /** The smallest and largest value of a numeric field, raw. */
    record Range(long min, long max) {}

    /** The shortest and longest value of a binary field, in bytes. */
    record Lengths(int shortest, int longest) {}

    /**
     * A field's doc values counted over the live documents.
     *
     * @param type the field's doc values type
     * @param documents the live documents with a value
     * @param several of those, the ones with more than one value, as {@code SORTED_SET} and {@code
     *     SORTED_NUMERIC} have them
     * @param values the values of the live documents, a document's duplicates counted once
     * @param distinct the distinct values that live documents have
     * @param distinctCut whether more distinct values than {@link #DISTINCT_CAP} were found, so that
     *     {@code distinct} and the top values count only the first of them
     * @param top the values that most documents have, of a sorted or binary field; empty otherwise
     * @param topNumbers the values that most documents have, of a numeric field; empty otherwise
     * @param range of a numeric field with a value; null otherwise
     * @param lengths of a binary field with a value; null otherwise
     */
    record Stats(
            DocValuesType type,
            long documents,
            long several,
            long values,
            long distinct,
            boolean distinctCut,
            List<ValueCount> top,
            List<NumberCount> topNumbers,
            @Nullable Range range,
            @Nullable Lengths lengths) {}
}
