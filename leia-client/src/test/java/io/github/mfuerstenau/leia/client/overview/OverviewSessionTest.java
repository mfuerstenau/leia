package io.github.mfuerstenau.leia.client.overview;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import io.github.mfuerstenau.leia.client.i18n.Messages;
import io.github.mfuerstenau.leia.client.session.ManualScheduler;
import io.github.mfuerstenau.leia.client.session.RecordingSink;
import io.github.mfuerstenau.leia.client.session.ScriptedBackend;
import io.github.mfuerstenau.leia.protocol.ErrorCode;
import io.github.mfuerstenau.leia.protocol.Methods;
import io.github.mfuerstenau.leia.protocol.RpcException;
import io.github.mfuerstenau.leia.protocol.app.i18n.Message;
import io.github.mfuerstenau.leia.protocol.app.overview.OverviewSchema;
import io.github.mfuerstenau.leia.protocol.app.overview.OverviewSort;
import io.github.mfuerstenau.leia.protocol.app.overview.OverviewView;
import io.github.mfuerstenau.leia.protocol.app.overview.StoredFieldsScanState;
import io.github.mfuerstenau.leia.protocol.app.overview.TermScanState;
import io.github.mfuerstenau.leia.protocol.app.session.SessionChanged;
import io.github.mfuerstenau.leia.protocol.convert.ConvertChange;
import io.github.mfuerstenau.leia.protocol.convert.ConvertChangeKind;
import io.github.mfuerstenau.leia.protocol.convert.ConvertPart;
import io.github.mfuerstenau.leia.protocol.convert.ConvertWarning;
import io.github.mfuerstenau.leia.protocol.convert.ConvertWarningKind;
import io.github.mfuerstenau.leia.protocol.document.GetStoredFieldsScanResult;
import io.github.mfuerstenau.leia.protocol.document.StartStoredFieldsScanParams;
import io.github.mfuerstenau.leia.protocol.document.StoredField;
import io.github.mfuerstenau.leia.protocol.document.StoredFields;
import io.github.mfuerstenau.leia.protocol.index.DocValuesType;
import io.github.mfuerstenau.leia.protocol.index.GetIndexStatsResult;
import io.github.mfuerstenau.leia.protocol.index.GetSchemaDifferencesParams;
import io.github.mfuerstenau.leia.protocol.index.GetSchemaDifferencesResult;
import io.github.mfuerstenau.leia.protocol.index.IndexField;
import io.github.mfuerstenau.leia.protocol.index.IndexOptions;
import io.github.mfuerstenau.leia.protocol.index.IndexSchemaDifferences;
import io.github.mfuerstenau.leia.protocol.index.TermStats;
import io.github.mfuerstenau.leia.protocol.job.CancelJobResult;
import io.github.mfuerstenau.leia.protocol.job.JobParams;
import io.github.mfuerstenau.leia.protocol.job.JobStarted;
import io.github.mfuerstenau.leia.protocol.terms.FieldTerms;
import io.github.mfuerstenau.leia.protocol.terms.GetFieldTermScanResult;
import io.github.mfuerstenau.leia.protocol.terms.StartFieldTermScanParams;
import io.github.mfuerstenau.leia.protocol.terms.TopTerm;
import java.util.List;
import java.util.Optional;
import java.util.OptionalInt;
import org.junit.jupiter.api.Test;

/**
 * The overview's screen session (ADR 0140): it performs the model's requests on the server, polls
 * the jobs as {@code PollCadence} says, and notifies the changes that its own work made.
 */
class OverviewSessionTest {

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

    private static final GetIndexStatsResult STATS =
            stats(field("id", 0, true), field("body", 1, true), field("stored", 2, false));

    private final ScriptedBackend server = new ScriptedBackend();
    private final ManualScheduler scheduler = new ManualScheduler();
    private final RecordingSink sink = new RecordingSink();
    private final OverviewSession session =
            new OverviewSession(5, server, Runnable::run, scheduler, sink, STATS, List.of(), 50);

    private static GetFieldTermScanResult progress(long termsScanned) {
        return new GetFieldTermScanResult(termsScanned, Optional.empty());
    }

    private static GetFieldTermScanResult done(long unique, String... top) {
        return new GetFieldTermScanResult(
                unique,
                Optional.of(new FieldTerms(
                        "f",
                        unique,
                        List.of(top).stream()
                                .map(term -> new TopTerm(term, false, 1, 1))
                                .toList())));
    }

