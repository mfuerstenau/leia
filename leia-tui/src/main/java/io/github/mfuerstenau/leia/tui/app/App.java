package io.github.mfuerstenau.leia.tui.app;

import static io.github.mfuerstenau.leia.tui.widgets.Keys.Group.APP;
import static io.github.mfuerstenau.leia.tui.widgets.Keys.Group.DO;
import static io.github.mfuerstenau.leia.tui.widgets.Keys.Group.GO_TO;
import static io.github.mfuerstenau.leia.tui.widgets.Keys.Group.MOVE;
import static io.github.mfuerstenau.leia.tui.widgets.Keys.Group.SHOW;
import static io.github.mfuerstenau.leia.tui.widgets.Keys.Group.SORT;
import static io.github.mfuerstenau.leia.tui.widgets.Panels.labelLine;

import dev.tamboui.layout.Constraint;
import dev.tamboui.layout.Layout;
import dev.tamboui.layout.Rect;
import dev.tamboui.style.Style;
import dev.tamboui.terminal.Frame;
import dev.tamboui.text.CharWidth;
import dev.tamboui.text.Line;
import dev.tamboui.text.Span;
import dev.tamboui.text.Text;
import dev.tamboui.tui.event.KeyCode;
import dev.tamboui.tui.event.KeyEvent;
import dev.tamboui.widgets.block.Block;
import dev.tamboui.widgets.paragraph.Paragraph;
import io.github.mfuerstenau.leia.client.analysis.AnalysisModel;
import io.github.mfuerstenau.leia.client.check.CheckModel;
import io.github.mfuerstenau.leia.client.commits.CommitsModel;
import io.github.mfuerstenau.leia.client.documents.DocFilter.FilterStep;
import io.github.mfuerstenau.leia.client.documents.DocumentsModel;
import io.github.mfuerstenau.leia.client.export.DocumentExporter;
import io.github.mfuerstenau.leia.client.export.ExportJob;
import io.github.mfuerstenau.leia.client.export.ExportModel;
import io.github.mfuerstenau.leia.client.export.ExportModel.Target;
import io.github.mfuerstenau.leia.client.history.History;
import io.github.mfuerstenau.leia.client.log.LogBuffer;
import io.github.mfuerstenau.leia.client.overview.FieldTerm;
import io.github.mfuerstenau.leia.client.overview.OverviewViews;
import io.github.mfuerstenau.leia.client.platform.DefaultJars;
import io.github.mfuerstenau.leia.client.platform.PathCompletion;
import io.github.mfuerstenau.leia.client.platform.RuntimesDirs;
import io.github.mfuerstenau.leia.client.runtimes.RuntimeInstall;
import io.github.mfuerstenau.leia.client.runtimes.RuntimesModel;
import io.github.mfuerstenau.leia.client.search.SearchModel;
import io.github.mfuerstenau.leia.client.terms.TermHit;
import io.github.mfuerstenau.leia.client.terms.TermsViews;
import io.github.mfuerstenau.leia.client.values.IndexFormat;
import io.github.mfuerstenau.leia.client.values.Optionals;
import io.github.mfuerstenau.leia.protocol.analysis.AnalyzeResult;
import io.github.mfuerstenau.leia.protocol.analysis.GetAnalysisComponentsResult;
import io.github.mfuerstenau.leia.protocol.analysis.GetAutoStopWordsResult;
import io.github.mfuerstenau.leia.protocol.app.overview.OverviewStoredFields;
import io.github.mfuerstenau.leia.protocol.app.overview.OverviewView;
import io.github.mfuerstenau.leia.protocol.app.overview.StoredFieldsScanState;
import io.github.mfuerstenau.leia.protocol.app.session.SessionChanged;
import io.github.mfuerstenau.leia.protocol.app.terms.TermsDocument;
import io.github.mfuerstenau.leia.protocol.app.terms.TermsDocumentKind;
import io.github.mfuerstenau.leia.protocol.app.terms.TermsRowKind;
import io.github.mfuerstenau.leia.protocol.app.terms.TermsView;
import io.github.mfuerstenau.leia.protocol.check.GetCheckIndexResult;
import io.github.mfuerstenau.leia.protocol.check.GetCheckTargetsResult;
import io.github.mfuerstenau.leia.protocol.commits.GetCommitResult;
import io.github.mfuerstenau.leia.protocol.commits.GetCommitsResult;
import io.github.mfuerstenau.leia.protocol.convert.GetConvertResult;
import io.github.mfuerstenau.leia.protocol.convert.PlanConvertResult;
import io.github.mfuerstenau.leia.protocol.document.BytesValue;
import io.github.mfuerstenau.leia.protocol.document.GetDocumentResult;
import io.github.mfuerstenau.leia.protocol.document.GetReconstructResult;
import io.github.mfuerstenau.leia.protocol.document.StoredValue;
import io.github.mfuerstenau.leia.protocol.document.TermPosition;
import io.github.mfuerstenau.leia.protocol.document.TermVectorTerm;
import io.github.mfuerstenau.leia.protocol.filter.FilterMatch;
import io.github.mfuerstenau.leia.protocol.filter.GetFilterResult;
import io.github.mfuerstenau.leia.protocol.filter.StartFilterParams;
import io.github.mfuerstenau.leia.protocol.filter.StepFilterParams;
import io.github.mfuerstenau.leia.protocol.index.DirectoryImpl;
import io.github.mfuerstenau.leia.protocol.index.Feature;
import io.github.mfuerstenau.leia.protocol.index.GetIndexStatsResult;
import io.github.mfuerstenau.leia.protocol.index.IndexCommitStats;
import io.github.mfuerstenau.leia.protocol.index.IndexEntry;
import io.github.mfuerstenau.leia.protocol.index.IndexField;
import io.github.mfuerstenau.leia.protocol.index.IndexOptions;
import io.github.mfuerstenau.leia.protocol.index.OpenIndexResult;
import io.github.mfuerstenau.leia.protocol.index.OpenMode;
import io.github.mfuerstenau.leia.protocol.index.ReaderInfo;
import io.github.mfuerstenau.leia.protocol.index.ReaderSegment;
import io.github.mfuerstenau.leia.protocol.index.ReopenIndexResult;
import io.github.mfuerstenau.leia.protocol.index.SkippedIndex;
import io.github.mfuerstenau.leia.protocol.jars.AddJarsResult;
import io.github.mfuerstenau.leia.protocol.jars.GetRuntimesResult;
import io.github.mfuerstenau.leia.protocol.jars.LoadRuntimesResult;
import io.github.mfuerstenau.leia.protocol.jars.RuntimeFolder;
import io.github.mfuerstenau.leia.protocol.knn.GetKnnRecallResult;
import io.github.mfuerstenau.leia.protocol.search.GetExplainResult;
import io.github.mfuerstenau.leia.protocol.search.GetHighlightResult;
import io.github.mfuerstenau.leia.protocol.search.GetSearchResult;
import io.github.mfuerstenau.leia.protocol.search.GetStoredScanResult;
import io.github.mfuerstenau.leia.protocol.terms.ExportTermsResult;
import io.github.mfuerstenau.leia.protocol.terms.GetExportTermsResult;
import io.github.mfuerstenau.leia.protocol.version.VersionResult;
import io.github.mfuerstenau.leia.tui.about.AboutWindow;
import io.github.mfuerstenau.leia.tui.about.RuntimeLines;
import io.github.mfuerstenau.leia.tui.analysis.Analysis;
import io.github.mfuerstenau.leia.tui.analysis.AutoStopWordsForm;
import io.github.mfuerstenau.leia.tui.check.Check;
import io.github.mfuerstenau.leia.tui.commits.Commits;
import io.github.mfuerstenau.leia.tui.convert.ConvertWindow;
import io.github.mfuerstenau.leia.tui.documents.Documents;
import io.github.mfuerstenau.leia.tui.documents.Viewer;
import io.github.mfuerstenau.leia.tui.jars.JarsPopup;
import io.github.mfuerstenau.leia.tui.log.LogWindow;
import io.github.mfuerstenau.leia.tui.overview.Overview;
import io.github.mfuerstenau.leia.tui.points.PointFormats;
import io.github.mfuerstenau.leia.tui.prompt.ExportPrompt;
import io.github.mfuerstenau.leia.tui.prompt.PathPrompt;
import io.github.mfuerstenau.leia.tui.runtimes.RuntimeWindow;
import io.github.mfuerstenau.leia.tui.search.Search;
import io.github.mfuerstenau.leia.tui.terms.Terms;
import io.github.mfuerstenau.leia.tui.text.TextFormat;
import io.github.mfuerstenau.leia.tui.theme.Palette;
import io.github.mfuerstenau.leia.tui.theme.Theme;
import io.github.mfuerstenau.leia.tui.theme.ThemeFile;
import io.github.mfuerstenau.leia.tui.theme.Themes;
import io.github.mfuerstenau.leia.tui.widgets.GoMenu;
import io.github.mfuerstenau.leia.tui.widgets.Jump;
import io.github.mfuerstenau.leia.tui.widgets.KeyLegend;
import io.github.mfuerstenau.leia.tui.widgets.Keys;
import io.github.mfuerstenau.leia.tui.widgets.Logo;
import io.github.mfuerstenau.leia.tui.widgets.Panels;
import java.nio.charset.StandardCharsets;
import java.nio.file.Path;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.List;
import java.util.Objects;
import java.util.Optional;
import java.util.OptionalLong;
import java.util.Set;
import java.util.logging.Level;
import org.jspecify.annotations.Nullable;

/**
 * The application state: what is on screen and what a key does. It makes no calls itself: {@link
 * #handleKey} returns an {@link Action}, the {@link Session} makes the calls and reports back with
 * {@link #opened}, {@link #openedWithoutReader}, {@link #openFailed}, {@link #reopened}, {@link
 * #reopenUnchanged}, {@link #reopenFailed}, {@link #closed}, and the {@code scan*}, {@code commit*},
 * {@code terms*} and {@code postings*} methods.
 *
 * <p>While an action that it waits for runs, the app is {@linkplain #busy() busy} and takes no keys
 * but Ctrl+C: the Rust TUI blocked on its calls, so no key came in between.
 *
 * <p>The Rust TUI got each reply before the next key; here a reply can come late, after the user
 * moved on. So each term scan has an id, a reply for a scan that is no longer the running one is
 * ignored, and a job that started for a cancelled scan is cancelled as soon as its id is known.
 *
 * <p>This is ADR 0034's port. The screens that aren't ported yet show what they will be.
 */
public final class App {

    /** The start screen's footer: the app's keys, on one line of 80 columns. */
    private static final Keys START_KEYS = Keys.builder()
            .key(APP, "q", "quit")
            .key(APP, "o", "open")
            .key(APP, "6", "analysis")
            .key(APP, "X", "jars")
            .key(APP, "D", "runtimes")
            .key(APP, "L", "log")
            .key(APP, "T", "theme")
            .key(APP, "?", "keys")
            .build();

    /** The footer of an index opened without a reader, on the screens that need one. */
    private static final Keys NO_READER_KEYS = Keys.builder()
            .key(APP, "q", "quit")
            .key(APP, "o", "open")
            .key(APP, "c", "close")
            .key(APP, "1-7", "screen")
            .key(APP, "?", "keys")
            .build();

    private static final String INDEXES = " indexes";

    /** The major of the Lucene that reads the newest indexes, leia-lucene10's (ADR 0071). */
    static final int NEWEST_LUCENE_MAJOR = 10;

    private final VersionResult version;

    /** The directory that {@code ~} stands for in the prompt. */
    private final @Nullable Path home;

    /** The recently opened paths, for the prompt (ADR 0020). */
    private final History history;

    /** The {@code Directory} the next prompt opens with: {@code --directory}, then the last one chosen. */
    private DirectoryImpl directory;

    /** What is open, or null. */
    private @Nullable Opened opened;

    /** The overview of the open index; null without one, or without a reader. */
    private @Nullable Overview overview;

    /** The commits screen of the open index, with or without a reader; null without one. */
    private @Nullable Commits commits;

    /** The terms screen of the open index; null without one, or without a reader. */
    private @Nullable Terms terms;

    /** The documents screen of the open index; null without one, or without a reader. */
    private @Nullable Documents documents;

    /** The format of each point field, which the terms and documents screens share (ADR 0041). */
    private PointFormats pointFormats = new PointFormats();

    /** The search screen of the open index; null without one, or without a reader. */
    private @Nullable Search search;

    /** The check screen of the open path, with or without a reader; null without one. */
    private @Nullable Check check;

    /** The analysis screen, which needs no index; its analyzer is kept when another index is opened. */
    private final Analysis analysis = new Analysis();

    /** Calls of the analysis screen whose reply is still to come. */
    private int analysisCalls;

    /** Document fetches (documents, stored values, term vectors, positions) whose reply is still to come. */
    private int documentFetches;

    /** How many top terms a scan asks for; kept when another index is opened. */
    private int topN = Overview.DEFAULT_TOP_TERMS;

    /** The overview's operations, held keys and fetches (ADR 0140). */
    private final ScreenCalls overviewCalls = new ScreenCalls();

    /** The terms screen's operations, held keys and fetches (ADR 0140). */
    private final ScreenCalls termsCalls = new ScreenCalls();

    /** The text of the seek prompt to send once the terms screen's operation before is answered; null if none waits. */
    private @Nullable String termsSeek;

    /**
     * Whether a step of the documents screen through a term's postings waits for the terms screen's
     * session, which shows the document stepped to once its page is in.
     */
    private boolean termsStepping;

    /** The posting the step started from: its place among the term's postings, or -1. */
    private int termsStepFrom = -1;

    /** The filter of the documents screen last handed to the terms screen's session; null for none. */
    private @Nullable Long termsFilter;

    /** The id of the next mark of the terms screen (ADR 0141). */
    private long nextTermsMark = 1;

    /** What goes to the backend before the action that a key or reply returns, such as a mark of the terms screen. */
    private final List<Action> queued = new ArrayList<>();

    /** The screen shown; kept when another index is opened. */
    private Screen screen = Screen.OVERVIEW;

    /** How many jumps Backspace can retrace at most (ADR 0052). */
    private static final int BACK_DEPTH = 16;

    /** Rows above the logo on the about screen. */
    private static final int ABOUT_PADDING_TOP = 1;

    /** Columns left of the logo on the about screen. */
    private static final int ABOUT_PADDING_LEFT = 2;

    /**
     * The screens that the jumps to the shown one came from, the last one first (ADR 0052), with
     * where the jumps left them (ADR 0053). A number key, an open and a close forget them.
     */
    private final Deque<Back> back = new ArrayDeque<>();

    /**
     * A screen that a jump came from, with where the jump left the terms, documents, search and
     * commits screens (ADR 0053, ADR 0054): the terms screen when it was left, or when the document
     * left steps through its postings; the search screen likewise, when the document steps through
     * its hits; the documents and commits screens when they were left. A reopen drops the marks.
     */
    private record Back(
            Screen screen,
            @Nullable Long terms,
            DocumentsModel.@Nullable Mark documents,
            SearchModel.@Nullable Mark search,
            Commits.@Nullable Mark commits) {

        Back withoutMarks() {
            return new Back(screen, null, null, null, null);
        }
    }

    /** The open-index prompt, or null. */
    private @Nullable PathPrompt prompt;

    /** What the last reopen came to, on the tab line until the next key; or null. */
    private @Nullable Notice notice;

    /**
     * The path of a prompt that was closed after it failed to open it: the next prompt starts from
     * it, so that it can be tried again once a jar is added (ADR 0024). Or null.
     */
    private @Nullable String failedPath;

    /** The default folder of jars, and whether its jars were loaded (ADR 0024). */
    private DefaultJars defaultJars = DefaultJars.none();

    private Themes themes = Themes.bundled();
    private ThemeFile themeFile = ThemeFile.none();

    private RuntimesDirs runtimeFolders = RuntimesDirs.none();

    /** The runtime jars leia knows and which of them are loaded (ADR 0072); null until they are known. */
    private @Nullable GetRuntimesResult runtimes;

    /** The jars popup, while it is open; or null. */
    private @Nullable JarsPopup jars;

    /** The window that downloads runtimes (ADR 0080), while it is open; or null. */
    private @Nullable RuntimeWindow runtimeWindow;
    /** The window of {@code W}: a copy of the open index in a newer Lucene (ADR 0134). */
    private @Nullable ConvertWindow convertWindow;

