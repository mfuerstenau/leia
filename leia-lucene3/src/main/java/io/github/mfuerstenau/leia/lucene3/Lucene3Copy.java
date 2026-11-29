package io.github.mfuerstenau.leia.lucene3;

import io.github.mfuerstenau.leia.runtime.Copy;
import io.github.mfuerstenau.leia.runtime.Documents;
import io.github.mfuerstenau.leia.runtime.RuntimeIndex;
import io.github.mfuerstenau.leia.runtime.SegmentSource;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.PriorityQueue;
import java.util.function.BiConsumer;
import org.apache.lucene.document.Document;
import org.apache.lucene.document.Fieldable;
import org.apache.lucene.index.FieldInfo;
import org.apache.lucene.index.FieldInfos;
import org.apache.lucene.index.IndexReader;
import org.apache.lucene.index.SegmentFiles;
import org.apache.lucene.index.SegmentReader;
import org.apache.lucene.index.Term;
import org.apache.lucene.index.TermDocs;
import org.apache.lucene.index.TermEnum;
import org.apache.lucene.index.TermFreqVector;
import org.apache.lucene.index.TermPositionVector;
import org.apache.lucene.index.TermPositions;
import org.jspecify.annotations.Nullable;

/**
 * The segments of an index of Lucene 2.x or 3.x, as the runtime interface's {@link SegmentSource}s
 * (ADR 0134). Lucene 3 has no doc values, points, vectors nor offsets in its postings, records no
 * term statistics, and keeps its norms as a byte per document. It orders a field's terms by their
 * UTF-16 code units, where Lucene 4 and later order them by their UTF-8 bytes: the two differ only
 * for a term with a character beyond the BMP, a surrogate pair, which the cursor holds back and gives
 * where its UTF-8 bytes belong.
 */
final class Lucene3Copy implements Copy {

    private final List<IndexReader> leaves;

    Lucene3Copy(List<IndexReader> leaves) {
        this.leaves = leaves;
    }

    @Override
    public int segments() {
        return leaves.size();
    }

    @Override
    public SegmentSource segment(int segment) {
        return new Segment(leaves.get(segment));
    }

    private static final class Segment implements SegmentSource {
        private final IndexReader leaf;
        private final FieldInfos infos;

        Segment(IndexReader leaf) {
            this.leaf = leaf;
            this.infos = leaf instanceof SegmentReader segment
                    ? segment.getFieldInfos()
                    : org.apache.lucene.util.ReaderUtil.getMergedFieldInfos(leaf);
        }

        @Override
        public String name() {
            return leaf instanceof SegmentReader segment ? segment.getSegmentName() : "?";
        }

        @Override
        public String luceneVersion() {
            return leaf instanceof SegmentReader segment ? SegmentFiles.version(segment) : "?";
        }

        @Override
        public int maxDoc() {
            return leaf.maxDoc();
        }

        @Override
        public int[] deletedDocs() {
            List<Integer> deleted = new ArrayList<>();
            for (int doc = 0; doc < leaf.maxDoc(); doc++) {
                if (leaf.isDeleted(doc)) {
                    deleted.add(doc);
                }
            }
            return deleted.stream().mapToInt(Integer::intValue).toArray();
        }

        @Override
        public List<FieldSpec> fields() {
            List<FieldSpec> fields = new ArrayList<>();
            for (int i = 0; i < infos.size(); i++) {
                FieldInfo info = infos.fieldInfo(i);
                fields.add(new FieldSpec(
                        info.name,
                        info.number,
                        Lucene3Index.indexOptions(info),
                        info.isIndexed && !info.omitNorms,
                        info.isIndexed && info.storePayloads,
                        info.isIndexed && info.storeTermVector,
                        RuntimeIndex.DocValuesType.NONE));
            }
            fields.sort(Comparator.comparingInt(FieldSpec::number));
            return List.copyOf(fields);
        }

        private @Nullable FieldInfo info(String field) {
            FieldInfo info = infos.fieldInfo(field);
            return info == null || !info.isIndexed ? null : info;
        }

        @Override
        public List<SortSpec> indexSort() {
            return List.of();
        }

        @Override
        public Map<String, String> diagnostics() {
            return leaf instanceof SegmentReader segment ? SegmentFiles.diagnostics(segment) : Map.of();
        }

        @Override
        public RuntimeIndex.@Nullable TermStats termStats(String field) {
            // Lucene 3 records none: the writer counts them.
            return null;
        }

        @Override
        public @Nullable TermsCursor terms(String field) throws IOException {
            FieldInfo info = info(field);
            if (info == null) {
                return null;
            }
            TermEnum terms = leaf.terms(new Term(field, ""));
            Term first = terms.term();
            if (first == null || !first.field().equals(field)) {
                terms.close();
                return null;
            }
            return new Terms(leaf, info, terms);
        }

        @Override
        public @Nullable NumericCursor norms(String field) throws IOException {
            FieldInfo info = info(field);
            if (info == null || info.omitNorms || !leaf.hasNorms(field)) {
                return null;
            }
            byte[] norms = leaf.norms(field);
            if (norms == null) {
                return null;
            }
            // A norm for every document, as Lucene 3 keeps them.
            return new NumericCursor() {
                private int doc = -1;

                @Override
                public int nextDoc() {
                    doc++;
                    return doc < norms.length ? doc : NO_MORE_DOCS;
                }

                @Override
                public long longValue() {
                    return norms[doc];
                }
            };
        }

        @Override
        public @Nullable NumericCursor numericDocValues(String field) {
            return null;
        }

        @Override
        public @Nullable BinaryCursor binaryDocValues(String field) {
            return null;
        }

        @Override
        public @Nullable SortedCursor sortedDocValues(String field) {
            return null;
        }

