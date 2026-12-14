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
import io.github.mfuerstenau.leia.client.documents.DocumentsViews;
import io.github.mfuerstenau.leia.client.overview.FieldTerm;
import io.github.mfuerstenau.leia.client.overview.OverviewViews;
import io.github.mfuerstenau.leia.client.platform.DefaultJars;
import io.github.mfuerstenau.leia.client.platform.PathCompletion;
import io.github.mfuerstenau.leia.client.platform.RuntimesDirs;
import io.github.mfuerstenau.leia.client.terms.TermHit;
import io.github.mfuerstenau.leia.client.terms.TermsViews;
import io.github.mfuerstenau.leia.client.values.IndexFormat;
import io.github.mfuerstenau.leia.i18n.Arg;
import io.github.mfuerstenau.leia.i18n.BrokenFile;
import io.github.mfuerstenau.leia.i18n.Lang;
import io.github.mfuerstenau.leia.i18n.LangChoice;
import io.github.mfuerstenau.leia.i18n.Tr;
import io.github.mfuerstenau.leia.protocol.app.analysis.AnalysisView;
import io.github.mfuerstenau.leia.protocol.app.check.CheckView;
import io.github.mfuerstenau.leia.protocol.app.commits.CommitsJump;
import io.github.mfuerstenau.leia.protocol.app.commits.CommitsView;
import io.github.mfuerstenau.leia.protocol.app.convert.ConvertView;
import io.github.mfuerstenau.leia.protocol.app.documents.DocumentsFilter;
import io.github.mfuerstenau.leia.protocol.app.documents.DocumentsJump;
import io.github.mfuerstenau.leia.protocol.app.documents.DocumentsMatchQuery;
import io.github.mfuerstenau.leia.protocol.app.documents.DocumentsView;
import io.github.mfuerstenau.leia.protocol.app.documents.DocumentsWalk;
import io.github.mfuerstenau.leia.protocol.app.export.ExportView;
import io.github.mfuerstenau.leia.protocol.app.export.StartExportWindowParams;
import io.github.mfuerstenau.leia.protocol.app.log.LogView;
import io.github.mfuerstenau.leia.protocol.app.open.OpenView;
import io.github.mfuerstenau.leia.protocol.app.overview.OverviewStoredFields;
import io.github.mfuerstenau.leia.protocol.app.overview.OverviewView;
import io.github.mfuerstenau.leia.protocol.app.overview.StoredFieldsScanState;
import io.github.mfuerstenau.leia.protocol.app.runtimes.RuntimesView;
import io.github.mfuerstenau.leia.protocol.app.runtimes.RuntimesWindowState;
import io.github.mfuerstenau.leia.protocol.app.search.SearchHandOff;
import io.github.mfuerstenau.leia.protocol.app.search.SearchMode;
import io.github.mfuerstenau.leia.protocol.app.search.SearchView;
import io.github.mfuerstenau.leia.protocol.app.session.SessionChanged;
import io.github.mfuerstenau.leia.protocol.app.terms.TermsDocument;
import io.github.mfuerstenau.leia.protocol.app.terms.TermsDocumentKind;
import io.github.mfuerstenau.leia.protocol.app.terms.TermsRowKind;
import io.github.mfuerstenau.leia.protocol.app.terms.TermsView;
import io.github.mfuerstenau.leia.protocol.document.BytesValue;
import io.github.mfuerstenau.leia.protocol.document.StoredValue;
import io.github.mfuerstenau.leia.protocol.filter.StartFilterParams;
import io.github.mfuerstenau.leia.protocol.index.DirectoryImpl;
import io.github.mfuerstenau.leia.protocol.index.Feature;
import io.github.mfuerstenau.leia.protocol.index.GetIndexStatsResult;
import io.github.mfuerstenau.leia.protocol.index.IndexCommitStats;
import io.github.mfuerstenau.leia.protocol.index.IndexEntry;
import io.github.mfuerstenau.leia.protocol.index.IndexField;
import io.github.mfuerstenau.leia.protocol.index.OpenIndexResult;
import io.github.mfuerstenau.leia.protocol.index.OpenMode;
import io.github.mfuerstenau.leia.protocol.index.ReaderInfo;
import io.github.mfuerstenau.leia.protocol.index.ReopenIndexResult;
import io.github.mfuerstenau.leia.protocol.index.SkippedIndex;
import io.github.mfuerstenau.leia.protocol.jars.AddJarsResult;
import io.github.mfuerstenau.leia.protocol.jars.GetRuntimesResult;
import io.github.mfuerstenau.leia.protocol.version.VersionResult;
import io.github.mfuerstenau.leia.tui.about.AboutWindow;
import io.github.mfuerstenau.leia.tui.about.RuntimeLines;
import io.github.mfuerstenau.leia.tui.analysis.Analysis;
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
import io.github.mfuerstenau.leia.tui.text.Words;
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
import java.nio.file.Path;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.List;
import java.util.Objects;
import java.util.Optional;
import java.util.OptionalLong;
import java.util.Set;
import org.jspecify.annotations.Nullable;