    /** The last records of the log (ADR 0087). */
    private LogBuffer log = LogBuffer.detached();

    /** The log window, while it is open; or null. */
    private @Nullable LogWindow logWindow;

    /** The about window, while it is open; or null. */
    private @Nullable AboutWindow aboutWindow;

    /** The menu that {@code g} opened, which takes the next key (ADR 0120); null while closed. */
    private @Nullable GoMenu goMenu;

    /** The level the log window shows; it outlasts the window. */
    private Level logFilter = log.logged();

    /** Where the log is written to, for the about screen; empty if it is dropped. */
    private @Nullable Path logFile;

    /** Whether an open, reopen or close runs. */
    private boolean busy;

    /** The directory that a relative export path is resolved against. */
    private @Nullable Path cwd;

    /** Where to export the terms of a field (ADR 0022) or a document (ADR 0030) to, while it is asked; or null. */
    private @Nullable ExportPrompt exportPrompt;

    /**
     * The export that runs, or null. There is at most one. Each has an id, so that a reply for an
     * export that was stopped or forgotten is dropped, and a job that starts for one is cancelled.
     */
    private sealed interface RunningExport {
        long id();
    }

    /**
     * The terms of a field, written by the backend (ADR 0022).
     *
     * @param jobId null until the backend has started the job
     */
    private record TermsExport(
            long id, String field, @Nullable Long jobId, long termsWritten) implements RunningExport {}

    /**
     * A document, exported by leia-client (ADR 0030, ADR 0126): fetched, rebuilt, put together and
     * written or copied. The prompt says "Exporting…" until the rebuild runs, or the export ends.
     *
     * @param job null until the session has started it
     */
    private record DocumentExporting(
            long id, int docId, @Nullable ExportJob job) implements RunningExport {}

    private @Nullable RunningExport export;

    /** The id of the next export. */
    private long nextExportId = 1;

    public App(VersionResult version, @Nullable Path home, History history, DirectoryImpl directory) {
        this.version = version;
        this.home = home;
        this.history = history;
        this.directory = directory;
    }

    /** Resolves relative export paths against {@code cwd}. */
    public App withCwd(Path cwd) {
        this.cwd = cwd;
        return this;
    }

    /** The jars popup shows the default folder, and marks the jars that came from it. */
    public App withDefaultJars(DefaultJars defaultJars) {
        this.defaultJars = defaultJars;
        return this;
    }

    /**
     * {@code T} on the start screen cycles {@code themes} and saves the theme it switches to in
     * {@code themeFile} (ADR 0095, ADR 0096).
     */
    public App withThemes(Themes themes, ThemeFile themeFile) {
        this.themes = themes;
        this.themeFile = themeFile;
        if (!themes.leftOut().isEmpty()) {
            notice = new Notice.ThemesLeftOut(
                    themes.leftOut().stream().map(Themes.LeftOut::reason).toList());
        }
        return this;
    }

    /** The jars popup shows the folder of runtimes (ADR 0044), and marks the jars that came from it. */
    public App withRuntimeFolders(RuntimesDirs runtimeFolders) {
        this.runtimeFolders = runtimeFolders;
        return this;
    }

    /**
     * The log window shows the records of {@code log}, from the level it logs at, and the about
     * screen says that {@code file} has them too.
     */
    public App withLog(LogBuffer log, @Nullable Path file) {
        this.log = log;
        this.logFilter = log.logged();
        this.logFile = file;
        return this;
    }

    /** The about screen says which runtimes are loaded, and why the others aren't (ADR 0072, ADR 0073). */
    public void runtimesLoaded(GetRuntimesResult runtimes) {
        this.runtimes = runtimes;
    }

    /** The {@code Directory} the next open uses. */
    public DirectoryImpl directory() {
        return directory;
    }

    public boolean hasIndex() {
        return opened != null;
    }

    /** Whether an open, reopen or close runs: then no key but Ctrl+C does anything. */
    public boolean busy() {
        return busy;
    }

    private PathPrompt pathPrompt(String input) {
        return new PathPrompt(input, home).withRecent(history.paths()).withDirectory(directory);
    }

    /**
     * Shows {@code path} being opened with {@code mode}, for an open that no key started (the
     * command line's path).
     */
    public void opening(String path, OpenMode mode) {
        prompt = pathPrompt(path).withMode(mode);
        prompt.setBusy();
        busy = true;
    }

    /**
     * Shows the new index, opened with a reader, and the index directories left out of it, with an
     * overview without a session: for the tests, which open an index without a client.
     */
    Optional<Action> opened(GetIndexStatsResult stats, List<SkippedIndex> skipped) {
        return opened(stats, skipped, Feature.all(), "");
    }

    /** As {@link #opened(GetIndexStatsResult, List)}, for an index that can do only {@code features}. */
    Optional<Action> opened(
            GetIndexStatsResult stats, List<SkippedIndex> skipped, Set<Feature> features, String luceneRuntime) {
        return opened(stats, skipped, features, luceneRuntime, null);
    }

    /** As {@link #opened(GetIndexStatsResult, List, Set, String)}, for an index that a server's Lucene reads. */
    Optional<Action> opened(
            GetIndexStatsResult stats,
            List<SkippedIndex> skipped,
            Set<Feature> features,
            String luceneRuntime,
            @Nullable String server) {
        return opened(OverviewViews.initial(0, stats, skipped, topN), features, luceneRuntime, server);
    }

    /**
     * Shows the new index, opened with a reader, through the first view of its overview's screen
     * session (ADR 0140), with the index directories left out of it. The backend stopped the jobs of
     * the previous one, whose session ended. The index can do only {@code features}: one that an old
     * Lucene reads, whose version is {@code luceneRuntime} (ADR 0044), or the Lucene of {@code
     * server}, an Elasticsearch or OpenSearch installation (ADR 0090), which the tab line names with
     * it. The screens it can't show are refused, and the overview is shown if the shown screen is one
     * of them. Returns what the shown screen has to fetch first.
     */
    public Optional<Action> opened(
            OverviewView view, Set<Feature> features, String luceneRuntime, @Nullable String server) {
        GetIndexStatsResult stats = view.stats();
        List<SkippedIndex> skipped = view.skipped();
        history.add(stats.path());
        overview = new Overview(view);
        forgetOverviewCalls();
        opened = new Opened(
                stats.path(),
                false,
                directory,
                stats.indexes().stream().map(IndexCommitStats::path).toList(),
                skipped.stream().map(SkippedIndex::path).toList(),
                features,
                readByTheNewestLucene(luceneRuntime) && server == null
                        ? null
                        : "Lucene " + stats.indexes().getFirst().createdVersionMajor() + ".x, read with "
                                + luceneRuntime
                                + (server == null ? "" : " (" + server + ")"));
        if (!supports(screen)) {
            screen = Screen.OVERVIEW;
        }
        back.clear();
        commits = new Commits(indexNames(opened), true);
        check = new Check(stats.path(), opened.supports(Feature.CHECK_LEVELS), opened.supports(Feature.CHECK_THREADS));
        pointFormats = new PointFormats();
        terms = new Terms(opened.features()).withPointFormats(pointFormats);
        forgetTermsCalls();
        documents = newDocuments(stats, opened);
        analysis.indexChanged(indexedFields(stats), autoStopWordsReason(), false);
        search = newSearch(stats);
        prompt = null;
        forgetExport();
        busy = false;
        return initialRequest();
    }

    /** The search screen of {@code stats}, which parses with the analysis screen's analyzer. */
    private Search newSearch(GetIndexStatsResult stats) {
        Search fresh = new Search(stats.fields(), stats.maxDoc())
                .withFeatures(Objects.requireNonNull(opened).features());
        fresh.setAnalyzer(analysis.settings());
        return fresh;
    }

    /** The fields as far as they make up the schema: without their term statistics. */
    private static List<IndexField> schema(List<IndexField> fields) {
        return fields.stream()
                .map(field -> new IndexField(
                        field.name(),
                        field.number(),
                        field.indexOptions(),
                        field.hasNorms(),
                        field.hasPayloads(),
                        field.hasTermVectors(),
                        field.docValuesType(),
                        field.pointDimensionCount(),
                        field.pointNumBytes(),
                        field.vectorDimension(),
                        field.vectorEncoding(),
                        field.vectorSimilarity(),
                        Optional.empty()))
                .toList();
    }

    /**
     * Shows the index opened without a reader (ADR 0021): only the commits and check screens work,
     * and the commits are shown unless the analysis or check screen is. The backend stopped the jobs
     * of the previous index. Returns what the shown screen has to fetch first.
     */
    public Optional<Action> openedWithoutReader(OpenIndexResult result) {
        history.add(result.path());
        overview = null;
        forgetOverviewCalls();
        terms = null;
        forgetTermsCalls();
        documents = null;
        search = null;
        opened = new Opened(
                result.path(),
                true,
                directory,
                result.indexes().stream().map(IndexEntry::path).toList(),
                result.skipped().stream().map(SkippedIndex::path).toList(),
                result.features(),
                null);
        commits = new Commits(indexNames(opened), false);
        check = new Check(result.path(), opened.supports(Feature.CHECK_LEVELS), opened.supports(Feature.CHECK_THREADS));
        analysis.indexChanged(List.of(), autoStopWordsReason(), false);
        if (screen != Screen.ANALYSIS && screen != Screen.CHECK) {
            screen = Screen.COMMITS;
        }
        back.clear();
        prompt = null;
        forgetExport();
        busy = false;
        return initialRequest();
    }

    /**
     * Shows the reopened index (ADR 0019) where the user was. The backend stopped the jobs of the old
     * index, and forgot the filter, which {@link #rebuildFilter} builds again. The screens offer what
     * {@code features} allow: on an index that a runtime reads, a new commit can add fields with doc
     * values, points or KNN vectors (ADR 0060). Returns what the shown screen has to fetch first.
     */
    Optional<Action> reopened(GetIndexStatsResult stats, Set<Feature> features) {
        if (overview == null) {
            return opened(stats, List.of());
        }
        return reopened(
                OverviewViews.initial(
                        overview.session(),
                        stats,
                        overview.view().skipped(),
                        overview.view().topN()),
                features);
    }

    /**
     * Shows the reopened index (ADR 0019) where the user was, through the view of the overview's
     * session, which took the new statistics, kept its sort and selection and dropped its scans (ADR
     * 0140). The backend stopped the jobs of the old index, and forgot the filter, which {@link
     * #rebuildFilter} builds again. The screens offer what {@code features} allow: on an index that a
     * runtime reads, a new commit can add fields with doc values, points or KNN vectors (ADR 0060).
     * Returns what the shown screen has to fetch first.
     */
    public Optional<Action> reopened(OverviewView view, Set<Feature> features) {
        GetIndexStatsResult stats = view.stats();
        if (overview == null) {
            return opened(view, features, "", null);
        }
        List<IndexCommitStats> indexes = stats.indexes();
        String reopened;
        if (indexes.size() == 1) {
            reopened = indexes.getFirst().segmentsFile();
        } else {
            List<IndexCommitStats> old = overview.stats().indexes();
            int changed = 0;
            for (int i = 0; i < Math.min(indexes.size(), old.size()); i++) {
                if (!indexes.get(i).segmentsFile().equals(old.get(i).segmentsFile())) {
                    changed++;
                }
            }
            reopened = changed + " of " + indexes.size() + INDEXES;
        }
        // Before anything below reads it.
        opened = new Opened(
                Objects.requireNonNull(opened).path(),
                false,
                opened.directory(),
                indexes.stream().map(IndexCommitStats::path).toList(),
                opened.skipped(),
                features,
                opened.oldLucene());
        // A commit that dropped the last field with points, say, leaves a screen without its feature.
        if (!supports(screen)) {
            screen = Screen.OVERVIEW;
        }
        boolean sameFields = schema(overview.stats().fields()).equals(schema(stats.fields()));
        analysis.indexChanged(indexedFields(stats), autoStopWordsReason(), true);
        search = search != null
                ? search.reopened(stats.fields(), stats.maxDoc(), sameFields).withFeatures(features)
                : newSearch(stats);
        overview = overview.reopened(view);
        forgetOverviewCalls();
        // The terms screen's session took the new fields itself, and notifies its view (ADR 0140).
        terms = terms != null ? terms.withFeatures(features) : new Terms(features).withPointFormats(pointFormats);
        termsCalls.dropHeld();
        termsStepping = false;
        commits = new Commits(indexNames(opened), true);
        documents = documents != null
                ? documents
                        .reopened(stats.fields(), stats.maxDoc(), segmentStarts(stats))
                        .withFeatures(features)
                : newDocuments(stats, opened);
        syncTermsFilter();
        // The marks hold the old reader's terms, postings and documents: back shows the latest state.
        List<Back> jumps = back.stream().map(Back::withoutMarks).toList();
        back.clear();
        back.addAll(jumps);
        if (check != null) {
            check.stoppedByReopen();
        }
        if (export != null) {
            reopened += "; export stopped";
        }
        forgetExport();
        if (documents.filterToRebuild().isPresent()) {
            reopened += "; rebuilding the filter";
        }
        notice = new Notice.Reopened(reopened);
        busy = false;
        return initialRequest().or(this::fetchOverview);
    }

    /** The documents screen of {@code stats}, which says which index directory a document is in. */
    private Documents newDocuments(GetIndexStatsResult stats, Opened opened) {
        List<String> names = indexNames(opened);
        List<DocumentsModel.IndexStart> starts = new ArrayList<>();
        for (int i = 0; i < Math.min(names.size(), stats.indexes().size()); i++) {
            IndexCommitStats index = stats.indexes().get(i);
            starts.add(new DocumentsModel.IndexStart(index.docBase(), names.get(i), index.createdVersionMajor()));
        }
        return new Documents(stats.fields(), stats.maxDoc())
                .withIndexes(starts)
                .withSegments(segmentStarts(stats))
                .withPointFormats(pointFormats)
                .withFeatures(opened.features());
    }

    /** The open reader's segments of every index directory, in document order (ADR 0051). */
    private static List<DocumentsModel.SegmentStart> segmentStarts(GetIndexStatsResult stats) {
        List<DocumentsModel.SegmentStart> segments = new ArrayList<>();
        for (int i = 0; i < stats.indexes().size(); i++) {
            for (ReaderSegment segment : stats.indexes().get(i).segments()) {
                segments.add(new DocumentsModel.SegmentStart(
                        i, segment.name(), segment.docBase(), segment.maxDoc(), segment.numDocs()));
            }
        }
        return segments;
    }

    /** The index has no newer commit; everything stays as it is. */
    public void reopenUnchanged(ReopenIndexResult result) {
        List<IndexEntry> indexes = result.indexes();
        notice = new Notice.Unchanged(
                indexes.size() == 1
                        ? indexes.getFirst()
                                .reader()
                                .map(ReaderInfo::segmentsFile)
                                .orElse("")
                        : indexes.size() + INDEXES);
        busy = false;
    }

    /** The open index stays open, and is shown as it was. */
    public void reopenFailed(String error) {
        notice = new Notice.Failed(error);
        busy = false;
    }

    /**
     * Shows {@code error} in the prompt, which keeps the path, so it can be corrected. If {@code
     * noReaderHelps}, it says that opening without a reader may still show the commits (ADR 0021).
     */
    public void openFailed(String error, boolean noReaderHelps) {
        if (prompt == null) {
            prompt = pathPrompt("");
        }
        if (noReaderHelps) {
            prompt.setErrorOfferingNoReader(error);
        } else {
            prompt.setError(error);
        }
        busy = false;
    }

    /** The backend stopped the jobs of the closed index. */
    public void closed() {
        analysis.indexChanged(List.of(), AutoStopWordsForm.NO_INDEX, false);
        opened = null;
        overview = null;
        forgetOverviewCalls();
        commits = null;
        check = null;
        terms = null;
        forgetTermsCalls();
        documents = null;
        search = null;
        forgetExport();
        back.clear();
        busy = false;
    }

    /** The index directories as the screens show them: below the opened path (Rust's {@code index_names}). */
    private static List<String> indexNames(Opened opened) {
        return opened.indexes().stream()
                .map(index -> IndexFormat.relative(opened.path(), index))
                .toList();
    }

