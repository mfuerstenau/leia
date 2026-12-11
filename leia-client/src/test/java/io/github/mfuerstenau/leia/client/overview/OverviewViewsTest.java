package io.github.mfuerstenau.leia.client.overview;

import static org.assertj.core.api.Assertions.assertThat;

import io.github.mfuerstenau.leia.client.i18n.Messages;
import io.github.mfuerstenau.leia.protocol.app.i18n.Message;
import io.github.mfuerstenau.leia.protocol.app.overview.OverviewRow;
import io.github.mfuerstenau.leia.protocol.app.overview.OverviewSort;
import io.github.mfuerstenau.leia.protocol.app.overview.OverviewStoredFields;
import io.github.mfuerstenau.leia.protocol.app.overview.OverviewTopTerms;
import io.github.mfuerstenau.leia.protocol.app.overview.OverviewView;
import io.github.mfuerstenau.leia.protocol.app.overview.StoredFieldsScanState;
import io.github.mfuerstenau.leia.protocol.app.overview.TermScanState;
import io.github.mfuerstenau.leia.protocol.document.BytesValue;
import io.github.mfuerstenau.leia.protocol.document.GetStoredFieldsScanResult;
import io.github.mfuerstenau.leia.protocol.document.StoredField;
import io.github.mfuerstenau.leia.protocol.document.StoredFields;
import io.github.mfuerstenau.leia.protocol.filter.StartFilterParams;
import io.github.mfuerstenau.leia.protocol.index.DocValuesType;
import io.github.mfuerstenau.leia.protocol.index.GetIndexStatsResult;
import io.github.mfuerstenau.leia.protocol.index.IndexField;
import io.github.mfuerstenau.leia.protocol.index.IndexOptions;
import io.github.mfuerstenau.leia.protocol.index.SkippedIndex;
import io.github.mfuerstenau.leia.protocol.index.TermStats;
import io.github.mfuerstenau.leia.protocol.terms.FieldTerms;
import io.github.mfuerstenau.leia.protocol.terms.GetFieldTermScanResult;
import io.github.mfuerstenau.leia.protocol.terms.TopTerm;
import java.util.Arrays;
import java.util.List;
import java.util.Optional;
import java.util.OptionalInt;
import java.util.OptionalLong;
import java.util.concurrent.atomic.AtomicLong;
import org.junit.jupiter.api.Test;

/** The overview's view (ADR 0140): what a frontend draws, made from the model, and the helpers that read it. */
class OverviewViewsTest {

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

    private static final GetIndexStatsResult STATS = new GetIndexStatsResult(
            "/data",
            "FSDirectory",
            1,
            10,
            10,
            List.of(),
            List.of(field("id", 0, true), field("body", 1, true), field("stored", 2, false)));

    private static final List<SkippedIndex> SKIPPED = List.of(new SkippedIndex("/data/b", "broken"));

    private static OverviewModel model() {
        return new OverviewModel(STATS, SKIPPED, 2, new AtomicLong(1)::getAndIncrement);
    }

    private static GetFieldTermScanResult done(long unique, String... top) {
        return new GetFieldTermScanResult(
                unique,
                Optional.of(new FieldTerms(
                        "f",
                        unique,
                        Arrays.stream(top)
                                .map(term -> new TopTerm(term, false, 1, 1))
                                .toList())));
    }

    private static OverviewRow notScanned(int field, boolean needsScan) {
        return new OverviewRow(
                field,
                TermScanState.NOT_SCANNED,
                OptionalLong.empty(),
                OptionalLong.empty(),
                Optional.empty(),
                needsScan,
                OptionalInt.empty(),
                List.of());
    }

    @Test
    void aFreshOverviewHasEveryRowUnscannedInTableOrder() {
        OverviewView view = OverviewViews.of(model(), 4, 9);

        assertThat(view.session()).isEqualTo(4);
        assertThat(view.version()).isEqualTo(9);
        assertThat(view.stats()).isEqualTo(STATS);
        assertThat(view.skipped()).isEqualTo(SKIPPED);
        assertThat(view.topN()).isEqualTo(2);
        assertThat(view.sort()).isEqualTo(OverviewSort.NUMBER);
        assertThat(view.descending()).isFalse();
        assertThat(view.rows()).containsExactly(notScanned(0, true), notScanned(1, true), notScanned(2, false));
        assertThat(view.selectedRow()).hasValue(0);
        assertThat(view.totalTerms()).isEmpty();
        assertThat(view.topTerms()).isEmpty();
        assertThat(view.storedFields()).isEmpty();
        assertThat(view.scanning()).isFalse();
        assertThat(view.busy()).isFalse();
    }

    @Test
    void aSortedTableListsItsRowsInItsOrder() {
        OverviewModel model = model();
        model.sort(OverviewSort.NAME, null);

        OverviewView view = OverviewViews.of(model, 1, 1);

        assertThat(view.sort()).isEqualTo(OverviewSort.NAME);
        assertThat(view.rows()).extracting(OverviewRow::field).containsExactly(1, 0, 2);
        assertThat(OverviewViews.selectedField(view).map(IndexField::name)).hasValue("id");
    }

    @Test
    void aRunningScanShowsItsCountAndTheQueuedOnes() {
        OverviewModel model = model();
        model.requestScans(List.of("id", "body"));
        model.scanStarted(1, 7);
        model.scanProgress(1, new GetFieldTermScanResult(3, Optional.empty()));

        OverviewView view = OverviewViews.of(model, 1, 1);

        assertThat(view.rows().get(0))
                .isEqualTo(new OverviewRow(
                        0,
                        TermScanState.RUNNING,
                        OptionalLong.of(3),
                        OptionalLong.empty(),
                        Optional.empty(),
                        false,
                        OptionalInt.empty(),
                        List.of()));
        assertThat(view.rows().get(1).scan()).isEqualTo(TermScanState.QUEUED);
        assertThat(view.scanning()).isTrue();
        assertThat(view.busy()).isTrue();
    }

