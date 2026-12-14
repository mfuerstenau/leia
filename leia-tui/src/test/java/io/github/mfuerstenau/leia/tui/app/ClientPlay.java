package io.github.mfuerstenau.leia.tui.app;

import io.github.mfuerstenau.leia.client.analysis.AnalysisModel;
import io.github.mfuerstenau.leia.client.analysis.AnalysisSession;
import io.github.mfuerstenau.leia.client.analysis.SharedAnalysis;
import io.github.mfuerstenau.leia.client.check.CheckSession;
import io.github.mfuerstenau.leia.client.commits.CommitsSession;
import io.github.mfuerstenau.leia.client.documents.DocumentsSession;
import io.github.mfuerstenau.leia.client.export.DocumentExporter;
import io.github.mfuerstenau.leia.client.export.ExportModel;
import io.github.mfuerstenau.leia.client.export.ExportSession;
import io.github.mfuerstenau.leia.client.history.History;
import io.github.mfuerstenau.leia.client.log.LogBuffer;
import io.github.mfuerstenau.leia.client.log.LogModel;
import io.github.mfuerstenau.leia.client.log.LogSession;
import io.github.mfuerstenau.leia.client.open.OpenModel;
import io.github.mfuerstenau.leia.client.open.OpenSession;
import io.github.mfuerstenau.leia.client.overview.OverviewSession;
import io.github.mfuerstenau.leia.client.search.SearchSession;
import io.github.mfuerstenau.leia.client.session.ManualScheduler;
import io.github.mfuerstenau.leia.client.session.ScriptedBackend;
import io.github.mfuerstenau.leia.client.terms.TermsSession;
import io.github.mfuerstenau.leia.client.values.IndexFormat;
import io.github.mfuerstenau.leia.protocol.Methods;
import io.github.mfuerstenau.leia.protocol.NotificationSink;
import io.github.mfuerstenau.leia.protocol.RpcException;
import io.github.mfuerstenau.leia.protocol.RpcNotification;
import io.github.mfuerstenau.leia.protocol.app.analysis.AnalysisView;
import io.github.mfuerstenau.leia.protocol.app.check.CheckView;
import io.github.mfuerstenau.leia.protocol.app.commits.CommitsView;
import io.github.mfuerstenau.leia.protocol.app.documents.DocumentsView;
import io.github.mfuerstenau.leia.protocol.app.export.ExportView;
import io.github.mfuerstenau.leia.protocol.app.i18n.Message;
import io.github.mfuerstenau.leia.protocol.app.open.OpenView;
import io.github.mfuerstenau.leia.protocol.app.overview.OverviewView;
import io.github.mfuerstenau.leia.protocol.app.search.SearchView;
import io.github.mfuerstenau.leia.protocol.app.session.SessionChanged;
import io.github.mfuerstenau.leia.protocol.app.terms.TermsView;
import io.github.mfuerstenau.leia.protocol.commits.GetCommitParams;
import io.github.mfuerstenau.leia.protocol.commits.GetCommitResult;
import io.github.mfuerstenau.leia.protocol.commits.GetCommitsParams;
import io.github.mfuerstenau.leia.protocol.commits.GetCommitsResult;
import io.github.mfuerstenau.leia.protocol.document.BytesValue;
import io.github.mfuerstenau.leia.protocol.document.DocumentField;
import io.github.mfuerstenau.leia.protocol.document.GetDocumentParams;
import io.github.mfuerstenau.leia.protocol.document.GetDocumentResult;
import io.github.mfuerstenau.leia.protocol.document.GetStoredFieldsScanResult;
import io.github.mfuerstenau.leia.protocol.document.StoredFields;
import io.github.mfuerstenau.leia.protocol.document.StoredType;
import io.github.mfuerstenau.leia.protocol.document.StoredValue;
import io.github.mfuerstenau.leia.protocol.docvalues.DocValueEntry;
import io.github.mfuerstenau.leia.protocol.docvalues.GetDocValuesParams;
import io.github.mfuerstenau.leia.protocol.docvalues.GetDocValuesResult;
import io.github.mfuerstenau.leia.protocol.index.DocValuesType;
import io.github.mfuerstenau.leia.protocol.index.Feature;
import io.github.mfuerstenau.leia.protocol.index.GetIndexStatsResult;
import io.github.mfuerstenau.leia.protocol.index.GetSchemaDifferencesResult;
import io.github.mfuerstenau.leia.protocol.index.OpenIndexResult;
import io.github.mfuerstenau.leia.protocol.index.SkippedIndex;
import io.github.mfuerstenau.leia.protocol.job.CancelJobResult;
import io.github.mfuerstenau.leia.protocol.job.JobParams;
import io.github.mfuerstenau.leia.protocol.job.JobStarted;
import io.github.mfuerstenau.leia.protocol.terms.FieldTerms;
import io.github.mfuerstenau.leia.protocol.terms.GetFieldTermScanResult;
import io.github.mfuerstenau.leia.protocol.terms.GetPositionsResult;
import io.github.mfuerstenau.leia.protocol.terms.GetPostingsResult;
import io.github.mfuerstenau.leia.protocol.terms.GetTermsParams;
import io.github.mfuerstenau.leia.protocol.terms.GetTermsResult;
import io.github.mfuerstenau.leia.protocol.terms.Posting;
import io.github.mfuerstenau.leia.protocol.terms.TermEntry;
import io.github.mfuerstenau.leia.tui.analysis.Analysis;
import io.github.mfuerstenau.leia.tui.check.Check;
import io.github.mfuerstenau.leia.tui.commits.Commits;
import io.github.mfuerstenau.leia.tui.log.LogWindow;
import io.github.mfuerstenau.leia.tui.prompt.ExportPrompt;
import io.github.mfuerstenau.leia.tui.prompt.PathPrompt;
import io.github.mfuerstenau.leia.tui.search.Search;
import io.github.mfuerstenau.leia.tui.terms.Terms;
import java.nio.file.Path;
import java.time.Duration;
import java.time.ZoneOffset;
import java.util.ArrayDeque;
import java.util.Deque;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.OptionalInt;
import java.util.OptionalLong;
import java.util.Set;
import java.util.function.IntFunction;
import java.util.logging.Level;
import org.jspecify.annotations.Nullable;