    /** What the shown screen has to fetch first, if anything. */
    private Optional<Action> initialRequest() {
        if (screen == Screen.COMMITS && commits != null) {
            return commits.initialRequest().flatMap(this::commitsAction);
        }
        if (screen == Screen.DOCUMENTS && documents != null) {
            return documentsAction(documents.initialRequest().orElse(null));
        }
        if (screen == Screen.ANALYSIS) {
            return analysisAction(analysis.initialRequest().orElse(null));
        }
        if (screen == Screen.CHECK && check != null) {
            return check.initialRequest().flatMap(this::checkAction);
        }
        return Optional.empty();
    }

    /** Turns what the check screen needs into an action. */
    private Optional<Action> checkAction(CheckModel.Request request) {
        return switch (request) {
            case CheckModel.Request.Start start ->
                Optional.of(new Action.StartCheck(start.checkId(), start.level(), start.threads(), start.only()));
            case CheckModel.Request.LoadTargets _ -> Optional.of(new Action.LoadCheckTargets());
            case CheckModel.Request.Unsupported unsupported -> {
                // Not reason(): an index without a reader may lack levels too.
                notice = new Notice.NotSupported(unsupported.what(), "not for " + oldLucene());
                yield Optional.empty();
            }
        };
    }

    /**
     * Turns what the analysis screen needs into an action. The search screen then has the analysis
     * screen's analysis, which a key may have changed, such as dropping a field's analyzer or the
     * auto stop words (ADR 0039).
     */
    private Optional<Action> analysisAction(AnalysisModel.@Nullable Request request) {
        syncAnalyzer();
        if (request == null) {
            return Optional.empty();
        }
        return Optional.of(
                switch (request) {
                    case AnalysisModel.Request.Components _ -> {
                        analysisCalls++;
                        yield new Action.LoadAnalysisComponents();
                    }
                    case AnalysisModel.Request.Analyze analyze -> {
                        analysisCalls++;
                        yield new Action.Analyze(analyze.params());
                    }
                    case AnalysisModel.Request.StartAutoStopWords start ->
                        new Action.StartAutoStopWords(start.id(), start.params());
                    case AnalysisModel.Request.CancelAutoStopWords cancel ->
                        new Action.CancelAutoStopWords(cancel.jobId());
                });
    }

    /** The search screen parses and likes with the analysis screen's analysis. */
    private void syncAnalyzer() {
        if (search != null) {
            search.setAnalyzer(analysis.settings());
        }
    }

    /** The job of the search for auto stop words {@code id} has started (ADR 0039). */
    public Optional<Action> autoStopWordsStarted(long id, long jobId) {
        return analysisAction(analysis.autoStopWordsStarted(id, jobId).orElse(null));
    }

    public void autoStopWordsProgress(long id, GetAutoStopWordsResult result) {
        analysis.autoStopWordsProgress(id, result);
        syncAnalyzer();
    }

    public void autoStopWordsFailed(long id, String error) {
        analysis.autoStopWordsFailed(id, error);
    }

    /** The indexed fields of {@code stats}, which the analysis screen offers (ADR 0039). */
    private static List<String> indexedFields(GetIndexStatsResult stats) {
        return stats.fields().stream()
                .filter(field -> field.indexOptions() != IndexOptions.NONE)
                .map(IndexField::name)
                .toList();
    }

    public void componentsLoaded(GetAnalysisComponentsResult components) {
        analysisCalls--;
        analysis.componentsLoaded(components);
    }

    public void componentsFailed(String error) {
        analysisCalls--;
        analysis.componentsFailed(error);
    }

    /** No loaded runtime has analysis (ADR 0071): {@code getAnalysisComponents} is {@code NOT_SUPPORTED}. */
    public void noAnalysis() {
        analysisCalls--;
        analysis.noAnalysis();
    }

    /** Whether the analysis screen waits for a reply. */
    boolean analyzing() {
        return analysisCalls > 0;
    }

    public void jarsLoaded(List<String> loaded) {
        if (jars != null) {
            jars.jarsLoaded(loaded);
        }
    }

    public void jarsFailed(String error) {
        if (jars != null) {
            jars.jarsFailed(error);
        }
    }

    /**
     * Shows what the jars added. Returns the analysis components to fetch again if new jars were
     * loaded and the components had been fetched: the jars may have added some.
     */
    public Optional<Action> jarsAdded(AddJarsResult result) {
        if (jars != null) {
            jars.added(result);
        }
        if (result.jars().isEmpty() || !analysis.hasComponents()) {
            return Optional.empty();
        }
        return analysisAction(new AnalysisModel.Request.Components());
    }

    public void addJarsFailed(String error) {
        if (jars != null) {
            jars.addFailed(error);
        }
    }

    /** Whether the jars popup waits for the jars to be listed or added. */
    boolean jarsWaiting() {
        return jars != null && jars.waiting();
    }

    /**
     * What {@code install} found for the runtimes of {@link Action.PlanRuntimes}: {@code plan} for
     * those to offer, {@code present} for those that are only shown.
     */
    public void runtimesPlanned(
            RuntimeInstall install, RuntimeInstall.Plan plan, List<RuntimeInstall.RuntimePlan> present) {
        runtimesPlanned(install, plan, present, List.of());
    }

    /** {@link #runtimesPlanned}, with the mirrors that were left out and why (ADR 0124). */
    public void runtimesPlanned(
            RuntimeInstall install,
            RuntimeInstall.Plan plan,
            List<RuntimeInstall.RuntimePlan> present,
            List<String> mirrorProblems) {
        runtimesPlanned(install, plan, present, List.of(), mirrorProblems);
    }

    /**
     * {@link #runtimesPlanned}, with the unused files of {@code runtimes/} that the window proposes
     * to remove (ADR 0133).
     */
    public void runtimesPlanned(
            RuntimeInstall install,
            RuntimeInstall.Plan plan,
            List<RuntimeInstall.RuntimePlan> present,
            List<RuntimeInstall.Unused> unused,
            List<String> mirrorProblems) {
        if (runtimeWindow != null) {
            runtimeWindow.planned(install, plan, present, unused, mirrorProblems);
        }
    }

    public void runtimesPlanFailed(String message) {
        if (runtimeWindow != null) {
            runtimeWindow.planFailed(message);
        }
    }

    /**
     * The download has ended. Returns {@link Action.LoadRuntimes} if a runtime was installed, so that
     * the backend loads it (ADR 0080).
     */
    public Optional<Action> runtimesInstalled(RuntimeInstall.Outcome outcome) {
        // The window takes no Esc while it installs, so it is still open.
        if (runtimeWindow != null && runtimeWindow.finished(outcome)) {
            return Optional.of(new Action.LoadRuntimes());
        }
        return Optional.empty();
    }

    /** What the backend made of the new runtimes; the about screen shows their states now. */
    public void runtimesReloaded(LoadRuntimesResult result) {
        runtimes = new GetRuntimesResult(result.runtimes(), runtimes == null ? List.of() : runtimes.servers());
        if (runtimeWindow != null) {
            runtimeWindow.loaded(result);
        }
    }

    public void reloadRuntimesFailed(String message) {
        if (runtimeWindow != null) {
            runtimeWindow.loadFailed(message);
        }
    }

    /** Whether the window that downloads runtimes shows something that moves. */
    boolean animating() {
        return runtimeWindow != null && runtimeWindow.animating();
    }

    /** A tick of the UI's clock; returns whether something moved, so that the screen is drawn again. */
    boolean tick() {
        boolean logged = documentExportTick() || (logWindow != null && logWindow.changed());
        if (runtimeWindow == null) {
            return logged;
        }
        runtimeWindow.tick();
        return runtimeWindow.animating() || logged;
    }

    /**
     * Follows a document export that runs (ADR 0126): its prompt closes once the rebuild runs, as a
     * terms export's does once its job runs. Returns whether one runs, whose progress the tab line
     * shows.
     */
    private boolean documentExportTick() {
        if (!(export instanceof DocumentExporting exporting) || exporting.job() == null) {
            return false;
        }
        if (exportPrompt != null && exporting.job().snapshot().state() == ExportJob.State.REBUILDING) {
            exportPrompt = null;
        }
        return true;
    }

    /**
     * {@code D} on the start screen: opens the window that downloads runtimes (ADR 0080), for the
     * runtimes that are missing or incomplete. Those are never loaded, so no jar that is open gets
     * written. A loaded, refused or restart one is planned only to be shown, apart from the install's
     * plan, so that the install never sees it (ADR 0081).
     */
    private Optional<Action> openRuntimeWindow() {
        if (runtimeFolders.dir().isEmpty()) {
            notice = new Notice.CannotDownload("leia doesn't run from leia.jar, so it has no runtimes folder");
            return Optional.empty();
        }
        List<RuntimeFolder> states = runtimes == null ? List.of() : runtimes.runtimes();
        RuntimesModel.Split split = RuntimesModel.split(states);
        runtimeWindow = new RuntimeWindow(states);
        return Optional.of(new Action.PlanRuntimes(split.toDownload(), split.there()));
    }

    /**
     * Shows what the analyzer made of {@code text}. An analyzer that the builder applied is now the
     * current one. Returns the components to fetch if there are none yet, as when {@code a} on the
     * documents screen opened the screen.
     */
    public Optional<Action> analyzed(String text, AnalyzeResult result) {
        analysisCalls--;
        analysis.analyzed(text, result);
        return analysisAction(analysis.initialRequest().orElse(null));
    }

    public Optional<Action> analyzeFailed(String error) {
        analysisCalls--;
        analysis.analyzeFailed(error);
        return analysisAction(analysis.initialRequest().orElse(null));
    }

    /**
     * Turns what the commits screen needs into an action; a segment's documents switch to the
     * documents screen, pinned to the segment (ADR 0051), if the open reader has it.
     */
    private Optional<Action> commitsAction(CommitsModel.Request request) {
        return switch (request) {
            case CommitsModel.Request.LoadList list -> Optional.of(new Action.LoadCommits(list.index()));
            case CommitsModel.Request.LoadCommit commit ->
                Optional.of(new Action.LoadCommit(commit.index(), commit.generation()));
            case CommitsModel.Request.ShowDocuments show -> {
                if (documents == null) {
                    yield Optional.<Action>empty();
                }
                Optional<DocumentsModel.SegmentStart> segment = documents.segment(show.index(), show.segment());
                if (segment.isEmpty()) {
                    // A segment of an older commit, merged away since.
                    notice = new Notice.NotOpened(show.segment());
                    yield Optional.<Action>empty();
                }
                jump(Screen.DOCUMENTS);
                yield documentsAction(documents.showSegment(segment.get()));
            }
        };
    }

    /** Shows the commits of the index directory at {@code index}. Returns the selected commit to fetch. */
    public Optional<Action> commitsLoaded(int index, GetCommitsResult result) {
        return commits == null
                ? Optional.empty()
                : commits.commitsLoaded(index, result).flatMap(this::commitsAction);
    }

    public void commitsFailed(int index, String error) {
        if (commits != null) {
            commits.commitsFailed(index, error);
        }
    }

    public void commitLoaded(int index, long generation, GetCommitResult result) {
        if (commits != null) {
            commits.commitLoaded(index, generation, result);
        }
    }

    public void commitFailed(int index, long generation, String error) {
        if (commits != null) {
            commits.commitFailed(index, generation, error);
        }
    }

    /** Whether the terms screen's keys wait: for an operation's answer, or for its session's tree or graphs. */
    private boolean termsWaiting() {
        return termsCalls.waiting() || terms == null || terms.waiting();
    }

    /**
     * What the terms screen does with a key that isn't one of the app's (ADR 0140). While an operation
     * of its session waits for its answer, or the selected row's tree or graphs are fetched, the key
     * waits too; the seek prompt takes its keys at once.
     */
    private Optional<Action> termsKey(KeyEvent key) {
        Terms shown = Objects.requireNonNull(terms);
        if (!shown.prompting() && termsWaiting()) {
            termsCalls.hold(key);
            return Optional.empty();
        }
        return termsInput(shown.handleKey(key).orElse(null));
    }

    /** Turns what a key on the terms screen asks for into an operation of its session, or a jump. */
    private Optional<Action> termsInput(Terms.@Nullable Input input) {
        Terms shown = Objects.requireNonNull(terms);
        long session = shown.session();
        return switch (input) {
            case null -> Optional.empty();
            case Terms.Input.Consumed _ -> Optional.empty();
            case Terms.Input.SelectRow select ->
                termsCall(new Action.SelectTermsRow(session, select.column(), select.row()));
            case Terms.Input.Focus focus -> termsCall(new Action.FocusTerms(session, focus.column()));
            case Terms.Input.Open _ -> termsCall(new Action.OpenTermsRow(session));
            case Terms.Input.WalkBack _ -> termsCall(new Action.WalkBackTerms(session));
            case Terms.Input.Seek seek -> {
                if (termsCalls.waiting()) {
                    // Only the latest text goes once the operation before is answered.
                    termsSeek = seek.text();
                    yield Optional.<Action>empty();
                }
                yield termsCall(new Action.SeekTerms(session, seek.text()));
            }
            case Terms.Input.Filter filter ->
                termsCall(new Action.FilterTerms(session, termsFilter, filter.onlyFiltered()));
            case Terms.Input.Export export -> {
                if (this.export != null) {
                    notice = new Notice.ExportRunning();
                } else {
                    exportPrompt = ExportPrompt.terms(export.field(), home, cwd);
                }
                yield Optional.<Action>empty();
            }
            case Terms.Input.Document document -> showTermsDocument(document.document(), document.hit());
            case Terms.Input.Search searched -> {
                if (search == null) {
                    yield Optional.<Action>empty();
                }
                jump(Screen.SEARCH);
                yield search.termQuery(searched.field(), searched.term()).flatMap(this::searchAction);
            }
            case Terms.Input.Unsupported unsupported -> notSupported(unsupported.what());
        };
    }

    /** Shows {@code document} on the documents screen, with {@code hit}, the posting that points at it, if one does. */
    private Optional<Action> showTermsDocument(TermsDocument document, @Nullable TermHit hit) {
        if (documents == null) {
            return Optional.empty();
        }
        if (document.kind() == TermsDocumentKind.POSTING && hit != null) {
            documents.showHit(hit);
        } else {
            documents.showPoint(document.field());
        }
        jump(Screen.DOCUMENTS);
        return loadDocument(document.docId());
    }

    /** {@code action}, an operation of the terms screen's session: its keys wait for its answer. */
    private Optional<Action> termsCall(Action action) {
        return Optional.of(termsCalls.call(action));
    }

    /** Queues {@code action}, an operation of the terms screen's session, to go before what the app returns. */
    private void queueTermsCall(Action action) {
        queued.add(termsCalls.call(action));
    }

    /** What goes to the backend before the action returned last, in order; taken once. */
    public List<Action> takeQueued() {
        List<Action> taken = List.copyOf(queued);
        queued.clear();
        return taken;
    }

    /** The terms screen's session started (ADR 0140): its first view. */
    public void termsStarted(TermsView view) {
        if (terms != null) {
            terms.show(view);
        }
    }

    /**
     * An operation of the terms screen's session answered its view (ADR 0140): shows it, finishes a
     * step of the documents screen, and takes the keys that waited for it, up to the next operation,
     * which it returns.
     */
    public Optional<Action> termsAnswered(TermsView view) {
        termsCalls.answered();
        return termsShown(view).or(this::fetchTerms);
    }

    /**
     * An operation of the terms screen's session failed: the keys that waited for it are dropped,
     * and the error, if any, is a notice; none for a session that ended meanwhile.
     */
    public Optional<Action> termsFailed(@Nullable String error) {
        termsCalls.failed();
        termsSeek = null;
        termsStepping = false;
        if (error != null) {
            notice = new Notice.Failed(error);
        }
        return Optional.empty();
    }

    /** The fetch of the terms screen's view answered: shows it, and fetches again if a newer one was announced meanwhile. */
    public Optional<Action> termsFetched(TermsView view) {
        termsCalls.fetched();
        return termsShown(view).or(this::fetchTerms);
    }

    /** The fetch of the terms screen's view failed, such as for a session that ended meanwhile. */
    public void termsFetchFailed() {
        termsCalls.fetched();
    }

    /** Shows {@code view}; then the document a step waited for, the seek that waited, or the keys that did. */
    private Optional<Action> termsShown(TermsView view) {
        if (terms == null) {
            return Optional.empty();
        }
        terms.show(view);
        TermsView shown = Objects.requireNonNull(terms.view());
        if (termsStepping && !shown.stepping()) {
            termsStepping = false;
            Optional<TermHit> hit = TermsViews.hit(shown);
            if (hit.isPresent() && hit.get().index() != termsStepFrom && documents != null) {
                documents.showHit(hit.get());
                return loadDocument(hit.get().docId());
            }
        }
        if (termsCalls.waiting()) {
            return Optional.empty();
        }
        String seek = termsSeek;
        if (seek != null) {
            termsSeek = null;
            return termsCall(new Action.SeekTerms(terms.session(), seek));
        }
        return replayTermsKeys();
    }

