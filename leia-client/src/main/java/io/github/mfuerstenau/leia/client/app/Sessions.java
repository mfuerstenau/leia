package io.github.mfuerstenau.leia.client.app;

import io.github.mfuerstenau.leia.catalog.RuntimeCatalog;
import io.github.mfuerstenau.leia.client.analysis.AnalysisModel;
import io.github.mfuerstenau.leia.client.analysis.AnalysisSession;
import io.github.mfuerstenau.leia.client.analysis.SharedAnalysis;
import io.github.mfuerstenau.leia.client.check.CheckSession;
import io.github.mfuerstenau.leia.client.commits.CommitsSession;
import io.github.mfuerstenau.leia.client.convert.ConvertSession;
import io.github.mfuerstenau.leia.client.documents.DocumentsSession;
import io.github.mfuerstenau.leia.client.export.DocumentExporter;
import io.github.mfuerstenau.leia.client.export.DocumentExports;
import io.github.mfuerstenau.leia.client.export.ExportModel;
import io.github.mfuerstenau.leia.client.export.ExportSession;
import io.github.mfuerstenau.leia.client.history.History;
import io.github.mfuerstenau.leia.client.log.LogBuffer;
import io.github.mfuerstenau.leia.client.log.LogModel;
import io.github.mfuerstenau.leia.client.log.LogSession;
import io.github.mfuerstenau.leia.client.open.OpenModel;
import io.github.mfuerstenau.leia.client.open.OpenSession;
import io.github.mfuerstenau.leia.client.overview.OverviewSession;
import io.github.mfuerstenau.leia.client.query.AnalysisSettings;
import io.github.mfuerstenau.leia.client.runtimes.RunningInstall;
import io.github.mfuerstenau.leia.client.runtimes.RuntimeService;
import io.github.mfuerstenau.leia.client.runtimes.RuntimesSession;
import io.github.mfuerstenau.leia.client.search.SearchSession;
import io.github.mfuerstenau.leia.client.session.ScreenSession;
import io.github.mfuerstenau.leia.client.terms.TermsSession;
import io.github.mfuerstenau.leia.client.values.IndexFormat;
import io.github.mfuerstenau.leia.i18n.Arg;
import io.github.mfuerstenau.leia.protocol.Backend;
import io.github.mfuerstenau.leia.protocol.ErrorCode;
import io.github.mfuerstenau.leia.protocol.NotificationSink;
import io.github.mfuerstenau.leia.protocol.RpcException;
import io.github.mfuerstenau.leia.protocol.RpcNotification;
import io.github.mfuerstenau.leia.protocol.app.analysis.AnalysisView;
import io.github.mfuerstenau.leia.protocol.app.analysis.StartAnalysisScreenParams;
import io.github.mfuerstenau.leia.protocol.app.check.CheckView;
import io.github.mfuerstenau.leia.protocol.app.check.StartCheckScreenParams;
import io.github.mfuerstenau.leia.protocol.app.commits.CommitsView;
import io.github.mfuerstenau.leia.protocol.app.commits.StartCommitsParams;
import io.github.mfuerstenau.leia.protocol.app.convert.ConvertView;
import io.github.mfuerstenau.leia.protocol.app.convert.StartConvertWindowParams;
import io.github.mfuerstenau.leia.protocol.app.documents.DocumentsView;
import io.github.mfuerstenau.leia.protocol.app.documents.StartDocumentsParams;
import io.github.mfuerstenau.leia.protocol.app.export.ExportView;
import io.github.mfuerstenau.leia.protocol.app.export.StartExportWindowParams;
import io.github.mfuerstenau.leia.protocol.app.i18n.Message;
import io.github.mfuerstenau.leia.protocol.app.log.LogView;
import io.github.mfuerstenau.leia.protocol.app.log.StartLogWindowParams;
import io.github.mfuerstenau.leia.protocol.app.open.OpenView;
import io.github.mfuerstenau.leia.protocol.app.open.StartOpenWindowParams;
import io.github.mfuerstenau.leia.protocol.app.overview.OverviewView;
import io.github.mfuerstenau.leia.protocol.app.overview.StartOverviewParams;
import io.github.mfuerstenau.leia.protocol.app.runtimes.RuntimesView;
import io.github.mfuerstenau.leia.protocol.app.search.SearchView;
import io.github.mfuerstenau.leia.protocol.app.search.StartSearchScreenParams;
import io.github.mfuerstenau.leia.protocol.app.terms.StartTermsParams;
import io.github.mfuerstenau.leia.protocol.app.terms.TermsView;
import io.github.mfuerstenau.leia.protocol.index.DirectoryImpl;
import io.github.mfuerstenau.leia.protocol.index.Feature;
import io.github.mfuerstenau.leia.protocol.index.GetIndexStatsResult;
import io.github.mfuerstenau.leia.protocol.index.OpenMode;
import java.nio.file.Path;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.logging.Level;
import java.util.logging.Logger;
import org.jspecify.annotations.Nullable;

