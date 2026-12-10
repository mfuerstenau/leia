package io.github.mfuerstenau.leia.client.app;

import static org.assertj.core.api.Assertions.assertThat;

import io.github.mfuerstenau.leia.client.history.History;
import io.github.mfuerstenau.leia.client.query.AnalyzerSettings;
import io.github.mfuerstenau.leia.client.session.ScriptedBackend;
import io.github.mfuerstenau.leia.protocol.ErrorCode;
import io.github.mfuerstenau.leia.protocol.Methods;
import io.github.mfuerstenau.leia.protocol.NotificationSink;
import io.github.mfuerstenau.leia.protocol.RpcException;
import io.github.mfuerstenau.leia.protocol.RpcNotification;
import io.github.mfuerstenau.leia.protocol.analysis.AnalyzeResult;
import io.github.mfuerstenau.leia.protocol.analysis.AutoStopWords;
import io.github.mfuerstenau.leia.protocol.analysis.FieldStopWords;
import io.github.mfuerstenau.leia.protocol.analysis.GetAnalysisComponentsResult;
import io.github.mfuerstenau.leia.protocol.analysis.GetAutoStopWordsResult;
import io.github.mfuerstenau.leia.protocol.analysis.Token;
import io.github.mfuerstenau.leia.protocol.analysis.TokenStage;
import io.github.mfuerstenau.leia.protocol.app.AppMethods;
import io.github.mfuerstenau.leia.protocol.app.analysis.AnalysisAnalyzer;
import io.github.mfuerstenau.leia.protocol.app.analysis.AnalysisAnalyzerParams;
import io.github.mfuerstenau.leia.protocol.app.analysis.AnalysisComponentsState;
import io.github.mfuerstenau.leia.protocol.app.analysis.AnalysisStopWordsParams;
import io.github.mfuerstenau.leia.protocol.app.analysis.AnalysisSubmitParams;
import io.github.mfuerstenau.leia.protocol.app.analysis.AnalysisView;
import io.github.mfuerstenau.leia.protocol.app.analysis.StartAnalysisScreenParams;
import io.github.mfuerstenau.leia.protocol.app.check.CheckLevelParams;
import io.github.mfuerstenau.leia.protocol.app.check.CheckListing;
import io.github.mfuerstenau.leia.protocol.app.check.CheckState;
import io.github.mfuerstenau.leia.protocol.app.check.CheckToggleParams;
import io.github.mfuerstenau.leia.protocol.app.check.CheckView;
import io.github.mfuerstenau.leia.protocol.app.check.StartCheckScreenParams;
import io.github.mfuerstenau.leia.protocol.app.commits.CommitsRowParams;
import io.github.mfuerstenau.leia.protocol.app.commits.CommitsView;
import io.github.mfuerstenau.leia.protocol.app.commits.StartCommitsParams;
import io.github.mfuerstenau.leia.protocol.app.convert.ConvertView;
import io.github.mfuerstenau.leia.protocol.app.convert.ConvertWindowState;
import io.github.mfuerstenau.leia.protocol.app.convert.ConvertWriteParams;
import io.github.mfuerstenau.leia.protocol.app.convert.StartConvertWindowParams;
import io.github.mfuerstenau.leia.protocol.app.documents.DocumentsDocParams;
import io.github.mfuerstenau.leia.protocol.app.documents.DocumentsView;
import io.github.mfuerstenau.leia.protocol.app.documents.StartDocumentsParams;
import io.github.mfuerstenau.leia.protocol.app.history.GetHistoryParams;
import io.github.mfuerstenau.leia.protocol.app.i18n.Message;
import io.github.mfuerstenau.leia.protocol.app.open.OpenOptionsParams;
import io.github.mfuerstenau.leia.protocol.app.open.OpenPathParams;
import io.github.mfuerstenau.leia.protocol.app.open.OpenView;
import io.github.mfuerstenau.leia.protocol.app.open.OpenWindowState;
import io.github.mfuerstenau.leia.protocol.app.open.StartOpenWindowParams;
import io.github.mfuerstenau.leia.protocol.app.overview.OverviewRowParams;
import io.github.mfuerstenau.leia.protocol.app.overview.OverviewScanParams;
import io.github.mfuerstenau.leia.protocol.app.overview.OverviewSort;
import io.github.mfuerstenau.leia.protocol.app.overview.OverviewSortParams;
import io.github.mfuerstenau.leia.protocol.app.overview.OverviewTopNParams;
import io.github.mfuerstenau.leia.protocol.app.overview.OverviewView;
import io.github.mfuerstenau.leia.protocol.app.overview.StartOverviewParams;
import io.github.mfuerstenau.leia.protocol.app.overview.TermScanState;
import io.github.mfuerstenau.leia.protocol.app.search.SearchDocParams;
import io.github.mfuerstenau.leia.protocol.app.search.SearchFilterParams;
import io.github.mfuerstenau.leia.protocol.app.search.SearchMode;
import io.github.mfuerstenau.leia.protocol.app.search.SearchModeParams;
import io.github.mfuerstenau.leia.protocol.app.search.SearchSubmitParams;
import io.github.mfuerstenau.leia.protocol.app.search.SearchView;
import io.github.mfuerstenau.leia.protocol.app.search.StartSearchScreenParams;
import io.github.mfuerstenau.leia.protocol.app.session.CloseSessionResult;
import io.github.mfuerstenau.leia.protocol.app.session.SessionChanged;
import io.github.mfuerstenau.leia.protocol.app.session.SessionParams;
import io.github.mfuerstenau.leia.protocol.app.terms.StartTermsParams;
import io.github.mfuerstenau.leia.protocol.app.terms.TermsColumn;
import io.github.mfuerstenau.leia.protocol.app.terms.TermsNodeParams;
import io.github.mfuerstenau.leia.protocol.app.terms.TermsRowParams;
import io.github.mfuerstenau.leia.protocol.app.terms.TermsView;
import io.github.mfuerstenau.leia.protocol.check.CheckTargetIndex;
import io.github.mfuerstenau.leia.protocol.check.GetCheckTargetsResult;
import io.github.mfuerstenau.leia.protocol.commits.GetCommitsResult;
import io.github.mfuerstenau.leia.protocol.convert.ConvertNorms;
import io.github.mfuerstenau.leia.protocol.convert.ConvertPlan;
import io.github.mfuerstenau.leia.protocol.convert.ConvertTarget;
import io.github.mfuerstenau.leia.protocol.convert.PlanConvertResult;
import io.github.mfuerstenau.leia.protocol.document.GetDocumentParams;
import io.github.mfuerstenau.leia.protocol.document.GetDocumentResult;
import io.github.mfuerstenau.leia.protocol.index.CloseIndexParams;
import io.github.mfuerstenau.leia.protocol.index.CloseIndexResult;
import io.github.mfuerstenau.leia.protocol.index.DirectoryImpl;
import io.github.mfuerstenau.leia.protocol.index.DocValuesType;
import io.github.mfuerstenau.leia.protocol.index.Feature;
import io.github.mfuerstenau.leia.protocol.index.GetIndexStatsResult;
import io.github.mfuerstenau.leia.protocol.index.IndexEntry;
import io.github.mfuerstenau.leia.protocol.index.IndexField;
import io.github.mfuerstenau.leia.protocol.index.IndexOptions;
import io.github.mfuerstenau.leia.protocol.index.OpenIndexParams;
import io.github.mfuerstenau.leia.protocol.index.OpenIndexResult;
import io.github.mfuerstenau.leia.protocol.index.OpenMode;
import io.github.mfuerstenau.leia.protocol.index.ReopenIndexParams;
import io.github.mfuerstenau.leia.protocol.index.ReopenIndexResult;
import io.github.mfuerstenau.leia.protocol.index.SkippedIndex;
import io.github.mfuerstenau.leia.protocol.index.TermStats;
import io.github.mfuerstenau.leia.protocol.jars.AddJarsParams;
import io.github.mfuerstenau.leia.protocol.jars.AddJarsResult;
import io.github.mfuerstenau.leia.protocol.jars.JarComponents;
import io.github.mfuerstenau.leia.protocol.job.CancelJobResult;
import io.github.mfuerstenau.leia.protocol.job.JobParams;
import io.github.mfuerstenau.leia.protocol.job.JobStarted;
import io.github.mfuerstenau.leia.protocol.terms.GetFieldTermScanResult;
import io.github.mfuerstenau.leia.protocol.terms.GetPostingsResult;
import io.github.mfuerstenau.leia.protocol.terms.GetTermsParams;
import io.github.mfuerstenau.leia.protocol.terms.GetTermsResult;
import io.github.mfuerstenau.leia.protocol.terms.Posting;
import io.github.mfuerstenau.leia.protocol.terms.TermEntry;
import java.util.EnumSet;
import java.util.List;
import java.util.Optional;
import java.util.OptionalDouble;
import java.util.OptionalInt;
import java.util.Set;
import java.util.concurrent.BlockingQueue;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.LinkedBlockingQueue;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicReference;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.Timeout;

