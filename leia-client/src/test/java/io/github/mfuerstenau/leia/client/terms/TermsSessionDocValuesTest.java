package io.github.mfuerstenau.leia.client.terms;

import static org.assertj.core.api.Assertions.assertThat;

import io.github.mfuerstenau.leia.client.session.ManualScheduler;
import io.github.mfuerstenau.leia.client.session.RecordingSink;
import io.github.mfuerstenau.leia.client.session.ScriptedBackend;
import io.github.mfuerstenau.leia.protocol.Methods;
import io.github.mfuerstenau.leia.protocol.app.terms.TermsDocValueNumber;
import io.github.mfuerstenau.leia.protocol.app.terms.TermsDocValueSearch;
import io.github.mfuerstenau.leia.protocol.app.terms.TermsDocValues;
import io.github.mfuerstenau.leia.protocol.app.terms.TermsFieldRow;
import io.github.mfuerstenau.leia.protocol.app.terms.TermsRowKind;
import io.github.mfuerstenau.leia.protocol.app.terms.TermsView;
import io.github.mfuerstenau.leia.protocol.document.BytesValue;
import io.github.mfuerstenau.leia.protocol.docvalues.DocValueEntry;
import io.github.mfuerstenau.leia.protocol.docvalues.DocValueNumberCount;
import io.github.mfuerstenau.leia.protocol.docvalues.DocValuesComparison;
import io.github.mfuerstenau.leia.protocol.docvalues.DocValuesStats;
import io.github.mfuerstenau.leia.protocol.docvalues.GetDocValuesComparisonResult;
import io.github.mfuerstenau.leia.protocol.docvalues.GetDocValuesParams;
import io.github.mfuerstenau.leia.protocol.docvalues.GetDocValuesResult;
import io.github.mfuerstenau.leia.protocol.docvalues.GetDocValuesStatsResult;
import io.github.mfuerstenau.leia.protocol.docvalues.StartDocValuesStatsParams;
import io.github.mfuerstenau.leia.protocol.index.DocValuesType;
import io.github.mfuerstenau.leia.protocol.index.Feature;
import io.github.mfuerstenau.leia.protocol.index.IndexField;
import io.github.mfuerstenau.leia.protocol.index.IndexOptions;
import io.github.mfuerstenau.leia.protocol.index.TermStats;
import io.github.mfuerstenau.leia.protocol.job.JobParams;
import io.github.mfuerstenau.leia.protocol.job.JobStarted;
import io.github.mfuerstenau.leia.protocol.search.DocValuesNumber;
import java.util.List;
import java.util.Optional;
import java.util.OptionalInt;
import java.util.OptionalLong;
import org.jspecify.annotations.Nullable;
import org.junit.jupiter.api.Test;

/** The terms screen's doc values rows (ADR 0167): the values, their count and their comparison with the terms. */
class TermsSessionDocValuesTest {

    private static IndexField field(String name, int number, IndexOptions options, DocValuesType docValues) {
        return new IndexField(
                name,
                number,
                options,
                false,
                false,
                false,
                docValues,
                0,
                0,
                0,
                Optional.empty(),
                Optional.empty(),
                options == IndexOptions.NONE ? Optional.empty() : Optional.of(new TermStats(1, 1, 1)));
    }

    /** {@code brand} has terms and sorted doc values, {@code price} numeric doc values only. */
    private static final List<IndexField> FIELDS = List.of(
            field("brand", 0, IndexOptions.DOCS, DocValuesType.SORTED),
            field("price", 1, IndexOptions.NONE, DocValuesType.NUMERIC));

    private final ScriptedBackend server = new ScriptedBackend();
    private final RecordingSink sink = new RecordingSink();
    private final ManualScheduler scheduler = new ManualScheduler();
    private final TermsSession session =
            new TermsSession(7, server, Runnable::run, scheduler, sink, FIELDS, Feature.all(), 50, null);

    private static BytesValue text(String value) {
        return new BytesValue(value, false);
    }

    private static GetDocValuesResult values(int before, @Nullable String next, String... values) {
        return new GetDocValuesResult(
                DocValuesType.SORTED,
                java.util.Arrays.stream(values)
                        .map(value -> new DocValueEntry(text(value), 1))
                        .toList(),
                Optional.ofNullable(next).map(TermsSessionDocValuesTest::text),
                before);
    }

    private TermsDocValues docValues() {
        return session.view().docValues().orElseThrow();
    }

    /** The session on {@code brand}'s doc values, Acme and Bolt shown. */
    private void onBrand() throws Exception {
        session.start();
        server.clear();
        session.show("brand", TermsRowKind.DOC_VALUES, null);
        assertThat(server.last(Methods.GET_DOC_VALUES).params())
                .isEqualTo(new GetDocValuesParams("brand", Optional.empty(), TermsModel.DOC_VALUES_PAGE));
        server.last(Methods.GET_DOC_VALUES).complete(values(0, null, "Acme", "Bolt"));
        server.clear();
    }

    @Test
    void aFieldWithDocValuesHasARowAfterItsTerms() {
        TermsView view = session.start();

        assertThat(view.rows())
                .extracting(TermsFieldRow::kind)
                .containsExactly(TermsRowKind.TERMS, TermsRowKind.DOC_VALUES, TermsRowKind.DOC_VALUES);
        assertThat(view.docValues()).isEmpty();
    }