/**
 * The screen sessions of one {@link AppBackend} (ADR 0140), by id. Each knows the {@link
 * OpenedIndex.Stamp} of the index it shows: before any method of a session, and after each open,
 * reopen and close, a session of an index that is no longer open ends, and one of an index reopened
 * since takes its new statistics. An analysis screen's session outlives the index, and takes the
 * new one's fields instead (ADR 0144 §2), and a runtimes window's, an open window's and a log
 * window's need none (ADR 0148, ADR 0150, ADR 0151). The client's analysis, which the analysis screens edit and the search screens
 * analyze with, is here too (ADR 0144 §3), and so are the {@code Directory} chosen last and the path
 * that failed to open, which the next open window starts with (ADR 0150), and the level chosen last
 * in a log window, which the next one shows from (ADR 0151).
 *
 * <p>Not thread-safe: only on the client's thread.
 */
final class Sessions {

    private static final Logger LOG = Logger.getLogger(Sessions.class.getName());

    /** A session, and the stamp of the index it shows. */
    private static final class Entry {
        final ScreenSession session;
        OpenedIndex.Stamp stamp;

        Entry(ScreenSession session, OpenedIndex.Stamp stamp) {
            this.session = session;
            this.stamp = stamp;
        }
    }

    private final Backend server;
    private final ClientThread thread;
    private final OpenedIndex opened;

    /** What {@code ~} in a typed path stands for; null if not known. */
    private final @Nullable Path home;

    /** What a relative typed path is resolved against. */
    private final Path cwd;

    /** The folder of the exports streamed (ADR 0158); null if the client has none. */
    private final @Nullable Path exports;

    private final Map<Long, Entry> sessions = new LinkedHashMap<>();
    private long nextId = 1;

    /** The client's analysis (ADR 0144 §3). */
    private final SharedAnalysis analysis = new SharedAnalysis(this::analysisChanged);

    /** The index the client's analysis was last brought up to. */
    private OpenedIndex.Stamp analysisStamp;

    /** Where the sessions' notifications go, once a frontend listens. */
    private volatile NotificationSink sink = NotificationSink.NONE;

    /** Hands each notification to {@link #sink} as it is then. */
    private final NotificationSink forward = new NotificationSink() {
        @Override
        public <P> void notify(RpcNotification<P> notification, P params) {
            sink.notify(notification, params);
        }
    };

    /** The runtimes' install, for the runtimes windows; null if leia has no runtimes folder to write. */
    private final @Nullable RuntimeService runtimes;

    /** Exports the documents of the export windows (ADR 0149). */
    private final DocumentExporter exporter;

    /** The install of the runtimes windows, at most one at a time (ADR 0148). */
    private final RunningInstall running = new RunningInstall();

    /**
     * The client's {@code Backend}, through which the open windows open and close, so that the open
     * index and the sessions follow (ADR 0150).
     */
    private final Backend client;

    /** The recent paths, which the open windows browse and add to. */
    private final History history;