/** The screen sessions behind {@link AppBackend} (ADR 0140): the overview's methods, and how a session lives with the open index. */
@Timeout(60)
class AppBackendSessionsTest {

    private static IndexField field(String name, int number) {
        return new IndexField(
                name,
                number,
                IndexOptions.DOCS,
                false,
                false,
                false,
                DocValuesType.NONE,
                0,
                0,
                0,
                Optional.empty(),
                Optional.empty(),
                Optional.of(new TermStats(10, 10, 10)));
    }

    private static GetIndexStatsResult stats(String... fields) {
        List<IndexField> indexed = new java.util.ArrayList<>();
        for (int i = 0; i < fields.length; i++) {
            indexed.add(field(fields[i], i));
        }
        return new GetIndexStatsResult("/data", "FSDirectory", 1, 10, 10, List.of(), indexed);
    }

    private static final List<SkippedIndex> SKIPPED = List.of(new SkippedIndex("/data/b", "broken"));

    private static OpenIndexResult opened(OpenMode mode, Set<Feature> features) {
        return new OpenIndexResult(
                "/data",
                mode,
                OptionalInt.of(10),
                OptionalInt.of(10),
                List.of(new IndexEntry("/data/a", Optional.empty())),
                SKIPPED,
                features,
                "10",
                Optional.empty());
    }

    private static ReopenIndexResult reopened(boolean changed) {
        return reopened(changed, OpenMode.READER);
    }

    private static ReopenIndexResult reopened(boolean changed, OpenMode mode) {
        return new ReopenIndexResult(
                changed,
                "/data",
                mode,
                OptionalInt.of(10),
                OptionalInt.of(10),
                List.of(new IndexEntry("/data/a", Optional.empty())),
                SKIPPED,
                Feature.all());
    }

    private final ScriptedBackend server = new ScriptedBackend();
    private final AtomicReference<GetIndexStatsResult> stats = new AtomicReference<>(stats("id", "body"));
    private final BlockingQueue<SessionChanged> changes = new LinkedBlockingQueue<>();
    private final AppBackend app;

    AppBackendSessionsTest() {
        server.answer(Methods.GET_INDEX_STATS, _ -> stats.get());
        server.answer(Methods.CANCEL_JOB, _ -> new CancelJobResult(true));
        server.answer(Methods.CLOSE_INDEX, _ -> new CloseIndexResult(Optional.of("/data")));
        app = AppBackend.start(server, new AppBackend.Services(History.inMemory()));
        app.listen(new NotificationSink() {
            @Override
            public <P> void notify(RpcNotification<P> notification, P params) {
                changes.add((SessionChanged) params);
            }
        });
    }

    @AfterEach
    void close() {
        app.close();
    }

    private static <R> R get(CompletableFuture<R> future) throws Exception {
        return future.get(10, TimeUnit.SECONDS);
    }

    private static ErrorCode failure(CompletableFuture<?> future) {
        ExecutionException failed = org.junit.jupiter.api.Assertions.assertThrows(
                ExecutionException.class, () -> future.get(10, TimeUnit.SECONDS));
        assertThat(failed.getCause()).isInstanceOf(RpcException.class);
        return ((RpcException) failed.getCause()).code();
    }

    private void open(OpenMode mode, Set<Feature> features) throws Exception {
        server.answer(Methods.OPEN_INDEX, _ -> opened(mode, features));
        get(app.call(Methods.OPEN_INDEX, new OpenIndexParams("/data")));
    }

    private OverviewView start() throws Exception {
        open(OpenMode.READER, Feature.all());
        return get(app.call(AppMethods.START_OVERVIEW, new StartOverviewParams()));
    }

    private SessionChanged nextChange() throws InterruptedException {
        SessionChanged change = changes.poll(10, TimeUnit.SECONDS);
        assertThat(change).as("a notification").isNotNull();
        return change;
    }

    /** Waits until the client's thread has done what was handed to it before. */
    private void settle() throws Exception {
        get(app.call(AppMethods.GET_HISTORY, new GetHistoryParams()));
    }

    @Test
    void startOverviewNeedsAnIndexWithAReader() throws Exception {
        assertThat(failure(app.call(AppMethods.START_OVERVIEW, new StartOverviewParams())))
                .isEqualTo(ErrorCode.NO_INDEX_OPEN);

        open(OpenMode.DIRECTORY_ONLY, Set.of(Feature.COMMITS));

        assertThat(failure(app.call(AppMethods.START_OVERVIEW, new StartOverviewParams())))
                .isEqualTo(ErrorCode.NO_READER);
    }

    @Test
    void startOverviewAnswersTheFirstViewWithTheSkippedIndexes() throws Exception {
        OverviewView view = start();

        assertThat(view.session()).isEqualTo(1);
        assertThat(view.version()).isEqualTo(1);
        assertThat(view.stats()).isEqualTo(stats.get());
        assertThat(view.skipped()).isEqualTo(SKIPPED);
        assertThat(view.topN()).isEqualTo(StartOverviewParams.DEFAULT_TOP_N);
        assertThat(get(app.call(AppMethods.START_OVERVIEW, new StartOverviewParams(10)))
                        .session())
                .isEqualTo(2);
    }

