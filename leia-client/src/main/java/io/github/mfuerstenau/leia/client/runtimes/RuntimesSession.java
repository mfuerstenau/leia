package io.github.mfuerstenau.leia.client.runtimes;

import io.github.mfuerstenau.leia.client.errors.Errors;
import io.github.mfuerstenau.leia.client.i18n.Messages;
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
import io.github.mfuerstenau.leia.protocol.app.runtimes.InstallAnswer;
import io.github.mfuerstenau.leia.protocol.app.runtimes.RuntimesView;
import io.github.mfuerstenau.leia.protocol.index.GetIndexStatsResult;
import io.github.mfuerstenau.leia.protocol.jars.GetRuntimesParams;
import io.github.mfuerstenau.leia.protocol.jars.LoadRuntimesParams;
import java.util.List;
import java.util.Objects;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.Executor;
import java.util.function.BiConsumer;
import java.util.logging.Level;
import java.util.logging.Logger;
import org.jspecify.annotations.Nullable;

/**
 * The runtimes window's session (ADR 0080, ADR 0124, ADR 0133, ADR 0140, ADR 0148): holds a {@link
 * RuntimesModel}, reads the runtimes' states from the server and plans them on the thread of {@link
 * RuntimeService#plan}, never on the client's; starts the install of what is checked, which runs on
 * a thread of its own and is polled at {@link PollCadence}'s pace; asks after a failed download; and
 * has the server load what it installed. It needs no index, and outlives each. An operation answers
 * the view it made; a reply or poll that changed the view is notified through its {@link
 * ViewVersion}.
 *
 * <p>Not thread-safe: everything runs on the client's thread, which {@code clientThread} and {@code
 * scheduler} run the replies and the polls on.
 */
public final class RuntimesSession implements ScreenSession {

    private static final Logger LOG = Logger.getLogger(RuntimesSession.class.getName());

    private final long id;
    private final Backend server;
    private final RuntimeService service;
    private final Executor clientThread;
    private final Scheduler scheduler;
    private final ViewVersion version;
    private final RunningInstall running;
    private final Runnable extensionsChanged;
    private final RuntimesModel model = new RuntimesModel(List.of());

    /** What the view showed last, without its version. */
    private @Nullable RuntimesView shown;

    /** Whether polls of the install are scheduled, and how many there were of it. */
    private boolean polling;

    private int polls;
    private boolean closed;

    /**
     * @param id the session's id
     * @param server the server's backend, which reads and loads the runtimes
     * @param service plans and installs into the runtimes folder
     * @param clientThread runs the replies on the client's thread
     * @param scheduler runs the polls on the client's thread
     * @param sink where the changes are notified
     * @param running the install of the client's runtimes windows, at most one at a time
     * @param extensionsChanged runs once the server loaded new runtimes, which may bring components
     *     of analyzers (ADR 0144 §8)
     */
    public RuntimesSession(
            long id,
            Backend server,
            RuntimeService service,
            Executor clientThread,
            Scheduler scheduler,
            NotificationSink sink,
            RunningInstall running,
            Runnable extensionsChanged) {
        this.id = id;
        this.server = server;
        this.service = service;
        this.clientThread = clientThread;
        this.scheduler = scheduler;
        this.version = new ViewVersion(id, sink);
        this.running = running;
        this.extensionsChanged = extensionsChanged;
    }

    @Override
    public long id() {
        return id;
    }

    /** Reads the runtimes' states, then plans them, and answers the first view. */
    public RuntimesView start() {
        replied(server.call(Methods.GET_RUNTIMES, new GetRuntimesParams()), (result, error) -> {
            if (closed) {
                return;
            }
            if (result == null) {
                model.planFailed(Failures.of(error, "The runtimes' states"));
                changed();
                return;
            }
            model.states(result.runtimes());
            RuntimesModel.Split split = RuntimesModel.split(result.runtimes());
            replied(service.plan(split.toDownload(), split.there()), this::planned);
        });
        return answer();
    }

    private void planned(RuntimeService.@Nullable Plans plans, @Nullable Throwable error) {
        if (closed) {
            return;
        }
        if (plans != null) {
            // Only read: the present runtimes' plans never reach the install (ADR 0081).
            model.planned(service.install(), plans.plan(), plans.present(), plans.unused(), service.mirrorProblems());
        } else {
            Throwable cause = Errors.cause(Objects.requireNonNull(error));
            LOG.log(Level.WARNING, "Cannot plan the runtimes' download", cause);
            model.planFailed(cause.getMessage() != null ? Messages.of(cause) : Messages.verbatim(cause.toString()));
        }
        changed();
    }

    /** The view now, which the frontend takes: the next change is notified again. */
    public RuntimesView view() {
        return answer();
    }

    /**
     * Checks or unchecks row {@code row}; only while the rows are chosen.
     *
     * @throws RpcException {@code INVALID_PARAMS} for a row out of the list
     */
    public RuntimesView toggle(int row) throws RpcException {
        if (choosing(row)) {
            model.toggle(row);
        }
        return answer();
    }

    /**
     * Checks, or unchecks, every row of the section of {@code row}; only while the rows are chosen.
     *
     * @throws RpcException {@code INVALID_PARAMS} for a row out of the list
     */
    public RuntimesView checkSection(int row, boolean checked) throws RpcException {
        if (choosing(row)) {
            model.checkSection(row, checked);
        }
        return answer();
    }

    /** Whether the rows are chosen now, and {@code row} is one of them; the hint goes either way. */
    private boolean choosing(int row) throws RpcException {
        if (model.phase() != RuntimesModel.Phase.CHOOSE) {
            return false;
        }
        if (row < 0 || row >= model.rowCount()) {
            throw new RpcException(ErrorCode.INVALID_PARAMS, "No row " + row + "; the window has " + model.rowCount());
        }
        model.clearHint();
        return true;
    }

