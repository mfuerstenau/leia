package io.github.mfuerstenau.leia.runtime.support;

import static io.github.mfuerstenau.leia.runtime.RuntimeIndex.DocValuesType.NONE;
import static io.github.mfuerstenau.leia.runtime.RuntimeIndex.DocValuesType.NUMERIC;
import static io.github.mfuerstenau.leia.runtime.RuntimeIndex.DocValuesType.SORTED;
import static io.github.mfuerstenau.leia.runtime.RuntimeIndex.IndexOptions.DOCS;
import static io.github.mfuerstenau.leia.runtime.RuntimeIndex.IndexOptions.DOCS_AND_FREQS;
import static io.github.mfuerstenau.leia.runtime.RuntimeIndex.IndexOptions.DOCS_AND_FREQS_AND_POSITIONS;
import static io.github.mfuerstenau.leia.runtime.RuntimeIndex.IndexOptions.DOCS_AND_FREQS_AND_POSITIONS_AND_OFFSETS;
import static org.assertj.core.api.Assertions.assertThat;

import io.github.mfuerstenau.leia.runtime.RuntimeIndex;
import io.github.mfuerstenau.leia.runtime.SegmentSource.FieldSpec;
import io.github.mfuerstenau.leia.runtime.SegmentSource.Selector;
import io.github.mfuerstenau.leia.runtime.SegmentSource.SortSpec;
import io.github.mfuerstenau.leia.runtime.SegmentSource.SortType;
import io.github.mfuerstenau.leia.runtime.Writer;
import java.util.List;
import org.junit.jupiter.api.Test;

class FieldUnionTest {

    private static final SortSpec BY_ID = new SortSpec("id", SortType.LONG, false, Selector.NONE, null, false);

    private static FieldSpec text(String name, int number, RuntimeIndex.IndexOptions options, boolean norms) {
        return new FieldSpec(name, number, options, norms, false, false, NONE);
    }

    private static FieldSpec stored(String name, int number) {
        return new FieldSpec(name, number, RuntimeIndex.IndexOptions.NONE, false, false, false, NONE);
    }

    private static FieldSpec docValues(String name, int number, RuntimeIndex.DocValuesType type) {
        return new FieldSpec(name, number, RuntimeIndex.IndexOptions.NONE, false, false, false, type);
    }

    private static FieldSpec point(String name, int number, int dims, int bytes) {
        return new FieldSpec(
                name,
                number,
                RuntimeIndex.IndexOptions.NONE,
                false,
                false,
                false,
                NONE,
                dims,
                dims,
                bytes,
                null,
                false,
                false);
    }

    private static FieldUnion.Segment segment(String name, FieldSpec... fields) {
        return new FieldUnion.Segment(name, List.of(fields), List.of());
    }

    @Test
    void sameFieldsInEverySegmentAreKeptAsTheyAre() {
        Writer.Plan plan = FieldUnion.plan(List.of(
                segment("_0", text("body", 0, DOCS_AND_FREQS_AND_POSITIONS, true), stored("id", 1)),
                segment("_1", text("body", 0, DOCS_AND_FREQS_AND_POSITIONS, true), stored("id", 1))));

        assertThat(plan.errors()).isEmpty();
        assertThat(plan.changes()).isEmpty();
        assertThat(plan.fields()).containsExactly(text("body", 0, DOCS_AND_FREQS_AND_POSITIONS, true), stored("id", 1));
    }

    @Test
    void fieldsAreNumberedAnewInTheOrderTheyFirstAppear() {
        // Before Lucene 4, every segment numbered its fields itself.
        Writer.Plan plan = FieldUnion.plan(List.of(
                segment("_0", stored("title", 0), stored("id", 1)),
                segment("_1", stored("id", 0), stored("body", 1), stored("title", 2))));

        assertThat(plan.fields()).extracting(FieldSpec::name).containsExactly("title", "id", "body");
        assertThat(plan.fields()).extracting(FieldSpec::number).containsExactly(0, 1, 2);
    }

    @Test
    void indexOptionsGoDownToTheLeastASegmentIndexes() {
        Writer.Plan plan = FieldUnion.plan(List.of(
                segment("_0", text("body", 0, DOCS_AND_FREQS_AND_POSITIONS_AND_OFFSETS, true)),
                segment("_1", text("body", 0, DOCS_AND_FREQS, true)),
                segment("_2", text("body", 0, DOCS_AND_FREQS_AND_POSITIONS, true))));

        assertThat(plan.fields())
                .singleElement()
                .extracting(FieldSpec::indexOptions)
                .isEqualTo(DOCS_AND_FREQS);
        assertThat(plan.changes())
                .containsExactly(
                        Writer.Change.postings(
                                "body",
                                "_0",
                                "_1",
                                List.of(Writer.Part.POSITIONS, Writer.Part.OFFSETS),
                                DOCS_AND_FREQS),
                        Writer.Change.postings("body", "_2", "_1", List.of(Writer.Part.POSITIONS), DOCS_AND_FREQS));
    }

    @Test
    void aSegmentThatDoesntIndexAFieldDoesntLowerItsIndexOptions() {
        Writer.Plan plan =
                FieldUnion.plan(List.of(segment("_0", stored("body", 0)), segment("_1", text("body", 0, DOCS, false))));

        assertThat(plan.fields())
                .singleElement()
                .extracting(FieldSpec::indexOptions)
                .isEqualTo(DOCS);
        assertThat(plan.changes()).isEmpty();
    }

    @Test
    void normsAreDroppedIfASegmentOmitsThem() {
        Writer.Plan plan = FieldUnion.plan(List.of(
                segment("_0", text("body", 0, DOCS_AND_FREQS, true)),
                segment("_1", text("body", 0, DOCS_AND_FREQS, false))));

        assertThat(plan.fields())
                .singleElement()
                .extracting(FieldSpec::hasNorms)
                .isEqualTo(false);
        assertThat(plan.changes()).containsExactly(Writer.Change.norms("body", "_0", "_1"));
    }