    /** The fetch of the terms screen's newest view, unless it is shown or fetched. */
    private Optional<Action> fetchTerms() {
        if (terms == null
                || terms.view() == null
                || !termsCalls.fetchDue(Objects.requireNonNull(terms.view()).version())) {
            return Optional.empty();
        }
        termsCalls.fetching();
        return Optional.of(new Action.FetchTerms(terms.session()));
    }

    /** Takes the keys that waited, until one asks for something, while the terms screen is shown. */
    private Optional<Action> replayTermsKeys() {
        while (!termsWaiting() && termsCalls.holding()) {
            KeyEvent key = Objects.requireNonNull(termsCalls.nextHeld());
            if (screen != Screen.TERMS || terms == null) {
                termsCalls.dropHeld();
                return Optional.empty();
            }
            Optional<Action> next = termsInput(terms.handleKey(key).orElse(null));
            if (next.isPresent()) {
                if (!termsCalls.waiting()) {
                    // Another screen's action: the terms screen's keys after it are gone.
                    termsCalls.dropHeld();
                }
                return next;
            }
        }
        return Optional.empty();
    }

    /** Forgets the operations, held keys and fetches of the terms screen before, as its session went. */
    private void forgetTermsCalls() {
        termsCalls.forget();
        termsSeek = null;
        termsStepping = false;
        termsFilter = null;
    }

    /** Steps through the postings of the shown term, as the documents screen's {@code [} and {@code ]} do. */
    private Optional<Action> stepTerms(boolean forward) {
        if (terms == null || terms.view() == null) {
            return Optional.empty();
        }
        termsStepping = true;
        termsStepFrom = TermsViews.hit(Objects.requireNonNull(terms.view()))
                .map(TermHit::index)
                .orElse(-1);
        return termsCall(new Action.StepTermsPosting(terms.session(), forward));
    }

    /** Shows {@code field}'s row of {@code kind} on the terms screen, as another screen asks (ADR 0052). */
    private Optional<Action> showTerms(String field, TermsRowKind kind, @Nullable BytesValue term) {
        if (terms == null || terms.view() == null) {
            return Optional.empty();
        }
        jump(Screen.TERMS);
        terms.closePrompt();
        termsCalls.dropHeld();
        return termsCall(new Action.ShowTermsField(terms.session(), field, kind, term));
    }

    /**
     * Turns what the search screen needs into an action; a document or value to show, or a filter to
     * browse, switches to the documents screen.
     */
    private Optional<Action> searchAction(SearchModel.Request request) {
        return switch (request) {
            case SearchModel.Request.Start start ->
                Optional.of(new Action.StartSearch(start.searchId(), start.params(), start.cancel()));
            case SearchModel.Request.Explain explain ->
                Optional.of(new Action.StartExplain(explain.explainId(), explain.params(), explain.cancel()));
            case SearchModel.Request.Highlight highlight ->
                Optional.of(new Action.StartHighlight(highlight.highlightId(), highlight.params(), highlight.cancel()));
            case SearchModel.Request.StoredScan storedScan ->
                Optional.of(new Action.StartStoredScan(storedScan.scanId(), storedScan.params(), storedScan.cancel()));
            case SearchModel.Request.Recall recall ->
                Optional.of(new Action.StartKnnRecall(recall.recallId(), recall.params(), recall.cancel()));
            case SearchModel.Request.Cancel cancel -> Optional.of(new Action.CancelSearch(cancel.jobs()));
            case SearchModel.Request.Filter filter -> startFilter(filter.label(), filter.params(), filter.startDoc());
            case SearchModel.Request.Document document -> {
                if (documents == null) {
                    yield Optional.<Action>empty();
                }
                documents.showSearchHit(
                        document.docId(),
                        Objects.requireNonNull(search).matchesQuery().orElse(null));
                jump(Screen.DOCUMENTS);
                yield loadDocument(document.docId());
            }
            case SearchModel.Request.View view -> {
                if (documents == null) {
                    yield Optional.<Action>empty();
                }
                documents.showSearchHit(
                        view.docId(),
                        Objects.requireNonNull(search).matchesQuery().orElse(null));
                jump(Screen.DOCUMENTS);
                Optional<Action> action = documentsAction(documents
                        .viewMatches(view.docId(), view.field(), view.index(), view.spans(), view.matchCount())
                        .orElse(null));
                documents.forgetUnsentMatches();
                yield action;
            }
            case SearchModel.Request.Unsupported unsupported -> notSupported(unsupported.what());
        };
    }

    /** Whether the search screen runs a search, an explanation or a regex scan. */
    boolean searching() {
        return search != null && search.running();
    }

    private static Optional<Action> cancelSearchJob(@Nullable Long job) {
        return job != null ? Optional.of(new Action.CancelSearch(List.of(job))) : Optional.empty();
    }

    /** The job of search {@code searchId} has started; the job of a search that is gone is cancelled. */
    public Optional<Action> searchStarted(long searchId, long jobId) {
        return cancelSearchJob(
                search == null ? Long.valueOf(jobId) : Optionals.orNull(search.searchStarted(searchId, jobId)));
    }

    /** Shows the progress of search {@code searchId}, or its hits. Returns the next page to fetch, or the document to step to. */
    public Optional<Action> searchProgress(long searchId, GetSearchResult result) {
        return search == null
                ? Optional.empty()
                : search.searchProgress(searchId, result).flatMap(this::searchAction);
    }

    public void searchFailed(long searchId, String error) {
        if (search != null) {
            search.searchFailed(searchId, error);
        }
    }

    /** The job of explanation {@code explainId} has started; the job of one that is gone is cancelled. */
    public Optional<Action> explainStarted(long explainId, long jobId) {
        return cancelSearchJob(
                search == null ? Long.valueOf(jobId) : Optionals.orNull(search.explainStarted(explainId, jobId)));
    }

    public void explainProgress(long explainId, GetExplainResult result) {
        if (search != null) {
            search.explainProgress(explainId, result);
        }
    }

    public void explainFailed(long explainId, String error) {
        if (search != null) {
            search.explainFailed(explainId, error);
        }
    }

    /** The job of highlight {@code highlightId} has started; the job of one that is gone is cancelled. */
    public Optional<Action> highlightStarted(long highlightId, long jobId) {
        return cancelSearchJob(
                search == null ? Long.valueOf(jobId) : Optionals.orNull(search.highlightStarted(highlightId, jobId)));
    }

    /** Takes the matches of highlight {@code highlightId}; once they are in, views the value with them. */
    public Optional<Action> highlightProgress(long highlightId, GetHighlightResult result) {
        return search == null
                ? Optional.empty()
                : search.highlightProgress(highlightId, result).flatMap(this::searchAction);
    }

    public void highlightFailed(long highlightId, String error) {
        if (search != null) {
            search.highlightFailed(highlightId, error);
        }
    }

    /** The job of regex scan {@code scanId} has started; the job of one that is gone is cancelled. */
    public Optional<Action> storedScanStarted(long scanId, long jobId) {
        return cancelSearchJob(
                search == null ? Long.valueOf(jobId) : Optionals.orNull(search.storedScanStarted(scanId, jobId)));
    }

    public void storedScanProgress(long scanId, GetStoredScanResult result) {
        if (search != null) {
            search.storedScanProgress(scanId, result);
        }
    }

    public void storedScanFailed(long scanId, String error) {
        if (search != null) {
            search.storedScanFailed(scanId, error);
        }
    }

    /** The job of recall check {@code recallId} has started; the job of one that is gone is cancelled. */
    public Optional<Action> knnRecallStarted(long recallId, long jobId) {
        return cancelSearchJob(
                search == null ? Long.valueOf(jobId) : Optionals.orNull(search.knnRecallStarted(recallId, jobId)));
    }

    public void knnRecallProgress(long recallId, GetKnnRecallResult result) {
        if (search != null) {
            search.knnRecallProgress(recallId, result);
        }
    }

    public void knnRecallFailed(long recallId, String error) {
        if (search != null) {
            search.knnRecallFailed(recallId, error);
        }
    }

    /**
     * Fetches a document for the documents screen, which stops rebuilding a field of the shown one,
     * finds out whether it matches the filter if that isn't known yet, and finds the matches of the
     * search hit it is (ADR 0043).
     */
    private Optional<Action> loadDocument(int docId) {
        List<Long> cancel = new ArrayList<>();
        Objects.requireNonNull(documents).stopRebuild().ifPresent(cancel::add);
        Optional<DocumentsModel.MatchesStart> matches = documents.matchesFor(docId, cancel);
        Optional<DocumentsModel.Locate> locate = documents.filterToLocate(docId);
        documents.want(docId);
        documentFetches++;
        return Optional.of(
                new Action.LoadDocument(docId, List.copyOf(cancel), locate.orElse(null), matches.orElse(null)));
    }

    /**
     * Starts a filter on the documents screen (ADR 0031) on {@code label}, built from {@code params},
     * which starts on {@code startDoc} once it is built, and shows that screen, as {@code b} on the
     * search screen asks for.
     */
    public Optional<Action> startFilter(String label, StartFilterParams params, int startDoc) {
        if (documents == null) {
            return Optional.empty();
        }
        jump(Screen.DOCUMENTS);
        return documentsAction(documents.startFilter(label, params, startDoc));
    }

    /**
     * Builds the filter of the documents screen again after a reopen (ADR 0032): the backend forgot
     * it with the old index. Reported back with {@link #filterStarted} or {@link #filterFailed}.
     */
    public Optional<Action> rebuildFilter() {
        if (documents == null) {
            return Optional.empty();
        }
        return documentsAction(documents
                .filterToRebuild()
                .map(DocumentsModel.Request.class::cast)
                .orElse(null));
    }

    /**
     * Hands the filter of the documents screen, once it is built, to the terms screen's session, which
     * marks its postings with it (ADR 0032); the operation goes before what the app returns.
     */
    private void syncTermsFilter() {
        if (terms == null || terms.view() == null) {
            return;
        }
        Long filter = documents != null ? Optionals.orNull(documents.filterId()) : null;
        if (Objects.equals(filter, termsFilter)) {
            return;
        }
        termsFilter = filter;
        boolean only = filter != null && Objects.requireNonNull(terms.view()).onlyFiltered();
        queueTermsCall(new Action.FilterTerms(terms.session(), filter, only));
    }

    /** Turns what the documents screen needs into an action; a search or an analysis switches to that screen. */
    private Optional<Action> documentsAction(DocumentsModel.@Nullable Request request) {
        // A key or a step may have built, failed or cleared the filter.
        syncTermsFilter();
        if (request == null || documents == null) {
            return Optional.empty();
        }
        return switch (request) {
            case DocumentsModel.Request.Document document -> loadDocument(document.docId());
            case DocumentsModel.Request.TermVector load -> {
                documentFetches++;
                yield Optional.of(new Action.LoadTermVector(load.docId(), load.field()));
            }
            case DocumentsModel.Request.Positions load -> {
                documentFetches++;
                yield Optional.of(new Action.LoadPositions(load.docId(), load.field(), load.term()));
            }
            case DocumentsModel.Request.StoredValue load -> {
                documentFetches++;
                yield Optional.of(new Action.LoadStoredValue(load.docId(), load.field(), load.index()));
            }
            case DocumentsModel.Request.Copy copy -> Optional.of(new Action.Copy(copy.text()));
            case DocumentsModel.Request.Reconstruct rebuild ->
                Optional.of(new Action.StartReconstruct(rebuild.docId(), rebuild.field(), rebuild.cancel()));
            case DocumentsModel.Request.StartFilter start ->
                Optional.of(new Action.StartFilter(start.serial(), start.params(), start.cancel(), start.release()));
            case DocumentsModel.Request.StepFilter step -> {
                documentFetches++;
                yield Optional.of(new Action.StepFilter(step.serial(), step.params(), step.step()));
            }
            case DocumentsModel.Request.ClearFilter clear ->
                Optional.of(new Action.ClearFilter(clear.cancel(), clear.release()));
            case DocumentsModel.Request.Unsupported unsupported -> notSupported(unsupported.what());
            case DocumentsModel.Request.Export asked -> {
                if (export != null) {
                    notice = new Notice.ExportRunning();
                } else {
                    exportPrompt = ExportPrompt.document(
                            asked.docId(),
                            indexDirs(),
                            Objects.requireNonNull(opened).supports(Feature.RECONSTRUCT),
                            home,
                            cwd);
                }
                yield Optional.empty();
            }
            case DocumentsModel.Request.Step step
            when step.walk() == DocumentsModel.Walk.TERM_DOCS -> stepTerms(step.forward());
            case DocumentsModel.Request.Analyze analyze -> {
                jump(Screen.ANALYSIS);
                yield analysisAction(
                        analysis.analyzeValue("doc " + analyze.docId() + " · " + analyze.field(), analyze.text())
                                .orElse(null));
            }
            case DocumentsModel.Request.Step step ->
                search == null ? Optional.empty() : search.step(step.forward()).flatMap(this::searchAction);
            case DocumentsModel.Request.MoreLikeThis like -> {
                if (search == null) {
                    yield Optional.<Action>empty();
                }
                jump(Screen.SEARCH);
                yield search.moreLikeThis(like.docId()).flatMap(this::searchAction);
            }
            case DocumentsModel.Request.SearchKnn knn -> {
                if (search == null) {
                    yield Optional.<Action>empty();
                }
                jump(Screen.SEARCH);
                yield search.knnQuery(knn.field(), knn.docId()).flatMap(this::searchAction);
            }
            case DocumentsModel.Request.SearchDocValues values -> {
                if (search == null) {
                    yield Optional.<Action>empty();
                }
                jump(Screen.SEARCH);
                yield search.docValuesQuery(values.field(), values.number(), values.hex(), values.values())
                        .flatMap(this::searchAction);
            }
            case DocumentsModel.Request.ShowCommit show -> {
                if (commits == null) {
                    yield Optional.<Action>empty();
                }
                jump(Screen.COMMITS);
                yield commits.showSegment(show.index(), show.segment()).flatMap(this::commitsAction);
            }
            case DocumentsModel.Request.BrowseTerms browse ->
                showTerms(browse.field(), browse.points() ? TermsRowKind.POINTS : TermsRowKind.TERMS, browse.term());
            case DocumentsModel.Request.BrowseGraph browse -> {
                if (terms == null || terms.view() == null) {
                    yield Optional.<Action>empty();
                }
                jump(Screen.TERMS);
                terms.closePrompt();
                termsCalls.dropHeld();
                yield termsCall(new Action.ShowTermsNode(terms.session(), browse.field(), browse.docId()));
            }
            case DocumentsModel.Request.GoTo _ -> {
                goMenu = new GoMenu(documents.jumps());
                yield Optional.empty();
            }
            case DocumentsModel.Request.Help _ -> {
                openKeys();
                yield Optional.empty();
            }
        };
    }

    /** Shows the document, if it is the one asked for. Returns where the term occurs in it, if the terms screen opened it. */
    public Optional<Action> documentLoaded(GetDocumentResult document) {
        documentFetches--;
        if (documents == null || !documents.loaded(document)) {
            return Optional.empty();
        }
        // A ←/→ through the filter pressed while this one was fetched goes on from it.
        Optional<DocumentsModel.Request> next = documents.queuedStep();
        if (next.isEmpty()) {
            next = documents.positionsRequest();
        }
        return documentsAction(next.or(documents::openPendingView).orElse(null));
    }

    /** The job of document matches {@code matchesId} has started; the job of ones that are gone is cancelled. */
    public Optional<Action> documentMatchesStarted(long matchesId, long jobId) {
        return cancelSearchJob(
                documents == null ? Long.valueOf(jobId) : Optionals.orNull(documents.matchesStarted(matchesId, jobId)));
    }

    public void documentMatchesProgress(long matchesId, GetHighlightResult result) {
        if (documents != null) {
            documents.matchesProgress(matchesId, result);
        }
    }

    public void documentMatchesFailed(long matchesId, String error) {
        if (documents != null) {
            documents.matchesFailed(matchesId, error);
        }
    }

