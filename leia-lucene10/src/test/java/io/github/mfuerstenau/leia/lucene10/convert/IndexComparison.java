package io.github.mfuerstenau.leia.lucene10.convert;

import static org.assertj.core.api.Assertions.assertThat;

import java.io.IOException;
import java.util.ArrayList;
import java.util.HexFormat;
import java.util.List;
import org.apache.lucene.index.BinaryDocValues;
import org.apache.lucene.index.ByteVectorValues;
import org.apache.lucene.index.DocValuesType;
import org.apache.lucene.index.FieldInfo;
import org.apache.lucene.index.FieldInfos;
import org.apache.lucene.index.FloatVectorValues;
import org.apache.lucene.index.IndexOptions;
import org.apache.lucene.index.IndexReader;
import org.apache.lucene.index.KnnVectorValues;
import org.apache.lucene.index.LeafReader;
import org.apache.lucene.index.LeafReaderContext;
import org.apache.lucene.index.NumericDocValues;
import org.apache.lucene.index.PointValues;
import org.apache.lucene.index.PostingsEnum;
import org.apache.lucene.index.SortedDocValues;
import org.apache.lucene.index.SortedNumericDocValues;
import org.apache.lucene.index.SortedSetDocValues;
import org.apache.lucene.index.StoredFieldVisitor;
import org.apache.lucene.index.Terms;
import org.apache.lucene.index.TermsEnum;
import org.apache.lucene.index.VectorEncoding;
import org.apache.lucene.search.DocIdSetIterator;
import org.apache.lucene.util.Bits;
import org.apache.lucene.util.BytesRef;

/**
 * Compares an index with its copy, document by document: the copy has the live documents of the
 * source in the same order (ADR 0134). Everything a field holds is written out as lines, so a
 * difference shows where it is.
 */
final class IndexComparison {

    private IndexComparison() {}

    /** Asserts that {@code copy} holds what the live documents of {@code source} hold. */
    static void assertSameContent(IndexReader source, IndexReader copy, boolean norms) throws IOException {
        assertThat(copy.numDocs()).isEqualTo(source.numDocs());
        assertThat(copy.maxDoc()).isEqualTo(source.numDocs());
        assertThat(describe(copy, norms)).isEqualTo(describe(source, norms));
    }

    /** Every live document's content, as lines, numbered as the copy numbers them. */
    static List<String> describe(IndexReader reader, boolean norms) throws IOException {
        List<String> lines = new ArrayList<>();
        int newDoc = 0;
        for (LeafReaderContext context : reader.leaves()) {
            LeafReader leaf = context.reader();
            Bits live = leaf.getLiveDocs();
            int[] map = new int[leaf.maxDoc()];
            for (int doc = 0; doc < leaf.maxDoc(); doc++) {
                map[doc] = live == null || live.get(doc) ? newDoc++ : -1;
            }
            FieldInfos infos = leaf.getFieldInfos();
            for (int doc = 0; doc < leaf.maxDoc(); doc++) {
                if (map[doc] >= 0) {
                    stored(leaf, doc, map[doc], lines);
                    termVectors(leaf, doc, map[doc], lines);
                }
            }
            for (FieldInfo info : infos) {
                if (info.getIndexOptions() != IndexOptions.NONE) {
                    postings(leaf, info, map, lines);
                    if (norms && info.hasNorms()) {
                        numbers("norm", info.name, leaf.getNormValues(info.name), map, lines);
                    }
                }
                docValues(leaf, info, map, lines);
                if (info.getPointDimensionCount() > 0) {
                    points(leaf, info, map, lines);
                }
                if (info.getVectorDimension() > 0) {
                    vectors(leaf, info, map, lines);
                }
            }
        }
        lines.sort(null);
        return lines;
    }