    @Test
    void aTopNOutOfRangeIsRefused() throws Exception {
        open(OpenMode.READER, Feature.all());

        assertThat(failure(app.call(AppMethods.START_OVERVIEW, new StartOverviewParams(0))))
                .isEqualTo(ErrorCode.INVALID_PARAMS);
        long session = get(app.call(AppMethods.START_OVERVIEW, new StartOverviewParams()))
                .session();
        assertThat(failure(app.call(AppMethods.SET_OVERVIEW_TOP_N, new OverviewTopNParams(session, 1001))))
                .isEqualTo(ErrorCode.INVALID_PARAMS);
        assertThat(get(app.call(AppMethods.SET_OVERVIEW_TOP_N, new OverviewTopNParams(session, 100)))
                        .topN())
                .isEqualTo(100);
    }

    @Test
    void theOperationsAnswerTheirViews() throws Exception {
        long session = start().session();

        OverviewView selected = get(app.call(AppMethods.SELECT_OVERVIEW_FIELD, new OverviewRowParams(session, 1)));
        OverviewView sorted = get(app.call(
                AppMethods.SORT_OVERVIEW, new OverviewSortParams(session, OverviewSort.NAME, Optional.of(true))));
        OverviewView fetched = get(app.call(AppMethods.GET_OVERVIEW, new SessionParams(session)));

        assertThat(selected.selectedRow()).hasValue(1);
        assertThat(sorted.sort()).isEqualTo(OverviewSort.NAME);
        assertThat(sorted.descending()).isTrue();
        assertThat(fetched).isEqualTo(sorted);
        assertThat(get(app.call(AppMethods.SELECT_OVERVIEW_TERM, new OverviewRowParams(session, 3))))
                .isEqualTo(sorted);
    }

    @Test
    void anUnknownSessionIsNotFoundAndClosingItAnswersFalse() throws Exception {
        start();

        assertThat(failure(app.call(AppMethods.GET_OVERVIEW, new SessionParams(9))))
                .isEqualTo(ErrorCode.SESSION_NOT_FOUND);
        assertThat(get(app.call(AppMethods.CLOSE_SESSION, new SessionParams(9))))
                .isEqualTo(new CloseSessionResult(false));
    }

    @Test
    void closeSessionEndsItAndStopsItsJobs() throws Exception {
        server.answer(Methods.START_FIELD_TERM_SCAN, _ -> new JobStarted(7));
        server.answer(Methods.GET_FIELD_TERM_SCAN, _ -> new GetFieldTermScanResult(0, Optional.empty()));
        long session = start().session();
        get(app.call(AppMethods.SCAN_OVERVIEW_FIELDS, new OverviewScanParams(session, List.of("id"))));
        settle();

        assertThat(get(app.call(AppMethods.CLOSE_SESSION, new SessionParams(session))))
                .isEqualTo(new CloseSessionResult(true));

        assertThat(server.last(Methods.CANCEL_JOB).params()).isEqualTo(new JobParams(7));
        assertThat(failure(app.call(AppMethods.GET_OVERVIEW, new SessionParams(session))))
                .isEqualTo(ErrorCode.SESSION_NOT_FOUND);
        assertThat(changes).isEmpty();
    }

    @Test
    void aScanIsPolledAndItsProgressNotified() throws Exception {
        server.answer(Methods.START_FIELD_TERM_SCAN, _ -> new JobStarted(7));
        server.answer(Methods.GET_FIELD_TERM_SCAN, _ -> new GetFieldTermScanResult(5, Optional.empty()));
        long session = start().session();

        OverviewView scanning =
                get(app.call(AppMethods.SCAN_OVERVIEW_FIELDS, new OverviewScanParams(session, List.of("id"))));
        SessionChanged change = nextChange();

        assertThat(scanning.rows().getFirst().scan()).isEqualTo(TermScanState.RUNNING);
        assertThat(change.session()).isEqualTo(session);
        assertThat(change.closed()).isFalse();
        OverviewView fetched = get(app.call(AppMethods.GET_OVERVIEW, new SessionParams(session)));
        assertThat(fetched.version()).isEqualTo(change.version());
        assertThat(fetched.rows().getFirst().termsScanned()).hasValue(5);
    }

    @Test
    void openingAnotherIndexEndsTheSessionsWithAClosedNotification() throws Exception {
        long session = start().session();

        open(OpenMode.READER, Feature.all());

        assertThat(nextChange()).isEqualTo(new SessionChanged(session, 1, true));
        assertThat(failure(app.call(AppMethods.GET_OVERVIEW, new SessionParams(session))))
                .isEqualTo(ErrorCode.SESSION_NOT_FOUND);
    }

    @Test
    void closingTheIndexEndsThem() throws Exception {
        long session = start().session();

        get(app.call(Methods.CLOSE_INDEX, new CloseIndexParams()));

        assertThat(nextChange()).isEqualTo(new SessionChanged(session, 1, true));
    }

    @Test
    void aChangedReopenKeepsTheSessionWithTheNewStatsAndNotifies() throws Exception {
        long session = start().session();
        stats.set(stats("id", "body", "new"));
        server.answer(Methods.REOPEN_INDEX, _ -> reopened(true));

        get(app.call(Methods.REOPEN_INDEX, new ReopenIndexParams()));

        assertThat(nextChange()).isEqualTo(new SessionChanged(session, 2, false));
        OverviewView view = get(app.call(AppMethods.GET_OVERVIEW, new SessionParams(session)));
        assertThat(view.stats().fields()).extracting(IndexField::name).containsExactly("id", "body", "new");
    }

    @Test
    void aReopenThatChangedNothingChangesNothing() throws Exception {
        long session = start().session();
        server.answer(Methods.REOPEN_INDEX, _ -> reopened(false));
        int statsCalls = server.calls(Methods.GET_INDEX_STATS).size();

        get(app.call(Methods.REOPEN_INDEX, new ReopenIndexParams()));
        settle();

        assertThat(changes).isEmpty();
        assertThat(get(app.call(AppMethods.GET_OVERVIEW, new SessionParams(session)))
                        .version())
                .isEqualTo(1);
        assertThat(server.calls(Methods.GET_INDEX_STATS)).hasSize(statsCalls);
    }

    @Test
    void withoutTheFeatureScanningIsNotSupported() throws Exception {
        open(OpenMode.READER, EnumSet.of(Feature.INDEX_STATS));
        long session = get(app.call(AppMethods.START_OVERVIEW, new StartOverviewParams()))
                .session();

        assertThat(failure(app.call(AppMethods.SCAN_OVERVIEW_FIELDS, new OverviewScanParams(session, List.of("id")))))
                .isEqualTo(ErrorCode.NOT_SUPPORTED);
        assertThat(failure(app.call(AppMethods.SCAN_OVERVIEW_STORED_FIELDS, new SessionParams(session))))
                .isEqualTo(ErrorCode.NOT_SUPPORTED);
        assertThat(server.calls(Methods.START_FIELD_TERM_SCAN)).isEmpty();
    }

    @Test
    void theSessionsOwnCallsDoNotHoldBackTheClientsMethods() throws Exception {
        // The scan's start never comes back.
        long session = start().session();
        get(app.call(AppMethods.SCAN_OVERVIEW_FIELDS, new OverviewScanParams(session, List.of("id"))));

        assertThat(server.pending(Methods.START_FIELD_TERM_SCAN)).hasSize(1);
        assertThat(get(app.call(AppMethods.GET_HISTORY, new GetHistoryParams())).paths())
                .isEmpty();
    }

