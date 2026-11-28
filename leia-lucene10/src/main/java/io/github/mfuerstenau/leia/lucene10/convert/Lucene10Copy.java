package io.github.mfuerstenau.leia.lucene10.convert;

import io.github.mfuerstenau.leia.runtime.Copy;
import io.github.mfuerstenau.leia.runtime.Documents;
import io.github.mfuerstenau.leia.runtime.RuntimeIndex;
import io.github.mfuerstenau.leia.runtime.SegmentSource;
import java.io.IOException;
import java.util.ArrayList;
import java.util.LinkedHashMap;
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
import org.apache.lucene.index.KnnVectorValues;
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
import org.apache.lucene.index.VectorEncoding;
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
 * The segments of an index Lucene 10 reads, as the runtime interface's {@link SegmentSource}s (ADR
 * 0134): a thin layer over each {@link LeafReader}. It runs on the Lucene of a server of {@code
 * --server} too (ADR 0090), so it keeps to what Lucene 10.0 has.
 */
public final class Lucene10Copy implements Copy {

    private final IndexReader reader;

    public Lucene10Copy(IndexReader reader) {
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

    private static final class Segment implements SegmentSource {
        private final LeafReader leaf;
        private final @Nullable SegmentReader segment;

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
            // Soft-deleted documents are live, and the soft-deletes field goes with them.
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
                            RuntimeIndex.VectorEncoding.valueOf(
                                    info.getVectorEncoding().name()),
                            RuntimeIndex.VectorSimilarity.valueOf(
                                    info.getVectorSimilarityFunction().name()));
            return new FieldSpec(
                    info.name,
                    info.number,
                    RuntimeIndex.IndexOptions.valueOf(info.getIndexOptions().name()),
                    info.hasNorms(),
                    info.hasPayloads(),
                    info.hasTermVectors(),
                    RuntimeIndex.DocValuesType.valueOf(info.getDocValuesType().name()),
                    info.getPointDimensionCount(),
                    info.getPointIndexDimensionCount(),
                    info.getPointNumBytes(),
                    vectors,
                    info.isSoftDeletesField(),
                    info.isParentField());
        }

        @Override
        public List<SortSpec> indexSort() {
            Sort sort = leaf.getMetaData().sort();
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
                            switch (set.getSelector()) {
                                case MIN -> Selector.MIN;
                                case MAX -> Selector.MAX;
                                case MIDDLE_MIN -> Selector.MIDDLE_MIN;
                                case MIDDLE_MAX -> Selector.MIDDLE_MAX;
                            },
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
                    long[] ords = new long[values.docValueCount()];
                    for (int i = 0; i < ords.length; i++) {
                        ords[i] = values.nextOrd();
                    }
                    return ords;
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
                        throw new java.io.UncheckedIOException(e);
                    }
                }

                @Override
                public byte[] maxPackedValue() {
                    try {
                        return values.getMaxPackedValue().clone();
                    } catch (IOException e) {
                        throw new java.io.UncheckedIOException(e);
                    }
                }

                @Override
                public void visit(PointVisitor visitor) throws IOException {
                    values.getPointTree().visitDocValues(new PointValues.IntersectVisitor() {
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
                    });
                }
            };
        }

        @Override
        public @Nullable VectorCursor vectors(String field) throws IOException {
            FieldInfo info = leaf.getFieldInfos().fieldInfo(field);
            if (info == null || info.getVectorDimension() == 0) {
                return null;
            }
            if (info.getVectorEncoding() == VectorEncoding.BYTE) {
                ByteVectorValues values = leaf.getByteVectorValues(field);
                return values == null
                        ? null
                        : vectors(
                                values,
                                ord -> new RuntimeIndex.Vector.Bytes(
                                        values.vectorValue(ord).clone()));
            }
            FloatVectorValues values = leaf.getFloatVectorValues(field);
            return values == null
                    ? null
                    : vectors(
                            values,
                            ord -> new RuntimeIndex.Vector.Floats(
                                    values.vectorValue(ord).clone()));
        }

        @FunctionalInterface
        private interface VectorAt {
            RuntimeIndex.Vector at(int ord) throws IOException;
        }

        private static VectorCursor vectors(KnnVectorValues values, VectorAt at) {
            KnnVectorValues.DocIndexIterator it = values.iterator();
            return new VectorCursor() {
                @Override
                public int nextDoc() throws IOException {
                    return doc(it.nextDoc());
                }

                @Override
                public int size() {
                    return values.size();
                }

                @Override
                public RuntimeIndex.Vector vectorValue() throws IOException {
                    return at.at(it.index());
                }
            };
        }

        @Override
        public void storedFields(int doc, BiConsumer<String, RuntimeIndex.StoredValue> sink) throws IOException {
            leaf.storedFields().document(doc, new StoredFieldVisitor() {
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
            Fields vectors = leaf.termVectors().get(doc);
            if (vectors == null) {
                return List.of();
            }
            Map<String, TermVectorField> fields = new LinkedHashMap<>();
            for (String field : vectors) {
                Terms terms = vectors.terms(field);
                if (terms != null) {
                    fields.put(field, termVector(field, terms));
                }
            }
            return List.copyOf(fields.values());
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

        private static int doc(int doc) {
            return doc == DocIdSetIterator.NO_MORE_DOCS ? NO_MORE_DOCS : doc;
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
            int doc = postings.nextDoc();
            return doc == DocIdSetIterator.NO_MORE_DOCS ? SegmentSource.NO_MORE_DOCS : doc;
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
