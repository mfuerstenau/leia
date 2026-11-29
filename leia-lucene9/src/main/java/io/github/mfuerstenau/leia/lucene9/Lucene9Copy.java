package io.github.mfuerstenau.leia.lucene9;

import io.github.mfuerstenau.leia.runtime.Copy;
import io.github.mfuerstenau.leia.runtime.Documents;
import io.github.mfuerstenau.leia.runtime.RuntimeIndex;
import io.github.mfuerstenau.leia.runtime.SegmentSource;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.function.BiConsumer;
import org.apache.lucene.index.BinaryDocValues;
import org.apache.lucene.index.ByteVectorValues;
import org.apache.lucene.index.FieldInfo;
import org.apache.lucene.index.Fields;
import org.apache.lucene.index.FilterLeafReader;
import org.apache.lucene.index.FloatVectorValues;
import org.apache.lucene.index.IndexReader;
import org.apache.lucene.index.LeafReader;
import org.apache.lucene.index.NumericDocValues;
import org.apache.lucene.index.PointValues;
import org.apache.lucene.index.PostingsEnum;
import org.apache.lucene.index.SegmentReader;
import org.apache.lucene.index.SortedDocValues;
import org.apache.lucene.index.SortedNumericDocValues;
import org.apache.lucene.index.SortedSetDocValues;
import org.apache.lucene.index.StoredFieldVisitor;
import org.apache.lucene.index.Terms;
import org.apache.lucene.index.TermsEnum;
import org.apache.lucene.search.DocIdSetIterator;
import org.apache.lucene.search.Sort;
import org.apache.lucene.search.SortField;
import org.apache.lucene.search.SortedNumericSelector;
import org.apache.lucene.search.SortedNumericSortField;
import org.apache.lucene.search.SortedSetSortField;
import org.apache.lucene.util.Bits;
import org.apache.lucene.util.BytesRef;
import org.jspecify.annotations.Nullable;

/**
 * The segments of an index Lucene 9 reads, as the runtime interface's {@link SegmentSource}s (ADR
 * 0134): a thin layer over each {@link LeafReader}. It runs on a server's Lucene from 9.0 on (ADR
 * 0090, ADR 0091), so what 9.0 lacks goes through {@link Lucene9Api}: the stored fields of 9.5, the
 * value count of a sorted set, the point tree, the vectors of 9.5 and the parent field of 9.11.
 */
final class Lucene9Copy implements Copy {

    private final IndexReader reader;

    Lucene9Copy(IndexReader reader) {
        this.reader = reader;
    }

    @Override
    public int segments() {
        return reader.leaves().size();
    }

    @Override
    public SegmentSource segment(int segment) {
        return new Segment(reader.leaves().get(segment).reader());
    }

    private static int doc(int doc) {
        return doc == DocIdSetIterator.NO_MORE_DOCS ? SegmentSource.NO_MORE_DOCS : doc;
    }

    private static final class Segment implements SegmentSource {
        private final LeafReader leaf;
        private final @Nullable SegmentReader segment;
        private Lucene9Stored.@Nullable Reader stored;

        Segment(LeafReader leaf) {
            this.leaf = leaf;
            this.segment = FilterLeafReader.unwrap(leaf) instanceof SegmentReader reader ? reader : null;
        }

        @Override
        public String name() {
            return segment == null ? "?" : segment.getSegmentName();
        }

        @Override
        public String luceneVersion() {
            return segment == null
                    ? "?"
                    : segment.getSegmentInfo().info.getVersion().toString();
        }

        @Override
        public int maxDoc() {
            return leaf.maxDoc();
        }

        @Override
        public int[] deletedDocs() {
            Bits live = segment != null ? segment.getHardLiveDocs() : leaf.getLiveDocs();
            if (live == null) {
                return new int[0];
            }
            List<Integer> deleted = new ArrayList<>();
            for (int doc = 0; doc < live.length(); doc++) {
                if (!live.get(doc)) {
                    deleted.add(doc);
                }
            }
            return deleted.stream().mapToInt(Integer::intValue).toArray();
        }

