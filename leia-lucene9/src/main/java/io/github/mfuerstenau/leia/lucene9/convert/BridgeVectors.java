package io.github.mfuerstenau.leia.lucene9.convert;

import io.github.mfuerstenau.leia.runtime.RuntimeIndex;
import io.github.mfuerstenau.leia.runtime.SegmentSource;
import io.github.mfuerstenau.leia.runtime.Writer;
import io.github.mfuerstenau.leia.runtime.support.WriteTracker;
import java.io.IOException;
import org.apache.lucene.codecs.KnnVectorsReader;
import org.apache.lucene.index.ByteVectorValues;
import org.apache.lucene.index.FieldInfo;
import org.apache.lucene.index.FieldInfos;
import org.apache.lucene.index.FloatVectorValues;
import org.apache.lucene.index.VectorEncoding;
import org.apache.lucene.search.KnnCollector;
import org.apache.lucene.search.VectorScorer;
import org.apache.lucene.util.Bits;
import org.jspecify.annotations.Nullable;

/**
 * The KNN vectors of a source segment as Lucene 9's {@link KnnVectorsReader}: in 9.12 the vector
 * values are an iterator of documents, which the vectors writer reads once, in order, and builds the
 * HNSW graph anew from what it wrote. Each call reads the field anew.
 */
final class BridgeVectors extends KnnVectorsReader {

    private final SegmentSource source;
    private final FieldInfos infos;
    private final WriteTracker tracker;

    BridgeVectors(SegmentSource source, FieldInfos infos, WriteTracker tracker) {
        this.source = source;
        this.infos = infos;
        this.tracker = tracker;
    }

    private SegmentSource.@Nullable VectorCursor cursor(String field, VectorEncoding encoding) throws IOException {
        FieldInfo info = infos.fieldInfo(field);
        if (info == null || info.getVectorDimension() == 0 || info.getVectorEncoding() != encoding) {
            return null;
        }
        return source.vectors(field);
    }

    @Override
    public @Nullable FloatVectorValues getFloatVectorValues(String field) throws IOException {
        SegmentSource.VectorCursor cursor = cursor(field, VectorEncoding.FLOAT32);
        if (cursor == null) {
            return null;
        }
        int dimension = infos.fieldInfo(field).getVectorDimension();
        return new FloatVectorValues() {
            private int doc = -1;

            @Override
            public int dimension() {
                return dimension;
            }

            @Override
            public int size() {
                return cursor.size();
            }

            @Override
            public float[] vectorValue() throws IOException {
                if (cursor.vectorValue() instanceof RuntimeIndex.Vector.Floats floats) {
                    return floats.values();
                }
                throw new IllegalStateException("a byte vector in a float field");
            }

            @Override
            public @Nullable VectorScorer scorer(float[] query) {
                return null;
            }

            @Override
            public int docID() {
                return doc;
            }

            @Override
            public int nextDoc() throws IOException {
                doc = next(cursor);
                return doc;
            }

            @Override
            public int advance(int target) throws IOException {
                while (doc < target) {
                    nextDoc();
                }
                return doc;
            }
        };
    }

    @Override
    public @Nullable ByteVectorValues getByteVectorValues(String field) throws IOException {
        SegmentSource.VectorCursor cursor = cursor(field, VectorEncoding.BYTE);
        if (cursor == null) {
            return null;
        }
        int dimension = infos.fieldInfo(field).getVectorDimension();
        return new ByteVectorValues() {
            private int doc = -1;

            @Override
            public int dimension() {
                return dimension;
            }

            @Override
            public int size() {
                return cursor.size();
            }

            @Override
            public byte[] vectorValue() throws IOException {
                if (cursor.vectorValue() instanceof RuntimeIndex.Vector.Bytes bytes) {
                    return bytes.values();
                }
                throw new IllegalStateException("a float vector in a byte field");
            }

            @Override
            public @Nullable VectorScorer scorer(byte[] query) {
                return null;
            }

            @Override
            public int docID() {
                return doc;
            }

            @Override
            public int nextDoc() throws IOException {
                doc = next(cursor);
                return doc;
            }

            @Override
            public int advance(int target) throws IOException {
                while (doc < target) {
                    nextDoc();
                }
                return doc;
            }
        };
    }

    private int next(SegmentSource.VectorCursor cursor) throws IOException {
        int next = cursor.nextDoc();
        if (next == SegmentSource.NO_MORE_DOCS) {
            return NO_MORE_DOCS;
        }
        tracker.step(Writer.Phase.VECTORS);
        return next;
    }

    private static final int NO_MORE_DOCS = org.apache.lucene.search.DocIdSetIterator.NO_MORE_DOCS;

    @Override
    public void search(String field, float[] target, KnnCollector knnCollector, Bits acceptDocs) {
        throw new UnsupportedOperationException("a source is only read for a copy");
    }

    @Override
    public void search(String field, byte[] target, KnnCollector knnCollector, Bits acceptDocs) {
        throw new UnsupportedOperationException("a source is only read for a copy");
    }

    @Override
    public long ramBytesUsed() {
        return 0;
    }

    @Override
    public void checkIntegrity() {
        // The source checked what it read.
    }

    @Override
    public void close() {
        // The source belongs to its index.
    }
}
