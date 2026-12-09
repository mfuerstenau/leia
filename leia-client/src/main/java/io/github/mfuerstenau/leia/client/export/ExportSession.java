package io.github.mfuerstenau.leia.client.export;

import io.github.mfuerstenau.leia.client.export.ExportModel.Request;
import io.github.mfuerstenau.leia.client.i18n.Messages;
import io.github.mfuerstenau.leia.client.jobs.JobPoller;
import io.github.mfuerstenau.leia.client.jobs.PollCadence;
import io.github.mfuerstenau.leia.client.session.Failures;
import io.github.mfuerstenau.leia.client.session.Scheduler;
import io.github.mfuerstenau.leia.client.session.ScreenSession;
import io.github.mfuerstenau.leia.client.session.ViewVersion;
import io.github.mfuerstenau.leia.i18n.Arg;
import io.github.mfuerstenau.leia.protocol.Backend;
import io.github.mfuerstenau.leia.protocol.ErrorCode;
import io.github.mfuerstenau.leia.protocol.Methods;
import io.github.mfuerstenau.leia.protocol.NotificationSink;
import io.github.mfuerstenau.leia.protocol.RpcException;
import io.github.mfuerstenau.leia.protocol.app.export.ExportReadParams;
import io.github.mfuerstenau.leia.protocol.app.export.ExportReadResult;
import io.github.mfuerstenau.leia.protocol.app.export.ExportView;
import io.github.mfuerstenau.leia.protocol.app.i18n.Message;
import io.github.mfuerstenau.leia.protocol.index.Feature;
import io.github.mfuerstenau.leia.protocol.index.GetIndexStatsResult;
import io.github.mfuerstenau.leia.protocol.job.JobParams;
import io.github.mfuerstenau.leia.protocol.terms.TermDelimiter;
import io.github.mfuerstenau.leia.protocol.terms.TermExportFormat;
import java.io.IOException;
import java.nio.ByteBuffer;
import java.nio.channels.FileChannel;
import java.nio.file.DirectoryStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardOpenOption;
import java.time.Duration;
import java.time.Instant;
import java.util.Base64;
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
 * <p>An export streamed (ADR 0158) goes to a file of the client's own, in {@code exports}, for a
 * frontend on another machine to read in parts; the file goes with the session, with the next
 * export, and with an export that failed or stopped. A stream drops the files there that are older
 * than a day, which a client that ended without closing its sessions left.
 *
 * <p>Not thread-safe: everything runs on the client's thread, which {@code clientThread} and {@code
 * scheduler} run the replies and the polls on.
 */
public final class ExportSession implements ScreenSession {

    private static final Logger LOG = Logger.getLogger(ExportSession.class.getName());

    /** How old a streamed export's file in {@code exports} is before the next stream drops it. */
    private static final Duration LEFT_OVER = Duration.ofHours(24);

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
    private final @Nullable Path exports;
    private Index index;

