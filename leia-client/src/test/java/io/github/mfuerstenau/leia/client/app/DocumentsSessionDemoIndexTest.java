package io.github.mfuerstenau.leia.client.app;

import static org.assertj.core.api.Assertions.assertThat;

import io.github.mfuerstenau.leia.client.history.History;
import io.github.mfuerstenau.leia.protocol.Methods;
import io.github.mfuerstenau.leia.protocol.NotificationSink;
import io.github.mfuerstenau.leia.protocol.RpcException;
import io.github.mfuerstenau.leia.protocol.RpcNotification;
import io.github.mfuerstenau.leia.protocol.app.AppMethods;
import io.github.mfuerstenau.leia.protocol.app.documents.DocumentsFilterParams;
import io.github.mfuerstenau.leia.protocol.app.documents.DocumentsRebuildState;
import io.github.mfuerstenau.leia.protocol.app.documents.DocumentsSeekParams;
import io.github.mfuerstenau.leia.protocol.app.documents.DocumentsStepParams;
import io.github.mfuerstenau.leia.protocol.app.documents.DocumentsView;
import io.github.mfuerstenau.leia.protocol.app.documents.StartDocumentsParams;
import io.github.mfuerstenau.leia.protocol.app.session.SessionChanged;
import io.github.mfuerstenau.leia.protocol.app.session.SessionParams;
import io.github.mfuerstenau.leia.protocol.filter.StartFilterParams;
import io.github.mfuerstenau.leia.protocol.index.OpenIndexParams;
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
 * The documents screen's session over the real backend and the demo index (ADR 0140, ADR 0142), as a
 * frontend drives it: the steps through documents and segments, a rebuild and a filter.
 */
@Timeout(value = 60, unit = TimeUnit.SECONDS)
class DocumentsSessionDemoIndexTest {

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
    private DocumentsView awaitView(DocumentsView from, Predicate<DocumentsView> wanted) throws Exception {
        DocumentsView view = from;
        while (!wanted.test(view)) {
            SessionChanged change = changes.poll(30, TimeUnit.SECONDS);
            assertThat(change).as("a notification").isNotNull();
            assertThat(change.closed()).isFalse();
            if (change.version() > view.version()) {
                view = get(app.call(AppMethods.GET_DOCUMENTS_SCREEN, new SessionParams(view.session())));
            }
        }
        return view;
    }

    private static boolean shows(DocumentsView view, int docId) {
        return view.loaded() && view.docId() == docId && !view.loading();
    }

    @Test
    void showsADocumentAndStepsOnThroughTheSegments() throws Exception {
        DocumentsView started = get(app.call(AppMethods.START_DOCUMENTS_SCREEN, new StartDocumentsParams(199)));
        long session = started.session();
        DocumentsView first = awaitView(started, view -> shows(view, 199));

        assertThat(first.segments()).extracting(segment -> segment.docBase()).containsExactly(0, 200, 400);
        assertThat(first.segment()).hasValue(0);
        DocumentsView next = awaitView(
                get(app.call(AppMethods.STEP_DOCUMENT, new DocumentsStepParams(session, true))),
                view -> shows(view, 200));
        assertThat(next.segment()).hasValue(1);
        assertThat(next.fields()).isGreaterThan(1);
        DocumentsView jumped = awaitView(
                get(app.call(AppMethods.STEP_DOCUMENTS_SEGMENT, new DocumentsStepParams(session, true))),
                view -> shows(view, 400));
        assertThat(jumped.segment()).hasValue(2);
    }

    @Test
    void rebuildsTheBodyFromItsTermVector() throws Exception {
        DocumentsView started = get(app.call(AppMethods.START_DOCUMENTS_SCREEN, new StartDocumentsParams(1)));
        long session = started.session();
        awaitView(started, view -> shows(view, 1));
        get(app.call(AppMethods.SEEK_DOCUMENTS_FIELD, new DocumentsSeekParams(session, "body")));

        DocumentsView asked = get(app.call(AppMethods.REBUILD_DOCUMENTS_FIELD, new SessionParams(session)));
        DocumentsView rebuilt = awaitView(
                asked,
                view -> view.rebuild()
                        .filter(rebuild -> rebuild.state() == DocumentsRebuildState.DONE)
                        .isPresent());

        assertThat(rebuilt.rebuild().orElseThrow().field()).isEqualTo("body");
        assertThat(rebuilt.rebuild().orElseThrow().result().orElseThrow().terms())
                .isNotEmpty();
        assertThat(rebuilt.rebuilding()).isFalse();
    }

    @Test
    void aFilterStepsThroughTheDocumentsThatStoreAField() throws Exception {
        DocumentsView started = get(app.call(AppMethods.START_DOCUMENTS_SCREEN, new StartDocumentsParams()));
        long session = started.session();
        awaitView(started, view -> shows(view, 0));

        DocumentsView building = get(app.call(
                AppMethods.FILTER_DOCUMENTS,
                new DocumentsFilterParams(
                        session,
                        "note",
                        new StartFilterParams(Optional.empty(), Optional.empty(), Optional.of("note"), false),
                        0)));
        DocumentsView first = awaitView(building, view -> shows(view, 3));

        assertThat(first.filter().orElseThrow().id()).isPresent();
        assertThat(first.filter().orElseThrow().title().fallback()).startsWith("filter note: 1 of ");
        DocumentsView second = awaitView(
                get(app.call(AppMethods.STEP_DOCUMENT, new DocumentsStepParams(session, true))),
                view -> shows(view, 13));
        assertThat(second.filter().orElseThrow().title().fallback()).startsWith("filter note: 2 of ");
    }
}
