package io.github.mfuerstenau.leia.client.app;

import static org.assertj.core.api.Assertions.assertThat;

import io.github.mfuerstenau.leia.client.history.History;
import io.github.mfuerstenau.leia.protocol.Methods;
import io.github.mfuerstenau.leia.protocol.NotificationSink;
import io.github.mfuerstenau.leia.protocol.RpcException;
import io.github.mfuerstenau.leia.protocol.RpcNotification;
import io.github.mfuerstenau.leia.protocol.app.AppMethods;
import io.github.mfuerstenau.leia.protocol.app.search.SearchHandOffKind;
import io.github.mfuerstenau.leia.protocol.app.search.SearchHitList;
import io.github.mfuerstenau.leia.protocol.app.search.SearchList;
import io.github.mfuerstenau.leia.protocol.app.search.SearchMode;
import io.github.mfuerstenau.leia.protocol.app.search.SearchModeParams;
import io.github.mfuerstenau.leia.protocol.app.search.SearchRowParams;
import io.github.mfuerstenau.leia.protocol.app.search.SearchSubmitParams;
import io.github.mfuerstenau.leia.protocol.app.search.SearchView;
import io.github.mfuerstenau.leia.protocol.app.search.StartSearchScreenParams;
import io.github.mfuerstenau.leia.protocol.app.session.SessionChanged;
import io.github.mfuerstenau.leia.protocol.app.session.SessionParams;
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
 * The search screen's session over the real backend and the demo index (ADR 0140, ADR 0143), as a
 * frontend drives it: a search and its next page, the value of a hit to view, the regex scan and the
 * recall check.
 */
@Timeout(value = 60, unit = TimeUnit.SECONDS)
class SearchSessionDemoIndexTest {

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
    private SearchView awaitView(SearchView from, Predicate<SearchView> wanted) throws Exception {
        SearchView view = from;
        while (!wanted.test(view)) {
            SessionChanged change = changes.poll(30, TimeUnit.SECONDS);
            assertThat(change).as("a notification").isNotNull();
            assertThat(change.closed()).isFalse();
            if (change.version() > view.version()) {
                view = get(app.call(AppMethods.GET_SEARCH_SCREEN, new SessionParams(view.session())));
            }
        }
        return view;
    }

    private static boolean hasHits(SearchView view) {
        return view.running().isEmpty()
                && view.submitted().flatMap(submitted -> submitted.hits()).isPresent();
    }

    private static SearchHitList hits(SearchView view) {
        return view.submitted().orElseThrow().hits().orElseThrow();
    }

    @Test
    void searchesPagesOnAndHandsAValueToView() throws Exception {
        SearchView started = get(app.call(AppMethods.START_SEARCH_SCREEN, new StartSearchScreenParams(5)));
        long session = started.session();
        assertThat(started.mode()).isEqualTo(SearchMode.CLASSIC);

        // Every live document: 500 less the 13 deleted ones.
        SearchView any = awaitView(
                get(app.call(AppMethods.SUBMIT_SEARCH, new SearchSubmitParams(session, "id:doc*", ""))),
                SearchSessionDemoIndexTest::hasHits);
        SearchHitList first = hits(any);
        assertThat(first.size()).isEqualTo(100);
        assertThat(first.hits()).hasSize(6);
        assertThat(first.more()).isTrue();

        SearchView paged = awaitView(
                get(app.call(AppMethods.SELECT_SEARCH_ROW, new SearchRowParams(session, SearchList.HITS, 99))),
                view -> hasHits(view) && hits(view).size() > 100);
        assertThat(hits(paged).list()).isEqualTo(first.list());
        assertThat(hits(paged).hits()).hasSize(11);
    }

    @Test
    void viewsTheMatchesOfAHit() throws Exception {
        SearchView started = get(app.call(AppMethods.START_SEARCH_SCREEN, new StartSearchScreenParams()));
        long session = started.session();
        awaitView(
                get(app.call(AppMethods.SUBMIT_SEARCH, new SearchSubmitParams(session, "title:lamp", ""))),
                SearchSessionDemoIndexTest::hasHits);

        SearchView viewed = awaitView(
                get(app.call(AppMethods.VIEW_SEARCH_HIT, new SessionParams(session))),
                view -> view.handOff().isPresent()
                        || view.highlighting().flatMap(h -> h.error()).isPresent());

        assertThat(viewed.highlighting()).isEmpty();
        assertThat(viewed.handOff().orElseThrow().kind()).isEqualTo(SearchHandOffKind.VIEW);
        assertThat(viewed.handOff().orElseThrow().spans()).isNotEmpty();
    }

    @Test
    void scansTheStoredValuesAndChecksTheRecall() throws Exception {
        SearchView started = get(app.call(AppMethods.START_SEARCH_SCREEN, new StartSearchScreenParams()));
        long session = started.session();
        get(app.call(AppMethods.SET_SEARCH_MODE, new SearchModeParams(session, SearchMode.REGEX)));

        SearchView scanned = awaitView(
                get(app.call(AppMethods.SUBMIT_SEARCH, new SearchSubmitParams(session, "doc-00[0-4]\\d", ""))),
                view -> view.scan().filter(scan -> !scan.running()).isPresent());
        assertThat(scanned.scan().orElseThrow().size()).isGreaterThanOrEqualTo(50);

        get(app.call(AppMethods.SET_SEARCH_MODE, new SearchModeParams(session, SearchMode.KNN)));
        // The line stays across modes: a blank one checks a sample of documents.
        get(app.call(AppMethods.SUBMIT_SEARCH, new SearchSubmitParams(session, "", "")));
        SearchView checked = awaitView(
                get(app.call(AppMethods.CHECK_SEARCH_RECALL, new SessionParams(session))),
                view -> view.recall().filter(recall -> !recall.running()).isPresent());
        assertThat(checked.recall().orElseThrow().result()).isPresent();
        assertThat(checked.vectorField()).hasValue("embedding");
    }
}