    public void documentFailed(int docId, String error) {
        documentFetches--;
        if (documents != null) {
            documents.failed(docId, error);
        }
    }

    public void storedValueLoaded(int docId, String field, int index, StoredValue value) {
        documentFetches--;
        if (documents != null) {
            documents.storedValueLoaded(docId, field, index, value);
        }
    }

    public void storedValueFailed(int docId, String field, int index, String error) {
        documentFetches--;
        if (documents != null) {
            documents.storedValueFailed(docId, field, index, error);
        }
    }

    public void termVectorLoaded(int docId, String field, List<TermVectorTerm> terms) {
        documentFetches--;
        if (documents != null) {
            documents.termVectorLoaded(docId, field, terms);
        }
    }

    public void termVectorFailed(int docId, String field, String error) {
        documentFetches--;
        if (documents != null) {
            documents.termVectorFailed(docId, field, error);
        }
    }

    public void positionsLoaded(int docId, String field, BytesValue term, List<TermPosition> positions) {
        documentFetches--;
        if (documents != null) {
            documents.positionsLoaded(docId, field, term, positions);
        }
    }

    public void positionsFailed(int docId, String field, BytesValue term, String error) {
        documentFetches--;
        if (documents != null) {
            documents.positionsFailed(docId, field, term, error);
        }
    }

    /** Whether the documents screen waits for a fetch. */
    boolean loadingDocuments() {
        return documentFetches > 0;
    }

    /** Whether an export runs: of terms, or of a document from its fetch to its write. */
    boolean exporting() {
        return export != null;
    }

    /** Whether the documents screen rebuilds a field, or builds its filter. */
    boolean documentJobs() {
        return documents != null && (documents.rebuilding() || documents.filterBuilding());
    }

    /**
     * The job of the rebuild of {@code field} of {@code docId} has started. If that rebuild was
     * stopped meanwhile, returns the action that cancels the job.
     */
    public Optional<Action> reconstructStarted(int docId, String field, long jobId) {
        if (documents != null && documents.reconstructStarted(docId, field, jobId)) {
            return Optional.empty();
        }
        return Optional.of(new Action.CancelReconstruct(jobId));
    }

    public void reconstructStartFailed(int docId, String field, String error) {
        if (documents != null) {
            documents.reconstructStartFailed(docId, field, error);
        }
    }

    /** Shows the progress of rebuild job {@code jobId}, or the rebuilt field. */
    public void reconstructProgress(long jobId, GetReconstructResult result) {
        if (documents != null) {
            documents.reconstructProgress(jobId, result);
        }
    }

    public void reconstructFailed(long jobId, String error) {
        if (documents != null) {
            documents.reconstructFailed(jobId, error);
        }
    }

    /**
     * The job that builds filter {@code serial} has started. If that filter was replaced or cleared
     * meanwhile, returns the action that cancels the job.
     */
    public Optional<Action> filterStarted(long serial, long jobId) {
        if (documents != null && documents.filterStarted(serial, jobId)) {
            return Optional.empty();
        }
        return Optional.of(new Action.ClearFilter(jobId, null));
    }

    /**
     * Takes the progress of the job that builds filter {@code serial}. Returns the step to the first
     * document to show once it is built.
     */
    public Optional<Action> filterProgress(long serial, GetFilterResult result) {
        return documents == null
                ? Optional.empty()
                : documentsAction(documents.filterProgress(serial, result).orElse(null));
    }

    /** Building filter {@code serial}, or locating a document in it, failed. */
    public void filterFailed(long serial, String error) {
        if (documents != null) {
            documents.filterFailed(serial, error);
        }
        syncTermsFilter();
    }

    /** Takes what {@code stepFilter} found. Returns the document to show, if any. */
    public Optional<Action> filterStepped(
            long serial, StepFilterParams params, FilterStep step, @Nullable FilterMatch found) {
        documentFetches--;
        return filterFound(serial, params, step, found);
    }

    /** Stepping through filter {@code serial} failed. */
    public void filterStepFailed(long serial, String error) {
        documentFetches--;
        filterFailed(serial, error);
    }

    /**
     * Takes what {@code stepFilter} found for a document being loaded, which is counted with the
     * document (ADR 0031).
     */
    public void filterLocated(long serial, StepFilterParams params, @Nullable FilterMatch found) {
        filterFound(serial, params, FilterStep.LOCATE, found);
    }

    private Optional<Action> filterFound(
            long serial, StepFilterParams params, FilterStep step, @Nullable FilterMatch found) {
        return documents == null
                ? Optional.empty()
                : documentsAction(
                        documents.filterStepped(serial, params, step, found).orElse(null));
    }

    /** Starts the export the prompt asks for: the prompt says "Exporting…" until it has started. */
    private Optional<Action> startExport(ExportModel.Request request) {
        return switch (request) {
            case ExportModel.Request.Terms termsRequest -> {
                Objects.requireNonNull(exportPrompt).setBusy();
                long id = nextExportId++;
                export = new TermsExport(id, termsRequest.params().field(), null, 0);
                yield Optional.of(new Action.StartExportTerms(id, termsRequest.params()));
            }
            case ExportModel.Request.Document document -> {
                Objects.requireNonNull(exportPrompt).setBusy();
                long id = nextExportId++;
                export = new DocumentExporting(id, document.docId(), null);
                yield Optional.of(new Action.StartDocumentExport(id, exportRequest(document)));
            }
        };
    }

    /** What leia-client is to export for {@code document}, and where to (ADR 0126). */
    private DocumentExporter.Request exportRequest(ExportModel.Request.Document document) {
        Documents shown = Objects.requireNonNull(documents);
        Opened open = Objects.requireNonNull(opened);
        DocumentExporter.Target target = switch (document.target()) {
            case Target.File file ->
                new DocumentExporter.Target.File(Path.of(file.path()), file.overwrite(), indexDirs());
            case Target.Clipboard _ -> new DocumentExporter.Target.Text();
        };
        return new DocumentExporter.Request(
                document.docId(),
                open.supports(Feature.TERM_VECTORS),
                document.indexedTerms(),
                shown::field,
                open.path(),
                shown.indexOf(document.docId()).orElse(null),
                target);
    }

    /** The index directories of the open path, opened or skipped: an export never writes there. */
    private List<String> indexDirs() {
        if (opened == null) {
            return List.of();
        }
        List<String> dirs = new ArrayList<>(opened.indexes());
        dirs.addAll(opened.skipped());
        return List.copyOf(dirs);
    }

    /** The file as it would be typed: below the working directory, relative to it. */
    private String shownPath(String path) {
        return cwd == null ? path : IndexFormat.relative(cwd.toString(), path);
    }

    private void forgetExport() {
        exportPrompt = null;
        export = null;
    }

    /**
     * The session has started document export {@code exportId}; if that export was stopped or
     * forgotten meanwhile, {@code job} is cancelled.
     */
    public void documentExportStarted(long exportId, ExportJob job) {
        if (export instanceof DocumentExporting exporting && exporting.id() == exportId && exporting.job() == null) {
            export = new DocumentExporting(exportId, exporting.docId(), job);
            return;
        }
        job.cancel();
    }

    /**
     * The job of terms export {@code exportId} runs: the prompt closes, and the tab line shows the
     * progress. If that export was stopped or forgotten meanwhile, returns the action that cancels the
     * job.
     */
    public Optional<Action> exportStarted(long exportId, long jobId) {
        if (export instanceof TermsExport termsExport && termsExport.id() == exportId && termsExport.jobId() == null) {
            exportPrompt = null;
            export = new TermsExport(exportId, termsExport.field(), jobId, 0);
            return Optional.empty();
        }
        return Optional.of(new Action.CancelExport(jobId));
    }

    /** Shows the progress of terms export {@code exportId}, or where it wrote the terms. */
    public void termsExportProgress(long exportId, GetExportTermsResult result) {
        if (!(export instanceof TermsExport termsExport) || termsExport.id() != exportId) {
            return;
        }
        Optional<ExportTermsResult> exported = result.result();
        if (exported.isPresent()) {
            forgetExport();
            notice = new Notice.Exported(
                    "Exported " + TextFormat.count(exported.get().terms(), "term") + " to "
                            + shownPath(exported.get().path()));
            return;
        }
        export = new TermsExport(exportId, termsExport.field(), termsExport.jobId(), result.termsWritten());
    }

    /**
     * Document export {@code exportId} has ended, as {@code done} says; a failure the session hands
     * over with {@link #exportFailed}. Returns the copy of a document exported as text.
     */
    public Optional<Action> documentExportDone(long exportId, ExportJob.Snapshot done) {
        if (!(export instanceof DocumentExporting exporting) || exporting.id() != exportId) {
            return Optional.empty();
        }
        int docId = exporting.docId();
        return switch (done.state()) {
            case DONE -> {
                forgetExport();
                String text = done.text();
                if (text != null) {
                    long bytes = text.getBytes(StandardCharsets.UTF_8).length;
                    notice = new Notice.Exported("Copied document " + docId + " as JSON, " + TextFormat.size(bytes));
                    yield Optional.of(new Action.Copy(text));
                }
                Path path = done.path();
                notice = new Notice.Exported(
                        "Exported document " + docId + " to " + shownPath(path != null ? path.toString() : ""));
                yield Optional.empty();
            }
            case FAILED -> {
                String error = done.error();
                exportFailed(exportId, error != null ? error : "the export failed");
                yield Optional.empty();
            }
            default -> Optional.empty();
        };
    }

    /** Shows why export {@code exportId} couldn't start in its prompt, or why it failed once running. */
    public void exportFailed(long exportId, String error) {
        if (export == null || export.id() != exportId) {
            return;
        }
        export = null;
        if (exportPrompt != null) {
            exportPrompt.setError(error);
        } else {
            notice = new Notice.ExportFailed(error);
        }
    }

    /** Whether a term scan runs or waits. */
    boolean scanning() {
        return overview != null && overview.scanning();
    }

    /** Whether a scan of the overview runs, of terms or of the stored fields. */
    boolean overviewBusy() {
        return overview != null && overview.busy();
    }

    /** Whether an operation of the overview, or a fetch of its view, waits for its answer. */
    boolean overviewWaiting() {
        return overviewCalls.waiting() || overviewCalls.fetchingNow();
    }

    /** How many top terms the next overview shows; kept when another index is opened. */
    public int overviewTopN() {
        return topN;
    }

    /** The overview's screen session; empty without an overview. */
    public OptionalLong overviewSession() {
        return overview == null ? OptionalLong.empty() : OptionalLong.of(overview.session());
    }

    /** Whether the commits screen waits for a fetch. */
    boolean loadingCommits() {
        return commits != null && commits.loading();
    }

    /** Whether the terms screen waits for a fetch. */
    boolean loadingTerms() {
        return terms != null && (terms.loading() || termsCalls.waiting() || termsCalls.fetchingNow());
    }

    /**
     * The jobs to poll, once they have started: the running term scan, the rebuild and the filter of
     * the documents screen, the export, the search screen's jobs and the check.
     */
    public List<Poll> polls() {
        List<Poll> polls = new ArrayList<>();
        if (documents != null) {
            documents.reconstructJob().ifPresent(jobId -> polls.add(new Poll.Reconstruct(jobId)));
            documents.matchesJob().ifPresent(job -> polls.add(new Poll.DocumentMatches(job[0], job[1])));
            documents
                    .filterJob()
                    .ifPresent(jobId -> polls.add(new Poll.Filter(
                            Objects.requireNonNull(documents).filterSerial().getAsLong(), jobId)));
        }
        if (export instanceof TermsExport termsExport && termsExport.jobId() != null) {
            polls.add(new Poll.ExportTerms(termsExport.id(), termsExport.jobId()));
        }
        if (convertWindow != null) {
            convertWindow.job().ifPresent(jobId -> polls.add(new Poll.Convert(jobId)));
        }
        if (search != null) {
            search.searchJob().ifPresent(job -> polls.add(new Poll.Search(job[0], job[1])));
            search.explainJob().ifPresent(job -> polls.add(new Poll.Explain(job[0], job[1])));
            search.highlightJob().ifPresent(job -> polls.add(new Poll.Highlight(job[0], job[1])));
            search.storedScanJob()
                    .ifPresent(job -> polls.add(new Poll.StoredScan(
                            job[0], job[1], Objects.requireNonNull(search).storedScanFromHit())));
            search.knnRecallJob().ifPresent(job -> polls.add(new Poll.KnnRecall(job[0], job[1])));
        }
        if (check != null) {
            Check running = check;
            running.job().ifPresent(job -> polls.add(new Poll.Check(job[0], job[1], running.fromLine())));
        }
        analysis.autoStopWordsJob().ifPresent(job -> polls.add(new Poll.AutoStopWords(job[0], job[1])));
        return polls;
    }

    /** Whether the check screen runs a check. */
    boolean checking() {
        return check != null && check.running();
    }

    /** Shows the indexes and segments of the check screen. */
    public void checkTargetsLoaded(GetCheckTargetsResult result) {
        if (check != null) {
            check.targetsLoaded(result);
        }
    }

    public void checkTargetsFailed(String error) {
        if (check != null) {
            check.targetsFailed(error);
        }
    }

    /** The job of check {@code checkId} has started; the job of a check that was stopped is cancelled. */
    public Optional<Action> checkStarted(long checkId, long jobId) {
        if (check == null) {
            return Optional.of(new Action.CancelCheck(jobId));
        }
        OptionalLong cancel = check.started(checkId, jobId);
        return cancel.isPresent() ? Optional.of(new Action.CancelCheck(cancel.getAsLong())) : Optional.empty();
    }

    /** Shows the new output lines of check {@code checkId}, and its outcome once it is there. */
    public void checkProgress(long checkId, GetCheckIndexResult result) {
        if (check != null) {
            check.progress(checkId, result);
        }
    }

    public void checkFailed(long checkId, String error) {
        if (check != null) {
            check.failed(checkId, error);
        }
    }

    /**
     * An operation of the overview's session answered its view (ADR 0140): shows it, and takes the
     * keys that waited for it, up to the next operation, which it returns.
     */
    public Optional<Action> overviewAnswered(OverviewView view) {
        overviewCalls.answered();
        showOverview(view);
        if (!overviewCalls.waiting()) {
            Optional<Action> next = replayOverviewKeys();
            if (next.isPresent()) {
                return next;
            }
        }
        return fetchOverview();
    }

    /**
     * An operation of the overview's session failed: the keys that waited for it are dropped, and
     * the error, if any, is a notice; none for a session that ended meanwhile.
     */
    public void overviewFailed(@Nullable String error) {
        overviewCalls.failed();
        if (error != null) {
            notice = new Notice.Failed(error);
        }
    }

    /** The fetch of the overview's view answered: shows it, and fetches again if a newer one was announced meanwhile. */
    public Optional<Action> overviewFetched(OverviewView view) {
        overviewCalls.fetched();
        showOverview(view);
        return fetchOverview();
    }

    /** The fetch of the overview's view failed, such as for a session that ended meanwhile. */
    public void overviewFetchFailed() {
        overviewCalls.fetched();
    }

    /**
     * A screen session's view changed (ADR 0140): the overview's or the terms screen's is fetched,
     * unless it has that version or a fetch is under way. Another session's notification, such as the
     * end of the previous index's overview, is ignored.
     */
    public Optional<Action> sessionChanged(SessionChanged change) {
        if (change.closed()) {
            return Optional.empty();
        }
        if (overview != null && change.session() == overview.session()) {
            overviewCalls.announced(change.version());
            return fetchOverview();
        }
        if (terms != null && terms.view() != null && change.session() == terms.session()) {
            termsCalls.announced(change.version());
            return fetchTerms();
        }
        return Optional.empty();
    }

    /** The fetch of the overview's newest view, unless it is shown, fetched, or a reopen is under way. */
    private Optional<Action> fetchOverview() {
        if (overview == null || busy || !overviewCalls.fetchDue(overview.view().version())) {
            return Optional.empty();
        }
        overviewCalls.fetching();
        return Optional.of(new Action.FetchOverview(overview.session()));
    }

