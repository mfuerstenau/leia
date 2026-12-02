package io.github.mfuerstenau.leia.client.session;

import io.github.mfuerstenau.leia.client.errors.Errors;
import io.github.mfuerstenau.leia.protocol.RpcException;
import java.util.logging.Level;
import java.util.logging.Logger;
import org.jspecify.annotations.Nullable;

/** How a failed call of a screen session shows in its view (ADR 0140). */
public final class Failures {

    private static final Logger LOG = Logger.getLogger(Failures.class.getName());

    private Failures() {}

    /**
     * The text of {@code error}: an expected failure described, any other logged as {@code what}
     * failing and named as an internal error.
     */
    public static String message(@Nullable Throwable error, String what) {
        if (error == null) {
            return "Unknown failure";
        }
        RpcException expected = Errors.expected(error);
        if (expected != null) {
            return Errors.describe(expected);
        }
        Throwable cause = Errors.cause(error);
        LOG.log(Level.SEVERE, cause, () -> what + " failed");
        return "Internal error: " + cause;
    }
}
