package io.github.mfuerstenau.leia.client.app;

/** A job that the client runs (ADR 0137), as an install or an export, which {@code cancelJob} stops. */
@FunctionalInterface
public interface ClientJob {

    /** Stops the job; returns whether it was still running. */
    boolean cancel();
}
