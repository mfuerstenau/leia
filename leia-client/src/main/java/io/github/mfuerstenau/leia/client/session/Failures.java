package io.github.mfuerstenau.leia.client.session;

import io.github.mfuerstenau.leia.client.errors.Errors;
import io.github.mfuerstenau.leia.client.i18n.Messages;
import io.github.mfuerstenau.leia.i18n.Arg;
import io.github.mfuerstenau.leia.protocol.ErrorCode;
import io.github.mfuerstenau.leia.protocol.RpcException;
import io.github.mfuerstenau.leia.protocol.app.i18n.Message;
import java.util.List;
import java.util.logging.Level;
import java.util.logging.Logger;
import org.jspecify.annotations.Nullable;

/** How a failed call of a screen session shows in its view (ADR 0140, ADR 0155 §7). */
public final class Failures {

    private static final Logger LOG = Logger.getLogger(Failures.class.getName());

    private Failures() {}

    /**
     * The words of {@code error}, the message {@code client-failure}: an expected failure as {@link
     * Errors#message} has it, any other logged as {@code what} failing and named as an internal error.
     */
    public static Message of(@Nullable Throwable error, String what) {
        return Messages.of("client-failure", args(error, what));
    }

    /** The arguments of {@link #of}, for a message that embeds {@code { client-failure }}. */
    public static List<Arg> args(@Nullable Throwable error, String what) {
        if (error == null) {
            return List.of(
                    Arg.text("failure", "unknown"), Arg.key("headline", Errors.headlineKey(ErrorCode.INTERNAL_ERROR)));
        }
        RpcException expected = Errors.expected(error);
        if (expected != null) {
            return Errors.args(expected);
        }
        Throwable cause = Errors.cause(error);
        LOG.log(Level.SEVERE, cause, () -> what + " failed");
        return List.of(
                Arg.text("failure", "internal"),
                Arg.key("headline", Errors.headlineKey(ErrorCode.INTERNAL_ERROR)),
                Arg.text("cause", String.valueOf(cause)));
    }
}
