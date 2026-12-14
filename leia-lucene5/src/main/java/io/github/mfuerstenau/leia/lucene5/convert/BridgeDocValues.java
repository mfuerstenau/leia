package io.github.mfuerstenau.leia.lucene5.convert;

import io.github.mfuerstenau.leia.runtime.SegmentSource;
import io.github.mfuerstenau.leia.runtime.Writer;
import io.github.mfuerstenau.leia.runtime.support.WriteTracker;
import java.io.IOException;
import java.util.ArrayList;
import java.util.Collection;
import java.util.List;
import org.apache.lucene.codecs.DocValuesProducer;
import org.apache.lucene.index.BinaryDocValues;
import org.apache.lucene.index.DocValues;
import org.apache.lucene.index.FieldInfo;
import org.apache.lucene.index.NumericDocValues;
import org.apache.lucene.index.SortedDocValues;
import org.apache.lucene.index.SortedNumericDocValues;
import org.apache.lucene.index.SortedSetDocValues;
import org.apache.lucene.util.Accountable;
import org.apache.lucene.util.Bits;
import org.apache.lucene.util.BytesRef;
import org.apache.lucene.util.FixedBitSet;
import org.jspecify.annotations.Nullable;

/**
 * The doc values of a source segment as Lucene 5's {@link DocValuesProducer}, which reads them by
 * document number: a field is read from its cursor into memory once, the last field asked for kept,
 * with the documents that have a value.
 */
final class BridgeDocValues extends DocValuesProducer {

    private static final long[] NONE = new long[0];

    private final SegmentSource source;
    private final WriteTracker tracker;
    private @Nullable String field;
    private @Nullable Loaded loaded;

    BridgeDocValues(SegmentSource source, WriteTracker tracker) {
        this.source = source;
        this.tracker = tracker;
    }

    /** A field's values in memory, by document, with its dictionary for the sorted types. */
    private record Loaded(
            FixedBitSet docs, long[] numbers, byte[][] binaries, long[][] multi, List<byte[]> dictionary) {}

    private Loaded load(FieldInfo info) throws IOException {
        if (info.name.equals(field) && loaded != null) {
            return loaded;
        }
        tracker.enter(Writer.Phase.DOC_VALUES);
        int maxDoc = source.maxDoc();
        FixedBitSet docs = new FixedBitSet(maxDoc);
        long[] numbers = NONE;
        byte[][] binaries = new byte[0][];
        long[][] multi = new long[0][];
        List<byte[]> dictionary = List.of();
        switch (info.getDocValuesType()) {
            case NUMERIC -> {
                numbers = new long[maxDoc];
                SegmentSource.NumericCursor values = source.numericDocValues(info.name);
                if (values != null) {
                    for (int doc = values.nextDoc(); doc != SegmentSource.NO_MORE_DOCS; doc = values.nextDoc()) {
                        docs.set(doc);
                        numbers[doc] = values.longValue();
                        tracker.step(Writer.Phase.DOC_VALUES);
                    }
                }
            }
            case BINARY -> {
                binaries = new byte[maxDoc][];
                SegmentSource.BinaryCursor values = source.binaryDocValues(info.name);
                if (values != null) {
                    for (int doc = values.nextDoc(); doc != SegmentSource.NO_MORE_DOCS; doc = values.nextDoc()) {
                        docs.set(doc);
                        binaries[doc] = values.binaryValue();
                        tracker.step(Writer.Phase.DOC_VALUES);
                    }
                }
            }
            case SORTED -> {
                numbers = new long[maxDoc];
                java.util.Arrays.fill(numbers, -1);
                SegmentSource.SortedCursor values = source.sortedDocValues(info.name);
                if (values != null) {
                    List<byte[]> all = new ArrayList<>(values.valueCount());
                    for (int ord = 0; ord < values.valueCount(); ord++) {
                        all.add(values.lookupOrd(ord));
                    }
                    dictionary = all;
                    for (int doc = values.nextDoc(); doc != SegmentSource.NO_MORE_DOCS; doc = values.nextDoc()) {
                        docs.set(doc);
                        numbers[doc] = values.ordValue();
                        tracker.step(Writer.Phase.DOC_VALUES);
                    }
                }
            }
            case SORTED_SET -> {
                multi = new long[maxDoc][];
                SegmentSource.SortedSetCursor values = source.sortedSetDocValues(info.name);
                if (values != null) {
                    List<byte[]> all = new ArrayList<>();
                    for (long ord = 0; ord < values.valueCount(); ord++) {
                        all.add(values.lookupOrd(ord));
                    }
                    dictionary = all;
                    for (int doc = values.nextDoc(); doc != SegmentSource.NO_MORE_DOCS; doc = values.nextDoc()) {
                        docs.set(doc);
                        multi[doc] = values.ords();
                        tracker.step(Writer.Phase.DOC_VALUES);
                    }
                }
            }
            case SORTED_NUMERIC -> {
                multi = new long[maxDoc][];
                SegmentSource.SortedNumericCursor values = source.sortedNumericDocValues(info.name);
                if (values != null) {
                    for (int doc = values.nextDoc(); doc != SegmentSource.NO_MORE_DOCS; doc = values.nextDoc()) {
                        docs.set(doc);
                        multi[doc] = values.values();
                        tracker.step(Writer.Phase.DOC_VALUES);
                    }
                }
            }
            case NONE -> {
                // No doc values.
            }
        }
        field = info.name;
        loaded = new Loaded(docs, numbers, binaries, multi, dictionary);
        return loaded;
    }