        @Override
        public List<FieldSpec> fields() {
            List<FieldSpec> fields = new ArrayList<>();
            for (FieldInfo info : leaf.getFieldInfos()) {
                fields.add(fieldSpec(info));
            }
            return List.copyOf(fields);
        }

        private static FieldSpec fieldSpec(FieldInfo info) {
            RuntimeIndex.VectorFormat vectors = info.getVectorDimension() == 0
                    ? null
                    : new RuntimeIndex.VectorFormat(
                            info.getVectorDimension(),
                            Lucene9Api.VECTOR_ENCODING
                                    ? Lucene9VectorEncoding.of(info)
                                    : RuntimeIndex.VectorEncoding.FLOAT32,
                            RuntimeIndex.VectorSimilarity.valueOf(
                                    info.getVectorSimilarityFunction().name()));
            return new FieldSpec(
                    info.name,
                    info.number,
                    RuntimeIndex.IndexOptions.valueOf(info.getIndexOptions().name()),
                    info.hasNorms(),
                    info.hasPayloads(),
                    info.hasVectors(),
                    RuntimeIndex.DocValuesType.valueOf(info.getDocValuesType().name()),
                    info.getPointDimensionCount(),
                    info.getPointIndexDimensionCount(),
                    info.getPointNumBytes(),
                    vectors,
                    info.isSoftDeletesField(),
                    Lucene9Api.PARENT_FIELD && info.isParentField());
        }

        @Override
        public List<SortSpec> indexSort() {
            Sort sort = leaf.getMetaData().getSort();
            if (sort == null) {
                return List.of();
            }
            List<SortSpec> specs = new ArrayList<>();
            for (SortField field : sort.getSort()) {
                specs.add(sortSpec(field));
            }
            return List.copyOf(specs);
        }

        private static SortSpec sortSpec(SortField field) {
            Object missing = field.getMissingValue();
            return switch (field) {
                case SortedSetSortField set ->
                    new SortSpec(
                            set.getField(),
                            SortType.STRING,
                            set.getReverse(),
                            Selector.valueOf(set.getSelector().name()),
                            null,
                            SortField.STRING_LAST.equals(missing));
                case SortedNumericSortField numeric ->
                    new SortSpec(
                            numeric.getField(),
                            sortType(numeric.getNumericType()),
                            numeric.getReverse(),
                            numeric.getSelector() == SortedNumericSelector.Type.MAX ? Selector.MAX : Selector.MIN,
                            missing instanceof Number number ? number : null,
                            false);
                default ->
                    new SortSpec(
                            field.getField(),
                            sortType(field.getType()),
                            field.getReverse(),
                            Selector.NONE,
                            missing instanceof Number number ? number : null,
                            SortField.STRING_LAST.equals(missing));
            };
        }

        private static SortType sortType(SortField.Type type) {
            return switch (type) {
                case STRING -> SortType.STRING;
                case INT -> SortType.INT;
                case LONG -> SortType.LONG;
                case FLOAT -> SortType.FLOAT;
                case DOUBLE -> SortType.DOUBLE;
                default -> throw new IllegalStateException("an index sort on " + type + " can't be carried over");
            };
        }

        @Override
        public Map<String, String> diagnostics() {
            return segment == null
                    ? Map.of()
                    : Map.copyOf(segment.getSegmentInfo().info.getDiagnostics());
        }

        @Override
        public RuntimeIndex.@Nullable TermStats termStats(String field) throws IOException {
            Terms terms = leaf.terms(field);
            if (terms == null) {
                return null;
            }
            long sumDocFreq = terms.getSumDocFreq();
            return new RuntimeIndex.TermStats(
                    terms.getDocCount(), sumDocFreq, terms.hasFreqs() ? terms.getSumTotalTermFreq() : sumDocFreq);
        }