/**
 * The client's part for the app's tests (ADR 0140): a real {@link OverviewSession}, {@link
 * TermsSession}, {@link DocumentsSession} and {@link SearchSession} over a scripted server, and, once
 * {@link #startAnalysis} started it, an {@link AnalysisSession}, with the client's analysis that the
 * search screen analyzes with (ADR 0144), on the test's thread, which perform the app's actions of
 * their screens as {@code Session} does, the queued ones first, and answer the app; the test plays the
 * server's jobs. The server answers {@code getTerms} with the terms {@link #terms} gave the field, from
 * the one asked for on, {@code getPostings} with {@link #postings}, {@code getPositions} with none,
 * and {@code getDocument} with {@link #document}, or what {@link #documents} gave, unless {@link
 * #pendingDocuments} leaves it to the test.
 */
final class ClientPlay {

    final ScriptedBackend server = new ScriptedBackend();
    final ManualScheduler scheduler = new ManualScheduler();

    final App app;
    private final Deque<SessionChanged> changes = new ArrayDeque<>();
    private @Nullable OverviewSession session;
    private @Nullable TermsSession termsSession;
    private @Nullable DocumentsSession documentsSession;
    private @Nullable SearchSession searchSession;
    private @Nullable AnalysisSession analysisSession;
    private @Nullable CommitsSession commitsSession;

    /** The check screen's session, once the app started it (ADR 0146). */
    private @Nullable CheckSession checkSession;

    /** The open path and its features, which the check screen's session starts with. */
    private String openPath = "";

    private Set<Feature> openFeatures = Set.of();

    /** The statistics of the open index, which an export window's session starts with (ADR 0149). */
    private @Nullable GetIndexStatsResult openStats;

    /** The export window's session, once the app started it (ADR 0149). */
    private @Nullable ExportSession exportSession;

    /** What an export's relative path is resolved against, and its words relative to; null for none. */
    private @Nullable Path cwd;

    /** The recent paths, which the open windows browse and add to (ADR 0150). */
    private final History history = History.inMemory();

    /** The {@code Directory} the next open window starts with, as {@code Sessions} keeps it. */
    private io.github.mfuerstenau.leia.protocol.index.DirectoryImpl directory =
            io.github.mfuerstenau.leia.protocol.index.DirectoryImpl.FS;

    /** The path of the open window closed last while it showed why it failed, as {@code Sessions} keeps it. */
    private @Nullable String failedPath;

    /** The open window's session, once the app started it (ADR 0150). */
    private @Nullable OpenSession openSession;

    /** What {@code ~} stands for in an open window's path; null for none. */
    private @Nullable Path home;

    /** The records the log windows show (ADR 0151). */
    private LogBuffer logBuffer = LogBuffer.detached();

    /** The level the next log window shows from, as {@code Sessions} keeps it; null for the level logged at. */
    private @Nullable Level logLevel;

    /** The log window's session, once the app started it (ADR 0151). */
    private @Nullable LogSession logSession;

    /** The client's analysis, as {@code Sessions} holds it (ADR 0144 §3). */
    private final SharedAnalysis analysis = new SharedAnalysis((settings, source) -> {
        if (searchSession != null) {
            searchSession.analysisChanged(settings);
        }
        if (analysisSession != null && !analysisSession.isSource(source)) {
            analysisSession.analysisChanged();
        }
    });

    /** The indexed fields of the open index, and why it can't find auto stop words, as {@code Sessions} tells the analysis screen. */
    private List<String> indexedFields = List.of();

    private @Nullable Message unsupported = AnalysisModel.NO_INDEX;

    private final NotificationSink sink = new NotificationSink() {
        @Override
        public <P> void notify(RpcNotification<P> notification, P params) {
            changes.add((SessionChanged) params);
        }
    };
    private long nextSession = 1;
    private long nextJob = 1;

    /** The terms of each field, which {@code getTerms} answers. */
    private final Map<String, List<String>> fieldTerms = new HashMap<>();

    private final Map<String, List<String>> fieldDocValues = new HashMap<>();

    /** What {@code getPostings} answers: documents 0 and 2. */
    private GetPostingsResult postings = new GetPostingsResult(
            2, 2, List.of(new Posting(0, false, null, null), new Posting(2, false, null, null)), OptionalInt.empty());

    /** An export's relative paths are resolved against {@code cwd}, as the client's working directory. */
    ClientPlay withCwd(Path cwd) {
        this.cwd = cwd;
        return this;
    }

    /** The recent paths, which the open windows browse and add to. */
    History history() {
        return history;
    }

    /** The {@code Directory} the open windows start with, as {@code --directory} sets it. */
    ClientPlay withDirectory(io.github.mfuerstenau.leia.protocol.index.DirectoryImpl directory) {
        this.directory = directory;
        return this;
    }

    /** The records the log windows show. */
    ClientPlay withLog(LogBuffer buffer) {
        this.logBuffer = buffer;
        return this;
    }

    /** The log window's session, once the app started it; null without one. */
    @Nullable
    LogSession logSession() {
        return logSession;
    }

    /** What {@code ~} stands for in an open window's path. */
    ClientPlay withHome(Path home) {
        this.home = home;
        return this;
    }

    /** The open window's session, once the app started it. */
    OpenSession openSession() {
        if (openSession == null) {
            throw new IllegalStateException("No open window");
        }
        return openSession;
    }

    /** The export window's session, once the app started it. */
    ExportSession exportSession() {
        if (exportSession == null) {
            throw new IllegalStateException("No export window");
        }
        return exportSession;
    }

    ClientPlay(App app) {
        this.app = app;
        server.answer(Methods.CANCEL_JOB, _ -> new CancelJobResult(true));
        server.answer(Methods.GET_TERMS, this::termsPage);
        server.answer(Methods.GET_DOC_VALUES, this::docValuesPage);
        server.answer(Methods.GET_POSTINGS, _ -> postings);
        server.answer(Methods.GET_POSITIONS, _ -> new GetPositionsResult(List.of()));
        documents(ClientPlay::document);
    }

    /** Document {@code docId}, as {@code getDocument} answers unless told otherwise: {@code doc-<docId>} stored in {@code id}. */
    static GetDocumentResult document(int docId) {
        return new GetDocumentResult(
                docId,
                false,
                List.of(new DocumentField(
                        "id",
                        OptionalLong.empty(),
                        List.of(new StoredValue(StoredType.STRING, "doc-" + docId, false)),
                        Optional.empty(),
                        false,
                        Optional.empty())));
    }