    /** The {@code Directory} the next open window starts with: {@code --directory}, then the last one chosen. */
    private DirectoryImpl directory;

    /** The path of the open window closed last while it showed why the path failed to open; or null. */
    private @Nullable String failedPath;

    /** The last records leia logged, which the log windows show (ADR 0151). */
    private final LogBuffer log;

    /** The level the next log window shows from: the one chosen last; null for the level logged at. */
    private @Nullable Level logLevel;

    /**
     * @param server the server's backend
     * @param client the client's backend over it, which the open windows open through
     * @param thread the client's thread
     * @param opened the open index
     * @param services the history, the runtimes' install, the home, the working directory and the
     *     {@code Directory} the client works with
     */
    Sessions(Backend server, Backend client, ClientThread thread, OpenedIndex opened, AppBackend.Services services) {
        this.server = server;
        this.client = client;
        this.history = services.history();
        this.directory = services.directory();
        this.home = services.home();
        this.cwd = services.cwd();
        this.exports = services.exports();
        this.runtimes = services.runtimes();
        this.log = services.log();
        this.thread = thread;
        this.opened = opened;
        this.exporter = new DocumentExporter(DocumentExporter.Calls.of(server));
        this.analysisStamp = opened.stamp();
    }

    /** Sends the sessions' notifications to {@code sink} from now on. */
    void listen(NotificationSink sink) {
        this.sink = sink;
    }

    /**
     * Starts the overview of the open index, and answers its first view.
     *
     * @throws RpcException {@code NO_INDEX_OPEN}, {@code NO_READER}, {@code INVALID_PARAMS} for a top
     *     N out of range, or as {@code getIndexStats} fails
     */
    OverviewView startOverview(StartOverviewParams params) throws RpcException {
        int topN = params.topN().orElse(StartOverviewParams.DEFAULT_TOP_N);
        OverviewSession.checkTopN(topN);
        OpenedIndex.State state = readerState();
        // Before the statistics: a reopen in between makes the session take them again.
        OpenedIndex.Stamp stamp = opened.stamp();
        GetIndexStatsResult stats = IndexStats.of(server);
        long id = nextId++;
        OverviewSession session = new OverviewSession(
                id,
                server,
                thread,
                thread,
                forward,
                stats,
                state.skipped(),
                topN,
                state.features().contains(Feature.SCHEMA_DIFFERENCES));
        sessions.put(id, new Entry(session, stamp));
        session.start();
        return session.view();
    }

    /**
     * Starts the terms screen of the open index, and answers its first view.
     *
     * @throws RpcException {@code NO_INDEX_OPEN}, {@code NO_READER}, {@code INVALID_PARAMS} for a
     *     window out of range, or as {@code getIndexStats} fails
     */
    TermsView startTerms(StartTermsParams params) throws RpcException {
        int window = params.window().orElse(StartTermsParams.DEFAULT_WINDOW);
        TermsSession.checkWindow(window);
        OpenedIndex.State state = readerState();
        OpenedIndex.Stamp stamp = opened.stamp();
        GetIndexStatsResult stats = IndexStats.of(server);
        long id = nextId++;
        Long filter = params.filter().isPresent() ? params.filter().getAsLong() : null;
        TermsSession session =
                new TermsSession(id, server, thread, thread, forward, stats.fields(), state.features(), window, filter);
        sessions.put(id, new Entry(session, stamp));
        return session.start();
    }

    /**
     * Starts the documents screen of the open index, and answers its first view, which fetches its
     * first document.
     *
     * @throws RpcException {@code NO_INDEX_OPEN}, {@code NO_READER}, {@code INVALID_PARAMS} for a
     *     document out of range, or as {@code getIndexStats} fails
     */
    DocumentsView startDocuments(StartDocumentsParams params) throws RpcException {
        OpenedIndex.State state = readerState();
        OpenedIndex.Stamp stamp = opened.stamp();
        GetIndexStatsResult stats = IndexStats.of(server);
        Integer docId = params.docId().isPresent() ? params.docId().getAsInt() : null;
        if (docId != null) {
            DocumentsSession.checkDocument(docId, stats.maxDoc());
        }
        long id = nextId++;
        DocumentsSession session = new DocumentsSession(id, server, thread, thread, forward, stats, state.features());
        sessions.put(id, new Entry(session, stamp));
        return session.start(docId);
    }

