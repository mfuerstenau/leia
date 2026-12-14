package io.github.mfuerstenau.leia.runtime.support;

import io.github.mfuerstenau.leia.runtime.DocValuesBrowse.ValueEntry;
import io.github.mfuerstenau.leia.runtime.DocValuesBrowse.ValuesPage;
import java.io.IOException;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.PriorityQueue;
import org.jspecify.annotations.Nullable;

/**
 * The sorted dictionaries of a field's segments merged into one, in byte order, each value once
 * (ADR 0167): what a runtime's {@code DocValuesBrowse} pages through and counts with. It reads each
 * segment's dictionary forward and only as far as asked, as Lucene's {@code MultiTermsEnum} reads
 * terms, never building an {@code OrdinalMap}.
 */
public final class SortedMerge {

    /** A segment's dictionary, read forward. */
    public interface Cursor {

        /**
         * The value the cursor is on; null once past the last. The array may be the cursor's own, but
         * stays as it is until {@link #next}.
         */
        byte @Nullable [] value();

        /** What is counted of the value the cursor is on, such as its live documents; 0 by default. */
        default long count() {
            return 0;
        }

        /** Moves to the next value. */
        void next() throws IOException;
    }

    /**
     * A value of the merged dictionary.
     *
     * @param segments in how many of the dictionaries it is
     * @param count the sum of their {@link Cursor#count}s
     */
    // Never compared, hashed or used as a key (ADR 0088)
    @SuppressWarnings("java:S6218")
    public record Merged(byte[] value, int segments, long count) {}

    private final PriorityQueue<Cursor> queue;

    /** Merges {@code cursors}, each on its first value to merge. */
    public SortedMerge(List<? extends Cursor> cursors) {
        queue = new PriorityQueue<>(
                Math.max(cursors.size(), 1), (a, b) -> Arrays.compareUnsigned(valueOf(a), valueOf(b)));
        for (Cursor cursor : cursors) {
            if (cursor.value() != null) {
                queue.add(cursor);
            }
        }
    }

    private static byte[] valueOf(Cursor cursor) {
        byte[] value = cursor.value();
        if (value == null) {
            throw new IllegalStateException("a cursor past its last value is in the queue");
        }
        return value;
    }

    /** The next value of the merged dictionary; null after the last. */
    public @Nullable Merged next() throws IOException {
        Cursor first = queue.poll();
        if (first == null) {
            return null;
        }
        byte[] value = valueOf(first).clone();
        int segments = 1;
        long count = first.count();
        advance(first);
        for (Cursor same = queue.peek(); same != null && Arrays.equals(valueOf(same), value); same = queue.peek()) {
            queue.poll();
            segments++;
            count += same.count();
            advance(same);
        }
        return new Merged(value, segments, count);
    }

    /** The value {@link #next} returns; null after the last. */
    public byte @Nullable [] peek() {
        Cursor first = queue.peek();
        return first == null ? null : valueOf(first).clone();
    }

    private void advance(Cursor cursor) throws IOException {
        cursor.next();
        if (cursor.value() != null) {
            queue.add(cursor);
        }
    }

    /** Up to {@code limit} values of {@code cursors} merged, each on the first value to list. */
    public static ValuesPage page(List<? extends Cursor> cursors, int limit) throws IOException {
        SortedMerge merge = new SortedMerge(cursors);
        List<ValueEntry> values = new ArrayList<>();
        while (values.size() < limit) {
            Merged merged = merge.next();
            if (merged == null) {
                break;
            }
            values.add(new ValueEntry(merged.value(), merged.segments()));
        }
        return new ValuesPage(List.copyOf(values), merge.peek());
    }
}