    /** {@code getDocument} answers nothing from now on: the test completes each call. */
    ClientPlay pendingDocuments() {
        server.unanswered(Methods.GET_DOCUMENT);
        return this;
    }

    /** The documents fetched so far, in order. */
    List<Integer> fetched() {
        return server.calls(Methods.GET_DOCUMENT).stream()
                .map(call -> ((GetDocumentParams) call.params()).docId())
                .toList();
    }

    /** The document fetched last. */
    int lastFetched() {
        return fetched().getLast();
    }

    /** The job that the last call of {@code start} starts, and its first poll is sent. */
    long jobStarted(io.github.mfuerstenau.leia.protocol.RpcMethod<?, JobStarted> start) {
        long job = nextJob++;
        pending(start).complete(new JobStarted(job));
        scheduler.advance(10);
        deliver();
        return job;
    }

    /** The call of {@code method} under way, the poll of a job among them, answers {@code result}. */
    Optional<Action> answered(io.github.mfuerstenau.leia.protocol.RpcMethod<?, ?> method, Object result) {
        pending(method).complete(result);
        return deliver();
    }

    /** What {@code getDocument} answers from now on, for each document. */
    ClientPlay documents(IntFunction<GetDocumentResult> documents) {
        server.answer(Methods.GET_DOCUMENT, (GetDocumentParams params) -> documents.apply(params.docId()));
        return this;
    }

    /** {@code field}'s terms, which {@code getTerms} answers from now on. */
    ClientPlay terms(String field, String... terms) {
        fieldTerms.put(field, List.of(terms));
        return this;
    }

    /** {@code field}'s sorted doc values, which {@code getDocValues} answers from now on (ADR 0167). */
    ClientPlay docValues(String field, String... values) {
        fieldDocValues.put(field, List.of(values));
        return this;
    }

    private GetDocValuesResult docValuesPage(GetDocValuesParams params) {
        String from = params.from().map(BytesValue::value).orElse("");
        return new GetDocValuesResult(
                DocValuesType.SORTED,
                fieldDocValues.getOrDefault(params.field(), List.of()).stream()
                        .filter(value -> value.compareTo(from) >= 0)
                        .map(value -> new DocValueEntry(new BytesValue(value, false), 1))
                        .toList(),
                Optional.empty(),
                0);
    }

    /** What {@code getPostings} answers from now on. */
    ClientPlay postings(GetPostingsResult result) {
        postings = result;
        return this;
    }

    private GetTermsResult termsPage(GetTermsParams params) {
        String from = params.from().map(BytesValue::value).orElse("");
        return new GetTermsResult(
                fieldTerms.getOrDefault(params.field(), List.of()).stream()
                        .filter(term -> term.compareTo(from) >= 0)
                        .map(term -> new TermEntry(term, false, 1, 1))
                        .toList(),
                Optional.empty());
    }

    /** The terms screen's session, once an index is open. */
    TermsSession termsSession() {
        if (termsSession == null) {
            throw new IllegalStateException("No index is open");
        }
        return termsSession;
    }

    /** The documents screen's session, once an index is open. */
    DocumentsSession documentsSession() {
        if (documentsSession == null) {
            throw new IllegalStateException("No index is open");
        }
        return documentsSession;
    }

    /** The overview's session, once an index is open. */
    OverviewSession session() {
        if (session == null) {
            throw new IllegalStateException("No index is open");
        }
        return session;
    }

    /**
     * Starts the analysis screen's session, as {@code Tui.run} does once (ADR 0144); its components'
     * call waits for the test.
     */
    Optional<Action> startAnalysis() {
        AnalysisSession started = new AnalysisSession(
                nextSession++,
                server,
                Runnable::run,
                scheduler,
                sink,
                analysis,
                indexedFields,
                unsupported,
                Analysis.WINDOW);
        analysisSession = started;
        return perform(app.analysisStarted(started.start()));
    }

    /** The analysis screen's session, once {@link #startAnalysis} started it. */
    AnalysisSession analysisSession() {
        if (analysisSession == null) {
            throw new IllegalStateException("No analysis screen");
        }
        return analysisSession;
    }

    /** Tells the analysis screen of the index now open, as {@code Sessions} does (ADR 0144 §2). */
    private void indexChanged(GetIndexStatsResult stats, Set<Feature> features, boolean reopen) {
        analysis.indexChanged(reopen);
        indexedFields = AnalysisSession.indexedFields(stats);
        unsupported = features.contains(Feature.AUTO_STOP_WORDS) ? null : AnalysisModel.unsupported("this-index");
        if (analysisSession != null) {
            analysisSession.indexChanged(indexedFields, unsupported);
        }
    }

    /** Opens an index of these statistics, as {@code Session} does: its overview's session first. */
    Optional<Action> open(GetIndexStatsResult stats) {
        return open(stats, List.of(), Feature.all(), "");
    }

    /** As {@link #open(GetIndexStatsResult)}, with the skipped index directories, the features and the runtime. */
    Optional<Action> open(
            GetIndexStatsResult stats, List<SkippedIndex> skipped, Set<Feature> features, String luceneRuntime) {
        if (session != null) {
            session.ended();
        }
        if (termsSession != null) {
            termsSession.ended();
        }
        if (documentsSession != null) {
            documentsSession.ended();
        }
        if (searchSession != null) {
            searchSession.ended();
        }
        endCommits();
        endCheck(stats.path(), features);
        if (exportSession != null) {
            exportSession.ended();
            exportSession = null;
        }
        openStats = stats;
        indexChanged(stats, features, false);
        OverviewSession started = new OverviewSession(
                nextSession++,
                server,
                Runnable::run,
                scheduler,
                sink,
                stats,
                skipped,
                app.overviewTopN(),
                features.contains(Feature.SCHEMA_DIFFERENCES));
        session = started;
        started.start();
        termsSession = new TermsSession(
                nextSession++, server, Runnable::run, scheduler, sink, stats.fields(), features, Terms.WINDOW, null);
        documentsSession = new DocumentsSession(nextSession++, server, Runnable::run, scheduler, sink, stats, features);
        OverviewView view = started.view();
        TermsView terms = termsSession.start();
        DocumentsView documents = documentsSession.start(null);
        searchSession = new SearchSession(
                        nextSession++, server, Runnable::run, scheduler, sink, stats, features, Search.WINDOW)
                .analyzing(analysis.settings());
        SearchView search = searchSession.start();
        commitsSession = new CommitsSession(nextSession++, server, Runnable::run, sink, indexNames(stats), stats);
        CommitsView commits = commitsSession.start();
        Optional<Action> next = app.opened(view, features, luceneRuntime, null);
        app.termsStarted(terms);
        Optional<Action> committed = app.commitsLink.started(commits);
        Optional<Action> searched = app.searchLink.started(search);
        Optional<Action> others = searched.or(() -> committed).or(() -> next);
        return perform(app.documentsLink.started(documents).or(() -> others));
    }

