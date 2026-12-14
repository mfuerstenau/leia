package io.github.mfuerstenau.leia.lucene10.convert;

import io.github.mfuerstenau.leia.runtime.SegmentSource;
import io.github.mfuerstenau.leia.runtime.SegmentSource.FieldSpec;
import io.github.mfuerstenau.leia.runtime.Writer;
import io.github.mfuerstenau.leia.runtime.support.WriteTracker;
import java.io.IOException;
import java.util.Map;
import org.apache.lucene.codecs.DocValuesProducer;
import org.apache.lucene.codecs.FieldsProducer;
import org.apache.lucene.codecs.KnnVectorsReader;
import org.apache.lucene.codecs.NormsProducer;
import org.apache.lucene.codecs.PointsReader;
import org.apache.lucene.codecs.StoredFieldsReader;
import org.apache.lucene.codecs.TermVectorsReader;
import org.apache.lucene.index.CodecReader;
import org.apache.lucene.index.DocValuesType;
import org.apache.lucene.index.FieldInfo;
import org.apache.lucene.index.FieldInfos;
import org.apache.lucene.index.LeafMetaData;
import org.apache.lucene.search.Sort;
import org.apache.lucene.util.Bits;
import org.apache.lucene.util.FixedBitSet;
import org.apache.lucene.util.Version;
import org.jspecify.annotations.Nullable;

/**
 * A source segment of any Lucene as a {@link CodecReader} of Lucene 10 (ADR 0134 §3), which {@code
 * IndexWriter.addIndexes} rewrites in Lucene 10's codec. Its fields are the segment's own, with what
 * the one schema of all segments says of them. It says it was created by Lucene 10, which writes
 * every byte of it anew.
 */
final class BridgeReader extends CodecReader {

    private final SegmentSource source;
    private final FieldInfos infos;
    private final @Nullable Bits liveDocs;
    private final int numDocs;
    private final LeafMetaData metaData;
    private final BridgePostings postings;
    private final @Nullable BridgeNorms norms;
    private final @Nullable BridgeDocValues docValues;
    private final @Nullable BridgePoints points;
    private final @Nullable BridgeVectors vectors;
    private final BridgeStoredFields stored;
    private final @Nullable BridgeTermVectors termVectors;

    /**
     * @param schema the one schema of all segments, by name
     * @param sorted the index sort, if the segment is sorted by it; else empty
     */
    BridgeReader(
            SegmentSource source,
            Map<String, FieldSpec> schema,
            @Nullable Sort sorted,
            Writer.Norms normsMode,
            WriteTracker tracker)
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
        this.metaData = new LeafMetaData(Version.LATEST.major, Version.LATEST, sorted, infos.getParentField() != null);
        this.postings = new BridgePostings(source, infos, tracker);
        this.norms = infos.hasNorms() ? new BridgeNorms(source, normsMode, tracker) : null;
        this.docValues = hasDocValues(infos) ? new BridgeDocValues(source, tracker) : null;
        this.points = infos.hasPointValues() ? new BridgePoints(source, infos, tracker) : null;
        this.vectors = infos.hasVectorValues() ? new BridgeVectors(source, infos, tracker) : null;
        this.stored = new BridgeStoredFields(source, infos, tracker);
        this.termVectors = infos.hasTermVectors() ? new BridgeTermVectors(source, infos, tracker) : null;
    }

    private static boolean hasDocValues(FieldInfos infos) {
        for (FieldInfo info : infos) {
            if (info.getDocValuesType() != DocValuesType.NONE) {
                return true;
            }
        }
        return false;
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
    public @Nullable PointsReader getPointsReader() {
        return points;
    }

    @Override
    public @Nullable KnnVectorsReader getVectorReader() {
        return vectors;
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
    public LeafMetaData getMetaData() {
        return metaData;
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
    public @Nullable CacheHelper getCoreCacheHelper() {
        return null;
    }

    @Override
    public @Nullable CacheHelper getReaderCacheHelper() {
        return null;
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
