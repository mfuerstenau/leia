package io.github.mfuerstenau.leia.client.overview;

import static org.assertj.core.api.Assertions.assertThat;

import io.github.mfuerstenau.leia.client.i18n.Messages;
import io.github.mfuerstenau.leia.client.overview.OverviewModel.Request;
import io.github.mfuerstenau.leia.protocol.app.overview.OverviewSort;
import io.github.mfuerstenau.leia.protocol.document.BytesValue;
import io.github.mfuerstenau.leia.protocol.document.GetStoredFieldsScanResult;
import io.github.mfuerstenau.leia.protocol.document.StoredField;
import io.github.mfuerstenau.leia.protocol.document.StoredFields;
import io.github.mfuerstenau.leia.protocol.index.DocValuesType;
import io.github.mfuerstenau.leia.protocol.index.GetIndexStatsResult;
import io.github.mfuerstenau.leia.protocol.index.IndexField;
import io.github.mfuerstenau.leia.protocol.index.IndexOptions;
import io.github.mfuerstenau.leia.protocol.index.TermStats;
import io.github.mfuerstenau.leia.protocol.terms.FieldTerms;
import io.github.mfuerstenau.leia.protocol.terms.GetFieldTermScanResult;
import io.github.mfuerstenau.leia.protocol.terms.TopTerm;
import java.util.List;
import java.util.Optional;
import java.util.concurrent.atomic.AtomicLong;
import java.util.function.LongSupplier;
import org.junit.jupiter.api.Test;

/**
 * The overview's model (ADR 0019, ADR 0113, ADR 0136): the index's fields, sorted, with the
 * selection; the term scans, one at a time with the others queued; the scan of the stored fields;
 * and the number of top terms. The focus, the tables' scroll and the drawing are the frontend's.
 */
class OverviewModelTest {

    private static IndexField field(String name, int number, boolean indexed) {
        return new IndexField(
                name,
                number,
                indexed ? IndexOptions.DOCS : IndexOptions.NONE,
                false,
                false,
                false,
                DocValuesType.NONE,
                0,
                0,
                0,
                Optional.empty(),
                Optional.empty(),
                indexed ? Optional.of(new TermStats(10, 10, 10)) : Optional.empty());
    }

    private static GetIndexStatsResult stats(IndexField... fields) {
        return new GetIndexStatsResult("/data", "FSDirectory", 1, 10, 10, List.of(), List.of(fields));
    }

    private static LongSupplier ids() {
        AtomicLong next = new AtomicLong(1);
        return next::getAndIncrement;
    }

    private static OverviewModel model() {
        return new OverviewModel(
                stats(field("id", 0, true), field("body", 1, true), field("stored", 2, false)), List.of(), 50, ids());
    }

    private static FieldTerms terms(long unique, String... top) {
        return new FieldTerms(
                "f",
                unique,
                java.util.Arrays.stream(top)
                        .map(term -> new TopTerm(term, false, 1, 1))
                        .toList());
    }

    private static GetFieldTermScanResult done(FieldTerms terms) {
        return new GetFieldTermScanResult(terms.uniqueTerms(), Optional.of(terms));
    }

    private static List<String> names(OverviewModel model) {
        return model.order().stream()
                .map(index -> model.fields().get(index).name())
                .toList();
    }

