package io.github.mfuerstenau.leia.lucene5.convert;

import io.github.mfuerstenau.leia.runtime.SegmentSource;
import io.github.mfuerstenau.leia.runtime.Writer;
import io.github.mfuerstenau.leia.runtime.support.WriteTracker;
import java.io.IOException;
import java.util.Collection;
import java.util.List;
import org.apache.lucene.codecs.NormsProducer;
import org.apache.lucene.index.DocValues;
import org.apache.lucene.index.FieldInfo;
import org.apache.lucene.index.IndexOptions;
import org.apache.lucene.index.NumericDocValues;
import org.apache.lucene.util.Accountable;
import org.apache.lucene.util.SmallFloat;
import org.jspecify.annotations.Nullable;

/**
 * The norms of a source segment as Lucene 5's {@link NormsProducer}, a value for every document, 0
 * for one without: as the source stored them, or computed as Lucene 5's {@code DefaultSimilarity}
 * does, {@code SmallFloat.floatToByte315(1 / √length)}, from the field's length in each document,
 * the sum of the freqs of its terms (ADR 0134 §5). The norms of the last field asked for are kept in
 * memory, a {@code long} per document.
 */
final class BridgeNorms extends NormsProducer {

    private final SegmentSource source;
    private final Writer.Norms mode;
    private final WriteTracker tracker;
    private @Nullable String field;
    private long[] values = new long[0];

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
        long[] norms = values;
        return new NumericDocValues() {
            @Override
            public long get(int docID) {
                return norms[docID];
            }
        };
    }

    private void load(FieldInfo info) throws IOException {
        tracker.enter(Writer.Phase.NORMS);
        long[] loaded = new long[source.maxDoc()];
        if (mode == Writer.Norms.RECOMPUTE) {
            recompute(info, loaded);
        } else {
            SegmentSource.NumericCursor norms = source.norms(info.name);
            if (norms != null) {
                for (int doc = norms.nextDoc(); doc != SegmentSource.NO_MORE_DOCS; doc = norms.nextDoc()) {
                    loaded[doc] = norms.longValue();
                    tracker.step(Writer.Phase.NORMS);
                }
            }
        }
        field = info.name;
        values = loaded;
    }

    private void recompute(FieldInfo info, long[] norms) throws IOException {
        SegmentSource.TermsCursor terms = source.terms(info.name);
        if (terms == null) {
            return;
        }
        boolean freqs = info.getIndexOptions().compareTo(IndexOptions.DOCS_AND_FREQS) >= 0;
        long[] lengths = new long[norms.length];
        while (terms.next() != null) {
            SegmentSource.PostingsCursor postings = terms.postings();
            for (int doc = postings.nextDoc(); doc != SegmentSource.NO_MORE_DOCS; doc = postings.nextDoc()) {
                lengths[doc] += freqs ? postings.freq() : 1;
            }
            tracker.step(Writer.Phase.NORMS);
        }
        for (int doc = 0; doc < norms.length; doc++) {
            if (lengths[doc] > 0) {
                norms[doc] = SmallFloat.floatToByte315((float) (1.0 / Math.sqrt((double) lengths[doc])));
            }
        }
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
