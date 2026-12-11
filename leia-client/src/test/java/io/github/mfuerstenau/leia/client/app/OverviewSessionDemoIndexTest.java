package io.github.mfuerstenau.leia.client.app;

import static org.assertj.core.api.Assertions.assertThat;

import io.github.mfuerstenau.leia.client.history.History;
import io.github.mfuerstenau.leia.client.overview.OverviewViews;
import io.github.mfuerstenau.leia.protocol.Methods;
import io.github.mfuerstenau.leia.protocol.NotificationSink;
import io.github.mfuerstenau.leia.protocol.RpcException;
import io.github.mfuerstenau.leia.protocol.RpcNotification;
import io.github.mfuerstenau.leia.protocol.app.AppMethods;
import io.github.mfuerstenau.leia.protocol.app.overview.OverviewScanParams;
import io.github.mfuerstenau.leia.protocol.app.overview.OverviewView;
import io.github.mfuerstenau.leia.protocol.app.overview.StartOverviewParams;
import io.github.mfuerstenau.leia.protocol.app.overview.StoredFieldsScanState;
import io.github.mfuerstenau.leia.protocol.app.overview.TermScanState;
import io.github.mfuerstenau.leia.protocol.app.session.SessionChanged;
import io.github.mfuerstenau.leia.protocol.app.session.SessionParams;
import io.github.mfuerstenau.leia.protocol.index.CloseIndexParams;
import io.github.mfuerstenau.leia.protocol.index.OpenIndexParams;
import io.github.mfuerstenau.leia.protocol.index.ReopenIndexParams;
import io.github.mfuerstenau.leia.server.LeiaBackend;
import java.nio.file.Path;
import java.util.List;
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

/** The overview's screen session over the real backend and the demo index (ADR 0140), as a frontend drives it. */
@Timeout(value = 60, unit = TimeUnit.SECONDS)
class OverviewSessionDemoIndexTest {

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
    void open() throws Exception {
        app = AppBackend.start(server, new AppBackend.Services(History.inMemory()));
        app.listen(new NotificationSink() {
            @Override
            public <P> void notify(RpcNotification<P> notification, P params) {
                changes.add((SessionChanged) params);
            }
        });
        get(app.call(Methods.OPEN_INDEX, new OpenIndexParams(demo)));
    }

    @AfterEach
    void close() {
        app.close();
    }

    private static <R> R get(CompletableFuture<R> future) throws Exception {
        return future.get(30, TimeUnit.SECONDS);
    }

    /** Fetches the view on each notification, as a frontend does, until it is as {@code wanted}. */
    private OverviewView awaitView(long session, OverviewView from, Predicate<OverviewView> wanted) throws Exception {
        OverviewView view = from;
        while (!wanted.test(view)) {
            SessionChanged change = changes.poll(30, TimeUnit.SECONDS);
            assertThat(change).as("a notification").isNotNull();
            assertThat(change.closed()).isFalse();
            if (change.version() > view.version()) {
                view = get(app.call(AppMethods.GET_OVERVIEW, new SessionParams(session)));
            }
        }
        return view;
    }

    @Test
    void scansEveryFieldAndTheStoredFields() throws Exception {
        OverviewView started = get(app.call(AppMethods.START_OVERVIEW, new StartOverviewParams(10)));
        long session = started.session();
        assertThat(started.rows()).isNotEmpty();

        OverviewView scanning = get(app.call(
                AppMethods.SCAN_OVERVIEW_FIELDS, new OverviewScanParams(session, OverviewViews.fieldsToScan(started))));
        OverviewView scanned = awaitView(session, scanning, view -> !view.busy());

        assertThat(scanned.totalTerms()).isPresent();
        assertThat(scanned.rows())
                .filteredOn(row -> OverviewViews.field(scanned, row).terms().isPresent())
                .allSatisfy(row -> assertThat(row.scan()).isEqualTo(TermScanState.DONE));
        assertThat(OverviewViews.fieldsToScan(scanned)).isEmpty();

        OverviewView storing = get(app.call(AppMethods.SCAN_OVERVIEW_STORED_FIELDS, new SessionParams(session)));
        OverviewView stored = awaitView(session, storing, view -> !view.busy());

        assertThat(stored.storedFields().orElseThrow().state()).isEqualTo(StoredFieldsScanState.DONE);
        assertThat(OverviewViews.storedFieldNames(stored)).isNotEmpty();
    }

    @Test
    void anUnchangedReopenKeepsTheSessionAndAClosedIndexEndsIt() throws Exception {
        OverviewView started = get(app.call(AppMethods.START_OVERVIEW, new StartOverviewParams()));
        long session = started.session();
        // The check of the schema across segments, which the session starts with (ADR 0160).
        OverviewView checked = awaitView(session, started, view -> view.schema().isPresent());
        assertThat(checked.schema().orElseThrow().fields()).isZero();

        get(app.call(Methods.REOPEN_INDEX, new ReopenIndexParams()));
        OverviewView after = get(app.call(AppMethods.GET_OVERVIEW, new SessionParams(session)));
        get(app.call(Methods.CLOSE_INDEX, new CloseIndexParams()));
        SessionChanged closed = changes.poll(30, TimeUnit.SECONDS);

        assertThat(after.version()).isEqualTo(checked.version());
        assertThat(closed).isEqualTo(new SessionChanged(session, checked.version(), true));
    }
}
