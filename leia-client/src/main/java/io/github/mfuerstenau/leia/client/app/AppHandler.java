package io.github.mfuerstenau.leia.client.app;

import io.github.mfuerstenau.leia.protocol.RpcException;
import io.github.mfuerstenau.leia.protocol.RpcMethod;

/**
 * Handles one method of {@code AppMethods} (ADR 0137), as a {@code MethodHandler} of the server
 * handles one of {@code Methods}. {@link AppBackend} runs it on the client's thread.
 *
 * @param <P> the params record of {@link #method()}
 * @param <R> the result record of {@link #method()}
 */
public interface AppHandler<P, R> {

    RpcMethod<P, R> method();

    /**
     * Runs the method.
     *
     * @throws RpcException for an expected failure with its own error code; any other exception
     *     becomes an {@code INTERNAL_ERROR}
     */
    R handle(P params) throws RpcException;

    /** What a handler does with the params. */
    @FunctionalInterface
    interface Body<P, R> {
        R apply(P params) throws RpcException;
    }

    /** The handler of {@code method} that runs {@code body}. */
    static <P, R> AppHandler<P, R> of(RpcMethod<P, R> method, Body<P, R> body) {
        return new AppHandler<>() {
            @Override
            public RpcMethod<P, R> method() {
                return method;
            }

            @Override
            public R handle(P params) throws RpcException {
                return body.apply(params);
            }
        };
    }
}
