package io.github.mfuerstenau.leia.client.convert;

import io.github.mfuerstenau.leia.client.convert.ConvertModel.Request;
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
import io.github.mfuerstenau.leia.protocol.app.convert.ConvertView;
import io.github.mfuerstenau.leia.protocol.convert.ConvertDocValues;
import io.github.mfuerstenau.leia.protocol.convert.ConvertNorms;
import io.github.mfuerstenau.leia.protocol.convert.ConvertSegments;
import io.github.mfuerstenau.leia.protocol.convert.ConvertTarget;
import io.github.mfuerstenau.leia.protocol.convert.PlanConvertParams;
import io.github.mfuerstenau.leia.protocol.index.GetIndexStatsResult;
import io.github.mfuerstenau.leia.protocol.job.JobParams;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.concurrent.Executor;
import java.util.logging.Level;
import java.util.logging.Logger;
import java.util.stream.Stream;
import org.jspecify.annotations.Nullable;

/**
 * The convert window's session (ADR 0134, ADR 0140, ADR 0147): holds a {@link ConvertModel}, asks the
 * server for the runtimes that can write a copy and the plan of the one chosen, starts the copy as a
 * job, which it polls at {@link PollCadence}'s pace, and hands out the model's state as a {@link
 * ConvertView}. It needs an index with a reader. An operation answers the view it made; a reply or
 * poll that changed the view is notified through its {@link ViewVersion}.
 *
 * <p>Not thread-safe: everything runs on the client's thread, which {@code clientThread} and {@code
 * scheduler} run the replies and the polls on.
 */
public final class ConvertSession extends JobSession<ConvertView, Long> {

    private static final Logger LOG = Logger.getLogger(ConvertSession.class.getName());

    private final ConvertModel model;

    /**
     * The convert window of the index opened as {@code index}.
     *
     * @param id the session's id
     * @param server the server's backend, which the plans and the copy go to
     * @param clientThread runs the replies of the server's calls on the client's thread
     * @param scheduler runs the polls on the client's thread
     * @param sink where the changes are notified
     * @param index the path of the open index, which the default folder is named after
     * @param home what {@code ~} in a folder stands for
     * @param cwd what a relative folder is resolved against
     */
    public ConvertSession(
            long id,
            Backend server,
            Executor clientThread,
            Scheduler scheduler,
            NotificationSink sink,
            String index,
            @Nullable Path home,
            @Nullable Path cwd) {
        super(id, server, clientThread, scheduler, sink);
        this.model = new ConvertModel(index, home, cwd);
    }

    /** Asks for the runtimes that can write a copy, and answers the first view. */
    public ConvertView start() {
        plan(new PlanConvertParams());
        return answer();
    }

    /** The view now, which the frontend takes: the next change is notified again. */
    public ConvertView view() {
        return answer();
    }

    /**
     * Chooses the runtime that writes the copy, and asks for its plan; only in the form. {@code
     * folder} is the folder as the frontend shows it: the new runtime's default follows the old one's,
     * a typed one stays.
     *
     * @throws RpcException {@code INVALID_PARAMS} for a runtime that isn't one of the targets
     */
    public ConvertView chooseTarget(String runtime, String folder) throws RpcException {
        if (!model.isTarget(runtime)) {
            throw new RpcException(
                    ErrorCode.INVALID_PARAMS,
                    "No copy can be written with " + runtime + "; the targets are "
                            + model.targets().stream()
                                    .map(ConvertTarget::runtime)
                                    .toList());
        }
        model.chooseTarget(runtime, folder).ifPresent(this::perform);
        return answer();
    }

    /** How the segments and the norms, or null for the plan's, become the copy's; only in the form. */
    public ConvertView setOptions(ConvertSegments segments, @Nullable ConvertNorms norms) {
        model.setOptions(segments, norms);
        return answer();
    }

