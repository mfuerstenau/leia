package io.github.mfuerstenau.leia.client.overview;

import io.github.mfuerstenau.leia.client.errors.Errors;
import io.github.mfuerstenau.leia.client.jobs.PollCadence;
import io.github.mfuerstenau.leia.client.session.Failures;
import io.github.mfuerstenau.leia.client.session.JobSession;
import io.github.mfuerstenau.leia.client.session.Scheduler;
import io.github.mfuerstenau.leia.client.session.ViewVersion;
import io.github.mfuerstenau.leia.protocol.Backend;
import io.github.mfuerstenau.leia.protocol.ErrorCode;
import io.github.mfuerstenau.leia.protocol.Methods;
import io.github.mfuerstenau.leia.protocol.NotificationSink;
import io.github.mfuerstenau.leia.protocol.RpcException;
import io.github.mfuerstenau.leia.protocol.app.i18n.Message;
import io.github.mfuerstenau.leia.protocol.app.overview.OverviewSort;
import io.github.mfuerstenau.leia.protocol.app.overview.OverviewView;
import io.github.mfuerstenau.leia.protocol.app.overview.StartOverviewParams;
import io.github.mfuerstenau.leia.protocol.document.StartStoredFieldsScanParams;
import io.github.mfuerstenau.leia.protocol.index.GetIndexStatsResult;
import io.github.mfuerstenau.leia.protocol.index.GetSchemaDifferencesParams;
import io.github.mfuerstenau.leia.protocol.index.SkippedIndex;
import io.github.mfuerstenau.leia.protocol.job.JobParams;
import io.github.mfuerstenau.leia.protocol.job.JobStarted;
import io.github.mfuerstenau.leia.protocol.terms.StartFieldTermScanParams;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import java.util.Optional;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.Executor;
import java.util.function.Consumer;
import org.jspecify.annotations.Nullable;

/**
 * The overview's screen session (ADR 0140): holds an {@link OverviewModel}, performs its requests on
 * the server, polls its jobs at {@link PollCadence}'s pace, and hands out the model's state as an
 * {@link OverviewView}. An operation answers the view it made; a change of the session's own, such as
 * a scan's progress, is notified through its {@link ViewVersion}.
 *
 * <p>Not thread-safe: everything runs on the client's thread, which {@code clientThread} and {@code
 * scheduler} run the replies and the polls on. Its calls go to the server directly.
 */
public final class OverviewSession extends JobSession<OverviewView, OverviewSession.Poll> {

    /** A job to poll, with the id of the model's scan that it is. */
    sealed interface Poll {
        record Scan(long scanId, long jobId) implements Poll {}

        record StoredFields(long scanId, long jobId) implements Poll {}
    }

    /** Whether the index's runtime checks the schema across segments (ADR 0160). */
    private final boolean schemaDifferences;

    private OverviewModel model;

    /** The ids of the model's scans, which go on across reopens, so that a reply of an earlier one is dropped. */
    private long nextScanId = 1;

    /**
     * The overview of the open index, with these statistics and skipped index directories, showing
     * {@code topN} top terms.
     *
     * @param id the session's id
     * @param server the server's backend, which the scans run on
     * @param clientThread runs the replies of the server's calls on the client's thread
     * @param scheduler runs the polls on the client's thread
     * @param sink where the changes are notified
     */
    public OverviewSession(
            long id,
            Backend server,
            Executor clientThread,
            Scheduler scheduler,
            NotificationSink sink,
            GetIndexStatsResult stats,
            List<SkippedIndex> skipped,
            int topN) {
        this(id, server, clientThread, scheduler, sink, stats, skipped, topN, false);
    }

    /**
     * As above, and whether the index's runtime has {@code SCHEMA_DIFFERENCES}, so that {@link
     * #start} and each reopen check the schema across the segments (ADR 0160).
     */
    public OverviewSession(
            long id,
            Backend server,
            Executor clientThread,
            Scheduler scheduler,
            NotificationSink sink,
            GetIndexStatsResult stats,
            List<SkippedIndex> skipped,
            int topN,
            boolean schemaDifferences) {
        super(id, server, clientThread, scheduler, sink);
        this.schemaDifferences = schemaDifferences;
        this.model = new OverviewModel(stats, skipped, topN, () -> nextScanId++);
    }