    @Test
    void closeStopsTheSessionsJobs() throws Exception {
        server.answer(Methods.START_FIELD_TERM_SCAN, _ -> new JobStarted(7));
        long session = start().session();
        get(app.call(AppMethods.SCAN_OVERVIEW_FIELDS, new OverviewScanParams(session, List.of("id"))));
        settle();

        app.close();

        assertThat(server.last(Methods.CANCEL_JOB).params()).isEqualTo(new JobParams(7));
    }

    /** Answers the terms of every field with a, b and c, and their postings with doc 1. */
    private void answerTerms() {
        server.answer(
                Methods.GET_TERMS,
                _ -> new GetTermsResult(
                        List.of(
                                new TermEntry("a", false, 1, 1),
                                new TermEntry("b", false, 1, 1),
                                new TermEntry("c", false, 1, 1)),
                        Optional.empty()));
        server.answer(
                Methods.GET_POSTINGS,
                _ -> new GetPostingsResult(1, 1, List.of(new Posting(1, false, 1, null)), OptionalInt.empty()));
    }

    /** Waits for the session's notifications until its view is as {@code wanted}. */
    private TermsView awaitTerms(TermsView from, java.util.function.Predicate<TermsView> wanted) throws Exception {
        TermsView view = from;
        while (!wanted.test(view)) {
            SessionChanged change = nextChange();
            if (change.version() > view.version()) {
                view = get(app.call(AppMethods.GET_TERMS_SCREEN, new SessionParams(view.session())));
            }
        }
        return view;
    }

    @Test
    void theTermsScreenFetchesItsFirstTermsAndPostings() throws Exception {
        answerTerms();
        open(OpenMode.READER, Feature.all());

        TermsView started = get(app.call(AppMethods.START_TERMS_SCREEN, new StartTermsParams()));
        TermsView loaded = awaitTerms(started, view -> view.postings().isPresent() && !view.loading());

        assertThat(started.version()).isEqualTo(1);
        assertThat(loaded.terms().orElseThrow().entries()).hasSize(3);
        assertThat(((GetTermsParams) server.last(Methods.GET_TERMS).params()).field())
                .isEqualTo("id");
        TermsView selected =
                get(app.call(AppMethods.SELECT_TERMS_ROW, new TermsRowParams(started.session(), TermsColumn.TERMS, 2)));
        assertThat(selected.terms().orElseThrow().selected()).isEqualTo(2);
    }

    @Test
    void theTermsScreenNeedsAReaderAndAWindowInRange() throws Exception {
        assertThat(failure(app.call(AppMethods.START_TERMS_SCREEN, new StartTermsParams())))
                .isEqualTo(ErrorCode.NO_INDEX_OPEN);
        open(OpenMode.DIRECTORY_ONLY, Set.of(Feature.COMMITS));
        assertThat(failure(app.call(AppMethods.START_TERMS_SCREEN, new StartTermsParams())))
                .isEqualTo(ErrorCode.NO_READER);
        open(OpenMode.READER, Feature.all());
        assertThat(failure(app.call(AppMethods.START_TERMS_SCREEN, new StartTermsParams(0, null))))
                .isEqualTo(ErrorCode.INVALID_PARAMS);
        assertThat(failure(app.call(
                        AppMethods.START_TERMS_SCREEN, new StartTermsParams(StartTermsParams.MAX_WINDOW + 1, null))))
                .isEqualTo(ErrorCode.INVALID_PARAMS);
    }

    @Test
    void anotherScreensSessionIsNotFound() throws Exception {
        answerTerms();
        long overview = start().session();
        long terms = get(app.call(AppMethods.START_TERMS_SCREEN, new StartTermsParams()))
                .session();

        assertThat(failure(app.call(AppMethods.GET_TERMS_SCREEN, new SessionParams(overview))))
                .isEqualTo(ErrorCode.SESSION_NOT_FOUND);
        assertThat(failure(app.call(AppMethods.GET_OVERVIEW, new SessionParams(terms))))
                .isEqualTo(ErrorCode.SESSION_NOT_FOUND);
        assertThat(get(app.call(AppMethods.CLOSE_SESSION, new SessionParams(terms))))
                .isEqualTo(new CloseSessionResult(true));
        assertThat(failure(app.call(AppMethods.GET_TERMS_SCREEN, new SessionParams(terms))))
                .isEqualTo(ErrorCode.SESSION_NOT_FOUND);
    }

    @Test
    void aChangedReopenFetchesTheTermsAgain() throws Exception {
        answerTerms();
        open(OpenMode.READER, Feature.all());
        TermsView started = get(app.call(AppMethods.START_TERMS_SCREEN, new StartTermsParams()));
        awaitTerms(started, view -> view.postings().isPresent() && !view.loading());
        int fetches = server.calls(Methods.GET_TERMS).size();
        server.answer(Methods.REOPEN_INDEX, _ -> reopened(true));

        get(app.call(Methods.REOPEN_INDEX, new ReopenIndexParams()));
        settle();

        assertThat(server.calls(Methods.GET_TERMS)).hasSize(fetches + 1);
        assertThat(get(app.call(AppMethods.GET_TERMS_SCREEN, new SessionParams(started.session())))
                        .terms())
                .isPresent();
    }

    @Test
    void withoutTheFeatureTheGraphsAreNotSupported() throws Exception {
        answerTerms();
        open(OpenMode.READER, EnumSet.of(Feature.TERMS, Feature.POSTINGS));
        long session = get(app.call(AppMethods.START_TERMS_SCREEN, new StartTermsParams()))
                .session();

        assertThat(failure(app.call(AppMethods.SHOW_TERMS_NODE, new TermsNodeParams(session, "id", 1))))
                .isEqualTo(ErrorCode.NOT_SUPPORTED);
    }

    @Test
    void theDocumentsScreenFetchesItsFirstDocument() throws Exception {
        server.answer(Methods.GET_DOCUMENT, params -> new GetDocumentResult(params.docId(), false, List.of()));
        open(OpenMode.READER, Feature.all());

        DocumentsView started = get(app.call(AppMethods.START_DOCUMENTS_SCREEN, new StartDocumentsParams()));
        DocumentsView loaded = started;
        while (!loaded.loaded()) {
            SessionChanged change = nextChange();
            loaded = get(app.call(AppMethods.GET_DOCUMENTS_SCREEN, new SessionParams(change.session())));
        }

        assertThat(started.version()).isEqualTo(1);
        assertThat(loaded.docId()).isZero();
        assertThat(get(app.call(AppMethods.SHOW_DOCUMENT, new DocumentsDocParams(started.session(), 9)))
                        .loading())
                .isTrue();
    }