    /** The index directories of {@code stats}, as the commits screen shows them: below the opened path. */
    private static List<String> indexNames(GetIndexStatsResult stats) {
        return stats.indexes().isEmpty()
                ? List.of(".")
                : stats.indexes().stream()
                        .map(index -> IndexFormat.relative(stats.path(), index.path()))
                        .toList();
    }

    /** The processors of the JVM that checks, as the check screen's session is told. */
    static final int PROCESSORS = 4;

    /** Ends the check screen's session of the index before, as {@code Sessions} does, and keeps what the next one starts with. */
    private void endCheck(String path, Set<Feature> features) {
        if (checkSession != null) {
            checkSession.ended();
            checkSession = null;
        }
        openPath = path;
        openFeatures = features;
    }

    /** The check screen's session, once the app started it. */
    CheckSession checkSession() {
        if (checkSession == null) {
            throw new IllegalStateException("No check screen's session");
        }
        return checkSession;
    }

    /** Ends the commits screen's session of the index before, as {@code Sessions} does. */
    private void endCommits() {
        if (commitsSession != null) {
            commitsSession.ended();
            commitsSession = null;
        }
    }

    /**
     * Opens an index without a reader, as {@code Session} does: only the commits screen's session
     * starts (ADR 0145).
     */
    Optional<Action> openWithoutReader(OpenIndexResult result) {
        if (session != null) {
            session.ended();
            session = null;
        }
        if (termsSession != null) {
            termsSession.ended();
            termsSession = null;
        }
        if (documentsSession != null) {
            documentsSession.ended();
            documentsSession = null;
        }
        if (searchSession != null) {
            searchSession.ended();
            searchSession = null;
        }
        endCommits();
        endCheck(result.path(), result.features());
        List<String> indexes = result.indexes().stream()
                .map(index -> IndexFormat.relative(result.path(), index.path()))
                .toList();
        commitsSession = new CommitsSession(nextSession++, server, Runnable::run, sink, indexes, null);
        CommitsView commits = commitsSession.start();
        Optional<Action> next = app.openedWithoutReader(result);
        return perform(app.commitsLink.started(commits).or(() -> next));
    }

    /** The commits screen's session, once an index is open. */
    CommitsSession commitsSession() {
        if (commitsSession == null) {
            throw new IllegalStateException("No index is open");
        }
        return commitsSession;
    }

    /** The commits of index directory {@code index}, which the commits screen's session asked for, are listed. */
    Optional<Action> commitsListed(int index, GetCommitsResult result) {
        server.pending(Methods.GET_COMMITS).stream()
                .filter(call -> call.params().equals(new GetCommitsParams(OptionalInt.of(index))))
                .reduce((first, second) -> second)
                .orElseThrow(() -> new AssertionError("No getCommits of " + index + " under way: " + server.names()))
                .complete(result);
        return deliver();
    }

    /** A commit of index directory {@code index}, which the commits screen's session asked for, is read whole. */
    Optional<Action> commitRead(int index, GetCommitResult result) {
        GetCommitParams params = new GetCommitParams(result.commit().generation(), OptionalInt.of(index));
        server.pending(Methods.GET_COMMIT).stream()
                .filter(call -> call.params().equals(params))
                .reduce((first, second) -> second)
                .orElseThrow(() -> new AssertionError("No " + params + " under way: " + server.names()))
                .complete(result);
        return deliver();
    }

    /** The commits of index directory {@code index} fail to be listed. */
    Optional<Action> commitsFailed(int index, String message) {
        server.pending(Methods.GET_COMMITS).stream()
                .filter(call -> call.params().equals(new GetCommitsParams(OptionalInt.of(index))))
                .reduce((first, second) -> second)
                .orElseThrow()
                .fail(new RpcException(io.github.mfuerstenau.leia.protocol.ErrorCode.INDEX_NOT_READABLE, message));
        return deliver();
    }

    /** Reopens the index with these statistics, as {@code Session} does after a reopen that changed it. */
    Optional<Action> reopen(GetIndexStatsResult stats, Set<Feature> features) {
        indexChanged(stats, features, true);
        session().reopened(stats);
        termsSession().reopened(stats);
        documentsSession().reopened(stats, features);
        if (searchSession != null) {
            searchSession.reopened(stats, features);
        }
        if (commitsSession != null) {
            commitsSession.reopened(stats);
        }
        if (checkSession != null) {
            checkSession.reopened(stats);
        }
        if (exportSession != null) {
            exportSession.reopened(stats, features);
        }
        openStats = stats;
        changes.removeIf(change -> change.session() == session().id());
        return perform(app.reopened(session().view(), features));
    }

    /** The app's action for {@code key}, performed as far as it is the overview's. */
    Optional<Action> key(dev.tamboui.tui.event.KeyEvent key) {
        return perform(app.handleKey(key));
    }

    /** {@code g} and {@code letter}: a jump of the go-to menu (ADR 0120), performed. */
    Optional<Action> goTo(char letter) {
        key(io.github.mfuerstenau.leia.tui.TestScreens.key('g'));
        return key(io.github.mfuerstenau.leia.tui.TestScreens.key(letter));
    }

    /**
     * Performs the actions of the screen sessions as {@code Session} does, what the app queued before
     * each, with the app's answers, and returns the first action that is no session's.
     */
    Optional<Action> perform(Optional<Action> action) {
        Deque<Action> work = new ArrayDeque<>(app.takeQueued());
        action.ifPresent(work::addLast);
        Optional<Action> other = Optional.empty();
        while (!work.isEmpty()) {
            Action next = work.removeFirst();
            Optional<Optional<Action>> answered = answer(next);
            if (answered.isEmpty()) {
                if (other.isEmpty()) {
                    other = Optional.of(next);
                }
                continue;
            }
            List<Action> queued = app.takeQueued();
            answered.get().ifPresent(work::addFirst);
            for (int i = queued.size() - 1; i >= 0; i--) {
                work.addFirst(queued.get(i));
            }
        }
        if (other.isPresent()) {
            return other;
        }
        return deliver();
    }

