package io.github.mfuerstenau.leia.client.session;

import static org.assertj.core.api.Assertions.assertThat;

import io.github.mfuerstenau.leia.protocol.app.session.SessionChanged;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.CompletableFuture;
import org.junit.jupiter.api.Test;

/** What every screen session does with its view (ADR 0140): versions on change, coalesced notifications, the end. */
class ViewSessionTest {

    private final RecordingSink sink = new RecordingSink();

    /** A session whose view is its text with the version. */
    private static final class TextSession extends ViewSession<String> {

        String text = "a";
        final List<Long> stamped = new ArrayList<>();
        int events;

        TextSession(RecordingSink sink) {
            super(7, sink, Runnable::run);
        }

        @Override
        protected String view(long version) {
            return text + "@" + version;
        }

        @Override
        protected String stamped(String content, long version) {
            stamped.add(version);
            return super.stamped(content, version);
        }

        @Override
        protected void afterEvent() {
            events++;
        }

        String operation(String next) {
            text = next;
            return answer();
        }

        void work(String next) {
            text = next;
            changed();
        }

        @Override
        public void reopened(io.github.mfuerstenau.leia.protocol.index.GetIndexStatsResult stats) {}

        @Override
        public void close() {
            markClosed();
        }
    }

    private final TextSession session = new TextSession(sink);

    @Test
    void anOperationAnswersANewVersionOnlyWhenTheViewChanged() {
        assertThat(session.id()).isEqualTo(7);
        assertThat(session.operation("a")).isEqualTo("a@1");
        assertThat(session.operation("a")).isEqualTo("a@1");
        assertThat(session.operation("b")).isEqualTo("b@2");
        assertThat(session.stamped).containsExactly(1L, 1L, 2L);
        assertThat(session.events).isEqualTo(3);
        assertThat(sink.changes()).isEmpty();
    }

    @Test
    void theSessionsOwnWorkIsNotifiedOnceUntilAViewIsHandedOut() {
        session.operation("a");

        session.work("a");
        session.work("b");
        session.work("c");

        assertThat(sink.changes()).containsExactly(new SessionChanged(7, 2, false));
        assertThat(session.operation("c")).isEqualTo("c@3");

        session.work("d");
        assertThat(sink.changes()).containsExactly(new SessionChanged(7, 2, false), new SessionChanged(7, 4, false));
    }

    @Test
    void aClosedSessionNotifiesNothing() {
        session.close();

        session.work("b");

        assertThat(session.isClosed()).isTrue();
        assertThat(sink.changes()).isEmpty();
        assertThat(session.events).isZero();
    }

    @Test
    void theEndIsNotifiedOnce() {
        session.ended();
        session.ended();
        session.work("b");

        assertThat(sink.changes()).containsExactly(new SessionChanged(7, 0, true));
    }

    @Test
    void aReplyRunsOnTheClientThread() {
        List<Runnable> thread = new ArrayList<>();
        ViewSession<String> later = new ViewSession<>(1, sink, thread::add) {
            @Override
            protected String view(long version) {
                return "";
            }

            @Override
            public void reopened(io.github.mfuerstenau.leia.protocol.index.GetIndexStatsResult stats) {}

            @Override
            public void close() {}
        };
        List<String> replies = new ArrayList<>();
        CompletableFuture<String> call = new CompletableFuture<>();

        later.replied(call, (result, error) -> replies.add(result));
        call.complete("done");

        assertThat(replies).isEmpty();
        thread.forEach(Runnable::run);
        assertThat(replies).containsExactly("done");
    }
}
