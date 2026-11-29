package io.github.mfuerstenau.leia.lucene5;

import io.github.mfuerstenau.leia.runtime.Copy;
import io.github.mfuerstenau.leia.runtime.Documents;
import io.github.mfuerstenau.leia.runtime.RuntimeIndex;
import io.github.mfuerstenau.leia.runtime.SegmentSource;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.function.BiConsumer;
import org.apache.lucene.index.BinaryDocValues;
import org.apache.lucene.index.FieldInfo;
import org.apache.lucene.index.Fields;
import org.apache.lucene.index.FilterLeafReader;
import org.apache.lucene.index.IndexReader;
import org.apache.lucene.index.LeafReader;
import org.apache.lucene.index.NumericDocValues;
import org.apache.lucene.index.PostingsEnum;
import org.apache.lucene.index.SegmentReader;
import org.apache.lucene.index.SortedDocValues;
import org.apache.lucene.index.SortedNumericDocValues;
import org.apache.lucene.index.SortedSetDocValues;
import org.apache.lucene.index.StoredFieldVisitor;
import org.apache.lucene.index.Terms;
import org.apache.lucene.index.TermsEnum;
import org.apache.lucene.search.DocIdSetIterator;
import org.apache.lucene.util.Bits;
import org.apache.lucene.util.BytesRef;
import org.jspecify.annotations.Nullable;

/**
 * The segments of an index Lucene 5 reads, those of Lucene 4.x and 5.x, as the runtime interface's
 * {@link SegmentSource}s (ADR 0134). Lucene 5's doc values and norms are read by document, so a
 * cursor goes through the documents and gives those with a value: for doc values those the field's
 * {@code getDocsWithField} has, for norms those whose norm isn't 0, which is what a document without
 * the field has. Lucene 5 has no points, vectors, soft deletes nor index sort of its own.
 */
final class Lucene5Copy implements Copy {

    private final IndexReader reader;

    Lucene5Copy(IndexReader reader) {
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

    /** The documents of a segment that have a value, by document. */
    @FunctionalInterface
    private interface HasValue {
        boolean has(int doc) throws IOException;
    }

    /** Goes through the documents of {@code maxDoc} that {@code has} a value. */
    private static final class ByDocument {
        private final int maxDoc;
        private final HasValue has;
        private int doc = -1;

        ByDocument(int maxDoc, HasValue has) {
            this.maxDoc = maxDoc;
            this.has = has;
        }

        int nextDoc() throws IOException {
            for (doc++; doc < maxDoc; doc++) {
                if (has.has(doc)) {
                    return doc;
                }
            }
            doc = maxDoc;
            return SegmentSource.NO_MORE_DOCS;
        }

        int doc() {
            return doc;
        }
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
            return segment == null || segment.getSegmentInfo().info.getVersion() == null
                    ? "?"
                    : segment.getSegmentInfo().info.getVersion().toString();
        }

        @Override
        public int maxDoc() {
            return leaf.maxDoc();
        }

        @Override
        public int[] deletedDocs() {
            Bits live = leaf.getLiveDocs();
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
                fields.add(new FieldSpec(
                        info.name,
                        info.number,
                        RuntimeIndex.IndexOptions.valueOf(info.getIndexOptions().name()),
                        info.hasNorms(),
                        info.hasPayloads(),
                        info.hasVectors(),
                        RuntimeIndex.DocValuesType.valueOf(
                                info.getDocValuesType().name())));
            }
            return List.copyOf(fields);
        }

        @Override
        public List<SortSpec> indexSort() {
            // A segment that misc's SortingMergePolicy sorted says so only in its diagnostics: the
            // copy keeps its order without an index sort.
            return List.of();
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
            long sumTotalTermFreq = terms.hasFreqs() ? terms.getSumTotalTermFreq() : sumDocFreq;
            if (terms.getDocCount() < 0 || sumDocFreq < 0 || sumTotalTermFreq < 0) {
                // Not recorded, as by Lucene 3.x's codec: the writer counts them.
                return null;
            }
            return new RuntimeIndex.TermStats(terms.getDocCount(), sumDocFreq, sumTotalTermFreq);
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
                    long total = it.totalTermFreq();
                    return total < 0 ? it.docFreq() : total;
                }

