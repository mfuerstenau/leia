package io.github.mfuerstenau.leia.protocol;

import java.util.concurrent.CompletableFuture;

/**
 * What a frontend calls the methods of leia through (ADR 0136): one call per method of {@link
 * Methods}, with its params record, whose future completes with its result record.
 *
 * <p>The contract of the seam between the frontends and the backend. {@code leia-server}'s {@code
 * LeiaBackend} implements it, and only the composition root, {@code leia-app}, knows that
 * implementation, starts it and closes it; a frontend sees this interface alone.
 */
public interface Backend {

    /**
     * Runs {@code method} with {@code params}, after the calls before it.
     *
     * <p>The future may complete on another thread than the caller's, so a UI hands its outcome to
     * its own thread. It fails with an {@link RpcException} for an expected failure, with its {@link
     * ErrorCode}, and with one with {@code INTERNAL_ERROR} for any other {@link RuntimeException}.
     * Once the backend is closed, it fails with an {@link IllegalStateException}.
     */
    <P, R> CompletableFuture<R> call(RpcMethod<P, R> method, P params);
}
