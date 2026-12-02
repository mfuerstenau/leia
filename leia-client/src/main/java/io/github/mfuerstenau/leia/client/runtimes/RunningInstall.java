package io.github.mfuerstenau.leia.client.runtimes;

import org.jspecify.annotations.Nullable;

/**
 * The install that the runtimes windows of one client run, at most one at a time, since each writes
 * into the same {@code runtimes/} (ADR 0148); and on the client's close, the wait for it to end, so
 * that it leaves no unfinished file behind (ADR 0080).
 *
 * <p>Thread-safe: the sessions claim it on the client's thread, the close waits on another.
 */
public final class RunningInstall {

    private @Nullable InstallJob current;

    /** The install that runs, or ran last and hasn't been released; null if none. */
    public synchronized @Nullable InstallJob current() {
        return current;
    }

    /** Claims the runs for {@code job}; false if another install runs. */
    synchronized boolean claim(InstallJob job) {
        if (current != null && current != job) {
            return false;
        }
        current = job;
        return true;
    }

    /** {@code job} has ended. */
    synchronized void ended(InstallJob job) {
        if (current == job) {
            current = null;
        }
    }

    /** Cancels the install that runs, if any, and waits for it to end. */
    public void cancelAndAwait() {
        InstallJob job = current();
        if (job != null) {
            job.cancel();
            job.await();
        }
    }
}