    /** Starts the session's own work: the check of the schema across the segments, where there is one. */
    public void start() {
        checkSchema();
    }

    /** The view now, which the frontend takes: the next change is notified again. */
    public OverviewView view() {
        return answer();
    }

    /** Selects a row of the fields, or the nearest there is. */
    public OverviewView selectField(int row) {
        model.selectRow(row);
        return answer();
    }

    /** Selects a top term of the selected field, or the nearest there is; nothing before its scan is done. */
    public OverviewView selectTerm(int row) {
        model.selectTopTerm(row);
        return answer();
    }

    /**
     * Scans {@code fields} that need a scan, one at a time.
     *
     * @throws RpcException {@code FIELD_NOT_FOUND} for a name the index has no field of; nothing is
     *     scanned then
     */
    public OverviewView scanFields(List<String> fields) throws RpcException {
        for (String field : fields) {
            if (model.field(field).isEmpty()) {
                throw new RpcException(ErrorCode.FIELD_NOT_FOUND, "No field " + field);
            }
        }
        model.requestScans(fields).ifPresent(this::perform);
        return answer();
    }

    /** Scans the stored fields, unless they are being scanned. */
    public OverviewView scanStoredFields() {
        model.requestStoredFields().ifPresent(this::perform);
        return answer();
    }

    /**
     * Shows {@code topN} top terms, and scans for as many from now on.
     *
     * @throws RpcException {@code INVALID_PARAMS} unless it is from 1 to {@link StartOverviewParams#MAX_TOP_N}
     */
    public OverviewView setTopN(int topN) throws RpcException {
        checkTopN(topN);
        model.setTopN(topN);
        return answer();
    }

    /** @throws RpcException {@code INVALID_PARAMS} unless {@code topN} is from 1 to {@link StartOverviewParams#MAX_TOP_N} */
    public static void checkTopN(int topN) throws RpcException {
        if (topN < 1 || topN > StartOverviewParams.MAX_TOP_N) {
            throw new RpcException(
                    ErrorCode.INVALID_PARAMS,
                    "topN must be from 1 to " + StartOverviewParams.MAX_TOP_N + ", not " + topN);
        }
    }

    /** Sorts by {@code sort}, the other way if {@code descending}, or in the direction it starts in if null. */
    public OverviewView sort(OverviewSort sort, @Nullable Boolean descending) {
        model.sort(sort, descending);
        return answer();
    }

    /** Stops the running term scan and forgets the queued ones, or, if none runs, the scan of the stored fields. */
    public OverviewView cancel() {
        model.cancel().ifPresent(this::perform);
        return answer();
    }

    /**
     * The index was reopened with these statistics: the overview keeps its sort and selection, and
     * drops its scans, whose jobs the server stopped.
     */
    @Override
    public void reopened(GetIndexStatsResult stats) {
        model = model.reopened(stats);
        checkSchema();
        changed();
    }

    /** Closes the session at the frontend's asking: stops its jobs, and notifies nothing. */
    @Override
    public void close() {
        markClosed();
        while (model.busy()) {
            model.cancel().ifPresent(this::perform);
        }
    }

    @Override
    protected OverviewView view(long version) {
        return OverviewViews.of(model, id(), version);
    }

    /** {@code content} as version {@code version}, copied rather than made again. */
    @Override
    protected OverviewView stamped(OverviewView content, long version) {
        return new OverviewView(
                content.session(),
                version,
                content.stats(),
                content.skipped(),
                content.topN(),
                content.sort(),
                content.descending(),
                content.rows(),
                content.selectedRow(),
                content.totalTerms(),
                content.topTerms(),
                content.storedFields(),
                content.scanning(),
                content.busy(),
                content.schema());
    }

