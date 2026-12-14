package io.github.mfuerstenau.leia.lucene10.convert;

import io.github.mfuerstenau.leia.runtime.SegmentSource;
import io.github.mfuerstenau.leia.runtime.Writer;
import io.github.mfuerstenau.leia.runtime.support.CursorDocs;
import io.github.mfuerstenau.leia.runtime.support.WriteTracker;
import java.io.IOException;
import org.apache.lucene.codecs.DocValuesProducer;
import org.apache.lucene.index.BinaryDocValues;
import org.apache.lucene.index.DocValues;
import org.apache.lucene.index.DocValuesSkipper;
import org.apache.lucene.index.FieldInfo;
import org.apache.lucene.index.NumericDocValues;
import org.apache.lucene.index.SortedDocValues;
import org.apache.lucene.index.SortedNumericDocValues;
import org.apache.lucene.index.SortedSetDocValues;
import org.apache.lucene.util.BytesRef;
import org.apache.lucene.util.IOSupplier;
import org.jspecify.annotations.Nullable;

/**
 * The doc values of a source segment as Lucene 10's {@link DocValuesProducer}. Each call reads the
 * field anew, as the doc values writer, which goes over a field more than once, expects. There is
 * no skip index: the new codec writes one only for a field whose {@link FieldInfo} asks for it.
 */
final class BridgeDocValues extends DocValuesProducer {

    private final SegmentSource source;
    private final WriteTracker tracker;

    BridgeDocValues(SegmentSource source, WriteTracker tracker) {
        this.source = source;
        this.tracker = tracker;
    }

    /** The cursor {@code open} gives, or empty without one. */
    private static <C extends SegmentSource.DocCursor> @Nullable CursorDocs<C> docs(IOSupplier<@Nullable C> open)
            throws IOException {
        if (open.get() == null) {
            return null;
        }
        return new CursorDocs<>(() -> {
            C cursor = open.get();
            if (cursor == null) {
                throw new IllegalStateException("the doc values went away");
            }
            return cursor;
        });
    }

    @Override
    public NumericDocValues getNumeric(FieldInfo info) throws IOException {
        CursorDocs<SegmentSource.NumericCursor> docs = docs(() -> source.numericDocValues(info.name));
        if (docs == null) {
            return DocValues.emptyNumeric();
        }
        return new NumericDocValues() {
            @Override
            public long longValue() throws IOException {
                return docs.cursor().longValue();
            }

            @Override
            public boolean advanceExact(int target) throws IOException {
                return docs.advanceExact(target);
            }

            @Override
            public int docID() {
                return docs.docID();
            }

            @Override
            public int nextDoc() throws IOException {
                tracker.step(Writer.Phase.DOC_VALUES);
                return docs.nextDoc();
            }

            @Override
            public int advance(int target) throws IOException {
                return docs.advance(target);
            }

            @Override
            public long cost() {
                return source.maxDoc();
            }
        };
    }

    @Override
    public BinaryDocValues getBinary(FieldInfo info) throws IOException {
        CursorDocs<SegmentSource.BinaryCursor> docs = docs(() -> source.binaryDocValues(info.name));
        if (docs == null) {
            return DocValues.emptyBinary();
        }
        return new BinaryDocValues() {
            @Override
            public BytesRef binaryValue() throws IOException {
                return new BytesRef(docs.cursor().binaryValue());
            }

            @Override
            public boolean advanceExact(int target) throws IOException {
                return docs.advanceExact(target);
            }

            @Override
            public int docID() {
                return docs.docID();
            }

            @Override
            public int nextDoc() throws IOException {
                tracker.step(Writer.Phase.DOC_VALUES);
                return docs.nextDoc();
            }

            @Override
            public int advance(int target) throws IOException {
                return docs.advance(target);
            }

            @Override
            public long cost() {
                return source.maxDoc();
            }
        };
    }