    /**
     * Starts the search screen of the open index, and answers its first view.
     *
     * @throws RpcException {@code NO_INDEX_OPEN}, {@code NO_READER}, {@code INVALID_PARAMS} for a
     *     window out of range, or as {@code getIndexStats} fails
     */
    SearchView startSearch(StartSearchScreenParams params) throws RpcException {
        int window = params.window().orElse(StartSearchScreenParams.DEFAULT_WINDOW);
        SearchSession.checkWindow(window);
        OpenedIndex.State state = readerState();
        OpenedIndex.Stamp stamp = opened.stamp();
        GetIndexStatsResult stats = IndexStats.of(server);
        syncAnalysis();
        long id = nextId++;
        SearchSession session = new SearchSession(id, server, thread, thread, forward, stats, state.features(), window)
                .analyzing(analysis.settings());
        sessions.put(id, new Entry(session, stamp));
        return session.start();
    }

    /**
     * Starts the analysis screen, with or without an index, and answers its first view, which fetches
     * the components.
     *
     * @throws RpcException {@code INVALID_PARAMS} for a window out of range
     */
    AnalysisView startAnalysis(StartAnalysisScreenParams params) throws RpcException {
        int window = params.window().orElse(StartAnalysisScreenParams.DEFAULT_WINDOW);
        AnalysisSession.checkWindow(window);
        syncAnalysis();
        OpenedIndex.Stamp stamp = opened.stamp();
        IndexInfo index = indexInfo();
        long id = nextId++;
        AnalysisSession session = new AnalysisSession(
                id, server, thread, thread, forward, analysis, index.fields(), index.unsupported(), window);
        sessions.put(id, new Entry(session, stamp));
        return session.start();
    }

    /**
     * Starts the commits screen of the open index, with or without a reader (ADR 0145), and answers
     * its first view, which fetches the commits of the first index directory.
     *
     * @throws RpcException {@code NO_INDEX_OPEN}, or as {@code getIndexStats} fails for an index with
     *     a reader
     */
    CommitsView startCommits(StartCommitsParams params) throws RpcException {
        OpenedIndex.State state = indexState();
        OpenedIndex.Stamp stamp = opened.stamp();
        GetIndexStatsResult stats = state.mode() == OpenMode.DIRECTORY_ONLY ? null : IndexStats.of(server);
        List<String> indexes = state.indexes().stream()
                .map(index -> IndexFormat.relative(state.path(), index))
                .toList();
        long id = nextId++;
        CommitsSession session = new CommitsSession(id, server, thread, forward, indexes, stats);
        sessions.put(id, new Entry(session, stamp));
        return session.start();
    }

    /**
     * Starts the check screen of the open index, with or without a reader (ADR 0146), and answers its
     * first view, which lists the indexes with their segments. The check runs on the processors of the
     * client's JVM, which is the server's in the TUI and under {@code --rpc}.
     *
     * @throws RpcException {@code NO_INDEX_OPEN}, or {@code INVALID_PARAMS} for a window out of range
     */
    CheckView startCheck(StartCheckScreenParams params) throws RpcException {
        int window = params.window().orElse(StartCheckScreenParams.DEFAULT_WINDOW);
        CheckSession.checkWindow(window);
        OpenedIndex.State state = indexState();
        OpenedIndex.Stamp stamp = opened.stamp();
        long id = nextId++;
        CheckSession session = new CheckSession(
                id,
                server,
                thread,
                thread,
                forward,
                state.path(),
                state.features().contains(Feature.CHECK_LEVELS),
                state.features().contains(Feature.CHECK_THREADS),
                Runtime.getRuntime().availableProcessors(),
                window);
        sessions.put(id, new Entry(session, stamp));
        return session.start();
    }

