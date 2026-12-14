package io.github.mfuerstenau.leia.server.convert;

import static org.assertj.core.api.Assertions.assertThat;

import io.github.mfuerstenau.leia.protocol.convert.ConvertDocValuesKind;
import io.github.mfuerstenau.leia.runtime.FakeSegmentSource;
import io.github.mfuerstenau.leia.runtime.RuntimeIndex;
import io.github.mfuerstenau.leia.runtime.RuntimeIndex.DocValuesType;
import io.github.mfuerstenau.leia.runtime.SegmentSource;
import io.github.mfuerstenau.leia.server.job.ScanProgress;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.concurrent.atomic.AtomicInteger;
import org.junit.jupiter.api.Test;

class DerivingSegmentTest {

    private static SegmentSource.FieldSpec indexed(String name, int number) {
        return new SegmentSource.FieldSpec(
                name, number, RuntimeIndex.IndexOptions.DOCS, false, false, false, DocValuesType.NONE);
    }

    private static SegmentSource.FieldSpec stored(String name, int number) {
        return new SegmentSource.FieldSpec(
                name, number, RuntimeIndex.IndexOptions.NONE, false, false, false, DocValuesType.NONE);
    }

    private static final SegmentSource SOURCE = FakeSegmentSource.builder("_0", 3)
            .field(indexed("id", 0))
            .field(stored("body", 1))
            .field(indexed("n", 2))
            .posting("id", "b", 0, 1)
            .posting("id", "a", 1, 1)
            .posting("n", "7", 2, 1)
            .stored(0, "body", new RuntimeIndex.StoredValue.Text("hello"))
            .build();

    @Test
    void theFieldItselfGetsTheDocValues() throws IOException {
        DerivingSegment.Tally tally = new DerivingSegment.Tally();
        SegmentSource derived = new DerivingSegment(
                SOURCE,
                List.of(new DerivingSegment.Derivation("id", ConvertDocValuesKind.SORTED, "id")),
                tally,
                ScanProgress.NONE);

        assertThat(derived.fields())
                .extracting(SegmentSource.FieldSpec::name, SegmentSource.FieldSpec::docValuesType)
                .containsExactly(
                        org.assertj.core.groups.Tuple.tuple("id", DocValuesType.SORTED),
                        org.assertj.core.groups.Tuple.tuple("body", DocValuesType.NONE),
                        org.assertj.core.groups.Tuple.tuple("n", DocValuesType.NONE));
        assertThat(derived.fields().getFirst().indexOptions()).isEqualTo(RuntimeIndex.IndexOptions.DOCS);
        SegmentSource.SortedCursor cursor = derived.sortedDocValues("id");
        assertThat(cursor).isNotNull();
        assertThat(cursor.nextDoc()).isZero();
        assertThat(new String(cursor.lookupOrd(cursor.ordValue()), StandardCharsets.UTF_8))
                .isEqualTo("b");
        assertThat(derived.terms("id")).as("the terms stay").isNotNull();
        assertThat(tally.counts("id")).isEqualTo(new TermValues.Counts(2, 0, 0));
    }

    @Test
    void aNewNameIsAFieldOfDocValuesAlone() throws IOException {
        DerivingSegment.Tally tally = new DerivingSegment.Tally();
        SegmentSource derived = new DerivingSegment(
                SOURCE,
                List.of(new DerivingSegment.Derivation("n", ConvertDocValuesKind.LONG, "n_dv")),
                tally,
                ScanProgress.NONE);

        assertThat(derived.fields()).hasSize(4);
        SegmentSource.FieldSpec added = derived.fields().getLast();
        assertThat(added.name()).isEqualTo("n_dv");
        assertThat(added.number()).isEqualTo(3);
        assertThat(added.indexOptions()).isEqualTo(RuntimeIndex.IndexOptions.NONE);
        assertThat(added.docValuesType()).isEqualTo(DocValuesType.NUMERIC);
        assertThat(derived.fields().get(2).docValuesType())
                .as("the field derived from keeps its schema")
                .isEqualTo(DocValuesType.NONE);
        SegmentSource.NumericCursor cursor = derived.numericDocValues("n_dv");
        assertThat(cursor).isNotNull();
        assertThat(cursor.nextDoc()).isEqualTo(2);
        assertThat(cursor.longValue()).isEqualTo(7);
        assertThat(derived.numericDocValues("n")).isNull();
        assertThat(derived.terms("n_dv")).isNull();
        assertThat(tally.counts("n_dv")).isEqualTo(new TermValues.Counts(1, 0, 0));
    }

