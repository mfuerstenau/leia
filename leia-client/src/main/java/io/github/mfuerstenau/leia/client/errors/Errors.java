package io.github.mfuerstenau.leia.client.errors;

import io.github.mfuerstenau.leia.client.i18n.Messages;
import io.github.mfuerstenau.leia.i18n.Arg;
import io.github.mfuerstenau.leia.protocol.ErrorCode;
import io.github.mfuerstenau.leia.protocol.RpcException;
import io.github.mfuerstenau.leia.protocol.app.i18n.Message;
import java.util.List;
import java.util.Locale;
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

    /**
     * How an expected failure is shown (ADR 0155 §7): the message {@code client-failure}, whose English
     * is the server's text, then its code, such as {@code … (CORRUPT_INDEX -32003)}, and whose
     * arguments carry the code's headline, {@code headline}, and the server's text, {@code detail},
     * for a frontend that shows them apart.
     */
    public static Message message(RpcException error) {
        return Messages.of("client-failure", args(error));
    }

    /** The arguments of {@code client-failure} for an expected failure, for a message that embeds it. */
    public static List<Arg> args(RpcException error) {
        return List.of(
                Arg.text("failure", "expected"),
                Arg.key("headline", headlineKey(error.code())),
                Arg.text("detail", String.valueOf(error.getMessage())),
                Arg.text("code", error.code().name()),
                Arg.text("number", Integer.toString(error.code().code())));
    }

    /** The key of the headline of an error code, such as {@code client-error-corrupt-index}. */
    public static String headlineKey(ErrorCode code) {
        return "client-error-" + code.name().toLowerCase(Locale.ROOT).replace('_', '-');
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