    @Test
    void theDocumentsScreenNeedsAReaderAndADocumentInRange() throws Exception {
        assertThat(failure(app.call(AppMethods.START_DOCUMENTS_SCREEN, new StartDocumentsParams())))
                .isEqualTo(ErrorCode.NO_INDEX_OPEN);
        open(OpenMode.DIRECTORY_ONLY, Set.of(Feature.COMMITS));
        assertThat(failure(app.call(AppMethods.START_DOCUMENTS_SCREEN, new StartDocumentsParams())))
                .isEqualTo(ErrorCode.NO_READER);
        open(OpenMode.READER, Feature.all());
        assertThat(failure(app.call(AppMethods.START_DOCUMENTS_SCREEN, new StartDocumentsParams(10))))
                .isEqualTo(ErrorCode.INVALID_PARAMS);
        long session = get(app.call(AppMethods.START_DOCUMENTS_SCREEN, new StartDocumentsParams(9)))
                .session();
        assertThat(failure(app.call(AppMethods.SHOW_DOCUMENT, new DocumentsDocParams(session, -1))))
                .isEqualTo(ErrorCode.INVALID_PARAMS);
        assertThat(failure(app.call(AppMethods.GET_TERMS_SCREEN, new SessionParams(session))))
                .isEqualTo(ErrorCode.SESSION_NOT_FOUND);
    }

    @Test
    void withoutTheFeatureTheDocumentsScreenCantRebuildOrFilter() throws Exception {
        open(OpenMode.READER, EnumSet.of(Feature.STORED_VALUES));
        long session = get(app.call(AppMethods.START_DOCUMENTS_SCREEN, new StartDocumentsParams()))
                .session();

        assertThat(failure(app.call(AppMethods.REBUILD_DOCUMENTS_FIELD, new SessionParams(session))))
                .isEqualTo(ErrorCode.NOT_SUPPORTED);
        assertThat(failure(app.call(AppMethods.OPEN_DOCUMENTS_ROW, new SessionParams(session))))
                .isEqualTo(ErrorCode.NOT_SUPPORTED);
    }

    @Test
    void aChangedReopenFetchesTheDocumentAgainAndAnOpenEndsTheSession() throws Exception {
        server.answer(Methods.GET_DOCUMENT, params -> new GetDocumentResult(params.docId(), false, List.of()));
        open(OpenMode.READER, Feature.all());
        long session = get(app.call(AppMethods.START_DOCUMENTS_SCREEN, new StartDocumentsParams(4)))
                .session();
        settle();
        int fetches = server.calls(Methods.GET_DOCUMENT).size();
        server.answer(Methods.REOPEN_INDEX, _ -> reopened(true));

        get(app.call(Methods.REOPEN_INDEX, new ReopenIndexParams()));
        settle();

        assertThat(server.calls(Methods.GET_DOCUMENT)).hasSize(fetches + 1);
        assertThat(((GetDocumentParams) server.last(Methods.GET_DOCUMENT).params()).docId())
                .isEqualTo(4);
        changes.clear();
        open(OpenMode.READER, Feature.all());
        assertThat(failure(app.call(AppMethods.GET_DOCUMENTS_SCREEN, new SessionParams(session))))
                .isEqualTo(ErrorCode.SESSION_NOT_FOUND);
    }

    @Test
    void theSearchScreenNeedsAReaderAndAWindowInRange() throws Exception {
        assertThat(failure(app.call(AppMethods.START_SEARCH_SCREEN, new StartSearchScreenParams())))
                .isEqualTo(ErrorCode.NO_INDEX_OPEN);
        open(OpenMode.DIRECTORY_ONLY, Set.of(Feature.COMMITS));
        assertThat(failure(app.call(AppMethods.START_SEARCH_SCREEN, new StartSearchScreenParams())))
                .isEqualTo(ErrorCode.NO_READER);
        open(OpenMode.READER, Feature.all());
        assertThat(failure(app.call(AppMethods.START_SEARCH_SCREEN, new StartSearchScreenParams(0))))
                .isEqualTo(ErrorCode.INVALID_PARAMS);

        SearchView started = get(app.call(AppMethods.START_SEARCH_SCREEN, new StartSearchScreenParams()));

        assertThat(started.version()).isEqualTo(1);
        assertThat(started.fields()).containsExactly("id", "body");
        assertThat(failure(app.call(AppMethods.GET_DOCUMENTS_SCREEN, new SessionParams(started.session()))))
                .isEqualTo(ErrorCode.SESSION_NOT_FOUND);
    }

    @Test
    void withoutTheFeatureTheSearchScreenCantExplainOrFilter() throws Exception {
        open(OpenMode.READER, EnumSet.of(Feature.CLASSIC_SEARCH, Feature.STORED_VALUES));
        long session = get(app.call(AppMethods.START_SEARCH_SCREEN, new StartSearchScreenParams()))
                .session();

        assertThat(failure(app.call(AppMethods.EXPLAIN_SEARCH_HIT, new SessionParams(session))))
                .isEqualTo(ErrorCode.NOT_SUPPORTED);
        assertThat(failure(app.call(AppMethods.EXPLAIN_SEARCH_DOCUMENT, new SearchDocParams(session, 0))))
                .isEqualTo(ErrorCode.NOT_SUPPORTED);
        assertThat(failure(app.call(AppMethods.FILTER_SEARCH_DOCUMENTS, new SearchFilterParams(session, false))))
                .isEqualTo(ErrorCode.NOT_SUPPORTED);
        assertThat(failure(app.call(AppMethods.REVERSE_SEARCH_SORT, new SessionParams(session))))
                .isEqualTo(ErrorCode.NOT_SUPPORTED);
        assertThat(failure(app.call(AppMethods.SET_SEARCH_MODE, new SearchModeParams(session, SearchMode.KNN))))
                .isEqualTo(ErrorCode.NOT_SUPPORTED);
    }

    @Test
    void aChangedReopenKeepsTheSearchLineAndAnOpenEndsTheSession() throws Exception {
        open(OpenMode.READER, Feature.all());
        long session = get(app.call(AppMethods.START_SEARCH_SCREEN, new StartSearchScreenParams()))
                .session();
        get(app.call(AppMethods.SUBMIT_SEARCH, new SearchSubmitParams(session, "red", "")));
        settle();
        server.answer(Methods.REOPEN_INDEX, _ -> reopened(true));

        get(app.call(Methods.REOPEN_INDEX, new ReopenIndexParams()));
        settle();

        SearchView reopened = get(app.call(AppMethods.GET_SEARCH_SCREEN, new SessionParams(session)));
        assertThat(reopened.line()).isEqualTo("red");
        assertThat(reopened.submitted()).isEmpty();
        changes.clear();
        open(OpenMode.READER, Feature.all());
        assertThat(nextChange().closed()).isTrue();
        assertThat(failure(app.call(AppMethods.GET_SEARCH_SCREEN, new SessionParams(session))))
                .isEqualTo(ErrorCode.SESSION_NOT_FOUND);
    }

    // The analysis screen (ADR 0144).

    private static final AnalyzeResult ANALYSIS = new AnalyzeResult(
            List.of(),
            List.of(new TokenStage(
                    "standard", List.of(new Token("red", 0, 1, 1, 0, 3, "<ALPHANUM>", List.of())), false)));

    private AnalysisView startAnalysis() throws Exception {
        server.answer(
                Methods.GET_ANALYSIS_COMPONENTS,
                _ -> new GetAnalysisComponentsResult(List.of(), List.of(), List.of(), List.of()));
        server.answer(Methods.ANALYZE, _ -> ANALYSIS);
        return get(app.call(AppMethods.START_ANALYSIS_SCREEN, new StartAnalysisScreenParams()));
    }

