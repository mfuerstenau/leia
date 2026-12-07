package io.github.mfuerstenau.leia.client.session;

import static org.assertj.core.api.Assertions.assertThat;

import io.github.mfuerstenau.leia.i18n.Arg;
import io.github.mfuerstenau.leia.protocol.ErrorCode;
import io.github.mfuerstenau.leia.protocol.RpcException;
import io.github.mfuerstenau.leia.protocol.app.i18n.Message;
import java.util.concurrent.CompletionException;
import org.junit.jupiter.api.Test;

/** How a failed call of a screen session shows in its view: a message (ADR 0140, ADR 0155 §7). */
class FailuresTest {

    @Test
    void anExpectedFailureIsTheServersTextUnderItsCodesHeadline() {
        Message message = Failures.of(
                new CompletionException(new RpcException(ErrorCode.CORRUPT_INDEX, "Corrupt index: x")), "A test");

        assertThat(message.key()).isEqualTo("client-failure");
        assertThat(message.fallback()).isEqualTo("Corrupt index: x (CORRUPT_INDEX -32003)");
        assertThat(message.args())
                .extracting(a -> a.name() + "=" + a.value())
                .contains("headline=client-error-corrupt-index", "detail=Corrupt index: x");
    }

    @Test
    void anyOtherFailureIsAnInternalError() {
        Message message = Failures.of(new CompletionException(new IllegalStateException("bug")), "A test");

        assertThat(message.fallback()).isEqualTo("Internal error: java.lang.IllegalStateException: bug");
        assertThat(message.args())
                .extracting(a -> a.name() + "=" + a.value())
                .contains("headline=client-error-internal-error");
    }

    @Test
    void noFailureAtAllIsUnknown() {
        assertThat(Failures.of(null, "A test").fallback()).isEqualTo("Unknown failure");
    }

    @Test
    void itsArgumentsGoIntoAnotherMessage() {
        assertThat(Failures.args(new RpcException(ErrorCode.NO_READER, "no reader"), "A test"))
                .contains(Arg.text("failure", "expected"), Arg.text("detail", "no reader"))
                .contains(Arg.key("headline", "client-error-no-reader"));
    }
}