    private static void stored(LeafReader leaf, int doc, int newDoc, List<String> lines) throws IOException {
        List<String> values = new ArrayList<>();
        leaf.storedFields().document(doc, new StoredFieldVisitor() {
            @Override
            public Status needsField(FieldInfo fieldInfo) {
                return Status.YES;
            }

            @Override
            public void binaryField(FieldInfo fieldInfo, byte[] value) {
                values.add(fieldInfo.name + "=bytes:" + HexFormat.of().formatHex(value));
            }

            @Override
            public void stringField(FieldInfo fieldInfo, String value) {
                values.add(fieldInfo.name + "=" + value);
            }

            @Override
            public void intField(FieldInfo fieldInfo, int value) {
                values.add(fieldInfo.name + "=int:" + value);
            }

            @Override
            public void longField(FieldInfo fieldInfo, long value) {
                values.add(fieldInfo.name + "=long:" + value);
            }

            @Override
            public void floatField(FieldInfo fieldInfo, float value) {
                values.add(fieldInfo.name + "=float:" + value);
            }

            @Override
            public void doubleField(FieldInfo fieldInfo, double value) {
                values.add(fieldInfo.name + "=double:" + value);
            }
        });
        lines.add("stored " + newDoc + " " + values);
    }

    private static void termVectors(LeafReader leaf, int doc, int newDoc, List<String> lines) throws IOException {
        var vectors = leaf.termVectors().get(doc);
        if (vectors == null) {
            return;
        }
        for (String field : vectors) {
            Terms terms = vectors.terms(field);
            TermsEnum it = terms.iterator();
            PostingsEnum postings = null;
            for (BytesRef term = it.next(); term != null; term = it.next()) {
                postings = it.postings(postings, PostingsEnum.ALL);
                postings.nextDoc();
                lines.add("vector " + newDoc + " " + field + " " + hex(term) + " " + occurrences(postings, terms));
            }
        }
    }

    private static void postings(LeafReader leaf, FieldInfo info, int[] map, List<String> lines) throws IOException {
        Terms terms = leaf.terms(info.name);
        if (terms == null) {
            return;
        }
        TermsEnum it = terms.iterator();
        PostingsEnum postings = null;
        for (BytesRef term = it.next(); term != null; term = it.next()) {
            postings = it.postings(postings, PostingsEnum.ALL);
            for (int doc = postings.nextDoc(); doc != DocIdSetIterator.NO_MORE_DOCS; doc = postings.nextDoc()) {
                if (map[doc] >= 0) {
                    lines.add("posting " + info.name + " " + hex(term) + " " + map[doc] + " "
                            + occurrences(postings, terms));
                }
            }
        }
    }

    private static String occurrences(PostingsEnum postings, Terms terms) throws IOException {
        if (!terms.hasFreqs()) {
            return "";
        }
        StringBuilder out = new StringBuilder("freq " + postings.freq());
        if (terms.hasPositions() || terms.hasOffsets()) {
            for (int i = 0; i < postings.freq(); i++) {
                int position = postings.nextPosition();
                out.append(" @").append(terms.hasPositions() ? position : -1);
                if (terms.hasOffsets()) {
                    out.append('[')
                            .append(postings.startOffset())
                            .append(',')
                            .append(postings.endOffset())
                            .append(']');
                }
                BytesRef payload = terms.hasPayloads() ? postings.getPayload() : null;
                if (payload != null && payload.length > 0) {
                    out.append(" p").append(hex(payload));
                }
            }
        }
        return out.toString();
    }

