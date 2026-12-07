package io.github.mfuerstenau.leia.client.export;

import io.github.mfuerstenau.leia.client.export.ExportModel.Request;
import io.github.mfuerstenau.leia.client.i18n.Messages;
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
import io.github.mfuerstenau.leia.protocol.app.export.ExportView;
import io.github.mfuerstenau.leia.protocol.app.i18n.Message;
import io.github.mfuerstenau.leia.protocol.index.Feature;
import io.github.mfuerstenau.leia.protocol.index.GetIndexStatsResult;
import io.github.mfuerstenau.leia.protocol.job.JobParams;
import io.github.mfuerstenau.leia.protocol.terms.TermDelimiter;
import io.github.mfuerstenau.leia.protocol.terms.TermExportFormat;
import java.nio.file.Path;
import java.util.List;
import java.util.Set;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.Executor;
import java.util.function.BiConsumer;
import java.util.logging.Level;
import java.util.logging.Logger;
import org.jspecify.annotations.Nullable;

/**
 * The export window's session (ADR 0022, ADR 0030, ADR 0140, ADR 0149): holds an {@link
 * ExportModel}, starts the export of the terms of a field as a job of the server or of a document as
 * the client's {@link ExportJob}, follows it at {@link PollCadence}'s pace, and hands out the model's
 * state as an {@link ExportView}. It needs an index with a reader, and lives until the frontend
 * closes it, past the prompt while the export runs; the close stops the export. An operation answers
 * the view it made; a reply or poll that changed the view is notified through its {@link
 * ViewVersion}.
 *
 * <p>Not thread-safe: everything runs on the client's thread, which {@code clientThread} and {@code
 * scheduler} run the replies and the polls on.
 */
public final class ExportSession implements ScreenSession {

    private static final Logger LOG = Logger.getLogger(ExportSession.class.getName());

    /** The poll of the document's export, which is read in this process; a terms job's is its id. */
    private static final long DOCUMENT_POLL = -1;

    /** What the session needs of the open index. */
    public record Index(String path, GetIndexStatsResult stats, Set<Feature> features) {

        public Index {
            features = Set.copyOf(features);
        }
    }

    private final long id;
    private final Backend server;
    private final DocumentExporter exporter;
    private final Executor clientThread;
    private final Scheduler scheduler;
    private final ViewVersion version;
    private final JobPoller<Long> poller = new JobPoller<>();
    private final ExportModel model;
    private final @Nullable Path cwd;
    private Index index;

    /** The document's export while it starts or runs; or null. */
    private @Nullable ExportJob job;

    /** What the view showed last, without its version. */
    private @Nullable ExportView shown;

    private boolean ticking;
    private boolean closed;

    /**
     * The export window of {@code model} for the index opened as {@code index}.
     *
     * @param id the session's id
     * @param server the server's backend, which a terms export goes to
     * @param exporter exports a document over the server's backend
     * @param clientThread runs the replies of the server's calls on the client's thread
     * @param scheduler runs the polls on the client's thread
     * @param sink where the changes are notified
     * @param cwd what a path in the words is shown relative to
     */
    public ExportSession(
            long id,
            Backend server,
            DocumentExporter exporter,
            Executor clientThread,
            Scheduler scheduler,
            NotificationSink sink,
            ExportModel model,
            Index index,
            @Nullable Path cwd) {
        this.id = id;
        this.server = server;
        this.exporter = exporter;
        this.clientThread = clientThread;
        this.scheduler = scheduler;
        this.version = new ViewVersion(id, sink);
        this.model = model;
        this.index = index;
        this.cwd = cwd;
    }

    @Override
    public long id() {
        return id;
    }

    /** The first view, with the default file. */
    public ExportView start() {
        return answer();
    }

    /** The view now, which the frontend takes: the next change is notified again. */
    public ExportView view() {
        return answer();
    }

    /**
     * The options, each absolute, a null one unchanged; only in the form.
     *
     * @throws RpcException {@code INVALID_PARAMS} for an option of the other kind of export, {@code
     *     NOT_SUPPORTED} for the indexed terms of a document where the index can't rebuild them
     */
    public ExportView setOptions(
            @Nullable TermDelimiter delimiter, @Nullable TermExportFormat format, @Nullable Boolean indexedTerms)
            throws RpcException {
        switch (model.kind()) {
            case ExportModel.Kind.Terms _ -> {
                if (indexedTerms != null) {
                    throw new RpcException(
                            ErrorCode.INVALID_PARAMS, "The terms of a field have no indexed terms to rebuild");
                }
            }
            case ExportModel.Kind.Document document -> {
                if (delimiter != null || format != null) {
                    throw new RpcException(
                            ErrorCode.INVALID_PARAMS, "A document has no delimiter or format: only its terms do");
                }
                if (Boolean.TRUE.equals(indexedTerms) && !document.rebuilds()) {
                    throw new RpcException(
                            ErrorCode.NOT_SUPPORTED,
                            "The runtime of " + index.path() + " can't rebuild the indexed terms");
                }
            }
        }
        model.setOptions(delimiter, format, indexedTerms);
        return answer();
    }

    /** Starts the export into {@code file}, as typed, or asks first whether to overwrite it. */
    public ExportView write(String file) {
        model.submit(file).ifPresent(this::perform);
        return answer();
    }