        @Override
        public @Nullable TermsCursor terms(String field) throws IOException {
            Terms terms = leaf.terms(field);
            if (terms == null) {
                return null;
            }
            TermsEnum it = terms.iterator();
            int flags =
                    terms.hasPositions() ? PostingsEnum.ALL : terms.hasFreqs() ? PostingsEnum.FREQS : PostingsEnum.NONE;
            return new TermsCursor() {
                @Override
                public byte @Nullable [] next() throws IOException {
                    BytesRef term = it.next();
                    return term == null ? null : BytesRef.deepCopyOf(term).bytes;
                }

                @Override
                public int docFreq() throws IOException {
                    return it.docFreq();
                }

                @Override
                public long totalTermFreq() throws IOException {
                    return it.totalTermFreq();
                }

                @Override
                public PostingsCursor postings() throws IOException {
                    return new Postings(it.postings(null, flags));
                }
            };
        }

        @Override
        public @Nullable NumericCursor norms(String field) throws IOException {
            return numbers(leaf.getNormValues(field));
        }

        @Override
        public @Nullable NumericCursor numericDocValues(String field) throws IOException {
            return numbers(leaf.getNumericDocValues(field));
        }

        private static @Nullable NumericCursor numbers(@Nullable NumericDocValues values) {
            if (values == null) {
                return null;
            }
            return new NumericCursor() {
                @Override
                public int nextDoc() throws IOException {
                    return doc(values.nextDoc());
                }

                @Override
                public long longValue() throws IOException {
                    return values.longValue();
                }
            };
        }

        @Override
        public @Nullable BinaryCursor binaryDocValues(String field) throws IOException {
            BinaryDocValues values = leaf.getBinaryDocValues(field);
            if (values == null) {
                return null;
            }
            return new BinaryCursor() {
                @Override
                public int nextDoc() throws IOException {
                    return doc(values.nextDoc());
                }

                @Override
                public byte[] binaryValue() throws IOException {
                    return BytesRef.deepCopyOf(values.binaryValue()).bytes;
                }
            };
        }

        @Override
        public @Nullable SortedCursor sortedDocValues(String field) throws IOException {
            SortedDocValues values = leaf.getSortedDocValues(field);
            if (values == null) {
                return null;
            }
            return new SortedCursor() {
                @Override
                public int nextDoc() throws IOException {
                    return doc(values.nextDoc());
                }

                @Override
                public int ordValue() throws IOException {
                    return values.ordValue();
                }

                @Override
                public int valueCount() {
                    return values.getValueCount();
                }

                @Override
                public byte[] lookupOrd(int ord) throws IOException {
                    return BytesRef.deepCopyOf(values.lookupOrd(ord)).bytes;
                }
            };
        }

        @Override
        public @Nullable SortedSetCursor sortedSetDocValues(String field) throws IOException {
            SortedSetDocValues values = leaf.getSortedSetDocValues(field);
            if (values == null) {
                return null;
            }
            return new SortedSetCursor() {
                @Override
                public int nextDoc() throws IOException {
                    return doc(values.nextDoc());
                }

                @Override
                public long[] ords() throws IOException {
                    if (Lucene9Api.DOC_VALUE_COUNT) {
                        long[] ords = new long[values.docValueCount()];
                        for (int i = 0; i < ords.length; i++) {
                            ords[i] = values.nextOrd();
                        }
                        return ords;
                    }
                    // Without docValueCount (9.0), the ords end with NO_MORE_ORDS.
                    List<Long> ords = new ArrayList<>();
                    for (long ord = values.nextOrd(); ord != SortedSetDocValues.NO_MORE_ORDS; ord = values.nextOrd()) {
                        ords.add(ord);
                    }
                    return ords.stream().mapToLong(Long::longValue).toArray();
                }

                @Override
                public long valueCount() {
                    return values.getValueCount();
                }

                @Override
                public byte[] lookupOrd(long ord) throws IOException {
                    return BytesRef.deepCopyOf(values.lookupOrd(ord)).bytes;
                }
            };
        }

