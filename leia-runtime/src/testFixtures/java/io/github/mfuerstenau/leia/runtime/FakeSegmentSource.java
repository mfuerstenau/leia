package io.github.mfuerstenau.leia.runtime;

import io.github.mfuerstenau.leia.runtime.Documents.Position;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Iterator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.NavigableMap;
import java.util.TreeMap;
import java.util.TreeSet;
import java.util.function.BiConsumer;
import org.jspecify.annotations.Nullable;

/**
 * A segment in memory, built document by document, for the tests of a {@link Writer} (ADR 0134):
 * what a runtime's {@link SegmentSource} gives, without a Lucene.
 */
public final class FakeSegmentSource implements SegmentSource {

    private final String name;
    private final String luceneVersion;
    private final int maxDoc;
    private final int[] deleted;
    private final boolean termStats;
    private final List<FieldSpec> fields;
    private final List<SortSpec> indexSort;
    private final Map<String, NavigableMap<byte[], NavigableMap<Integer, Occurrences>>> postings;
    private final Map<String, NavigableMap<Integer, Long>> norms;
    private final Map<String, NavigableMap<Integer, Long>> numeric;
    private final Map<String, NavigableMap<Integer, byte[]>> binary;
    private final Map<String, NavigableMap<Integer, List<byte[]>>> sorted;
    private final Map<String, NavigableMap<Integer, long[]>> sortedNumeric;
    private final Map<String, List<Point>> points;
    private final Map<String, NavigableMap<Integer, RuntimeIndex.Vector>> vectors;
    private final Map<Integer, List<Stored>> stored;
    private final Map<Integer, List<TermVectorField>> termVectors;

    private FakeSegmentSource(Builder b) {
        name = b.name;
        luceneVersion = b.luceneVersion;
        maxDoc = b.maxDoc;
        deleted = b.deleted.stream().mapToInt(Integer::intValue).toArray();
        termStats = b.termStats;
        fields = List.copyOf(b.fields.values());
        indexSort = List.copyOf(b.indexSort);
        postings = b.postings;
        norms = b.norms;
        numeric = b.numeric;
        binary = b.binary;
        sorted = b.sorted;
        sortedNumeric = b.sortedNumeric;
        points = b.points;
        vectors = b.vectors;
        stored = b.stored;
        termVectors = b.termVectors;
    }

    /** A segment {@code name} of {@code maxDoc} documents. */
    public static Builder builder(String name, int maxDoc) {
        return new Builder(name, maxDoc);
    }

    /** UTF-8. */
    public static byte[] bytes(String text) {
        return text.getBytes(StandardCharsets.UTF_8);
    }

    @Override
    public String name() {
        return name;
    }

    @Override
    public String luceneVersion() {
        return luceneVersion;
    }

    @Override
    public int maxDoc() {
        return maxDoc;
    }

    @Override
    public int[] deletedDocs() {
        return deleted.clone();
    }

    @Override
    public List<FieldSpec> fields() {
        return fields;
    }

    @Override
    public List<SortSpec> indexSort() {
        return indexSort;
    }

    @Override
    public Map<String, String> diagnostics() {
        return Map.of("source", "fake");
    }

    @Override
    public RuntimeIndex.@Nullable TermStats termStats(String field) {
        NavigableMap<byte[], NavigableMap<Integer, Occurrences>> terms = postings.get(field);
        if (terms == null || !termStats) {
            return null;
        }
        TreeSet<Integer> docs = new TreeSet<>();
        long sumDocFreq = 0;
        long sumTotalTermFreq = 0;
        for (NavigableMap<Integer, Occurrences> term : terms.values()) {
            docs.addAll(term.keySet());
            sumDocFreq += term.size();
            sumTotalTermFreq +=
                    term.values().stream().mapToLong(Occurrences::freq).sum();
        }
        return new RuntimeIndex.TermStats(docs.size(), sumDocFreq, sumTotalTermFreq);
    }

    @Override
    public @Nullable TermsCursor terms(String field) {
        NavigableMap<byte[], NavigableMap<Integer, Occurrences>> terms = postings.get(field);
        if (terms == null) {
            return null;
        }
        Iterator<Map.Entry<byte[], NavigableMap<Integer, Occurrences>>> it =
                terms.entrySet().iterator();
        return new TermsCursor() {
            private Map.@Nullable Entry<byte[], NavigableMap<Integer, Occurrences>> current;

            @Override
            public byte @Nullable [] next() {
                current = it.hasNext() ? it.next() : null;
                return current == null ? null : current.getKey().clone();
            }

            private NavigableMap<Integer, Occurrences> docs() {
                if (current == null) {
                    throw new IllegalStateException("no current term");
                }
                return current.getValue();
            }

            @Override
            public int docFreq() {
                return docs().size();
            }

            @Override
            public long totalTermFreq() {
                return docs().values().stream().mapToLong(Occurrences::freq).sum();
            }

            @Override
            public PostingsCursor postings() {
                return new FakePostings(docs());
            }
        };
    }