    /** Starts the scan of {@code field}, whose job is {@code jobId}. */
    private void scanStarted(String field, long jobId) throws RpcException {
        session.scanFields(List.of(field));
        server.last(Methods.START_FIELD_TERM_SCAN).complete(new JobStarted(jobId));
    }

    private List<Long> polledJobs() {
        return server.calls(Methods.GET_FIELD_TERM_SCAN).stream()
                .map(call -> ((JobParams) call.params()).jobId())
                .toList();
    }

    @Test
    void itsFirstViewIsVersionOne() {
        OverviewView view = session.view();

        assertThat(view.session()).isEqualTo(5);
        assertThat(view.version()).isEqualTo(1);
        assertThat(view.stats()).isEqualTo(STATS);
        assertThat(view.topN()).isEqualTo(50);
        assertThat(session.view().version()).isEqualTo(1);
        assertThat(server.calls()).isEmpty();
        assertThat(sink.changes()).isEmpty();
    }

    @Test
    void anOperationAnswersItsChangeWithoutANotification() {
        session.view();

        OverviewView selected = session.selectField(1);

        assertThat(selected.version()).isEqualTo(2);
        assertThat(selected.selectedRow()).hasValue(1);
        assertThat(session.selectField(1).version()).isEqualTo(2);
        assertThat(session.selectField(99).selectedRow()).hasValue(2);
        assertThat(session.sort(OverviewSort.NAME, null).sort()).isEqualTo(OverviewSort.NAME);
        assertThat(sink.changes()).isEmpty();
    }

    @Test
    void scanningAFieldStartsItsJobAndPollsIt() throws Exception {
        OverviewView scanning = session.scanFields(List.of("id"));

        assertThat(scanning.rows().getFirst().scan()).isEqualTo(TermScanState.RUNNING);
        assertThat(scanning.busy()).isTrue();
        assertThat(server.last(Methods.START_FIELD_TERM_SCAN).params())
                .isEqualTo(new StartFieldTermScanParams("id", 50));

        server.last(Methods.START_FIELD_TERM_SCAN).complete(new JobStarted(7));
        // The job's id shows nowhere, so nothing to notify.
        assertThat(sink.changes()).isEmpty();
        scheduler.advance(10);
        assertThat(polledJobs()).containsExactly(7L);

        server.last(Methods.GET_FIELD_TERM_SCAN).complete(progress(3));
        assertThat(sink.changes()).containsExactly(new SessionChanged(5, 2, false));
        assertThat(session.view().rows().getFirst().termsScanned()).hasValue(3);

        scheduler.advance(10);
        server.last(Methods.GET_FIELD_TERM_SCAN).complete(done(2, "a", "b"));
        OverviewView done = session.view();
        assertThat(done.rows().getFirst().uniqueTerms()).hasValue(2);
        assertThat(done.topTerms().orElseThrow().terms()).hasSize(2);
        assertThat(done.busy()).isFalse();

        scheduler.advance(1000);
        assertThat(polledJobs()).hasSize(2);
    }

    @Test
    void pollsTenTimesAt10msThenAt100ms() throws Exception {
        server.answer(Methods.GET_FIELD_TERM_SCAN, _ -> progress(0));
        scanStarted("id", 7);

        scheduler.advance(100);
        assertThat(polledJobs()).hasSize(10);
        scheduler.advance(99);
        assertThat(polledJobs()).hasSize(10);
        scheduler.advance(1);
        assertThat(polledJobs()).hasSize(11);
        scheduler.advance(100);
        assertThat(polledJobs()).hasSize(12);
    }

    @Test
    void aPollInFlightIsNotSentAgain() throws Exception {
        scanStarted("id", 7);

        scheduler.advance(300);
        assertThat(polledJobs()).hasSize(1);

        server.last(Methods.GET_FIELD_TERM_SCAN).complete(progress(1));
        scheduler.advance(100);
        assertThat(polledJobs()).hasSize(2);
    }

    @Test
    void aDoneScanStartsTheNextQueued() throws Exception {
        session.scanFields(List.of("id", "body"));
        server.last(Methods.START_FIELD_TERM_SCAN).complete(new JobStarted(7));
        scheduler.advance(10);

        server.last(Methods.GET_FIELD_TERM_SCAN).complete(done(1, "a"));

        assertThat(server.last(Methods.START_FIELD_TERM_SCAN).params())
                .isEqualTo(new StartFieldTermScanParams("body", 50));
        assertThat(session.view().rows().get(1).scan()).isEqualTo(TermScanState.RUNNING);
    }