        @Override
        public @Nullable SortedNumericCursor sortedNumericDocValues(String field) throws IOException {
            SortedNumericDocValues values = leaf.getSortedNumericDocValues(field);
            if (values == null) {
                return null;
            }
            return new SortedNumericCursor() {
                @Override
                public int nextDoc() throws IOException {
                    return doc(values.nextDoc());
                }

                @Override
                public long[] values() throws IOException {
                    long[] all = new long[values.docValueCount()];
                    for (int i = 0; i < all.length; i++) {
                        all[i] = values.nextValue();
                    }
                    return all;
                }
            };
        }

        @Override
        public @Nullable PointsSource points(String field) throws IOException {
            PointValues values = leaf.getPointValues(field);
            if (values == null) {
                return null;
            }
            return new PointsSource() {
                @Override
                public long size() {
                    return values.size();
                }

                @Override
                public int docCount() {
                    return values.getDocCount();
                }

                @Override
                public byte[] minPackedValue() {
                    try {
                        return values.getMinPackedValue().clone();
                    } catch (IOException e) {
                        throw new UncheckedIOException(e);
                    }
                }

                @Override
                public byte[] maxPackedValue() {
                    try {
                        return values.getMaxPackedValue().clone();
                    } catch (IOException e) {
                        throw new UncheckedIOException(e);
                    }
                }

                @Override
                public void visit(PointVisitor visitor) throws IOException {
                    PointValues.IntersectVisitor all = new PointValues.IntersectVisitor() {
                        @Override
                        public void visit(int docID) {
                            throw new IllegalStateException("a point without its value");
                        }

                        @Override
                        public void visit(int docID, byte[] packedValue) throws IOException {
                            visitor.visit(docID, packedValue);
                        }

                        @Override
                        public PointValues.Relation compare(byte[] minPackedValue, byte[] maxPackedValue) {
                            return PointValues.Relation.CELL_CROSSES_QUERY;
                        }
                    };
                    if (Lucene9Api.POINT_TREE) {
                        values.getPointTree().visitDocValues(all);
                    } else {
                        values.intersect(all);
                    }
                }
            };
        }

        @Override
        public @Nullable VectorCursor vectors(String field) throws IOException {
            FieldInfo info = leaf.getFieldInfos().fieldInfo(field);
            if (info == null || info.getVectorDimension() == 0) {
                return null;
            }
            if (!Lucene9Api.KNN) {
                throw new UnsupportedOperationException(
                        "the KNN vectors of " + field + " need Lucene 9.5's vector values to be copied");
            }
            return Vectors95.of(leaf, info);
        }

        @Override
        public void storedFields(int doc, BiConsumer<String, RuntimeIndex.StoredValue> sink) throws IOException {
            if (stored == null) {
                stored = Lucene9Stored.sequential(leaf);
            }
            stored.document(doc, new StoredFieldVisitor() {
                @Override
                public Status needsField(FieldInfo fieldInfo) {
                    return Status.YES;
                }

                @Override
                public void binaryField(FieldInfo fieldInfo, byte[] value) {
                    sink.accept(fieldInfo.name, new RuntimeIndex.StoredValue.Binary(value.clone()));
                }

                @Override
                public void stringField(FieldInfo fieldInfo, String value) {
                    sink.accept(fieldInfo.name, new RuntimeIndex.StoredValue.Text(value));
                }

                @Override
                public void intField(FieldInfo fieldInfo, int value) {
                    sink.accept(fieldInfo.name, new RuntimeIndex.StoredValue.Numeric(value));
                }

                @Override
                public void longField(FieldInfo fieldInfo, long value) {
                    sink.accept(fieldInfo.name, new RuntimeIndex.StoredValue.Numeric(value));
                }

                @Override
                public void floatField(FieldInfo fieldInfo, float value) {
                    sink.accept(fieldInfo.name, new RuntimeIndex.StoredValue.Numeric(value));
                }

                @Override
                public void doubleField(FieldInfo fieldInfo, double value) {
                    sink.accept(fieldInfo.name, new RuntimeIndex.StoredValue.Numeric(value));
                }
            });
        }

