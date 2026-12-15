package io.github.mfuerstenau.leia.client.documents;

import static io.github.mfuerstenau.leia.client.documents.TestFilters.filterParams;
import static org.assertj.core.api.Assertions.assertThat;

import io.github.mfuerstenau.leia.client.documents.DocFilter.FilterStep;
import io.github.mfuerstenau.leia.client.documents.DocumentsModel.Browse;
import io.github.mfuerstenau.leia.client.documents.DocumentsModel.Request;
import io.github.mfuerstenau.leia.client.documents.DocumentsModel.SegmentStart;
import io.github.mfuerstenau.leia.client.documents.DocumentsModel.SortKey;
import io.github.mfuerstenau.leia.client.documents.DocumentsModel.Walk;
import io.github.mfuerstenau.leia.client.terms.TermHit;
import io.github.mfuerstenau.leia.client.values.FieldFlags;
import io.github.mfuerstenau.leia.protocol.document.BytesValue;
import io.github.mfuerstenau.leia.protocol.document.DocValues;
import io.github.mfuerstenau.leia.protocol.document.DocumentField;
import io.github.mfuerstenau.leia.protocol.document.GetDocumentResult;
import io.github.mfuerstenau.leia.protocol.document.GetReconstructResult;
import io.github.mfuerstenau.leia.protocol.document.ReconstructResult;
import io.github.mfuerstenau.leia.protocol.document.ReconstructSource;
import io.github.mfuerstenau.leia.protocol.document.ReconstructedField;
import io.github.mfuerstenau.leia.protocol.document.StoredType;
import io.github.mfuerstenau.leia.protocol.document.StoredValue;
import io.github.mfuerstenau.leia.protocol.filter.FilterMatch;
import io.github.mfuerstenau.leia.protocol.filter.StepFilterParams;
import io.github.mfuerstenau.leia.protocol.index.DocValuesType;
import io.github.mfuerstenau.leia.protocol.index.IndexField;
import io.github.mfuerstenau.leia.protocol.index.IndexOptions;
import io.github.mfuerstenau.leia.protocol.index.TermStats;
import java.util.List;
import java.util.Objects;
import java.util.Optional;
import java.util.OptionalLong;
import org.jspecify.annotations.Nullable;
import org.junit.jupiter.api.Test;

/**
 * The documents screen's model (ADR 0136): the document asked for last, its fields as rows, the
 * filter's steps, the rebuilds, the matches of a search hit and the term hit's positions; keys,
 * prompts, the viewer and drawing are the frontend's.
 */
class DocumentsModelTest {

    private static IndexField schema(String name, int number, IndexOptions options) {
        return new IndexField(
                name,
                number,
                options,
                true,
                false,
                false,
                DocValuesType.NONE,
                0,
                0,
                0,
                Optional.empty(),
                Optional.empty(),
                Optional.of(new TermStats(1, 1, 1)));
    }

    private static DocumentField field(String name, List<StoredValue> stored, @Nullable DocValues docValues) {
        return new DocumentField(
                name, OptionalLong.empty(), stored, Optional.ofNullable(docValues), false, Optional.empty());
    }

    private static StoredValue string(String value) {
        return new StoredValue(StoredType.STRING, value, false);
    }

    /** Fields {@code id} and {@code body} stored, {@code rank} with doc values, {@code extra} empty. */
    private static GetDocumentResult document(int docId) {
        return new GetDocumentResult(
                docId,
                false,
                List.of(
                        field("id", List.of(string("doc-" + docId)), null),
                        field("body", List.of(string("red blue")), null),
                        field(
                                "rank",
                                List.of(),
                                new DocValues(DocValuesType.SORTED_NUMERIC, List.of(7L, 7L, 9L), List.of())),
                        field("extra", List.of(), null)));
    }

    private static List<IndexField> fields() {
        return List.of(
                schema("id", 0, IndexOptions.DOCS),
                schema("body", 1, IndexOptions.DOCS_AND_FREQS_AND_POSITIONS),
                schema("rank", 2, IndexOptions.NONE),
                schema("extra", 3, IndexOptions.DOCS));
    }

    /** Five documents in two segments, 0–2 and 3–4; {@code rank} is not indexed. */
    private static DocumentsModel model() {
        return new DocumentsModel(fields(), 5)
                .withSegments(List.of(new SegmentStart(0, "_0", 0, 3, 3), new SegmentStart(0, "_1", 3, 2, 2)));
    }

    private static DocumentsModel loaded(int docId) {
        DocumentsModel model = model();
        model.want(docId);
        assertThat(model.loaded(document(docId))).isTrue();
        return model;
    }

    private static Optional<Request> load(int docId) {
        return Optional.of(new Request.Document(docId));
    }