    @Test
    void aSortedRowListsItsValuesAndSeeksThem() throws Exception {
        onBrand();

        TermsDocValues shown = docValues();
        assertThat(shown.type()).isEqualTo(DocValuesType.SORTED);
        assertThat(shown.canCompare()).isTrue();
        assertThat(shown.values().orElseThrow().entries())
                .extracting(DocValueEntry::value)
                .containsExactly(text("Acme"), text("Bolt"));
        assertThat(shown.search())
                .contains(new TermsDocValueSearch("brand", DocValuesNumber.LONG, false, List.of("Acme")));
        assertThat(session.view().canSeek()).isTrue();

        session.seek("B");
        assertThat(server.last(Methods.GET_DOC_VALUES).params())
                .isEqualTo(new GetDocValuesParams(
                        "brand",
                        Optional.of(text("B")),
                        TermsModel.DOC_VALUES_PAGE,
                        OptionalInt.of(TermsModel.TERMS_BEFORE)));
        server.last(Methods.GET_DOC_VALUES).complete(values(1, null, "Acme", "Bolt"));

        assertThat(docValues().values().orElseThrow().selected()).isEqualTo(1);
        assertThat(docValues().values().orElseThrow().from()).contains(text("B"));
    }

    @Test
    void aCountIsAJobThatIsPolledUntilItsOutcome() throws Exception {
        session.start();
        session.show("price", TermsRowKind.DOC_VALUES, null);
        assertThat(server.calls(Methods.GET_DOC_VALUES))
                .as("a numeric field lists no values")
                .isEmpty();
        assertThat(docValues().canCompare()).isFalse();

        session.countDocValues();
        assertThat(server.last(Methods.START_DOC_VALUES_STATS).params())
                .isEqualTo(new StartDocValuesStatsParams("price", TermsModel.DOC_VALUES_TOP));
        server.last(Methods.START_DOC_VALUES_STATS).complete(new JobStarted(5));
        assertThat(docValues().stats().orElseThrow().running()).isTrue();

        scheduler.advance(10);
        assertThat(server.last(Methods.GET_DOC_VALUES_STATS).params()).isEqualTo(new JobParams(5));
        server.last(Methods.GET_DOC_VALUES_STATS).complete(new GetDocValuesStatsResult(40, Optional.empty()));
        assertThat(docValues().stats().orElseThrow().documentsRead()).isEqualTo(40);

        long half = Double.doubleToRawLongBits(0.5);
        DocValuesStats stats = new DocValuesStats(
                "price",
                DocValuesType.NUMERIC,
                50,
                0,
                50,
                1,
                false,
                List.of(),
                List.of(new DocValueNumberCount(half, 50)),
                OptionalLong.of(half),
                OptionalLong.of(half),
                OptionalInt.empty(),
                OptionalInt.empty());
        scheduler.advance(10);
        server.last(Methods.GET_DOC_VALUES_STATS).complete(new GetDocValuesStatsResult(50, Optional.of(stats)));

        assertThat(docValues().stats().orElseThrow().running()).isFalse();
        assertThat(docValues().stats().orElseThrow().stats()).contains(stats);
        session.number(DocValuesNumber.DOUBLE);
        assertThat(docValues().stats().orElseThrow().numbers())
                .containsExactly(new TermsDocValueNumber(half, "0.5", 50));
        assertThat(docValues().stats().orElseThrow().min()).contains("0.5");

        int polls = server.calls(Methods.GET_DOC_VALUES_STATS).size();
        scheduler.advance(1000);
        assertThat(server.calls(Methods.GET_DOC_VALUES_STATS))
                .as("no polls once done")
                .hasSize(polls);
    }

    @Test
    void aComparisonSaysWhatItFound() throws Exception {
        onBrand();

        session.compareDocValues();
        server.last(Methods.START_DOC_VALUES_COMPARISON).complete(new JobStarted(6));
        scheduler.advance(10);
        DocValuesComparison comparison =
                new DocValuesComparison("brand", 1, 2, 2, List.of(text("Acme")), List.of(text("acme")), 2, 2, 2, 0);
        server.last(Methods.GET_DOC_VALUES_COMPARISON)
                .complete(new GetDocValuesComparisonResult(4, Optional.of(comparison)));

        assertThat(docValues().comparison().orElseThrow().comparison()).contains(comparison);
        assertThat(docValues()
                        .comparison()
                        .orElseThrow()
                        .summary()
                        .orElseThrow()
                        .key())
                .isEqualTo("client-terms-doc-values-lowercased");
    }

    @Test
    void aCancelStopsTheJobsThatRun() throws Exception {
        onBrand();
        session.countDocValues();
        server.last(Methods.START_DOC_VALUES_STATS).complete(new JobStarted(8));
        session.compareDocValues();

        TermsView cancelled = session.cancelDocValues();

        assertThat(server.last(Methods.CANCEL_JOB).params()).isEqualTo(new JobParams(8));
        assertThat(cancelled.docValues().orElseThrow().stats()).isEmpty();
        assertThat(cancelled.docValues().orElseThrow().comparison()).isEmpty();
        // The comparison started after its cancel: cancelled too.
        server.last(Methods.START_DOC_VALUES_COMPARISON).complete(new JobStarted(9));
        assertThat(server.last(Methods.CANCEL_JOB).params()).isEqualTo(new JobParams(9));
    }

    @Test
    void aReopenCancelsTheJobsAndKeepsTheRow() throws Exception {
        onBrand();
        session.countDocValues();
        server.last(Methods.START_DOC_VALUES_STATS).complete(new JobStarted(8));

        session.reopened(FIELDS);

        assertThat(server.last(Methods.CANCEL_JOB).params()).isEqualTo(new JobParams(8));
        assertThat(server.last(Methods.GET_DOC_VALUES).params())
                .isEqualTo(new GetDocValuesParams("brand", Optional.empty(), TermsModel.DOC_VALUES_PAGE));
        assertThat(session.view().docValues().orElseThrow().stats()).isEmpty();
    }
}