    /**
     * Starts the convert window of the open index (ADR 0147), and answers its first view, which asks
     * for the runtimes that can write a copy. A typed folder is resolved against the client's home
     * and working directory.
     *
     * @throws RpcException {@code NO_INDEX_OPEN} or {@code NO_READER}
     */
    ConvertView startConvert(StartConvertWindowParams params) throws RpcException {
        OpenedIndex.State state = readerState();
        OpenedIndex.Stamp stamp = opened.stamp();
        long id = nextId++;
        ConvertSession session = new ConvertSession(id, server, thread, thread, forward, state.path(), home, cwd);
        sessions.put(id, new Entry(session, stamp));
        return session.start();
    }

    /**
     * Starts the export window of the terms of a field or of a document of the open index (ADR 0149),
     * and answers its first view. A typed file is resolved against the client's home and working
     * directory.
     *
     * @throws RpcException {@code NO_INDEX_OPEN}, {@code NO_READER}, {@code INVALID_PARAMS} unless
     *     exactly one of the field and the document is given, {@code FIELD_NOT_FOUND}, {@code
     *     DOC_NOT_FOUND}, or as {@code getIndexStats} fails
     */
    ExportView startExport(StartExportWindowParams params) throws RpcException {
        if (params.field().isPresent() == params.docId().isPresent()) {
            throw new RpcException(ErrorCode.INVALID_PARAMS, "Give either a field or a document to export");
        }
        OpenedIndex.State state = readerState();
        OpenedIndex.Stamp stamp = opened.stamp();
        GetIndexStatsResult stats = IndexStats.of(server);
        ExportModel model;
        if (params.field().isPresent()) {
            String field = params.field().get();
            if (stats.fields().stream().noneMatch(each -> each.name().equals(field))) {
                throw new RpcException(ErrorCode.FIELD_NOT_FOUND, "No field " + field + " in " + state.path());
            }
            model = ExportModel.terms(field, home, cwd);
        } else {
            int docId = params.docId().getAsInt();
            String missing = DocumentExports.noDocument(stats, docId);
            if (missing != null) {
                throw new RpcException(ErrorCode.DOC_NOT_FOUND, missing);
            }
            model = ExportModel.document(
                    docId, state.indexDirs(), state.features().contains(Feature.RECONSTRUCT), home, cwd);
        }
        long id = nextId++;
        ExportSession session = new ExportSession(
                id,
                server,
                exporter,
                thread,
                thread,
                forward,
                model,
                new ExportSession.Index(state.path(), stats, state.features()),
                cwd,
                exports);
        sessions.put(id, new Entry(session, stamp));
        return session.start();
    }

    /**
     * Starts the runtimes window, with or without an index (ADR 0148), and answers its first view,
     * which reads the runtimes' states and then plans them off the client's thread.
     *
     * @throws RpcException {@code CANNOT_INSTALL} if leia has no runtimes folder to write
     */
    RuntimesView startRuntimes() throws RpcException {
        RuntimeService service = runtimes;
        if (service == null) {
            throw new RpcException(
                    ErrorCode.CANNOT_INSTALL, "leia doesn't run from leia.jar, so it has no runtimes folder");
        }
        OpenedIndex.Stamp stamp = opened.stamp();
        long id = nextId++;
        RuntimesSession session =
                new RuntimesSession(id, server, service, thread, thread, forward, running, this::extensionsChanged);
        sessions.put(id, new Entry(session, stamp));
        return session.start();
    }

    /**
     * Starts the open window, with or without an index (ADR 0150), and answers its first view: from
     * the path given, else the one that failed in the open window closed last, else the open index's.
     */
    OpenView startOpen(StartOpenWindowParams params) {
        String path = params.path()
                .or(() -> Optional.ofNullable(failedPath))
                .or(() -> opened.current().map(OpenedIndex.State::path))
                .orElse("");
        failedPath = null;
        OpenModel model = new OpenModel(path)
                .withRecent(history.paths())
                .withDirectory(directory)
                .withMode(params.mode().orElse(OpenMode.READER));
        OpenedIndex.Stamp stamp = opened.stamp();
        long id = nextId++;
        OpenSession session =
                new OpenSession(id, client, thread, forward, model, history, home, chosen -> directory = chosen);
        sessions.put(id, new Entry(session, stamp));
        return session.start();
    }

