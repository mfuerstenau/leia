package io.github.mfuerstenau.leia.client.app;

import io.github.mfuerstenau.leia.client.session.Scheduler;
import java.time.Duration;
import java.util.concurrent.Executor;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.RejectedExecutionException;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.TimeUnit;
import java.util.logging.Logger;

/**
 * The client's thread {@code leia-client}, which runs the client's methods and its screen sessions
 * (ADR 0137, ADR 0140), and the timer {@code leia-client-timer}, which hands the sessions' polls to
 * it. Both are daemons, so they never keep leia running.
 */
final class ClientThread implements Executor, Scheduler, AutoCloseable {

    private static final Logger LOG = Logger.getLogger(ClientThread.class.getName());

    private final ExecutorService executor = Executors.newSingleThreadExecutor(
            Thread.ofPlatform().name("leia-client").daemon().factory());

    private final ScheduledExecutorService timer = Executors.newSingleThreadScheduledExecutor(
            Thread.ofPlatform().name("leia-client-timer").daemon().factory());

    /**
     * Runs {@code task} on the thread.
     *
     * @throws RejectedExecutionException once it is closed
     */
    void submit(Runnable task) {
        executor.execute(task);
    }

    /** Runs {@code task} on the thread; once it is closed, drops it, as a reply that came too late. */
    @Override
    public void execute(Runnable task) {
        try {
            executor.execute(task);
        } catch (RejectedExecutionException _) {
            LOG.fine("A task for the client's thread came after it was closed");
        }
    }

    @Override
    public void after(Duration delay, Runnable task) {
        try {
            // Nothing waits for it: a task the close cancels is dropped.
            var _ = timer.schedule(() -> execute(task), delay.toMillis(), TimeUnit.MILLISECONDS);
        } catch (RejectedExecutionException _) {
            LOG.fine("A task for the client's timer came after it was closed");
        }
    }

    /**
     * Stops the timer, and the thread once the tasks it has are done, for up to {@code timeout}.
     *
     * @return whether the thread stopped in time
     */
    boolean close(Duration timeout) throws InterruptedException {
        timer.shutdownNow();
        executor.shutdown();
        return executor.awaitTermination(timeout.toMillis(), TimeUnit.MILLISECONDS);
    }

    @Override
    public void close() {
        try {
            close(Duration.ofSeconds(10));
        } catch (InterruptedException _) {
            Thread.currentThread().interrupt();
        }
    }
}
