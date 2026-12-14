package io.github.mfuerstenau.leia.lucene10.convert;

import io.github.mfuerstenau.leia.runtime.RuntimeIndex;
import io.github.mfuerstenau.leia.runtime.SegmentSource;
import io.github.mfuerstenau.leia.runtime.Writer;
import io.github.mfuerstenau.leia.runtime.support.WriteTracker;
import java.io.IOException;
import java.util.ArrayList;
import java.util.Iterator;
import java.util.List;
import org.apache.lucene.codecs.FieldsProducer;
import org.apache.lucene.index.BaseTermsEnum;
import org.apache.lucene.index.FieldInfo;
import org.apache.lucene.index.FieldInfos;
import org.apache.lucene.index.ImpactsEnum;
import org.apache.lucene.index.IndexOptions;
import org.apache.lucene.index.PostingsEnum;
import org.apache.lucene.index.SlowImpactsEnum;
import org.apache.lucene.index.Terms;
import org.apache.lucene.index.TermsEnum;
import org.apache.lucene.search.DocIdSetIterator;
import org.apache.lucene.util.BytesRef;
import org.jspecify.annotations.Nullable;

/**
 * The postings of a source segment as Lucene 10's {@link FieldsProducer}, with what the field's
 * {@link FieldInfo} holds: a source with more (positions where the schema has only freqs) gives
 * less.
 */
final class BridgePostings extends FieldsProducer {

    private final SegmentSource source;
    private final FieldInfos infos;
    private final WriteTracker tracker;
    private final List<String> fields;

    BridgePostings(SegmentSource source, FieldInfos infos, WriteTracker tracker) {
        this.source = source;
        this.infos = infos;
        this.tracker = tracker;
        List<String> indexed = new ArrayList<>();
        for (FieldInfo info : infos) {
            if (info.getIndexOptions() != IndexOptions.NONE) {
                indexed.add(info.name);
            }
        }
        // The merger walks the fields of its readers together, each in name order.
        indexed.sort(null);
        this.fields = List.copyOf(indexed);
    }

    @Override
    public Iterator<String> iterator() {
        return fields.iterator();
    }

    @Override
    public @Nullable Terms terms(String field) throws IOException {
        FieldInfo info = infos.fieldInfo(field);
        if (info == null || info.getIndexOptions() == IndexOptions.NONE || source.terms(field) == null) {
            return null;
        }
        return new BridgeTerms(info);
    }

    @Override
    public int size() {
        return fields.size();
    }

    @Override
    public void checkIntegrity() {
        // The source checked what it read.
    }

    @Override
    public void close() {
        // The source belongs to its index.
    }

    /** The field's terms in the source segment. */
    private final class BridgeTerms extends Terms {

        private final FieldInfo info;
        private RuntimeIndex.@Nullable TermStats stats;

        BridgeTerms(FieldInfo info) {
            this.info = info;
        }

        @Override
        public TermsEnum iterator() throws IOException {
            return new BridgeTermsEnum(info, true);
        }

        @Override
        public long size() {
            return -1;
        }

        /** The source's statistics, or else counted in one pass over the postings. */
        private RuntimeIndex.TermStats stats() throws IOException {
            if (stats == null) {
                RuntimeIndex.TermStats recorded = source.termStats(info.name);
                stats = recorded != null ? recorded : count();
            }
            return stats;
        }

        private RuntimeIndex.TermStats count() throws IOException {
            BridgeTermsEnum terms = new BridgeTermsEnum(info, false);
            org.apache.lucene.util.FixedBitSet docs = new org.apache.lucene.util.FixedBitSet(source.maxDoc());
            long sumDocFreq = 0;
            long sumTotalTermFreq = 0;
            PostingsEnum postings = null;
            while (terms.next() != null) {
                postings = terms.postings(postings, PostingsEnum.FREQS);
                for (int doc = postings.nextDoc(); doc != DocIdSetIterator.NO_MORE_DOCS; doc = postings.nextDoc()) {
                    docs.set(doc);
                    sumDocFreq++;
                    sumTotalTermFreq += postings.freq();
                }
            }
            return new RuntimeIndex.TermStats(docs.cardinality(), sumDocFreq, sumTotalTermFreq);
        }

        @Override
        public long getSumTotalTermFreq() throws IOException {
            return hasFreqs() ? stats().sumTotalTermFreq() : getSumDocFreq();
        }

        @Override
        public long getSumDocFreq() throws IOException {
            return stats().sumDocFreq();
        }

        @Override
        public int getDocCount() throws IOException {
            return stats().docCount();
        }

        @Override
        public boolean hasFreqs() {
            return info.getIndexOptions().compareTo(IndexOptions.DOCS_AND_FREQS) >= 0;
        }

        @Override
        public boolean hasOffsets() {
            return info.getIndexOptions().compareTo(IndexOptions.DOCS_AND_FREQS_AND_POSITIONS_AND_OFFSETS) >= 0;
        }