    @Override
    public @Nullable NumericCursor norms(String field) {
        return numbers(norms.get(field));
    }

    @Override
    public @Nullable NumericCursor numericDocValues(String field) {
        return numbers(numeric.get(field));
    }

    private static @Nullable NumericCursor numbers(@Nullable NavigableMap<Integer, Long> values) {
        if (values == null) {
            return null;
        }
        Cursor<Long> cursor = new Cursor<>(values);
        return new NumericCursor() {
            @Override
            public int nextDoc() {
                return cursor.nextDoc();
            }

            @Override
            public long longValue() {
                return cursor.value();
            }
        };
    }

    @Override
    public @Nullable BinaryCursor binaryDocValues(String field) {
        NavigableMap<Integer, byte[]> values = binary.get(field);
        if (values == null) {
            return null;
        }
        Cursor<byte[]> cursor = new Cursor<>(values);
        return new BinaryCursor() {
            @Override
            public int nextDoc() {
                return cursor.nextDoc();
            }

            @Override
            public byte[] binaryValue() {
                return cursor.value().clone();
            }
        };
    }

    private boolean isType(String field, RuntimeIndex.DocValuesType type) {
        return fields.stream().anyMatch(f -> f.name().equals(field) && f.docValuesType() == type);
    }

    /** The sorted values of a field, as a dictionary. */
    private List<byte[]> dictionary(NavigableMap<Integer, List<byte[]>> values) {
        TreeSet<byte[]> terms = new TreeSet<>(Arrays::compareUnsigned);
        values.values().forEach(terms::addAll);
        return List.copyOf(terms);
    }

    private static long ord(List<byte[]> dictionary, byte[] value) {
        for (int i = 0; i < dictionary.size(); i++) {
            if (Arrays.equals(dictionary.get(i), value)) {
                return i;
            }
        }
        throw new IllegalStateException("not in the dictionary");
    }

    @Override
    public @Nullable SortedCursor sortedDocValues(String field) {
        NavigableMap<Integer, List<byte[]>> values = sorted.get(field);
        if (values == null || !isType(field, RuntimeIndex.DocValuesType.SORTED)) {
            return null;
        }
        List<byte[]> dictionary = dictionary(values);
        Cursor<List<byte[]>> cursor = new Cursor<>(values);
        return new SortedCursor() {
            @Override
            public int nextDoc() {
                return cursor.nextDoc();
            }

            @Override
            public int ordValue() {
                return (int) ord(dictionary, cursor.value().getFirst());
            }

            @Override
            public int valueCount() {
                return dictionary.size();
            }

            @Override
            public byte[] lookupOrd(int ord) {
                return dictionary.get(ord).clone();
            }
        };
    }

    @Override
    public @Nullable SortedSetCursor sortedSetDocValues(String field) {
        NavigableMap<Integer, List<byte[]>> values = sorted.get(field);
        if (values == null || !isType(field, RuntimeIndex.DocValuesType.SORTED_SET)) {
            return null;
        }
        List<byte[]> dictionary = dictionary(values);
        Cursor<List<byte[]>> cursor = new Cursor<>(values);
        return new SortedSetCursor() {
            @Override
            public int nextDoc() {
                return cursor.nextDoc();
            }

            @Override
            public long[] ords() {
                return cursor.value().stream()
                        .mapToLong(value -> ord(dictionary, value))
                        .distinct()
                        .sorted()
                        .toArray();
            }

            @Override
            public long valueCount() {
                return dictionary.size();
            }

            @Override
            public byte[] lookupOrd(long ord) {
                return dictionary.get((int) ord).clone();
            }
        };
    }

    @Override
    public @Nullable SortedNumericCursor sortedNumericDocValues(String field) {
        NavigableMap<Integer, long[]> values = sortedNumeric.get(field);
        if (values == null) {
            return null;
        }
        Cursor<long[]> cursor = new Cursor<>(values);
        return new SortedNumericCursor() {
            @Override
            public int nextDoc() {
                return cursor.nextDoc();
            }

            @Override
            public long[] values() {
                long[] values = cursor.value().clone();
                Arrays.sort(values);
                return values;
            }
        };
    }