    /**
     * Starts the log window, with or without an index (ADR 0151), and answers its first view, from the
     * level chosen last in a log window, else from the level logged at.
     *
     * @throws RpcException {@code INVALID_PARAMS} for a window out of range
     */
    LogView startLog(StartLogWindowParams params) throws RpcException {
        int window = params.window().orElse(StartLogWindowParams.DEFAULT_WINDOW);
        LogSession.checkWindow(window);
        Level level = logLevel != null ? logLevel : log.logged();
        OpenedIndex.Stamp stamp = opened.stamp();
        long id = nextId++;
        LogSession session = new LogSession(
                id,
                thread,
                forward,
                new LogModel(log, level, ZoneId.systemDefault()),
                window,
                chosen -> logLevel = chosen);
        sessions.put(id, new Entry(session, stamp));
        return session.start();
    }

    /** The install of the runtimes windows, which the client's close waits for. */
    RunningInstall running() {
        return running;
    }

    /** What the analysis screen offers of the open index: its indexed fields, and why it can't find auto stop words. */
    private record IndexInfo(List<String> fields, @Nullable Message unsupported) {}

    /** The indexed fields of the open index, none without one or a reader, and why it can't find auto stop words, if it can't. */
    private IndexInfo indexInfo() {
        OpenedIndex.State state = opened.current().orElse(null);
        if (state == null) {
            return new IndexInfo(List.of(), AnalysisModel.NO_INDEX);
        }
        if (state.mode() == OpenMode.DIRECTORY_ONLY) {
            return new IndexInfo(List.of(), AnalysisModel.unsupported("needs-reader"));
        }
        GetIndexStatsResult stats;
        try {
            stats = IndexStats.of(server);
        } catch (RpcException | RuntimeException e) {
            LOG.log(Level.WARNING, e, () -> "The analysis screen cannot read the fields of " + state.path());
            return new IndexInfo(List.of(), AnalysisModel.unsupported("cannot-read-fields"));
        }
        Message unsupported = state.features().contains(Feature.AUTO_STOP_WORDS) ? null : oldLucene(state, stats);
        return new IndexInfo(AnalysisSession.indexedFields(stats), unsupported);
    }

    /** Not for the old Lucene of the open index, such as {@code Lucene 2.x}, or for {@code this index} (ADR 0044). */
    private static Message oldLucene(OpenedIndex.State state, GetIndexStatsResult stats) {
        int newest = Collections.max(RuntimeCatalog.LATEST.indexMajors());
        boolean newestReads =
                state.luceneRuntime().isEmpty() || state.luceneRuntime().startsWith(newest + ".");
        if ((newestReads && state.server() == null) || stats.indexes().isEmpty()) {
            return AnalysisModel.unsupported("this-index");
        }
        return AnalysisModel.unsupported(
                "lucene",
                Arg.text("major", String.valueOf(stats.indexes().getFirst().createdVersionMajor())));
    }

    /** @throws RpcException {@code NO_INDEX_OPEN} unless an index is open, with or without a reader */
    private OpenedIndex.State indexState() throws RpcException {
        return opened.current().orElseThrow(() -> new RpcException(ErrorCode.NO_INDEX_OPEN, "No index is open"));
    }

    /** @throws RpcException {@code NO_INDEX_OPEN} or {@code NO_READER} unless an index with a reader is open */
    private OpenedIndex.State readerState() throws RpcException {
        OpenedIndex.State state = indexState();
        if (state.mode() == OpenMode.DIRECTORY_ONLY) {
            throw new RpcException(ErrorCode.NO_READER, "Opened without a reader: only the commits can be read");
        }
        return state;
    }