    /**
     * The mirror the downloads begin with, now and next time (ADR 0124); only while the rows are
     * chosen.
     *
     * @throws RpcException {@code INVALID_PARAMS} for a URL that can't be a mirror
     */
    public RuntimesView useMirror(String uri) throws RpcException {
        RuntimeInstall install = model.install();
        if (model.phase() == RuntimesModel.Phase.CHOOSE && install != null) {
            model.clearHint();
            use(InstallRecords.mirror(uri, install.mirrors()));
        }
        return answer();
    }

    private void use(Mirror mirror) {
        service.useMirror(mirror);
        model.useMirror(mirror);
    }

    /**
     * Starts the install of what is checked, then the removal of the unused files checked; with
     * nothing to do, the hint says so. Only while the rows are chosen.
     *
     * @throws RpcException {@code CANNOT_INSTALL} while another window's install runs
     */
    public RuntimesView install() throws RpcException {
        if (model.phase() != RuntimesModel.Phase.CHOOSE) {
            return answer();
        }
        model.clearHint();
        InstallJob other = running.current();
        if (other != null && other != model.job()) {
            throw new RpcException(ErrorCode.CANNOT_INSTALL, "An install runs already, in another window");
        }
        model.start().ifPresent(job -> {
            running.claim(job);
            replied(job.start().done(), (outcome, error) -> finished(job, outcome, error));
        });
        return answer();
    }

    private void finished(InstallJob job, RuntimeInstall.@Nullable Outcome outcome, @Nullable Throwable error) {
        running.ended(job);
        if (outcome == null) {
            // done() never completes exceptionally.
            LOG.log(Level.SEVERE, error, () -> "The install ended without an outcome");
            return;
        }
        if (model.finished(outcome)) {
            // The backend loads what was installed, also once the window is closed.
            replied(server.call(Methods.LOAD_RUNTIMES, new LoadRuntimesParams()), (result, failure) -> {
                if (result != null && !result.loaded().isEmpty()) {
                    extensionsChanged.run();
                }
                if (closed) {
                    return;
                }
                if (result != null) {
                    model.loaded(result);
                } else {
                    model.loadFailed(Failures.of(failure, "The load of the runtimes"));
                }
                changed();
            });
        }
        changed();
    }

    /**
     * Answers the failed download the install waits for; only while it waits.
     *
     * @param mirror for a retry, the mirror to retry from, which is the first from then on
     * @throws RpcException {@code INVALID_PARAMS} for a retry without a mirror, or with a URL that
     *     can't be one
     */
    public RuntimesView answerRetry(InstallAnswer answer, @Nullable String mirror) throws RpcException {
        RuntimesModel.Retry retry = model.retry();
        if (retry == null) {
            return answer();
        }
        model.clearHint();
        MirrorChooser.Choice choice = switch (answer) {
            case RETRY -> {
                if (mirror == null) {
                    throw new RpcException(ErrorCode.INVALID_PARAMS, "A retry needs a mirror");
                }
                Mirror chosen = InstallRecords.mirror(mirror, retry.mirrors());
                // The install goes on with it, and so does the next one (ADR 0124).
                use(chosen);
                yield new MirrorChooser.Choice.Retry(chosen);
            }
            case SKIP -> new MirrorChooser.Choice.Skip();
            case ABORT -> new MirrorChooser.Choice.Abort();
        };
        model.answer(choice);
        return answer();
    }

    /** Cancels the install, which ends by itself; only while it runs. */
    public RuntimesView cancel() {
        if (model.installing()) {
            model.clearHint();
            model.cancel();
        }
        return answer();
    }

    /** The session needs no index: a reopen changes nothing. */
    @Override
    public void reopened(GetIndexStatsResult stats) {
        // Nothing of the window depends on the index.
    }

    /** Closes the session, which cancels its install. */
    @Override
    public void close() {
        closed = true;
        model.cancel();
    }

    @Override
    public void ended() {
        closed = true;
        model.cancel();
        version.closed();
    }

    /** The view, as an operation's answer: a new version if it changed, handed out. */
    private RuntimesView answer() {
        RuntimesView content = RuntimesViews.of(model, service.install(), id, 0);
        if (!content.equals(shown)) {
            shown = content;
            version.next();
        }
        version.handedOut();
        watch();
        return RuntimesViews.of(model, service.install(), id, version.version());
    }

    /** After a reply or a poll: a new version, notified, if the view changed. */
    private void changed() {
        if (closed) {
            return;
        }
        RuntimesView content = RuntimesViews.of(model, service.install(), id, 0);
        if (!content.equals(shown)) {
            shown = content;
            version.changed();
        }
        watch();
    }

    /** Polls the install while it runs: first at short intervals, then at {@link PollCadence#INTERVAL}. */
    private void watch() {
        if (closed || polling || !model.installing()) {
            return;
        }
        polling = true;
        polls = 0;
        schedulePoll();
    }

    private void schedulePoll() {
        scheduler.after(PollCadence.after(polls), () -> {
            polls++;
            if (closed || !model.installing()) {
                polling = false;
                return;
            }
            model.polled();
            changed();
            schedulePoll();
        });
    }

    /** Runs {@code reply} with the outcome of {@code call} on the client's thread. */
    private <R> void replied(CompletableFuture<R> call, BiConsumer<@Nullable R, @Nullable Throwable> reply) {
        // The reply handles the failure itself.
        var _ = call.whenCompleteAsync(reply, clientThread);
    }
}
