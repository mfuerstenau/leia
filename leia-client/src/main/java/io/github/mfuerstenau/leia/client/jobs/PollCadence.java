package io.github.mfuerstenau.leia.client.jobs;

import java.time.Duration;

/**
 * How often a frontend polls a job with {@code get<Op>} (ADR 0005, ADR 0034 §10): {@value
 * #FIRST_POLLS} times every 10 ms once it starts, since most searches take a few milliseconds, then
 * every 100 ms (Rust's {@code FIRST_POLLS}).
 */
public final class PollCadence {

    /** How many polls of a new job come at {@link #FIRST_INTERVAL}. */
    public static final int FIRST_POLLS = 10;

    /** The wait between the first polls. */
    public static final Duration FIRST_INTERVAL = Duration.ofMillis(10);

    /** The wait between the polls after the first ones. */
    public static final Duration INTERVAL = Duration.ofMillis(100);

    private PollCadence() {}

    /** How long to wait after {@code polls} polls of a job before the next. */
    public static Duration after(int polls) {
        return polls < FIRST_POLLS ? FIRST_INTERVAL : INTERVAL;
    }
}