    /**
     * The overview's session {@code id}, as the index is now.
     *
     * @throws RpcException {@code SESSION_NOT_FOUND} if there is none, it ended, or it is another screen's
     */
    OverviewSession overview(long id) throws RpcException {
        return session(id, OverviewSession.class, "overview");
    }

    /**
     * The terms screen's session {@code id}, as the index is now.
     *
     * @throws RpcException {@code SESSION_NOT_FOUND} if there is none, it ended, or it is another screen's
     */
    TermsSession terms(long id) throws RpcException {
        return session(id, TermsSession.class, "terms");
    }

    /**
     * The documents screen's session {@code id}, as the index is now.
     *
     * @throws RpcException {@code SESSION_NOT_FOUND} if there is none, it ended, or it is another screen's
     */
    DocumentsSession documents(long id) throws RpcException {
        return session(id, DocumentsSession.class, "documents");
    }

    /**
     * The search screen's session {@code id}, as the index is now.
     *
     * @throws RpcException {@code SESSION_NOT_FOUND} if there is none, it ended, or it is another screen's
     */
    SearchSession search(long id) throws RpcException {
        return session(id, SearchSession.class, "search");
    }

    /**
     * The analysis screen's session {@code id}, as the index is now.
     *
     * @throws RpcException {@code SESSION_NOT_FOUND} if there is none, it was closed, or it is another screen's
     */
    AnalysisSession analysis(long id) throws RpcException {
        return session(id, AnalysisSession.class, "analysis");
    }

    /**
     * The commits screen's session {@code id}, as the index is now.
     *
     * @throws RpcException {@code SESSION_NOT_FOUND} if there is none, it ended, or it is another screen's
     */
    CommitsSession commits(long id) throws RpcException {
        return session(id, CommitsSession.class, "commits");
    }

    /**
     * The check screen's session {@code id}, as the index is now.
     *
     * @throws RpcException {@code SESSION_NOT_FOUND} if there is none, it ended, or it is another screen's
     */
    CheckSession check(long id) throws RpcException {
        return session(id, CheckSession.class, "check");
    }

    /**
     * The convert window's session {@code id}, as the index is now.
     *
     * @throws RpcException {@code SESSION_NOT_FOUND} if there is none, it ended, or it is another screen's
     */
    ConvertSession convert(long id) throws RpcException {
        return session(id, ConvertSession.class, "convert");
    }

    /** The export window's session {@code id}. */
    ExportSession export(long id) throws RpcException {
        return session(id, ExportSession.class, "export");
    }

    /**
     * The open window's session {@code id}.
     *
     * @throws RpcException {@code SESSION_NOT_FOUND} if there is none, it was closed, or it is another screen's
     */
    OpenSession open(long id) throws RpcException {
        return session(id, OpenSession.class, "open");
    }

    /**
     * The log window's session {@code id}.
     *
     * @throws RpcException {@code SESSION_NOT_FOUND} if there is none, it was closed, or it is another screen's
     */
    LogSession log(long id) throws RpcException {
        return session(id, LogSession.class, "log");
    }

    /**
     * The runtimes window's session {@code id}.
     *
     * @throws RpcException {@code SESSION_NOT_FOUND} if there is none, it was closed, or it is another screen's
     */
    RuntimesSession runtimes(long id) throws RpcException {
        return session(id, RuntimesSession.class, "runtimes");
    }

    /** Jars or runtimes were loaded: the analysis screens fetch their components again (ADR 0144 §8). */
    void extensionsChanged() {
        for (Entry entry : new ArrayList<>(sessions.values())) {
            if (entry.session instanceof AnalysisSession session) {
                session.extensionsChanged();
            }
        }
    }