    @Test
    void onlyTheSelectedFieldsTopTermsAtMostTopN() {
        OverviewModel model = model();
        model.requestScans(List.of("id", "body"));
        model.scanStarted(1, 7);
        model.scanProgress(1, done(3, "a", "b", "c"));
        model.scanStarted(2, 8);
        model.scanProgress(2, done(1, "x"));
        model.selectTopTerm(1);

        OverviewView view = OverviewViews.of(model, 1, 1);

        assertThat(view.rows().get(0).uniqueTerms()).hasValue(3);
        assertThat(view.rows().get(0).needsScan()).isFalse();
        assertThat(view.topTerms())
                .hasValue(new OverviewTopTerms(
                        0, 3, List.of(new TopTerm("a", false, 1, 1), new TopTerm("b", false, 1, 1)), 1));
        assertThat(view.totalTerms()).hasValue(4);
        assertThat(OverviewViews.selectedTopTerm(view)).hasValue(new FieldTerm("id", new BytesValue("b", false)));

        model.selectRow(2);
        assertThat(OverviewViews.of(model, 1, 2).topTerms()).isEmpty();
    }

    @Test
    void aFieldScannedForFewerTopTermsNeedsAScan() {
        OverviewModel model = model();
        model.requestScans(List.of("id"));
        model.scanStarted(1, 7);
        model.scanProgress(1, done(30, "a", "b"));
        model.setTopN(10);

        OverviewView view = OverviewViews.of(model, 1, 1);

        assertThat(view.rows().get(0).needsScan()).isTrue();
        assertThat(view.topTerms().orElseThrow().terms()).hasSize(2);
        assertThat(OverviewViews.fieldsToScan(view)).containsExactly("id", "body");
    }

    @Test
    void aFailedScanCarriesItsError() {
        OverviewModel model = model();
        model.requestScans(List.of("id"));
        model.scanFailed(1, Messages.verbatim("boom"));

        OverviewRow row = OverviewViews.of(model, 1, 1).rows().get(0);

        assertThat(row.scan()).isEqualTo(TermScanState.FAILED);
        assertThat(row.error().map(Message::fallback)).hasValue("boom");
        assertThat(row.needsScan()).isTrue();
    }

    @Test
    void theStoredFieldsScanShowsItsDocsThenItsFields() {
        OverviewModel model = model();
        model.requestStoredFields();
        model.storedFieldsStarted(1, 7);
        model.storedFieldsProgress(1, new GetStoredFieldsScanResult(4, Optional.empty()));

        OverviewView running = OverviewViews.of(model, 1, 1);
        assertThat(running.storedFields())
                .hasValue(new OverviewStoredFields(
                        StoredFieldsScanState.RUNNING, OptionalLong.of(4), Optional.empty(), Optional.empty()));
        assertThat(running.busy()).isTrue();
        assertThat(running.scanning()).isFalse();
        assertThat(OverviewViews.storesNothing(running, "body")).isFalse();

        StoredFields fields = new StoredFields(List.of(new StoredField("stored", 9, 10)), 1, 0, 5);
        model.storedFieldsProgress(1, new GetStoredFieldsScanResult(10, Optional.of(fields)));
        OverviewView done = OverviewViews.of(model, 1, 2);

        assertThat(done.storedFields())
                .hasValue(new OverviewStoredFields(
                        StoredFieldsScanState.DONE, OptionalLong.empty(), Optional.of(fields), Optional.empty()));
        assertThat(done.rows().get(2).storedDocs()).hasValue(9);
        assertThat(done.rows().get(0).storedDocs()).isEmpty();
        assertThat(OverviewViews.storesNothing(done, "body")).isTrue();
        assertThat(OverviewViews.storesNothing(done, "stored")).isFalse();
        assertThat(OverviewViews.storedFieldNames(done)).containsExactly("stored");
    }

    @Test
    void aFailedStoredFieldsScanCarriesItsError() {
        OverviewModel model = model();
        model.requestStoredFields();
        model.storedFieldsFailed(1, Messages.verbatim("boom"));

        assertThat(OverviewViews.of(model, 1, 1).storedFields())
                .hasValue(new OverviewStoredFields(
                        StoredFieldsScanState.FAILED,
                        OptionalLong.empty(),
                        Optional.empty(),
                        Optional.of(Messages.verbatim("boom"))));
    }

    @Test
    void noFieldsNoSelection() {
        OverviewModel model = new OverviewModel(
                new GetIndexStatsResult("/data", "FSDirectory", 0, 0, 0, List.of(), List.of()),
                List.of(),
                50,
                new AtomicLong(1)::getAndIncrement);

        OverviewView view = OverviewViews.of(model, 1, 1);

        assertThat(view.rows()).isEmpty();
        assertThat(view.selectedRow()).isEmpty();
        assertThat(OverviewViews.selectedField(view)).isEmpty();
        assertThat(OverviewViews.selectedTopTerm(view)).isEmpty();
    }

    @Test
    void theFieldsToScanAreInFieldOrder() {
        OverviewModel model = model();
        model.sort(OverviewSort.NAME, true);

        assertThat(OverviewViews.fieldsToScan(OverviewViews.of(model, 1, 1))).containsExactly("id", "body");
    }

    @Test
    void theDocumentsStoringAFieldAreAFilter() {
        assertThat(OverviewViews.storingFilter("body", true))
                .isEqualTo(new StartFilterParams(Optional.empty(), Optional.empty(), Optional.of("body"), true));
    }
}
