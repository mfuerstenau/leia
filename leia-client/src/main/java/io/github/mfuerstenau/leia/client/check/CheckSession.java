package io.github.mfuerstenau.leia.client.check;

import io.github.mfuerstenau.leia.client.check.CheckModel.Request;
import io.github.mfuerstenau.leia.client.jobs.JobPoller;
import io.github.mfuerstenau.leia.client.jobs.PollCadence;
import io.github.mfuerstenau.leia.client.session.Failures;
import io.github.mfuerstenau.leia.client.session.Scheduler;
import io.github.mfuerstenau.leia.client.session.ScreenSession;
import io.github.mfuerstenau.leia.client.session.ViewVersion;
import io.github.mfuerstenau.leia.client.values.Optionals;
import io.github.mfuerstenau.leia.protocol.Backend;
import io.github.mfuerstenau.leia.protocol.ErrorCode;
import io.github.mfuerstenau.leia.protocol.Methods;
import io.github.mfuerstenau.leia.protocol.NotificationSink;
import io.github.mfuerstenau.leia.protocol.RpcException;
import io.github.mfuerstenau.leia.protocol.app.check.CheckView;
import io.github.mfuerstenau.leia.protocol.app.check.StartCheckScreenParams;
import io.github.mfuerstenau.leia.protocol.app.i18n.Message;
import io.github.mfuerstenau.leia.protocol.check.GetCheckIndexParams;
import io.github.mfuerstenau.leia.protocol.check.GetCheckTargetsParams;
import io.github.mfuerstenau.leia.protocol.check.StartCheckIndexParams;
import io.github.mfuerstenau.leia.protocol.index.GetIndexStatsResult;
import io.github.mfuerstenau.leia.protocol.job.JobParams;
import java.util.List;
import java.util.Optional;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.Executor;
import java.util.function.BiConsumer;
import java.util.logging.Level;
import java.util.logging.Logger;
import org.jspecify.annotations.Nullable;

/**
 * The check screen's session (ADR 0140, ADR 0146): holds a {@link CheckModel}, lists the indexes and
 * segments to mark, runs the check on the server as a job, which it polls at {@link PollCadence}'s
 * pace, and hands out the model's state as a {@link CheckView}, with the output as a window around
 * an anchor. It needs an index, not a reader. An operation answers the view it made; a reply or poll
 * that changed the view is notified through its {@link ViewVersion}.
 *
 * <p>Not thread-safe: everything runs on the client's thread, which {@code clientThread} and {@code
 * scheduler} run the replies and the polls on.
 */
public final class CheckSession implements ScreenSession {

    private static final Logger LOG = Logger.getLogger(CheckSession.class.getName());

    /** The check to poll, with the id the model knows it by. */
    private record Poll(long checkId, long jobId) {}

    private final long id;
    private final Backend server;
    private final Executor clientThread;
    private final Scheduler scheduler;
    private final ViewVersion version;
    private final JobPoller<Poll> poller = new JobPoller<>();
    private final CheckModel model;

    /** The opened path, which the indexes are named below. */
    private final String path;

    private final int window;

    /** Whether the output's window follows its end. */
    private boolean follow = true;

    /** The frontend's top line of the output, which the window is around unless it follows. */
    private int top;

    /** What the view showed last, without its version. */
    private @Nullable CheckView shown;

    private boolean ticking;
    private boolean closed;

    /**
     * The check screen of the path opened as {@code path}.
     *
     * @param id the session's id
     * @param server the server's backend, which the listing and the check go to
     * @param clientThread runs the replies of the server's calls on the client's thread
     * @param scheduler runs the polls on the client's thread
     * @param sink where the changes are notified
     * @param path the opened path, which the indexes are named below
     * @param levels whether the check has levels, as the feature {@code CHECK_LEVELS} says
     * @param threads whether the check has threads, as the feature {@code CHECK_THREADS} says
     * @param processors the processors of the JVM that checks
     * @param window how many lines of the output the view carries on either side of its anchor
     */
    public CheckSession(
            long id,
            Backend server,
            Executor clientThread,
            Scheduler scheduler,
            NotificationSink sink,
            String path,
            boolean levels,
            boolean threads,
            int processors,
            int window) {
        this.id = id;
        this.server = server;
        this.clientThread = clientThread;
        this.scheduler = scheduler;
        this.version = new ViewVersion(id, sink);
        this.model = new CheckModel(levels, threads, processors);
        this.path = path;
        this.window = window;
    }