    /**
     * Asks the server where the schema differs across the segments (ADR 0160), unless the runtime
     * can't. {@code NOT_SUPPORTED} shows nothing; another failure shows as the check's error.
     */
    private void checkSchema() {
        if (!schemaDifferences) {
            return;
        }
        long check = model.requestSchema();
        replied(server.call(Methods.GET_SCHEMA_DIFFERENCES, new GetSchemaDifferencesParams()), (result, error) -> {
            if (isClosed()) {
                return;
            }
            if (result != null) {
                model.schemaChecked(check, result);
            } else {
                RpcException expected = Errors.expected(Objects.requireNonNull(error));
                if (expected == null || expected.code() != ErrorCode.NOT_SUPPORTED) {
                    model.schemaFailed(check, Failures.of(error, "The schema check"));
                }
            }
            changed();
        });
    }

    private void perform(OverviewModel.Request request) {
        switch (request) {
            case OverviewModel.Request.StartScan start ->
                started(
                        server.call(
                                Methods.START_FIELD_TERM_SCAN,
                                new StartFieldTermScanParams(start.field(), start.topN())),
                        jobId -> model.scanStarted(start.id(), jobId),
                        error -> model.scanFailed(start.id(), error));
            case OverviewModel.Request.StartStoredFields start ->
                started(
                        server.call(Methods.START_STORED_FIELDS_SCAN, new StartStoredFieldsScanParams(false)),
                        jobId -> model.storedFieldsStarted(start.id(), jobId),
                        none(error -> model.storedFieldsFailed(start.id(), error)));
            case OverviewModel.Request.Cancel cancel -> cancelJob(cancel.jobId());
        }
    }

    /** A function of the model that may ask for the next request. */
    @FunctionalInterface
    private interface Step<T> {
        Optional<OverviewModel.Request> apply(T value);
    }

    /** Reports the start of a job to the model, on the client's thread; a job that starts after the close is cancelled. */
    private void started(CompletableFuture<JobStarted> call, Step<Long> started, Step<Message> failed) {
        replied(call, (job, error) -> {
            if (isClosed()) {
                if (job != null) {
                    cancelJob(job.jobId());
                }
                return;
            }
            Optional<OverviewModel.Request> next =
                    job != null ? started.apply(job.jobId()) : failed.apply(message(error));
            next.ifPresent(this::perform);
            changed();
        });
    }

    /** How a failure shows in the view. */
    private static Message message(@Nullable Throwable error) {
        return Failures.of(error, "A scan of the overview");
    }

    @Override
    protected List<Poll> polls() {
        List<Poll> polls = new ArrayList<>();
        model.scanJob().ifPresent(job -> polls.add(new Poll.Scan(job[0], job[1])));
        model.storedFieldsJob().ifPresent(job -> polls.add(new Poll.StoredFields(job[0], job[1])));
        return polls;
    }

    @Override
    protected void poll(Poll poll) {
        switch (poll) {
            case Poll.Scan scan ->
                polled(
                        poll,
                        server.call(Methods.GET_FIELD_TERM_SCAN, new JobParams(scan.jobId())),
                        (result, error) -> (result != null
                                        ? model.scanProgress(scan.scanId(), result)
                                        : model.scanFailed(scan.scanId(), message(error)))
                                .ifPresent(this::perform));
            case Poll.StoredFields scan ->
                polled(
                        poll,
                        server.call(Methods.GET_STORED_FIELDS_SCAN, new JobParams(scan.jobId())),
                        (result, error) -> {
                            if (result != null) {
                                model.storedFieldsProgress(scan.scanId(), result);
                            } else {
                                model.storedFieldsFailed(scan.scanId(), message(error));
                            }
                        });
        }
    }

    /** Hands a reply to {@code consumer}; for the stored fields scan, whose replies ask for no request. */
    private static <T> Step<T> none(Consumer<T> consumer) {
        return value -> {
            consumer.accept(value);
            return Optional.empty();
        };
    }
}
