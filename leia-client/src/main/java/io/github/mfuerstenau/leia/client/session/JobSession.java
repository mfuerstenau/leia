package io.github.mfuerstenau.leia.client.session;

import io.github.mfuerstenau.leia.client.jobs.JobPoller;
import io.github.mfuerstenau.leia.client.jobs.PollCadence;
import io.github.mfuerstenau.leia.protocol.Backend;
import io.github.mfuerstenau.leia.protocol.Methods;
import io.github.mfuerstenau.leia.protocol.NotificationSink;
import io.github.mfuerstenau.leia.protocol.job.JobParams;
import java.util.List;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.Executor;
import java.util.function.BiConsumer;
import java.util.logging.Level;
import java.util.logging.Logger;
import org.jspecify.annotations.Nullable;

/**
 * A screen session (ADR 0140) that runs jobs on the server and polls them at {@link PollCadence}'s
 * pace: after each event, a round of first polls if its jobs changed, then a tick every {@link
 * PollCadence#INTERVAL} while there are jobs. A poll whose call hasn't come back isn't sent again.
 * A session says which jobs it polls, in {@link #polls}, and how, in {@link #poll}.
 *
 * <p>Not thread-safe: everything runs on the client's thread.
 *
 * @param <V> the session's view
 * @param <P> a poll: equal for the same job
 */
public abstract class JobSession<V, P> extends ViewSession<V> {

    private static final Logger LOG = Logger.getLogger(JobSession.class.getName());

    /** The server's backend, which the jobs run on. */
    protected final Backend server;

    private final Scheduler scheduler;
    private final JobPoller<P> poller = new JobPoller<>();
    private boolean ticking;

    /**
     * @param id the session's id
     * @param server the server's backend, which the jobs run on
     * @param clientThread runs the replies of the server's calls on the client's thread
     * @param scheduler runs the polls on the client's thread
     * @param sink where the changes are notified
     */
    protected JobSession(long id, Backend server, Executor clientThread, Scheduler scheduler, NotificationSink sink) {
        super(id, sink, clientThread);
        this.server = server;
        this.scheduler = scheduler;
    }

    /** The jobs to poll now, while the session is open. */
    protected abstract List<P> polls();

    /** Polls {@code poll} on the server, through {@link #polled}; it isn't in flight. */
    protected abstract void poll(P poll);

    /** After each event: a new round of first polls if the jobs changed, and the tick after them. */
    @Override
    protected final void afterEvent() {
        if (poller.watch(current())) {
            scheduleFirstPoll();
        }
    }

    /**
     * Runs {@code reply} with the outcome of poll {@code poll}'s {@code call} on the client's thread,
     * unless the session closed meanwhile, then takes the change.
     */
    protected final <R> void polled(
            P poll, CompletableFuture<R> call, BiConsumer<@Nullable R, @Nullable Throwable> reply) {
        replied(call, (result, error) -> {
            poller.returned(poll);
            if (isClosed()) {
                return;
            }
            reply.accept(result, error);
            changed();
        });
    }

    /** Polls each job that isn't polled already. */
    protected void pollAll() {
        for (P poll : current()) {
            if (poller.send(poll)) {
                poll(poll);
            }
        }
    }

    /** Whether {@code poll} may be sent now, which puts it in flight; for a session that polls in its own way. */
    protected final boolean send(P poll) {
        return poller.send(poll);
    }

    /** Cancels job {@code jobId} on the server; a failure is only logged. */
    protected final void cancelJob(long jobId) {
        replied(server.call(Methods.CANCEL_JOB, new JobParams(jobId)), (_, error) -> {
            if (error != null) {
                LOG.log(Level.FINE, error, () -> "Cannot cancel job " + jobId);
            }
        });
    }

    /** The jobs to poll now: none once closed. */
    protected final List<P> current() {
        return isClosed() ? List.of() : polls();
    }

    private void scheduleFirstPoll() {
        if (!poller.firstPollsLeft()) {
            scheduleTick();
            return;
        }
        long round = poller.round();
        scheduler.after(PollCadence.FIRST_INTERVAL, () -> {
            if (!isClosed() && poller.firstPollDue(round)) {
                pollAll();
                scheduleFirstPoll();
            }
        });
    }

    /** Polls every {@link PollCadence#INTERVAL} while there are jobs, outside a round of first polls. */
    private void scheduleTick() {
        if (ticking || current().isEmpty()) {
            return;
        }
        ticking = true;
        scheduler.after(PollCadence.INTERVAL, () -> {
            ticking = false;
            if (isClosed()) {
                return;
            }
            if (!poller.firstPollsLeft()) {
                pollAll();
            }
            scheduleTick();
        });
    }
}