/**
 * The application state: what is on screen and what a key does. It makes no calls itself: {@link
 * #handleKey} returns an {@link Action}, the {@link Session} makes the calls and reports back with
 * {@link #opened}, {@link #openedWithoutReader}, {@link #statsFailed}, {@link #reopened}, {@link
 * #reopenUnchanged}, {@link #reopenFailed}, {@link #closed}, and the {@code open*}, {@code scan*},
 * {@code commit*}, {@code terms*} and {@code postings*} methods.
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
    private Keys startKeys() {
        return Keys.builder(words)
                .key(APP, "q", "tui-key-quit")
                .key(APP, "o", "tui-key-open")
                .key(APP, "6", "tui-key-analysis")
                .key(APP, "X", "tui-key-jars")
                .key(APP, "D", "tui-key-runtimes")
                .key(APP, "L", "tui-key-log")
                .key(APP, "T", "tui-key-theme")
                .more(APP, "N", "tui-key-language")
                .key(APP, "?", "tui-key-keys")
                .build();
    }

    /** The footer of an index opened without a reader, on the screens that need one. */
    private Keys noReaderKeys() {
        return Keys.builder(words)
                .key(APP, "q", "tui-key-quit")
                .key(APP, "o", "tui-key-open")
                .key(APP, "c", "tui-key-close")
                .key(APP, "1-7", "tui-key-screen")
                .key(APP, "?", "tui-key-keys")
                .build();
    }

    /** The major of the Lucene that reads the newest indexes, leia-lucene10's (ADR 0071). */
    static final int NEWEST_LUCENE_MAJOR = 10;

    private final VersionResult version;

    /** The directory that {@code ~} stands for in the prompt. */
    private final @Nullable Path home;

    /** The {@code Directory} the open index was opened through, as its open window said (ADR 0020, ADR 0150). */
    private DirectoryImpl directory = DirectoryImpl.FS;

    /** What is open, or null. */
    private @Nullable Opened opened;

    /** The overview of the open index; null without one, or without a reader. */
    private @Nullable Overview overview;

    /** The commits screen of the open index, with or without a reader; null without one. */
    private @Nullable Commits commits;

    /** The operations, held keys and fetches of the commits screen's session (ADR 0145). */
    private final ScreenCalls commitsCalls = new ScreenCalls();

    private final ScreenCalls checkCalls = new ScreenCalls();

    /** The operations, held keys and fetches of the convert window's session (ADR 0147). */
    private final ScreenCalls convertCalls = new ScreenCalls();

    /** The operations, held keys and fetches of the runtimes window's session (ADR 0148). */
    private final ScreenCalls runtimesCalls = new ScreenCalls();

    /** The operations, held keys and fetches of the log window's session (ADR 0151). */
    private final ScreenCalls logCalls = new ScreenCalls();

    /** The id of the next mark of the commits screen's session (ADR 0054). */
    private long nextCommitsMark = 1;

    /** The terms screen of the open index; null without one, or without a reader. */
    private @Nullable Terms terms;

    /** The documents screen of the open index; null without one, or without a reader. */
    private @Nullable Documents documents;

    /** The format of each point field, which the terms and documents screens share (ADR 0041). */
    private PointFormats pointFormats = new PointFormats();

    /** The search screen of the open index; null without one, or without a reader. */
    private @Nullable Search search;

    /**
     * The check screen of the open path, with or without a reader; null without one. Its session
     * starts when it is first shown (ADR 0146).
     */
    private @Nullable Check check;

    /**
     * The words in the language chosen (ADR 0155), which every screen, window and form takes its own
     * from: English until {@link #withLanguage}, and replaced in place by a switch.
     */
    private final Words words = Words.english();

    /**
     * The analysis screen, which needs no index: its session starts with the TUI, and outlives each
     * index (ADR 0144).
     */
    private final Analysis analysis = new Analysis(words);

    /** The analysis screen's operations, held keys and fetches (ADR 0144). */
    private final ScreenCalls analysisCalls = new ScreenCalls();

    /** Whether the analysis screen's session was asked to start, and hasn't answered yet. */
    private boolean analysisStarting;

    /** The viewer's fetches of stored values whose reply is still to come. */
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

    /** The documents screen's operations, held keys and fetches (ADR 0140). */
    private final ScreenCalls documentsCalls = new ScreenCalls();

    /** The text of the field seek to send once the documents screen's operation before is answered; null if none waits. */
    private @Nullable String documentsSeek;

    /** The id of the next mark of the documents screen (ADR 0141). */
    private long nextDocumentsMark = 1;

    /**
     * The newest version announced of each session whose screen shows no view yet: a session that
     * starts with the index notifies before the app takes its first view (ADR 0140).
     */
    private final java.util.Map<Long, Long> unclaimed = new java.util.HashMap<>();

    /** The search screen's operations, held keys and fetches (ADR 0143). */
    private final ScreenCalls searchCalls = new ScreenCalls();

    /** The id of the next mark of the search screen (ADR 0143). */
    private long nextSearchMark = 1;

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
            @Nullable Long documents,
            @Nullable Long search,
            Commits.@Nullable Mark commits) {

        Back withoutMarks() {
            return new Back(screen, null, null, null, null);
        }
    }

    /** The open window's prompt (ADR 0150), or null. */
    private @Nullable PathPrompt prompt;

    /** The operations, held keys and fetches of the open window's session (ADR 0150). */
    private final ScreenCalls openCalls = new ScreenCalls();

    /** The path that the open window opens once its session started: the command line's, or a copy's; or null. */
    private @Nullable String openOnStart;

    /** Whether the screens of what the open window opened are being started (ADR 0150). */
    private boolean startingScreens;

    /** What the last reopen came to, on the tab line until the next key; or null. */
    private @Nullable Notice notice;

    /** The language chosen and what chose it (ADR 0155 §9), English until {@link #withLanguage}. */
    private LangChoice language = new LangChoice(Lang.EN, LangChoice.Source.DEFAULT, null);

    /** The languages that {@code N} on the start screen cycles (ADR 0155 §9): the bundled ones until {@link #withLanguage}. */
    private List<Lang> languages = List.of(Lang.EN);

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

    /** The log window, while it is open; or null. */
    private @Nullable LogWindow logWindow;

    /** The about window, while it is open; or null. */
    private @Nullable AboutWindow aboutWindow;

    /** The menu that {@code g} opened, which takes the next key (ADR 0120); null while closed. */
    private @Nullable GoMenu goMenu;

    /** Where the log is written to, for the about screen; empty if it is dropped. */
    private @Nullable Path logFile;

    /** Whether an open, reopen or close runs. */
    private boolean busy;

    /**
     * The export window of the terms of a field (ADR 0022) or of a document (ADR 0030), from its
     * prompt until the export ends (ADR 0149); or null. There is at most one. Its prompt shows until
     * the export runs, and the tab line its progress after that.
     */
    private @Nullable ExportPrompt exportPrompt;

    /** The operations, held keys and fetches of the export window's session (ADR 0149). */
    private final ScreenCalls exportCalls = new ScreenCalls();

    public App(VersionResult version, @Nullable Path home) {
        this.version = version;
        this.home = home;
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

    /** The language that {@code Main} chose, with its translator, and no file left out. */
    public App withLanguage(LangChoice language, Tr tr, List<Lang> languages) {
        return withLanguage(language, tr, languages, List.of());
    }

    /**
     * The language that {@code Main} chose, with its translator (ADR 0155 §9), and the language files
     * left out (§8). The start screen names a code that is no language's once, since the user just
     * named it; else the files left out, over a theme left out.
     */
    public App withLanguage(LangChoice language, Tr tr, List<Lang> languages, List<BrokenFile> leftOut) {
        this.language = language;
        this.languages = List.copyOf(languages);
        words.use(tr);
        String unknown = language.unknown();
        if (unknown != null) {
            notice = new Notice.LanguageUnknown(unknown, language.source());
        } else if (!leftOut.isEmpty()) {
            notice = new Notice.LanguagesLeftOut(leftOut);
        }
        return this;
    }

    /** The translator into the language chosen. */
    public Tr tr() {
        return words.tr();
    }

    /** The words in the language chosen, which the screens and the session take theirs from. */
    public Words words() {
        return words;
    }

    /** The jars popup shows the folder of runtimes (ADR 0044), and marks the jars that came from it. */
    public App withRuntimeFolders(RuntimesDirs runtimeFolders) {
        this.runtimeFolders = runtimeFolders;
        return this;
    }

    /** The about screen says that {@code file} has the log window's records too (ADR 0087). */
    public App withLogFile(@Nullable Path file) {
        this.logFile = file;
        return this;
    }

    /** The about screen says which runtimes are loaded, and why the others aren't (ADR 0072, ADR 0073). */
    public void runtimesLoaded(GetRuntimesResult runtimes) {
        this.runtimes = runtimes;
    }

    public boolean hasIndex() {
        return opened != null;
    }

    /** Whether an open, reopen or close runs: then no key but Ctrl+C does anything. */
    public boolean busy() {
        return busy;
    }

    /**
     * Shows {@code path} being opened with {@code mode}, for an open that no key started (the
     * command line's path, or a copy's): an open window whose session opens it once started (ADR
     * 0150). Returns the start of the session.
     */
    public Action openPath(String path, OpenMode mode) {
        prompt = new PathPrompt(words, home, path, true);
        openOnStart = path;
        busy = true;
        return openCalls.call(new Action.StartOpenWindow(path, mode));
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
        overview = new Overview(words, view);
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
                        : new Opened.OldLucene(
                                stats.indexes().getFirst().createdVersionMajor(), luceneRuntime, server));
        if (!supports(screen)) {
            screen = Screen.OVERVIEW;
        }
        back.clear();
        commits = new Commits(words);
        forgetCommitsCalls();
        check = new Check(words);
        forgetCheckCalls();
        pointFormats = new PointFormats();
        terms = new Terms(words, opened.features()).withPointFormats(pointFormats);
        forgetTermsCalls();
        documents = new Documents(words, opened.features()).withPointFormats(pointFormats);
        forgetDocumentsCalls();
        search = new Search(words, opened.features());
        forgetSearchCalls();
        forgetOpen();
        forgetExport();
        busy = false;
        return initialRequest();
    }

    /**
     * Shows the index opened without a reader (ADR 0021): only the commits and check screens work,
     * and the commits are shown unless the analysis or check screen is. The backend stopped the jobs
     * of the previous index. Returns what the shown screen has to fetch first.
     */
    public Optional<Action> openedWithoutReader(OpenIndexResult result) {
        overview = null;
        forgetOverviewCalls();
        terms = null;
        forgetTermsCalls();
        documents = null;
        forgetDocumentsCalls();
        search = null;
        forgetSearchCalls();
        opened = new Opened(
                result.path(),
                true,
                directory,
                result.indexes().stream().map(IndexEntry::path).toList(),
                result.skipped().stream().map(SkippedIndex::path).toList(),
                result.features(),
                null);
        commits = new Commits(words);
        forgetCommitsCalls();
        check = new Check(words);
        forgetCheckCalls();
        if (screen != Screen.ANALYSIS && screen != Screen.CHECK) {
            screen = Screen.COMMITS;
        }
        back.clear();
        forgetOpen();
        forgetExport();
        busy = false;
        return initialRequest();
    }

    /**
     * Shows the reopened index (ADR 0019) where the user was. The backend stopped the jobs of the old
     * index, and forgot the filter, which the documents screen's session builds again. The screens offer what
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
     * 0140). The backend stopped the jobs of the old index, and forgot the filter, which the documents
     * screen's session builds again (ADR 0032). The screens offer what {@code features} allow: on an index that a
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
            reopened = words.t(
                    "tui-reopened-indexes", Arg.number("changed", changed), Arg.number("count", indexes.size()));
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
        // The search screen's session took the new fields itself, and notifies its view (ADR 0143).
        search = search != null ? search.withFeatures(features) : new Search(words, features);
        searchCalls.dropHeld();
        overview = overview.reopened(view);
        forgetOverviewCalls();
        // The terms screen's session took the new fields itself, and notifies its view (ADR 0140).
        terms = terms != null
                ? terms.withFeatures(features)
                : new Terms(words, features).withPointFormats(pointFormats);
        termsCalls.dropHeld();
        termsStepping = false;
        // The commits screen's session read the commits again itself, and notifies its view (ADR 0145).
        commitsCalls.dropHeld();
        // The documents screen's session took the new index itself, and builds its filter again (ADR 0032).
        boolean rebuildsFilter = documents != null
                && documents.view() != null
                && Objects.requireNonNull(documents.view())
                        .filter()
                        .filter(filter -> !filter.error())
                        .isPresent();
        documents = documents != null
                ? documents.withFeatures(features)
                : new Documents(words, features).withPointFormats(pointFormats);
        documentsCalls.dropHeld();
        // The marks hold the old reader's terms, postings and documents: back shows the latest state.
        List<Back> jumps = back.stream().map(Back::withoutMarks).toList();
        back.clear();
        back.addAll(jumps);
        // The check screen's session says the check stopped, and lists the targets again (ADR 0146).
        checkCalls.dropHeld();
        if (exportPrompt != null) {
            reopened = words.t("tui-reopened-export-stopped", Arg.text("reopened", reopened));
            // The reopen stopped it (ADR 0149): its session goes.
            if (exportPrompt.session() > 0) {
                queued.add(new Action.CloseSession(exportPrompt.session()));
            }
        }
        forgetExport();
        if (rebuildsFilter) {
            reopened = words.t("tui-reopened-rebuilding-filter", Arg.text("reopened", reopened));
        }
        notice = new Notice.Reopened(reopened);
        busy = false;
        return initialRequest().or(this::fetchOverview);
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
                        : words.t("common-count-indexes", Arg.number("count", indexes.size())));
        busy = false;
    }

    /** The open index stays open, and is shown as it was. */
    public void reopenFailed(String error) {
        notice = new Notice.Failed(error);
        busy = false;
    }

    /**
     * The index opened, but its overview can't show it, so it was closed again rather than kept open
     * unseen: says why.
     */
    public void statsFailed(String error) {
        closed();
        forgetOpen();
        notice = new Notice.Failed(error);
    }

    /** The backend stopped the jobs of the closed index. */
    public void closed() {
        opened = null;
        overview = null;
        forgetOverviewCalls();
        commits = null;
        forgetCommitsCalls();
        check = null;
        forgetCheckCalls();
        convertWindow = null;
        convertCalls.forget();
        terms = null;
        forgetTermsCalls();
        documents = null;
        forgetDocumentsCalls();
        search = null;
        forgetSearchCalls();
        forgetExport();
        back.clear();
        busy = false;
    }

    /** What the shown screen has to fetch first, if anything. */
    private Optional<Action> initialRequest() {
        if (screen == Screen.CHECK && check != null && check.view() == null && !checkCalls.waiting()) {
            // The check screen's session starts when it is first shown (ADR 0146).
            return Optional.of(checkCalls.call(new Action.StartCheckScreen()));
        }
        return Optional.empty();
    }

    /**
     * What the check screen does with a key that isn't one of the app's (ADR 0146). While an operation
     * of its session waits for its answer, the key waits too.
     */
    private Optional<Action> checkKey(KeyEvent key) {
        if (checkCalls.waiting()) {
            checkCalls.hold(key);
            return Optional.empty();
        }
        return checkInput(Objects.requireNonNull(check).handleKey(key).orElse(null));
    }

    /** Turns what a key on the check screen asks for into an operation of its session, or a notice. */
    private Optional<Action> checkInput(Check.@Nullable Input input) {
        return switch (input) {
            case null -> Optional.empty();
            case Check.Input.Consumed _ -> Optional.empty();
            case Check.Input.Unsupported unsupported -> {
                // Not reason(): an index without a reader may lack levels too.
                notice = new Notice.NotSupported(unsupported.what(), notFor());
                yield Optional.empty();
            }
            case Check.Op op -> checkCall(op);
        };
    }

    /** {@code op}, an operation of the check screen's session: its keys wait for its answer. */
    private Optional<Action> checkCall(Check.Op op) {
        if (check == null || check.view() == null) {
            return Optional.empty();
        }
        return Optional.of(checkCalls.call(new Action.CheckOp(check.session(), op)));
    }

    /** The check screen's session started on its first showing (ADR 0146): its first view. */
    public Optional<Action> checkStarted(CheckView view) {
        checkCalls.answered();
        if (check == null) {
            return Optional.empty();
        }
        claim(view.session(), checkCalls);
        return checkShown(view).or(this::fetchCheck);
    }

    /**
     * An operation of the check screen's session answered its view: shows it, and takes the keys that
     * waited for it, up to the next operation, which it returns.
     */
    public Optional<Action> checkAnswered(CheckView view) {
        checkCalls.answered();
        return checkShown(view).or(this::fetchCheck);
    }

    /**
     * An operation of the check screen's session, or its start, failed: the keys that waited for it
     * are dropped, and the error, if any, is a notice; none for a session that ended meanwhile.
     */
    public Optional<Action> checkFailed(@Nullable String error) {
        checkCalls.failed();
        if (error != null) {
            notice = new Notice.Failed(error);
        }
        return Optional.empty();
    }

    /** The fetch of the check screen's view answered: shows it, and fetches again if a newer one was announced meanwhile. */
    public Optional<Action> checkFetched(CheckView view) {
        checkCalls.fetched();
        return checkShown(view).or(this::fetchCheck);
    }

    /** The fetch of the check screen's view failed, such as for a session that ended meanwhile. */
    public void checkFetchFailed() {
        checkCalls.fetched();
    }

    /** Shows {@code view}, then the keys that waited. */
    private Optional<Action> checkShown(CheckView view) {
        if (check == null) {
            return Optional.empty();
        }
        check.show(view);
        if (checkCalls.waiting()) {
            return Optional.empty();
        }
        return replayCheckKeys();
    }

    /** The fetch of the check screen's newest view, unless it is shown or fetched. */
    private Optional<Action> fetchCheck() {
        CheckView shown = check == null ? null : check.view();
        if (shown == null || !checkCalls.fetchDue(shown.version())) {
            return Optional.empty();
        }
        checkCalls.fetching();
        return Optional.of(new Action.FetchCheck(shown.session()));
    }

    /** Takes the keys that waited, until one asks for something, while the check screen is shown: Esc as the app takes it. */
    private Optional<Action> replayCheckKeys() {
        while (!checkCalls.waiting() && checkCalls.holding()) {
            KeyEvent key = Objects.requireNonNull(checkCalls.nextHeld());
            if (screen != Screen.CHECK || check == null) {
                checkCalls.dropHeld();
                return Optional.empty();
            }
            Optional<Action> next = key.code() == KeyCode.ESCAPE
                    ? escapeKey()
                    : checkInput(check.handleKey(key).orElse(null));
            if (next.isPresent()) {
                if (!checkCalls.waiting()) {
                    // Another screen's action: the check screen's keys after it are gone.
                    checkCalls.dropHeld();
                }
                return next;
            }
        }
        return Optional.empty();
    }

    /** Forgets the operations, held keys and fetches of the check screen before, as its session went. */
    private void forgetCheckCalls() {
        checkCalls.forget();
    }

    /**
     * What the analysis screen does with a key that isn't one of the app's (ADR 0144). While an
     * operation of its session waits for its answer, the key waits too; the line and the popups take
     * their keys at once.
     */
    private Optional<Action> analysisKey(KeyEvent key) {
        if (!analysis.prompting() && analysisWaiting()) {
            analysisCalls.hold(key);
            return Optional.empty();
        }
        return analysisInput(analysis.handleKey(key).orElse(null));
    }

    /** Whether the analysis screen's keys wait: for an operation's answer, or for its session to start. */
    private boolean analysisWaiting() {
        return analysisCalls.waiting() || analysis.waiting();
    }

    /** Turns what a key on the analysis screen asks for into an operation of its session. */
    private Optional<Action> analysisInput(Analysis.@Nullable Input input) {
        return switch (input) {
            case null -> Optional.empty();
            case Analysis.Input.Consumed _ -> Optional.empty();
            case Analysis.Op op -> analysisCall(op);
        };
    }

    /** {@code op}, an operation of the analysis screen's session: its keys wait for its answer. */
    private Optional<Action> analysisCall(Analysis.Op op) {
        if (analysis.view() == null) {
            return Optional.empty();
        }
        return Optional.of(analysisCalls.call(new Action.AnalysisOp(analysis.session(), op)));
    }

    /** Starts the analysis screen's session, once, as the TUI starts (ADR 0144). */
    public Action startAnalysis() {
        analysisStarting = true;
        return new Action.StartAnalysis();
    }

    /** The analysis screen's session started with the TUI (ADR 0144): its first view. */
    public Optional<Action> analysisStarted(AnalysisView view) {
        analysisStarting = false;
        claim(view.session(), analysisCalls);
        return analysisShown(view).or(this::fetchAnalysis);
    }

    /**
     * An operation of the analysis screen's session answered its view: shows it, and takes the keys
     * that waited for it, up to the next operation, which it returns.
     */
    public Optional<Action> analysisAnswered(AnalysisView view) {
        analysisCalls.answered();
        return analysisShown(view).or(this::fetchAnalysis);
    }

    /** An operation of the analysis screen's session failed: the keys that waited for it are dropped, and the error is a notice. */
    public Optional<Action> analysisFailed(@Nullable String error) {
        analysisCalls.failed();
        if (error != null) {
            notice = new Notice.Failed(error);
        }
        return Optional.empty();
    }

    /** The fetch of the analysis screen's view answered: shows it, and fetches again if a newer one was announced meanwhile. */
    public Optional<Action> analysisFetched(AnalysisView view) {
        analysisCalls.fetched();
        return analysisShown(view).or(this::fetchAnalysis);
    }

    /** The analysis screen's session could not start: the screen stays empty, and says why. */
    public void analysisStartFailed(String error) {
        analysisStarting = false;
        notice = new Notice.Failed(error);
    }

    /** The fetch of the analysis screen's view failed. */
    public void analysisFetchFailed() {
        analysisCalls.fetched();
    }

    /** Shows {@code view}, then the keys that waited. */
    private Optional<Action> analysisShown(AnalysisView view) {
        analysis.show(view);
        if (analysisCalls.waiting()) {
            return Optional.empty();
        }
        return replayAnalysisKeys();
    }

    /** The fetch of the analysis screen's newest view, unless it is shown or fetched. */
    private Optional<Action> fetchAnalysis() {
        AnalysisView shown = analysis.view();
        if (shown == null || !analysisCalls.fetchDue(shown.version())) {
            return Optional.empty();
        }
        analysisCalls.fetching();
        return Optional.of(new Action.FetchAnalysis(shown.session()));
    }

    /** Takes the keys that waited, until one asks for something, while the analysis screen is shown. */
    private Optional<Action> replayAnalysisKeys() {
        while (!analysisWaiting() && analysisCalls.holding()) {
            KeyEvent key = Objects.requireNonNull(analysisCalls.nextHeld());
            if (screen != Screen.ANALYSIS) {
                analysisCalls.dropHeld();
                return Optional.empty();
            }
            Optional<Action> next = analysisInput(analysis.handleKey(key).orElse(null));
            if (next.isPresent()) {
                if (!analysisCalls.waiting()) {
                    // Another screen's action: the analysis screen's keys after it are gone.
                    analysisCalls.dropHeld();
                }
                return next;
            }
        }
        return Optional.empty();
    }

    /** Whether the analysis screen waits: for its session to start, an operation's answer, a fetch, or an analysis. */
    boolean analyzing() {
        return analysisStarting || analysisCalls.waiting() || analysisCalls.fetchingNow() || analysis.busy();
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

    /** Shows what the jars added; the analysis screen's session fetches its components again itself (ADR 0144 §8). */
    public void jarsAdded(AddJarsResult result) {
        if (jars != null) {
            jars.added(result);
        }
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

    /** The runtimes window's session started: its first view; if the window went meanwhile, the close of the session. */
    public Optional<Action> runtimesStarted(RuntimesView view) {
        runtimesCalls.answered();
        if (runtimeWindow == null) {
            return Optional.of(new Action.CloseSession(view.session()));
        }
        claim(view.session(), runtimesCalls);
        return runtimesShown(view).or(this::fetchRuntimes);
    }

    /**
     * An operation of the runtimes window's session answered its view: shows it, and takes the keys
     * that waited for it, up to the next operation, which it returns.
     */
    public Optional<Action> runtimesAnswered(RuntimesView view) {
        runtimesCalls.answered();
        return runtimesShown(view).or(this::fetchRuntimes);
    }

    /**
     * An operation of the runtimes window's session, or its start, failed: the keys that waited for
     * it are dropped, a window without a session closes, and the error, if any, is a notice; none for
     * a session that ended meanwhile.
     */
    public Optional<Action> runtimesFailed(@Nullable String error) {
        runtimesCalls.failed();
        if (runtimeWindow != null && runtimeWindow.view() == null) {
            runtimeWindow = null;
            if (error != null) {
                notice = new Notice.CannotDownload(error);
            }
            return Optional.empty();
        }
        if (error != null) {
            notice = new Notice.Failed(error);
        }
        return Optional.empty();
    }

    /** The fetch of the runtimes window's view answered: shows it, and fetches again if a newer one was announced meanwhile. */
    public Optional<Action> runtimesFetched(RuntimesView view) {
        runtimesCalls.fetched();
        return runtimesShown(view).or(this::fetchRuntimes);
    }

    /** The fetch of the runtimes window's view failed, such as for a session that was closed meanwhile. */
    public void runtimesFetchFailed() {
        runtimesCalls.fetched();
    }

    /**
     * Shows {@code view} in the window of {@code D}, then the keys that waited. Once the window is
     * done, the about screen shows the runtimes' states as the load left them.
     */
    private Optional<Action> runtimesShown(RuntimesView view) {
        RuntimeWindow window = runtimeWindow;
        if (window == null || (window.view() != null && window.session() != view.session())) {
            return Optional.empty();
        }
        window.show(view);
        if (view.state() == RuntimesWindowState.DONE && !view.loadLines().isEmpty()) {
            runtimes = new GetRuntimesResult(view.runtimes(), runtimes == null ? List.of() : runtimes.servers());
        }
        if (runtimesCalls.waiting()) {
            return Optional.empty();
        }
        return replayRuntimesKeys();
    }

    /** The fetch of the runtimes window's newest view, unless it is shown or fetched. */
    private Optional<Action> fetchRuntimes() {
        RuntimesView shown = runtimeWindow == null ? null : runtimeWindow.view();
        if (shown == null || !runtimesCalls.fetchDue(shown.version())) {
            return Optional.empty();
        }
        runtimesCalls.fetching();
        return Optional.of(new Action.FetchRuntimes(shown.session()));
    }

    /** Takes the keys that waited, until one asks for something, while the window of {@code D} is open. */
    private Optional<Action> replayRuntimesKeys() {
        while (!runtimesCalls.waiting() && runtimesCalls.holding()) {
            KeyEvent key = Objects.requireNonNull(runtimesCalls.nextHeld());
            if (runtimeWindow == null) {
                runtimesCalls.dropHeld();
                return Optional.empty();
            }
            Optional<Action> next = runtimesInput(runtimeWindow.handleKey(key));
            if (next.isPresent()) {
                if (!runtimesCalls.waiting()) {
                    // The window closed: the keys after it are gone.
                    runtimesCalls.dropHeld();
                }
                return next;
            }
        }
        return Optional.empty();
    }

    /** Whether the window that downloads runtimes shows something that moves. */
    boolean animating() {
        return runtimeWindow != null && runtimeWindow.animating();
    }

    /** A tick of the UI's clock; returns whether something moved, so that the screen is drawn again. */
    boolean tick() {
        if (runtimeWindow == null) {
            return false;
        }
        runtimeWindow.tick();
        return runtimeWindow.animating();
    }

    /**
     * {@code D} on the start screen: opens the window that downloads runtimes (ADR 0080), whose
     * session reads the runtimes' states and plans the missing and incomplete ones to download, and
     * the others only to show (ADR 0081, ADR 0148).
     */
    private Optional<Action> openRuntimeWindow() {
        if (runtimeFolders.dir().isEmpty()) {
            notice = new Notice.CannotDownload(words.t("tui-notice-no-runtimes-folder"));
            return Optional.empty();
        }
        runtimeWindow = new RuntimeWindow(words);
        return Optional.of(runtimesCalls.call(new Action.StartRuntimesWindow()));
    }

    /**
     * What the commits screen does with a key that isn't one of the app's (ADR 0145). While an
     * operation of its session waits for its answer, the key waits too.
     */
    private Optional<Action> commitsKey(KeyEvent key) {
        if (commitsCalls.waiting()) {
            commitsCalls.hold(key);
            return Optional.empty();
        }
        return commitsInput(Objects.requireNonNull(commits).handleKey(key).orElse(null));
    }

    /** Turns what a key on the commits screen asks for into an operation of its session, or the documents' jump. */
    private Optional<Action> commitsInput(Commits.@Nullable Input input) {
        return switch (input) {
            case null -> Optional.empty();
            case Commits.Input.Consumed _ -> Optional.empty();
            case Commits.Input.ShowDocuments _ -> showSegmentDocuments();
            case Commits.Op op -> commitsCall(op);
        };
    }

    /**
     * The documents of the selected segment, pinned to it (ADR 0051), where the commits screen's view
     * says they are; or why they are nowhere.
     */
    private Optional<Action> showSegmentDocuments() {
        CommitsJump to = commits == null ? null : commits.documents().orElse(null);
        if (to == null) {
            return Optional.empty();
        }
        if (to.does().isEmpty()) {
            words.text(to.note()).ifPresent(note -> notice = new Notice.Note(note));
            return Optional.empty();
        }
        DocumentsView shown = documents == null ? null : documents.view();
        if (shown == null) {
            return Optional.empty();
        }
        jump(Screen.DOCUMENTS);
        return documentsCall(new Action.ShowDocumentsSegment(shown.session(), to.index(), to.segment()));
    }

    /** {@code op}, an operation of the commits screen's session: its keys wait for its answer. */
    private Optional<Action> commitsCall(Commits.Op op) {
        if (commits == null || commits.view() == null) {
            return Optional.empty();
        }
        return Optional.of(commitsCalls.call(new Action.CommitsOp(commits.session(), op)));
    }

    /** Queues {@code op}, an operation of the commits screen's session, to go before what the app returns. */
    private void queueCommitsCall(Commits.Op op) {
        if (commits != null && commits.view() != null) {
            queued.add(commitsCalls.call(new Action.CommitsOp(commits.session(), op)));
        }
    }

    /** The commits screen's session started with the index (ADR 0145): its first view. */
    public Optional<Action> commitsStarted(CommitsView view) {
        if (commits == null) {
            return Optional.empty();
        }
        claim(view.session(), commitsCalls);
        return commitsShown(view).or(this::fetchCommits);
    }

    /**
     * An operation of the commits screen's session answered its view: shows it, and takes the keys
     * that waited for it, up to the next operation, which it returns.
     */
    public Optional<Action> commitsAnswered(CommitsView view) {
        commitsCalls.answered();
        return commitsShown(view).or(this::fetchCommits);
    }

    /**
     * An operation of the commits screen's session failed: the keys that waited for it are dropped,
     * and the error, if any, is a notice; none for a session that ended meanwhile.
     */
    public Optional<Action> commitsFailed(@Nullable String error) {
        commitsCalls.failed();
        if (error != null) {
            notice = new Notice.Failed(error);
        }
        return Optional.empty();
    }

    /** The fetch of the commits screen's view answered: shows it, and fetches again if a newer one was announced meanwhile. */
    public Optional<Action> commitsFetched(CommitsView view) {
        commitsCalls.fetched();
        return commitsShown(view).or(this::fetchCommits);
    }

    /** The fetch of the commits screen's view failed, such as for a session that ended meanwhile. */
    public void commitsFetchFailed() {
        commitsCalls.fetched();
    }

    /** Shows {@code view}, then the keys that waited. */
    private Optional<Action> commitsShown(CommitsView view) {
        if (commits == null) {
            return Optional.empty();
        }
        commits.show(view);
        if (commitsCalls.waiting()) {
            return Optional.empty();
        }
        return replayCommitsKeys();
    }

    /** The fetch of the commits screen's newest view, unless it is shown or fetched. */
    private Optional<Action> fetchCommits() {
        CommitsView shown = commits == null ? null : commits.view();
        if (shown == null || !commitsCalls.fetchDue(shown.version())) {
            return Optional.empty();
        }
        commitsCalls.fetching();
        return Optional.of(new Action.FetchCommits(shown.session()));
    }

    /** Takes the keys that waited, until one asks for something, while the commits screen is shown. */
    private Optional<Action> replayCommitsKeys() {
        while (!commitsCalls.waiting() && commitsCalls.holding()) {
            KeyEvent key = Objects.requireNonNull(commitsCalls.nextHeld());
            if (screen != Screen.COMMITS || commits == null) {
                commitsCalls.dropHeld();
                return Optional.empty();
            }
            Optional<Action> next = commitsInput(commits.handleKey(key).orElse(null));
            if (next.isPresent()) {
                if (!commitsCalls.waiting()) {
                    // Another screen's action: the commits screen's keys after it are gone.
                    commitsCalls.dropHeld();
                }
                return next;
            }
        }
        return Optional.empty();
    }

    /** Forgets the operations, held keys and fetches of the commits screen before, as its session went. */
    private void forgetCommitsCalls() {
        commitsCalls.forget();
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
            case Terms.Input.Export export -> startExport(StartExportWindowParams.terms(export.field()));
            case Terms.Input.Document document -> showTermsDocument(document.document(), document.hit());
            case Terms.Input.Search searched -> searchFrom(new Search.Op.Term(searched.field(), searched.term()));
            case Terms.Input.SearchDocValue searched ->
                searchFrom(new Search.Op.DocValues(
                        searched.search().field(),
                        searched.search().number(),
                        searched.search().hex(),
                        searched.search().values()));
            case Terms.Input.CountDocValues _ -> termsCall(new Action.CountTermsDocValues(session));
            case Terms.Input.CompareDocValues _ -> termsCall(new Action.CompareTermsDocValues(session));
            case Terms.Input.DocValuesNumberFormat format ->
                termsCall(new Action.NumberTermsDocValues(session, format.number()));
            case Terms.Input.Unsupported unsupported -> notSupported(unsupported.what());
        };
    }

    /** Shows {@code document} on the documents screen, with {@code hit}, the posting that points at it, if one does. */
    private Optional<Action> showTermsDocument(TermsDocument document, @Nullable TermHit hit) {
        if (documents == null || documents.view() == null) {
            return Optional.empty();
        }
        jump(Screen.DOCUMENTS);
        long session = documents.session();
        if (document.kind() == TermsDocumentKind.POSTING && hit != null) {
            return documentsCall(new Action.ShowDocumentsHit(session, DocumentsViews.termsHit(hit)));
        }
        return documentsCall(new Action.ShowDocumentsPoint(session, document.field(), document.docId()));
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
            claim(view.session(), termsCalls);
            fetchTerms().ifPresent(queued::add);
        }
    }

    /** Announces what session {@code session} notified before its screen took its first view. */
    private void claim(long session, ScreenCalls calls) {
        Long version = unclaimed.remove(session);
        if (version != null) {
            calls.announced(version);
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
            if (hit.isPresent()
                    && hit.get().index() != termsStepFrom
                    && documents != null
                    && documents.view() != null) {
                return documentsCall(
                        new Action.ShowDocumentsHit(documents.session(), DocumentsViews.termsHit(hit.get())));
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
     * What another screen searches for on the search screen (ADR 0143): it shows the search screen,
     * with its line closed, and asks its session.
     */
    private Optional<Action> searchFrom(Search.Op op) {
        if (search == null || search.view() == null) {
            return Optional.empty();
        }
        jump(Screen.SEARCH);
        search.closePrompt();
        searchCalls.dropHeld();
        return searchCall(op);
    }

    /** Whether the search screen runs a search, an explanation, a highlight, a scan or a check. */
    boolean searching() {
        return search != null && search.busy();
    }

    /** Whether the search screen's keys wait: for an operation's answer, or for its session to start. */
    private boolean searchWaiting() {
        return searchCalls.waiting() || search == null || search.waiting();
    }

    /**
     * What the search screen does with a key that isn't one of the app's (ADR 0143). While an
     * operation of its session waits for its answer, the key waits too; the line and the popups take
     * their keys at once.
     */
    private Optional<Action> searchKey(KeyEvent key) {
        Search shown = Objects.requireNonNull(search);
        if (!shown.prompting() && searchWaiting()) {
            searchCalls.hold(key);
            return Optional.empty();
        }
        return searchInput(shown.handleKey(key).orElse(null));
    }

    /** Turns what a key on the search screen asks for into an operation of its session, or a jump. */
    private Optional<Action> searchInput(Search.@Nullable Input input) {
        return switch (input) {
            case null -> Optional.empty();
            case Search.Input.Consumed _ -> Optional.empty();
            case Search.Input.Unsupported unsupported -> notSupported(unsupported.what());
            case Search.Input.ShowDocument show -> showSearchHit(show.docId(), show.matches());
            case Search.Input.ShowTerm show ->
                showTerms(show.field(), TermsRowKind.TERMS, new BytesValue(show.term(), false));
            case Search.Input.ShowDocumentField show -> showDocumentField(show.docId(), show.field());
            case Search.Op op -> searchCall(op);
        };
    }

    /** {@code op}, an operation of the search screen's session: its keys wait for its answer. */
    private Optional<Action> searchCall(Search.Op op) {
        if (search == null || search.view() == null) {
            return Optional.empty();
        }
        return Optional.of(searchCalls.call(new Action.SearchOp(search.session(), op)));
    }

    /** Queues {@code op}, an operation of the search screen's session, to go before what the app returns. */
    private void queueSearchCall(Search.Op op) {
        if (search != null && search.view() != null) {
            queued.add(searchCalls.call(new Action.SearchOp(search.session(), op)));
        }
    }

    /**
     * The search screen's session started (ADR 0143): its first view; it analyzes with the analysis
     * screen's analyzer, if that isn't the standard one.
     */
    public Optional<Action> searchStarted(SearchView view) {
        claim(view.session(), searchCalls);
        return searchShown(view).or(this::fetchSearch);
    }

    /**
     * An operation of the search screen's session answered its view: shows it, and takes the keys
     * that waited for it, up to the next operation, which it returns.
     */
    public Optional<Action> searchAnswered(SearchView view) {
        searchCalls.answered();
        return searchShown(view).or(this::fetchSearch);
    }

    /**
     * An operation of the search screen's session failed: the keys that waited for it are dropped,
     * and the error, if any, is a notice; none for a session that ended meanwhile.
     */
    public Optional<Action> searchFailed(@Nullable String error) {
        searchCalls.failed();
        if (error != null) {
            notice = new Notice.Failed(error);
        }
        return Optional.empty();
    }

    /** The fetch of the search screen's view answered: shows it, and fetches again if a newer one was announced meanwhile. */
    public Optional<Action> searchFetched(SearchView view) {
        searchCalls.fetched();
        return searchShown(view).or(this::fetchSearch);
    }

    /** The fetch of the search screen's view failed, such as for a session that ended meanwhile. */
    public void searchFetchFailed() {
        searchCalls.fetched();
    }

    /**
     * Shows {@code view}, and shows on the documents screen what it handed over since the view
     * before (ADR 0143 §5); then the keys that waited.
     */
    private Optional<Action> searchShown(SearchView view) {
        if (search == null) {
            return Optional.empty();
        }
        search.show(view).flatMap(this::handOff).ifPresent(queued::add);
        if (searchCalls.waiting()) {
            return Optional.empty();
        }
        return replaySearchKeys();
    }

    /** Shows on the documents screen what the search screen handed over: a hit, a value or a filter. */
    private Optional<Action> handOff(SearchHandOff handOff) {
        return switch (handOff.kind()) {
            case DOCUMENT -> showSearchHit(handOff.docId(), handOff.matches().orElse(null));
            case VIEW -> {
                if (documents == null || documents.view() == null) {
                    yield Optional.<Action>empty();
                }
                jump(Screen.DOCUMENTS);
                yield documentsCall(new Action.ViewDocumentsMatches(
                        documents.session(),
                        handOff.docId(),
                        handOff.matches().orElse(null),
                        handOff.field().orElseThrow(),
                        handOff.index().orElseThrow(),
                        handOff.spans(),
                        handOff.matchCount().orElseThrow()));
            }
            case FILTER ->
                startFilter(handOff.label().orElseThrow(), handOff.filter().orElseThrow(), handOff.docId());
        };
    }

    /** Shows a hit of the search screen on the documents screen, with the matches of {@code matches} (ADR 0043). */
    private Optional<Action> showSearchHit(int docId, @Nullable DocumentsMatchQuery matches) {
        if (documents == null || documents.view() == null) {
            return Optional.empty();
        }
        jump(Screen.DOCUMENTS);
        return documentsCall(new Action.ShowDocumentsSearchHit(documents.session(), docId, matches));
    }

    /** {@code field} of document {@code docId} on the documents screen, for a hint why it doesn't match (ADR 0162). */
    private Optional<Action> showDocumentField(int docId, String field) {
        if (documents == null || documents.view() == null) {
            return Optional.empty();
        }
        jump(Screen.DOCUMENTS);
        long session = documents.session();
        queueDocumentsCall(new Action.ShowDocument(session, docId));
        return documentsCall(new Action.SeekDocumentsField(session, field));
    }

    /** The fetch of the search screen's newest view, unless it is shown or fetched. */
    private Optional<Action> fetchSearch() {
        if (search == null
                || search.view() == null
                || !searchCalls.fetchDue(Objects.requireNonNull(search.view()).version())) {
            return Optional.empty();
        }
        searchCalls.fetching();
        return Optional.of(new Action.FetchSearch(search.session()));
    }

    /** Takes the keys that waited, until one asks for something, while the search screen is shown. */
    private Optional<Action> replaySearchKeys() {
        while (!searchWaiting() && searchCalls.holding()) {
            KeyEvent key = Objects.requireNonNull(searchCalls.nextHeld());
            if (screen != Screen.SEARCH || search == null) {
                searchCalls.dropHeld();
                return Optional.empty();
            }
            Optional<Action> next = searchInput(search.handleKey(key).orElse(null));
            if (next.isPresent()) {
                if (!searchCalls.waiting()) {
                    // Another screen's action: the search screen's keys after it are gone.
                    searchCalls.dropHeld();
                }
                return next;
            }
        }
        return Optional.empty();
    }

    /** Forgets the operations, held keys and fetches of the search screen before, as its session went. */
    private void forgetSearchCalls() {
        searchCalls.forget();
    }

    /** Whether the documents screen's keys wait: for an operation's answer, or for its session to start. */
    private boolean documentsWaiting() {
        return documentsCalls.waiting() || documents == null || documents.waiting();
    }

    /**
     * What the documents screen does with a key that isn't one of the app's (ADR 0140). While an
     * operation of its session waits for its answer, the key waits too, also the viewer's, which may
     * step to another document; the lines typed into take their keys at once.
     */
    private Optional<Action> documentsKey(KeyEvent key) {
        Documents shown = Objects.requireNonNull(documents);
        if (!shown.typing() && documentsWaiting()) {
            documentsCalls.hold(key);
            return Optional.empty();
        }
        return documentsInput(shown.handleKey(key).orElse(null));
    }

    /**
     * Turns what a key on the documents screen asks for into an operation of its session, a jump, or
     * a fetch of the viewer's.
     */
    // The dispatch over the sealed Input (ADR 0088)
    @SuppressWarnings("java:S1479")
    private Optional<Action> documentsInput(Documents.@Nullable Input input) {
        Documents shown = Objects.requireNonNull(documents);
        long session = shown.session();
        return switch (input) {
            case null -> Optional.empty();
            case Documents.Input.Consumed _ -> Optional.empty();
            case Documents.Input.ShowDocument show -> documentsCall(new Action.ShowDocument(session, show.docId()));
            case Documents.Input.Step step -> documentsCall(new Action.StepDocument(session, step.forward()));
            case Documents.Input.Walk walk when walk.walk() == DocumentsWalk.TERM_DOCS -> stepTerms(walk.forward());
            case Documents.Input.Walk walk -> searchCall(new Search.Op.Step(walk.forward()));
            case Documents.Input.StepSegment step ->
                documentsCall(new Action.StepDocumentsSegment(session, step.forward()));
            case Documents.Input.Pin pin -> documentsCall(new Action.PinDocumentsSegment(session, pin.pinned()));
            case Documents.Input.SelectRow select ->
                documentsCall(new Action.SelectDocumentsRow(session, select.row()));
            case Documents.Input.Seek seek -> {
                if (documentsCalls.waiting()) {
                    // Only the latest text goes once the operation before is answered.
                    documentsSeek = seek.text();
                    yield Optional.<Action>empty();
                }
                yield documentsCall(new Action.SeekDocumentsField(session, seek.text()));
            }
            case Documents.Input.Arrange arrange ->
                documentsCall(new Action.ArrangeDocuments(
                        session, arrange.sort(), arrange.descending(), arrange.hideEmpty(), arrange.numbers()));
            case Documents.Input.OpenRow _ -> documentsCall(new Action.OpenDocumentsRow(session));
            case Documents.Input.Rebuild _ -> documentsCall(new Action.RebuildDocumentsField(session));
            case Documents.Input.ClearFilter _ -> documentsCall(new Action.ClearDocumentsFilter(session));
            case Documents.Input.Export asked -> startExport(StartExportWindowParams.document(asked.docId()));
            case Documents.Input.Jump jump -> documentsJump(jump.jump());
            case Documents.Input.FetchValue fetch -> {
                documentFetches++;
                yield Optional.of(new Action.LoadStoredValue(fetch.docId(), fetch.field(), fetch.index()));
            }
            case Documents.Input.Copy copy -> Optional.of(new Action.Copy(copy.text()));
            case Documents.Input.Analyze analyze -> analyzeValue(analyze.docId(), analyze.field(), analyze.text());
            case Documents.Input.GoTo _ -> {
                goMenu = new GoMenu(words, shown.jumps());
                yield Optional.empty();
            }
            case Documents.Input.Help _ -> {
                openKeys();
                yield Optional.empty();
            }
            case Documents.Input.Unsupported unsupported -> notSupported(unsupported.what());
        };
    }

    /** Analyzes a value of document {@code docId} on the analysis screen (ADR 0014). */
    private Optional<Action> analyzeValue(int docId, String field, String text) {
        jump(Screen.ANALYSIS);
        analysisCalls.dropHeld();
        return analysisCall(analysis.analyzeValue(
                words.t(
                        "common-analysis-doc-value",
                        Arg.text("doc", Integer.toString(docId)),
                        Arg.text("field", field)),
                text,
                field));
    }

    /** Goes where a jump from the documents screen leads, as its view says (ADR 0052, ADR 0141 §5). */
    private Optional<Action> documentsJump(DocumentsJump to) {
        return switch (to.kind()) {
            case TERMS -> {
                String field = to.field().orElseThrow();
                TermsRowKind row = to.row().orElse(TermsRowKind.TERMS);
                if (row != TermsRowKind.GRAPH) {
                    yield showTerms(field, row, to.term().orElse(null));
                }
                if (terms == null || terms.view() == null) {
                    yield Optional.<Action>empty();
                }
                jump(Screen.TERMS);
                terms.closePrompt();
                termsCalls.dropHeld();
                yield termsCall(new Action.ShowTermsNode(
                        terms.session(), field, to.docId().orElseThrow()));
            }
            case SEARCH ->
                searchFrom(new Search.Op.DocValues(
                        to.field().orElseThrow(), to.number().orElseThrow(), to.hex(), to.values()));
            case ANALYSIS ->
                analyzeValue(
                        to.docId().orElseThrow(),
                        to.field().orElseThrow(),
                        to.text().orElseThrow());
            case COMMIT -> {
                if (commits == null || commits.view() == null) {
                    yield Optional.<Action>empty();
                }
                jump(Screen.COMMITS);
                commitsCalls.dropHeld();
                yield commitsCall(commits.showSegment(
                        to.index().orElseThrow(), to.segment().orElseThrow()));
            }
            case SIMILAR -> searchFrom(new Search.Op.Like(to.docId().orElseThrow()));
            case NEAREST ->
                searchFrom(new Search.Op.Nearest(
                        to.field().orElseThrow(), to.docId().orElseThrow()));
            case EXPLAIN -> explainForSearch(to.docId().orElseThrow());
        };
    }

    /**
     * Explains {@code docId} for the search shown on the search screen (SE-10), and shows it there;
     * without a search to explain against, says to search first.
     */
    private Optional<Action> explainForSearch(int docId) {
        SearchView shown = search == null ? null : search.view();
        if (shown == null || shown.submitted().isEmpty() || shown.mode() == SearchMode.REGEX) {
            notice = new Notice.Note(words.t("tui-documents-search-first"));
            return Optional.empty();
        }
        return searchFrom(new Search.Op.ExplainDocument(docId));
    }

    /** {@code action}, an operation of the documents screen's session: its keys wait for its answer. */
    private Optional<Action> documentsCall(Action action) {
        return Optional.of(documentsCalls.call(action));
    }

    /** Queues {@code action}, an operation of the documents screen's session, to go before what the app returns. */
    private void queueDocumentsCall(Action action) {
        queued.add(documentsCalls.call(action));
    }

    /** The documents screen's session started (ADR 0140): its first view. */
    public Optional<Action> documentsStarted(DocumentsView view) {
        claim(view.session(), documentsCalls);
        return documentsShown(view).or(this::fetchDocuments);
    }

    /**
     * An operation of the documents screen's session answered its view (ADR 0140): shows it, and
     * takes the keys that waited for it, up to the next operation, which it returns.
     */
    public Optional<Action> documentsAnswered(DocumentsView view) {
        documentsCalls.answered();
        return documentsShown(view).or(this::fetchDocuments);
    }

    /**
     * An operation of the documents screen's session failed: the keys that waited for it are
     * dropped, and the error, if any, is a notice; none for a session that ended meanwhile.
     */
    public Optional<Action> documentsFailed(@Nullable String error) {
        documentsCalls.failed();
        documentsSeek = null;
        if (error != null) {
            notice = new Notice.Failed(error);
        }
        return Optional.empty();
    }

    /** The fetch of the documents screen's view answered: shows it, and fetches again if a newer one was announced meanwhile. */
    public Optional<Action> documentsFetched(DocumentsView view) {
        documentsCalls.fetched();
        return documentsShown(view).or(this::fetchDocuments);
    }

    /** The fetch of the documents screen's view failed, such as for a session that ended meanwhile. */
    public void documentsFetchFailed() {
        documentsCalls.fetched();
    }

    /**
     * Shows {@code view}, hands its filter to the terms screen, and fetches the value the viewer
     * opened on; then the seek that waited, or the keys that did.
     */
    private Optional<Action> documentsShown(DocumentsView view) {
        if (documents == null) {
            return Optional.empty();
        }
        Optional<Documents.Input> opened = documents.show(view);
        syncTermsFilter();
        opened.flatMap(this::documentsInput).ifPresent(queued::add);
        if (documentsCalls.waiting()) {
            return Optional.empty();
        }
        String seek = documentsSeek;
        if (seek != null) {
            documentsSeek = null;
            return documentsCall(new Action.SeekDocumentsField(documents.session(), seek));
        }
        return replayDocumentsKeys();
    }

    /** The fetch of the documents screen's newest view, unless it is shown or fetched. */
    private Optional<Action> fetchDocuments() {
        if (documents == null
                || documents.view() == null
                || !documentsCalls.fetchDue(
                        Objects.requireNonNull(documents.view()).version())) {
            return Optional.empty();
        }
        documentsCalls.fetching();
        return Optional.of(new Action.FetchDocuments(documents.session()));
    }

    /** Takes the keys that waited, until one asks for something, while the documents screen is shown. */
    private Optional<Action> replayDocumentsKeys() {
        while (!documentsWaiting() && documentsCalls.holding()) {
            KeyEvent key = Objects.requireNonNull(documentsCalls.nextHeld());
            if (screen != Screen.DOCUMENTS || documents == null) {
                documentsCalls.dropHeld();
                return Optional.empty();
            }
            Optional<Action> next = documentsInput(documents.handleKey(key).orElse(null));
            if (next.isPresent()) {
                if (!documentsCalls.waiting()) {
                    // Another screen's action: the documents screen's keys after it are gone.
                    documentsCalls.dropHeld();
                }
                return next;
            }
        }
        return Optional.empty();
    }

    /** Forgets the operations, held keys and fetches of the documents screen before, as its session went. */
    private void forgetDocumentsCalls() {
        documentsCalls.forget();
        documentsSeek = null;
    }

    /**
     * Starts a filter on the documents screen (ADR 0031) on {@code label}, built from {@code params},
     * which starts on {@code startDoc} once it is built, and shows that screen, as {@code b} on the
     * search screen asks for.
     */
    public Optional<Action> startFilter(String label, StartFilterParams params, int startDoc) {
        if (documents == null || documents.view() == null) {
            return Optional.empty();
        }
        jump(Screen.DOCUMENTS);
        return documentsCall(new Action.FilterDocuments(documents.session(), label, params, startDoc));
    }

    /**
     * Hands the filter of the documents screen, once it is built, to the terms screen's session, which
     * marks its postings with it (ADR 0032); the operation goes before what the app returns.
     */
    private void syncTermsFilter() {
        if (terms == null || terms.view() == null) {
            return;
        }
        DocumentsView shown = documents == null ? null : documents.view();
        OptionalLong id = shown == null
                ? OptionalLong.empty()
                : shown.filter().map(DocumentsFilter::id).orElse(OptionalLong.empty());
        Long filter = id.isPresent() ? id.getAsLong() : null;
        if (Objects.equals(filter, termsFilter)) {
            return;
        }
        termsFilter = filter;
        boolean only = filter != null && Objects.requireNonNull(terms.view()).onlyFiltered();
        queueTermsCall(new Action.FilterTerms(terms.session(), filter, only));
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

    /** Whether the documents screen waits for a fetch, its session's or the viewer's. */
    boolean loadingDocuments() {
        return documentFetches > 0
                || (documents != null && documents.loading())
                || documentsCalls.waiting()
                || documentsCalls.fetchingNow();
    }

    /**
     * Whether an export starts or runs, or its window waits for its session; not while its prompt
     * only asks for the file.
     */
    boolean exporting() {
        return exportPrompt != null
                && (exportCalls.waiting()
                        || exportCalls.fetchingNow()
                        || exportPrompt.busy()
                        || !exportPrompt.prompting());
    }

    /** Whether the documents screen rebuilds a field, or builds its filter. */
    boolean documentJobs() {
        return documents != null && (documents.rebuilding() || documents.filterBuilding());
    }

    /**
     * Opens the export window of {@code params} (ADR 0149), whose prompt asks for the file; one at a
     * time.
     */
    private Optional<Action> startExport(StartExportWindowParams params) {
        if (exportPrompt != null) {
            notice = new Notice.ExportRunning();
            return Optional.empty();
        }
        exportPrompt = new ExportPrompt(words);
        return Optional.of(exportCalls.call(new Action.StartExportWindow(params)));
    }

    /** Forgets the export window, whose session went or goes. */
    private void forgetExport() {
        exportPrompt = null;
        exportCalls.forget();
    }

    /** The export window's session started: its first view; if the window went meanwhile, the close of the session. */
    public Optional<Action> exportStarted(ExportView view) {
        exportCalls.answered();
        if (exportPrompt == null) {
            return Optional.of(new Action.CloseSession(view.session()));
        }
        claim(view.session(), exportCalls);
        return exportShown(view).or(this::fetchExport);
    }

    /**
     * An operation of the export window's session answered its view: shows it, and takes the keys
     * that waited for it, up to the next operation, which it returns.
     */
    public Optional<Action> exportAnswered(ExportView view) {
        exportCalls.answered();
        return exportShown(view).or(this::fetchExport);
    }

    /**
     * An operation of the export window's session, or its start, failed: the keys that waited for it
     * are dropped, a window without a session closes, and the error, if any, is a notice; none for a
     * session that ended meanwhile.
     */
    public Optional<Action> exportCallFailed(@Nullable String error) {
        exportCalls.failed();
        if (exportPrompt != null && exportPrompt.view() == null) {
            forgetExport();
        }
        if (error != null) {
            notice = new Notice.ExportFailed(error);
        }
        return Optional.empty();
    }

    /** The fetch of the export window's view answered: shows it, and fetches again if a newer one was announced meanwhile. */
    public Optional<Action> exportFetched(ExportView view) {
        exportCalls.fetched();
        return exportShown(view).or(this::fetchExport);
    }

    /** The fetch of the export window's view failed, such as for a session that ended meanwhile. */
    public void exportFetchFailed() {
        exportCalls.fetched();
    }

    /**
     * Shows {@code view} in the export window, then the keys that waited. An export that ended says
     * so in a notice, puts a copy on the clipboard, and closes its session.
     */
    private Optional<Action> exportShown(ExportView view) {
        ExportPrompt window = exportPrompt;
        if (window == null || (window.view() != null && window.session() != view.session())) {
            return Optional.empty();
        }
        window.show(view);
        switch (view.state()) {
            case DONE -> {
                forgetExport();
                notice = new Notice.Exported(words.text(view.doneText()).orElseGet(() -> words.t("tui-export-done")));
                return Optional.of(
                        new Action.FinishExport(view.session(), view.copy().orElse(null)));
            }
            case FAILED -> {
                forgetExport();
                notice =
                        new Notice.ExportFailed(words.text(view.error()).orElseGet(() -> words.t("tui-export-failed")));
                return Optional.of(new Action.FinishExport(view.session(), null));
            }
            case FORM, STARTING, RUNNING -> {
                // Goes on.
            }
        }
        if (exportCalls.waiting()) {
            return Optional.empty();
        }
        return replayExportKeys();
    }

    /** The fetch of the export window's newest view, unless it is shown or fetched. */
    private Optional<Action> fetchExport() {
        ExportView shown = exportPrompt == null ? null : exportPrompt.view();
        if (shown == null || !exportCalls.fetchDue(shown.version())) {
            return Optional.empty();
        }
        exportCalls.fetching();
        return Optional.of(new Action.FetchExport(shown.session()));
    }

    /** Takes the keys that waited, until one asks for something, while the export prompt shows. */
    private Optional<Action> replayExportKeys() {
        while (!exportCalls.waiting() && exportCalls.holding()) {
            KeyEvent key = Objects.requireNonNull(exportCalls.nextHeld());
            if (exportPrompt == null || !exportPrompt.prompting()) {
                exportCalls.dropHeld();
                return Optional.empty();
            }
            Optional<Action> next = exportInput(exportPrompt.handleKey(key));
            if (next.isPresent()) {
                if (!exportCalls.waiting()) {
                    // The prompt closed: the keys after it are gone.
                    exportCalls.dropHeld();
                }
                return next;
            }
        }
        return Optional.empty();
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
        return commits != null && (commits.loading() || commitsCalls.waiting() || commitsCalls.fetchingNow());
    }

    /** Whether the terms screen waits for a fetch. */
    boolean loadingTerms() {
        return terms != null && (terms.loading() || termsCalls.waiting() || termsCalls.fetchingNow());
    }

    /** Whether the check screen runs a check. */
    boolean checking() {
        return check != null && check.running();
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
        LogWindow logging = logWindow;
        if (logging != null && logging.view() != null && change.session() == logging.session()) {
            if (change.closed()) {
                forgetLog();
                return Optional.empty();
            }
            logCalls.announced(change.version());
            return fetchLog();
        }
        PathPrompt opening = prompt;
        if (opening != null && opening.view() != null && change.session() == opening.session()) {
            if (change.closed()) {
                forgetOpen();
                return Optional.empty();
            }
            openCalls.announced(change.version());
            return fetchOpen();
        }
        RuntimeWindow downloading = runtimeWindow;
        if (downloading != null && downloading.view() != null && change.session() == downloading.session()) {
            if (change.closed()) {
                runtimeWindow = null;
                runtimesCalls.forget();
                return Optional.empty();
            }
            runtimesCalls.announced(change.version());
            return fetchRuntimes();
        }
        ExportPrompt exportWindow = exportPrompt;
        if (exportWindow != null && exportWindow.view() != null && change.session() == exportWindow.session()) {
            if (change.closed()) {
                // The index went: so does its export (ADR 0149).
                forgetExport();
                return Optional.empty();
            }
            exportCalls.announced(change.version());
            return fetchExport();
        }
        ConvertWindow converting = convertWindow;
        if (converting != null && converting.view() != null && change.session() == converting.session()) {
            if (change.closed()) {
                // The index went: so does the copy of it (ADR 0147).
                convertWindow = null;
                convertCalls.forget();
                return Optional.empty();
            }
            convertCalls.announced(change.version());
            return fetchConvert();
        }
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
        if (documents != null && documents.view() != null && change.session() == documents.session()) {
            documentsCalls.announced(change.version());
            return fetchDocuments();
        }
        if (search != null && search.view() != null && change.session() == search.session()) {
            searchCalls.announced(change.version());
            return fetchSearch();
        }
        if (analysis.view() != null && change.session() == analysis.session()) {
            analysisCalls.announced(change.version());
            return fetchAnalysis();
        }
        if (commits != null && commits.view() != null && change.session() == commits.session()) {
            commitsCalls.announced(change.version());
            return fetchCommits();
        }
        if (check != null && check.view() != null && change.session() == check.session()) {
            checkCalls.announced(change.version());
            return fetchCheck();
        }
        unclaimed.merge(change.session(), change.version(), Math::max);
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
            queueSearchCall(new Search.Op.SetStoredFields(OverviewViews.storedFieldNames(view)));
        } else if (after.equals(Optional.of(StoredFieldsScanState.FAILED))) {
            notice = new Notice.StoredFieldsFailed(
                    words.text(stored.flatMap(OverviewStoredFields::error)).orElse(""));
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
            notice = new Notice.NotSupported(words.t("common-feature-stored-fields"), reason());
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
            notice = new Notice.NotSupported(words.t("tui-feature-docs-storing-field"), reason());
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
        return startFilter(
                "stored:" + name, // not words: the filter's id
                OverviewViews.storingFilter(name, withDeleted),
                0);
    }

    /** Scans {@code fields}, one at a time, the others queued; nothing if none needs a scan. */
    private Optional<Action> requestScans(List<String> fields) {
        if (!Objects.requireNonNull(opened).supports(Feature.TOP_TERMS)) {
            notice = new Notice.NotSupported(words.t("common-feature-top-terms"), reason());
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
            jumps.add(new GoMenu.Target(Jump.TERMS, words.t("tui-go-term-docs")));
        }
        if (searchesTerms() && search != null) {
            jumps.add(new GoMenu.Target(Jump.SEARCH, words.t("tui-go-search-term")));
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
            return notSupported(words.t("tui-feature-search-term"));
        }
        return searchFrom(new Search.Op.Term(top.get().field(), top.get().term()));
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
            notice = new Notice.NotSupported(words.t("tui-feature-term-docs"), reason());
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
        if (exportPrompt != null && exportPrompt.prompting()) {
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

    /**
     * What the log window does with a key (ADR 0151). While an operation of its session waits for its
     * answer, the key waits too, Esc included.
     */
    private Optional<Action> logWindowKey(KeyEvent key) {
        if (logCalls.waiting()) {
            logCalls.hold(key);
            return Optional.empty();
        }
        return logInput(Objects.requireNonNull(logWindow).handleKey(key));
    }

    /** Turns what a key in the log window asks for into an operation of its session, or closes it. */
    private Optional<Action> logInput(LogWindow.Input input) {
        long session = Objects.requireNonNull(logWindow).session();
        return switch (input) {
            case LogWindow.Input.Consumed _ -> Optional.empty();
            case LogWindow.Input.Close _ -> {
                forgetLog();
                yield session == 0 ? Optional.empty() : Optional.of(new Action.CloseSession(session));
            }
            case LogWindow.Op op -> Optional.of(logCalls.call(new Action.LogOp(session, op)));
        };
    }

    /** {@code L}: opens the log window over whatever is shown (ADR 0087), whose session starts (ADR 0151). */
    private Optional<Action> openLog() {
        if (logWindow != null) {
            return Optional.empty();
        }
        logWindow = new LogWindow(words);
        return Optional.of(logCalls.call(new Action.StartLogWindow()));
    }

    /** The log window went, or its session ended. */
    private void forgetLog() {
        logWindow = null;
        logCalls.forget();
    }

    /** The log window's session started: its first view; if the window went meanwhile, the close of the session. */
    public Optional<Action> logStarted(LogView view) {
        logCalls.answered();
        if (logWindow == null) {
            return Optional.of(new Action.CloseSession(view.session()));
        }
        claim(view.session(), logCalls);
        return logShown(view).or(this::fetchLog);
    }

    /**
     * An operation of the log window's session answered its view: shows it, puts a copy in it on the
     * clipboard, and takes the keys that waited for it, up to the next operation, which it returns.
     */
    public Optional<Action> logAnswered(LogView view) {
        logCalls.answered();
        return logShown(view).or(this::fetchLog);
    }

    /**
     * An operation of the log window's session, or its start, failed: the keys that waited for it are
     * dropped, a window without a session closes, and the error, if any, is a notice; none for a
     * session that ended meanwhile.
     */
    public Optional<Action> logFailed(@Nullable String error) {
        logCalls.failed();
        if (logWindow != null && logWindow.view() == null) {
            logWindow = null;
        }
        if (error != null) {
            notice = new Notice.Failed(error);
        }
        return Optional.empty();
    }

    /** The fetch of the log window's view answered: shows it, and fetches again if a newer one was announced meanwhile. */
    public Optional<Action> logFetched(LogView view) {
        logCalls.fetched();
        return logShown(view).or(this::fetchLog);
    }

    /** The fetch of the log window's view failed, such as for a session that was closed meanwhile. */
    public void logFetchFailed() {
        logCalls.fetched();
    }

    /** Shows {@code view} in the log window, puts a copy in it on the clipboard, then takes the keys that waited. */
    private Optional<Action> logShown(LogView view) {
        LogWindow window = logWindow;
        if (window == null || (window.view() != null && window.session() != view.session())) {
            return Optional.empty();
        }
        window.show(view);
        view.copy().filter(copy -> copy.records() > 0).ifPresent(copy -> queued.add(new Action.Copy(copy.text())));
        if (logCalls.waiting()) {
            return Optional.empty();
        }
        return replayLogKeys();
    }

    /** The fetch of the log window's newest view, unless it is shown or fetched. */
    private Optional<Action> fetchLog() {
        LogView shown = logWindow == null ? null : logWindow.view();
        if (shown == null || !logCalls.fetchDue(shown.version())) {
            return Optional.empty();
        }
        logCalls.fetching();
        return Optional.of(new Action.FetchLog(shown.session()));
    }

    /** Takes the keys that waited, until one asks for something, while the log window is open. */
    private Optional<Action> replayLogKeys() {
        while (!logCalls.waiting() && logCalls.holding()) {
            KeyEvent key = Objects.requireNonNull(logCalls.nextHeld());
            if (logWindow == null) {
                logCalls.dropHeld();
                return Optional.empty();
            }
            Optional<Action> next = logInput(logWindow.handleKey(key));
            if (next.isPresent()) {
                if (!logCalls.waiting()) {
                    // The window closed: the keys after it are gone.
                    logCalls.dropHeld();
                }
                return next;
            }
        }
        return Optional.empty();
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
            goMenu = new GoMenu(words, jumps());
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
                documents != null && !documentsWaiting()
                        ? documentsInput(documents.jump(to).orElse(null))
                        : Optional.empty();
            case TERMS ->
                terms != null && !termsWaiting() ? termsInput(terms.jump(to).orElse(null)) : Optional.empty();
            case COMMITS ->
                commits != null && !commitsCalls.waiting()
                        ? commitsInput(commits.jump(to).orElse(null))
                        : Optional.empty();
            case SEARCH ->
                search != null && !searchWaiting() ? searchInput(search.jump(to).orElse(null)) : Optional.empty();
            case ANALYSIS, CHECK -> Optional.empty();
        };
    }

    /** Opens the {@code ?} window on its key list, with the keys of the shown screen. */
    private void openKeys() {
        aboutWindow = new AboutWindow(words, version, aboutEnvironment(), keysTitle(), helpKeys());
    }

    /** What the key list is of. */
    private String keysTitle() {
        if (viewing()) {
            return words.t("tui-keys-of-viewer");
        }
        return opened == null && screen != Screen.ANALYSIS ? words.t("tui-keys-of-start") : screen.name(words);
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
        Keys.Builder goTo = Keys.builder(words);
        for (GoMenu.Target target : jumps()) {
            goTo.moreText(GO_TO, "g " + target.jump().letter(), target.does());
        }
        if (viewing()) {
            return screenKeys()
                    .plus(goTo.build())
                    .plus(Keys.common(words))
                    .plus(Keys.builder(words).more(APP, "?", "tui-key-keys").build());
        }
        if (opened == null && screen != Screen.ANALYSIS) {
            return startKeys();
        }
        return stopKeys()
                .plus(screenKeys())
                .plus(goTo.build())
                .plus(Keys.common(words))
                .plus(Keys.builder(words)
                        .more(MOVE, "Tab/Shift+Tab", "tui-key-next-previous-panel")
                        .build())
                .plus(appKeys());
    }

    /** The app's keys for the key list. */
    private Keys appKeys() {
        boolean reopens = overview != null && Objects.requireNonNull(opened).supports(Feature.REOPEN);
        return Keys.builder(words)
                .more(APP, "q", "tui-key-quit")
                .more(APP, "o", "tui-key-open-an-index")
                .moreIf(hasIndex(), APP, "c", "tui-key-close-the-index")
                .moreIf(reopens, APP, "R", "tui-key-reopen")
                .moreIf(hasIndex(), APP, "1-7", "tui-key-screen")
                .moreIf(!hasIndex(), APP, "6", "tui-key-analysis")
                .moreIf(hasIndex(), APP, "⌫", "tui-key-back")
                .more(APP, "Esc", "tui-key-stop-what-runs-else-quit")
                .more(APP, "X", "tui-key-jars")
                .more(APP, "L", "tui-key-log")
                .more(APP, "?", "tui-key-keys-and-about")
                .build();
    }

    private Optional<Action> aboutWindowKey(KeyEvent key) {
        if (key.code() == KeyCode.CHAR && key.codePoint() == 'L' && !key.hasCtrl()) {
            // The log opens over the about window, which stays under it.
            return openLog();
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
        lines.add(RuntimeLines.java(words, version));
        lines.add(Line.empty());
        lines.addAll(RuntimeLines.runtimes(words, runtimes, runtimeFolders));
        lines.add(labelLine(words.t("common-language"), languageText()));
        if (opened != null) {
            lines.add(labelLine(words.t("common-column-index"), opened.path()));
            lines.add(labelLine(
                    words.t("tui-about-read-with"),
                    opened.noReader()
                            ? words.t("tui-about-read-with-nothing")
                            : opened.oldLucene() != null
                                    ? oldLuceneText(opened.oldLucene())
                                    : words.t(
                                            "tui-about-read-with-lucene",
                                            Arg.text("major", Integer.toString(NEWEST_LUCENE_MAJOR)))));
        }
        return lines;
    }

    /** The language, such as {@code Deutsch (de, --lang)}, or English and the code that named none. */
    private String languageText() {
        Arg name = Arg.text("name", words.tr().languageName());
        Arg code = Arg.text("code", words.tr().lang().code());
        String unknown = language.unknown();
        if (unknown != null) {
            return words.t(
                    "tui-about-language-unknown",
                    name,
                    code,
                    Arg.text("unknown", unknown),
                    Arg.text("source", Languages.source(words, language.source())));
        }
        return language.source() == LangChoice.Source.DEFAULT
                ? words.t("common-language-chosen", name, code)
                : words.t(
                        "common-language-chosen-by",
                        name,
                        code,
                        Arg.text("source", Languages.source(words, language.source())));
    }

    private Optional<Action> runtimeWindowKey(KeyEvent key) {
        if (runtimesCalls.waiting()) {
            runtimesCalls.hold(key);
            return Optional.empty();
        }
        return runtimesInput(Objects.requireNonNull(runtimeWindow).handleKey(key));
    }

    /** Turns what a key in the window of {@code D} asks for into an operation of its session, or closes it. */
    private Optional<Action> runtimesInput(RuntimeWindow.Input input) {
        long session = Objects.requireNonNull(runtimeWindow).session();
        return switch (input) {
            case RuntimeWindow.Input.Consumed _ -> Optional.empty();
            case RuntimeWindow.Input.Close _ -> {
                runtimeWindow = null;
                runtimesCalls.forget();
                yield session == 0 ? Optional.empty() : Optional.of(new Action.CloseSession(session));
            }
            case RuntimeWindow.Op op -> Optional.of(runtimesCalls.call(new Action.RuntimesOp(session, op)));
        };
    }

    /**
     * What the window of {@code W} does with a key (ADR 0147). While an operation of its session waits
     * for its answer, the key waits too, Esc included.
     */
    private Optional<Action> convertWindowKey(KeyEvent key) {
        if (convertCalls.waiting()) {
            convertCalls.hold(key);
            return Optional.empty();
        }
        return convertInput(Objects.requireNonNull(convertWindow).handleKey(key));
    }

    /** Turns what a key in the window of {@code W} asks for into an operation of its session, or closes it. */
    private Optional<Action> convertInput(ConvertWindow.Input input) {
        ConvertWindow window = Objects.requireNonNull(convertWindow);
        long session = window.session();
        return switch (input) {
            case ConvertWindow.Input.Consumed _ -> Optional.empty();
            case ConvertWindow.Input.Close _ -> {
                convertWindow = null;
                convertCalls.forget();
                yield Optional.of(new Action.CloseSession(session));
            }
            case ConvertWindow.Input.Open open -> {
                // As o would: the open prompt shows the copy being opened, and its error if it fails. The
                // open ends the window's session.
                convertWindow = null;
                convertCalls.forget();
                yield Optional.of(openPath(open.path(), OpenMode.READER));
            }
            case ConvertWindow.Op op -> Optional.of(convertCalls.call(new Action.ConvertOp(session, op)));
        };
    }

    /** Whether the window of {@code W} waits for the backend. */
    public boolean converting() {
        return convertWindow != null && (convertCalls.waiting() || convertCalls.fetchingNow() || convertWindow.busy());
    }

    /** Opens the window of {@code W}, whose session first asks for the runtimes that can write a copy (ADR 0134, ADR 0147). */
    private Optional<Action> openConvert() {
        if (opened == null) {
            return Optional.empty();
        }
        convertWindow = new ConvertWindow(words, home);
        return Optional.of(convertCalls.call(new Action.StartConvertWindow()));
    }

    /** The convert window's session started: its first view; if the window went meanwhile, the close of the session. */
    public Optional<Action> convertStarted(ConvertView view) {
        convertCalls.answered();
        if (convertWindow == null) {
            return Optional.of(new Action.CloseSession(view.session()));
        }
        claim(view.session(), convertCalls);
        return convertShown(view).or(this::fetchConvert);
    }

    /**
     * An operation of the convert window's session answered its view: shows it, and takes the keys
     * that waited for it, up to the next operation, which it returns.
     */
    public Optional<Action> convertAnswered(ConvertView view) {
        convertCalls.answered();
        return convertShown(view).or(this::fetchConvert);
    }

    /**
     * An operation of the convert window's session, or its start, failed: the keys that waited for it
     * are dropped, a window without a session closes, and the error, if any, is a notice; none for a
     * session that ended meanwhile.
     */
    public Optional<Action> convertFailed(@Nullable String error) {
        convertCalls.failed();
        if (convertWindow != null && convertWindow.view() == null) {
            convertWindow = null;
        }
        if (error != null) {
            notice = new Notice.Failed(error);
        }
        return Optional.empty();
    }

    /** The fetch of the convert window's view answered: shows it, and fetches again if a newer one was announced meanwhile. */
    public Optional<Action> convertFetched(ConvertView view) {
        convertCalls.fetched();
        return convertShown(view).or(this::fetchConvert);
    }

    /** The fetch of the convert window's view failed, such as for a session that ended meanwhile. */
    public void convertFetchFailed() {
        convertCalls.fetched();
    }

    /** Shows {@code view} in the window of {@code W}, then the keys that waited. */
    private Optional<Action> convertShown(ConvertView view) {
        ConvertWindow window = convertWindow;
        if (window == null || (window.view() != null && window.session() != view.session())) {
            return Optional.empty();
        }
        window.show(view);
        if (convertCalls.waiting()) {
            return Optional.empty();
        }
        return replayConvertKeys();
    }

    /** The fetch of the convert window's newest view, unless it is shown or fetched. */
    private Optional<Action> fetchConvert() {
        ConvertView shown = convertWindow == null ? null : convertWindow.view();
        if (shown == null || !convertCalls.fetchDue(shown.version())) {
            return Optional.empty();
        }
        convertCalls.fetching();
        return Optional.of(new Action.FetchConvert(shown.session()));
    }

    /** Takes the keys that waited, until one asks for something, while the window of {@code W} is open. */
    private Optional<Action> replayConvertKeys() {
        while (!convertCalls.waiting() && convertCalls.holding()) {
            KeyEvent key = Objects.requireNonNull(convertCalls.nextHeld());
            if (convertWindow == null) {
                convertCalls.dropHeld();
                return Optional.empty();
            }
            Optional<Action> next = convertInput(convertWindow.handleKey(key));
            if (next.isPresent()) {
                if (!convertCalls.waiting()) {
                    // The window closed, or the copy opens: the keys after it are gone.
                    convertCalls.dropHeld();
                }
                return next;
            }
        }
        return Optional.empty();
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

    /** What the open prompt does with a key: while an operation of its session waits, the key waits too. */
    private Optional<Action> promptKey(KeyEvent key) {
        if (openCalls.waiting()) {
            openCalls.hold(key);
            return Optional.empty();
        }
        return openInput(Objects.requireNonNull(prompt).handleKey(key));
    }

    /** What the app does with what the open prompt asks for. */
    private Optional<Action> openInput(PathPrompt.Input input) {
        PathPrompt window = Objects.requireNonNull(prompt);
        long session = window.session();
        return switch (input) {
            case PathPrompt.Input.Consumed _ -> Optional.empty();
            case PathPrompt.Input.Close _ -> {
                forgetOpen();
                yield session > 0 ? Optional.of(new Action.CloseSession(session)) : Optional.empty();
            }
            case PathPrompt.Op.Open open -> {
                busy = true;
                yield Optional.of(openCalls.call(new Action.OpenOp(session, open)));
            }
            case PathPrompt.Op op -> Optional.of(openCalls.call(new Action.OpenOp(session, op)));
        };
    }

    /** Forgets the open window, whose session went or goes. */
    private void forgetOpen() {
        prompt = null;
        openCalls.forget();
        openOnStart = null;
        startingScreens = false;
    }

    /**
     * The open window's session started: its first view, then the open of the path asked for at
     * once, if any; if the window went meanwhile, the close of the session.
     */
    public Optional<Action> openStarted(OpenView view) {
        openCalls.answered();
        if (prompt == null) {
            return Optional.of(new Action.CloseSession(view.session()));
        }
        claim(view.session(), openCalls);
        String path = openOnStart;
        openOnStart = null;
        if (path != null) {
            Objects.requireNonNull(prompt).show(view);
            return Optional.of(openCalls.call(new Action.OpenOp(view.session(), new PathPrompt.Op.Open(path))));
        }
        return openShown(view).or(this::fetchOpen);
    }

    /** An operation of the open window's session answered its view: shows it, and takes the keys that waited. */
    public Optional<Action> openAnswered(OpenView view) {
        openCalls.answered();
        return openShown(view).or(this::fetchOpen);
    }

    /**
     * An operation of the open window's session, or its start, failed: the keys that waited for it
     * are dropped, and the error, if any, is the tab line's.
     */
    public Optional<Action> openCallFailed(@Nullable String error) {
        openCalls.failed();
        busy = false;
        if (prompt != null && prompt.view() == null) {
            forgetOpen();
        }
        if (error != null) {
            notice = new Notice.Failed(error);
        }
        return Optional.empty();
    }

    /** The fetch of the open window's view answered: shows it, and fetches again if a newer one was announced meanwhile. */
    public Optional<Action> openFetched(OpenView view) {
        openCalls.fetched();
        return openShown(view).or(this::fetchOpen);
    }

    /** The fetch of the open window's view failed, such as for a session that ended meanwhile. */
    public void openFetchFailed() {
        openCalls.fetched();
    }

    /**
     * Shows {@code view} in the open window, then the keys that waited. Once it opened, the screens
     * that show the index start; an open that closed the index again leaves none open.
     */
    private Optional<Action> openShown(OpenView view) {
        PathPrompt window = prompt;
        if (window == null || (window.session() != 0 && window.session() != view.session())) {
            return Optional.empty();
        }
        window.show(view);
        if (view.indexClosed() && opened != null) {
            closed();
        }
        switch (view.state()) {
            case OPENED -> {
                if (startingScreens || view.opened().isEmpty()) {
                    return Optional.empty();
                }
                startingScreens = true;
                directory = view.directory();
                busy = true;
                return Optional.of(
                        new Action.StartScreens(view.session(), view.opened().get()));
            }
            case OPENING -> busy = true;
            case FORM -> busy = false;
        }
        if (openCalls.waiting()) {
            return Optional.empty();
        }
        return replayOpenKeys();
    }

    /** The fetch of the open window's newest view, unless it is shown or fetched. */
    private Optional<Action> fetchOpen() {
        OpenView shown = prompt == null ? null : prompt.view();
        if (shown == null || !openCalls.fetchDue(shown.version())) {
            return Optional.empty();
        }
        openCalls.fetching();
        return Optional.of(new Action.FetchOpen(shown.session()));
    }

    /** Takes the keys that waited, until one asks for something, while the open prompt shows. */
    private Optional<Action> replayOpenKeys() {
        while (!openCalls.waiting() && openCalls.holding()) {
            KeyEvent key = Objects.requireNonNull(openCalls.nextHeld());
            if (prompt == null || busy) {
                openCalls.dropHeld();
                return Optional.empty();
            }
            Optional<Action> next = openInput(prompt.handleKey(key));
            if (next.isPresent()) {
                return next;
            }
        }
        return Optional.empty();
    }

    /** What the export prompt does with a key: while an operation of its session waits, the key waits too. */
    private Optional<Action> exportPromptKey(KeyEvent key) {
        if (exportCalls.waiting()) {
            exportCalls.hold(key);
            return Optional.empty();
        }
        return exportInput(Objects.requireNonNull(exportPrompt).handleKey(key));
    }

    /** What the app does with what the export prompt asks for. */
    private Optional<Action> exportInput(ExportPrompt.Input input) {
        ExportPrompt window = Objects.requireNonNull(exportPrompt);
        long session = window.session();
        return switch (input) {
            case ExportPrompt.Input.Consumed _ -> Optional.empty();
            case ExportPrompt.Input.Close _ -> {
                forgetExport();
                yield session > 0 ? Optional.of(new Action.CloseSession(session)) : Optional.empty();
            }
            case ExportPrompt.Op op -> Optional.of(exportCalls.call(new Action.ExportOp(session, op)));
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
            case DOCUMENTS -> documentsKey(key);
            case ANALYSIS -> analysisKey(key);
            case SEARCH -> searchKey(key);
            default -> Optional.empty();
        };
    }

    /**
     * Esc stops the scans first, then the export, then the shown screen's jobs, and quits only when
     * there are none. While an operation of the overview's session waits for its answer, such as a
     * scan asked for, Esc waits too, so that it stops what the answer starts; so it does on the check
     * screen, for a check asked for (ADR 0146).
     */
    private Optional<Action> escapeKey() {
        if (overviewCalls.waiting()) {
            overviewCalls.hold(KeyEvent.ofKey(KeyCode.ESCAPE));
            return Optional.empty();
        }
        if (screen == Screen.CHECK && checkCalls.waiting()) {
            checkCalls.hold(KeyEvent.ofKey(KeyCode.ESCAPE));
            return Optional.empty();
        }
        if (overview != null && overview.busy()) {
            return overviewCall(new Action.CancelOverview(overview.session()));
        }
        if (exportPrompt != null) {
            return cancelExport();
        }
        if (screen == Screen.SEARCH && searching()) {
            // A job that hasn't started yet is cancelled once it starts.
            return searchCall(new Search.Op.Cancel());
        }
        if (screen == Screen.DOCUMENTS && documents != null && (documents.rebuilding() || documents.filterBuilding())) {
            return documentsCall(new Action.CancelDocuments(documents.session()));
        }
        if (screen == Screen.CHECK && checking()) {
            // The session cancels a job that hasn't started yet once it starts.
            return checkCall(new Check.Op.Cancel());
        }
        if (screen == Screen.TERMS && terms != null && terms.docValuesRunning()) {
            // The session cancels a job that hasn't started yet once it starts (ADR 0167).
            return termsCall(new Action.CancelTermsDocValues(terms.session()));
        }
        return Optional.of(new Action.Quit());
    }

    /** Esc while an export runs: its session closes, which stops it (ADR 0149). */
    private Optional<Action> cancelExport() {
        long session = Objects.requireNonNull(exportPrompt).session();
        forgetExport();
        return session > 0 ? Optional.of(new Action.CloseSession(session)) : Optional.empty();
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
            case 'o' -> {
                return openPrompt();
            }
            case 'L' -> {
                return openLog();
            }
            case '?' -> openKeys();
            case 'g' -> openGoMenu();
            case 'X' -> {
                jars = new JarsPopup(words, defaultJars, runtimeFolders, home);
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
            case 'N' -> {
                // Only on the start screen, as T: the words of every screen follow at the next frame.
                if (opened != null || screen == Screen.ANALYSIS) {
                    return screenKey(key);
                }
                Lang next = Languages.next(languages, words.tr().lang());
                words.use(words.tr().withLang(next));
                language = new LangChoice(next, LangChoice.Source.SAVED, null);
                notice = new Notice.LanguageChanged();
                return Optional.of(new Action.SaveLanguage(next.code()));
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
     * Opens the open window (ADR 0150), whose session starts from the path that failed to open, then
     * from the open index, so a sibling is a Ctrl+W away.
     */
    private Optional<Action> openPrompt() {
        prompt = new PathPrompt(words, home);
        return Optional.of(openCalls.call(new Action.StartOpenWindow(null, null)));
    }

    private Optional<Action> reopenKey() {
        if (hasIndex() && !Objects.requireNonNull(opened).supports(Feature.REOPEN)) {
            notice = new Notice.NotSupported(words.t("common-feature-reopen"), reason());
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
            return commitsKey(key);
        }
        if (screen == Screen.TERMS && terms != null) {
            return termsKey(key);
        }
        if (screen == Screen.DOCUMENTS && documents != null) {
            return documentsKey(key);
        }
        if (screen == Screen.ANALYSIS) {
            return analysisKey(key);
        }
        if (screen == Screen.SEARCH && search != null) {
            return searchKey(key);
        }
        if (screen == Screen.CHECK && check != null) {
            return checkKey(key);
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
            return words.t("tui-reason-needs-reader");
        }
        return notFor();
    }

    /** That the open index's Lucene lacks a feature, such as {@code not for Lucene 2.x}. */
    private String notFor() {
        return words.t("tui-reason-not-for", Arg.text("lucene", oldLucene()));
    }

    /** The old Lucene of the open index, such as {@code Lucene 2.x}, or {@code this index}. */
    private String oldLucene() {
        Opened.OldLucene old = Objects.requireNonNull(opened).oldLucene();
        return old == null
                ? words.t("tui-old-lucene-this-index")
                : words.t("tui-old-lucene", Arg.text("major", Integer.toString(old.major())));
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
        notice = new Notice.NotSupported(screen.name(words), reason());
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
        if (screen == Screen.DOCUMENTS && to != Screen.DOCUMENTS) {
            documentsCalls.dropHeld();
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
        Optional<DocumentsWalk> walk = leaving == null ? Optional.empty() : leaving.walk();
        boolean leavesTerms = screen == Screen.TERMS
                || walk.filter(DocumentsWalk.TERM_DOCS::equals).isPresent();
        // A search hit's [/] step the search screen, as a term's document's step the terms screen.
        boolean leavesSearch = screen == Screen.SEARCH
                || walk.filter(DocumentsWalk.SEARCH_HITS::equals).isPresent();
        Long documentsMark = null;
        if (leaving != null && leaving.view() != null) {
            documentsMark = nextDocumentsMark++;
            queueDocumentsCall(new Action.MarkDocuments(leaving.session(), documentsMark));
        }
        Long termsMark = null;
        if (leavesTerms && terms != null && terms.view() != null) {
            termsMark = nextTermsMark++;
            queueTermsCall(new Action.MarkTerms(terms.session(), termsMark));
        }
        Long searchMark = null;
        if (leavesSearch && search != null && search.view() != null) {
            searchMark = nextSearchMark++;
            queueSearchCall(new Search.Op.Mark(searchMark));
        }
        back.push(new Back(screen, termsMark, documentsMark, searchMark, commitsMark()));
        if (back.size() > BACK_DEPTH) {
            back.removeLast();
        }
    }

    /** The commits screen's place, under a new mark of its session, if a jump leaves it (ADR 0054). */
    private Commits.@Nullable Mark commitsMark() {
        if (screen != Screen.COMMITS || commits == null || commits.view() == null) {
            return null;
        }
        Commits.Mark mark = commits.mark(nextCommitsMark++);
        queueCommitsCall(new Commits.Op.Mark(mark.id()));
        return mark;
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
        Commits.Mark commitsMark = to.commits();
        if (commits != null && commits.view() != null && commitsMark != null) {
            commitsCalls.dropHeld();
            queueCommitsCall(commits.restore(commitsMark));
        }
        Long searchMark = to.search();
        if (search != null && search.view() != null && searchMark != null) {
            search.closePrompt();
            searchCalls.dropHeld();
            queueSearchCall(new Search.Op.Restore(searchMark));
        }
        Long documentsMark = to.documents();
        if (documents != null && documents.view() != null && documentsMark != null) {
            documentsCalls.dropHeld();
            queueDocumentsCall(new Action.RestoreDocuments(documents.session(), documentsMark));
        }
        leaving(to.screen());
        screen = to.screen();
        return initialRequest();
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
                ? List.of(Line.from(Span.raw(" ")).append(notice.line(words)))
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
        if (exportPrompt != null && exportPrompt.prompting()) {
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
        return prompt.isPresent() ? KeyLegend.lines(words, prompt.get(), width) : KeyLegend.lines(footerKeys(), width);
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
                        ? Optional.of(KeyLegend.legend(
                                words.t("tui-prompt-type-to-seek"),
                                KeyLegend.entry(words, "⏎/Esc", "tui-key-done"),
                                KeyLegend.clear(words)))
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
            return Optional.of(KeyLegend.legend(
                    words.t("tui-prompt-type-to-seek-field"),
                    KeyLegend.entry(words, "⏎/Esc", "tui-key-done"),
                    KeyLegend.clear(words)));
        }
        if (documents.goingTo()) {
            return Optional.of(KeyLegend.legend(
                    words.t("tui-prompt-type-doc-id"),
                    KeyLegend.entry(words, "⏎", "tui-key-go"),
                    KeyLegend.entry(words, "Esc", "tui-key-cancel"),
                    KeyLegend.clear(words)));
        }
        return Optional.empty();
    }

    /**
     * The footer's keys: what Esc stops, the shown screen's own, then {@code g}, Backspace and {@code
     * ?} (ADR 0120). The app's other keys are in the key list, and the tab line shows the numbers.
     */
    Keys footerKeys() {
        if (opened == null && screen != Screen.ANALYSIS) {
            return startKeys();
        }
        if (opened != null
                && overview == null
                && screen != Screen.ANALYSIS
                && screen != Screen.COMMITS
                && screen != Screen.CHECK) {
            return noReaderKeys();
        }
        boolean viewing = viewing();
        Keys tail = Keys.builder(words)
                .keyIf(!jumps().isEmpty(), GO_TO, "g", "tui-key-go-to")
                .keyIf(!hasIndex(), APP, "q", "tui-key-quit")
                .keyIf(!hasIndex(), APP, "o", "tui-key-open")
                .keyIf(!viewing && !back.isEmpty(), APP, "⌫", "tui-key-back")
                .key(APP, "?", "tui-key-keys")
                .build();
        return (viewing ? Keys.NONE : stopKeys()).plus(screenKeys()).plus(tail);
    }

    /** What Esc stops, in the order {@link #escapeKey} stops it; none if nothing runs. */
    private Keys stopKeys() {
        String stops = null;
        if (overview != null && overview.busy()) {
            stops = "tui-key-cancel-scan";
        } else if (exportPrompt != null) {
            stops = "tui-key-cancel-export";
        } else if (screen == Screen.SEARCH && searching()) {
            stops = "tui-key-cancel";
        } else if (screen == Screen.DOCUMENTS && documents != null && documents.rebuilding()) {
            stops = "tui-key-stop-rebuild";
        } else if (screen == Screen.DOCUMENTS && documents != null && documents.filterBuilding()) {
            stops = "tui-key-stop-filter";
        } else if (screen == Screen.CHECK && checking()) {
            stops = "tui-key-cancel-check";
        }
        return stops == null
                ? Keys.NONE
                : Keys.builder(words).key(DO, "Esc", stops).build();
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
                    : Keys.builder(words)
                            .key(SHOW, "⏎", "tui-key-segments")
                            .key(DO, "r", "tui-key-read-again")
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
        Keys.Builder keys = Keys.builder(words).key(SORT, "s/S", "tui-key-sort");
        if (overview != null && overview.busy()) {
            return keys.build();
        }
        if (Objects.requireNonNull(overview).selectedTopTerm().isPresent()) {
            return keys.keyIf(Objects.requireNonNull(opened).supports(Feature.TERMS), SHOW, "⏎", "tui-key-terms-docs")
                    .key(SHOW, "+/-", "tui-key-top-n")
                    .build();
        }
        boolean topTerms = Objects.requireNonNull(opened).supports(Feature.TOP_TERMS);
        boolean stored = opened.supports(Feature.STORED_FIELDS);
        return keys.keyIf(topTerms, SHOW, "⏎", "tui-key-terms")
                .keyIf(topTerms, SHOW, "+/-", "tui-key-top-n")
                .keyIf(topTerms, DO, "a", "tui-key-all-terms")
                .keyIf(stored, DO, "f", "tui-key-stored-fields")
                .keyIf(stored, DO, "b/B", "tui-key-docs-storing-it")
                .key(DO, "W", "tui-key-write-a-copy")
                .build();
    }

    private void renderAbout(Frame frame, Rect body) {
        List<Line> lines = new ArrayList<>(Logo.aboutLines(words, version));
        lines.add(Line.empty());
        lines.add(RuntimeLines.java(words, version));
        lines.add(Line.empty());
        lines.addAll(RuntimeLines.runtimes(words, runtimes, runtimeFolders));
        lines.add(Line.from(words.t("tui-start-hint")));
        lines.add(Line.from(
                logFile == null
                        ? words.t("tui-start-log")
                        : words.t("tui-start-log-file", Arg.text("file", logFile.toString()))));
        Block block = bordered(" leia "); // not words: leia's name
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
        lines.add(
                labelLine(words.t("common-path"), Objects.requireNonNull(opened).path()));
        lines.add(labelLine(words.t("common-directory"), directoryName(opened.directory())));
        lines.add(labelLine(words.t("common-reader"), words.t("tui-opened-no-reader")));
        if (opened.indexes().size() > 1) {
            lines.add(labelLine(
                    words.t("tui-opened-indexes"), words.count(opened.indexes().size())));
            for (String index : opened.indexes()) {
                lines.add(Line.from("  " + IndexFormat.relative(opened.path(), index)));
            }
        }
        frame.renderWidget(wrapped(lines, " " + words.t("common-column-index") + " ", body), body);
    }

    /** What the tab line says about the running export, once its prompt is closed. */
    private Optional<String> exportLine() {
        ExportPrompt window = exportPrompt;
        if (window == null || window.prompting()) {
            return Optional.empty();
        }
        ExportView view = Objects.requireNonNull(window.view());
        return words.text(view.progressText());
    }

    private Span tabSpan(Screen tab) {
        if (tab == screen) {
            return Span.styled(tab.title(words), Palette.current().selection());
        }
        return supports(tab)
                ? Span.raw(tab.title(words))
                : Span.styled(tab.title(words), Palette.current().muted());
    }

    /** What the tabs show after them, if anything: the notice, the running export or the index. */
    private @Nullable Line tabsLine() {
        Optional<String> exporting = exportLine();
        if (notice != null && !notice.inFooter()) {
            return notice.line(words);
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
        int full = tabsWidth(2);
        boolean compact = full > area.width() || (line != null && Math.max(area.width() - full - 1, 0) < line.width());
        int tabsWidth = compact ? tabsWidth(0) : full;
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

    /** How wide the tabs are: each title with {@code padding} spaces around it, and a divider between two. */
    private int tabsWidth(int padding) {
        int width = Screen.values().length - 1;
        for (Screen screen : Screen.values()) {
            width += CharWidth.of(screen.title(words)) + padding;
        }
        return width;
    }

    /** What the tab line and About say about an index that an old Lucene or a server reads. */
    private String oldLuceneText(Opened.OldLucene old) {
        Arg major = Arg.text("major", Integer.toString(old.major()));
        Arg runtime = Arg.text("runtime", old.runtime());
        String server = old.server();
        return server == null
                ? words.t("tui-marker-old-lucene", major, runtime)
                : words.t("tui-marker-old-lucene-server", major, runtime, Arg.text("server", server));
    }

    /**
     * What the tab line says about how the index was opened, if not as usual: without a reader, or
     * with several index directories. Null otherwise.
     */
    private @Nullable Line marker(Opened opened) {
        int count = opened.indexes().size();
        Opened.OldLucene oldLucene = opened.oldLucene();
        String text;
        if (opened.noReader()) {
            text = count == 1
                    ? words.t("tui-marker-no-reader")
                    : words.t("tui-marker-no-reader-indexes", Arg.number("count", count));
        } else if (oldLucene != null) {
            text = oldLuceneText(oldLucene);
        } else if (count > 1) {
            text = words.t("common-count-indexes", Arg.number("count", count));
        } else {
            return null;
        }
        return Line.styled(text, Palette.current().warning());
    }

    /** How the overview names the {@code Directory} that was asked for. */
    private String directoryName(DirectoryImpl directory) {
        return switch (directory) {
            case FS -> words.t("tui-directory-fs");
            case MMAP -> "MMapDirectory"; // not words: Lucene's class
            case NIO -> "NIOFSDirectory"; // not words: Lucene's class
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