    @Override
    public NumericDocValues getNumeric(FieldInfo info) throws IOException {
        long[] numbers = load(info).numbers();
        if (numbers.length == 0) {
            return DocValues.emptyNumeric();
        }
        return new NumericDocValues() {
            @Override
            public long get(int docID) {
                return numbers[docID];
            }
        };
    }

    @Override
    public BinaryDocValues getBinary(FieldInfo info) throws IOException {
        byte[][] binaries = load(info).binaries();
        return new BinaryDocValues() {
            @Override
            public BytesRef get(int docID) {
                byte[] value = docID < binaries.length ? binaries[docID] : null;
                return value == null ? new BytesRef() : new BytesRef(value);
            }
        };
    }

    @Override
    public SortedDocValues getSorted(FieldInfo info) throws IOException {
        Loaded field = load(info);
        if (field.numbers().length == 0) {
            return DocValues.emptySorted();
        }
        return new SortedDocValues() {
            @Override
            public int getOrd(int docID) {
                return (int) field.numbers()[docID];
            }

            @Override
            public BytesRef lookupOrd(int ord) {
                return new BytesRef(field.dictionary().get(ord));
            }

            @Override
            public int getValueCount() {
                return field.dictionary().size();
            }
        };
    }

    @Override
    public SortedNumericDocValues getSortedNumeric(FieldInfo info) throws IOException {
        long[][] multi = load(info).multi();
        return new SortedNumericDocValues() {
            private long[] values = NONE;

            @Override
            public void setDocument(int doc) {
                long[] at = doc < multi.length ? multi[doc] : null;
                values = at == null ? NONE : at;
            }

            @Override
            public long valueAt(int index) {
                return values[index];
            }

            @Override
            public int count() {
                return values.length;
            }
        };
    }

    @Override
    public SortedSetDocValues getSortedSet(FieldInfo info) throws IOException {
        Loaded field = load(info);
        return new SortedSetDocValues() {
            private long[] ords = NONE;
            private int next;

            @Override
            public void setDocument(int docID) {
                long[] at = docID < field.multi().length ? field.multi()[docID] : null;
                ords = at == null ? NONE : at;
                next = 0;
            }

            @Override
            public long nextOrd() {
                return next < ords.length ? ords[next++] : NO_MORE_ORDS;
            }

            @Override
            public BytesRef lookupOrd(long ord) {
                return new BytesRef(field.dictionary().get((int) ord));
            }

            @Override
            public long getValueCount() {
                return field.dictionary().size();
            }
        };
    }

    @Override
    public Bits getDocsWithField(FieldInfo info) throws IOException {
        return load(info).docs();
    }

    @Override
    public void checkIntegrity() {
        // The source checked what it read.
    }

    @Override
    public void close() {
        // The source belongs to its index.
    }

    @Override
    public long ramBytesUsed() {
        return 0;
    }

    @Override
    public Collection<Accountable> getChildResources() {
        return List.of();
    }
}
