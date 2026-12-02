package io.github.mfuerstenau.leia.client.session;

import static org.assertj.core.api.Assertions.assertThat;

import io.github.mfuerstenau.leia.protocol.app.session.SessionChanged;
import org.junit.jupiter.api.Test;

/** A view's version, and the notifications of its changes, coalesced until a frontend takes a view (ADR 0140). */
class ViewVersionTest {

    private final RecordingSink sink = new RecordingSink();
    private final ViewVersion version = new ViewVersion(3, sink);

    @Test
    void startsAtZeroAndCountsUp() {
        assertThat(version.version()).isZero();

        assertThat(version.next()).isEqualTo(1);
        assertThat(version.version()).isEqualTo(1);
        assertThat(sink.changes()).isEmpty();
    }

    @Test
    void notifiesOnceUntilTheViewIsHandedOut() {
        version.changed();
        version.changed();

        assertThat(version.version()).isEqualTo(2);
        assertThat(sink.changes()).containsExactly(new SessionChanged(3, 1, false));

        version.handedOut();
        version.changed();

        assertThat(sink.changes()).containsExactly(new SessionChanged(3, 1, false), new SessionChanged(3, 3, false));
    }

    @Test
    void anOperationsChangeIsntNotified() {
        version.next();
        version.handedOut();

        assertThat(sink.changes()).isEmpty();
    }

    @Test
    void theEndIsAlwaysNotified() {
        version.changed();

        version.closed();
        version.closed();

        assertThat(sink.changes()).containsExactly(new SessionChanged(3, 1, false), new SessionChanged(3, 1, true));
    }
}