    @Test
    void scansOneFieldAtATimeAndQueuesTheOthers() {
        OverviewModel model = model();

        assertThat(model.fieldsToScan()).containsExactly("id", "body");
        assertThat(model.requestScans(model.fieldsToScan())).hasValue(new Request.StartScan(1, "id", 50));
        assertThat(model.scan("id")).hasValue(new FieldScan.Running(0));
        assertThat(model.scan("body")).hasValue(new FieldScan.Queued());
        assertThat(model.fieldsToScan()).isEmpty();
        assertThat(model.scanJob()).isEmpty();
        assertThat(model.scanStarted(1, 7)).isEmpty();
        assertThat(model.scanJob()).hasValueSatisfying(job -> assertThat(job).containsExactly(1, 7));

        assertThat(model.scanProgress(1, new GetFieldTermScanResult(3, Optional.empty())))
                .isEmpty();
        assertThat(model.scan("id")).hasValue(new FieldScan.Running(3));
        assertThat(model.scanProgress(1, done(terms(2, "a", "b")))).hasValue(new Request.StartScan(2, "body", 50));
        assertThat(model.scan("id")).hasValue(new FieldScan.Done(terms(2, "a", "b"), 50, 0));
        assertThat(model.scanFailed(2, Messages.verbatim("boom"))).isEmpty();
        assertThat(model.scan("body")).hasValue(new FieldScan.Failed(Messages.verbatim("boom")));
        assertThat(model.busy()).isFalse();
        // A failed scan can be repeated.
        assertThat(model.fieldsToScan()).containsExactly("body");
    }

    @Test
    void dropsTheRepliesOfAnotherScanAndCancelsAJobThatStartsForNone() {
        OverviewModel model = model();
        model.requestScans(List.of("id"));

        assertThat(model.scanStarted(9, 7)).hasValue(new Request.Cancel(7));
        assertThat(model.scanProgress(9, done(terms(1, "x")))).isEmpty();
        assertThat(model.scan("id")).hasValue(new FieldScan.Running(0));
    }

    @Test
    void cancellingForgetsTheRunningAndTheQueuedScans() {
        OverviewModel model = model();
        model.requestScans(model.fieldsToScan());

        assertThat(model.cancel()).isEmpty();
        assertThat(model.scan("id")).isEmpty();
        assertThat(model.scan("body")).isEmpty();
        assertThat(model.busy()).isFalse();
        // The job that starts later is cancelled then.
        assertThat(model.scanStarted(1, 7)).hasValue(new Request.Cancel(7));

        model.requestScans(List.of("id"));
        model.scanStarted(2, 8);
        assertThat(model.cancel()).hasValue(new Request.Cancel(8));
    }

    @Test
    void moreTopTermsThanAScanAskedForNeedAnotherScan() {
        OverviewModel model = model();
        model.requestScans(List.of("id"));
        model.scanStarted(1, 7);
        model.scanProgress(1, done(terms(500, "a")));

        assertThat(model.fieldsToScan()).containsExactly("body");
        assertThat(model.stepTopN(true)).isEqualTo(100);
        assertThat(model.topN()).isEqualTo(100);
        assertThat(model.fieldsToScan()).containsExactly("id", "body");
        assertThat(OverviewModel.stepTopTerms(1000, true)).isEqualTo(1000);
        assertThat(OverviewModel.stepTopTerms(10, false)).isEqualTo(10);
        assertThat(OverviewModel.stepTopTerms(50, false)).isEqualTo(20);
    }

    @Test
    void sortsByTermsWithTheUnscannedFieldsLast() {
        OverviewModel model = model();
        model.requestScans(List.of("id", "body"));
        model.scanStarted(1, 7);
        model.scanProgress(1, done(terms(2, "a")));
        model.scanStarted(2, 8);
        model.scanProgress(2, done(terms(5, "b")));

        model.sort(OverviewSort.NAME, null);
        assertThat(model.sort()).isEqualTo(OverviewSort.NAME);
        assertThat(names(model)).containsExactly("body", "id", "stored");
        model.sort(OverviewSort.TERMS, null);
        assertThat(model.sort()).isEqualTo(OverviewSort.TERMS);
        assertThat(model.descending()).isTrue();
        assertThat(names(model)).containsExactly("body", "id", "stored");
        model.sort(OverviewSort.TERMS, false);
        assertThat(names(model)).containsExactly("id", "body", "stored");
        assertThat(model.totalTerms()).isEqualTo(7L);
    }