    /**
     * Shows {@code view}, unless it is of another session or older than the one shown. The search
     * screen learns of stored fields scanned, and a failed scan of them is a notice.
     */
    private void showOverview(OverviewView view) {
        if (overview == null
                || view.session() != overview.session()
                || view.version() <= overview.view().version()) {
            return;
        }
        Optional<StoredFieldsScanState> before = overview.view().storedFields().map(OverviewStoredFields::state);
        overview.show(view);
        topN = view.topN();
        Optional<OverviewStoredFields> stored = view.storedFields();
        Optional<StoredFieldsScanState> after = stored.map(OverviewStoredFields::state);
        if (after.equals(before)) {
            return;
        }
        if (after.equals(Optional.of(StoredFieldsScanState.DONE)) && search != null) {
            search.storedFieldsKnown(OverviewViews.storedFieldNames(view));
        } else if (after.equals(Optional.of(StoredFieldsScanState.FAILED))) {
            notice = new Notice.StoredFieldsFailed(
                    stored.flatMap(OverviewStoredFields::error).orElse(""));
        }
    }

    /** Forgets the operations, held keys and fetches of the overview before, as its session went. */
    private void forgetOverviewCalls() {
        overviewCalls.forget();
    }

    /** {@code action}, an operation of the overview's session: the overview's keys wait for its answer. */
    private Optional<Action> overviewCall(Action action) {
        return Optional.of(overviewCalls.call(action));
    }

    /**
     * Takes the keys that waited, until one asks for something: Esc as the app takes it, the
     * overview's own only while the overview is shown.
     */
    private Optional<Action> replayOverviewKeys() {
        while (!overviewCalls.waiting() && overviewCalls.holding()) {
            KeyEvent key = Objects.requireNonNull(overviewCalls.nextHeld());
            Optional<Action> next;
            if (key.code() == KeyCode.ESCAPE) {
                next = escapeKey();
            } else if (screen != Screen.OVERVIEW || overview == null) {
                continue;
            } else {
                next = overviewKey(key);
            }
            if (next.isPresent()) {
                if (!overviewCalls.waiting()) {
                    // Another screen's action: the overview's keys after it are gone.
                    overviewCalls.dropHeld();
                }
                return next;
            }
        }
        return Optional.empty();
    }

    /** Starts the scan of the stored fields, unless it runs (ADR 0113). */
    private Optional<Action> requestStoredFields() {
        if (!Objects.requireNonNull(opened).supports(Feature.STORED_FIELDS)) {
            notice = new Notice.NotSupported("Stored fields", reason());
            return Optional.empty();
        }
        Overview shown = Objects.requireNonNull(overview);
        if (shown.scanningStoredFields()) {
            return Optional.empty();
        }
        return overviewCall(new Action.ScanOverviewStoredFields(shown.session()));
    }

    /**
     * {@code b} or {@code B} on the overview: the documents screen narrowed to the documents with a
     * stored value in the selected field (ADR 0114), the deleted ones too with {@code B}. A field the
     * finished stored fields scan found in no document is said to have none instead.
     */
    private Optional<Action> filterByStoredField(boolean withDeleted) {
        if (!Objects.requireNonNull(opened).supports(Feature.STORED_FIELDS)) {
            notice = new Notice.NotSupported("Docs storing a field", reason());
            return Optional.empty();
        }
        Optional<IndexField> field = Objects.requireNonNull(overview).selectedField();
        if (field.isEmpty()) {
            return Optional.empty();
        }
        String name = field.get().name();
        if (OverviewViews.storesNothing(overview.view(), name)) {
            notice = new Notice.NotStored(name);
            return Optional.empty();
        }
        return startFilter("stored:" + name, OverviewViews.storingFilter(name, withDeleted), 0);
    }

    /** Scans {@code fields}, one at a time, the others queued; nothing if none needs a scan. */
    private Optional<Action> requestScans(List<String> fields) {
        if (!Objects.requireNonNull(opened).supports(Feature.TOP_TERMS)) {
            notice = new Notice.NotSupported("Top terms", reason());
            return Optional.empty();
        }
        if (fields.isEmpty()) {
            return Optional.empty();
        }
        return overviewCall(
                new Action.ScanOverviewFields(Objects.requireNonNull(overview).session(), fields));
    }

    /**
     * What the overview does with a key that isn't one of the app's. While an operation of its
     * session waits for its answer, the key waits too.
     */
    private Optional<Action> overviewKey(KeyEvent key) {
        if (overviewCalls.waiting()) {
            overviewCalls.hold(key);
            return Optional.empty();
        }
        if (key.code() == KeyCode.ENTER) {
            return overviewEnter();
        }
        if (key.isChar('a')) {
            return requestScans(Objects.requireNonNull(overview).fieldsToScan());
        }
        if (key.isChar('f')) {
            return requestStoredFields();
        }
        if (key.isChar('W')) {
            return openConvert();
        }
        if (key.isChar('b') || key.isChar('B')) {
            return filterByStoredField(key.isChar('B'));
        }
        Overview shown = Objects.requireNonNull(overview);
        if (key.isChar('+') || key.isChar('=') || key.isChar('-')) {
            int stepped = OverviewViews.stepTopN(shown.view().topN(), !key.isChar('-'));
            return stepped == shown.view().topN()
                    ? Optional.empty()
                    : overviewCall(new Action.SetOverviewTopN(shown.session(), stepped));
        }
        long session = shown.session();
        return switch (shown.handleKey(key).orElse(null)) {
            case null -> Optional.empty();
            case Overview.Input.Consumed _ -> Optional.empty();
            case Overview.Input.SelectField select ->
                overviewCall(new Action.SelectOverviewField(session, select.row()));
            case Overview.Input.SelectTerm select -> overviewCall(new Action.SelectOverviewTerm(session, select.row()));
            case Overview.Input.Sort sort ->
                overviewCall(new Action.SortOverview(session, sort.sort(), sort.descending()));
        };
    }

    /** The jumps of the {@code g} menu on the overview (ADR 0120): the selected top term's docs and a search for it. */
    private List<GoMenu.Target> overviewJumps() {
        if (Objects.requireNonNull(overview).selectedTopTerm().isEmpty()) {
            return List.of();
        }
        List<GoMenu.Target> jumps = new ArrayList<>();
        if (Objects.requireNonNull(opened).supports(Feature.TERMS)) {
            jumps.add(new GoMenu.Target(Jump.TERMS, "docs of the term"));
        }
        if (searchesTerms() && search != null) {
            jumps.add(new GoMenu.Target(Jump.SEARCH, "search the term"));
        }
        return jumps;
    }

    /** {@code g t} and {@code g s} on the overview: the selected top term's docs, or a search for it. */
    private Optional<Action> overviewJump(Jump to) {
        Optional<FieldTerm> top = Objects.requireNonNull(overview).selectedTopTerm();
        if (top.isEmpty()) {
            return Optional.empty();
        }
        if (to == Jump.TERMS) {
            return overviewEnter();
        }
        if (to != Jump.SEARCH) {
            return Optional.empty();
        }
        if (!searchesTerms()) {
            return notSupported("Search term");
        }
        if (search == null) {
            return Optional.empty();
        }
        jump(Screen.SEARCH);
        return search.termQuery(top.get().field(), top.get().term()).flatMap(this::searchAction);
    }

    /** Enter on the overview: the docs of the selected top term, or else a scan of the selected field. */
    private Optional<Action> overviewEnter() {
        Optional<FieldTerm> top = Objects.requireNonNull(overview).selectedTopTerm();
        if (top.isEmpty()) {
            return overview.selectedNeedsScan()
                    ? requestScans(
                            List.of(overview.selectedField().orElseThrow().name()))
                    : Optional.empty();
        }
        if (!Objects.requireNonNull(opened).supports(Feature.TERMS)) {
            notice = new Notice.NotSupported("Term's docs", reason());
            return Optional.empty();
        }
        return showTerms(top.get().field(), TermsRowKind.TERMS, top.get().term());
    }

    public Optional<Action> handleKey(KeyEvent key) {
        boolean isChar = key.code() == KeyCode.CHAR;
        if (isChar && key.codePoint() == 'c' && key.hasCtrl()) {
            return Optional.of(new Action.Quit());
        }
        if (logWindow != null) {
            return logWindowKey(key);
        }
        if (aboutWindow != null) {
            return aboutWindowKey(key);
        }
        if (busy) {
            return Optional.empty();
        }
        notice = null;
        if (goMenu != null) {
            return goMenuKey(key);
        }
        if (runtimeWindow != null) {
            return runtimeWindowKey(key);
        }
        if (convertWindow != null) {
            return convertWindowKey(key);
        }
        if (jars != null) {
            return jarsKey(key);
        }
        if (prompt != null) {
            return promptKey(key);
        }
        if (exportPrompt != null) {
            return exportPromptKey(key);
        }
        if (screenPrompting()) {
            return screenPromptKey(key);
        }
        if (key.code() == KeyCode.ESCAPE) {
            return escapeKey();
        }
        if (key.code() == KeyCode.BACKSPACE) {
            return goBack();
        }
        if (!isChar) {
            return screenKey(key);
        }
        return charKey(key);
    }

    private Optional<Action> logWindowKey(KeyEvent key) {
        return switch (Objects.requireNonNull(logWindow).handleKey(key)) {
            case LogWindow.Copy copy -> Optional.of(new Action.Copy(copy.text()));
            case LogWindow.Close _ -> {
                logFilter = logWindow.filter();
                logWindow = null;
                yield Optional.empty();
            }
            case LogWindow.Nothing _ -> Optional.empty();
        };
    }

    /** The key after {@code g}: a jump of the shown screen, {@code g} for the top, or any other to close it. */
    private Optional<Action> goMenuKey(KeyEvent key) {
        GoMenu.Event event = Objects.requireNonNull(goMenu).handleKey(key);
        goMenu = null;
        return switch (event) {
            case GoMenu.Picked picked -> goTo(picked.jump());
            case GoMenu.Top _ -> screenKey(KeyEvent.ofKey(KeyCode.HOME));
            case GoMenu.Close _ -> Optional.empty();
        };
    }

    /** Opens the {@code g} menu with the jumps of the shown screen, if one is shown (ADR 0120). */
    private void openGoMenu() {
        if (hasIndex() || screen == Screen.ANALYSIS) {
            goMenu = new GoMenu(jumps());
        }
    }

    /** The jumps of the shown screen that its selection allows; they follow the branches of {@link #renderScreen}. */
    private List<GoMenu.Target> jumps() {
        if (opened == null) {
            return List.of();
        }
        return switch (screen) {
            case OVERVIEW -> overview != null ? overviewJumps() : List.of();
            case DOCUMENTS -> overview != null && documents != null ? documents.jumps() : List.of();
            case TERMS -> overview != null && terms != null ? terms.jumps() : List.of();
            case COMMITS -> commits != null ? commits.jumps() : List.of();
            case SEARCH -> overview != null && search != null ? search.jumps() : List.of();
            case ANALYSIS, CHECK -> List.of();
        };
    }

    /** Goes where {@code to} goes from the shown screen, through its action, which keeps the way back (ADR 0052). */
    private Optional<Action> goTo(Jump to) {
        if (opened == null) {
            return Optional.empty();
        }
        return switch (screen) {
            case OVERVIEW -> overview != null ? overviewJump(to) : Optional.empty();
            case DOCUMENTS ->
                documents != null ? documentsAction(documents.jump(to).orElse(null)) : Optional.empty();
            case TERMS ->
                terms != null && !termsWaiting() ? termsInput(terms.jump(to).orElse(null)) : Optional.empty();
            case COMMITS -> commits != null ? commits.jump(to).flatMap(this::commitsAction) : Optional.empty();
            case SEARCH -> search != null ? search.jump(to).flatMap(this::searchAction) : Optional.empty();
            case ANALYSIS, CHECK -> Optional.empty();
        };
    }

    /** Opens the {@code ?} window on its key list, with the keys of the shown screen. */
    private void openKeys() {
        aboutWindow = new AboutWindow(version, aboutEnvironment(), keysTitle(), helpKeys());
    }

    /** What the key list is of. */
    private String keysTitle() {
        if (viewing()) {
            return "the value viewer";
        }
        return opened == null && screen != Screen.ANALYSIS ? "the start screen" : screen.name;
    }

    /** Whether the value viewer is open over the documents screen, which then takes every key. */
    private boolean viewing() {
        return screen == Screen.DOCUMENTS
                && opened != null
                && overview != null
                && documents != null
                && documents.viewer().isPresent();
    }

    /**
     * Every key of the shown screen for the key list: its own, footer or not, the jumps its selection
     * allows, the moves and the app's (ADR 0120).
     */
    private Keys helpKeys() {
        Keys.Builder goTo = Keys.builder();
        for (GoMenu.Target target : jumps()) {
            goTo.more(GO_TO, "g " + target.jump().letter(), target.does());
        }
        if (viewing()) {
            return screenKeys()
                    .plus(goTo.build())
                    .plus(Keys.COMMON)
                    .plus(Keys.builder().more(APP, "?", "keys").build());
        }
        if (opened == null && screen != Screen.ANALYSIS) {
            return START_KEYS;
        }
        return stopKeys()
                .plus(screenKeys())
                .plus(goTo.build())
                .plus(Keys.COMMON)
                .plus(Keys.builder()
                        .more(MOVE, "Tab/Shift+Tab", "next / previous panel")
                        .build())
                .plus(appKeys());
    }

    /** The app's keys for the key list. */
    private Keys appKeys() {
        boolean reopens = overview != null && Objects.requireNonNull(opened).supports(Feature.REOPEN);
        return Keys.builder()
                .more(APP, "q", "quit")
                .more(APP, "o", "open an index")
                .moreIf(hasIndex(), APP, "c", "close the index")
                .moreIf(reopens, APP, "R", "reopen")
                .moreIf(hasIndex(), APP, "1-7", "screen")
                .moreIf(!hasIndex(), APP, "6", "analysis")
                .moreIf(hasIndex(), APP, "⌫", "back")
                .more(APP, "Esc", "stop what runs, else quit")
                .more(APP, "X", "jars")
                .more(APP, "L", "log")
                .more(APP, "?", "keys and about")
                .build();
    }

    private Optional<Action> aboutWindowKey(KeyEvent key) {
        if (key.code() == KeyCode.CHAR && key.codePoint() == 'L' && !key.hasCtrl()) {
            // The log opens over the about window, which stays under it.
            logWindow = new LogWindow(log, logFilter);
            return Optional.empty();
        }
        return switch (Objects.requireNonNull(aboutWindow).handleKey(key)) {
            case AboutWindow.Copy copy -> Optional.of(new Action.Copy(copy.text()));
            case AboutWindow.Close _ -> {
                aboutWindow = null;
                yield Optional.empty();
            }
            case AboutWindow.Nothing _ -> Optional.empty();
        };
    }

    /** The lines of the about window about the Java, the runtimes and the open index. */
    private List<Line> aboutEnvironment() {
        List<Line> lines = new ArrayList<>();
        lines.add(RuntimeLines.java(version));
        lines.add(Line.empty());
        lines.addAll(RuntimeLines.runtimes(runtimes, runtimeFolders));
        if (opened != null) {
            lines.add(labelLine("Index", opened.path()));
            lines.add(labelLine(
                    "Read with",
                    opened.noReader()
                            ? "nothing: opened without a reader"
                            : Objects.requireNonNullElse(
                                    opened.oldLucene(), "Lucene " + NEWEST_LUCENE_MAJOR + " (leia-lucene10)")));
        }
        return lines;
    }

    private Optional<Action> runtimeWindowKey(KeyEvent key) {
        return switch (Objects.requireNonNull(runtimeWindow).handleKey(key)) {
            case RuntimeWindow.Install install -> Optional.of(new Action.InstallRuntimes(install.job()));
            case RuntimeWindow.UseMirror use -> Optional.of(new Action.UseMirror(use.mirror()));
            case RuntimeWindow.Close _ -> {
                runtimeWindow = null;
                yield Optional.empty();
            }
            case RuntimeWindow.Nothing _ -> Optional.empty();
        };
    }

    private Optional<Action> convertWindowKey(KeyEvent key) {
        return switch (Objects.requireNonNull(convertWindow).handleKey(key)) {
            case ConvertWindow.Plan plan -> Optional.of(new Action.PlanConvert(plan.runtime()));
            case ConvertWindow.Start start -> Optional.of(new Action.StartConvert(start.params()));
            case ConvertWindow.Cancel cancel -> Optional.of(new Action.CancelConvert(cancel.jobId()));
            case ConvertWindow.Close _ -> {
                convertWindow = null;
                yield Optional.empty();
            }
            case ConvertWindow.Open open -> {
                // As o would: the open prompt shows the copy being opened, and its error if it fails.
                convertWindow = null;
                opening(open.path(), OpenMode.READER);
                yield Optional.of(new Action.Open(open.path(), directory, OpenMode.READER));
            }
            case ConvertWindow.Nothing _ -> Optional.empty();
        };
    }

