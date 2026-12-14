package io.github.mfuerstenau.leia.lucene9;

import io.github.mfuerstenau.leia.runtime.DocValuesBrowse;
import io.github.mfuerstenau.leia.runtime.RuntimeIndex.DocValuesType;
import io.github.mfuerstenau.leia.runtime.support.DocValuesTally;
import io.github.mfuerstenau.leia.runtime.support.SortedMerge;
import java.io.IOException;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.function.LongConsumer;
import org.apache.lucene.index.BinaryDocValues;
import org.apache.lucene.index.FieldInfo;
import org.apache.lucene.index.IndexReader;
import org.apache.lucene.index.LeafReader;
import org.apache.lucene.index.LeafReaderContext;
import org.apache.lucene.index.NumericDocValues;
import org.apache.lucene.index.SortedDocValues;
import org.apache.lucene.index.SortedNumericDocValues;
import org.apache.lucene.index.SortedSetDocValues;
import org.apache.lucene.index.TermsEnum;
import org.apache.lucene.search.DocIdSetIterator;
import org.apache.lucene.util.Bits;
import org.apache.lucene.util.BytesRef;
import org.jspecify.annotations.Nullable;

/**
 * A field's doc values as a whole (ADR 0167), read with Lucene 9's doc values iterators: each
 * segment's documents with a value, one after the other.
 */
final class Lucene9DocValues implements DocValuesBrowse {

    private final IndexReader reader;

    Lucene9DocValues(IndexReader reader) {
        this.reader = reader;
    }

    /** The field's doc values type: that of the first segment that has doc values in it. */
    private DocValuesType type(String field) {
        for (LeafReaderContext context : reader.leaves()) {
            FieldInfo info = context.reader().getFieldInfos().fieldInfo(field);
            if (info != null && info.getDocValuesType() != org.apache.lucene.index.DocValuesType.NONE) {
                return DocValuesType.valueOf(info.getDocValuesType().name());
            }
        }
        throw new IllegalArgumentException("Field " + field + " has no doc values");
    }

    private static @Nullable TermsEnum dictionary(LeafReader leaf, String field, DocValuesType type)
            throws IOException {
        if (type == DocValuesType.SORTED) {
            SortedDocValues values = leaf.getSortedDocValues(field);
            return values == null ? null : values.termsEnum();
        }
        SortedSetDocValues values = leaf.getSortedSetDocValues(field);
        return values == null ? null : values.termsEnum();
    }

    @Override
    public ValuesPage values(String field, byte @Nullable [] from, int limit) throws IOException {
        DocValuesType type = type(field);
        if (type != DocValuesType.SORTED && type != DocValuesType.SORTED_SET) {
            throw new IllegalArgumentException("Field " + field + " has no sorted doc values");
        }
        List<EnumCursor> cursors = new ArrayList<>();
        for (LeafReaderContext context : reader.leaves()) {
            TermsEnum terms = dictionary(context.reader(), field, type);
            if (terms != null) {
                cursors.add(EnumCursor.from(terms, from, null));
            }
        }
        return SortedMerge.page(cursors, Math.clamp(limit, 0, MAX_LIMIT));
    }

    private static boolean live(@Nullable Bits live, int doc) {
        return live == null || live.get(doc);
    }

    @Override
    public Stats stats(String field, int topN, LongConsumer progress) throws IOException {
        DocValuesType type = type(field);
        DocValuesTally tally = new DocValuesTally(type, topN, progress);
        List<EnumCursor> counted = new ArrayList<>();
        for (LeafReaderContext context : reader.leaves()) {
            LeafReader leaf = context.reader();
            Bits live = leaf.getLiveDocs();
            switch (type) {
                case NUMERIC -> numbers(leaf, field, live, tally);
                case SORTED_NUMERIC -> sortedNumbers(leaf, field, live, tally);
                case BINARY -> binary(leaf, field, live, tally);
                case SORTED -> {
                    SortedDocValues values = leaf.getSortedDocValues(field);
                    if (values != null) {
                        long[] counts = new long[values.getValueCount()];
                        for (int doc = values.nextDoc(); doc != DocIdSetIterator.NO_MORE_DOCS; doc = values.nextDoc()) {
                            boolean has = live(live, doc);
                            if (has) {
                                counts[values.ordValue()]++;
                            }
                            tally.document(has ? 1 : 0);
                        }
                        counted.add(EnumCursor.from(values.termsEnum(), null, counts));
                    }
                }
                case SORTED_SET -> {
                    SortedSetDocValues values = leaf.getSortedSetDocValues(field);
                    if (values != null) {
                        long[] counts = new long[Math.toIntExact(values.getValueCount())];
                        for (int doc = values.nextDoc(); doc != DocIdSetIterator.NO_MORE_DOCS; doc = values.nextDoc()) {
                            int seen = 0;
                            if (live(live, doc)) {
                                if (Lucene9Api.DOC_VALUE_COUNT) {
                                    for (int i = 0; i < values.docValueCount(); i++) {
                                        counts[(int) values.nextOrd()]++;
                                        seen++;
                                    }
                                } else {
                                    // Without docValueCount (9.0), the ords end with NO_MORE_ORDS.
                                    for (long ord = values.nextOrd();
                                            ord != SortedSetDocValues.NO_MORE_ORDS;
                                            ord = values.nextOrd()) {
                                        counts[(int) ord]++;
                                        seen++;
                                    }
                                }
                            }
                            tally.document(seen);
                        }
                        counted.add(EnumCursor.from(values.termsEnum(), null, counts));
                    }
                }
                case NONE -> {}
            }
        }
        SortedMerge merge = new SortedMerge(counted);
        for (SortedMerge.Merged value = merge.next(); value != null; value = merge.next()) {
            tally.sorted(value.value(), value.count());
        }
        return tally.stats();
    }