    /** The app's answer of an action of a screen session; empty if it isn't one. */
    private Optional<Optional<Action>> answer(Action action) {
        Optional<Optional<Action>> terms = answerTerms(action);
        if (terms.isPresent()) {
            return terms;
        }
        Optional<Optional<Action>> documents = answerDocuments(action);
        if (documents.isPresent()) {
            return documents;
        }
        Optional<Optional<Action>> search = answerSearch(action);
        if (search.isPresent()) {
            return search;
        }
        Optional<Optional<Action>> analyzed = answerAnalysis(action);
        if (analyzed.isPresent()) {
            return analyzed;
        }
        Optional<Optional<Action>> committed = answerCommits(action);
        if (committed.isPresent()) {
            return committed;
        }
        Optional<Optional<Action>> checked = answerCheck(action);
        if (checked.isPresent()) {
            return checked;
        }
        Optional<Optional<Action>> exported = answerExport(action);
        if (exported.isPresent()) {
            return exported;
        }
        Optional<Optional<Action>> opened = answerOpen(action);
        if (opened.isPresent()) {
            return opened;
        }
        Optional<Optional<Action>> logged = answerLog(action);
        if (logged.isPresent()) {
            return logged;
        }
        if (!(action instanceof Action.FetchOverview
                || action instanceof Action.SelectOverviewField
                || action instanceof Action.SelectOverviewTerm
                || action instanceof Action.ScanOverviewFields
                || action instanceof Action.ScanOverviewStoredFields
                || action instanceof Action.SetOverviewTopN
                || action instanceof Action.SortOverview
                || action instanceof Action.CancelOverview)) {
            return Optional.empty();
        }
        OverviewSession current = session();
        try {
            OverviewView view = switch (action) {
                case Action.FetchOverview _ -> null;
                case Action.SelectOverviewField select -> current.selectField(select.row());
                case Action.SelectOverviewTerm select -> current.selectTerm(select.row());
                case Action.ScanOverviewFields scan -> current.scanFields(scan.fields());
                case Action.ScanOverviewStoredFields _ -> current.scanStoredFields();
                case Action.SetOverviewTopN top -> current.setTopN(top.topN());
                case Action.SortOverview sort -> current.sort(sort.sort(), sort.descending());
                case Action.CancelOverview _ -> current.cancel();
                default -> throw new IllegalArgumentException("Not the overview's: " + action);
            };
            return Optional.of(
                    view == null ? app.overviewLink.fetched(current.view()) : app.overviewLink.answered(view));
        } catch (RpcException e) {
            app.overviewLink.failed(e.getMessage());
            return Optional.of(Optional.empty());
        }
    }

    /** The app's answer of an action of the terms screen's session; empty if it isn't one. */
    private Optional<Optional<Action>> answerTerms(Action action) {
        TermsSession terms = termsSession;
        if (terms == null) {
            return Optional.empty();
        }
        try {
            TermsView view = switch (action) {
                case Action.FetchTerms _ -> null;
                case Action.SelectTermsRow select -> terms.selectRow(select.column(), select.row());
                case Action.FocusTerms focus -> terms.focus(focus.column());
                case Action.OpenTermsRow _ -> terms.open();
                case Action.WalkBackTerms _ -> terms.walkBack();
                case Action.CountTermsDocValues _ -> terms.countDocValues();
                case Action.CompareTermsDocValues _ -> terms.compareDocValues();
                case Action.CancelTermsDocValues _ -> terms.cancelDocValues();
                case Action.NumberTermsDocValues number -> terms.number(number.number());
                case Action.SeekTerms seek -> terms.seek(seek.text());
                case Action.FilterTerms filter -> terms.filter(filter.filter(), filter.onlyFiltered());
                case Action.ShowTermsField show -> terms.show(show.field(), show.kind(), show.term());
                case Action.ShowTermsNode show -> terms.showNode(show.field(), show.docId());
                case Action.StepTermsPosting step -> terms.step(step.forward());
                case Action.MarkTerms mark -> terms.mark(mark.mark());
                case Action.RestoreTerms restore -> terms.restore(restore.mark());
                default -> null;
            };
            if (action instanceof Action.FetchTerms) {
                return Optional.of(app.termsLink.fetched(terms.view()));
            }
            return view == null ? Optional.empty() : Optional.of(app.termsLink.answered(view));
        } catch (RpcException e) {
            return Optional.of(app.termsLink.failed(e.getMessage()));
        }
    }

    /** The app's answer of an action of the documents screen's session; empty if it isn't one. */
    private Optional<Optional<Action>> answerDocuments(Action action) {
        DocumentsSession documents = documentsSession;
        if (documents == null) {
            return Optional.empty();
        }
        try {
            DocumentsView view = switch (action) {
                case Action.FetchDocuments _ -> documents.view();
                case Action.ShowDocument show -> documents.show(show.docId());
                case Action.StepDocument step -> documents.step(step.forward());
                case Action.StepDocumentsSegment step -> documents.stepSegment(step.forward());
                case Action.PinDocumentsSegment pin -> documents.pin(pin.pinned());
                case Action.ShowDocumentsSegment show -> documents.showSegment(show.index(), show.segment());
                case Action.SelectDocumentsRow select -> documents.selectRow(select.row());
                case Action.SeekDocumentsField seek -> documents.seek(seek.text());
                case Action.ArrangeDocuments arrange ->
                    documents.arrange(arrange.sort(), arrange.descending(), arrange.hideEmpty(), arrange.numbers());
                case Action.OpenDocumentsRow _ -> documents.openRow();
                case Action.RebuildDocumentsField _ -> documents.rebuild();
                case Action.CancelDocuments _ -> documents.cancel();
                case Action.FilterDocuments filter ->
                    documents.filter(filter.label(), filter.params(), filter.startDoc());
                case Action.ClearDocumentsFilter _ -> documents.clearFilter();
                case Action.ShowDocumentsHit show -> documents.showHit(show.hit());
                case Action.ShowDocumentsPoint show -> documents.showPoint(show.field(), show.docId());
                case Action.ShowDocumentsSearchHit show -> documents.showSearchHit(show.docId(), show.matches());
                case Action.ViewDocumentsMatches matches ->
                    documents.viewMatches(
                            matches.docId(),
                            matches.matches(),
                            matches.field(),
                            matches.index(),
                            matches.spans(),
                            matches.matchCount());
                case Action.MarkDocuments mark -> documents.mark(mark.mark());
                case Action.RestoreDocuments restore -> documents.restore(restore.mark());
                default -> null;
            };
            if (view == null) {
                return Optional.empty();
            }
            return Optional.of(
                    action instanceof Action.FetchDocuments
                            ? app.documentsLink.fetched(view)
                            : app.documentsLink.answered(view));
        } catch (RpcException e) {
            return Optional.of(app.documentsLink.failed(e.getMessage()));
        }
    }

