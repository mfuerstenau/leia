package io.github.mfuerstenau.leia.runtime.support;

import io.github.mfuerstenau.leia.runtime.DocValuesBrowse;
import io.github.mfuerstenau.leia.runtime.DocValuesBrowse.Lengths;
import io.github.mfuerstenau.leia.runtime.DocValuesBrowse.NumberCount;
import io.github.mfuerstenau.leia.runtime.DocValuesBrowse.Range;
import io.github.mfuerstenau.leia.runtime.DocValuesBrowse.Stats;
import io.github.mfuerstenau.leia.runtime.DocValuesBrowse.ValueCount;
import io.github.mfuerstenau.leia.runtime.RuntimeIndex.DocValuesType;
import java.nio.ByteBuffer;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.PriorityQueue;
import java.util.function.LongConsumer;

/**
 * Counts a field's doc values as a runtime reads them, for {@link DocValuesBrowse#stats} (ADR 0167).
 * A runtime tells it each live document's values: the number of a numeric field, the bytes of a
 * binary one, and of a sorted field the merged dictionary with each value's live documents, which
 * it counted per segment by ord. It reports the documents read to the progress, which may throw.
 */
public final class DocValuesTally {

    /** How many documents are read between two reports of the progress. */
    public static final int PROGRESS_INTERVAL = 4096;

    /** The bytes of distinct binary values kept, after which they are cut, as after {@link DocValuesBrowse#DISTINCT_CAP} values. */
    static final long BYTES_CAP = 64L << 20;

    private final DocValuesType type;
    private final int topN;
    private final LongConsumer progress;
    private final int distinctCap;

    private long read;
    private long documents;
    private long several;
    private long values;
    private boolean distinctCut;

    private final LongCounts numbers;
    private long min = Long.MAX_VALUE;
    private long max = Long.MIN_VALUE;

    private final Map<ByteBuffer, long[]> bytes = new HashMap<>();
    private long bytesKept;
    private int shortest = Integer.MAX_VALUE;
    private int longest = -1;

    private long sortedDistinct;
    private final PriorityQueue<ValueCount> sortedTop;

    /**
     * @param type the field's doc values type
     * @param topN how many of the values most documents have to keep
     * @param progress receives the documents read so far, and throws to stop
     */
    public DocValuesTally(DocValuesType type, int topN, LongConsumer progress) {
        this(type, topN, progress, DocValuesBrowse.DISTINCT_CAP);
    }

    DocValuesTally(DocValuesType type, int topN, LongConsumer progress, int distinctCap) {
        this.type = type;
        this.topN = Math.max(topN, 0);
        this.progress = progress;
        this.distinctCap = distinctCap;
        this.numbers = new LongCounts(isNumeric() ? distinctCap : 0);
        // The weakest first: the fewest documents, and of equal ones the later value.
        this.sortedTop = new PriorityQueue<>(Comparator.comparingLong(ValueCount::documents)
                .thenComparing((a, b) -> Arrays.compareUnsigned(b.value(), a.value())));
    }

    private boolean isNumeric() {
        return type == DocValuesType.NUMERIC || type == DocValuesType.SORTED_NUMERIC;
    }

    /**
     * Counts a live document with {@code distinctValues} values, after its values were told; and
     * reports the progress now and then.
     */
    public void document(int distinctValues) {
        if (distinctValues > 0) {
            documents++;
            values += distinctValues;
            if (distinctValues > 1) {
                several++;
            }
        }
        read++;
        if (read % PROGRESS_INTERVAL == 0) {
            progress.accept(read);
        }
    }

    /** A value of a numeric field's live document; a document's duplicates are told once. */
    public void number(long value) {
        min = Math.min(min, value);
        max = Math.max(max, value);
        if (!numbers.increment(value)) {
            distinctCut = true;
        }
    }

    /** A value of a binary field's live document. The array is copied if it is kept. */
    public void bytes(byte[] value, int offset, int length) {
        shortest = Math.min(shortest, length);
        longest = Math.max(longest, length);
        long[] count = bytes.get(ByteBuffer.wrap(value, offset, length));
        if (count != null) {
            count[0]++;
        } else if (bytes.size() < distinctCap && bytesKept + length <= BYTES_CAP) {
            bytes.put(ByteBuffer.wrap(Arrays.copyOfRange(value, offset, offset + length)), new long[] {1});
            bytesKept += length;
        } else {
            distinctCut = true;
        }
    }

    /**
     * A value of a sorted field's merged dictionary with the live documents that have it, in byte
     * order. Values without a live document, a deleted document's, aren't counted.
     */
    public void sorted(byte[] value, long liveDocuments) {
        if (liveDocuments <= 0) {
            return;
        }
        sortedDistinct++;
        // Values come in order, so a tie with the weakest top value loses: the earlier value stays.
        ValueCount weakest = sortedTop.peek();
        if (topN > 0 && (sortedTop.size() < topN || weakest == null || liveDocuments > weakest.documents())) {
            sortedTop.add(new ValueCount(value, liveDocuments));
            if (sortedTop.size() > topN) {
                sortedTop.poll();
            }
        }
    }