    private static String selected(DocumentsModel model) {
        return model.selectedField().orElseThrow().name();
    }

    @Test
    void asksForTheFirstDocumentOnce() {
        DocumentsModel model = model();

        assertThat(model.initialRequest()).isEqualTo(load(0));
        model.loaded(document(0));
        assertThat(model.initialRequest()).isEmpty();
        assertThat(new DocumentsModel(List.of(), 0).initialRequest()).isEmpty();
    }

    @Test
    void dropsADocumentThatIsNoLongerWanted() {
        DocumentsModel model = loaded(0);
        model.want(2);

        assertThat(model.loaded(document(1))).isFalse();
        assertThat(model.document().docId()).isZero();
        assertThat(model.loaded(document(2))).isTrue();
    }

    @Test
    void stepsOnFromTheDocumentAskedForLast() {
        DocumentsModel model = loaded(0);
        model.want(1);

        assertThat(model.next()).isEqualTo(load(2));
        assertThat(model.previous()).isEqualTo(load(0));
        assertThat(loaded(0).previous()).isEmpty();
        assertThat(loaded(4).next()).isEmpty();
    }

    @Test
    void aPinnedSegmentKeepsTheStepsInside() {
        DocumentsModel model = loaded(2);

        model.setPinned(true);
        assertThat(model.pinned()).isNotNull();
        assertThat(model.next()).isEmpty();
        assertThat(Objects.requireNonNull(model.note()).fallback()).isEqualTo("last document of _0");
        assertThat(model.jumpSegment(true)).isEqualTo(load(3));
        assertThat(model.pinned().name()).isEqualTo("_1");
    }

    @Test
    void theRowsHideTheEmptyFieldsAndSortByName() {
        DocumentsModel model = loaded(0);
        model.selectRow(1);

        model.arrange(SortKey.NUMBER, false, true, NumberFormat.LONG);
        assertThat(model.rows()).hasSize(3);
        assertThat(selected(model)).isEqualTo("body");

        model.arrange(SortKey.NAME, false, true, NumberFormat.LONG);
        assertThat(model.rows().stream()
                        .map(i -> model.document().fields().get(i).name()))
                .containsExactly("body", "id", "rank");
        model.arrange(SortKey.NAME, true, true, NumberFormat.LONG);
        assertThat(model.rows().stream()
                        .map(i -> model.document().fields().get(i).name()))
                .containsExactly("rank", "id", "body");
        assertThat(selected(model)).isEqualTo("body");
    }

    private static List<String> names(DocumentsModel model) {
        return model.rows().stream()
                .map(i -> model.document().fields().get(i).name())
                .toList();
    }

    @Test
    void theRowsSortByFlagsNormOrValueTheDocumentsOrderBreakingTies() {
        DocumentsModel model = loaded(0);

        // rank's doc value 7, a number, before the texts doc-0 and red blue.
        model.arrange(SortKey.VALUE, false, true, NumberFormat.LONG);
        assertThat(names(model)).containsExactly("rank", "id", "body");
        model.arrange(SortKey.VALUE, true, true, NumberFormat.LONG);
        assertThat(names(model)).containsExactly("body", "id", "rank");
        // No field has a norm: the document's order.
        model.arrange(SortKey.NORM, true, true, NumberFormat.LONG);
        assertThat(names(model)).containsExactly("id", "body", "rank");
        model.arrange(SortKey.FLAGS, false, true, NumberFormat.LONG);
        List<String> byFlags = names(model).stream()
                .sorted(java.util.Comparator.comparing(name -> FieldFlags.of(
                        model.field(name).orElse(null),
                        model.document().fields().stream()
                                .filter(f -> f.name().equals(name))
                                .findFirst()
                                .orElseThrow())))
                .toList();
        assertThat(names(model)).isEqualTo(byFlags);
        assertThat(SortKey.VALUE.column()).isEqualTo(4);
    }

    @Test
    void seeksTheFirstFieldThatStartsWithTheText() {
        DocumentsModel model = loaded(0);

        assertThat(model.seekRow("BO")).hasValue(1);
        assertThat(model.seekRow("x")).hasValue(3);
        assertThat(model.seekRow("nope")).isEmpty();
        assertThat(model.seekRow("")).isEmpty();
    }