    @Test
    void notifiesOnceUntilTheViewIsHandedOut() throws Exception {
        scanStarted("id", 7);
        long version = session.view().version();

        scheduler.advance(10);
        server.last(Methods.GET_FIELD_TERM_SCAN).complete(progress(1));
        scheduler.advance(10);
        server.last(Methods.GET_FIELD_TERM_SCAN).complete(progress(2));
        assertThat(sink.changes()).containsExactly(new SessionChanged(5, version + 1, false));

        assertThat(session.view().version()).isEqualTo(version + 2);
        scheduler.advance(10);
        server.last(Methods.GET_FIELD_TERM_SCAN).complete(progress(3));
        assertThat(sink.changes()).endsWith(new SessionChanged(5, version + 3, false));
    }

    @Test
    void aProgressThatChangesNothingNeitherCountsNorNotifies() throws Exception {
        scanStarted("id", 7);
        long version = session.view().version();

        scheduler.advance(10);
        server.last(Methods.GET_FIELD_TERM_SCAN).complete(progress(0));

        assertThat(sink.changes()).isEmpty();
        assertThat(session.view().version()).isEqualTo(version);
    }

    @Test
    void cancelStopsTheJobOnTheServer() throws Exception {
        server.answer(Methods.CANCEL_JOB, _ -> new CancelJobResult(true));
        scanStarted("id", 7);

        OverviewView cancelled = session.cancel();

        assertThat(cancelled.busy()).isFalse();
        assertThat(cancelled.rows().getFirst().scan()).isEqualTo(TermScanState.NOT_SCANNED);
        assertThat(server.last(Methods.CANCEL_JOB).params()).isEqualTo(new JobParams(7));
        scheduler.advance(1000);
        assertThat(polledJobs()).isEmpty();
    }

    @Test
    void aScanCancelledBeforeItsJobStartedIsCancelledWhenItDoes() throws Exception {
        session.scanFields(List.of("id"));
        session.cancel();
        assertThat(server.calls(Methods.CANCEL_JOB)).isEmpty();

        server.last(Methods.START_FIELD_TERM_SCAN).complete(new JobStarted(7));

        assertThat(server.last(Methods.CANCEL_JOB).params()).isEqualTo(new JobParams(7));
    }

    @Test
    void aFailedStartMarksTheFieldFailedAndGoesOn() throws Exception {
        session.scanFields(List.of("id", "body"));

        server.last(Methods.START_FIELD_TERM_SCAN).fail(new RpcException(ErrorCode.NOT_SUPPORTED, "No terms"));

        OverviewView view = session.view();
        assertThat(view.rows().getFirst().scan()).isEqualTo(TermScanState.FAILED);
        assertThat(view.rows().getFirst().error().map(Message::fallback)).hasValue("No terms (NOT_SUPPORTED -32019)");
        assertThat(server.last(Methods.START_FIELD_TERM_SCAN).params())
                .isEqualTo(new StartFieldTermScanParams("body", 50));
    }

    @Test
    void aFailedPollFailsTheScan() throws Exception {
        scanStarted("id", 7);
        scheduler.advance(10);

        server.last(Methods.GET_FIELD_TERM_SCAN).fail(new RpcException(ErrorCode.JOB_NOT_FOUND, "Gone"));

        assertThat(session.view().rows().getFirst().error().map(Message::fallback))
                .hasValue("Gone (JOB_NOT_FOUND -32007)");
    }

    @Test
    void anUnexpectedFailureFailsTheScanToo() throws Exception {
        scanStarted("id", 7);
        scheduler.advance(10);

        server.last(Methods.GET_FIELD_TERM_SCAN).fail(new IllegalStateException("bug"));

        assertThat(session.view().rows().getFirst().error().map(Message::fallback))
                .hasValueSatisfying(error -> assertThat(error).contains("bug"));
    }

    @Test
    void theStoredFieldsScanIsPolledToItsFields() {
        OverviewView started = session.scanStoredFields();

        assertThat(started.storedFields().orElseThrow().state()).isEqualTo(StoredFieldsScanState.RUNNING);
        assertThat(server.last(Methods.START_STORED_FIELDS_SCAN).params())
                .isEqualTo(new StartStoredFieldsScanParams(false));
        server.last(Methods.START_STORED_FIELDS_SCAN).complete(new JobStarted(8));
        scheduler.advance(10);
        assertThat(server.last(Methods.GET_STORED_FIELDS_SCAN).params()).isEqualTo(new JobParams(8));

        StoredFields fields = new StoredFields(List.of(new StoredField("stored", 9, 10)), 1, 0, 5);
        server.last(Methods.GET_STORED_FIELDS_SCAN).complete(new GetStoredFieldsScanResult(10, Optional.of(fields)));

        OverviewView done = session.view();
        assertThat(done.storedFields().orElseThrow().fields()).hasValue(fields);
        assertThat(done.rows().get(2).storedDocs()).hasValue(9);
        assertThat(done.busy()).isFalse();
    }

