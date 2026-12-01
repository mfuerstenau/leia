package io.github.mfuerstenau.leia.client.app;

import static org.assertj.core.api.Assertions.assertThat;

import io.github.mfuerstenau.leia.client.history.History;
import io.github.mfuerstenau.leia.protocol.Methods;
import io.github.mfuerstenau.leia.protocol.NotificationSink;
import io.github.mfuerstenau.leia.protocol.RpcException;
import io.github.mfuerstenau.leia.protocol.RpcNotification;
import io.github.mfuerstenau.leia.protocol.app.AppMethods;
import io.github.mfuerstenau.leia.protocol.app.session.SessionChanged;
import io.github.mfuerstenau.leia.protocol.app.session.SessionParams;
import io.github.mfuerstenau.leia.protocol.app.terms.KnnGraphRowKind;
import io.github.mfuerstenau.leia.protocol.app.terms.StartTermsParams;
import io.github.mfuerstenau.leia.protocol.app.terms.TermsColumn;
import io.github.mfuerstenau.leia.protocol.app.terms.TermsFocusParams;
import io.github.mfuerstenau.leia.protocol.app.terms.TermsRowKind;
import io.github.mfuerstenau.leia.protocol.app.terms.TermsRowParams;
import io.github.mfuerstenau.leia.protocol.app.terms.TermsSeekParams;
import io.github.mfuerstenau.leia.protocol.app.terms.TermsShowParams;
import io.github.mfuerstenau.leia.protocol.app.terms.TermsStepParams;
import io.github.mfuerstenau.leia.protocol.app.terms.TermsView;
import io.github.mfuerstenau.leia.protocol.document.BytesValue;
import io.github.mfuerstenau.leia.protocol.index.OpenIndexParams;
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

/**
 * The terms screen's session over the real backend and the demo index (ADR 0140, ADR 0141), as a
 * frontend drives it: paging, seeking, stepping and the graphs.
 */
@Timeout(value = 60, unit = TimeUnit.SECONDS)
class TermsSessionDemoIndexTest {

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
    private TermsView awaitView(TermsView from, Predicate<TermsView> wanted) throws Exception {
        TermsView view = from;
        while (!wanted.test(view)) {
            SessionChanged change = changes.poll(30, TimeUnit.SECONDS);
            assertThat(change).as("a notification").isNotNull();
            assertThat(change.closed()).isFalse();
            if (change.version() > view.version()) {
                view = get(app.call(AppMethods.GET_TERMS_SCREEN, new SessionParams(view.session())));
            }
        }
        return view;
    }

    private static boolean settled(TermsView view) {
        return !view.loading();
    }

    @Test
    void pagesThroughTheBodysTermsInAWindow() throws Exception {
        TermsView started = get(app.call(AppMethods.START_TERMS_SCREEN, new StartTermsParams(20, null)));
        long session = started.session();
        awaitView(started, TermsSessionDemoIndexTest::settled);

        TermsView body = get(app.call(
                AppMethods.SHOW_TERMS_FIELD,
                new TermsShowParams(session, "body", TermsRowKind.TERMS, (BytesValue) null)));
        body = awaitView(
                body,
                view -> settled(view) && view.terms().orElseThrow().field().equals("body"));
        assertThat(body.terms().orElseThrow().more()).isTrue();

        TermsView last = get(app.call(AppMethods.SELECT_TERMS_ROW, new TermsRowParams(session, TermsColumn.TERMS, 99)));
        TermsView paged = awaitView(
                last, view -> settled(view) && view.terms().orElseThrow().size() > 100);

        assertThat(paged.terms().orElseThrow().selected()).isEqualTo(99);
        assertThat(paged.terms().orElseThrow().offset()).isEqualTo(79);
        assertThat(paged.terms().orElseThrow().entries()).hasSize(41);
        assertThat(paged.postings()).isPresent();
    }

    @Test
    void seeksAndStepsThroughATermsPostings() throws Exception {
        TermsView started = get(app.call(AppMethods.START_TERMS_SCREEN, new StartTermsParams()));
        long session = started.session();
        awaitView(started, TermsSessionDemoIndexTest::settled);
        get(app.call(
                AppMethods.SHOW_TERMS_FIELD,
                new TermsShowParams(session, "category", TermsRowKind.TERMS, (BytesValue) null)));

        TermsView sought = get(app.call(AppMethods.SEEK_TERMS, new TermsSeekParams(session, "b")));
        sought = awaitView(sought, view -> settled(view) && view.postings().isPresent());
        assertThat(sought.terms().orElseThrow().from()).hasValue(new BytesValue("b", false));
        int docFreq = sought.postings().orElseThrow().docFreq();
        assertThat(docFreq).isGreaterThan(1);
        get(app.call(AppMethods.FOCUS_TERMS, new TermsFocusParams(session, TermsColumn.POSTINGS)));

        TermsView stepped = get(app.call(AppMethods.STEP_TERMS_POSTING, new TermsStepParams(session, true)));
        stepped = awaitView(stepped, view -> !view.stepping() && settled(view));

        assertThat(stepped.hit().orElseThrow().index()).isEqualTo(1);
        assertThat(stepped.document().orElseThrow().docId())
                .isEqualTo(stepped.hit().orElseThrow().docId());
    }

    @Test
    void opensTheGraphsOfAVectorField() throws Exception {
        TermsView started = get(app.call(AppMethods.START_TERMS_SCREEN, new StartTermsParams()));
        long session = started.session();
        awaitView(started, TermsSessionDemoIndexTest::settled);

        TermsView graph = get(app.call(
                AppMethods.SHOW_TERMS_FIELD,
                new TermsShowParams(session, "embedding", TermsRowKind.GRAPH, (BytesValue) null)));
        graph = awaitView(graph, view -> view.graph().isPresent());
        TermsView opened = get(app.call(AppMethods.OPEN_TERMS_ROW, new SessionParams(session)));

        assertThat(opened.graph().orElseThrow().rows())
                .extracting(row -> row.kind())
                .contains(KnnGraphRowKind.SEGMENT, KnnGraphRowKind.ENTRY, KnnGraphRowKind.LEVEL);
    }
}
