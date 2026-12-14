package io.github.mfuerstenau.leia.lucene10.convert;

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
import org.apache.lucene.index.KnnVectorValues;
import org.apache.lucene.index.VectorEncoding;
import org.apache.lucene.search.AcceptDocs;
import org.apache.lucene.search.KnnCollector;
import org.jspecify.annotations.Nullable;

/**
 * The KNN vectors of a source segment as Lucene 10's {@link KnnVectorsReader}. The vectors writer
 * reads them in order, and builds the HNSW graph anew from what it wrote. A vector asked for out of
 * order opens a new cursor.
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

    private @Nullable Vectors vectors(String field, VectorEncoding encoding) throws IOException {
        FieldInfo info = infos.fieldInfo(field);
        if (info == null || info.getVectorDimension() == 0 || info.getVectorEncoding() != encoding) {
            return null;
        }
        SegmentSource.VectorCursor cursor = source.vectors(field);
        return cursor == null ? null : new Vectors(field, info.getVectorDimension(), cursor.size());
    }

    @Override
    public @Nullable FloatVectorValues getFloatVectorValues(String field) throws IOException {
        Vectors vectors = vectors(field, VectorEncoding.FLOAT32);
        return vectors == null ? null : new Floats(vectors);
    }

    @Override
    public @Nullable ByteVectorValues getByteVectorValues(String field) throws IOException {
        Vectors vectors = vectors(field, VectorEncoding.BYTE);
        return vectors == null ? null : new Bytes(vectors);
    }

    @Override
    public void search(String field, float[] target, KnnCollector knnCollector, AcceptDocs acceptDocs) {
        throw new UnsupportedOperationException("a source is only read for a copy");
    }

    @Override
    public void search(String field, byte[] target, KnnCollector knnCollector, AcceptDocs acceptDocs) {
        throw new UnsupportedOperationException("a source is only read for a copy");
    }

    @Override
    public void checkIntegrity() {
        // The source checked what it read.
    }

    @Override
    public void close() {
        // The source belongs to its index.
    }

    /**
     * A field's vectors in order: the ordinal of a vector is its place among the documents with one.
     * The cursor of the last {@link #iterator()} serves {@link #vector(int)}.
     */
    private final class Vectors {
        private final String field;
        private final int dimension;
        private final int size;
        private SegmentSource.@Nullable VectorCursor cursor;
        private int doc = -1;
        private int ord = -1;
        private RuntimeIndex.@Nullable Vector current;

        Vectors(String field, int dimension, int size) {
            this.field = field;
            this.dimension = dimension;
            this.size = size;
        }

        Vectors copy() {
            return new Vectors(field, dimension, size);
        }

        private SegmentSource.VectorCursor open() throws IOException {
            SegmentSource.VectorCursor opened = source.vectors(field);
            if (opened == null) {
                throw new IllegalStateException("the vectors of " + field + " went away");
            }
            cursor = opened;
            doc = -1;
            ord = -1;
            current = null;
            return opened;
        }

        private SegmentSource.VectorCursor cursor() throws IOException {
            return cursor != null ? cursor : open();
        }

        int nextDoc() throws IOException {
            int next = cursor().nextDoc();
            current = null;
            if (next == SegmentSource.NO_MORE_DOCS) {
                doc = KnnVectorValues.DocIndexIterator.NO_MORE_DOCS;
            } else {
                doc = next;
                ord++;
                tracker.step(Writer.Phase.VECTORS);
            }
            return doc;
        }

        RuntimeIndex.Vector vector(int target) throws IOException {
            if (target < ord) {
                open();
            }
            while (ord < target) {
                if (nextDoc() == KnnVectorValues.DocIndexIterator.NO_MORE_DOCS) {
                    throw new IllegalArgumentException("no vector " + target + " in " + field);
                }
            }
            if (current == null) {
                current = cursor().vectorValue();
            }
            return current;
        }

        KnnVectorValues.DocIndexIterator iterator() {
            cursor = null;
            return new KnnVectorValues.DocIndexIterator() {
                @Override
                public int index() {
                    return ord;
                }

                @Override
                public int docID() {
                    return doc;
                }

                @Override
                public int nextDoc() throws IOException {
                    return Vectors.this.nextDoc();
                }

                @Override
                public int advance(int target) throws IOException {
                    while (doc < target) {
                        Vectors.this.nextDoc();
                    }
                    return doc;
                }

                @Override
                public long cost() {
                    return size;
                }
            };
        }
    }

    private static final class Floats extends FloatVectorValues {
        private final Vectors vectors;

        Floats(Vectors vectors) {
            this.vectors = vectors;
        }

        @Override
        public float[] vectorValue(int ord) throws IOException {
            if (vectors.vector(ord) instanceof RuntimeIndex.Vector.Floats floats) {
                return floats.values();
            }
            throw new IllegalStateException("a byte vector in a float field");
        }

        @Override
        public FloatVectorValues copy() {
            return new Floats(vectors.copy());
        }

        @Override
        public int dimension() {
            return vectors.dimension;
        }

        @Override
        public int size() {
            return vectors.size;
        }

        @Override
        public DocIndexIterator iterator() {
            return vectors.iterator();
        }
    }

    private static final class Bytes extends ByteVectorValues {
        private final Vectors vectors;

        Bytes(Vectors vectors) {
            this.vectors = vectors;
        }

        @Override
        public byte[] vectorValue(int ord) throws IOException {
            if (vectors.vector(ord) instanceof RuntimeIndex.Vector.Bytes bytes) {
                return bytes.values();
            }
            throw new IllegalStateException("a float vector in a byte field");
        }

        @Override
        public ByteVectorValues copy() {
            return new Bytes(vectors.copy());
        }

        @Override
        public int dimension() {
            return vectors.dimension;
        }

        @Override
        public int size() {
            return vectors.size;
        }

        @Override
        public DocIndexIterator iterator() {
            return vectors.iterator();
        }
    }
}