    private AnalysisView analysis(long session) throws Exception {
        settle();
        return get(app.call(AppMethods.GET_ANALYSIS_SCREEN, new SessionParams(session)));
    }

    /** The analysis with {@code EnglishAnalyzer} as the default analyzer, as its form sends it. */
    private static AnalysisAnalyzer english() {
        AnalyzerSettings english = new AnalyzerSettings();
        english.setKind(AnalyzerSettings.Kind.PRESET);
        return english.toRecord();
    }

    @Test
    void theAnalysisScreenNeedsNoIndexAndOutlivesIt() throws Exception {
        assertThat(failure(app.call(AppMethods.START_ANALYSIS_SCREEN, new StartAnalysisScreenParams(0))))
                .isEqualTo(ErrorCode.INVALID_PARAMS);
        AnalysisView started = startAnalysis();
        long session = started.session();
        assertThat(started.fields()).isEmpty();
        assertThat(started.stopWordsUnsupported().map(Message::fallback))
                .hasValue("needs an index opened with a reader");
        assertThat(analysis(session).components().state()).isEqualTo(AnalysisComponentsState.LOADED);
        get(app.call(AppMethods.SUBMIT_ANALYSIS, new AnalysisSubmitParams(session, "red")));
        assertThat(analysis(session).steps()).hasSize(1);

        open(OpenMode.READER, Feature.all());
        AnalysisView opened = analysis(session);
        assertThat(opened.fields()).containsExactly("id", "body");
        assertThat(opened.stopWordsUnsupported()).isEmpty();
        assertThat(opened.line()).as("its text kept").isEqualTo("red");

        open(OpenMode.DIRECTORY_ONLY, Set.of(Feature.COMMITS));
        assertThat(analysis(session).fields()).isEmpty();
        assertThat(analysis(session).stopWordsUnsupported().map(Message::fallback))
                .hasValue("needs a reader");

        get(app.call(Methods.CLOSE_INDEX, new CloseIndexParams()));
        assertThat(analysis(session).stopWordsUnsupported().map(Message::fallback))
                .hasValue("needs an index opened with a reader");
        assertThat(changes).noneMatch(SessionChanged::closed);
        assertThat(get(app.call(AppMethods.CLOSE_SESSION, new SessionParams(session)))
                        .closed())
                .isTrue();
        assertThat(failure(app.call(AppMethods.GET_ANALYSIS_SCREEN, new SessionParams(session))))
                .isEqualTo(ErrorCode.SESSION_NOT_FOUND);
    }

    @Test
    void anIndexThatCantFindAutoStopWordsSaysSo() throws Exception {
        open(OpenMode.READER, EnumSet.complementOf(EnumSet.of(Feature.AUTO_STOP_WORDS)));
        long session = startAnalysis().session();

        assertThat(analysis(session).stopWordsUnsupported().map(Message::fallback))
                .hasValue("not for this index");
        assertThat(failure(app.call(
                        AppMethods.START_ANALYSIS_STOP_WORDS,
                        new AnalysisStopWordsParams(session, List.of(), OptionalInt.of(3), OptionalDouble.empty()))))
                .isEqualTo(ErrorCode.NOT_SUPPORTED);
    }

    @Test
    void theAnalyzerTriedIsTheSearchScreens() throws Exception {
        open(OpenMode.READER, Feature.all());
        long search = get(app.call(AppMethods.START_SEARCH_SCREEN, new StartSearchScreenParams()))
                .session();
        long session = startAnalysis().session();
        get(app.call(AppMethods.SUBMIT_ANALYSIS, new AnalysisSubmitParams(session, "red")));
        settle();
        changes.clear();

        get(app.call(AppMethods.TRY_ANALYSIS_ANALYZER, new AnalysisAnalyzerParams(session, english())));

        assertThat(analysis(session).analyzerText().stream().map(Message::fallback))
                .containsExactly("EnglishAnalyzer");
        assertThat(nextChange().session()).as("the search screen's").isIn(search, session);
        SearchView searchView = get(app.call(AppMethods.GET_SEARCH_SCREEN, new SessionParams(search)));
        assertThat(searchView.settings().analyzer().stream().map(Message::fallback))
                .containsExactly("EnglishAnalyzer");
        SearchView another = get(app.call(AppMethods.START_SEARCH_SCREEN, new StartSearchScreenParams()));
        assertThat(another.settings().analyzer().stream().map(Message::fallback))
                .as("a new one starts with it")
                .containsExactly("EnglishAnalyzer");
    }

    @Test
    void autoStopWordsGoWithAnotherIndexAndStayWithAReopen() throws Exception {
        open(OpenMode.READER, Feature.all());
        long session = startAnalysis().session();
        get(app.call(AppMethods.SUBMIT_ANALYSIS, new AnalysisSubmitParams(session, "red")));
        AutoStopWords found = new AutoStopWords(3, List.of(new FieldStopWords("body", List.of("red"))));
        server.answer(Methods.START_AUTO_STOP_WORDS, _ -> new JobStarted(4));
        server.answer(Methods.GET_AUTO_STOP_WORDS, _ -> new GetAutoStopWordsResult(9, Optional.of(found)));

        get(app.call(
                AppMethods.START_ANALYSIS_STOP_WORDS,
                new AnalysisStopWordsParams(session, List.of("body"), OptionalInt.of(3), OptionalDouble.empty())));
        AnalysisView done =
                awaitAnalysis(session, view -> view.stopWords().found().isPresent());
        assertThat(done.stopWordsText().map(Message::fallback)).hasValue("1 auto stop word in 1 field");

        server.answer(Methods.REOPEN_INDEX, _ -> reopened(true));
        get(app.call(Methods.REOPEN_INDEX, new ReopenIndexParams()));
        assertThat(analysis(session).stopWordsText().map(Message::fallback))
                .hasValueSatisfying(text -> assertThat(text).endsWith("(from before the reopen)"));

        open(OpenMode.READER, Feature.all());
        assertThat(analysis(session).stopWords().found()).isEmpty();
    }

    private AnalysisView awaitAnalysis(long session, java.util.function.Predicate<AnalysisView> wanted)
            throws Exception {
        for (int i = 0; i < 200; i++) {
            AnalysisView view = analysis(session);
            if (wanted.test(view)) {
                return view;
            }
            Thread.sleep(10);
        }
        throw new AssertionError("The analysis screen never got there: " + analysis(session));
    }

    @Test
    void jarsAddedFetchTheComponentsAgain() throws Exception {
        long session = startAnalysis().session();
        analysis(session);
        server.clear();
        server.answer(
                Methods.ADD_JARS,
                _ -> new AddJarsResult(
                        List.of("/x.jar"),
                        List.of(),
                        new JarComponents(
                                List.of(), List.of(), List.of(), List.of(), List.of(), List.of(), List.of(),
                                List.of())));

        get(app.call(Methods.ADD_JARS, new AddJarsParams(List.of("/x.jar"))));
        settle();

        assertThat(server.names()).containsExactly("addJars", "getAnalysisComponents");
    }

