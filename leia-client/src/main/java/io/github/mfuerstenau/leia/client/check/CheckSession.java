package io.github.mfuerstenau.leia.client.check;

import io.github.mfuerstenau.leia.client.check.CheckModel.Request;
import io.github.mfuerstenau.leia.client.jobs.PollCadence;
import io.github.mfuerstenau.leia.client.session.Failures;
import io.github.mfuerstenau.leia.client.session.JobSession;
import io.github.mfuerstenau.leia.client.session.Scheduler;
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
import java.util.List;
import java.util.Optional;
import java.util.concurrent.Executor;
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
public final class CheckSession extends JobSession<CheckView, CheckSession.Poll> {

    /** The check to poll, with the id the model knows it by. */
    record Poll(long checkId, long jobId) {}

    private final CheckModel model;

    /** The opened path, which the indexes are named below. */
    private final String path;

    private final int window;

    /** Whether the output's window follows its end. */
    private boolean follow = true;

    /** The frontend's top line of the output, which the window is around unless it follows. */
    private int top;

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
        super(id, server, clientThread, scheduler, sink);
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
        markClosed();
        model.cancel().ifPresent(this::cancelJob);
    }

    @Override
    protected CheckView view(long version) {
        return CheckViews.of(model, id(), version, path, new CheckViews.Output(follow, top, window));
    }

    private void perform(Request request) {
        switch (request) {
            case Request.LoadTargets _ ->
                replied(server.call(Methods.GET_CHECK_TARGETS, new GetCheckTargetsParams()), (result, error) -> {
                    if (isClosed()) {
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
                            if (isClosed()) {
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

    /** How a failure of the check shows in the view. */
    private static Message message(@Nullable Throwable error) {
        return Failures.of(error, "A check");
    }

    @Override
    protected List<Poll> polls() {
        return model.job().map(job -> List.of(new Poll(job[0], job[1]))).orElse(List.of());
    }

    @Override
    protected void poll(Poll poll) {
        polled(
                poll,
                server.call(Methods.GET_CHECK_INDEX, new GetCheckIndexParams(poll.jobId(), model.fromLine())),
                (result, error) -> {
                    if (result != null) {
                        model.progress(poll.checkId(), result);
                    } else {
                        model.failed(poll.checkId(), message(error));
                    }
                });
    }
}