    /** @throws RpcException {@code INVALID_PARAMS} unless {@code window} is from 1 to {@code MAX_WINDOW} */
    public static void checkWindow(int window) throws RpcException {
        if (window < 1 || window > StartCheckScreenParams.MAX_WINDOW) {
            throw new RpcException(
                    ErrorCode.INVALID_PARAMS,
                    "window must be from 1 to " + StartCheckScreenParams.MAX_WINDOW + ", not " + window);
        }
    }

    @Override
    public long id() {
        return id;
    }

    /** Lists the indexes and segments, and answers the first view. */
    public CheckView start() {
        model.initialRequest().ifPresent(this::perform);
        return answer();
    }

    /** The view now, which the frontend takes: the next change is notified again. */
    public CheckView view() {
        return answer();
    }

    /**
     * Marks or clears the listed index at {@code index} with all its segments, or its segment {@code
     * segment}; nothing for a segment it doesn't list, or while a check runs.
     *
     * @throws RpcException {@code INVALID_PARAMS} for an index out of range
     */
    public CheckView toggle(int index, @Nullable String segment) throws RpcException {
        int count = model.indexes().size();
        if (index < 0 || index >= count) {
            throw new RpcException(
                    ErrorCode.INVALID_PARAMS,
                    count == 0 ? "No index is listed" : "index must be from 0 to " + (count - 1) + ", not " + index);
        }
        model.toggle(index, segment);
        return answer();
    }

    /** Marks everything, or clears the marks if everything is marked; not while a check runs. */
    public CheckView toggleAll() {
        model.toggleAll();
        return answer();
    }

    /**
     * The level of the next check; not while a check runs.
     *
     * @throws RpcException {@code NOT_SUPPORTED} for a Lucene without levels, {@code INVALID_PARAMS} for
     *     a level out of range
     */
    public CheckView setLevel(int level) throws RpcException {
        List<Integer> levels = model.levelChoices();
        if (levels.isEmpty()) {
            throw new RpcException(ErrorCode.NOT_SUPPORTED, "This Lucene's check has no levels");
        }
        if (!levels.contains(level)) {
            throw new RpcException(
                    ErrorCode.INVALID_PARAMS,
                    "level must be from " + levels.getFirst() + " to " + levels.getLast() + ", not " + level);
        }
        model.setLevel(level);
        return answer();
    }

    /**
     * The threads of the next check; not while a check runs.
     *
     * @throws RpcException {@code NOT_SUPPORTED} for a Lucene that checks on one thread, {@code
     *     INVALID_PARAMS} for threads out of range
     */
    public CheckView setThreads(int threads) throws RpcException {
        if (model.threadChoices().isEmpty()) {
            throw new RpcException(ErrorCode.NOT_SUPPORTED, "This Lucene checks on one thread");
        }
        if (threads < StartCheckIndexParams.MIN_THREADS || threads > model.processors()) {
            throw new RpcException(
                    ErrorCode.INVALID_PARAMS,
                    "threads must be from " + StartCheckIndexParams.MIN_THREADS + " to " + model.processors() + ", not "
                            + threads);
        }
        model.setThreads(threads);
        return answer();
    }

    /** Starts a check of what is marked, or of everything, unless one runs; its output starts anew, following its end. */
    public CheckView run() {
        Optional<Request> start = model.start();
        if (start.isPresent()) {
            follow = true;
            top = 0;
            perform(start.get());
        }
        return answer();
    }