    private static void numbers(LeafReader leaf, String field, @Nullable Bits live, DocValuesTally tally)
            throws IOException {
        NumericDocValues values = leaf.getNumericDocValues(field);
        if (values == null) {
            return;
        }
        for (int doc = values.nextDoc(); doc != DocIdSetIterator.NO_MORE_DOCS; doc = values.nextDoc()) {
            boolean has = live(live, doc);
            if (has) {
                tally.number(values.longValue());
            }
            tally.document(has ? 1 : 0);
        }
    }

    private static void sortedNumbers(LeafReader leaf, String field, @Nullable Bits live, DocValuesTally tally)
            throws IOException {
        SortedNumericDocValues values = leaf.getSortedNumericDocValues(field);
        if (values == null) {
            return;
        }
        for (int doc = values.nextDoc(); doc != DocIdSetIterator.NO_MORE_DOCS; doc = values.nextDoc()) {
            int distinct = 0;
            if (live(live, doc)) {
                long previous = 0;
                for (int i = 0; i < values.docValueCount(); i++) {
                    long value = values.nextValue();
                    // Sorted, so a document's duplicates are neighbours.
                    if (i == 0 || value != previous) {
                        tally.number(value);
                        distinct++;
                    }
                    previous = value;
                }
            }
            tally.document(distinct);
        }
    }

    private static void binary(LeafReader leaf, String field, @Nullable Bits live, DocValuesTally tally)
            throws IOException {
        BinaryDocValues values = leaf.getBinaryDocValues(field);
        if (values == null) {
            return;
        }
        for (int doc = values.nextDoc(); doc != DocIdSetIterator.NO_MORE_DOCS; doc = values.nextDoc()) {
            boolean has = live(live, doc);
            if (has) {
                BytesRef value = values.binaryValue();
                tally.bytes(value.bytes, value.offset, value.length);
            }
            tally.document(has ? 1 : 0);
        }
    }

    /** A segment's sorted dictionary, read forward; counted by ord, if {@code counts} is given. */
    private static final class EnumCursor implements SortedMerge.Cursor {
        private final TermsEnum terms;
        private final long @Nullable [] counts;
        private byte @Nullable [] value;
        private int ord;

        private EnumCursor(TermsEnum terms, long @Nullable [] counts) {
            this.terms = terms;
            this.counts = counts;
        }

        /** On the first value from {@code from} on, or on the first value. */
        static EnumCursor from(TermsEnum terms, byte @Nullable [] from, long @Nullable [] counts) throws IOException {
            EnumCursor cursor = new EnumCursor(terms, counts);
            if (from == null) {
                cursor.set(terms.next());
            } else {
                TermsEnum.SeekStatus status = terms.seekCeil(new BytesRef(from));
                cursor.set(status == TermsEnum.SeekStatus.END ? null : terms.term());
            }
            return cursor;
        }

        private void set(@Nullable BytesRef term) {
            value = term == null ? null : Arrays.copyOfRange(term.bytes, term.offset, term.offset + term.length);
        }

        @Override
        public byte @Nullable [] value() {
            return value;
        }

        @Override
        public long count() {
            return counts == null ? 0 : counts[ord];
        }

        @Override
        public void next() throws IOException {
            ord++;
            set(terms.next());
        }
    }
}
