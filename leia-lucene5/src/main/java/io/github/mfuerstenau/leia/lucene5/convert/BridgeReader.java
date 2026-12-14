package io.github.mfuerstenau.leia.lucene5.convert;

import io.github.mfuerstenau.leia.runtime.SegmentSource;
import io.github.mfuerstenau.leia.runtime.SegmentSource.FieldSpec;
import io.github.mfuerstenau.leia.runtime.Writer;
import io.github.mfuerstenau.leia.runtime.support.WriteTracker;
import java.io.IOException;
import java.util.Map;
import org.apache.lucene.codecs.DocValuesProducer;
import org.apache.lucene.codecs.FieldsProducer;
import org.apache.lucene.codecs.NormsProducer;
import org.apache.lucene.codecs.StoredFieldsReader;
import org.apache.lucene.codecs.TermVectorsReader;
import org.apache.lucene.index.CodecReader;
import org.apache.lucene.index.FieldInfo;
import org.apache.lucene.index.FieldInfos;
import org.apache.lucene.util.Bits;
import org.apache.lucene.util.FixedBitSet;
import org.jspecify.annotations.Nullable;

/**
 * A source segment of any Lucene as a {@link CodecReader} of Lucene 5 (ADR 0134 §3), which {@code
 * IndexWriter.addIndexes} rewrites in Lucene 5's codec. Its fields are the segment's own, with what
 * the one schema of all segments says of them.
 */
final class BridgeReader extends CodecReader {

    private final SegmentSource source;
    private final FieldInfos infos;
    private final @Nullable Bits liveDocs;
    private final int numDocs;
    private final BridgePostings postings;
    private final @Nullable BridgeNorms norms;
    private final @Nullable BridgeDocValues docValues;
    private final BridgeStoredFields stored;
    private final @Nullable BridgeTermVectors termVectors;

    BridgeReader(SegmentSource source, Map<String, FieldSpec> schema, Writer.Norms normsMode, WriteTracker tracker)
            throws IOException {
        this.source = source;
        FieldInfo[] fields = source.fields().stream()
                .map(field -> Specs.fieldInfo(schema.getOrDefault(field.name(), field)))
                .toArray(FieldInfo[]::new);
        this.infos = new FieldInfos(fields);
        int[] deleted = source.deletedDocs();
        if (deleted.length == 0) {
            liveDocs = null;
        } else {
            FixedBitSet live = new FixedBitSet(source.maxDoc());
            live.set(0, source.maxDoc());
            for (int doc : deleted) {
                live.clear(doc);
            }
            liveDocs = live;
        }
        this.numDocs = source.maxDoc() - deleted.length;
        this.postings = new BridgePostings(source, infos, tracker);
        this.norms = infos.hasNorms() ? new BridgeNorms(source, normsMode, tracker) : null;
        this.docValues = infos.hasDocValues() ? new BridgeDocValues(source, tracker) : null;
        this.stored = new BridgeStoredFields(source, infos, tracker);
        this.termVectors = infos.hasVectors() ? new BridgeTermVectors(source, infos, tracker) : null;
    }

    @Override
    public StoredFieldsReader getFieldsReader() {
        return stored;
    }

    @Override
    public @Nullable TermVectorsReader getTermVectorsReader() {
        return termVectors;
    }

    @Override
    public @Nullable NormsProducer getNormsReader() {
        return norms;
    }

    @Override
    public @Nullable DocValuesProducer getDocValuesReader() {
        return docValues;
    }

    @Override
    public FieldsProducer getPostingsReader() {
        return postings;
    }

    @Override
    public FieldInfos getFieldInfos() {
        return infos;
    }

    @Override
    public @Nullable Bits getLiveDocs() {
        return liveDocs;
    }

    @Override
    public int numDocs() {
        return numDocs;
    }

    @Override
    public int maxDoc() {
        return source.maxDoc();
    }

    @Override
    public void addCoreClosedListener(CoreClosedListener listener) {
        // Nothing to close: the source belongs to its index.
    }

    @Override
    public void removeCoreClosedListener(CoreClosedListener listener) {
        // Nothing to close: the source belongs to its index.
    }

    @Override
    protected void doClose() {
        // The source belongs to its index.
    }

    @Override
    public String toString() {
        return "BridgeReader(" + source.name() + ", Lucene " + source.luceneVersion() + ")";
    }
}