    @Test
    void theCommitsScreenNeedsAnIndexButNoReader() throws Exception {
        server.answer(Methods.GET_COMMITS, _ -> new GetCommitsResult(List.of(), List.of()));
        assertThat(failure(app.call(AppMethods.START_COMMITS_SCREEN, new StartCommitsParams())))
                .isEqualTo(ErrorCode.NO_INDEX_OPEN);
        open(OpenMode.DIRECTORY_ONLY, Set.of(Feature.COMMITS));

        CommitsView view = get(app.call(AppMethods.START_COMMITS_SCREEN, new StartCommitsParams()));

        assertThat(view.indexes()).containsExactly("a");
        assertThat(view.readerOpen()).isFalse();
        assertThat(server.calls(Methods.GET_INDEX_STATS)).isEmpty();
        assertThat(server.calls(Methods.GET_COMMITS)).hasSize(1);
        assertThat(failure(app.call(AppMethods.SELECT_COMMITS_INDEX, new CommitsRowParams(view.session(), 1))))
                .isEqualTo(ErrorCode.INVALID_PARAMS);
    }

    @Test
    void aReopenWithoutAReaderReadsTheCommitsAgainAndAnOpenEndsTheSession() throws Exception {
        server.answer(Methods.GET_COMMITS, _ -> new GetCommitsResult(List.of(), List.of()));
        open(OpenMode.DIRECTORY_ONLY, Set.of(Feature.COMMITS));
        long session = get(app.call(AppMethods.START_COMMITS_SCREEN, new StartCommitsParams()))
                .session();
        settle();
        server.answer(Methods.REOPEN_INDEX, _ -> reopened(true, OpenMode.DIRECTORY_ONLY));

        get(app.call(Methods.REOPEN_INDEX, new ReopenIndexParams()));
        settle();

        assertThat(server.calls(Methods.GET_COMMITS)).hasSize(2);
        assertThat(server.calls(Methods.GET_INDEX_STATS)).isEmpty();
        assertThat(get(app.call(AppMethods.GET_COMMITS_SCREEN, new SessionParams(session)))
                        .readerOpen())
                .isFalse();
        changes.clear();
        open(OpenMode.READER, Feature.all());
        assertThat(nextChange().closed()).isTrue();
        assertThat(failure(app.call(AppMethods.GET_COMMITS_SCREEN, new SessionParams(session))))
                .isEqualTo(ErrorCode.SESSION_NOT_FOUND);
    }

    @Test
    void withAReaderTheCommitsScreenTakesTheReadersSegments() throws Exception {
        server.answer(Methods.GET_COMMITS, _ -> new GetCommitsResult(List.of(), List.of()));
        open(OpenMode.READER, Feature.all());

        CommitsView view = get(app.call(AppMethods.START_COMMITS_SCREEN, new StartCommitsParams()));

        assertThat(view.readerOpen()).isTrue();
        assertThat(server.calls(Methods.GET_INDEX_STATS)).hasSize(1);
    }

    private static final GetCheckTargetsResult CHECK_TARGETS = new GetCheckTargetsResult(
            List.of(new CheckTargetIndex("/data/a", false, Optional.of("segments_2"), List.of(), Optional.empty())));

    private CheckView awaitCheck(long session, java.util.function.Predicate<CheckView> wanted) throws Exception {
        for (int i = 0; i < 100; i++) {
            CheckView view = get(app.call(AppMethods.GET_CHECK_SCREEN, new SessionParams(session)));
            if (wanted.test(view)) {
                return view;
            }
            Thread.sleep(20);
        }
        throw new AssertionError("The check screen's view never came");
    }

    @Test
    void theCheckScreenNeedsAnIndexButNoReaderAndAWindowInRange() throws Exception {
        server.answer(Methods.GET_CHECK_TARGETS, _ -> CHECK_TARGETS);
        assertThat(failure(app.call(AppMethods.START_CHECK_SCREEN, new StartCheckScreenParams())))
                .isEqualTo(ErrorCode.NO_INDEX_OPEN);
        open(OpenMode.DIRECTORY_ONLY, Set.of(Feature.COMMITS, Feature.CHECK_LEVELS));
        assertThat(failure(app.call(AppMethods.START_CHECK_SCREEN, new StartCheckScreenParams(0))))
                .isEqualTo(ErrorCode.INVALID_PARAMS);

        long session = get(app.call(AppMethods.START_CHECK_SCREEN, new StartCheckScreenParams()))
                .session();

        CheckView listed = awaitCheck(session, view -> view.listing() == CheckListing.LOADED);
        assertThat(listed.indexes().getFirst().name()).isEqualTo("a");
        assertThat(listed.levels()).hasSize(3);
        assertThat(listed.threadChoices()).as("without CHECK_THREADS").isEmpty();
        assertThat(server.calls(Methods.GET_INDEX_STATS)).isEmpty();
        assertThat(get(app.call(AppMethods.SET_CHECK_LEVEL, new CheckLevelParams(session, 2)))
                        .level())
                .isEqualTo(2);
        assertThat(get(app.call(AppMethods.TOGGLE_CHECK, new CheckToggleParams(session, 0, (String) null)))
                        .marked())
                .isTrue();
        assertThat(failure(app.call(AppMethods.TOGGLE_CHECK, new CheckToggleParams(session, 1, (String) null))))
                .isEqualTo(ErrorCode.INVALID_PARAMS);
    }

    @Test
    void aReopenStopsTheCheckAndListsAgainAndAnOpenEndsTheSession() throws Exception {
        server.answer(Methods.GET_CHECK_TARGETS, _ -> CHECK_TARGETS);
        server.unanswered(Methods.START_CHECK_INDEX);
        open(OpenMode.DIRECTORY_ONLY, Set.of(Feature.COMMITS));
        long session = get(app.call(AppMethods.START_CHECK_SCREEN, new StartCheckScreenParams()))
                .session();
        awaitCheck(session, view -> view.listing() == CheckListing.LOADED);
        assertThat(get(app.call(AppMethods.RUN_CHECK, new SessionParams(session)))
                        .check())
                .isEqualTo(CheckState.RUNNING);
        server.answer(Methods.REOPEN_INDEX, _ -> reopened(true, OpenMode.DIRECTORY_ONLY));

        get(app.call(Methods.REOPEN_INDEX, new ReopenIndexParams()));

        CheckView stopped = awaitCheck(session, view -> view.check() == CheckState.STOPPED);
        assertThat(stopped.status().fallback()).isEqualTo("Stopped: the index was reopened.");
        awaitCheck(session, view -> view.listing() == CheckListing.LOADED);
        assertThat(server.calls(Methods.GET_CHECK_TARGETS)).hasSize(2);
        changes.clear();
        open(OpenMode.READER, Feature.all());
        assertThat(nextChange().closed()).isTrue();
        assertThat(failure(app.call(AppMethods.GET_CHECK_SCREEN, new SessionParams(session))))
                .isEqualTo(ErrorCode.SESSION_NOT_FOUND);
    }

    private static final ConvertTarget LUCENE10 = new ConvertTarget("lucene10", "10.6.0", 10);

    private void answerPlans() {
        server.answer(
                Methods.PLAN_CONVERT,
                params -> new PlanConvertResult(
                        List.of(LUCENE10),
                        params.runtime()
                                .map(_ -> new ConvertPlan(
                                        LUCENE10, 1, 2, 0, ConvertNorms.COPY, List.of(), List.of(), List.of()))));
    }