    /**
     * The client's analysis changed, which {@code source} made, null for the index: the search screens
     * of the index shown analyze with it, and the other analysis screens analyze their text again.
     */
    private void analysisChanged(AnalysisSettings settings, @Nullable Object source) {
        long epoch = opened.stamp().epoch();
        for (Entry entry : new ArrayList<>(sessions.values())) {
            switch (entry.session) {
                // A session of another index ends instead.
                case SearchSession search when entry.stamp.epoch() == epoch -> search.analysisChanged(settings);
                case AnalysisSession other when !other.isSource(source) -> other.analysisChanged();
                default -> {}
            }
        }
    }

    /** Brings the client's analysis up to the index: another index drops its auto stop words, a reopen keeps them. */
    private void syncAnalysis() {
        OpenedIndex.Stamp now = opened.stamp();
        if (now.equals(analysisStamp)) {
            return;
        }
        boolean reopen = now.epoch() == analysisStamp.epoch();
        analysisStamp = now;
        analysis.indexChanged(reopen);
    }

    private <S extends ScreenSession> S session(long id, Class<S> type, String screen) throws RpcException {
        Entry entry = sessions.get(id);
        if (entry == null || !type.isInstance(entry.session) || !sync(entry)) {
            throw new RpcException(ErrorCode.SESSION_NOT_FOUND, "No " + screen + " session " + id);
        }
        return type.cast(entry.session);
    }

    /**
     * Closes session {@code id}, which stops its jobs; false if there is none. An open window's keeps
     * the path that failed to open, if it shows why, for the next one to start with.
     */
    boolean close(long id) {
        Entry entry = sessions.remove(id);
        if (entry == null) {
            return false;
        }
        if (entry.session instanceof OpenSession open) {
            failedPath = open.failedPath();
        }
        entry.session.close();
        return true;
    }

    /** Brings every session up to the index as it is now. */
    void syncAll() {
        syncAnalysis();
        for (Entry entry : new ArrayList<>(sessions.values())) {
            sync(entry);
        }
    }

    /** Closes every session, which stops their jobs, without a notification: the frontend goes. */
    void closeAll() {
        List<Entry> all = new ArrayList<>(sessions.values());
        sessions.clear();
        all.forEach(entry -> entry.session.close());
    }

    /**
     * Brings {@code entry} up to the index: it ends if another index is open, or none, and takes the
     * new statistics after a reopen that changed the index; an analysis screen's takes the fields of
     * whichever index is open, if any.
     *
     * @return whether it goes on
     */
    private boolean sync(Entry entry) {
        syncAnalysis();
        OpenedIndex.Stamp now = opened.stamp();
        if (now.equals(entry.stamp)) {
            return true;
        }
        if (entry.session instanceof AnalysisSession session) {
            IndexInfo index = indexInfo();
            session.indexChanged(index.fields(), index.unsupported());
            entry.stamp = now;
            return true;
        }
        if (entry.session instanceof RuntimesSession
                || entry.session instanceof OpenSession
                || entry.session instanceof LogSession) {
            // The runtimes window needs no index (ADR 0148), nor does the open window, whose own open
            // changes it (ADR 0150), nor the log window (ADR 0151).
            entry.stamp = now;
            return true;
        }
        if (now.epoch() == entry.stamp.epoch()
                && opened.current()
                        .map(state -> state.mode() == OpenMode.DIRECTORY_ONLY)
                        .orElse(false)) {
            // Without a reader there are no statistics to take (ADR 0145).
            entry.session.reopenedWithoutReader();
            entry.stamp = now;
            return true;
        }
        if (now.epoch() == entry.stamp.epoch()) {
            try {
                GetIndexStatsResult stats = IndexStats.of(server);
                var features = opened.current().map(OpenedIndex.State::features);
                if (features.isPresent()) {
                    entry.session.reopened(stats, features.get());
                } else {
                    entry.session.reopened(stats);
                }
                entry.stamp = now;
                return true;
            } catch (RpcException | RuntimeException e) {
                LOG.log(Level.WARNING, e, () -> "Session " + entry.session.id() + " ends: the reopened index fails");
            }
        }
        sessions.remove(entry.session.id());
        entry.session.ended();
        return false;
    }
}
