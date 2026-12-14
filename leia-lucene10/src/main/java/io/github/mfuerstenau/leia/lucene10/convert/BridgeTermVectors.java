package io.github.mfuerstenau.leia.lucene10.convert;

import io.github.mfuerstenau.leia.runtime.Documents;
import io.github.mfuerstenau.leia.runtime.SegmentSource;
import io.github.mfuerstenau.leia.runtime.Writer;
import io.github.mfuerstenau.leia.runtime.support.WriteTracker;
import java.io.IOException;
import java.util.Comparator;
import java.util.Iterator;
import java.util.List;
import org.apache.lucene.codecs.TermVectorsReader;
import org.apache.lucene.index.BaseTermsEnum;
import org.apache.lucene.index.FieldInfo;
import org.apache.lucene.index.FieldInfos;
import org.apache.lucene.index.Fields;
import org.apache.lucene.index.ImpactsEnum;
import org.apache.lucene.index.PostingsEnum;
import org.apache.lucene.index.SlowImpactsEnum;
import org.apache.lucene.index.Terms;
import org.apache.lucene.index.TermsEnum;
import org.apache.lucene.util.BytesRef;
import org.jspecify.annotations.Nullable;

/**
 * The term vectors of a source segment as Lucene 10's {@link TermVectorsReader}: a document's fields
 * in name order, as the term vectors writer expects, each a term per occurrence list.
 */
final class BridgeTermVectors extends TermVectorsReader {

    private final SegmentSource source;
    private final FieldInfos infos;
    private final WriteTracker tracker;

    BridgeTermVectors(SegmentSource source, FieldInfos infos, WriteTracker tracker) {
        this.source = source;
        this.infos = infos;
        this.tracker = tracker;
    }

    @Override
    public @Nullable Fields get(int doc) throws IOException {
        tracker.step(Writer.Phase.TERM_VECTORS);
        List<SegmentSource.TermVectorField> fields = source.termVectors(doc).stream()
                .filter(field -> {
                    FieldInfo info = infos.fieldInfo(field.field());
                    return info != null && info.hasTermVectors();
                })
                .sorted(Comparator.comparing(SegmentSource.TermVectorField::field))
                .toList();
        if (fields.isEmpty()) {
            return null;
        }
        return new Fields() {
            @Override
            public Iterator<String> iterator() {
                return fields.stream().map(SegmentSource.TermVectorField::field).iterator();
            }

            @Override
            public @Nullable Terms terms(String field) {
                return fields.stream()
                        .filter(f -> f.field().equals(field))
                        .findFirst()
                        .map(VectorTerms::new)
                        .orElse(null);
            }

            @Override
            public int size() {
                return fields.size();
            }
        };
    }

    @Override
    public TermVectorsReader clone() {
        return new BridgeTermVectors(source, infos, tracker);
    }

    @Override
    public void checkIntegrity() {
        // The source checked what it read.
    }

    @Override
    public void close() {
        // The source belongs to its index.
    }

    private static final class VectorTerms extends Terms {
        private final SegmentSource.TermVectorField field;

        VectorTerms(SegmentSource.TermVectorField field) {
            this.field = field;
        }

        @Override
        public TermsEnum iterator() {
            return new VectorTermsEnum(field);
        }

        @Override
        public long size() {
            return field.terms().size();
        }

        @Override
        public long getSumTotalTermFreq() {
            return field.terms().stream().mapToLong(Documents.VectorTerm::freq).sum();
        }

        @Override
        public long getSumDocFreq() {
            return field.terms().size();
        }

        @Override
        public int getDocCount() {
            return 1;
        }

        @Override
        public boolean hasFreqs() {
            return true;
        }

        @Override
        public boolean hasOffsets() {
            return field.offsets();
        }

        @Override
        public boolean hasPositions() {
            return field.positions();
        }

        @Override
        public boolean hasPayloads() {
            return field.payloads();
        }
    }

    private static final class VectorTermsEnum extends BaseTermsEnum {
        private final SegmentSource.TermVectorField field;
        private int index = -1;

        VectorTermsEnum(SegmentSource.TermVectorField field) {
            this.field = field;
        }

        private Documents.VectorTerm current() {
            return field.terms().get(index);
        }

        @Override
        public @Nullable BytesRef next() {
            index++;
            return index < field.terms().size() ? new BytesRef(current().term()) : null;
        }

        @Override
        public SeekStatus seekCeil(BytesRef text) {
            for (index = 0; index < field.terms().size(); index++) {
                int order = new BytesRef(current().term()).compareTo(text);
                if (order >= 0) {
                    return order == 0 ? SeekStatus.FOUND : SeekStatus.NOT_FOUND;
                }
            }
            return SeekStatus.END;
        }

        @Override
        public void seekExact(long ord) {
            index = (int) ord;
        }

        @Override
        public BytesRef term() {
            return new BytesRef(current().term());
        }

        @Override
        public long ord() {
            return index;
        }

        @Override
        public int docFreq() {
            return 1;
        }

        @Override
        public long totalTermFreq() {
            return current().freq();
        }

        @Override
        public PostingsEnum postings(@Nullable PostingsEnum reuse, int flags) {
            return new VectorPostings(field, current());
        }

        @Override
        public ImpactsEnum impacts(int flags) {
            return new SlowImpactsEnum(postings(null, flags));
        }
    }

    /** A term of a term vector: one document, 0, with the term's occurrences in it. */
    private static final class VectorPostings extends PostingsEnum {
        private final SegmentSource.TermVectorField field;
        private final Documents.VectorTerm term;
        private int doc = -1;
        private int position = -1;

        VectorPostings(SegmentSource.TermVectorField field, Documents.VectorTerm term) {
            this.field = field;
            this.term = term;
        }

        private Documents.@Nullable Position current() {
            return position >= 0 && position < term.positions().size()
                    ? term.positions().get(position)
                    : null;
        }

        @Override
        public int freq() {
            return term.freq();
        }

        @Override
        public int nextPosition() {
            position++;
            Documents.Position at = current();
            return at == null || at.position() == null || !field.positions() ? -1 : at.position();
        }

        @Override
        public int startOffset() {
            Documents.Position at = current();
            return at == null || at.startOffset() == null || !field.offsets() ? -1 : at.startOffset();
        }

        @Override
        public int endOffset() {
            Documents.Position at = current();
            return at == null || at.endOffset() == null || !field.offsets() ? -1 : at.endOffset();
        }

        @Override
        public @Nullable BytesRef getPayload() {
            Documents.Position at = current();
            byte[] payload = at == null || !field.payloads() ? null : at.payload();
            return payload == null || payload.length == 0 ? null : new BytesRef(payload);
        }

        @Override
        public int docID() {
            return doc;
        }

        @Override
        public int nextDoc() {
            doc = doc == -1 ? 0 : NO_MORE_DOCS;
            position = -1;
            return doc;
        }

        @Override
        public int advance(int target) {
            while (doc < target) {
                nextDoc();
            }
            return doc;
        }

        @Override
        public long cost() {
            return 1;
        }
    }
}