    /** The app's answer of an action of the search screen's session; empty if it isn't one. */
    private Optional<Optional<Action>> answerSearch(Action action) {
        SearchSession search = searchSession;
        if (search == null) {
            return Optional.empty();
        }
        try {
            return switch (action) {
                case Action.FetchSearch _ -> Optional.of(app.searchLink.fetched(search.view()));
                case Action.SearchOp op -> Optional.of(app.searchLink.answered(searchOp(search, op.op())));
                default -> Optional.empty();
            };
        } catch (RpcException e) {
            return Optional.of(app.searchLink.failed(e.getMessage()));
        }
    }

    /** The app's answer of an action of the analysis screen's session; empty if it isn't one. */
    private Optional<Optional<Action>> answerAnalysis(Action action) {
        AnalysisSession session = analysisSession;
        if (session == null) {
            return Optional.empty();
        }
        try {
            return switch (action) {
                case Action.FetchAnalysis _ -> Optional.of(app.analysisLink.fetched(session.view()));
                case Action.AnalysisOp op -> Optional.of(app.analysisLink.answered(analysisOp(session, op.op())));
                default -> Optional.empty();
            };
        } catch (RpcException e) {
            return Optional.of(app.analysisLink.failed(e.getMessage()));
        }
    }

    /**
     * The app's answer of an action of the export window's session, its start among them, as {@code
     * Sessions} starts it; empty if it isn't one. The end of an export closes its session, and is
     * returned to the test.
     */
    private Optional<Optional<Action>> answerExport(Action action) {
        try {
            if (action instanceof Action.StartExportWindow start) {
                GetIndexStatsResult stats = java.util.Objects.requireNonNull(openStats);
                ExportModel model = start.params().field().isPresent()
                        ? ExportModel.terms(start.params().field().get(), null, cwd)
                        : ExportModel.document(
                                start.params().docId().getAsInt(),
                                stats.indexes().isEmpty()
                                        ? List.of(stats.path())
                                        : stats.indexes().stream()
                                                .map(index -> index.path())
                                                .toList(),
                                openFeatures.contains(Feature.RECONSTRUCT),
                                null,
                                cwd);
                exportSession = new ExportSession(
                        nextSession++,
                        server,
                        // A rebuild's next poll never comes during a test: each test answers the first.
                        new DocumentExporter(DocumentExporter.Calls.of(server), Duration.ofDays(1)),
                        Runnable::run,
                        scheduler,
                        sink,
                        model,
                        new ExportSession.Index(stats.path(), stats, openFeatures),
                        cwd);
                return Optional.of(app.exportLink.startAnswered(exportSession.start()));
            }
            ExportSession export = exportSession;
            if (export == null) {
                return Optional.empty();
            }
            return switch (action) {
                case Action.FetchExport _ -> Optional.of(app.exportLink.fetched(export.view()));
                case Action.ExportOp op -> Optional.of(app.exportLink.answered(exportOp(export, op.op())));
                case Action.CloseSession close
                when close.session() == export.id() -> {
                    export.close();
                    exportSession = null;
                    yield Optional.of(Optional.empty());
                }
                case Action.FinishExport finish
                when finish.session() == export.id() -> {
                    export.close();
                    exportSession = null;
                    yield Optional.empty();
                }
                default -> Optional.empty();
            };
        } catch (RpcException e) {
            return Optional.of(app.exportLink.failed(e.getMessage()));
        }
    }

    /**
     * The app's answer of an action of the log window's session, its start among them, as {@code
     * Sessions} starts it (ADR 0151); empty if it isn't one.
     */
    private Optional<Optional<Action>> answerLog(Action action) {
        if (action instanceof Action.StartLogWindow) {
            LogSession started = new LogSession(
                    nextSession++,
                    scheduler,
                    sink,
                    new LogModel(logBuffer, logLevel != null ? logLevel : logBuffer.logged(), ZoneOffset.UTC),
                    LogWindow.WINDOW,
                    chosen -> logLevel = chosen);
            logSession = started;
            return Optional.of(app.logLink.startAnswered(started.start()));
        }
        LogSession log = logSession;
        if (log == null) {
            return Optional.empty();
        }
        return switch (action) {
            case Action.FetchLog _ -> Optional.of(app.logLink.fetched(log.view()));
            case Action.LogOp op ->
                Optional.of(app.logLink.answered(
                        switch (op.op()) {
                            case LogWindow.Op.SetLevel set -> log.setLevel(set.level());
                            case LogWindow.Op.Scroll scroll -> log.scroll(scroll.top(), scroll.follow());
                            case LogWindow.Op.Copy _ -> log.copy();
                        }));
            case Action.CloseSession close
            when close.session() == log.id() -> {
                log.close();
                logSession = null;
                yield Optional.of(Optional.empty());
            }
            default -> Optional.empty();
        };
    }

