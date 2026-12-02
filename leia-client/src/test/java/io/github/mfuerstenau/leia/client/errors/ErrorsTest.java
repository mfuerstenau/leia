package io.github.mfuerstenau.leia.client.errors;

import static org.assertj.core.api.Assertions.assertThat;

import io.github.mfuerstenau.leia.protocol.ErrorCode;
import io.github.mfuerstenau.leia.protocol.RpcException;
import java.util.concurrent.CompletionException;
import java.util.concurrent.ExecutionException;
import org.junit.jupiter.api.Test;

/** How every frontend tells an expected failure of a call from a bug, and shows it (ADR 0136). */
class ErrorsTest {

    @Test
    void describesTheMessageThenTheCode() {
        assertThat(Errors.describe(new RpcException(ErrorCode.CORRUPT_INDEX, "Corrupt index: x")))
                .isEqualTo("Corrupt index: x (CORRUPT_INDEX -32003)");
    }

    @Test
    void aHintFollowsTheMessageAndKeepsTheCode() {
        RpcException error = new RpcException(ErrorCode.MISSING_CODEC, "Missing codec");

        RpcException hinted = Errors.withHint(error, "; add a jar");

        assertThat(hinted.getMessage()).isEqualTo("Missing codec; add a jar");
        assertThat(hinted.code()).isEqualTo(ErrorCode.MISSING_CODEC);
        assertThat(hinted.getCause()).isSameAs(error);
    }

    @Test
    void noHintIsTheErrorItself() {
        RpcException error = new RpcException(ErrorCode.CORRUPT_INDEX, "Corrupt index: x");

        assertThat(Errors.withHint(error, null)).isSameAs(error);
    }

    @Test
    void findsTheExpectedFailureInsideTheFuturesWrappers() {
        RpcException error = new RpcException(ErrorCode.NO_INDEX_OPEN, "No index open");

        assertThat(Errors.expected(error)).isSameAs(error);
        assertThat(Errors.expected(new CompletionException(error))).isSameAs(error);
        assertThat(Errors.expected(new ExecutionException(new CompletionException(error))))
                .isSameAs(error);
    }

    @Test
    void anythingElseIsNoExpectedFailure() {
        assertThat(Errors.expected(new CompletionException(new IllegalStateException("bug"))))
                .isNull();
        assertThat(Errors.cause(new CompletionException(new IllegalStateException("bug"))))
                .isInstanceOf(IllegalStateException.class)
                .hasMessage("bug");
    }

    @Test
    void aWrapperWithoutCauseIsItsOwnCause() {
        CompletionException empty = new CompletionException("no cause", null);

        assertThat(Errors.cause(empty)).isSameAs(empty);
    }
}