    /** Whether the window of {@code W} waits for the backend. */
    public boolean converting() {
        return convertWindow != null && convertWindow.busy();
    }

    /** Opens the window of {@code W}, which first asks for the runtimes that can write a copy (ADR 0134). */
    private Optional<Action> openConvert() {
        if (opened == null) {
            return Optional.empty();
        }
        convertWindow = new ConvertWindow(opened.path(), home, cwd);
        return Optional.of(new Action.PlanConvert(null));
    }

    /** The runtimes that can write a copy, and a plan. Returns the plan to ask for next. */
    public Optional<Action> convertPlanned(PlanConvertResult result) {
        return convertWindow == null
                ? Optional.empty()
                : convertWindow.planned(result).map(Action.PlanConvert::new);
    }

    /** Planning, starting or running the copy failed. */
    public void convertFailed(String message) {
        if (convertWindow != null) {
            convertWindow.failed(message);
        }
    }

    /** The copy's job runs; if its window was closed meanwhile, returns the action that cancels it. */
    public Optional<Action> convertStarted(long jobId) {
        if (convertWindow == null) {
            return Optional.of(new Action.CancelConvert(jobId));
        }
        convertWindow.started(jobId);
        return Optional.empty();
    }

    /** Where the copy is, or its outcome. */
    public void convertProgress(GetConvertResult result) {
        if (convertWindow != null) {
            convertWindow.progress(result);
        }
    }

    private Optional<Action> jarsKey(KeyEvent key) {
        return switch (Objects.requireNonNull(jars).handleKey(key)) {
            case JarsPopup.Submit submit -> {
                jars.setBusy();
                yield Optional.of(new Action.AddJars(List.of(PathCompletion.expandHome(submit.path(), home))));
            }
            case JarsPopup.Close _ -> {
                jars = null;
                yield Optional.empty();
            }
            case JarsPopup.Nothing _ -> Optional.empty();
        };
    }

    private Optional<Action> promptKey(KeyEvent key) {
        return switch (Objects.requireNonNull(prompt).handleKey(key)) {
            case PathPrompt.Submit submit -> {
                prompt.setBusy();
                directory = prompt.directory();
                busy = true;
                yield Optional.of(
                        new Action.Open(PathCompletion.expandHome(submit.path(), home), directory, prompt.mode()));
            }
            case PathPrompt.Cancel _ -> {
                failedPath = prompt.error().isPresent() ? prompt.input() : null;
                prompt = null;
                yield Optional.empty();
            }
            case PathPrompt.Nothing _ -> Optional.empty();
        };
    }

    private Optional<Action> exportPromptKey(KeyEvent key) {
        return switch (Objects.requireNonNull(exportPrompt).handleKey(key)) {
            case ExportPrompt.Submit submit -> startExport(submit.request());
            case ExportPrompt.Cancel _ -> {
                exportPrompt = null;
                yield Optional.empty();
            }
            case ExportPrompt.Nothing _ -> Optional.empty();
        };
    }

    /** Whether the shown screen has a prompt open, which takes every key. */
    private boolean screenPrompting() {
        return switch (screen) {
            case TERMS -> terms != null && terms.prompting();
            case DOCUMENTS -> documents != null && documents.prompting();
            case ANALYSIS -> analysis.prompting();
            case SEARCH -> search != null && search.prompting();
            default -> false;
        };
    }

    private Optional<Action> screenPromptKey(KeyEvent key) {
        return switch (screen) {
            case TERMS -> termsKey(key);
            case DOCUMENTS ->
                documentsAction(Objects.requireNonNull(documents).handleKey(key).orElse(null));
            case ANALYSIS -> analysisAction(analysis.handleKey(key).orElse(null));
            case SEARCH -> Objects.requireNonNull(search).handleKey(key).flatMap(this::searchAction);
            default -> Optional.empty();
        };
    }

    /**
     * Esc stops the scans first, then the export, then the shown screen's jobs, and quits only when
     * there are none. While an operation of the overview's session waits for its answer, such as a
     * scan asked for, Esc waits too, so that it stops what the answer starts.
     */
    private Optional<Action> escapeKey() {
        if (overviewCalls.waiting()) {
            overviewCalls.hold(KeyEvent.ofKey(KeyCode.ESCAPE));
            return Optional.empty();
        }
        if (overview != null && overview.busy()) {
            return overviewCall(new Action.CancelOverview(overview.session()));
        }
        if (export != null) {
            return cancelExport();
        }
        if (screen == Screen.SEARCH && searching()) {
            // A job that hasn't started yet is cancelled once it starts.
            List<Long> jobs = Objects.requireNonNull(search).cancel();
            return jobs.isEmpty() ? Optional.empty() : Optional.of(new Action.CancelSearch(jobs));
        }
        if (screen == Screen.DOCUMENTS && documents != null && documents.rebuilding()) {
            return documents.stopRebuild().stream().boxed().findFirst().map(Action.CancelReconstruct::new);
        }
        if (screen == Screen.DOCUMENTS && documents != null && documents.filterBuilding()) {
            return documentsAction(documents.clearFilter().orElse(null));
        }
        if (screen == Screen.CHECK && checking()) {
            // A job that hasn't started yet is cancelled once it starts.
            return Objects.requireNonNull(check).cancel().stream()
                    .boxed()
                    .findFirst()
                    .map(Action.CancelCheck::new);
        }
        return Optional.of(new Action.Quit());
    }

    private Optional<Action> cancelExport() {
        Long job = null;
        RunningExport running = export;
        switch (running) {
            case DocumentExporting exporting
            when exporting.job() != null -> exporting.job().cancel();
            case TermsExport termsExport -> job = termsExport.jobId();
            case null, default -> {
                // Nothing runs yet: a job that starts for it is cancelled then.
            }
        }
        export = null;
        return job != null ? Optional.of(new Action.CancelExport(job)) : Optional.empty();
    }

    private Optional<Action> charKey(KeyEvent key) {
        switch (key.codePoint()) {
            case 'q' -> {
                return Optional.of(new Action.Quit());
            }
            case '1' -> showIf(hasIndex() && supported(Screen.OVERVIEW), Screen.OVERVIEW);
            case '2' -> {
                return showLoading(Screen.DOCUMENTS);
            }
            case '3' -> {
                return showLoading(Screen.TERMS);
            }
            case '4' -> {
                return showLoading(Screen.COMMITS);
            }
            case '5' -> showIf(hasIndex() && supported(Screen.SEARCH), Screen.SEARCH);
            case '6' -> {
                show(Screen.ANALYSIS);
                return initialRequest();
            }
            case '7' -> {
                if (check != null && supported(Screen.CHECK)) {
                    show(Screen.CHECK);
                    return initialRequest();
                }
            }
            case 'o' -> openPrompt();
            case 'L' -> logWindow = new LogWindow(log, logFilter);
            case '?' -> openKeys();
            case 'g' -> openGoMenu();
            case 'X' -> {
                jars = new JarsPopup(defaultJars, runtimeFolders, home);
                return Optional.of(new Action.LoadJars());
            }
            case 'D' -> {
                // Only on the start screen: the analysis tab has a D of its own.
                return opened == null && screen != Screen.ANALYSIS ? openRuntimeWindow() : screenKey(key);
            }
            case 'T' -> {
                // Only on the start screen.
                if (opened != null || screen == Screen.ANALYSIS) {
                    return screenKey(key);
                }
                Theme theme = themes.next(Palette.theme());
                Palette.use(theme);
                themeFile.save(theme);
                notice = new Notice.ThemeChanged(theme.id());
            }
            case 'c' -> {
                if (hasIndex()) {
                    busy = true;
                    return Optional.of(new Action.Close());
                }
            }
            case 'R' -> {
                return reopenKey();
            }
            default -> {
                return screenKey(key);
            }
        }
        return Optional.empty();
    }

    /** Shows {@code shown}, if the index has it, with what it loads first. */
    private Optional<Action> showLoading(Screen shown) {
        if (hasIndex() && supported(shown)) {
            show(shown);
            return initialRequest();
        }
        return Optional.empty();
    }

    /**
     * Starts from the path that failed to open, then from the open index, so a sibling is a Ctrl+W
     * away.
     */
    private void openPrompt() {
        String path = "";
        if (failedPath != null) {
            path = failedPath;
        } else if (opened != null) {
            path = opened.path();
        }
        failedPath = null;
        prompt = pathPrompt(path);
    }

    private Optional<Action> reopenKey() {
        if (hasIndex() && !Objects.requireNonNull(opened).supports(Feature.REOPEN)) {
            notice = new Notice.NotSupported("Reopen", reason());
        } else if (overview != null) {
            notice = new Notice.Reopening();
            busy = true;
            return Optional.of(new Action.Reopen());
        }
        return Optional.empty();
    }

    /** What the shown screen does with a key that isn't one of the app's. */
    private Optional<Action> screenKey(KeyEvent key) {
        if (screen == Screen.OVERVIEW && overview != null) {
            return overviewKey(key);
        }
        if (screen == Screen.COMMITS && commits != null) {
            return commits.handleKey(key).flatMap(this::commitsAction);
        }
        if (screen == Screen.TERMS && terms != null) {
            return termsKey(key);
        }
        if (screen == Screen.DOCUMENTS && documents != null) {
            return documentsAction(documents.handleKey(key).orElse(null));
        }
        if (screen == Screen.ANALYSIS) {
            return analysisAction(analysis.handleKey(key).orElse(null));
        }
        if (screen == Screen.SEARCH && search != null) {
            return search.handleKey(key).flatMap(this::searchAction);
        }
        if (screen == Screen.CHECK && check != null) {
            return check.handleKey(key).flatMap(this::checkAction);
        }
        return Optional.empty();
    }

    /**
     * Whether the open index can show {@code screen}, by its features (ADR 0044): an index opened
     * without a reader, or one that an old Lucene reads, lacks some. The overview is always there;
     * without a reader, it shows how the index was opened.
     */
    private boolean supports(Screen screen) {
        if (opened == null) {
            return true;
        }
        return switch (screen) {
            case OVERVIEW -> true;
            case DOCUMENTS -> opened.supports(Feature.DOCUMENTS);
            case TERMS -> opened.supports(Feature.TERMS);
            case COMMITS -> opened.supports(Feature.COMMITS);
            case SEARCH -> opened.supports(Feature.CLASSIC_SEARCH) || opened.supports(Feature.TERM_SEARCH);
            case ANALYSIS -> true;
            case CHECK -> opened.supports(Feature.CHECK_INDEX);
        };
    }

    /** Whether the open index can search a term (ADR 0058). */
    private boolean searchesTerms() {
        return Objects.requireNonNull(opened).supports(Feature.TERM_SEARCH);
    }

    /**
     * Whether {@code luceneRuntime}, such as {@code 10.5.2}, is the Lucene that reads the newest
     * indexes, of {@link #NEWEST_LUCENE_MAJOR}; an empty version, as from {@link
     * #opened(GetIndexStatsResult, List)}, stands for it too. Then the tab line says nothing about it;
     * an older one it names, since it explains what the index lacks.
     */
    private static boolean readByTheNewestLucene(String luceneRuntime) {
        return luceneRuntime.isEmpty() || luceneRuntime.startsWith(NEWEST_LUCENE_MAJOR + ".");
    }

    /**
     * Why the open index lacks a feature, for {@link Notice.NotSupported}: {@code needs a reader}, or
     * who wrote it, such as {@code not for Lucene 2.x}.
     */
    private String reason() {
        if (Objects.requireNonNull(opened).noReader()) {
            return "needs a reader";
        }
        return "not for " + oldLucene();
    }

    /** The old Lucene of the open index, such as {@code Lucene 2.x}, or {@code this index}. */
    private String oldLucene() {
        String old = Objects.requireNonNull(opened).oldLucene();
        return old == null ? "this index" : old.substring(0, old.indexOf(','));
    }

    /** Why the open index can't find auto stop words; empty if it can (ADR 0039). */
    private @Nullable String autoStopWordsReason() {
        return Objects.requireNonNull(opened).supports(Feature.AUTO_STOP_WORDS) ? null : reason();
    }

    /** The tab line says that the index lacks {@code what} until the next key; nothing goes to the backend. */
    private Optional<Action> notSupported(String what) {
        notice = new Notice.NotSupported(what, reason());
        return Optional.empty();
    }

    /** As {@link #supports(Screen)}; if not, the tab line says why until the next key. */
    private boolean supported(Screen screen) {
        if (supports(screen)) {
            return true;
        }
        notice = new Notice.NotSupported(screen.name, reason());
        return false;
    }

    private void showIf(boolean available, Screen screen) {
        if (available) {
            show(screen);
        }
    }

    /** Shows {@code to} as a number key does: Backspace retraces no jump from before it (ADR 0052). */
    private void show(Screen to) {
        leaving(to);
        back.clear();
        screen = to;
    }

    /** Ends what the shown screen notes until it is left, as it is left for {@code to}. */
    private void leaving(Screen to) {
        if (screen == Screen.TERMS && to != Screen.TERMS && terms != null) {
            terms.leave();
            termsCalls.dropHeld();
        }
    }

    /**
     * Shows {@code to} as a jump from the shown screen, which Backspace goes back to (ADR 0052). The
     * oldest jump is forgotten beyond {@link #BACK_DEPTH}.
     */
    private void jump(Screen to) {
        if (to != screen) {
            pushBack();
        }
        leaving(to);
        screen = to;
    }

    /** Keeps where the shown screen is, for Backspace to go back to. */
    private void pushBack() {
        Documents leaving = screen == Screen.DOCUMENTS ? documents : null;
        Optional<DocumentsModel.Walk> walk = leaving == null ? Optional.empty() : leaving.walk();
        boolean leavesTerms = screen == Screen.TERMS
                || walk.filter(DocumentsModel.Walk.TERM_DOCS::equals).isPresent();
        // A search hit's [/] step the search screen, as a term's document's step the terms screen.
        boolean leavesSearch = screen == Screen.SEARCH
                || walk.filter(DocumentsModel.Walk.SEARCH_HITS::equals).isPresent();
        Long termsMark = null;
        if (leavesTerms && terms != null && terms.view() != null) {
            termsMark = nextTermsMark++;
            queueTermsCall(new Action.MarkTerms(terms.session(), termsMark));
        }
        back.push(new Back(
                screen,
                termsMark,
                leaving != null ? leaving.mark() : null,
                leavesSearch && search != null ? search.mark() : null,
                screen == Screen.COMMITS && commits != null ? commits.mark() : null));
        if (back.size() > BACK_DEPTH) {
            back.removeLast();
        }
    }

    /**
     * Backspace: the screen that the last jump came from, as it was left (ADR 0053), skipping those
     * the open index can't show anymore (ADR 0052). Returns what it has to fetch first.
     */
    private Optional<Action> goBack() {
        while (!back.isEmpty()) {
            Back to = back.pop();
            if (canShow(to.screen())) {
                return restore(to);
            }
        }
        return Optional.empty();
    }

    /** Shows the screen of {@code to} again as it was, with what it fetches. */
    private Optional<Action> restore(Back to) {
        Long termsMark = to.terms();
        if (terms != null && termsMark != null) {
            terms.closePrompt();
            termsCalls.dropHeld();
            queueTermsCall(new Action.RestoreTerms(terms.session(), termsMark));
        }
        if (commits != null && to.commits() != null) {
            commits.restore(to.commits());
        }
        Optional<SearchModel.Request.Cancel> searchCancel =
                search != null && to.search() != null ? search.restore(to.search()) : Optional.empty();
        Optional<Action> document = documents != null && to.documents() != null
                ? documentsAction(documents.restore(to.documents()).orElse(null))
                : Optional.empty();
        leaving(to.screen());
        screen = to.screen();
        if (searchCancel.isPresent()) {
            // The newer search's jobs are cancelled with the fetch, if the document needs one.
            if (document.orElse(null) instanceof Action.LoadDocument load) {
                List<Long> cancel = new ArrayList<>(load.cancel());
                cancel.addAll(searchCancel.get().jobs());
                return Optional.of(
                        new Action.LoadDocument(load.docId(), List.copyOf(cancel), load.locate(), load.matches()));
            }
            if (document.isEmpty()) {
                return searchCancel.flatMap(this::searchAction);
            }
        }
        return document.isPresent() ? document : initialRequest();
    }