    /**
     * The app's answer of an action of the open window's session, its start among them, as {@code
     * Sessions} starts it; empty if it isn't one. What it opened, whose screens start, closes the
     * session and is returned to the test.
     */
    private Optional<Optional<Action>> answerOpen(Action action) {
        try {
            if (action instanceof Action.StartOpenWindow start) {
                String path = start.path();
                if (path == null) {
                    path = failedPath != null ? failedPath : openPath;
                }
                failedPath = null;
                OpenModel model = new OpenModel(path)
                        .withRecent(history.paths())
                        .withDirectory(directory)
                        .withMode(
                                start.mode() == null
                                        ? io.github.mfuerstenau.leia.protocol.index.OpenMode.READER
                                        : start.mode());
                openSession = new OpenSession(
                        nextSession++, server, Runnable::run, sink, model, history, home, chosen -> directory = chosen);
                return Optional.of(app.openStarted(openSession.start()));
            }
            OpenSession open = openSession;
            if (open == null) {
                return Optional.empty();
            }
            return switch (action) {
                case Action.FetchOpen _ -> Optional.of(app.openLink.fetched(open.view()));
                case Action.OpenOp op -> Optional.of(app.openLink.answered(openOp(open, op.op())));
                case Action.CloseSession close
                when close.session() == open.id() -> {
                    failedPath = open.failedPath();
                    open.close();
                    openSession = null;
                    yield Optional.of(Optional.empty());
                }
                case Action.StartScreens screens
                when screens.session() == open.id() -> {
                    open.close();
                    openSession = null;
                    yield Optional.empty();
                }
                default -> Optional.empty();
            };
        } catch (RpcException e) {
            return Optional.of(app.openLink.failed(e.getMessage()));
        }
    }

    /** What {@code op} answers, as {@code Session} asks the open window's session for it. */
    private static OpenView openOp(OpenSession open, PathPrompt.Op op) throws RpcException {
        return switch (op) {
            case PathPrompt.Op.Browse browse -> open.browse(browse.older(), browse.typed());
            case PathPrompt.Op.Options options -> open.setOptions(options.directory(), options.mode());
            case PathPrompt.Op.Open path -> open.open(path.path());
        };
    }

    /** What {@code op} answers, as {@code Session} asks the export window's session for it. */
    private static ExportView exportOp(ExportSession export, ExportPrompt.Op op) throws RpcException {
        return switch (op) {
            case ExportPrompt.Op.Options options ->
                export.setOptions(options.delimiter(), options.format(), options.indexedTerms());
            case ExportPrompt.Op.Write write -> export.write(write.file());
            case ExportPrompt.Op.Copy _ -> export.copy();
        };
    }

    /** The app's answer of an action of the check screen's session, its start among them; empty if it isn't one. */
    private Optional<Optional<Action>> answerCheck(Action action) {
        if (action instanceof Action.StartCheckScreen) {
            checkSession = new CheckSession(
                    nextSession++,
                    server,
                    Runnable::run,
                    scheduler,
                    sink,
                    openPath,
                    openFeatures.contains(Feature.CHECK_LEVELS),
                    openFeatures.contains(Feature.CHECK_THREADS),
                    PROCESSORS,
                    Check.WINDOW);
            return Optional.of(app.checkLink.startAnswered(checkSession.start()));
        }
        CheckSession check = checkSession;
        if (check == null) {
            return Optional.empty();
        }
        try {
            return switch (action) {
                case Action.FetchCheck _ -> Optional.of(app.checkLink.fetched(check.view()));
                case Action.CheckOp op -> Optional.of(app.checkLink.answered(checkOp(check, op.op())));
                default -> Optional.empty();
            };
        } catch (RpcException e) {
            return Optional.of(app.checkLink.failed(e.getMessage()));
        }
    }

    /** What {@code op} answers, as {@code Session} asks the check screen's session for it. */
    static CheckView checkOp(CheckSession check, Check.Op op) throws RpcException {
        return switch (op) {
            case Check.Op.Toggle toggle -> check.toggle(toggle.index(), toggle.segment());
            case Check.Op.ToggleAll _ -> check.toggleAll();
            case Check.Op.SetLevel level -> check.setLevel(level.level());
            case Check.Op.SetThreads threads -> check.setThreads(threads.threads());
            case Check.Op.Run _ -> check.run();
            case Check.Op.Cancel _ -> check.cancel();
            case Check.Op.ListAgain _ -> check.listAgain();
            case Check.Op.ScrollOutput scroll -> check.scroll(scroll.top(), scroll.follow());
        };
    }

    /** The app's answer of an action of the commits screen's session; empty if it isn't one. */
    private Optional<Optional<Action>> answerCommits(Action action) {
        CommitsSession commits = commitsSession;
        if (commits == null) {
            return Optional.empty();
        }
        try {
            return switch (action) {
                case Action.FetchCommits _ -> Optional.of(app.commitsLink.fetched(commits.view()));
                case Action.CommitsOp op -> Optional.of(app.commitsLink.answered(commitsOp(commits, op.op())));
                default -> Optional.empty();
            };
        } catch (RpcException e) {
            return Optional.of(app.commitsLink.failed(e.getMessage()));
        }
    }

    /** What {@code op} answers, as {@code Session} asks the commits screen's session for it. */
    static CommitsView commitsOp(CommitsSession commits, Commits.Op op) throws RpcException {
        return switch (op) {
            case Commits.Op.SelectIndex select -> commits.selectIndex(select.row());
            case Commits.Op.SelectCommit select -> commits.selectCommit(select.row());
            case Commits.Op.SelectSegment select -> commits.selectSegment(select.row());
            case Commits.Op.ReadAgain _ -> commits.readAgain();
            case Commits.Op.ShowSegment show -> commits.showSegment(show.index(), show.segment());
            case Commits.Op.Mark mark -> commits.mark(mark.mark());
            case Commits.Op.Restore restore -> commits.restore(restore.mark());
        };
    }

    /** What {@code op} answers, as {@code Session} asks the analysis screen's session for it. */
    static AnalysisView analysisOp(AnalysisSession session, Analysis.Op op) throws RpcException {
        return switch (op) {
            case Analysis.Op.Submit submit -> session.submit(submit.text());
            case Analysis.Op.AnalyzeValue value -> session.analyzeValue(value.label(), value.value(), value.field());
            case Analysis.Op.Repeat _ -> session.repeat();
            case Analysis.Op.SetField field -> session.setField(field.field());
            case Analysis.Op.TryAnalyzer tried -> session.tryAnalyzer(tried.analyzer());
            case Analysis.Op.DropFieldAnalyzer _ -> session.dropFieldAnalyzer();
            case Analysis.Op.SelectStep step -> session.selectStep(step.row());
            case Analysis.Op.SelectToken token -> session.selectToken(token.row());
            case Analysis.Op.StartStopWords start ->
                session.startStopWords(
                        start.params().fields(),
                        start.params().maxDocFreq().isPresent()
                                ? start.params().maxDocFreq().getAsInt()
                                : null,
                        start.params().maxPercentDocs().isPresent()
                                ? start.params().maxPercentDocs().getAsDouble()
                                : null);
            case Analysis.Op.StopStopWords _ -> session.stopStopWords();
            case Analysis.Op.ClearStopWords _ -> session.clearStopWords();
        };
    }