    /** The file of the export streamed, while it starts, runs or is done; or null. */
    private @Nullable Path streamFile;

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
     * @param exports the folder of the exports streamed, in the client's cache folder; null if there
     *     is none, so that an export can't be streamed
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
            @Nullable Path cwd,
            @Nullable Path exports) {
        this.id = id;
        this.server = server;
        this.exporter = exporter;
        this.clientThread = clientThread;
        this.scheduler = scheduler;
        this.version = new ViewVersion(id, sink);
        this.model = model;
        this.index = index;
        this.cwd = cwd;
        this.exports = exports;
    }

    /** The same, without a folder to stream an export to, as for a frontend in this process. */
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
        this(id, server, exporter, clientThread, scheduler, sink, model, index, cwd, null);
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

    /**
     * Starts the export into a file of the client's own, for a frontend on another machine to read
     * with {@link #read} once it is done (ADR 0158); only in the form.
     */
    public ExportView stream() {
        if (model.state() != ExportModel.State.FORM) {
            return answer();
        }
        dropStream();
        Path folder = exports;
        if (folder == null) {
            model.refuse(Messages.of("client-export-stream-no-folder"));
            return answer();
        }
        Path file;
        try {
            Files.createDirectories(folder);
            dropLeftOvers(folder);
            file = Files.createTempFile(folder, "export-", ".part");
        } catch (IOException | RuntimeException e) {
            LOG.log(Level.WARNING, e, () -> "Cannot make a file for an export in " + folder);
            model.refuse(
                    Messages.of("client-export-stream-failed", Arg.text("reason", String.valueOf(e.getMessage()))));
            return answer();
        }
        streamFile = file;
        model.stream(file.toString()).ifPresent(this::perform);
        return answer();
    }

    /**
     * Up to {@code length} bytes, at most {@link ExportReadParams#MAX_LENGTH}, of the export streamed,
     * from {@code offset} on.
     *
     * @throws RpcException {@code INVALID_PARAMS} unless a streamed export is done, or for an offset
     *     outside it; {@code INTERNAL_ERROR} if its file can't be read
     */
    public ExportReadResult read(long offset, int length) throws RpcException {
        Path file = streamFile;
        Long size = model.streamedSize();
        if (file == null || size == null || model.state() != ExportModel.State.DONE) {
            throw new RpcException(
                    ErrorCode.INVALID_PARAMS,
                    "No streamed export to read: start one with streamExport and wait until it is done");
        }
        if (offset < 0 || offset > size) {
            throw new RpcException(
                    ErrorCode.INVALID_PARAMS, "Offset " + offset + " is outside the export of " + size + " bytes");
        }
        int wanted = (int) Math.min(Math.clamp(length, 0, ExportReadParams.MAX_LENGTH), size - offset);
        ByteBuffer bytes = ByteBuffer.allocate(wanted);
        try (FileChannel channel = FileChannel.open(file, StandardOpenOption.READ)) {
            while (bytes.hasRemaining() && channel.read(bytes, offset + bytes.position()) >= 0) {
                // Reads on until the part is whole or the file ends.
            }
        } catch (IOException e) {
            throw new RpcException(ErrorCode.INTERNAL_ERROR, "Cannot read the export: " + e.getMessage());
        }
        byte[] read = new byte[bytes.position()];
        bytes.flip().get(read);
        return new ExportReadResult(Base64.getEncoder().encodeToString(read), size, offset + read.length >= size);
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
        dropStream();
    }

    @Override
    public void ended() {
        closed = true;
        model.cancel().ifPresent(this::perform);
        dropStream();
        version.closed();
    }

    /**
     * The streamed export's file after the model changed: its size once it is done, and gone once
     * the export failed, stopped or another began.
     */
    private void settleStream() {
        Path file = streamFile;
        if (file == null) {
            return;
        }
        if (!model.streamed()) {
            dropStream();
            return;
        }
        switch (model.state()) {
            case DONE -> {
                if (model.streamedSize() == null) {
                    try {
                        model.streamedDone(Files.size(file));
                    } catch (IOException e) {
                        LOG.log(Level.WARNING, e, () -> "Cannot read the size of the export in " + file);
                        model.streamLost(Messages.of(
                                "client-export-stream-failed", Arg.text("reason", String.valueOf(e.getMessage()))));
                        dropStream();
                    }
                }
            }
            case FORM, FAILED -> dropStream();
            case STARTING, RUNNING -> {
                // Being written.
            }
        }
    }

    /** Deletes the streamed export's file, if there is one. */
    private void dropStream() {
        Path file = streamFile;
        streamFile = null;
        if (file != null) {
            try {
                Files.deleteIfExists(file);
            } catch (IOException e) {
                LOG.log(Level.FINE, e, () -> "Cannot delete the export in " + file);
            }
        }
    }

    /** Deletes the files in {@code folder} older than {@link #LEFT_OVER}. */
    private static void dropLeftOvers(Path folder) {
        Instant before = Instant.now().minus(LEFT_OVER);
        try (DirectoryStream<Path> files = Files.newDirectoryStream(folder, "export-*.part")) {
            for (Path file : files) {
                try {
                    if (Files.isRegularFile(file)
                            && Files.getLastModifiedTime(file).toInstant().isBefore(before)) {
                        Files.delete(file);
                    }
                } catch (IOException e) {
                    LOG.log(Level.FINE, e, () -> "Cannot drop the export left in " + file);
                }
            }
        } catch (IOException e) {
            LOG.log(Level.FINE, e, () -> "Cannot list the exports left in " + folder);
        }
    }

    /** The view, as an operation's answer: a new version if it changed, handed out with the copy, which goes. */
    private ExportView answer() {
        settleStream();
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
        settleStream();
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