    @Test
    void aReopenKeepsTheSortTheSelectionAndTheIdAndDropsTheOldJobsReplies() throws Exception {
        session.sort(OverviewSort.NAME, null);
        session.selectField(1);
        scanStarted("id", 7);
        scheduler.advance(10);
        long before = session.view().version();

        session.reopened(stats(field("id", 0, true), field("body", 1, true), field("new", 2, true)));

        assertThat(sink.changes()).containsExactly(new SessionChanged(5, before + 1, false));
        OverviewView reopened = session.view();
        assertThat(reopened.session()).isEqualTo(5);
        assertThat(reopened.stats().fields()).extracting(IndexField::name).contains("new");
        assertThat(reopened.sort()).isEqualTo(OverviewSort.NAME);
        assertThat(OverviewViews.selectedField(reopened).map(IndexField::name)).hasValue("id");
        assertThat(reopened.busy()).isFalse();

        server.last(Methods.GET_FIELD_TERM_SCAN).complete(done(1, "a"));
        assertThat(session.view().rows())
                .allSatisfy(row -> assertThat(row.scan()).isEqualTo(TermScanState.NOT_SCANNED));
        scheduler.advance(1000);
        assertThat(polledJobs()).containsExactly(7L);
    }

    @Test
    void closeCancelsItsJobsAndStopsPolling() throws Exception {
        scanStarted("id", 7);
        session.scanStoredFields();
        server.last(Methods.START_STORED_FIELDS_SCAN).complete(new JobStarted(8));

        session.close();

        assertThat(server.calls(Methods.CANCEL_JOB))
                .extracting(call -> ((JobParams) call.params()).jobId())
                .containsExactlyInAnyOrder(7L, 8L);
        scheduler.advance(1000);
        assertThat(polledJobs()).isEmpty();
        assertThat(sink.changes()).isEmpty();
    }

    @Test
    void aJobThatStartsAfterTheCloseIsCancelled() throws Exception {
        session.scanFields(List.of("id"));

        session.close();
        server.last(Methods.START_FIELD_TERM_SCAN).complete(new JobStarted(7));

        assertThat(server.last(Methods.CANCEL_JOB).params()).isEqualTo(new JobParams(7));
        scheduler.advance(1000);
        assertThat(polledJobs()).isEmpty();
    }

    @Test
    void anEndedSessionSaysSoAndCallsNothing() throws Exception {
        scanStarted("id", 7);
        long version = session.view().version();
        server.clear();

        session.ended();

        assertThat(sink.changes()).containsExactly(new SessionChanged(5, version, true));
        scheduler.advance(1000);
        assertThat(server.calls()).isEmpty();
    }

    @Test
    void aTopNOutOfRangeIsInvalidParams() throws Exception {
        assertThatThrownBy(() -> session.setTopN(0))
                .isInstanceOfSatisfying(
                        RpcException.class, e -> assertThat(e.code()).isEqualTo(ErrorCode.INVALID_PARAMS));
        assertThatThrownBy(() -> session.setTopN(1001)).isInstanceOf(RpcException.class);

        assertThat(session.setTopN(1000).topN()).isEqualTo(1000);
    }

    @Test
    void anUnknownFieldIsFieldNotFoundAndScansNothing() {
        assertThatThrownBy(() -> session.scanFields(List.of("id", "nope")))
                .isInstanceOfSatisfying(
                        RpcException.class, e -> assertThat(e.code()).isEqualTo(ErrorCode.FIELD_NOT_FOUND));

        assertThat(server.calls()).isEmpty();
    }

    @Test
    void aFieldWithoutPostingsIsLeftOut() throws Exception {
        OverviewView view = session.scanFields(List.of("stored"));

        assertThat(view.busy()).isFalse();
        assertThat(server.calls()).isEmpty();
    }