    /** What was counted; reports the documents read a last time. */
    public Stats stats() {
        progress.accept(read);
        return switch (type) {
            case NUMERIC, SORTED_NUMERIC ->
                new Stats(
                        type,
                        documents,
                        several,
                        values,
                        numbers.size(),
                        distinctCut,
                        List.of(),
                        numbers.top(topN),
                        documents > 0 ? new Range(min, max) : null,
                        null);
            case BINARY ->
                new Stats(
                        type,
                        documents,
                        several,
                        values,
                        bytes.size(),
                        distinctCut,
                        topBytes(),
                        List.of(),
                        null,
                        documents > 0 ? new Lengths(shortest, longest) : null);
            case SORTED, SORTED_SET -> {
                List<ValueCount> top = new ArrayList<>(sortedTop);
                top.sort(byDocumentsThenValue());
                yield new Stats(
                        type,
                        documents,
                        several,
                        values,
                        sortedDistinct,
                        false,
                        List.copyOf(top),
                        List.of(),
                        null,
                        null);
            }
            case NONE -> new Stats(type, documents, several, values, 0, false, List.of(), List.of(), null, null);
        };
    }

    private static Comparator<ValueCount> byDocumentsThenValue() {
        return Comparator.comparingLong(ValueCount::documents)
                .reversed()
                .thenComparing((a, b) -> Arrays.compareUnsigned(a.value(), b.value()));
    }

    private List<ValueCount> topBytes() {
        List<ValueCount> all = new ArrayList<>(bytes.size());
        for (Map.Entry<ByteBuffer, long[]> entry : bytes.entrySet()) {
            byte[] value = new byte[entry.getKey().remaining()];
            entry.getKey().duplicate().get(value);
            all.add(new ValueCount(value, entry.getValue()[0]));
        }
        all.sort(byDocumentsThenValue());
        return List.copyOf(all.subList(0, Math.min(topN, all.size())));
    }

    /** Counts per long in open addressing, at most {@code cap} distinct longs. */
    static final class LongCounts {
        private final int cap;
        private long[] keys;
        private long[] counts;
        private boolean[] used;
        private int size;

        LongCounts(int cap) {
            this.cap = cap;
            int capacity = 16;
            keys = new long[capacity];
            counts = new long[capacity];
            used = new boolean[capacity];
        }

        int size() {
            return size;
        }

        /** Counts {@code key} once more; false if it is new and the cap is reached, so it isn't counted. */
        boolean increment(long key) {
            int slot = slot(key, keys, used);
            if (used[slot]) {
                counts[slot]++;
                return true;
            }
            if (size >= cap) {
                return false;
            }
            used[slot] = true;
            keys[slot] = key;
            counts[slot] = 1;
            size++;
            if (size * 2 > keys.length) {
                grow();
            }
            return true;
        }

        private static int slot(long key, long[] keys, boolean[] used) {
            int mask = keys.length - 1;
            int slot = Long.hashCode(key * 0x9E3779B97F4A7C15L) & mask;
            while (used[slot] && keys[slot] != key) {
                slot = (slot + 1) & mask;
            }
            return slot;
        }

        private void grow() {
            long[] oldKeys = keys;
            long[] oldCounts = counts;
            boolean[] oldUsed = used;
            keys = new long[oldKeys.length * 2];
            counts = new long[oldKeys.length * 2];
            used = new boolean[oldKeys.length * 2];
            for (int i = 0; i < oldKeys.length; i++) {
                if (oldUsed[i]) {
                    int slot = slot(oldKeys[i], keys, used);
                    used[slot] = true;
                    keys[slot] = oldKeys[i];
                    counts[slot] = oldCounts[i];
                }
            }
        }

        /** The {@code n} longs counted most, ties the smaller first. */
        List<NumberCount> top(int n) {
            // The weakest first: the fewest, and of equal ones the larger.
            PriorityQueue<NumberCount> top = new PriorityQueue<>(Comparator.comparingLong(NumberCount::documents)
                    .thenComparing(Comparator.comparingLong(NumberCount::value).reversed()));
            for (int i = 0; i < keys.length && n > 0; i++) {
                if (used[i]) {
                    top.add(new NumberCount(keys[i], counts[i]));
                    if (top.size() > n) {
                        top.poll();
                    }
                }
            }
            List<NumberCount> sorted = new ArrayList<>(top);
            sorted.sort(
                    Comparator.comparingLong(NumberCount::documents).reversed().thenComparingLong(NumberCount::value));
            return List.copyOf(sorted);
        }
    }
}