    @Test
    void sortsByAKeyInItsOwnDirectionOrTheOneGiven() {
        OverviewModel model = model();

        model.sort(OverviewSort.NAME, null);
        assertThat(model.descending()).isFalse();
        model.sort(OverviewSort.NAME, true);
        assertThat(model.descending()).isTrue();
        assertThat(names(model)).containsExactly("stored", "id", "body");
        model.sort(OverviewSort.STORED, null);
        assertThat(model.descending()).isTrue();
        assertThat(OverviewModel.nextSort(OverviewSort.NUMBER)).isEqualTo(OverviewSort.NAME);
        assertThat(OverviewModel.nextSort(OverviewSort.STORED)).isEqualTo(OverviewSort.NUMBER);
    }

    private static IndexField shaped(
            String name, int number, IndexOptions postings, DocValuesType docValues, int points, int vector) {
        return new IndexField(
                name,
                number,
                postings,
                false,
                false,
                false,
                docValues,
                points,
                points > 0 ? 8 : 0,
                vector,
                Optional.empty(),
                Optional.empty(),
                Optional.empty());
    }

    @Test
    void sortsByEachStructureOfTheFieldsTheirNumbersBreakingTies() {
        OverviewModel model = new OverviewModel(
                stats(
                        shaped("text", 0, IndexOptions.DOCS_AND_FREQS_AND_POSITIONS, DocValuesType.NONE, 0, 0),
                        shaped("id", 1, IndexOptions.DOCS, DocValuesType.SORTED, 0, 0),
                        shaped("price", 2, IndexOptions.NONE, DocValuesType.NUMERIC, 1, 0),
                        shaped("vector", 3, IndexOptions.NONE, DocValuesType.NONE, 0, 4),
                        shaped("score", 4, IndexOptions.DOCS_AND_CUSTOM_FREQS, DocValuesType.NONE, 0, 0)),
                List.of(),
                50,
                ids());

        model.sort(OverviewSort.POSTINGS, null);
        assertThat(model.descending()).isFalse();
        assertThat(names(model)).containsExactly("price", "vector", "id", "score", "text");
        model.sort(OverviewSort.POSTINGS, true);
        assertThat(names(model)).containsExactly("text", "score", "id", "price", "vector");
        model.sort(OverviewSort.DOC_VALUES, false);
        assertThat(names(model)).containsExactly("text", "vector", "score", "price", "id");
        model.sort(OverviewSort.POINTS_VECTOR, false);
        assertThat(names(model)).containsExactly("text", "id", "score", "vector", "price");
        // The TUI's s cycles the four it always had; another starts the cycle again.
        assertThat(OverviewModel.nextSort(OverviewSort.POINTS_VECTOR)).isEqualTo(OverviewSort.NUMBER);
    }

    @Test
    void setsTheTopNAndAFieldDoneForFewerNeedsAScanAgain() {
        OverviewModel model = model();
        model.requestScans(List.of("id"));
        model.scanStarted(1, 7);
        model.scanProgress(1, done(terms(500, "a")));
        long before = model.changes();

        model.setTopN(200);

        assertThat(model.topN()).isEqualTo(200);
        assertThat(model.changes()).isGreaterThan(before);
        assertThat(model.fieldsToScan()).containsExactly("id", "body");
        model.setTopN(20);
        assertThat(model.fieldsToScan()).containsExactly("body");
    }

    @Test
    void queuesOnlyTheFieldsThatNeedAScanOnce() {
        OverviewModel model = model();

        assertThat(model.requestScans(List.of("stored", "id", "id", "nope", "body")))
                .hasValue(new Request.StartScan(1, "id", 50));
        assertThat(model.scan("stored")).isEmpty();
        assertThat(model.scan("body")).hasValue(new FieldScan.Queued());
        assertThat(model.requestScans(List.of("id", "body"))).isEmpty();
        assertThat(model.scanProgress(1, done(terms(1, "a")))).hasValue(new Request.StartScan(2, "body", 50));
        // Nothing is queued twice.
        assertThat(model.scanProgress(2, done(terms(1, "b")))).isEmpty();
    }

