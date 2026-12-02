package io.github.mfuerstenau.leia.client.session;

import java.time.Duration;

/** Runs a task on the client's thread after a delay (ADR 0140), such as a screen session's next poll. */
@FunctionalInterface
public interface Scheduler {

    /** Runs {@code task} on the client's thread once {@code delay} has passed. */
    void after(Duration delay, Runnable task);
}
