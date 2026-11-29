package io.github.mfuerstenau.leia.runtime;

import java.io.IOException;
import java.util.List;
import java.util.Map;
import java.util.function.BiConsumer;
import org.jspecify.annotations.Nullable;

/**
 * One segment of an open index, as a {@link Writer} of another Lucene reads it (ADR 0134): its
 * fields and, field by field, what they hold, in JDK types.
 *
 * <p>Documents are numbered within the segment, from 0 to {@link #maxDoc()}. Every method that
 * returns a cursor returns a new one, before the segment's first document or term, and cursors don't
 * share state. A cursor reads forward only. The postings, norms and doc values may leave out the
 * deleted documents or keep them; the writer drops those in {@link #deletedDocs()} either way.
 */
public interface SegmentSource {

    /** What {@link DocCursor#nextDoc()} returns after the last document. */
    int NO_MORE_DOCS = Integer.MAX_VALUE;

    /** The segment's name, such as {@code _0}. */
    String name();

    /** The Lucene version that wrote the segment, such as {@code 3.6.2}; {@code 2.x} before 3.0. */
    String luceneVersion();

    /** The documents of the segment, deleted ones included. */
    int maxDoc();

    /** The deleted documents, ascending; soft-deleted documents are live and not in it. */
    int[] deletedDocs() throws IOException;

    /** The fields of the segment, by field number. */
    List<FieldSpec> fields();

    /** The order the segment's documents are sorted in, the first sort field first; empty if unsorted. */
    List<SortSpec> indexSort();

    /** The segment's diagnostics, such as {@code source} and {@code os}. */
    Map<String, String> diagnostics();

    /**
     * The postings statistics of {@code field} in this segment, deleted documents included; empty
     * without postings, or if the Lucene doesn't record them per segment, as before 4.0.
     */
    RuntimeIndex.@Nullable TermStats termStats(String field) throws IOException;

    /** The terms of {@code field} in term order; empty if the segment has no postings for it. */
    @Nullable
    TermsCursor terms(String field) throws IOException;

    /** The norms of {@code field}, raw as the Lucene stored them; empty without. */
    @Nullable
    NumericCursor norms(String field) throws IOException;

    /** The numeric doc values of {@code field}; empty unless its type is {@code NUMERIC}. */
    @Nullable
    NumericCursor numericDocValues(String field) throws IOException;

    /** The binary doc values of {@code field}; empty unless its type is {@code BINARY}. */
    @Nullable
    BinaryCursor binaryDocValues(String field) throws IOException;

    /** The sorted doc values of {@code field}; empty unless its type is {@code SORTED}. */
    @Nullable
    SortedCursor sortedDocValues(String field) throws IOException;

    /** The sorted-set doc values of {@code field}; empty unless its type is {@code SORTED_SET}. */
    @Nullable
    SortedSetCursor sortedSetDocValues(String field) throws IOException;

    /** The sorted-numeric doc values of {@code field}; empty unless its type is {@code SORTED_NUMERIC}. */
    @Nullable
    SortedNumericCursor sortedNumericDocValues(String field) throws IOException;

    /** The points of {@code field}; empty without, as before Lucene 6. */
    @Nullable
    PointsSource points(String field) throws IOException;

    /** The KNN vectors of {@code field}; empty without, as before Lucene 9. */
    @Nullable
    VectorCursor vectors(String field) throws IOException;

    /** Gives {@code sink} the stored values of document {@code doc}, in the order they are stored. */
    void storedFields(int doc, BiConsumer<String, RuntimeIndex.StoredValue> sink) throws IOException;

    /** The term vectors of document {@code doc}, by field number; empty without. */
    List<TermVectorField> termVectors(int doc) throws IOException;

    /**
     * A field of the segment.
     *
     * @param pointIndexDimensionCount the dimensions its BKD tree is built on, at most {@code
     *     pointDimensionCount}; the same before Lucene 8.6, which indexed them all
     * @param vectors its KNN vectors; empty without
     * @param softDeletes whether it is the segment's soft-deletes field (Lucene 7.4 and later)
     * @param parent whether it is the segment's parent field of document blocks (Lucene 9.11 and later)
     */
    record FieldSpec(
            String name,
            int number,
            RuntimeIndex.IndexOptions indexOptions,
            boolean hasNorms,
            boolean hasPayloads,
            boolean hasTermVectors,
            RuntimeIndex.DocValuesType docValuesType,
            int pointDimensionCount,
            int pointIndexDimensionCount,
            int pointNumBytes,
            RuntimeIndex.@Nullable VectorFormat vectors,
            boolean softDeletes,
            boolean parent) {

        /** A field of a Lucene before 6, without points, vectors, soft deletes or a parent field. */
        public FieldSpec(
                String name,
                int number,
                RuntimeIndex.IndexOptions indexOptions,
                boolean hasNorms,
                boolean hasPayloads,
                boolean hasTermVectors,
                RuntimeIndex.DocValuesType docValuesType) {
            this(
                    name,
                    number,
                    indexOptions,
                    hasNorms,
                    hasPayloads,
                    hasTermVectors,
                    docValuesType,
                    0,
                    0,
                    0,
                    null,
                    false,
                    false);
        }
    }