                @Override
                public PostingsCursor postings() throws IOException {
                    return new Postings(it.postings(null, flags));
                }
            };
        }

        @Override
        public @Nullable NumericCursor norms(String field) throws IOException {
            NumericDocValues norms = leaf.getNormValues(field);
            return norms == null ? null : numbers(norms, doc -> norms.get(doc) != 0);
        }

        @Override
        public @Nullable NumericCursor numericDocValues(String field) throws IOException {
            NumericDocValues values = leaf.getNumericDocValues(field);
            if (values == null) {
                return null;
            }
            Bits with = leaf.getDocsWithField(field);
            return numbers(values, with::get);
        }

        private NumericCursor numbers(NumericDocValues values, HasValue has) {
            ByDocument docs = new ByDocument(leaf.maxDoc(), has);
            return new NumericCursor() {
                @Override
                public int nextDoc() throws IOException {
                    return docs.nextDoc();
                }

                @Override
                public long longValue() {
                    return values.get(docs.doc());
                }
            };
        }

        @Override
        public @Nullable BinaryCursor binaryDocValues(String field) throws IOException {
            BinaryDocValues values = leaf.getBinaryDocValues(field);
            if (values == null) {
                return null;
            }
            Bits with = leaf.getDocsWithField(field);
            ByDocument docs = new ByDocument(leaf.maxDoc(), with::get);
            return new BinaryCursor() {
                @Override
                public int nextDoc() throws IOException {
                    return docs.nextDoc();
                }

                @Override
                public byte[] binaryValue() {
                    return BytesRef.deepCopyOf(values.get(docs.doc())).bytes;
                }
            };
        }

        @Override
        public @Nullable SortedCursor sortedDocValues(String field) throws IOException {
            SortedDocValues values = leaf.getSortedDocValues(field);
            if (values == null) {
                return null;
            }
            ByDocument docs = new ByDocument(leaf.maxDoc(), doc -> values.getOrd(doc) >= 0);
            return new SortedCursor() {
                @Override
                public int nextDoc() throws IOException {
                    return docs.nextDoc();
                }

                @Override
                public int ordValue() {
                    return values.getOrd(docs.doc());
                }

                @Override
                public int valueCount() {
                    return values.getValueCount();
                }

                @Override
                public byte[] lookupOrd(int ord) {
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
            List<Long> ords = new ArrayList<>();
            ByDocument docs = new ByDocument(leaf.maxDoc(), doc -> {
                ords.clear();
                values.setDocument(doc);
                for (long ord = values.nextOrd(); ord != SortedSetDocValues.NO_MORE_ORDS; ord = values.nextOrd()) {
                    ords.add(ord);
                }
                return !ords.isEmpty();
            });
            return new SortedSetCursor() {
                @Override
                public int nextDoc() throws IOException {
                    return docs.nextDoc();
                }

                @Override
                public long[] ords() {
                    return ords.stream().mapToLong(Long::longValue).toArray();
                }

                @Override
                public long valueCount() {
                    return values.getValueCount();
                }

                @Override
                public byte[] lookupOrd(long ord) {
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
            ByDocument docs = new ByDocument(leaf.maxDoc(), doc -> {
                values.setDocument(doc);
                return values.count() > 0;
            });
            return new SortedNumericCursor() {
                @Override
                public int nextDoc() throws IOException {
                    return docs.nextDoc();
                }

                @Override
                public long[] values() {
                    long[] all = new long[values.count()];
                    for (int i = 0; i < all.length; i++) {
                        all[i] = values.valueAt(i);
                    }
                    return all;
                }
            };
        }

        @Override
        public @Nullable PointsSource points(String field) {
            // Lucene 5 has no points: its numeric fields are trie terms.
            return null;
        }

        @Override
        public @Nullable VectorCursor vectors(String field) {
            return null;
        }

        @Override
        public void storedFields(int doc, BiConsumer<String, RuntimeIndex.StoredValue> sink) throws IOException {
            leaf.document(doc, new StoredFieldVisitor() {
                @Override
                public Status needsField(FieldInfo fieldInfo) {
                    return Status.YES;
                }

                @Override
                public void binaryField(FieldInfo fieldInfo, byte[] value) {
                    sink.accept(fieldInfo.name, new RuntimeIndex.StoredValue.Binary(value.clone()));
                }

                @Override
                public void stringField(FieldInfo fieldInfo, byte[] value) {
                    sink.accept(
                            fieldInfo.name,
                            new RuntimeIndex.StoredValue.Text(new String(value, StandardCharsets.UTF_8)));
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
            Fields vectors = leaf.getTermVectors(doc);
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