    @Test
    void payloadsAndTermVectorsAreKeptIfAnySegmentHasThem() {
        FieldSpec withBoth = new FieldSpec("body", 0, DOCS_AND_FREQS_AND_POSITIONS, true, true, true, NONE);
        Writer.Plan plan = FieldUnion.plan(
                List.of(segment("_0", text("body", 0, DOCS_AND_FREQS_AND_POSITIONS, true)), segment("_1", withBoth)));

        assertThat(plan.fields()).containsExactly(withBoth);
        assertThat(plan.changes()).isEmpty();
    }

    @Test
    void payloadsGoWithThePositions() {
        FieldSpec payloads = new FieldSpec("body", 0, DOCS_AND_FREQS_AND_POSITIONS, true, true, false, NONE);
        Writer.Plan plan =
                FieldUnion.plan(List.of(segment("_0", payloads), segment("_1", text("body", 0, DOCS, true))));

        assertThat(plan.fields())
                .singleElement()
                .extracting(FieldSpec::hasPayloads)
                .isEqualTo(false);
        assertThat(plan.changes())
                .containsExactly(Writer.Change.postings(
                        "body",
                        "_0",
                        "_1",
                        List.of(Writer.Part.FREQS, Writer.Part.POSITIONS, Writer.Part.PAYLOADS),
                        DOCS));
    }

    @Test
    void docValuesOfTwoTypesCantBeWritten() {
        Writer.Plan plan = FieldUnion.plan(List.of(
                segment("_0", docValues("rank", 0, NUMERIC)),
                segment("_1", stored("rank", 0)),
                segment("_2", docValues("rank", 0, SORTED))));

        assertThat(plan.errors())
                .containsExactly(Writer.PlanError.differ(
                        Writer.PlanErrorKind.DOC_VALUES_DIFFER, "rank", "NUMERIC", "_0", "SORTED", "_2"));
    }

    @Test
    void pointsOfTwoShapesCantBeWritten() {
        Writer.Plan plan =
                FieldUnion.plan(List.of(segment("_0", point("at", 0, 1, 8)), segment("_1", point("at", 0, 2, 4))));

        assertThat(plan.errors())
                .containsExactly(
                        Writer.PlanError.differ(Writer.PlanErrorKind.POINTS_DIFFER, "at", "1×8", "_0", "2×4", "_1"));
    }

    @Test
    void theIndexSortIsTheSegmentsSortAndAnUnsortedSegmentIsSortedOnWrite() {
        Writer.Plan plan = FieldUnion.plan(List.of(
                new FieldUnion.Segment("_0", List.of(docValues("id", 0, NUMERIC)), List.of(BY_ID)),
                new FieldUnion.Segment("_1", List.of(docValues("id", 0, NUMERIC)), List.of())));

        assertThat(plan.indexSort()).containsExactly(BY_ID);
        assertThat(plan.warnings()).containsExactly(new Writer.Warning(Writer.WarningKind.UNSORTED_SEGMENT, "_1"));
        assertThat(plan.errors()).isEmpty();
    }

    @Test
    void twoIndexSortsCantBeWritten() {
        SortSpec byRank = new SortSpec("rank", SortType.INT, true, Selector.NONE, null, false);
        Writer.Plan plan = FieldUnion.plan(List.of(
                new FieldUnion.Segment("_0", List.of(), List.of(BY_ID)),
                new FieldUnion.Segment("_1", List.of(), List.of(byRank))));

        assertThat(plan.errors())
                .containsExactly(Writer.PlanError.indexSortDiffers("<long: \"id\">", "_0", "<int: \"rank\">!", "_1"));
    }

    @Test
    void twoSoftDeletesFieldsCantBeWritten() {
        FieldSpec a = new FieldSpec(
                "a", 0, RuntimeIndex.IndexOptions.NONE, false, false, false, NUMERIC, 0, 0, 0, null, true, false);
        FieldSpec b = new FieldSpec(
                "b", 0, RuntimeIndex.IndexOptions.NONE, false, false, false, NUMERIC, 0, 0, 0, null, true, false);
        Writer.Plan plan = FieldUnion.plan(List.of(segment("_0", a), segment("_1", b)));

        assertThat(plan.errors())
                .containsExactly(
                        Writer.PlanError.twoFields(Writer.PlanErrorKind.TWO_SOFT_DELETES_FIELDS, List.of("a", "b")));
    }

    @Test
    void pointsIndexingFewerDimensionsSayHowMany() {
        FieldSpec fewer = new FieldSpec(
                "at", 0, RuntimeIndex.IndexOptions.NONE, false, false, false, NONE, 2, 1, 4, null, false, false);
        Writer.Plan plan = FieldUnion.plan(List.of(segment("_0", point("at", 0, 2, 4)), segment("_1", fewer)));

        assertThat(plan.errors())
                .containsExactly(
                        Writer.PlanError.differ(Writer.PlanErrorKind.POINTS_DIFFER, "at", "2×4", "_0", "2×4/1", "_1"));
    }

    @Test
    void anIndexSortSaysItsSelectorAndMissingValue() {
        SortSpec byMin = new SortSpec("rank", SortType.LONG, false, Selector.MIN, 7L, false);
        SortSpec byText = new SortSpec("name", SortType.STRING, true, Selector.NONE, null, true);

        assertThat(FieldUnion.sortText(List.of(byMin, byText)))
                .isEqualTo("<long: \"rank\"> selector=MIN missing=7,<string: \"name\">! missingLast");
    }
}