        @Override
        public boolean hasPositions() {
            return info.getIndexOptions().compareTo(IndexOptions.DOCS_AND_FREQS_AND_POSITIONS) >= 0;
        }

        @Override
        public boolean hasPayloads() {
            return info.hasPayloads();
        }
    }

    /** The terms of a field, forward; a seek behind the current term opens a new cursor. */
    private final class BridgeTermsEnum extends BaseTermsEnum {

        private final FieldInfo info;
        private final boolean tracked;
        private SegmentSource.TermsCursor cursor;
        private @Nullable BytesRef term;

        BridgeTermsEnum(FieldInfo info, boolean tracked) throws IOException {
            this.info = info;
            this.tracked = tracked;
            this.cursor = open();
        }

        private SegmentSource.TermsCursor open() throws IOException {
            SegmentSource.TermsCursor terms = source.terms(info.name);
            if (terms == null) {
                throw new IllegalStateException(info.name + " has no terms in " + source.name());
            }
            return terms;
        }

        @Override
        public @Nullable BytesRef next() throws IOException {
            byte[] next = cursor.next();
            term = next == null ? null : new BytesRef(next);
            if (term != null && tracked) {
                tracker.step(Writer.Phase.POSTINGS);
            }
            return term;
        }

        @Override
        public SeekStatus seekCeil(BytesRef text) throws IOException {
            if (term == null || term.compareTo(text) > 0) {
                cursor = open();
                term = null;
            }
            while (term == null || term.compareTo(text) < 0) {
                if (next() == null) {
                    return SeekStatus.END;
                }
            }
            return term.equals(text) ? SeekStatus.FOUND : SeekStatus.NOT_FOUND;
        }

        @Override
        public void seekExact(long ord) {
            throw new UnsupportedOperationException("a source's terms have no ordinals");
        }

        @Override
        public BytesRef term() {
            if (term == null) {
                throw new IllegalStateException("not on a term");
            }
            return term;
        }

        @Override
        public long ord() {
            throw new UnsupportedOperationException("a source's terms have no ordinals");
        }

        @Override
        public int docFreq() throws IOException {
            return cursor.docFreq();
        }

        @Override
        public long totalTermFreq() throws IOException {
            return info.getIndexOptions().compareTo(IndexOptions.DOCS_AND_FREQS) >= 0
                    ? cursor.totalTermFreq()
                    : cursor.docFreq();
        }

        @Override
        public PostingsEnum postings(@Nullable PostingsEnum reuse, int flags) throws IOException {
            return new BridgePostingsEnum(info, cursor.postings(), cursor.docFreq());
        }

        @Override
        public ImpactsEnum impacts(int flags) throws IOException {
            return new SlowImpactsEnum(postings(null, flags));
        }
    }

    /** A term's postings, with what the field's {@link FieldInfo} holds. */
    private static final class BridgePostingsEnum extends PostingsEnum {

        private final SegmentSource.PostingsCursor cursor;
        private final boolean freqs;
        private final boolean positions;
        private final boolean offsets;
        private final boolean payloads;
        private final int cost;
        private int doc = -1;

        BridgePostingsEnum(FieldInfo info, SegmentSource.PostingsCursor cursor, int cost) {
            this.cursor = cursor;
            IndexOptions options = info.getIndexOptions();
            this.freqs = options.compareTo(IndexOptions.DOCS_AND_FREQS) >= 0;
            this.positions = options.compareTo(IndexOptions.DOCS_AND_FREQS_AND_POSITIONS) >= 0;
            this.offsets = options.compareTo(IndexOptions.DOCS_AND_FREQS_AND_POSITIONS_AND_OFFSETS) >= 0;
            this.payloads = positions && info.hasPayloads();
            this.cost = cost;
        }

        @Override
        public int freq() throws IOException {
            return freqs ? cursor.freq() : 1;
        }

        @Override
        public int nextPosition() throws IOException {
            return positions ? cursor.nextPosition() : -1;
        }

        @Override
        public int startOffset() throws IOException {
            return offsets ? cursor.startOffset() : -1;
        }

        @Override
        public int endOffset() throws IOException {
            return offsets ? cursor.endOffset() : -1;
        }

        @Override
        public @Nullable BytesRef getPayload() throws IOException {
            if (!payloads) {
                return null;
            }
            byte[] payload = cursor.payload();
            return payload == null || payload.length == 0 ? null : new BytesRef(payload);
        }

        @Override
        public int docID() {
            return doc;
        }

        @Override
        public int nextDoc() throws IOException {
            int next = cursor.nextDoc();
            doc = next == SegmentSource.NO_MORE_DOCS ? NO_MORE_DOCS : next;
            return doc;
        }

        @Override
        public int advance(int target) throws IOException {
            while (doc < target) {
                nextDoc();
            }
            return doc;
        }

        @Override
        public long cost() {
            return cost;
        }
    }
}