    @Test
    void selectsATopTermOnceTheScanIsDone() throws Exception {
        scanStarted("id", 7);
        scheduler.advance(10);
        server.last(Methods.GET_FIELD_TERM_SCAN).complete(done(3, "a", "b", "c"));

        OverviewView selected = session.selectTerm(9);

        assertThat(selected.topTerms().orElseThrow().selected()).isEqualTo(2);
    }

    /** A session of an index whose runtime has {@code SCHEMA_DIFFERENCES} (ADR 0160), started. */
    private OverviewSession schemaSession() {
        OverviewSession schema =
                new OverviewSession(6, server, Runnable::run, scheduler, sink, STATS, List.of(), 50, true);
        schema.start();
        return schema;
    }

    private static GetSchemaDifferencesResult bodyDiffers() {
        return new GetSchemaDifferencesResult(List.of(new IndexSchemaDifferences(
                "/data",
                List.of(new ConvertChange(
                        "body", ConvertChangeKind.POSTINGS, "_0", "_1", List.of(ConvertPart.FREQS), IndexOptions.DOCS)),
                List.of(new ConvertWarning(
                        ConvertWarningKind.UNSORTED_SEGMENT, Optional.of("_1"), OptionalInt.empty())),
                List.of())));
    }

    @Test
    void withoutTheFeatureTheSchemaIsNotChecked() {
        session.start();

        assertThat(server.calls(Methods.GET_SCHEMA_DIFFERENCES)).isEmpty();
        assertThat(session.view().schema()).isEmpty();
        assertThat(session.view().rows())
                .allSatisfy(row -> assertThat(row.schema()).isEmpty());
    }

    @Test
    void theSchemaIsCheckedOnStartAndItsFindingsShowPerFieldAndForTheIndex() {
        OverviewSession schema = schemaSession();
        assertThat(server.last(Methods.GET_SCHEMA_DIFFERENCES).params()).isEqualTo(new GetSchemaDifferencesParams());
        assertThat(schema.view().schema()).isEmpty();

        server.last(Methods.GET_SCHEMA_DIFFERENCES).complete(bodyDiffers());

        assertThat(sink.changes()).containsExactly(new SessionChanged(6, 2, false));
        OverviewView view = schema.view();
        OverviewSchema found = view.schema().orElseThrow();
        assertThat(found.fields()).isEqualTo(1);
        assertThat(found.index()).extracting(Messages::english).containsExactly("not sorted by the index sort: _1");
        assertThat(found.error()).isEmpty();
        assertThat(view.rows())
                .filteredOn(row -> OverviewViews.field(view, row).name().equals("body"))
                .singleElement()
                .satisfies(row -> assertThat(row.schema())
                        .extracting(Messages::english)
                        .containsExactly("freqs in _0, only docs in _1"));
        assertThat(view.rows())
                .filteredOn(row -> !OverviewViews.field(view, row).name().equals("body"))
                .allSatisfy(row -> assertThat(row.schema()).isEmpty());
    }

    @Test
    void aReopenChecksAgainAndDropsTheEarlierReply() {
        OverviewSession schema = schemaSession();
        GetSchemaDifferencesResult agree = new GetSchemaDifferencesResult(
                List.of(new IndexSchemaDifferences("/data", List.of(), List.of(), List.of())));

        schema.reopened(STATS);

        assertThat(server.calls(Methods.GET_SCHEMA_DIFFERENCES)).hasSize(2);
        server.last(Methods.GET_SCHEMA_DIFFERENCES).complete(agree);
        server.calls(Methods.GET_SCHEMA_DIFFERENCES).getFirst().complete(bodyDiffers());
        OverviewSchema found = schema.view().schema().orElseThrow();
        assertThat(found.fields()).isZero();
        assertThat(found.index()).isEmpty();
    }

    @Test
    void notSupportedShowsNothingAndAnotherFailureShowsAsTheChecksError() {
        OverviewSession schema = schemaSession();
        server.last(Methods.GET_SCHEMA_DIFFERENCES).fail(new RpcException(ErrorCode.NOT_SUPPORTED, "No copy"));
        assertThat(schema.view().schema()).isEmpty();

        schema.reopened(STATS);
        server.last(Methods.GET_SCHEMA_DIFFERENCES)
                .fail(new RpcException(ErrorCode.INDEX_NOT_READABLE, "Cannot read the index: boom"));

        OverviewSchema failed = schema.view().schema().orElseThrow();
        assertThat(failed.fields()).isZero();
        assertThat(failed.error()).isPresent();
        assertThat(Messages.english(failed.error().orElseThrow())).contains("boom");
    }
}