    @Override
    public @Nullable PointsSource points(String field) {
        List<Point> all = points.get(field);
        if (all == null) {
            return null;
        }
        int length = all.getFirst().value().length;
        int bytesPerDim = fields.stream()
                .filter(f -> f.name().equals(field))
                .mapToInt(FieldSpec::pointNumBytes)
                .findFirst()
                .orElse(length);
        byte[] min = all.getFirst().value().clone();
        byte[] max = all.getFirst().value().clone();
        for (Point point : all) {
            for (int offset = 0; offset < length; offset += bytesPerDim) {
                int to = offset + bytesPerDim;
                if (Arrays.compareUnsigned(point.value(), offset, to, min, offset, to) < 0) {
                    System.arraycopy(point.value(), offset, min, offset, bytesPerDim);
                }
                if (Arrays.compareUnsigned(point.value(), offset, to, max, offset, to) > 0) {
                    System.arraycopy(point.value(), offset, max, offset, bytesPerDim);
                }
            }
        }
        return new PointsSource() {
            @Override
            public long size() {
                return all.size();
            }

            @Override
            public int docCount() {
                return (int) all.stream().mapToInt(Point::doc).distinct().count();
            }

            @Override
            public byte[] minPackedValue() {
                return min.clone();
            }

            @Override
            public byte[] maxPackedValue() {
                return max.clone();
            }

            @Override
            public void visit(PointVisitor visitor) throws java.io.IOException {
                for (Point point : all) {
                    visitor.visit(point.doc(), point.value().clone());
                }
            }
        };
    }

    @Override
    public @Nullable VectorCursor vectors(String field) {
        NavigableMap<Integer, RuntimeIndex.Vector> values = vectors.get(field);
        if (values == null) {
            return null;
        }
        Cursor<RuntimeIndex.Vector> cursor = new Cursor<>(values);
        return new VectorCursor() {
            @Override
            public int nextDoc() {
                return cursor.nextDoc();
            }

            @Override
            public int size() {
                return values.size();
            }

            @Override
            public RuntimeIndex.Vector vectorValue() {
                return switch (cursor.value()) {
                    case RuntimeIndex.Vector.Floats f ->
                        new RuntimeIndex.Vector.Floats(f.values().clone());
                    case RuntimeIndex.Vector.Bytes b ->
                        new RuntimeIndex.Vector.Bytes(b.values().clone());
                };
            }
        };
    }

    @Override
    public void storedFields(int doc, BiConsumer<String, RuntimeIndex.StoredValue> sink) {
        for (Stored value : stored.getOrDefault(doc, List.of())) {
            sink.accept(value.field(), value.value());
        }
    }

    @Override
    public List<TermVectorField> termVectors(int doc) {
        return termVectors.getOrDefault(doc, List.of());
    }

    private record Stored(String field, RuntimeIndex.StoredValue value) {}

    private record Point(int doc, byte[] value) {}

    /** A term's occurrences in a document: its positions, or only a freq without them. */
    private record Occurrences(int freq, List<Position> positions) {}

    /** Goes through the documents of a map in order. */
    private static final class Cursor<T> {
        private final Iterator<Map.Entry<Integer, T>> it;
        private Map.@Nullable Entry<Integer, T> current;

        Cursor(NavigableMap<Integer, T> values) {
            it = values.entrySet().iterator();
        }

        int nextDoc() {
            current = it.hasNext() ? it.next() : null;
            return current == null ? NO_MORE_DOCS : current.getKey();
        }

        T value() {
            if (current == null) {
                throw new IllegalStateException("not on a document");
            }
            return current.getValue();
        }
    }

    private static final class FakePostings implements PostingsCursor {
        private final Cursor<Occurrences> docs;
        private int position = -1;

        FakePostings(NavigableMap<Integer, Occurrences> docs) {
            this.docs = new Cursor<>(docs);
        }

        @Override
        public int nextDoc() {
            position = -1;
            return docs.nextDoc();
        }

        @Override
        public int freq() {
            return docs.value().freq();
        }

        private Position current() {
            return docs.value().positions().get(position);
        }

        @Override
        public int nextPosition() {
            position++;
            Integer at = current().position();
            return at == null ? -1 : at;
        }

        @Override
        public int startOffset() {
            Integer offset = current().startOffset();
            return offset == null ? -1 : offset;
        }

        @Override
        public int endOffset() {
            Integer offset = current().endOffset();
            return offset == null ? -1 : offset;
        }

        @Override
        public byte @Nullable [] payload() {
            byte[] payload = current().payload();
            return payload == null ? null : payload.clone();
        }
    }