    private ConvertView awaitConvert(long session, java.util.function.Predicate<ConvertView> wanted) throws Exception {
        for (int i = 0; i < 100; i++) {
            ConvertView view = get(app.call(AppMethods.GET_CONVERT_WINDOW, new SessionParams(session)));
            if (wanted.test(view)) {
                return view;
            }
            Thread.sleep(20);
        }
        throw new AssertionError("The convert window's view never came");
    }

    @Test
    void theRuntimesWindowNeedsARuntimesFolderToWrite() throws Exception {
        assertThat(failure(app.call(
                        AppMethods.START_RUNTIMES_WINDOW,
                        new io.github.mfuerstenau.leia.protocol.app.runtimes.StartRuntimesWindowParams())))
                .isEqualTo(ErrorCode.CANNOT_INSTALL);
    }

    @Test
    void theConvertWindowNeedsAnIndexWithAReader() throws Exception {
        answerPlans();
        assertThat(failure(app.call(AppMethods.START_CONVERT_WINDOW, new StartConvertWindowParams())))
                .isEqualTo(ErrorCode.NO_INDEX_OPEN);
        open(OpenMode.DIRECTORY_ONLY, Set.of(Feature.COMMITS));
        assertThat(failure(app.call(AppMethods.START_CONVERT_WINDOW, new StartConvertWindowParams())))
                .isEqualTo(ErrorCode.NO_READER);
        open(OpenMode.READER, Feature.all());

        long session = get(app.call(AppMethods.START_CONVERT_WINDOW, new StartConvertWindowParams()))
                .session();

        ConvertView ready = awaitConvert(session, view -> view.startable());
        assertThat(ready.state()).isEqualTo(ConvertWindowState.FORM);
        assertThat(ready.folder()).isEqualTo("/data-lucene10");
        assertThat(failure(app.call(AppMethods.GET_OVERVIEW, new SessionParams(session))))
                .as("another screen's session")
                .isEqualTo(ErrorCode.SESSION_NOT_FOUND);
    }

    @Test
    void aReopenStopsTheCopyAndClosingTheWindowEndsItsSession() throws Exception {
        answerPlans();
        server.answer(Methods.START_CONVERT, _ -> new JobStarted(9));
        server.unanswered(Methods.GET_CONVERT);
        open(OpenMode.READER, Feature.all());
        long session = get(app.call(AppMethods.START_CONVERT_WINDOW, new StartConvertWindowParams()))
                .session();
        awaitConvert(session, view -> view.startable());
        get(app.call(AppMethods.WRITE_CONVERT_COPY, new ConvertWriteParams(session, "/copies/x")));
        awaitConvert(session, view -> view.state() == ConvertWindowState.RUNNING);
        server.answer(Methods.REOPEN_INDEX, _ -> reopened(true));

        get(app.call(Methods.REOPEN_INDEX, new ReopenIndexParams()));

        ConvertView stopped = awaitConvert(session, view -> view.state() == ConvertWindowState.STOPPED);
        assertThat(stopped.stoppedText()).isPresent();
        assertThat(get(app.call(AppMethods.CLOSE_SESSION, new SessionParams(session)))
                        .closed())
                .isTrue();
        assertThat(failure(app.call(AppMethods.GET_CONVERT_WINDOW, new SessionParams(session))))
                .isEqualTo(ErrorCode.SESSION_NOT_FOUND);
    }

    /** The open window's view once its own work changed it, after the other sessions' notifications. */
    private OpenView awaitOpen(long session) throws Exception {
        while (nextChange().session() != session) {
            // Another session's, such as the end of those of the index the open replaced.
        }
        return get(app.call(AppMethods.GET_OPEN_WINDOW, new SessionParams(session)));
    }

    @Test
    void theOpenWindowOpensThroughTheClientAndOutlivesItsOpen() throws Exception {
        long overview = start().session();
        OpenView first = get(app.call(AppMethods.START_OPEN_WINDOW, new StartOpenWindowParams()));
        assertThat(first.path()).as("the open index's").isEqualTo("/data");
        assertThat(first.directory()).isEqualTo(DirectoryImpl.FS);

        get(app.call(AppMethods.OPEN_INDEX_PATH, new OpenPathParams(first.session(), "/data")));
        OpenView opened = awaitOpen(first.session());

        assertThat(opened.state()).isEqualTo(OpenWindowState.OPENED);
        assertThat(opened.opened()).hasValue(opened(OpenMode.READER, Feature.all()));
        assertThat(get(app.call(AppMethods.GET_HISTORY, new GetHistoryParams())).paths())
                .containsExactly("/data");
        assertThat(failure(app.call(AppMethods.GET_OVERVIEW, new SessionParams(overview))))
                .as("a session of the index the open replaced")
                .isEqualTo(ErrorCode.SESSION_NOT_FOUND);
        // The open index is the new one: its sessions start.
        get(app.call(AppMethods.START_OVERVIEW, new StartOverviewParams()));

        open(OpenMode.READER, Feature.all());
        assertThat(get(app.call(AppMethods.GET_OPEN_WINDOW, new SessionParams(first.session()))))
                .isEqualTo(opened);
        assertThat(get(app.call(AppMethods.CLOSE_SESSION, new SessionParams(first.session())))
                        .closed())
                .isTrue();
    }

    @Test
    void theNextOpenWindowStartsFromTheFailedPathAndTheDirectoryChosen() throws Exception {
        server.unanswered(Methods.OPEN_INDEX);
        long session = get(app.call(AppMethods.START_OPEN_WINDOW, new StartOpenWindowParams()))
                .session();
        get(app.call(
                AppMethods.SET_OPEN_OPTIONS,
                new OpenOptionsParams(session, Optional.of(DirectoryImpl.MMAP), Optional.empty())));
        get(app.call(AppMethods.OPEN_INDEX_PATH, new OpenPathParams(session, "/bad")));
        server.last(Methods.OPEN_INDEX).fail(new RpcException(ErrorCode.NOT_AN_INDEX, "not an index"));
        assertThat(awaitOpen(session).error()).isPresent();
        get(app.call(AppMethods.CLOSE_SESSION, new SessionParams(session)));

        OpenView next = get(app.call(AppMethods.START_OPEN_WINDOW, new StartOpenWindowParams()));

        assertThat(next.path()).isEqualTo("/bad");
        assertThat(next.directory()).isEqualTo(DirectoryImpl.MMAP);
        assertThat(next.error()).as("a new window").isEmpty();
        get(app.call(AppMethods.CLOSE_SESSION, new SessionParams(next.session())));
        // Taken once, and kept only while the window shows why it failed.
        assertThat(get(app.call(AppMethods.START_OPEN_WINDOW, new StartOpenWindowParams()))
                        .path())
                .isEmpty();
        assertThat(get(app.call(
                                AppMethods.START_OPEN_WINDOW,
                                StartOpenWindowParams.of("/given", OpenMode.DIRECTORY_ONLY)))
                        .mode())
                .isEqualTo(OpenMode.DIRECTORY_ONLY);
    }
}
