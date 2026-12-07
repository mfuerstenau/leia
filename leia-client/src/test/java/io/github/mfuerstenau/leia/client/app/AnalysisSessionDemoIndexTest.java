package io.github.mfuerstenau.leia.client.app;

import static org.assertj.core.api.Assertions.assertThat;

import io.github.mfuerstenau.leia.client.history.History;
import io.github.mfuerstenau.leia.client.query.AnalyzerSettings;
import io.github.mfuerstenau.leia.protocol.Methods;
import io.github.mfuerstenau.leia.protocol.NotificationSink;
import io.github.mfuerstenau.leia.protocol.RpcException;
import io.github.mfuerstenau.leia.protocol.RpcNotification;
import io.github.mfuerstenau.leia.protocol.analysis.Token;
import io.github.mfuerstenau.leia.protocol.app.AppMethods;
import io.github.mfuerstenau.leia.protocol.app.analysis.AnalysisAnalyzerParams;
import io.github.mfuerstenau.leia.protocol.app.analysis.AnalysisComponentsState;
import io.github.mfuerstenau.leia.protocol.app.analysis.AnalysisFieldParams;
import io.github.mfuerstenau.leia.protocol.app.analysis.AnalysisStopWordsParams;
import io.github.mfuerstenau.leia.protocol.app.analysis.AnalysisSubmitParams;
import io.github.mfuerstenau.leia.protocol.app.analysis.AnalysisView;
import io.github.mfuerstenau.leia.protocol.app.analysis.StartAnalysisScreenParams;
import io.github.mfuerstenau.leia.protocol.app.i18n.Message;
import io.github.mfuerstenau.leia.protocol.app.search.SearchSubmitParams;
import io.github.mfuerstenau.leia.protocol.app.search.SearchView;
import io.github.mfuerstenau.leia.protocol.app.search.StartSearchScreenParams;
import io.github.mfuerstenau.leia.protocol.app.session.SessionChanged;
import io.github.mfuerstenau.leia.protocol.app.session.SessionParams;
import io.github.mfuerstenau.leia.protocol.index.CloseIndexParams;
import io.github.mfuerstenau.leia.protocol.index.OpenIndexParams;
import io.github.mfuerstenau.leia.server.LeiaBackend;
import java.nio.file.Path;
import java.util.List;
import java.util.OptionalDouble;
import java.util.OptionalInt;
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
 * The analysis screen's session over the real backend (ADR 0140, ADR 0144), as a frontend drives it:
 * without an index, then with the demo index's fields, an analyzer that the search screen takes, and
 * the auto stop words of a field.
 */
@Timeout(value = 60, unit = TimeUnit.SECONDS)
class AnalysisSessionDemoIndexTest {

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
    private AnalysisView awaitView(AnalysisView from, Predicate<AnalysisView> wanted) throws Exception {
        AnalysisView view = from;
        while (!wanted.test(view)) {
            SessionChanged change = changes.poll(30, TimeUnit.SECONDS);
            assertThat(change).as("a notification").isNotNull();
            if (change.session() == view.session() && change.version() > view.version()) {
                assertThat(change.closed()).isFalse();
                view = get(app.call(AppMethods.GET_ANALYSIS_SCREEN, new SessionParams(view.session())));
            }
        }
        return view;
    }

    private static boolean analyzed(AnalysisView view) {
        return !view.running() && !view.steps().isEmpty();
    }