    /** What {@code op} answers, as {@code Session} asks the search screen's session for it. */
    // The dispatch over the sealed Op (ADR 0088)
    @SuppressWarnings("java:S1479")
    static SearchView searchOp(SearchSession search, Search.Op op) throws RpcException {
        return switch (op) {
            case Search.Op.Submit submit -> search.submit(submit.line(), submit.knnFilter(), submit.k());
            case Search.Op.SetMode mode -> search.setMode(mode.mode());
            case Search.Op.SetField field -> search.setField(field.field());
            case Search.Op.SetOptions o ->
                search.setOptions(
                        o.operator(),
                        o.exactCount(),
                        o.highlights(),
                        o.caseInsensitive(),
                        o.includeDeleted(),
                        o.knnExact(),
                        o.number(),
                        o.hex());
            case Search.Op.SetParser parser -> search.setParser(parser.parser());
            case Search.Op.SetScoring scoring -> search.setScoring(scoring.scoring());
            case Search.Op.ReverseSort _ -> search.reverseSort();
            case Search.Op.SetLike like -> search.setLike(like.like());
            case Search.Op.SetHitFields fields -> search.setHitFields(fields.shown());
            case Search.Op.SetStoredFields stored -> search.setStoredFields(stored.stored());
            case Search.Op.SelectRow row -> search.selectRow(row.list(), row.row());
            case Search.Op.Open _ -> search.open();
            case Search.Op.Step step -> search.step(step.forward());
            case Search.Op.Explain _ -> search.explain();
            case Search.Op.ExplainDocument doc -> search.explainDocument(doc.docId());
            case Search.Op.Pin _ -> search.pinExplain();
            case Search.Op.View _ -> search.viewHit();
            case Search.Op.CheckRecall _ -> search.checkRecall();
            case Search.Op.Filter filter -> search.filter(filter.withDeleted());
            case Search.Op.Cancel _ -> search.cancel();
            case Search.Op.Term term -> search.searchTerm(term.field(), term.term());
            case Search.Op.Like like -> search.searchLike(like.docId());
            case Search.Op.DocValues values ->
                search.searchDocValues(values.field(), values.number(), values.hex(), values.values());
            case Search.Op.Nearest nearest -> search.searchNearest(nearest.field(), nearest.docId());
            case Search.Op.Mark mark -> search.mark(mark.mark());
            case Search.Op.Restore restore -> search.restore(restore.mark());
        };
    }

    /** Hands the notifications so far to the app, and performs what it asks for. */
    Optional<Action> deliver() {
        while (!changes.isEmpty()) {
            Optional<Action> next = app.sessionChanged(changes.removeFirst());
            if (next.isPresent()) {
                return perform(next);
            }
        }
        return Optional.empty();
    }

    /** The job of the term scan that the session started last starts, and its first poll is sent. */
    long scanStarted() {
        long job = nextJob++;
        server.last(Methods.START_FIELD_TERM_SCAN).complete(new JobStarted(job));
        scheduler.advance(10);
        deliver();
        return job;
    }

    /** The running term scan reports {@code termsScanned} so far. */
    Optional<Action> scanRunning(long termsScanned) {
        poll().complete(new GetFieldTermScanResult(termsScanned, Optional.empty()));
        return deliver();
    }

    /** The running term scan is done with {@code terms}. */
    Optional<Action> scanDone(FieldTerms terms) {
        poll().complete(new GetFieldTermScanResult(terms.uniqueTerms(), Optional.of(terms)));
        return deliver();
    }

    /** The term scan's start, or its poll, fails. */
    Optional<Action> scanFailed(RpcException error) {
        List<ScriptedBackend.Call> starts = server.pending(Methods.START_FIELD_TERM_SCAN);
        (starts.isEmpty() ? poll() : starts.getLast()).fail(error);
        return deliver();
    }

    /** Starts a term scan and finishes it with {@code terms}, as the server would. */
    Optional<Action> scan(FieldTerms terms) {
        scanStarted();
        return scanDone(terms);
    }

    /** The job of the stored fields scan starts, and its first poll is sent. */
    long storedFieldsStarted() {
        long job = nextJob++;
        server.last(Methods.START_STORED_FIELDS_SCAN).complete(new JobStarted(job));
        scheduler.advance(10);
        deliver();
        return job;
    }

    /** The stored fields scan is done with {@code fields}. */
    Optional<Action> storedFieldsDone(StoredFields fields) {
        pending(Methods.GET_STORED_FIELDS_SCAN)
                .complete(new GetStoredFieldsScanResult(fields.segments(), Optional.of(fields)));
        return deliver();
    }

    /** The check of the schema across segments answers {@code result} (ADR 0160). */
    Optional<Action> schemaDifferences(GetSchemaDifferencesResult result) {
        pending(Methods.GET_SCHEMA_DIFFERENCES).complete(result);
        return deliver();
    }

    /** The stored fields scan fails. */
    Optional<Action> storedFieldsFailed(RpcException error) {
        pending(Methods.GET_STORED_FIELDS_SCAN).fail(error);
        return deliver();
    }

    /** The jobs the session cancelled on the server. */
    List<Long> cancelled() {
        return server.calls(Methods.CANCEL_JOB).stream()
                .map(call -> ((JobParams) call.params()).jobId())
                .toList();
    }

    private ScriptedBackend.Call poll() {
        return pending(Methods.GET_FIELD_TERM_SCAN);
    }

    private ScriptedBackend.Call pending(io.github.mfuerstenau.leia.protocol.RpcMethod<?, ?> method) {
        List<ScriptedBackend.Call> pending = server.pending(method);
        if (pending.isEmpty()) {
            scheduler.advance(100);
            pending = server.pending(method);
        }
        if (pending.isEmpty()) {
            throw new AssertionError("No " + method.name() + " under way: " + server.names());
        }
        return pending.getLast();
    }
}