    @Override
    public SortedDocValues getSorted(FieldInfo info) throws IOException {
        CursorDocs<SegmentSource.SortedCursor> docs = docs(() -> source.sortedDocValues(info.name));
        if (docs == null) {
            return DocValues.emptySorted();
        }
        return new SortedDocValues() {
            @Override
            public int ordValue() throws IOException {
                return docs.cursor().ordValue();
            }

            @Override
            public BytesRef lookupOrd(int ord) throws IOException {
                return new BytesRef(docs.cursor().lookupOrd(ord));
            }

            @Override
            public int getValueCount() {
                return docs.cursor().valueCount();
            }

            @Override
            public boolean advanceExact(int target) throws IOException {
                return docs.advanceExact(target);
            }

            @Override
            public int docID() {
                return docs.docID();
            }

            @Override
            public int nextDoc() throws IOException {
                tracker.step(Writer.Phase.DOC_VALUES);
                return docs.nextDoc();
            }

            @Override
            public int advance(int target) throws IOException {
                return docs.advance(target);
            }

            @Override
            public long cost() {
                return source.maxDoc();
            }
        };
    }

    @Override
    public SortedNumericDocValues getSortedNumeric(FieldInfo info) throws IOException {
        CursorDocs<SegmentSource.SortedNumericCursor> docs = docs(() -> source.sortedNumericDocValues(info.name));
        if (docs == null) {
            return DocValues.emptySortedNumeric();
        }
        return new SortedNumericDocValues() {
            private long[] values = new long[0];
            private int next;
            private int valuesOf = -1;

            private long[] values() throws IOException {
                if (valuesOf != docs.docID()) {
                    values = docs.cursor().values();
                    valuesOf = docs.docID();
                    next = 0;
                }
                return values;
            }

            @Override
            public long nextValue() throws IOException {
                return values()[next++];
            }

            @Override
            public int docValueCount() {
                try {
                    return values().length;
                } catch (IOException e) {
                    throw new java.io.UncheckedIOException(e);
                }
            }

            @Override
            public boolean advanceExact(int target) throws IOException {
                return docs.advanceExact(target);
            }

            @Override
            public int docID() {
                return docs.docID();
            }

            @Override
            public int nextDoc() throws IOException {
                tracker.step(Writer.Phase.DOC_VALUES);
                return docs.nextDoc();
            }

            @Override
            public int advance(int target) throws IOException {
                return docs.advance(target);
            }

            @Override
            public long cost() {
                return source.maxDoc();
            }
        };
    }

    @Override
    public SortedSetDocValues getSortedSet(FieldInfo info) throws IOException {
        CursorDocs<SegmentSource.SortedSetCursor> docs = docs(() -> source.sortedSetDocValues(info.name));
        if (docs == null) {
            return DocValues.emptySortedSet();
        }
        return new SortedSetDocValues() {
            private long[] ords = new long[0];
            private int next;
            private int ordsOf = -1;

            private long[] ords() throws IOException {
                if (ordsOf != docs.docID()) {
                    ords = docs.cursor().ords();
                    ordsOf = docs.docID();
                    next = 0;
                }
                return ords;
            }

            @Override
            public long nextOrd() throws IOException {
                return ords()[next++];
            }

            @Override
            public int docValueCount() {
                try {
                    return ords().length;
                } catch (IOException e) {
                    throw new java.io.UncheckedIOException(e);
                }
            }

            @Override
            public BytesRef lookupOrd(long ord) throws IOException {
                return new BytesRef(docs.cursor().lookupOrd(ord));
            }

            @Override
            public long getValueCount() {
                return docs.cursor().valueCount();
            }

            @Override
            public boolean advanceExact(int target) throws IOException {
                return docs.advanceExact(target);
            }

            @Override
            public int docID() {
                return docs.docID();
            }

            @Override
            public int nextDoc() throws IOException {
                tracker.step(Writer.Phase.DOC_VALUES);
                return docs.nextDoc();
            }

            @Override
            public int advance(int target) throws IOException {
                return docs.advance(target);
            }

            @Override
            public long cost() {
                return source.maxDoc();
            }
        };
    }

    @Override
    public @Nullable DocValuesSkipper getSkipper(FieldInfo info) {
        return null;
    }

    @Override
    public void checkIntegrity() {
        // The source checked what it read.
    }

    @Override
    public void close() {
        // The source belongs to its index.
    }
}