    /** The doc values to derive from fields' terms, all of them (ADR 0166); plans anew; only in the form. */
    public ConvertView setDocValues(List<ConvertDocValues> docValues) {
        model.setDocValues(docValues).ifPresent(this::perform);
        return answer();
    }

    /** Starts the copy into {@code folder}, as typed, if its plan is in and has no errors. */
    public ConvertView write(String folder) {
        model.start(folder).ifPresent(this::perform);
        return answer();
    }

    /**
     * Stops the running copy, which removes what it wrote. A stop that comes after the copy was written
     * says where it is: the server's {@code cancelJob} then stopped nothing, and the folder holds a
     * commit, on this machine, which is the server's.
     */
    public ConvertView stop() {
        model.cancel().ifPresent(cancel -> {
            long jobId = ((Request.Cancel) cancel).jobId();
            replied(server.call(Methods.CANCEL_JOB, new JobParams(jobId)), (result, error) -> {
                if (error != null) {
                    LOG.log(Level.FINE, error, () -> "Cannot cancel job " + jobId);
                    return;
                }
                String folder = model.stoppedTooLate();
                if (!isClosed() && result != null && !result.cancelled() && folder != null && hasCommit(folder)) {
                    model.writtenBeforeStop();
                    changed();
                }
            });
        });
        return answer();
    }

    /** Whether {@code folder} holds a commit of an index. */
    private static boolean hasCommit(String folder) {
        try (Stream<Path> files = Files.list(Path.of(folder))) {
            return files.anyMatch(file -> file.getFileName().toString().startsWith("segments_"));
        } catch (IOException | RuntimeException e) {
            LOG.log(Level.FINE, e, () -> "Cannot list " + folder);
            return false;
        }
    }

    /** From a failed copy back to the form. */
    public ConvertView back() {
        model.back();
        return answer();
    }

    /** The index was reopened, which stopped the copy: it says so, or plans the copy again. */
    @Override
    public void reopened(GetIndexStatsResult stats) {
        model.reopened().ifPresent(this::perform);
        changed();
    }

    /** Closes the session, which stops its copy. */
    @Override
    public void close() {
        markClosed();
        model.cancel().ifPresent(this::perform);
    }

    private void perform(Request request) {
        switch (request) {
            case Request.Plan plan -> plan(new PlanConvertParams(plan.runtime(), plan.docValues()));
            case Request.Start start ->
                replied(server.call(Methods.START_CONVERT, start.params()), (job, error) -> {
                    if (isClosed()) {
                        if (job != null) {
                            cancelJob(job.jobId());
                        }
                        return;
                    }
                    if (job != null) {
                        model.started(job.jobId()).ifPresent(this::perform);
                    } else {
                        model.startFailed(Failures.of(error, "The start of a copy"));
                    }
                    changed();
                });
            case Request.Cancel cancel -> cancelJob(cancel.jobId());
        }
    }

    /** Asks for the targets, and the plan of the runtime {@code params} names, if any. */
    private void plan(PlanConvertParams params) {
        replied(server.call(Methods.PLAN_CONVERT, params), (planned, error) -> {
            if (isClosed()) {
                return;
            }
            if (planned != null) {
                model.planned(planned).ifPresent(this::perform);
            } else {
                model.planFailed(Failures.of(error, "The plan of a copy"));
            }
            changed();
        });
    }

    @Override
    protected ConvertView view(long version) {
        return ConvertViews.of(model, id(), version);
    }

    /** The copy to poll now. */
    @Override
    protected List<Long> polls() {
        return model.job().map(List::of).orElse(List.of());
    }

    @Override
    protected void poll(Long jobId) {
        polled(jobId, server.call(Methods.GET_CONVERT, new JobParams(jobId)), (result, error) -> {
            if (result != null) {
                model.progress(jobId, result);
            } else {
                model.copyFailed(jobId, Failures.of(error, "A copy"));
            }
        });
    }
}
