package io.github.mfuerstenau.leia.client.app;

import static org.assertj.core.api.Assertions.assertThat;

import io.github.mfuerstenau.leia.client.history.History;
import io.github.mfuerstenau.leia.protocol.Methods;
import io.github.mfuerstenau.leia.protocol.NotificationSink;
import io.github.mfuerstenau.leia.protocol.RpcException;
import io.github.mfuerstenau.leia.protocol.RpcNotification;
import io.github.mfuerstenau.leia.protocol.app.AppMethods;
import io.github.mfuerstenau.leia.protocol.app.check.CheckIndexRow;
import io.github.mfuerstenau.leia.protocol.app.check.CheckListing;
import io.github.mfuerstenau.leia.protocol.app.check.CheckScrollParams;
import io.github.mfuerstenau.leia.protocol.app.check.CheckSegmentRow;
import io.github.mfuerstenau.leia.protocol.app.check.CheckState;
import io.github.mfuerstenau.leia.protocol.app.check.CheckToggleParams;
import io.github.mfuerstenau.leia.protocol.app.check.CheckTone;
import io.github.mfuerstenau.leia.protocol.app.check.CheckView;
import io.github.mfuerstenau.leia.protocol.app.check.StartCheckScreenParams;
import io.github.mfuerstenau.leia.protocol.app.session.SessionChanged;
import io.github.mfuerstenau.leia.protocol.app.session.SessionParams;
import io.github.mfuerstenau.leia.protocol.check.IndexCheck;
import io.github.mfuerstenau.leia.protocol.check.SegmentCheck;
import io.github.mfuerstenau.leia.protocol.index.CloseIndexParams;
import io.github.mfuerstenau.leia.protocol.index.OpenIndexParams;
import io.github.mfuerstenau.leia.protocol.index.OpenMode;
import io.github.mfuerstenau.leia.server.LeiaBackend;
import java.nio.file.Path;
import java.util.List;
import java.util.Optional;
import java.util.concurrent.BlockingQueue;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.LinkedBlockingQueue;
import java.util.concurrent.TimeUnit;
import java.util.function.Predicate;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.Timeout;

/**
 * The check screen's session over the real backend (ADR 0140, ADR 0146), as a frontend drives it: a
 * check of the demo index polled to its outcome, its output as a window, and a check of one marked
 * segment, without a reader.
 */
@Timeout(value = 60, unit = TimeUnit.SECONDS)
class CheckSessionDemoIndexTest {

    private static LeiaBackend server;
    private static String demo;

    private final BlockingQueue<SessionChanged> changes = new LinkedBlockingQueue<>();
    private AppBackend app;

    @BeforeAll
    static void start() throws RpcException {
        server = LeiaBackend.start(null, List.of());
        demo = Path.of(System.getProperty("leia.test.index.demo"))
                .toAbsolutePath()
                .normalize()
                .toString();
    }

    @AfterAll
    static void stop() {
        server.close();
    }

    @BeforeEach
    void listen() {
        app = AppBackend.start(server, new AppBackend.Services(History.inMemory()));
        app.listen(new NotificationSink() {
            @Override
            public <P> void notify(RpcNotification<P> notification, P params) {
                changes.add((SessionChanged) params);
            }
        });
    }

    @AfterEach
    void close() throws Exception {
        get(app.call(Methods.CLOSE_INDEX, new CloseIndexParams()));
        app.close();
    }

    private static <R> R get(CompletableFuture<R> future) throws Exception {
        return future.get(30, TimeUnit.SECONDS);
    }

    /** Fetches the view on each notification of its session, as a frontend does, until it is as {@code wanted}. */
    private CheckView awaitView(CheckView from, Predicate<CheckView> wanted) throws Exception {
        CheckView view = from;
        while (!wanted.test(view)) {
            SessionChanged change = changes.poll(30, TimeUnit.SECONDS);
            assertThat(change).as("a notification").isNotNull();
            if (change.session() == view.session() && change.version() > view.version()) {
                assertThat(change.closed()).isFalse();
                view = get(app.call(AppMethods.GET_CHECK_SCREEN, new SessionParams(view.session())));
            }
        }
        return view;
    }

    private CheckView listed() throws Exception {
        return awaitView(
                get(app.call(AppMethods.START_CHECK_SCREEN, new StartCheckScreenParams(5))),
                view -> view.listing() == CheckListing.LOADED);
    }

    @Test
    void checksTheIndexAndHandsOutItsOutputAsAWindow() throws Exception {
        get(app.call(Methods.OPEN_INDEX, new OpenIndexParams(demo)));
        CheckView listed = listed();
        assertThat(listed.indexes()).extracting(CheckIndexRow::name).containsExactly(".");

        CheckView done = awaitView(
                get(app.call(AppMethods.RUN_CHECK, new SessionParams(listed.session()))),
                view -> view.check() != CheckState.RUNNING);

        assertThat(done.check()).isEqualTo(CheckState.DONE);
        assertThat(done.tone()).isEqualTo(CheckTone.OK);
        assertThat(done.status().fallback()).startsWith("OK: no problems found in 1 index");
        CheckIndexRow row = done.indexes().getFirst();
        assertThat(row.outcome())
                .hasValueSatisfying(outcome -> assertThat(outcome.clean()).isTrue());
        assertThat(row.segments())
                .allSatisfy(segment -> assertThat(segment.outcome()).isPresent());
        assertThat(done.lineCount()).isGreaterThan(11);
        assertThat(done.follow()).isTrue();
        assertThat(done.lines()).hasSizeLessThanOrEqualTo(6);
        assertThat(done.offset() + done.lines().size()).isEqualTo(done.lineCount());

        CheckView top = get(app.call(AppMethods.SCROLL_CHECK_OUTPUT, new CheckScrollParams(done.session(), 0, false)));
        assertThat(top.offset()).isZero();
        assertThat(top.lines()).hasSize(6);
    }

    @Test
    void checksOnlyTheMarkedSegmentWithoutAReader() throws Exception {
        get(app.call(
                Methods.OPEN_INDEX, new OpenIndexParams(demo, Optional.empty(), Optional.of(OpenMode.DIRECTORY_ONLY))));
        CheckView listed = listed();
        CheckSegmentRow first = listed.indexes().getFirst().segments().getFirst();
        get(app.call(
                AppMethods.TOGGLE_CHECK,
                new CheckToggleParams(listed.session(), 0, first.target().name())));

        CheckView done = awaitView(
                get(app.call(AppMethods.RUN_CHECK, new SessionParams(listed.session()))),
                view -> view.check() != CheckState.RUNNING);

        assertThat(done.check()).isEqualTo(CheckState.DONE);
        IndexCheck outcome = done.indexes().getFirst().outcome().orElseThrow();
        assertThat(outcome.segments())
                .extracting(SegmentCheck::name)
                .containsExactly(first.target().name());
    }
}