    @Test
    void aFilterStepsThroughItsMatchesOneStepAtATime() {
        DocumentsModel model = loaded(0);
        Request.StartFilter start = model.startFilter("red", filterParams(false), 0);

        assertThat(model.filterSerial()).hasValue(start.serial());
        assertThat(model.filterStarted(start.serial(), 11)).isTrue();
        assertThat(model.filterProgress(start.serial(), TestFilters.built(42, 2, 5)))
                .hasValue(
                        new Request.StepFilter(start.serial(), new StepFilterParams(42, 0, true), FilterStep.NEAREST));
        assertThat(model.filterStepped(
                        start.serial(), new StepFilterParams(42, 0, true), FilterStep.NEAREST, new FilterMatch(1, 0)))
                .isEqualTo(load(1));
        model.want(1);
        model.loaded(document(1));

        Optional<Request> step = model.next();
        assertThat(step)
                .hasValue(new Request.StepFilter(start.serial(), new StepFilterParams(42, 2, true), FilterStep.MOVE));
        assertThat(model.next()).as("queued behind the one under way").isEmpty();
        assertThat(model.filterStepped(
                        start.serial(), new StepFilterParams(42, 2, true), FilterStep.MOVE, new FilterMatch(4, 1)))
                .isEqualTo(load(4));
        model.want(4);
        model.loaded(document(4));
        assertThat(model.queuedStep())
                .hasValue(new Request.StepFilter(start.serial(), new StepFilterParams(42, 5, true), FilterStep.MOVE));

        assertThat(model.clearFilter()).hasValue(new Request.ClearFilter(null, 42L));
        assertThat(model.filterSerial()).isEmpty();
    }

    @Test
    void rebuildsAnIndexedFieldOnce() {
        DocumentsModel model = loaded(0);
        model.selectRow(1);

        assertThat(model.reconstruct()).hasValue(new Request.Reconstruct(0, "body", List.of()));
        assertThat(model.reconstruct()).isEmpty();
        assertThat(model.reconstructStarted(0, "body", 7)).isTrue();
        assertThat(model.reconstructJob()).hasValue(7);
        model.reconstructProgress(
                7,
                new GetReconstructResult(
                        5,
                        OptionalLong.of(5),
                        Optional.of(new ReconstructResult(
                                List.of(new ReconstructedField(
                                        "body",
                                        IndexOptions.DOCS_AND_FREQS_AND_POSITIONS,
                                        ReconstructSource.POSTINGS,
                                        List.of(),
                                        List.of())),
                                5))));

        assertThat(model.rebuilding()).isFalse();
        assertThat(model.reconstruction("body")).isInstanceOf(Reconstruction.Done.class);
        model.selectRow(2);
        assertThat(model.reconstruct()).as("rank is not indexed").isEmpty();
    }

    @Test
    void fetchesTheHitsPositionsOnceItsDocumentIsShown() {
        DocumentsModel model = model();
        TermHit hit = new TermHit("body", new BytesValue("red", false), 3, 0, 2, 1);
        model.showHit(hit);

        assertThat(model.walk()).hasValue(Walk.TERM_DOCS);
        assertThat(model.positionsRequest()).isEmpty();
        model.want(3);
        model.loaded(document(3));
        assertThat(selected(model)).isEqualTo("body");
        assertThat(model.positionsRequest()).hasValue(new Request.Positions(3, "body", new BytesValue("red", false)));
        model.positionsLoaded(3, "body", new BytesValue("red", false), List.of());
        assertThat(model.positionsRequest()).isEmpty();
    }

    @Test
    void searchesTheDocValuesOnceEach() {
        DocumentsModel model = loaded(0);
        model.selectRow(2);

        assertThat(model.searchDocValues())
                .hasValue(new Request.SearchDocValues(
                        "rank", model.numbers().docValuesNumber(), false, List.of("7", "9")));
    }

    @Test
    void analyzesTheFirstStoredTextAndBrowsesTheTermsOfAField() {
        DocumentsModel model = loaded(0);
        model.selectRow(1);

        assertThat(model.analyze()).hasValue(new Request.Analyze(0, "body", "red blue"));
        assertThat(model.browse()).hasValue(new Browse.Target(new Request.BrowseTerms("body", null, false)));
        model.selectRow(2);
        assertThat(model.browse())
                .hasValueSatisfying(browse ->
                        assertThat(((Browse.Note) browse).note().fallback()).isEqualTo("rank has no terms"));
    }

    @Test
    void comesBackToAMark() {
        DocumentsModel model = loaded(1);
        model.selectRow(1);
        DocumentsModel.Mark mark = model.mark();
        model.want(4);
        model.loaded(document(4));

        assertThat(model.restore(mark)).isEqualTo(load(1));
        model.want(1);
        model.loaded(document(1));
        assertThat(selected(model)).isEqualTo("body");
        assertThat(model.restore(model.mark())).isEmpty();
    }

    @Test
    void aReopenKeepsTheDocumentClampedAndTheField() {
        DocumentsModel model = loaded(4);
        model.selectRow(1);

        DocumentsModel reopened = model.reopened(fields(), 3, List.of());

        assertThat(reopened.initialRequest()).isEqualTo(load(2));
        reopened.loaded(document(2));
        assertThat(selected(reopened)).isEqualTo("body");
    }
}