        @Override
        public @Nullable SortedSetCursor sortedSetDocValues(String field) {
            return null;
        }

        @Override
        public @Nullable SortedNumericCursor sortedNumericDocValues(String field) {
            return null;
        }

        @Override
        public @Nullable PointsSource points(String field) {
            return null;
        }

        @Override
        public @Nullable VectorCursor vectors(String field) {
            return null;
        }

        @Override
        public void storedFields(int doc, BiConsumer<String, RuntimeIndex.StoredValue> sink) throws IOException {
            Document document = leaf.document(doc);
            for (Fieldable field : document.getFields()) {
                sink.accept(field.name(), Lucene3Index.storedValue(field));
            }
        }

        @Override
        public List<TermVectorField> termVectors(int doc) throws IOException {
            TermFreqVector[] vectors = leaf.getTermFreqVectors(doc);
            if (vectors == null) {
                return List.of();
            }
            List<TermVectorField> fields = new ArrayList<>();
            for (TermFreqVector vector : vectors) {
                List<Documents.VectorTerm> terms = new ArrayList<>(Lucene3Index.vectorTerms(vector));
                // In the order of their UTF-8 bytes, as Lucene 4 and later keep them.
                terms.sort((a, b) -> Arrays.compareUnsigned(a.term(), b.term()));
                boolean positions = false;
                boolean offsets = false;
                if (vector instanceof TermPositionVector withPositions && vector.size() > 0) {
                    positions = withPositions.getTermPositions(0) != null;
                    offsets = withPositions.getOffsets(0) != null;
                }
                fields.add(new TermVectorField(vector.getField(), positions, offsets, false, List.copyOf(terms)));
            }
            return List.copyOf(fields);
        }
    }

    /** A term held back, or the next one: its text, UTF-8 bytes and docFreq. */
    private record Pending(String text, byte[] bytes, int docFreq) {}

    /** The terms of a field, in the order of their UTF-8 bytes. */
    private static final class Terms implements SegmentSource.TermsCursor {
        private final IndexReader leaf;
        private final FieldInfo info;
        private final TermEnum terms;
        private final PriorityQueue<Pending> heldBack =
                new PriorityQueue<>((a, b) -> Arrays.compareUnsigned(a.bytes(), b.bytes()));
        private boolean streamDone;
        private @Nullable Pending current;

        Terms(IndexReader leaf, FieldInfo info, TermEnum terms) {
            this.leaf = leaf;
            this.info = info;
            this.terms = terms;
        }

        /** The stream's current term, if it is of the field. */
        private @Nullable Pending stream() {
            if (streamDone) {
                return null;
            }
            Term term = terms.term();
            if (term == null || !term.field().equals(info.name)) {
                streamDone = true;
                return null;
            }
            return new Pending(term.text(), term.text().getBytes(StandardCharsets.UTF_8), terms.docFreq());
        }

        private void advance() throws IOException {
            if (!terms.next()) {
                streamDone = true;
            }
        }

        @Override
        public byte @Nullable [] next() throws IOException {
            if (current == null && !streamDone && terms.term() == null) {
                streamDone = true;
            }
            while (true) {
                Pending next = stream();
                if (next != null && hasSurrogate(next.text())) {
                    heldBack.add(next);
                    advance();
                    continue;
                }
                Pending waiting = heldBack.peek();
                if (waiting != null && (next == null || Arrays.compareUnsigned(waiting.bytes(), next.bytes()) < 0)) {
                    current = heldBack.poll();
                } else if (next != null) {
                    current = next;
                    advance();
                } else {
                    current = null;
                    terms.close();
                    return null;
                }
                return current.bytes().clone();
            }
        }

        private static boolean hasSurrogate(String text) {
            for (int i = 0; i < text.length(); i++) {
                if (Character.isSurrogate(text.charAt(i))) {
                    return true;
                }
            }
            return false;
        }

        private Pending current() {
            if (current == null) {
                throw new IllegalStateException("not on a term");
            }
            return current;
        }

        @Override
        public int docFreq() {
            return current().docFreq();
        }

        @Override
        public long totalTermFreq() throws IOException {
            long total = 0;
            try (TermDocs docs = leaf.termDocs(new Term(info.name, current().text()))) {
                while (docs.next()) {
                    total += docs.freq();
                }
            }
            return total;
        }

        @Override
        public SegmentSource.PostingsCursor postings() throws IOException {
            Term term = new Term(info.name, current().text());
            boolean positions = info.indexOptions == FieldInfo.IndexOptions.DOCS_AND_FREQS_AND_POSITIONS;
            return new Postings(positions ? leaf.termPositions(term) : leaf.termDocs(term));
        }
    }

    /** A term's postings, without offsets, which Lucene 3 doesn't keep in them. */
    private static final class Postings implements SegmentSource.PostingsCursor {
        private final TermDocs docs;
        private boolean closed;

        Postings(TermDocs docs) {
            this.docs = docs;
        }

        @Override
        public int nextDoc() throws IOException {
            if (!closed && docs.next()) {
                return docs.doc();
            }
            if (!closed) {
                docs.close();
                closed = true;
            }
            return SegmentSource.NO_MORE_DOCS;
        }

        @Override
        public int freq() {
            return docs.freq();
        }

        @Override
        public int nextPosition() throws IOException {
            return ((TermPositions) docs).nextPosition();
        }

        @Override
        public int startOffset() {
            return -1;
        }

        @Override
        public int endOffset() {
            return -1;
        }

        @Override
        public byte @Nullable [] payload() throws IOException {
            TermPositions positions = (TermPositions) docs;
            if (!positions.isPayloadAvailable()) {
                return null;
            }
            return positions.getPayload(new byte[positions.getPayloadLength()], 0);
        }
    }
}