    /** Stops the running check at once; a job that starts later is cancelled then. */
    public CheckView cancel() {
        model.cancel().ifPresent(this::cancelJob);
        return answer();
    }

    /** Lists the indexes and segments again, unless a check runs or they are being listed. */
    public CheckView listAgain() {
        model.listAgain().ifPresent(this::perform);
        return answer();
    }

    /** Moves the output's window to the frontend's top line {@code top}, or to the end, which it then follows. */
    public CheckView scroll(int top, boolean follow) {
        this.follow = follow;
        this.top = Math.clamp(top, 0, Math.max(model.fromLine() - 1, 0));
        return answer();
    }

    /** The index was reopened, which stopped the check: it says so, and lists the targets again. */
    @Override
    public void reopened(GetIndexStatsResult stats) {
        reopenedWithoutReader();
    }

    @Override
    public void reopenedWithoutReader() {
        model.stoppedByReopen();
        model.initialRequest().ifPresent(this::perform);
        changed();
    }

    /** Closes the session, which cancels its check. */
    @Override
    public void close() {
        closed = true;
        model.cancel().ifPresent(this::cancelJob);
    }

    @Override
    public void ended() {
        closed = true;
        version.closed();
    }

    /** The view, as an operation's answer: a new version if it changed, handed out. */
    private CheckView answer() {
        CheckView content = content(0);
        if (!content.equals(shown)) {
            shown = content;
            version.next();
        }
        version.handedOut();
        watch();
        return content(version.version());
    }

    /** After a reply or a poll: a new version, notified, if the view changed. */
    private void changed() {
        if (closed) {
            return;
        }
        CheckView content = content(0);
        if (!content.equals(shown)) {
            shown = content;
            version.changed();
        }
        watch();
    }

    private CheckView content(long version) {
        return CheckViews.of(model, id, version, path, new CheckViews.Output(follow, top, window));
    }

    private void perform(Request request) {
        switch (request) {
            case Request.LoadTargets _ ->
                replied(server.call(Methods.GET_CHECK_TARGETS, new GetCheckTargetsParams()), (result, error) -> {
                    if (closed) {
                        return;
                    }
                    if (result != null) {
                        model.targetsLoaded(result);
                    } else {
                        model.targetsFailed(Failures.of(error, "The listing of the check's targets"));
                    }
                    changed();
                });
            case Request.Start start ->
                replied(
                        server.call(
                                Methods.START_CHECK_INDEX,
                                new StartCheckIndexParams(
                                        Optionals.optionalInt(start.level()),
                                        Optionals.optionalInt(start.threads()),
                                        Optional.ofNullable(start.only()))),
                        (job, error) -> {
                            if (closed) {
                                if (job != null) {
                                    cancelJob(job.jobId());
                                }
                                return;
                            }
                            if (job != null) {
                                model.started(start.checkId(), job.jobId()).ifPresent(this::cancelJob);
                            } else {
                                model.failed(start.checkId(), message(error));
                            }
                            changed();
                        });
        }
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

    /** How a failure of the check shows in the view. */
    private static Message message(@Nullable Throwable error) {
        return Failures.of(error, "A check");
    }

    /** The check to poll now. */
    private List<Poll> polls() {
        if (closed) {
            return List.of();
        }
        return model.job().map(job -> List.of(new Poll(job[0], job[1]))).orElse(List.of());
    }

    /** After each event: a new round of first polls if the job changed, and the tick after them. */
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

    /** Polls every {@link PollCadence#INTERVAL} while the check runs, outside a round of first polls. */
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
            replied(
                    server.call(Methods.GET_CHECK_INDEX, new GetCheckIndexParams(poll.jobId(), model.fromLine())),
                    (result, error) -> {
                        poller.returned(poll);
                        if (closed) {
                            return;
                        }
                        if (result != null) {
                            model.progress(poll.checkId(), result);
                        } else {
                            model.failed(poll.checkId(), message(error));
                        }
                        changed();
                    });
        }
    }
}