    /** Whether {@code screen} is there to go back to: the open index supports it, and it was made. */
    private boolean canShow(Screen screen) {
        boolean made = switch (screen) {
            case OVERVIEW -> overview != null;
            case DOCUMENTS -> documents != null;
            case TERMS -> terms != null;
            case COMMITS -> commits != null;
            case SEARCH -> search != null;
            case ANALYSIS -> true;
            case CHECK -> check != null;
        };
        return made && supports(screen);
    }

    public void render(Frame frame) {
        Rect area = frame.area();
        // A theme with a background of its own paints it first (ADR 0095).
        frame.buffer().setStyle(area, Palette.current().base());
        // The analysis screen needs no index, so its tab shows without one.
        boolean tabsShown = hasIndex() || screen == Screen.ANALYSIS;
        List<Line> footer = notice != null && notice.inFooter()
                ? List.of(Line.from(Span.raw(" ")).append(notice.line()))
                : footerLines(area.width());
        // A legend that wraps takes a third of the screen at most, so the screen keeps the rest.
        int footerCap = Math.max(area.height() / 3, 1);
        int footerHeight = Math.min(footer.size(), footerCap);
        List<Rect> rows = Layout.vertical()
                .constraints(Constraint.length(tabsShown ? 1 : 0), Constraint.fill(), Constraint.length(footerHeight))
                .split(area);
        Rect body = rows.get(1);
        renderScreen(frame, body);
        if (tabsShown) {
            renderTabs(frame, rows.get(0));
        }
        frame.renderWidget(Paragraph.from(Text.from(footer)), rows.get(2));
        if (exportPrompt != null) {
            exportPrompt.render(frame, body);
        }
        if (prompt != null) {
            prompt.render(frame, body);
        }
        if (jars != null) {
            jars.render(frame, body);
        }
        if (convertWindow != null) {
            convertWindow.render(frame, body);
        }
        if (runtimeWindow != null) {
            runtimeWindow.render(frame, body);
        }
        if (goMenu != null) {
            goMenu.render(frame, body);
        }
        if (aboutWindow != null) {
            aboutWindow.render(frame, body);
        }
        if (logWindow != null) {
            logWindow.render(frame, body);
        }
    }

    /** Draws the shown screen into {@code body}. */
    private void renderScreen(Frame frame, Rect body) {
        if (screen == Screen.ANALYSIS) {
            analysis.render(frame, body);
        } else if (opened == null) {
            renderAbout(frame, body);
        } else if (screen == Screen.COMMITS) {
            Objects.requireNonNull(commits).render(frame, body);
        } else if (screen == Screen.CHECK && check != null) {
            check.render(frame, body);
        } else if (overview == null) {
            renderWithoutReader(frame, body);
        } else if (screen == Screen.SEARCH) {
            Objects.requireNonNull(search).render(frame, body);
        } else if (screen == Screen.TERMS) {
            Objects.requireNonNull(terms).render(frame, body);
        } else if (screen == Screen.DOCUMENTS) {
            Objects.requireNonNull(documents).render(frame, body);
        } else {
            overview.render(frame, body);
        }
    }

    /** The footer's lines: the legend of a prompt that takes the keys, or else the keys (ADR 0120). */
    private List<Line> footerLines(int width) {
        Optional<String> prompt = promptKeys();
        return prompt.isPresent() ? KeyLegend.lines(prompt.get(), width) : KeyLegend.lines(footerKeys(), width);
    }

    /**
     * The legend of the shown screen's prompt or popup while one takes every key; empty otherwise.
     * It follows the branches of {@link #renderScreen}.
     */
    private Optional<String> promptKeys() {
        if (screen == Screen.ANALYSIS) {
            return analysis.promptKeys();
        }
        if (opened == null || overview == null) {
            return Optional.empty();
        }
        return switch (screen) {
            case SEARCH -> Objects.requireNonNull(search).promptKeys();
            case TERMS ->
                Objects.requireNonNull(terms).prompting()
                        ? Optional.of(" type to seek   ⏎/Esc done   " + KeyLegend.CLEAR)
                        : Optional.empty();
            case DOCUMENTS -> documentsPromptKeys();
            default -> Optional.empty();
        };
    }

    private Optional<String> documentsPromptKeys() {
        Optional<Viewer> viewer = Objects.requireNonNull(documents).viewer();
        if (viewer.isPresent()) {
            return viewer.get().promptKeys();
        }
        if (documents.seeking()) {
            return Optional.of(" type to seek a field   ⏎/Esc done   " + KeyLegend.CLEAR);
        }
        if (documents.goingTo()) {
            return Optional.of(" type a document id   ⏎ go   Esc cancel   " + KeyLegend.CLEAR);
        }
        return Optional.empty();
    }

    /**
     * The footer's keys: what Esc stops, the shown screen's own, then {@code g}, Backspace and {@code
     * ?} (ADR 0120). The app's other keys are in the key list, and the tab line shows the numbers.
     */
    Keys footerKeys() {
        if (opened == null && screen != Screen.ANALYSIS) {
            return START_KEYS;
        }
        if (opened != null
                && overview == null
                && screen != Screen.ANALYSIS
                && screen != Screen.COMMITS
                && screen != Screen.CHECK) {
            return NO_READER_KEYS;
        }
        boolean viewing = viewing();
        Keys tail = Keys.builder()
                .keyIf(!jumps().isEmpty(), GO_TO, "g", "go to")
                .keyIf(!hasIndex(), APP, "q", "quit")
                .keyIf(!hasIndex(), APP, "o", "open")
                .keyIf(!viewing && !back.isEmpty(), APP, "⌫", "back")
                .key(APP, "?", "keys")
                .build();
        return (viewing ? Keys.NONE : stopKeys()).plus(screenKeys()).plus(tail);
    }

    /** What Esc stops, in the order {@link #escapeKey} stops it; none if nothing runs. */
    private Keys stopKeys() {
        String stops = null;
        if (overview != null && overview.busy()) {
            stops = "cancel scan";
        } else if (export != null) {
            stops = "cancel export";
        } else if (screen == Screen.SEARCH && searching()) {
            stops = "cancel";
        } else if (screen == Screen.DOCUMENTS && documents != null && documents.rebuilding()) {
            stops = "stop rebuild";
        } else if (screen == Screen.DOCUMENTS && documents != null && documents.filterBuilding()) {
            stops = "stop filter";
        } else if (screen == Screen.CHECK && checking()) {
            stops = "cancel check";
        }
        return stops == null ? Keys.NONE : Keys.builder().key(DO, "Esc", stops).build();
    }

    /** The shown screen's own keys; they follow the branches of {@link #renderScreen}. */
    private Keys screenKeys() {
        if (screen == Screen.ANALYSIS) {
            return analysis.keys();
        }
        if (opened == null) {
            return Keys.NONE;
        }
        if (screen == Screen.COMMITS) {
            return commits != null
                    ? commits.keys()
                    : Keys.builder()
                            .key(SHOW, "⏎", "segments")
                            .key(DO, "r", "read again")
                            .build();
        }
        if (screen == Screen.CHECK && check != null) {
            return check.keys();
        }
        if (overview == null) {
            return Keys.NONE;
        }
        return switch (screen) {
            case SEARCH -> Objects.requireNonNull(search).keys();
            case TERMS -> Objects.requireNonNull(terms).keys();
            case DOCUMENTS ->
                Objects.requireNonNull(documents).viewer().map(Viewer::keys).orElseGet(documents::keys);
            default -> overviewKeys();
        };
    }

    /** The overview's keys: those of the selected top term, or else of the selected field. */
    private Keys overviewKeys() {
        Keys.Builder keys = Keys.builder().key(SORT, "s/S", "sort");
        if (overview != null && overview.busy()) {
            return keys.build();
        }
        if (Objects.requireNonNull(overview).selectedTopTerm().isPresent()) {
            return keys.keyIf(Objects.requireNonNull(opened).supports(Feature.TERMS), SHOW, "⏎", "term's docs")
                    .key(SHOW, "+/-", "top N")
                    .build();
        }
        boolean topTerms = Objects.requireNonNull(opened).supports(Feature.TOP_TERMS);
        boolean stored = opened.supports(Feature.STORED_FIELDS);
        return keys.keyIf(topTerms, SHOW, "⏎", "terms")
                .keyIf(topTerms, SHOW, "+/-", "top N")
                .keyIf(topTerms, DO, "a", "all terms")
                .keyIf(stored, DO, "f", "stored fields")
                .keyIf(stored, DO, "b/B", "docs storing it")
                .key(DO, "W", "write a copy")
                .build();
    }

    private void renderAbout(Frame frame, Rect body) {
        List<Line> lines = new ArrayList<>(Logo.aboutLines(version));
        lines.add(Line.empty());
        lines.add(RuntimeLines.java(version));
        lines.add(Line.empty());
        lines.addAll(RuntimeLines.runtimes(runtimes, runtimeFolders));
        lines.add(Line.from(
                "No index open. Press o to open one, 6 to try an analyzer, X to add jars, or D to download runtimes."));
        lines.add(Line.from(
                "L shows the log" + (logFile == null ? "" : ", which is written to " + logFile + " too") + "."));
        Block block = bordered(" leia ");
        Rect inner = block.inner(body);
        frame.renderWidget(block, body);
        // The logo, a row below the border and two columns right of it, which look about the same,
        // only where it leaves room for the text; its top is cut off where it is too tall.
        Rect padded = new Rect(
                inner.x() + ABOUT_PADDING_LEFT,
                inner.y() + ABOUT_PADDING_TOP,
                Math.max(inner.width() - ABOUT_PADDING_LEFT, 0),
                Math.max(inner.height() - ABOUT_PADDING_TOP, 0));
        if (Logo.fitsBeside(padded, lines)) {
            Logo.renderBeside(frame, padded, lines);
        } else {
            frame.renderWidget(wrapped(lines, null, inner), inner);
        }
    }

    /**
     * The overview of an index opened without a reader: how it was opened. The screens that need a
     * reader can't be shown (ADR 0044).
     */
    private void renderWithoutReader(Frame frame, Rect body) {
        List<Line> lines = new ArrayList<>();
        lines.add(labelLine("Path", Objects.requireNonNull(opened).path()));
        lines.add(labelLine("Directory", directoryName(opened.directory())));
        lines.add(labelLine("Reader", "none: opened without a reader, so only the commits (4) and check (7) work"));
        if (opened.indexes().size() > 1) {
            lines.add(labelLine("Indexes", Integer.toString(opened.indexes().size())));
            for (String index : opened.indexes()) {
                lines.add(Line.from("  " + IndexFormat.relative(opened.path(), index)));
            }
        }
        frame.renderWidget(wrapped(lines, " Index ", body), body);
    }

    /** What the tab line says about the running export, once its prompt is closed. */
    private Optional<String> exportLine() {
        if (exportPrompt != null) {
            return Optional.empty();
        }
        return switch (export) {
            case null -> Optional.empty();
            case TermsExport termsExport ->
                Optional.of("Exporting " + termsExport.field() + ": "
                        + TextFormat.count(termsExport.termsWritten(), "term"));
            case DocumentExporting exporting -> documentExportLine(exporting);
        };
    }

    /** What the tab line says about a document export: the rebuild's progress, or the write. */
    private static Optional<String> documentExportLine(DocumentExporting exporting) {
        if (exporting.job() == null) {
            return Optional.empty();
        }
        ExportJob.Snapshot snapshot = exporting.job().snapshot();
        return switch (snapshot.state()) {
            case REBUILDING ->
                Optional.of("Exporting doc " + exporting.docId() + ": " + snapshot.scanned()
                        + (snapshot.total() != null ? "/" + snapshot.total() : "")
                        + " terms and points");
            case WRITING -> Optional.of("Exporting doc " + exporting.docId() + ": writing…");
            default -> Optional.empty();
        };
    }

    private Span tabSpan(Screen tab) {
        if (tab == screen) {
            return Span.styled(tab.title(), Palette.current().selection());
        }
        return supports(tab)
                ? Span.raw(tab.title())
                : Span.styled(tab.title(), Palette.current().muted());
    }

    /** What the tabs show after them, if anything: the notice, the running export or the index. */
    private @Nullable Line tabsLine() {
        Optional<String> exporting = exportLine();
        if (notice != null && !notice.inFooter()) {
            return notice.line();
        }
        if (exporting.isPresent()) {
            return Line.from(exporting.get());
        }
        return opened != null ? marker(opened) : null;
    }

    /** The tabs, and the notice, the running export or how the index was opened, right-aligned after them. */
    // The tabs are drawn in the order Screen declares them
    @SuppressWarnings("EnumOrdinal")
    private void renderTabs(Frame frame, Rect area) {
        Line line = tabsLine();
        // Without padding, the tabs leave the line more room when it needs it.
        boolean compact = line != null && Math.max(area.width() - TABS_WIDTH - 1, 0) < line.width();
        int tabsWidth = compact ? COMPACT_TABS_WIDTH : TABS_WIDTH;
        Rect tabs = area;
        if (line != null) {
            List<Rect> parts = Layout.horizontal()
                    .constraints(Constraint.length(tabsWidth), Constraint.length(1), Constraint.fill())
                    .split(area);
            tabs = parts.get(0);
            Rect room = parts.get(2);
            // TamboUI's paragraph ignores the alignment of a line, only its own counts.
            frame.renderWidget(
                    Paragraph.builder()
                            .text(Text.from(cut(line, room.width())))
                            .right()
                            .build(),
                    room);
        }
        String padding = compact ? "" : " ";
        List<Span> spans = new ArrayList<>();
        for (Screen tab : Screen.values()) {
            if (tab.ordinal() > 0) {
                spans.add(Span.raw("│"));
            }
            spans.add(Span.raw(padding));
            spans.add(tabSpan(tab));
            spans.add(Span.raw(padding));
        }
        frame.renderWidget(Paragraph.from(Line.from(spans)), tabs);
    }

    /** {@code line} cut to {@code width} columns, ending in {@code …} if it was cut, with its styles. */
    private static Line cut(Line line, int width) {
        if (line.width() <= width) {
            return line;
        }
        List<Span> spans = new ArrayList<>();
        int left = Math.max(width - 1, 0);
        Style last = Style.EMPTY;
        for (Span span : line.spans()) {
            String text = CharWidth.substringByWidth(span.content(), left);
            spans.add(Span.styled(text, span.style()));
            last = span.style();
            left -= CharWidth.of(text);
            if (text.length() < span.content().length()) {
                break;
            }
        }
        spans.add(Span.styled("…", last));
        return Line.from(spans);
    }

    /** How wide the tabs are: each title with a space on either side, and a divider between two. */
    static final int TABS_WIDTH = tabsWidth(2);

    /** How wide the tabs are without the spaces around the titles. */
    static final int COMPACT_TABS_WIDTH = tabsWidth(0);

    private static int tabsWidth(int padding) {
        int width = Screen.values().length - 1;
        for (Screen screen : Screen.values()) {
            width += screen.title().length() + padding;
        }
        return width;
    }

    /**
     * What the tab line says about how the index was opened, if not as usual: without a reader, or
     * with several index directories. Null otherwise.
     */
    private static @Nullable Line marker(Opened opened) {
        int count = opened.indexes().size();
        String oldLucene = opened.oldLucene();
        String text;
        if (opened.noReader()) {
            text = count == 1 ? "no reader" : "no reader, " + count + INDEXES;
        } else if (oldLucene != null) {
            text = oldLucene;
        } else if (count > 1) {
            text = count + INDEXES;
        } else {
            return null;
        }
        return Line.styled(text, Palette.current().warning());
    }

    /** How the overview names the {@code Directory} that was asked for. */
    private static String directoryName(DirectoryImpl directory) {
        return switch (directory) {
            case FS -> "FSDirectory.open (Lucene's choice)";
            case MMAP -> "MMapDirectory";
            case NIO -> "NIOFSDirectory";
        };
    }

    private static Block bordered(String title) {
        return Panels.box(title);
    }

    /** {@code lines} wrapped at word boundaries to fit {@code area}, in a bordered block if {@code title} isn't null. */
    private static Paragraph wrapped(List<Line> lines, @Nullable String title, Rect area) {
        return title != null
                ? Panels.wrapped(lines, bordered(title), area)
                : Paragraph.from(Text.from(Panels.wrap(lines, area.width())));
    }
}