    /** Builds a {@link FakeSegmentSource}. */
    public static final class Builder {
        private final String name;
        private final int maxDoc;
        private String luceneVersion = "10.0.0";
        private boolean termStats = true;
        private final TreeSet<Integer> deleted = new TreeSet<>();
        private final Map<String, FieldSpec> fields = new LinkedHashMap<>();
        private final List<SortSpec> indexSort = new ArrayList<>();
        private final Map<String, NavigableMap<byte[], NavigableMap<Integer, Occurrences>>> postings =
                new LinkedHashMap<>();
        private final Map<String, NavigableMap<Integer, Long>> norms = new LinkedHashMap<>();
        private final Map<String, NavigableMap<Integer, Long>> numeric = new LinkedHashMap<>();
        private final Map<String, NavigableMap<Integer, byte[]>> binary = new LinkedHashMap<>();
        private final Map<String, NavigableMap<Integer, List<byte[]>>> sorted = new LinkedHashMap<>();
        private final Map<String, NavigableMap<Integer, long[]>> sortedNumeric = new LinkedHashMap<>();
        private final Map<String, List<Point>> points = new LinkedHashMap<>();
        private final Map<String, NavigableMap<Integer, RuntimeIndex.Vector>> vectors = new LinkedHashMap<>();
        private final Map<Integer, List<Stored>> stored = new TreeMap<>();
        private final Map<Integer, List<TermVectorField>> termVectors = new TreeMap<>();

        private Builder(String name, int maxDoc) {
            this.name = name;
            this.maxDoc = maxDoc;
        }

        public Builder luceneVersion(String version) {
            luceneVersion = version;
            return this;
        }

        /** A field; its number is its place among the fields. */
        public Builder field(FieldSpec field) {
            fields.put(field.name(), field);
            return this;
        }

        /** No postings statistics, as a Lucene before 4.0 keeps none per segment. */
        public Builder withoutTermStats() {
            termStats = false;
            return this;
        }

        public Builder delete(int doc) {
            deleted.add(doc);
            return this;
        }

        public Builder sort(SortSpec sort) {
            indexSort.add(sort);
            return this;
        }

        private NavigableMap<Integer, Occurrences> term(String field, String term) {
            return term(field, bytes(term));
        }

        private NavigableMap<Integer, Occurrences> term(String field, byte[] term) {
            return postings.computeIfAbsent(field, _ -> new TreeMap<>(Arrays::compareUnsigned))
                    .computeIfAbsent(term.clone(), _ -> new TreeMap<>());
        }

        /** {@code term}, any bytes, occurs {@code freq} times in {@code doc}, without positions. */
        public Builder posting(String field, byte[] term, int doc, int freq) {
            term(field, term).put(doc, new Occurrences(freq, List.of()));
            return this;
        }

        /** {@code term} occurs {@code freq} times in {@code doc}, without positions. */
        public Builder posting(String field, String term, int doc, int freq) {
            term(field, term).put(doc, new Occurrences(freq, List.of()));
            return this;
        }

        /** {@code term} occurs in {@code doc} at {@code positions}. */
        public Builder posting(String field, String term, int doc, Position... positions) {
            term(field, term).put(doc, new Occurrences(positions.length, List.of(positions)));
            return this;
        }

        public Builder norm(String field, int doc, long value) {
            norms.computeIfAbsent(field, _ -> new TreeMap<>()).put(doc, value);
            return this;
        }

        public Builder numeric(String field, int doc, long value) {
            numeric.computeIfAbsent(field, _ -> new TreeMap<>()).put(doc, value);
            return this;
        }

        public Builder binary(String field, int doc, byte[] value) {
            binary.computeIfAbsent(field, _ -> new TreeMap<>()).put(doc, value.clone());
            return this;
        }

        /** A value of a {@code SORTED} or {@code SORTED_SET} field, as its field says. */
        public Builder sorted(String field, int doc, String... values) {
            List<byte[]> all =
                    sorted.computeIfAbsent(field, _ -> new TreeMap<>()).computeIfAbsent(doc, _ -> new ArrayList<>());
            for (String value : values) {
                all.add(bytes(value));
            }
            return this;
        }

        public Builder sortedNumeric(String field, int doc, long... values) {
            sortedNumeric.computeIfAbsent(field, _ -> new TreeMap<>()).put(doc, values.clone());
            return this;
        }

        public Builder point(String field, int doc, byte[] packedValue) {
            points.computeIfAbsent(field, _ -> new ArrayList<>()).add(new Point(doc, packedValue.clone()));
            return this;
        }

        public Builder vector(String field, int doc, RuntimeIndex.Vector vector) {
            vectors.computeIfAbsent(field, _ -> new TreeMap<>()).put(doc, vector);
            return this;
        }

        public Builder stored(int doc, String field, RuntimeIndex.StoredValue value) {
            stored.computeIfAbsent(doc, _ -> new ArrayList<>()).add(new Stored(field, value));
            return this;
        }

        public Builder termVector(int doc, TermVectorField field) {
            termVectors.computeIfAbsent(doc, _ -> new ArrayList<>()).add(field);
            return this;
        }

        public FakeSegmentSource build() {
            return new FakeSegmentSource(this);
        }
    }
}