    /** What an index sort compares. */
    enum SortType {
        STRING,
        INT,
        LONG,
        FLOAT,
        DOUBLE
    }

    /** Which of a document's values an index sort on a multi-valued field takes. */
    enum Selector {
        /** A single-valued field: Lucene's {@code SortField}. */
        NONE,
        MIN,
        MAX,
        MIDDLE_MIN,
        MIDDLE_MAX
    }

    /**
     * A field of an index sort (Lucene 6.2 and later).
     *
     * @param selector {@code NONE} for a {@code SortField}; otherwise a {@code SortedSetSortField}
     *     ({@code STRING}) or a {@code SortedNumericSortField}, which take {@code MIN} or {@code MAX}
     * @param missing the value of a document without one, for a number; empty for the default
     * @param missingLast for {@code STRING}, whether documents without a value sort last
     */
    record SortSpec(
            String field,
            SortType type,
            boolean reverse,
            Selector selector,
            @Nullable Number missing,
            boolean missingLast) {}

    /** A cursor over documents in increasing order. */
    interface DocCursor {

        /** The next document, or {@link #NO_MORE_DOCS}. */
        int nextDoc() throws IOException;
    }

    /** A number per document, for norms and numeric doc values. */
    interface NumericCursor extends DocCursor {

        /** The current document's value. */
        long longValue() throws IOException;
    }

    /** Bytes per document. */
    interface BinaryCursor extends DocCursor {

        /** The current document's value; the caller may keep it. */
        byte[] binaryValue() throws IOException;
    }

    /** An ordinal per document into a sorted dictionary of values. */
    interface SortedCursor extends DocCursor {

        /** The current document's ordinal. */
        int ordValue() throws IOException;

        /** The values in the dictionary. */
        int valueCount();

        /** The value of ordinal {@code ord}; any ordinal, in any order. The caller may keep it. */
        byte[] lookupOrd(int ord) throws IOException;
    }

    /** Ordinals per document into a sorted dictionary of values. */
    interface SortedSetCursor extends DocCursor {

        /** The current document's ordinals, ascending, at least one. */
        long[] ords() throws IOException;

        /** The values in the dictionary. */
        long valueCount();

        /** The value of ordinal {@code ord}; any ordinal, in any order. The caller may keep it. */
        byte[] lookupOrd(long ord) throws IOException;
    }

    /** Numbers per document. */
    interface SortedNumericCursor extends DocCursor {

        /** The current document's values, ascending, at least one. */
        long[] values() throws IOException;
    }

    /** The terms of a field, in term order. */
    interface TermsCursor {

        /** The next term, or empty after the last; the caller may keep it. */
        byte @Nullable [] next() throws IOException;

        /** The documents with the current term. */
        int docFreq() throws IOException;

        /** The occurrences of the current term; {@code docFreq} without freqs. */
        long totalTermFreq() throws IOException;

        /** The postings of the current term, with what the field's index options hold. */
        PostingsCursor postings() throws IOException;
    }

    /**
     * The postings of a term. Without freqs, {@link #freq()} is 1; without positions, {@link
     * #nextPosition()} isn't called; without offsets, they are -1; without a payload, it is empty.
     */
    interface PostingsCursor extends DocCursor {

        int freq() throws IOException;

        /** The next of the current document's {@link #freq()} positions. */
        int nextPosition() throws IOException;

        int startOffset() throws IOException;

        int endOffset() throws IOException;

        /** The payload of the current position; empty without one. The caller may keep it. */
        byte @Nullable [] payload() throws IOException;
    }

    /** The points of a field. */
    interface PointsSource {

        /** The points, deleted documents included. */
        long size();

        /** The documents with a point. */
        int docCount();

        /** The smallest value of each dimension, packed. */
        byte[] minPackedValue();

        /** The largest value of each dimension, packed. */
        byte[] maxPackedValue();

        /** Gives {@code visitor} every point, in no particular order. */
        void visit(PointVisitor visitor) throws IOException;
    }

    /** Takes a point. */
    @FunctionalInterface
    interface PointVisitor {

        /** A point of document {@code doc}; the caller may not keep {@code packedValue}. */
        void visit(int doc, byte[] packedValue) throws IOException;
    }

    /** The KNN vectors of a field, a vector per document that has one. */
    interface VectorCursor extends DocCursor {

        /** The documents with a vector. */
        int size();

        /** The current document's vector; the caller may keep it. */
        RuntimeIndex.Vector vectorValue() throws IOException;
    }

    /**
     * A field of a document's term vectors.
     *
     * @param terms in term order; a position is empty without positions, an offset without offsets
     */
    record TermVectorField(
            String field, boolean positions, boolean offsets, boolean payloads, List<Documents.VectorTerm> terms) {}
}
