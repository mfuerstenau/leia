package io.github.mfuerstenau.leia.lucene7.convert;

import io.github.mfuerstenau.leia.runtime.SegmentSource;
import io.github.mfuerstenau.leia.runtime.Writer;
import io.github.mfuerstenau.leia.runtime.support.WriteTracker;
import java.io.IOException;
import org.apache.lucene.codecs.NormsProducer;
import org.apache.lucene.index.DocValues;
import org.apache.lucene.index.FieldInfo;
import org.apache.lucene.index.IndexOptions;
import org.apache.lucene.index.NumericDocValues;
import org.apache.lucene.search.DocIdSetIterator;
import org.apache.lucene.util.FixedBitSet;
import org.apache.lucene.util.SmallFloat;
import org.jspecify.annotations.Nullable;

/**
 * The norms of a source segment as Lucene 7's {@link NormsProducer}: as the source stored them, or
 * computed as Lucene 7's {@code BM25Similarity} does, {@code SmallFloat.intToByte4(length)}, from
 * the field's length in each document, the sum of the freqs of its terms (ADR 0134 §5).
 *
 * <p>The postings writer asks for a field's norms once per term, so the norms of the last field
 * asked for are kept in memory, a {@code long} per document.
 */
final class BridgeNorms extends NormsProducer {

    private final SegmentSource source;
    private final Writer.Norms mode;
    private final WriteTracker tracker;
    private @Nullable String field;
    private long[] values = new long[0];
    private FixedBitSet docs = new FixedBitSet(0);

    BridgeNorms(SegmentSource source, Writer.Norms mode, WriteTracker tracker) {
        this.source = source;
        this.mode = mode;
        this.tracker = tracker;
    }

    @Override
    public NumericDocValues getNorms(FieldInfo info) throws IOException {
        if (!info.hasNorms()) {
            return DocValues.emptyNumeric();
        }
        if (!info.name.equals(field)) {
            load(info);
        }
        return new Cached(values, docs);
    }

    private void load(FieldInfo info) throws IOException {
        tracker.enter(Writer.Phase.NORMS);
        int maxDoc = source.maxDoc();
        long[] loaded = new long[maxDoc];
        FixedBitSet with = new FixedBitSet(maxDoc);
        if (mode == Writer.Norms.RECOMPUTE) {
            recompute(info, loaded, with);
        } else {
            SegmentSource.NumericCursor norms = source.norms(info.name);
            if (norms != null) {
                for (int doc = norms.nextDoc(); doc != SegmentSource.NO_MORE_DOCS; doc = norms.nextDoc()) {
                    loaded[doc] = norms.longValue();
                    with.set(doc);
                    tracker.step(Writer.Phase.NORMS);
                }
            }
        }
        field = info.name;
        values = loaded;
        docs = with;
    }

    /** The length of the field in each document, as its norm. */
    private void recompute(FieldInfo info, long[] norms, FixedBitSet with) throws IOException {
        SegmentSource.TermsCursor terms = source.terms(info.name);
        if (terms == null) {
            return;
        }
        boolean freqs = info.getIndexOptions().compareTo(IndexOptions.DOCS_AND_FREQS) >= 0;
        while (terms.next() != null) {
            SegmentSource.PostingsCursor postings = terms.postings();
            for (int doc = postings.nextDoc(); doc != SegmentSource.NO_MORE_DOCS; doc = postings.nextDoc()) {
                norms[doc] += freqs ? postings.freq() : 1;
                with.set(doc);
            }
            tracker.step(Writer.Phase.NORMS);
        }
        for (int doc = next(with, -1); doc != DocIdSetIterator.NO_MORE_DOCS; doc = next(with, doc)) {
            norms[doc] = SmallFloat.intToByte4((int) Math.min(Integer.MAX_VALUE, norms[doc]));
        }
    }

    private static int next(FixedBitSet bits, int doc) {
        return doc + 1 < bits.length() ? bits.nextSetBit(doc + 1) : DocIdSetIterator.NO_MORE_DOCS;
    }

    @Override
    public void checkIntegrity() {
        // The source checked what it read.
    }

    @Override
    public void close() {
        // The source belongs to its index.
    }

    /** The norms of a field, from memory. */
    private static final class Cached extends NumericDocValues {
        private final long[] values;
        private final FixedBitSet docs;
        private int doc = -1;

        Cached(long[] values, FixedBitSet docs) {
            this.values = values;
            this.docs = docs;
        }

        @Override
        public long longValue() {
            return values[doc];
        }

        @Override
        public boolean advanceExact(int target) {
            doc = target;
            return docs.get(target);
        }

        @Override
        public int docID() {
            return doc;
        }

        @Override
        public int nextDoc() {
            return advance(doc + 1);
        }

        @Override
        public int advance(int target) {
            doc = target < docs.length() ? docs.nextSetBit(target) : NO_MORE_DOCS;
            return doc;
        }

        @Override
        public long cost() {
            return docs.cardinality();
        }
    }

    @Override
    public long ramBytesUsed() {
        return 0;
    }
}
