package io.github.mfuerstenau.leia.client.overview;

import io.github.mfuerstenau.leia.client.errors.Errors;
import io.github.mfuerstenau.leia.client.jobs.JobPoller;
import io.github.mfuerstenau.leia.client.jobs.PollCadence;
import io.github.mfuerstenau.leia.client.session.Failures;
import io.github.mfuerstenau.leia.client.session.Scheduler;
import io.github.mfuerstenau.leia.client.session.ScreenSession;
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
import java.util.function.BiConsumer;
import java.util.function.Consumer;
import java.util.logging.Level;
import java.util.logging.Logger;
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
public final class OverviewSession implements ScreenSession {

    private static final Logger LOG = Logger.getLogger(OverviewSession.class.getName());

    /** A job to poll, with the id of the model's scan that it is. */
    private sealed interface Poll {
        record Scan(long scanId, long jobId) implements Poll {}

        record StoredFields(long scanId, long jobId) implements Poll {}
    }

    private final long id;
    private final Backend server;
    private final Executor clientThread;
    private final Scheduler scheduler;
    private final ViewVersion version;
    private final JobPoller<Poll> poller = new JobPoller<>();

    /** Whether the index's runtime checks the schema across segments (ADR 0160). */
    private final boolean schemaDifferences;

    private OverviewModel model;

    /** The ids of the model's scans, which go on across reopens, so that a reply of an earlier one is dropped. */
    private long nextScanId = 1;

    /** What the view showed last, without its version. */
    private @Nullable OverviewView shown;

    private boolean ticking;
    private boolean closed;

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
        this.schemaDifferences = schemaDifferences;
        this.id = id;
        this.server = server;
        this.clientThread = clientThread;
        this.scheduler = scheduler;
        this.version = new ViewVersion(id, sink);
        this.model = new OverviewModel(stats, skipped, topN, () -> nextScanId++);
    }

    @Override
    public long id() {
        return id;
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
        closed = true;
        while (model.busy()) {
            model.cancel().ifPresent(this::perform);
        }
    }

    /** The session ended because the index was closed or another opened, whose server stopped its jobs: says so. */
    @Override
    public void ended() {
        closed = true;
        version.closed();
    }

    /** The view, as an operation's answer: a new version if it changed, handed out. */
    private OverviewView answer() {
        OverviewView content = OverviewViews.of(model, id, 0);
        if (!content.equals(shown)) {
            shown = content;
            version.next();
        }
        version.handedOut();
        watch();
        return withVersion(content);
    }

    /** After the session's own work: a new version, notified, if the view changed. */
    private void changed() {
        if (closed) {
            return;
        }
        OverviewView content = OverviewViews.of(model, id, 0);
        if (!content.equals(shown)) {
            shown = content;
            version.changed();
        }
        watch();
    }

    private OverviewView withVersion(OverviewView content) {
        return new OverviewView(
                content.session(),
                version.version(),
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
            if (closed) {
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
            if (closed) {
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

    private void cancelJob(long jobId) {
        replied(server.call(Methods.CANCEL_JOB, new JobParams(jobId)), (_, error) -> {
            if (error != null) {
                LOG.log(Level.FINE, error, () -> "Cannot cancel job " + jobId);
            }
        });
    }

    /** Runs {@code reply} with the outcome of {@code call} on the client's thread. */
    private <R> void replied(CompletableFuture<R> call, BiConsumer<@Nullable R, @Nullable Throwable> reply) {
        // The reply handles the failure itself.
        var _ = call.whenCompleteAsync(reply, clientThread);
    }

    /** How a failure shows in the view. */
    private static Message message(@Nullable Throwable error) {
        return Failures.of(error, "A scan of the overview");
    }

    /** The jobs to poll now. */
    private List<Poll> polls() {
        if (closed) {
            return List.of();
        }
        List<Poll> polls = new ArrayList<>();
        model.scanJob().ifPresent(job -> polls.add(new Poll.Scan(job[0], job[1])));
        model.storedFieldsJob().ifPresent(job -> polls.add(new Poll.StoredFields(job[0], job[1])));
        return polls;
    }

    /** After each event: a new round of first polls if the jobs changed, and the tick after them. */
    private void watch() {
        if (poller.watch(polls())) {
            scheduleFirstPoll();
        }
    }

    private void scheduleFirstPoll() {
        if (!poller.firstPollsLeft()) {
            scheduleTick();
            return;
        }
        long round = poller.round();
        scheduler.after(PollCadence.FIRST_INTERVAL, () -> {
            if (!closed && poller.firstPollDue(round)) {
                poll();
                scheduleFirstPoll();
            }
        });
    }

    /** Polls every {@link PollCadence#INTERVAL} while there are jobs, outside a round of first polls. */
    private void scheduleTick() {
        if (ticking || polls().isEmpty()) {
            return;
        }
        ticking = true;
        scheduler.after(PollCadence.INTERVAL, () -> {
            ticking = false;
            if (closed) {
                return;
            }
            if (!poller.firstPollsLeft()) {
                poll();
            }
            scheduleTick();
        });
    }

    private void poll() {
        for (Poll poll : polls()) {
            if (!poller.send(poll)) {
                continue;
            }
            switch (poll) {
                case Poll.Scan scan ->
                    polled(
                            poll,
                            server.call(Methods.GET_FIELD_TERM_SCAN, new JobParams(scan.jobId())),
                            result -> model.scanProgress(scan.scanId(), result),
                            error -> model.scanFailed(scan.scanId(), error));
                case Poll.StoredFields scan ->
                    polled(
                            poll,
                            server.call(Methods.GET_STORED_FIELDS_SCAN, new JobParams(scan.jobId())),
                            none(result -> model.storedFieldsProgress(scan.scanId(), result)),
                            none(error -> model.storedFieldsFailed(scan.scanId(), error)));
            }
        }
    }

    private <R> void polled(Poll poll, CompletableFuture<R> call, Step<R> progress, Step<Message> failed) {
        replied(call, (result, error) -> {
            poller.returned(poll);
            if (closed) {
                return;
            }
            Optional<OverviewModel.Request> next =
                    result != null ? progress.apply(result) : failed.apply(message(error));
            next.ifPresent(this::perform);
            changed();
        });
    }

    /** Hands a reply to {@code consumer}; for the stored fields scan, whose replies ask for no request. */
    private static <T> Step<T> none(Consumer<T> consumer) {
        return value -> {
            consumer.accept(value);
            return Optional.empty();
        };
    }
}