    @Test
    void aSegmentWithoutTheFieldGetsNothing() {
        SegmentSource other =
                FakeSegmentSource.builder("_1", 1).field(stored("body", 0)).build();
        SegmentSource derived = new DerivingSegment(
                other,
                List.of(new DerivingSegment.Derivation("id", ConvertDocValuesKind.SORTED, "id_dv")),
                new DerivingSegment.Tally(),
                ScanProgress.NONE);

        assertThat(derived.fields()).extracting(SegmentSource.FieldSpec::name).containsExactly("body");
    }

    @Test
    void everythingElseIsTheSourcesAndOneFieldIsDerivedOnce() throws IOException {
        AtomicInteger reads = new AtomicInteger();
        SegmentSource counting = new CountingSource(SOURCE, reads);
        DerivingSegment.Tally tally = new DerivingSegment.Tally();
        SegmentSource derived = new DerivingSegment(
                counting,
                List.of(new DerivingSegment.Derivation("id", ConvertDocValuesKind.SORTED, "id")),
                tally,
                ScanProgress.NONE);

        derived.sortedDocValues("id");
        derived.sortedDocValues("id");
        derived.sortedDocValues("id");

        assertThat(reads.get())
                .as("the bridges ask for a field's values more than once")
                .isEqualTo(1);
        assertThat(tally.counts("id").documents()).as("and it counts once").isEqualTo(2);
        assertThat(derived.name()).isEqualTo("_0");
        assertThat(derived.maxDoc()).isEqualTo(3);
        StringBuilder stored = new StringBuilder();
        derived.storedFields(0, (field, value) -> stored.append(field));
        assertThat(stored).hasToString("body");
    }

    /** A source that counts the reads of its terms. */
    private record CountingSource(SegmentSource source, AtomicInteger reads) implements SegmentSource {
        @Override
        public String name() {
            return source.name();
        }

        @Override
        public String luceneVersion() {
            return source.luceneVersion();
        }

        @Override
        public int maxDoc() {
            return source.maxDoc();
        }

        @Override
        public int[] deletedDocs() throws IOException {
            return source.deletedDocs();
        }

        @Override
        public List<FieldSpec> fields() {
            return source.fields();
        }

        @Override
        public List<SortSpec> indexSort() {
            return source.indexSort();
        }

        @Override
        public java.util.Map<String, String> diagnostics() {
            return source.diagnostics();
        }

        @Override
        public RuntimeIndex.@org.jspecify.annotations.Nullable TermStats termStats(String field) throws IOException {
            return source.termStats(field);
        }

        @Override
        public @org.jspecify.annotations.Nullable TermsCursor terms(String field) throws IOException {
            reads.incrementAndGet();
            return source.terms(field);
        }

        @Override
        public @org.jspecify.annotations.Nullable NumericCursor norms(String field) throws IOException {
            return source.norms(field);
        }

        @Override
        public @org.jspecify.annotations.Nullable NumericCursor numericDocValues(String field) throws IOException {
            return source.numericDocValues(field);
        }

        @Override
        public @org.jspecify.annotations.Nullable BinaryCursor binaryDocValues(String field) throws IOException {
            return source.binaryDocValues(field);
        }

        @Override
        public @org.jspecify.annotations.Nullable SortedCursor sortedDocValues(String field) throws IOException {
            return source.sortedDocValues(field);
        }

        @Override
        public @org.jspecify.annotations.Nullable SortedSetCursor sortedSetDocValues(String field) throws IOException {
            return source.sortedSetDocValues(field);
        }

        @Override
        public @org.jspecify.annotations.Nullable SortedNumericCursor sortedNumericDocValues(String field)
                throws IOException {
            return source.sortedNumericDocValues(field);
        }

        @Override
        public @org.jspecify.annotations.Nullable PointsSource points(String field) throws IOException {
            return source.points(field);
        }

        @Override
        public @org.jspecify.annotations.Nullable VectorCursor vectors(String field) throws IOException {
            return source.vectors(field);
        }

        @Override
        public void storedFields(int doc, java.util.function.BiConsumer<String, RuntimeIndex.StoredValue> sink)
                throws IOException {
            source.storedFields(doc, sink);
        }

        @Override
        public List<TermVectorField> termVectors(int doc) throws IOException {
            return source.termVectors(doc);
        }
    }
}