    @Test
    void theSelectionStaysOnItsFieldWhenTheSortChanges() {
        OverviewModel model = model();
        model.selectRow(1);
        assertThat(model.selectedField().map(IndexField::name)).hasValue("body");

        model.sort(OverviewSort.NAME, null);

        assertThat(model.selectedField().map(IndexField::name)).hasValue("body");
        assertThat(model.selectedRow()).isZero();
    }

    @Test
    void theSelectedTopTermOfTheSelectedField() {
        OverviewModel model = model();
        model.requestScans(List.of("id"));
        model.scanStarted(1, 7);
        model.scanProgress(1, done(terms(3, "a", "b", "c")));

        assertThat(model.topTermRows()).isEqualTo(3);
        model.selectTopTerm(5);
        assertThat(model.selectedTopTerm()).hasValue(new FieldTerm("id", new BytesValue("c", false)));
        model.stepTopN(false);
        model.stepTopN(false);
        model.stepTopN(false);
        assertThat(model.topN()).isEqualTo(10);
        model.selectRow(1);
        assertThat(model.selectedTopTerm()).isEmpty();
    }

    @Test
    void scansTheStoredFieldsOnce() {
        OverviewModel model = model();

        assertThat(model.requestStoredFields()).hasValue(new Request.StartStoredFields(1));
        assertThat(model.requestStoredFields()).isEmpty();
        assertThat(model.storedFields()).isEqualTo(new StoredFieldsState.Running(0));
        assertThat(model.storedFieldsStarted(1, 7)).isEmpty();
        assertThat(model.storedFieldsJob())
                .hasValueSatisfying(job -> assertThat(job).containsExactly(1, 7));
        assertThat(model.storedFieldsProgress(1, new GetStoredFieldsScanResult(4, Optional.empty())))
                .isFalse();
        StoredFields fields =
                new StoredFields(List.of(new StoredField("stored", 9, 9), new StoredField("stored", 3, 3)), 1, 0, 5);
        assertThat(model.storedFieldsProgress(1, new GetStoredFieldsScanResult(10, Optional.of(fields))))
                .isTrue();

        // A name twice keeps the first.
        assertThat(model.stored("stored")).isEqualTo(new StoredField("stored", 9, 9));
        assertThat(model.stored("id")).isNull();
        assertThat(model.busy()).isFalse();
    }

    @Test
    void theStoredFieldsScanIsCancelledWhenNoTermScanRuns() {
        OverviewModel model = model();
        model.requestStoredFields();
        model.storedFieldsStarted(1, 7);

        assertThat(model.cancel()).hasValue(new Request.Cancel(7));
        assertThat(model.storedFields()).isNull();
        assertThat(model.storedFieldsFailed(1, Messages.verbatim("late"))).isFalse();
    }

    @Test
    void aReopenKeepsTheSortAndTheSelectionButNotTheScans() {
        OverviewModel model = model();
        model.sort(OverviewSort.NAME, null);
        model.selectRow(2);
        model.requestScans(List.of("id"));

        OverviewModel reopened = model.reopened(stats(field("body", 1, true), field("stored", 2, false)));

        assertThat(reopened.sort()).isEqualTo(OverviewSort.NAME);
        assertThat(reopened.selectedField().map(IndexField::name)).hasValue("stored");
        assertThat(reopened.scan("id")).isEmpty();
        assertThat(reopened.busy()).isFalse();
        // The ids go on, so a reply of a scan before the reopen is dropped.
        assertThat(reopened.requestScans(List.of("body"))).hasValue(new Request.StartScan(2, "body", 50));
    }

    @Test
    void countsItsChangesForTheFrontendToFormatAgain() {
        OverviewModel model = model();
        long before = model.changes();

        model.requestScans(List.of("id"));

        assertThat(model.changes()).isGreaterThan(before);
    }
}