    /** Starts the export of the document as text for the clipboard. */
    public ExportView copy() {
        model.toClipboard().ifPresent(this::perform);
        return answer();
    }

    @Override
    public void reopened(GetIndexStatsResult stats) {
        reopened(stats, index.features());
    }

    /** The index was reopened, which stopped the export that ran; the form takes what the index can do now. */
    @Override
    public void reopened(GetIndexStatsResult stats, Set<Feature> features) {
        index = new Index(index.path(), stats, features);
        model.reopened(features.contains(Feature.RECONSTRUCT)).ifPresent(this::perform);
        changed();
    }

    /** Closes the session, which stops its export. */
    @Override
    public void close() {
        closed = true;
        model.cancel().ifPresent(this::perform);
    }

    @Override
    public void ended() {
        closed = true;
        model.cancel().ifPresent(this::perform);
        version.closed();
    }

    /** The view, as an operation's answer: a new version if it changed, handed out with the copy, which goes. */
    private ExportView answer() {
        ExportView content = ExportViews.of(model, id, 0, cwd);
        if (!content.equals(shown)) {
            shown = content;
            version.next();
        }
        version.handedOut();
        watch();
        ExportView view = ExportViews.of(model, id, version.version(), cwd);
        if (view.copy().isPresent()) {
            model.copyTaken();
        }
        return view;
    }

    /** After a reply or a poll: a new version, notified, if the view changed. */
    private void changed() {
        if (closed) {
            return;
        }
        ExportView content = ExportViews.of(model, id, 0, cwd);
        if (!content.equals(shown)) {
            shown = content;
            version.changed();
        }
        watch();
    }

    private void perform(Request request) {
        switch (request) {
            case Request.Terms terms ->
                replied(server.call(Methods.START_EXPORT_TERMS, terms.params()), (started, error) -> {
                    if (closed) {
                        if (started != null) {
                            cancelJob(started.jobId());
                        }
                        return;
                    }
                    if (started != null) {
                        model.termsStarted(started.jobId()).ifPresent(this::perform);
                    } else {
                        model.failed(Failures.of(error, "The start of a terms export"));
                    }
                    changed();
                });
            case Request.Document document -> startDocument(document);
            case Request.CancelTerms cancel -> cancelJob(cancel.jobId());
            case Request.CancelDocument _ -> {
                ExportJob running = job;
                job = null;
                if (running != null) {
                    running.cancel();
                }
            }
        }
    }

    private void startDocument(Request.Document document) {
        List<String> indexDirs =
                model.kind() instanceof ExportModel.Kind.Document asked ? asked.indexDirs() : List.of();
        DocumentExporter.Target target = switch (document.target()) {
            case ExportModel.Target.File file ->
                new DocumentExporter.Target.File(Path.of(file.path()), file.overwrite(), indexDirs);
            case ExportModel.Target.Clipboard _ -> new DocumentExporter.Target.Text();
        };
        ExportJob started = exporter.start(DocumentExports.request(
                index.stats(),
                document.docId(),
                index.features().contains(Feature.TERM_VECTORS),
                document.indexedTerms(),
                index.path(),
                target));
        job = started;
        // The handler takes the outcome itself; done() never completes exceptionally.
        var _ = started.done()
                .whenCompleteAsync(
                        (done, _) -> {
                            if (job == started && !closed && done != null) {
                                take(started, done);
                                changed();
                            }
                        },
                        clientThread);
    }

    /** Takes how far the document's export {@code from} is. */
    private void take(ExportJob from, ExportJob.Snapshot now) {
        if (now.state() == ExportJob.State.FAILED) {
            model.failed(failure(now));
        } else {
            model.documentProgress(now);
        }
        if (now.ended() && job == from) {
            job = null;
        }
    }

    /** Why the document's export failed: the call that failed it, described, or the file refused. */
    private static Message failure(ExportJob.Snapshot failed) {
        Throwable cause = failed.cause();
        if (cause != null) {
            return Failures.of(cause, "A document export");
        }
        Message error = failed.error();
        return error != null ? error : Messages.of("client-export-failed");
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

    /** What to poll now: the terms job, or the document's export. */
    private List<Long> polls() {
        if (closed) {
            return List.of();
        }
        Long terms = model.termsJob();
        if (terms != null) {
            return List.of(terms);
        }
        return job != null ? List.of(DOCUMENT_POLL) : List.of();
    }

    /** After each event: a new round of first polls if the export changed, and the tick after them. */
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

    /** Polls every {@link PollCadence#INTERVAL} while the export runs, outside a round of first polls. */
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
        for (Long poll : polls()) {
            if (poll == DOCUMENT_POLL) {
                ExportJob running = job;
                if (running != null) {
                    take(running, running.snapshot());
                    changed();
                }
                continue;
            }
            if (!poller.send(poll)) {
                continue;
            }
            long jobId = poll;
            replied(server.call(Methods.GET_EXPORT_TERMS, new JobParams(jobId)), (result, error) -> {
                poller.returned(jobId);
                if (closed) {
                    return;
                }
                if (result != null) {
                    model.termsProgress(jobId, result);
                } else {
                    model.failed(Failures.of(error, "A terms export"));
                }
                changed();
            });
        }
    }
}
