package io.github.mfuerstenau.leia.client.errors;

import io.github.mfuerstenau.leia.protocol.RpcException;
import java.util.concurrent.CompletionException;
import java.util.concurrent.ExecutionException;
import org.jspecify.annotations.Nullable;

/**
 * The failures of {@code Backend.call} as a frontend meets them (ADR 0136): an {@link RpcException}
 * is an expected failure that the frontend shows, anything else is a bug.
 */
public final class Errors {

    private Errors() {}

    /**
     * What {@code failure} is, inside the wrappers of a future: a {@link CompletionException} or an
     * {@link ExecutionException}, which carry the call's own failure as their cause.
     */
    public static Throwable cause(Throwable failure) {
        Throwable cause = failure;
        while ((cause instanceof CompletionException || cause instanceof ExecutionException)
                && cause.getCause() != null) {
            cause = cause.getCause();
        }
        return cause;
    }

    /** The expected failure that {@code failure} is or wraps; null for anything else, a bug. */
    public static @Nullable RpcException expected(Throwable failure) {
        return cause(failure) instanceof RpcException rpc ? rpc : null;
    }

    /** How an expected failure is shown: its message, then its code, such as {@code … (CORRUPT_INDEX -32003)}. */
    public static String describe(RpcException error) {
        return error.getMessage() + " (" + error.code().name() + " "
                + error.code().code() + ")";
    }

    /**
     * {@code error} with {@code hint} after its message, such as what the user can do about it, and
     * the same code; {@code error} itself if there is no hint.
     */
    public static RpcException withHint(RpcException error, @Nullable String hint) {
        if (hint == null) {
            return error;
        }
        return new RpcException(error.code(), error.getMessage() + hint, error);
    }
}