    @Test
    void analyzesWithoutAnIndexThenForAFieldOfTheDemoIndex() throws Exception {
        AnalysisView started = get(app.call(AppMethods.START_ANALYSIS_SCREEN, new StartAnalysisScreenParams()));
        long session = started.session();
        AnalysisView components =
                awaitView(started, view -> view.components().state() != AnalysisComponentsState.LOADING);
        assertThat(components.components().state()).isEqualTo(AnalysisComponentsState.LOADED);
        assertThat(components.components().components().orElseThrow().tokenizers())
                .anySatisfy(tokenizer -> assertThat(tokenizer.name()).isEqualTo("standard"));

        AnalysisView standard = awaitView(
                get(app.call(AppMethods.SUBMIT_ANALYSIS, new AnalysisSubmitParams(session, "The Red Fox"))),
                AnalysisSessionDemoIndexTest::analyzed);
        assertThat(standard.tokens().orElseThrow().tokens())
                .extracting(Token::term)
                .containsExactly("the", "red", "fox");

        get(app.call(Methods.OPEN_INDEX, new OpenIndexParams(demo)));
        AnalysisView opened = get(app.call(AppMethods.GET_ANALYSIS_SCREEN, new SessionParams(session)));
        assertThat(opened.fields())
                .as("the indexed ones")
                .contains("title", "body")
                .doesNotContain("price");
        assertThat(opened.stopWordsUnsupported()).isEmpty();
        assertThat(opened.line()).isEqualTo("The Red Fox");

        AnalysisView body = awaitView(
                get(app.call(AppMethods.SET_ANALYSIS_FIELD, new AnalysisFieldParams(session, "body"))),
                AnalysisSessionDemoIndexTest::analyzed);
        assertThat(body.field()).hasValue("body");
    }

    @Test
    void anAnalyzerTriedIsWhatTheSearchScreenParsesWith() throws Exception {
        get(app.call(Methods.OPEN_INDEX, new OpenIndexParams(demo)));
        long search = get(app.call(AppMethods.START_SEARCH_SCREEN, new StartSearchScreenParams()))
                .session();
        AnalysisView started = get(app.call(AppMethods.START_ANALYSIS_SCREEN, new StartAnalysisScreenParams()));
        long session = started.session();
        awaitView(
                get(app.call(AppMethods.SUBMIT_ANALYSIS, new AnalysisSubmitParams(session, "running foxes"))),
                AnalysisSessionDemoIndexTest::analyzed);
        AnalyzerSettings english = new AnalyzerSettings();
        english.setKind(AnalyzerSettings.Kind.PRESET);

        AnalysisView tried = awaitView(
                get(app.call(
                        AppMethods.TRY_ANALYSIS_ANALYZER, new AnalysisAnalyzerParams(session, english.toRecord()))),
                view -> view.tried().isPresent());

        assertThat(tried.tried().orElseThrow().error()).isEmpty();
        assertThat(tried.analyzerText().stream().map(Message::fallback)).containsExactly("EnglishAnalyzer");
        assertThat(tried.tokens().orElseThrow().tokens())
                .extracting(Token::term)
                .containsExactly("run", "fox");
        SearchView parsed = get(app.call(AppMethods.SUBMIT_SEARCH, new SearchSubmitParams(search, "foxes", "")));
        assertThat(parsed.settings().analyzer().stream().map(Message::fallback)).containsExactly("EnglishAnalyzer");
    }

    @Test
    void findsTheAutoStopWordsOfAField() throws Exception {
        get(app.call(Methods.OPEN_INDEX, new OpenIndexParams(demo)));
        AnalysisView started = get(app.call(AppMethods.START_ANALYSIS_SCREEN, new StartAnalysisScreenParams()));
        long session = started.session();
        awaitView(
                get(app.call(AppMethods.SUBMIT_ANALYSIS, new AnalysisSubmitParams(session, "the quick fox"))),
                AnalysisSessionDemoIndexTest::analyzed);

        AnalysisView found = awaitView(
                get(app.call(
                        AppMethods.START_ANALYSIS_STOP_WORDS,
                        new AnalysisStopWordsParams(
                                session, List.of("body"), OptionalInt.empty(), OptionalDouble.of(0.4)))),
                view -> !view.stopWords().running() && view.stopWords().found().isPresent() && !view.running());

        assertThat(found.stopWords().message()).isEmpty();
        assertThat(found.stopWords().scanned()).isPositive();
        assertThat(found.stopWordsText().map(Message::fallback))
                .hasValueSatisfying(text -> assertThat(text).contains("auto stop word"));
    }
}