        @Override
        public List<TermVectorField> termVectors(int doc) throws IOException {
            Fields vectors = Lucene9Stored.termVectors(leaf, doc);
            if (vectors == null) {
                return List.of();
            }
            List<TermVectorField> fields = new ArrayList<>();
            for (String field : vectors) {
                Terms terms = vectors.terms(field);
                if (terms != null) {
                    fields.add(termVector(field, terms));
                }
            }
            return List.copyOf(fields);
        }

        private static TermVectorField termVector(String field, Terms terms) throws IOException {
            boolean positions = terms.hasPositions();
            boolean offsets = terms.hasOffsets();
            boolean payloads = terms.hasPayloads();
            List<Documents.VectorTerm> all = new ArrayList<>();
            TermsEnum it = terms.iterator();
            PostingsEnum postings = null;
            for (BytesRef term = it.next(); term != null; term = it.next()) {
                postings = it.postings(postings, PostingsEnum.ALL);
                if (postings.nextDoc() == DocIdSetIterator.NO_MORE_DOCS) {
                    continue;
                }
                int freq = postings.freq();
                List<Documents.Position> occurrences = new ArrayList<>();
                if (positions || offsets) {
                    for (int i = 0; i < freq; i++) {
                        int position = postings.nextPosition();
                        BytesRef payload = payloads ? postings.getPayload() : null;
                        occurrences.add(new Documents.Position(
                                positions ? position : null,
                                offsets ? postings.startOffset() : null,
                                offsets ? postings.endOffset() : null,
                                payload == null ? null : BytesRef.deepCopyOf(payload).bytes));
                    }
                }
                all.add(new Documents.VectorTerm(BytesRef.deepCopyOf(term).bytes, freq, List.copyOf(occurrences)));
            }
            return new TermVectorField(field, positions, offsets, payloads, List.copyOf(all));
        }
    }

    /** The vectors of 9.5, iterators of their own: a class that loads only where they exist. */
    private static final class Vectors95 {

        private Vectors95() {}

        static SegmentSource.@Nullable VectorCursor of(LeafReader leaf, FieldInfo info) throws IOException {
            if (Lucene9Api.VECTOR_ENCODING && Lucene9VectorEncoding.of(info) == RuntimeIndex.VectorEncoding.BYTE) {
                ByteVectorValues values = leaf.getByteVectorValues(info.name);
                if (values == null) {
                    return null;
                }
                return cursor(
                        values,
                        values.size(),
                        () -> new RuntimeIndex.Vector.Bytes(values.vectorValue().clone()));
            }
            FloatVectorValues values = leaf.getFloatVectorValues(info.name);
            if (values == null) {
                return null;
            }
            return cursor(
                    values,
                    values.size(),
                    () -> new RuntimeIndex.Vector.Floats(values.vectorValue().clone()));
        }

        @FunctionalInterface
        private interface Current {
            RuntimeIndex.Vector get() throws IOException;
        }

        private static SegmentSource.VectorCursor cursor(DocIdSetIterator docs, int size, Current current) {
            return new SegmentSource.VectorCursor() {
                @Override
                public int nextDoc() throws IOException {
                    return doc(docs.nextDoc());
                }

                @Override
                public int size() {
                    return size;
                }

                @Override
                public RuntimeIndex.Vector vectorValue() throws IOException {
                    return current.get();
                }
            };
        }
    }

    /** A term's postings, as Lucene reads them. */
    private static final class Postings implements SegmentSource.PostingsCursor {
        private final PostingsEnum postings;

        Postings(PostingsEnum postings) {
            this.postings = postings;
        }

        @Override
        public int nextDoc() throws IOException {
            return doc(postings.nextDoc());
        }

        @Override
        public int freq() throws IOException {
            return postings.freq();
        }

        @Override
        public int nextPosition() throws IOException {
            return postings.nextPosition();
        }

        @Override
        public int startOffset() throws IOException {
            return postings.startOffset();
        }

        @Override
        public int endOffset() throws IOException {
            return postings.endOffset();
        }

        @Override
        public byte @Nullable [] payload() throws IOException {
            BytesRef payload = postings.getPayload();
            return payload == null ? null : BytesRef.deepCopyOf(payload).bytes;
        }
    }
}