    private static void docValues(LeafReader leaf, FieldInfo info, int[] map, List<String> lines) throws IOException {
        DocValuesType type = info.getDocValuesType();
        switch (type) {
            case NUMERIC -> numbers("numeric", info.name, leaf.getNumericDocValues(info.name), map, lines);
            case BINARY -> {
                BinaryDocValues values = leaf.getBinaryDocValues(info.name);
                for (int doc = values.nextDoc(); doc != DocIdSetIterator.NO_MORE_DOCS; doc = values.nextDoc()) {
                    if (map[doc] >= 0) {
                        lines.add("binary " + info.name + " " + map[doc] + " " + hex(values.binaryValue()));
                    }
                }
            }
            case SORTED -> {
                SortedDocValues values = leaf.getSortedDocValues(info.name);
                for (int doc = values.nextDoc(); doc != DocIdSetIterator.NO_MORE_DOCS; doc = values.nextDoc()) {
                    if (map[doc] >= 0) {
                        lines.add("sorted " + info.name + " " + map[doc] + " "
                                + hex(values.lookupOrd(values.ordValue())));
                    }
                }
            }
            case SORTED_SET -> {
                SortedSetDocValues values = leaf.getSortedSetDocValues(info.name);
                for (int doc = values.nextDoc(); doc != DocIdSetIterator.NO_MORE_DOCS; doc = values.nextDoc()) {
                    List<String> all = new ArrayList<>();
                    for (int i = 0; i < values.docValueCount(); i++) {
                        all.add(hex(values.lookupOrd(values.nextOrd())));
                    }
                    if (map[doc] >= 0) {
                        lines.add("sortedSet " + info.name + " " + map[doc] + " " + all);
                    }
                }
            }
            case SORTED_NUMERIC -> {
                SortedNumericDocValues values = leaf.getSortedNumericDocValues(info.name);
                for (int doc = values.nextDoc(); doc != DocIdSetIterator.NO_MORE_DOCS; doc = values.nextDoc()) {
                    List<Long> all = new ArrayList<>();
                    for (int i = 0; i < values.docValueCount(); i++) {
                        all.add(values.nextValue());
                    }
                    if (map[doc] >= 0) {
                        lines.add("sortedNumeric " + info.name + " " + map[doc] + " " + all);
                    }
                }
            }
            case NONE -> {
                // No doc values.
            }
        }
    }

    private static void numbers(String kind, String field, NumericDocValues values, int[] map, List<String> lines)
            throws IOException {
        for (int doc = values.nextDoc(); doc != DocIdSetIterator.NO_MORE_DOCS; doc = values.nextDoc()) {
            if (map[doc] >= 0) {
                lines.add(kind + " " + field + " " + map[doc] + " " + values.longValue());
            }
        }
    }

    private static void points(LeafReader leaf, FieldInfo info, int[] map, List<String> lines) throws IOException {
        PointValues values = leaf.getPointValues(info.name);
        if (values == null) {
            return;
        }
        values.getPointTree().visitDocValues(new PointValues.IntersectVisitor() {
            @Override
            public void visit(int docID) {
                throw new IllegalStateException();
            }

            @Override
            public void visit(int docID, byte[] packedValue) {
                if (map[docID] >= 0) {
                    lines.add("point " + info.name + " " + map[docID] + " "
                            + HexFormat.of().formatHex(packedValue));
                }
            }

            @Override
            public PointValues.Relation compare(byte[] minPackedValue, byte[] maxPackedValue) {
                return PointValues.Relation.CELL_CROSSES_QUERY;
            }
        });
    }

    private static void vectors(LeafReader leaf, FieldInfo info, int[] map, List<String> lines) throws IOException {
        if (info.getVectorEncoding() == VectorEncoding.BYTE) {
            ByteVectorValues values = leaf.getByteVectorValues(info.name);
            KnnVectorValues.DocIndexIterator it = values.iterator();
            for (int doc = it.nextDoc(); doc != DocIdSetIterator.NO_MORE_DOCS; doc = it.nextDoc()) {
                if (map[doc] >= 0) {
                    lines.add("vector " + info.name + " " + map[doc] + " "
                            + HexFormat.of().formatHex(values.vectorValue(it.index())));
                }
            }
        } else {
            FloatVectorValues values = leaf.getFloatVectorValues(info.name);
            KnnVectorValues.DocIndexIterator it = values.iterator();
            for (int doc = it.nextDoc(); doc != DocIdSetIterator.NO_MORE_DOCS; doc = it.nextDoc()) {
                if (map[doc] >= 0) {
                    lines.add("vector " + info.name + " " + map[doc] + " "
                            + java.util.Arrays.toString(values.vectorValue(it.index())));
                }
            }
        }
    }

    private static String hex(BytesRef bytes) {
        return HexFormat.of().formatHex(bytes.bytes, bytes.offset, bytes.offset + bytes.length);
    }
}
