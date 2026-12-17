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
import io.github.mfuerstenau.leia.protocol.app.session.SessionView;
import io.github.mfuerstenau.leia.protocol.app.terms.TermsDocument;
import io.github.mfuerstenau.leia.protocol.app.terms.TermsDocumentKind;
import io.github.mfuerstenau.leia.protocol.app.terms.TermsRowKind;
import io.github.mfuerstenau.leia.protocol.app.terms.TermsView;
import io.github.mfuerstenau.leia.protocol.app.update.UpdateCheckChoice;
import io.github.mfuerstenau.leia.protocol.app.update.UpdateCheckResult;
import io.github.mfuerstenau.leia.protocol.app.update.UpdateInfo;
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
                .more(APP, "U", "tui-key-update-check")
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

    /** Whether the analysis screen's session was asked to start, and hasn't answered yet. */
    private boolean analysisStarting;

    /** The viewer's fetches of stored values whose reply is still to come. */
    private int documentFetches;

    /** How many top terms a scan asks for; kept when another index is opened. */
    private int topN = Overview.DEFAULT_TOP_TERMS;

    /** The text of the seek prompt to send once the terms screen's operation before is answered; null if none waits. */
    private @Nullable String termsSeek;

    /**
     * Whether a step of the documents screen through a term's postings waits for the terms screen's
     * session, which shows the document stepped to once its page is in.
     */
    private boolean termsStepping;

    /** The posting the step started from: its place among the term's postings, or -1. */
    private int termsStepFrom = -1;

    /** The text of the field seek to send once the documents screen's operation before is answered; null if none waits. */
    private @Nullable String documentsSeek;

    /** The id of the next mark of the documents screen (ADR 0141). */
    private long nextDocumentsMark = 1;

    /**
     * The newest version announced of each session whose screen shows no view yet: a session that
     * starts with the index notifies before the app takes its first view (ADR 0140).
     */
    private final java.util.Map<Long, Long> unclaimed = new java.util.HashMap<>();

    /** Whether {@code view} is for a window that is open, {@code shown} being the view it shows: of its session, or its first. */
    private static boolean isFor(@Nullable SessionView shown, boolean open, SessionView view) {
        return open && (shown == null || shown.session() == view.session());
    }

    /** A failed operation's error, if any, as a notice; none for a session that ended meanwhile. */
    private void failedNotice(@Nullable String error) {
        if (error != null) {
            notice = new Notice.Failed(error);
        }
    }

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

    /** The question whether to look for a newer release at start, until answered (ADR 0171). */
    private @Nullable UpdateQuestion updateQuestion;

    /** Whether leia looks for a newer release at start, as the client last said (ADR 0171). */
    private UpdateCheckChoice updateChoice = UpdateCheckChoice.UNSET;

    /** The newer release that the check at start found, if any (ADR 0171). */
    private @Nullable UpdateInfo update;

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

    /** The overview's session (ADR 0140). */
    final ScreenLink<OverviewView> overviewLink =
            new ScreenLink<>(unclaimed, () -> overview == null ? null : overview.view(), Action.FetchOverview::new) {
                @Override
                Optional<Action> show(OverviewView view) {
                    showOverview(view);
                    return Optional.empty();
                }

                @Override
                boolean replayable() {
                    return true;
                }

                // Esc as the app takes it, the overview's own keys only while the overview is shown.
                @Override
                Optional<Action> replay(KeyEvent key) {
                    if (key.code() == KeyCode.ESCAPE) {
                        return escapeKey();
                    }
                    return screen == Screen.OVERVIEW && overview != null ? overviewKey(key) : Optional.empty();
                }

                // No fetch during a reopen.
                @Override
                boolean fetchBlocked() {
                    return busy;
                }

                @Override
                void failure(@Nullable String error) {
                    failedNotice(error);
                }
            };

    /** The terms screen's session (ADR 0140). */
    final ScreenLink<TermsView> termsLink =
            new ScreenLink<>(unclaimed, () -> terms == null ? null : terms.view(), Action.FetchTerms::new) {
                @Override
                boolean accepts(TermsView view) {
                    return terms != null;
                }

                // Shows {@code view}, and the document a step of the documents screen waited for.
                @Override
                Optional<Action> show(TermsView view) {
                    Terms shown = Objects.requireNonNull(terms);
                    shown.show(view);
                    TermsView now = Objects.requireNonNull(shown.view());
                    if (termsStepping && !now.stepping()) {
                        termsStepping = false;
                        Optional<TermHit> hit = TermsViews.hit(now);
                        if (hit.isPresent()
                                && hit.get().index() != termsStepFrom
                                && documents != null
                                && documents.view() != null) {
                            return documentsCall(new Action.ShowDocumentsHit(
                                    documents.session(), DocumentsViews.termsHit(hit.get())));
                        }
                    }
                    return Optional.empty();
                }

                // The seek typed while the operation before waited.
                @Override
                Optional<Action> pending() {
                    String seek = termsSeek;
                    if (seek == null) {
                        return Optional.empty();
                    }
                    termsSeek = null;
                    return termsCall(
                            new Action.SeekTerms(Objects.requireNonNull(terms).session(), seek));
                }

                @Override
                boolean replayable() {
                    return screen == Screen.TERMS && terms != null;
                }

                @Override
                Optional<Action> replay(KeyEvent key) {
                    return termsInput(
                            Objects.requireNonNull(terms).handleKey(key).orElse(null));
                }

                @Override
                boolean keysWait() {
                    return termsWaiting();
                }

                @Override
                void failure(@Nullable String error) {
                    termsSeek = null;
                    termsStepping = false;
                    failedNotice(error);
                }
            };

    /** The documents screen's session (ADR 0140, ADR 0142). */
    final ScreenLink<DocumentsView> documentsLink =
            new ScreenLink<>(unclaimed, () -> documents == null ? null : documents.view(), Action.FetchDocuments::new) {
                @Override
                boolean accepts(DocumentsView view) {
                    return documents != null;
                }

                // Shows {@code view}, hands its filter to the terms screen, and fetches the value the viewer opened on.
                @Override
                Optional<Action> show(DocumentsView view) {
                    Optional<Documents.Input> opened =
                            Objects.requireNonNull(documents).show(view);
                    syncTermsFilter();
                    opened.flatMap(App.this::documentsInput).ifPresent(queued::add);
                    return Optional.empty();
                }

                // The field seek typed while the operation before waited.
                @Override
                Optional<Action> pending() {
                    String seek = documentsSeek;
                    if (seek == null) {
                        return Optional.empty();
                    }
                    documentsSeek = null;
                    return documentsCall(new Action.SeekDocumentsField(
                            Objects.requireNonNull(documents).session(), seek));
                }

                @Override
                boolean replayable() {
                    return screen == Screen.DOCUMENTS && documents != null;
                }

                @Override
                Optional<Action> replay(KeyEvent key) {
                    return documentsInput(
                            Objects.requireNonNull(documents).handleKey(key).orElse(null));
                }

                @Override
                boolean keysWait() {
                    return documentsWaiting();
                }

                @Override
                void failure(@Nullable String error) {
                    documentsSeek = null;
                    failedNotice(error);
                }
            };

    /** The search screen's session (ADR 0143). */
    final ScreenLink<SearchView> searchLink =
            new ScreenLink<>(unclaimed, () -> search == null ? null : search.view(), Action.FetchSearch::new) {
                @Override
                boolean accepts(SearchView view) {
                    return search != null;
                }

                // Shows {@code view}, and on the documents screen what it handed over since the view before (ADR 0143
                // §5).
                @Override
                Optional<Action> show(SearchView view) {
                    Objects.requireNonNull(search)
                            .show(view)
                            .flatMap(App.this::handOff)
                            .ifPresent(queued::add);
                    return Optional.empty();
                }

                @Override
                boolean replayable() {
                    return screen == Screen.SEARCH && search != null;
                }

                @Override
                Optional<Action> replay(KeyEvent key) {
                    return searchInput(
                            Objects.requireNonNull(search).handleKey(key).orElse(null));
                }

                @Override
                boolean keysWait() {
                    return searchWaiting();
                }

                @Override
                void failure(@Nullable String error) {
                    failedNotice(error);
                }
            };

    /** The analysis screen's session, which starts with the TUI (ADR 0144). */
    final ScreenLink<AnalysisView> analysisLink =
            new ScreenLink<>(unclaimed, () -> analysis.view(), Action.FetchAnalysis::new) {
                @Override
                Optional<Action> show(AnalysisView view) {
                    analysis.show(view);
                    return Optional.empty();
                }

                @Override
                boolean replayable() {
                    return screen == Screen.ANALYSIS;
                }

                @Override
                Optional<Action> replay(KeyEvent key) {
                    return analysisInput(analysis.handleKey(key).orElse(null));
                }

                @Override
                boolean keysWait() {
                    return analysisWaiting();
                }

                @Override
                void failure(@Nullable String error) {
                    failedNotice(error);
                }
            };

    /** The commits screen's session, which starts with each index (ADR 0145). */
    final ScreenLink<CommitsView> commitsLink =
            new ScreenLink<>(unclaimed, () -> commits == null ? null : commits.view(), Action.FetchCommits::new) {
                @Override
                boolean accepts(CommitsView view) {
                    return commits != null;
                }

                @Override
                Optional<Action> show(CommitsView view) {
                    Objects.requireNonNull(commits).show(view);
                    return Optional.empty();
                }

                @Override
                boolean replayable() {
                    return screen == Screen.COMMITS && commits != null;
                }

                @Override
                Optional<Action> replay(KeyEvent key) {
                    return commitsInput(
                            Objects.requireNonNull(commits).handleKey(key).orElse(null));
                }

                @Override
                void failure(@Nullable String error) {
                    failedNotice(error);
                }
            };

    /** The check screen's session, which starts when the screen is first shown (ADR 0146). */
    final ScreenLink<CheckView> checkLink =
            new ScreenLink<>(unclaimed, () -> check == null ? null : check.view(), Action.FetchCheck::new) {
                @Override
                boolean present() {
                    return check != null;
                }

                // The index went meanwhile, and its session with it.
                @Override
                Optional<Action> startedWithoutScreen(CheckView view) {
                    return Optional.empty();
                }

                @Override
                boolean accepts(CheckView view) {
                    return check != null;
                }

                @Override
                Optional<Action> show(CheckView view) {
                    Objects.requireNonNull(check).show(view);
                    return Optional.empty();
                }

                @Override
                boolean replayable() {
                    return screen == Screen.CHECK && check != null;
                }

                // Esc as the app takes it.
                @Override
                Optional<Action> replay(KeyEvent key) {
                    return key.code() == KeyCode.ESCAPE
                            ? escapeKey()
                            : checkInput(
                                    Objects.requireNonNull(check).handleKey(key).orElse(null));
                }

                @Override
                void failure(@Nullable String error) {
                    failedNotice(error);
                }
            };

    /** The session of the window of {@code D} (ADR 0148). */
    final ScreenLink<RuntimesView> runtimesLink =
            new ScreenLink<>(
                    unclaimed, () -> runtimeWindow == null ? null : runtimeWindow.view(), Action.FetchRuntimes::new) {
                @Override
                boolean present() {
                    return runtimeWindow != null;
                }

                @Override
                boolean accepts(RuntimesView view) {
                    return isFor(runtimeWindow == null ? null : runtimeWindow.view(), runtimeWindow != null, view);
                }

                // Shows {@code view}; once the window is done, the about screen shows the runtimes' states as the load
                // left
                // them.
                @Override
                Optional<Action> show(RuntimesView view) {
                    Objects.requireNonNull(runtimeWindow).show(view);
                    if (view.state() == RuntimesWindowState.DONE
                            && !view.loadLines().isEmpty()) {
                        runtimes = new GetRuntimesResult(
                                view.runtimes(), runtimes == null ? List.of() : runtimes.servers());
                    }
                    return Optional.empty();
                }

                @Override
                boolean replayable() {
                    return runtimeWindow != null;
                }

                @Override
                Optional<Action> replay(KeyEvent key) {
                    return runtimesInput(Objects.requireNonNull(runtimeWindow).handleKey(key));
                }

                // A window that has no session closes, and says why.
                @Override
                void failure(@Nullable String error) {
                    if (runtimeWindow != null && runtimeWindow.view() == null) {
                        runtimeWindow = null;
                        if (error != null) {
                            notice = new Notice.CannotDownload(error);
                        }
                        return;
                    }
                    failedNotice(error);
                }

                @Override
                void ended() {
                    runtimeWindow = null;
                    forget();
                }
            };

    /** The session of the window of {@code W} (ADR 0147). */
    final ScreenLink<ConvertView> convertLink =
            new ScreenLink<>(
                    unclaimed, () -> convertWindow == null ? null : convertWindow.view(), Action.FetchConvert::new) {
                @Override
                boolean present() {
                    return convertWindow != null;
                }

                @Override
                boolean accepts(ConvertView view) {
                    return isFor(convertWindow == null ? null : convertWindow.view(), convertWindow != null, view);
                }

                @Override
                Optional<Action> show(ConvertView view) {
                    Objects.requireNonNull(convertWindow).show(view);
                    return Optional.empty();
                }

                @Override
                boolean replayable() {
                    return convertWindow != null;
                }

                @Override
                Optional<Action> replay(KeyEvent key) {
                    return convertInput(Objects.requireNonNull(convertWindow).handleKey(key));
                }

                // A window that has no session closes.
                @Override
                void failure(@Nullable String error) {
                    if (convertWindow != null && convertWindow.view() == null) {
                        convertWindow = null;
                    }
                    failedNotice(error);
                }

                // The index went: so does the copy of it (ADR 0147).
                @Override
                void ended() {
                    convertWindow = null;
                    forget();
                }
            };

    /** The log window's session (ADR 0151). */
    final ScreenLink<LogView> logLink =
            new ScreenLink<>(unclaimed, () -> logWindow == null ? null : logWindow.view(), Action.FetchLog::new) {
                @Override
                boolean present() {
                    return logWindow != null;
                }

                @Override
                boolean accepts(LogView view) {
                    return isFor(logWindow == null ? null : logWindow.view(), logWindow != null, view);
                }

                // Shows {@code view}, and puts a copy in it on the clipboard.
                @Override
                Optional<Action> show(LogView view) {
                    Objects.requireNonNull(logWindow).show(view);
                    view.copy()
                            .filter(copy -> copy.records() > 0)
                            .ifPresent(copy -> queued.add(new Action.Copy(copy.text())));
                    return Optional.empty();
                }

                @Override
                boolean replayable() {
                    return logWindow != null;
                }

                @Override
                Optional<Action> replay(KeyEvent key) {
                    return logInput(Objects.requireNonNull(logWindow).handleKey(key));
                }

                // A window that has no session closes.
                @Override
                void failure(@Nullable String error) {
                    if (logWindow != null && logWindow.view() == null) {
                        logWindow = null;
                    }
                    failedNotice(error);
                }

                @Override
                void ended() {
                    forgetLog();
                }
            };

    /** The export window's session, from its prompt until the export ends (ADR 0149). */
    final ScreenLink<ExportView> exportLink =
            new ScreenLink<>(
                    unclaimed, () -> exportPrompt == null ? null : exportPrompt.view(), Action.FetchExport::new) {
                @Override
                boolean present() {
                    return exportPrompt != null;
                }

                @Override
                boolean accepts(ExportView view) {
                    return isFor(exportPrompt == null ? null : exportPrompt.view(), exportPrompt != null, view);
                }

                // Shows {@code view}; an export that ended says so, puts a copy on the clipboard, and closes its
                // session.
                @Override
                Optional<Action> show(ExportView view) {
                    Objects.requireNonNull(exportPrompt).show(view);
                    return switch (view.state()) {
                        case DONE -> {
                            forgetExport();
                            notice = new Notice.Exported(
                                    words.text(view.doneText()).orElseGet(() -> words.t("tui-export-done")));
                            yield Optional.of(new Action.FinishExport(
                                    view.session(), view.copy().orElse(null)));
                        }
                        case FAILED -> {
                            forgetExport();
                            notice = new Notice.ExportFailed(
                                    words.text(view.error()).orElseGet(() -> words.t("tui-export-failed")));
                            yield Optional.of(new Action.FinishExport(view.session(), null));
                        }
                        case FORM, STARTING, RUNNING -> Optional.empty();
                    };
                }

                @Override
                boolean replayable() {
                    return exportPrompt != null && exportPrompt.prompting();
                }

                @Override
                Optional<Action> replay(KeyEvent key) {
                    return exportInput(Objects.requireNonNull(exportPrompt).handleKey(key));
                }

                // A window that has no session closes.
                @Override
                void failure(@Nullable String error) {
                    if (exportPrompt != null && exportPrompt.view() == null) {
                        forgetExport();
                    }
                    if (error != null) {
                        notice = new Notice.ExportFailed(error);
                    }
                }

                // The index went: so does its export (ADR 0149).
                @Override
                void ended() {
                    forgetExport();
                }
            };

    /** The open window's session (ADR 0150). */
    final ScreenLink<OpenView> openLink =
            new ScreenLink<>(unclaimed, () -> prompt == null ? null : prompt.view(), Action.FetchOpen::new) {
                @Override
                boolean present() {
                    return prompt != null;
                }

                @Override
                Optional<Action> show(OpenView view) {
                    // Not called: the open window shows its views in openShown, which takes the keys itself.
                    return Optional.empty();
                }

                @Override
                Optional<Action> shown(OpenView view) {
                    return openShown(view);
                }

                @Override
                boolean replayable() {
                    return prompt != null && !busy;
                }

                @Override
                Optional<Action> replay(KeyEvent key) {
                    return openInput(Objects.requireNonNull(prompt).handleKey(key));
                }

                // A window that has no session closes.
                @Override
                void failure(@Nullable String error) {
                    busy = false;
                    if (prompt != null && prompt.view() == null) {
                        forgetOpen();
                    }
                    failedNotice(error);
                }

                @Override
                void ended() {
                    forgetOpen();
                }
            };

    /** The links whose sessions a {@code sessionChanged} may be of, in the order they are asked: the windows first. */
    private final List<ScreenLink<?>> links = List.of(
            logLink,
            openLink,
            runtimesLink,
            exportLink,
            convertLink,
            overviewLink,
            termsLink,
            documentsLink,
            searchLink,
            analysisLink,
            commitsLink,
            checkLink);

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
        return openLink.call(new Action.StartOpenWindow(path, mode));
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
        overviewLink.forget();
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
        commitsLink.forget();
        check = new Check(words);
        checkLink.forget();
        pointFormats = new PointFormats();
        terms = new Terms(words, opened.features()).withPointFormats(pointFormats);
        forgetTermsCalls();
        documents = new Documents(words, opened.features()).withPointFormats(pointFormats);
        forgetDocumentsCalls();
        search = new Search(words, opened.features());
        searchLink.forget();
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
        overviewLink.forget();
        terms = null;
        forgetTermsCalls();
        documents = null;
        forgetDocumentsCalls();
        search = null;
        searchLink.forget();
        opened = new Opened(
                result.path(),
                true,
                directory,
                result.indexes().stream().map(IndexEntry::path).toList(),
                result.skipped().stream().map(SkippedIndex::path).toList(),
                result.features(),
                null);
        commits = new Commits(words);
        commitsLink.forget();
        check = new Check(words);
        checkLink.forget();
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
        searchLink.dropHeld();
        overview = overview.reopened(view);
        overviewLink.forget();
        // The terms screen's session took the new fields itself, and notifies its view (ADR 0140).
        terms = terms != null
                ? terms.withFeatures(features)
                : new Terms(words, features).withPointFormats(pointFormats);
        termsLink.dropHeld();
        termsStepping = false;
        // The commits screen's session read the commits again itself, and notifies its view (ADR 0145).
        commitsLink.dropHeld();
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
        documentsLink.dropHeld();
        // The marks hold the old reader's terms, postings and documents: back shows the latest state.
        List<Back> jumps = back.stream().map(Back::withoutMarks).toList();
        back.clear();
        back.addAll(jumps);
        // The check screen's session says the check stopped, and lists the targets again (ADR 0146).
        checkLink.dropHeld();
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
        return initialRequest().or(overviewLink::fetchDue);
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
        overviewLink.forget();
        commits = null;
        commitsLink.forget();
        check = null;
        checkLink.forget();
        convertWindow = null;
        convertLink.forget();
        terms = null;
        forgetTermsCalls();
        documents = null;
        forgetDocumentsCalls();
        search = null;
        searchLink.forget();
        forgetExport();
        back.clear();
        busy = false;
    }

    /** What the shown screen has to fetch first, if anything. */
    private Optional<Action> initialRequest() {
        if (screen == Screen.CHECK && check != null && check.view() == null && !checkLink.waiting()) {
            // The check screen's session starts when it is first shown (ADR 0146).
            return Optional.of(checkLink.call(new Action.StartCheckScreen()));
        }
        return Optional.empty();
    }

    /**
     * What the check screen does with a key that isn't one of the app's (ADR 0146). While an operation
     * of its session waits for its answer, the key waits too.
     */
    private Optional<Action> checkKey(KeyEvent key) {
        if (checkLink.waiting()) {
            checkLink.hold(key);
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
        return Optional.of(checkLink.call(new Action.CheckOp(check.session(), op)));
    }

    /**
     * What the analysis screen does with a key that isn't one of the app's (ADR 0144). While an
     * operation of its session waits for its answer, the key waits too; the line and the popups take
     * their keys at once.
     */
    private Optional<Action> analysisKey(KeyEvent key) {
        if (!analysis.prompting() && analysisWaiting()) {
            analysisLink.hold(key);
            return Optional.empty();
        }
        return analysisInput(analysis.handleKey(key).orElse(null));
    }

    /** Whether the analysis screen's keys wait: for an operation's answer, or for its session to start. */
    private boolean analysisWaiting() {
        return analysisLink.waiting() || analysis.waiting();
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
        return Optional.of(analysisLink.call(new Action.AnalysisOp(analysis.session(), op)));
    }

    /** Starts the analysis screen's session, once, as the TUI starts (ADR 0144). */
    public Action startAnalysis() {
        analysisStarting = true;
        return new Action.StartAnalysis();
    }

    /** The analysis screen's session started with the TUI (ADR 0144): its first view. */
    public Optional<Action> analysisStarted(AnalysisView view) {
        analysisStarting = false;
        return analysisLink.started(view);
    }

    /** The analysis screen's session could not start: the screen stays empty, and says why. */
    public void analysisStartFailed(String error) {
        analysisStarting = false;
        notice = new Notice.Failed(error);
    }

    /** Whether the analysis screen waits: for its session to start, an operation's answer, a fetch, or an analysis. */
    boolean analyzing() {
        return analysisStarting || analysisLink.waiting() || analysisLink.fetchingNow() || analysis.busy();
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
        return Optional.of(runtimesLink.call(new Action.StartRuntimesWindow()));
    }

    /**
     * What the commits screen does with a key that isn't one of the app's (ADR 0145). While an
     * operation of its session waits for its answer, the key waits too.
     */
    private Optional<Action> commitsKey(KeyEvent key) {
        if (commitsLink.waiting()) {
            commitsLink.hold(key);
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
        return Optional.of(commitsLink.call(new Action.CommitsOp(commits.session(), op)));
    }

    /** Queues {@code op}, an operation of the commits screen's session, to go before what the app returns. */
    private void queueCommitsCall(Commits.Op op) {
        if (commits != null && commits.view() != null) {
            queued.add(commitsLink.call(new Action.CommitsOp(commits.session(), op)));
        }
    }

    /** Whether the terms screen's keys wait: for an operation's answer, or for its session's tree or graphs. */
    private boolean termsWaiting() {
        return termsLink.waiting() || terms == null || terms.waiting();
    }

    /**
     * What the terms screen does with a key that isn't one of the app's (ADR 0140). While an operation
     * of its session waits for its answer, or the selected row's tree or graphs are fetched, the key
     * waits too; the seek prompt takes its keys at once.
     */
    private Optional<Action> termsKey(KeyEvent key) {
        Terms shown = Objects.requireNonNull(terms);
        if (!shown.prompting() && termsWaiting()) {
            termsLink.hold(key);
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
                if (termsLink.waiting()) {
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
        return Optional.of(termsLink.call(action));
    }

    /** Queues {@code action}, an operation of the terms screen's session, to go before what the app returns. */
    private void queueTermsCall(Action action) {
        queued.add(termsLink.call(action));
    }

    /** What goes to the backend before the action returned last, in order; taken once. */
    public List<Action> takeQueued() {
        List<Action> taken = List.copyOf(queued);
        queued.clear();
        return taken;
    }

    /** The terms screen's session started (ADR 0140): its first view. */
    public void termsStarted(TermsView view) {
        termsLink.started(view).ifPresent(queued::add);
    }

    /** Forgets the operations, held keys and fetches of the terms screen before, as its session went. */
    private void forgetTermsCalls() {
        termsLink.forget();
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
        termsLink.dropHeld();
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
        searchLink.dropHeld();
        return searchCall(op);
    }

    /** Whether the search screen runs a search, an explanation, a highlight, a scan or a check. */
    boolean searching() {
        return search != null && search.busy();
    }

    /** Whether the search screen's keys wait: for an operation's answer, or for its session to start. */
    private boolean searchWaiting() {
        return searchLink.waiting() || search == null || search.waiting();
    }

    /**
     * What the search screen does with a key that isn't one of the app's (ADR 0143). While an
     * operation of its session waits for its answer, the key waits too; the line and the popups take
     * their keys at once.
     */
    private Optional<Action> searchKey(KeyEvent key) {
        Search shown = Objects.requireNonNull(search);
        if (!shown.prompting() && searchWaiting()) {
            searchLink.hold(key);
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
        return Optional.of(searchLink.call(new Action.SearchOp(search.session(), op)));
    }

    /** Queues {@code op}, an operation of the search screen's session, to go before what the app returns. */
    private void queueSearchCall(Search.Op op) {
        if (search != null && search.view() != null) {
            queued.add(searchLink.call(new Action.SearchOp(search.session(), op)));
        }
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

    /** Whether the documents screen's keys wait: for an operation's answer, or for its session to start. */
    private boolean documentsWaiting() {
        return documentsLink.waiting() || documents == null || documents.waiting();
    }

    /**
     * What the documents screen does with a key that isn't one of the app's (ADR 0140). While an
     * operation of its session waits for its answer, the key waits too, also the viewer's, which may
     * step to another document; the lines typed into take their keys at once.
     */
    private Optional<Action> documentsKey(KeyEvent key) {
        Documents shown = Objects.requireNonNull(documents);
        if (!shown.typing() && documentsWaiting()) {
            documentsLink.hold(key);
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
                if (documentsLink.waiting()) {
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
        analysisLink.dropHeld();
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
                termsLink.dropHeld();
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
                commitsLink.dropHeld();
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
        return Optional.of(documentsLink.call(action));
    }

    /** Queues {@code action}, an operation of the documents screen's session, to go before what the app returns. */
    private void queueDocumentsCall(Action action) {
        queued.add(documentsLink.call(action));
    }

    /** Forgets the operations, held keys and fetches of the documents screen before, as its session went. */
    private void forgetDocumentsCalls() {
        documentsLink.forget();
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
                || documentsLink.waiting()
                || documentsLink.fetchingNow();
    }

    /**
     * Whether an export starts or runs, or its window waits for its session; not while its prompt
     * only asks for the file.
     */
    boolean exporting() {
        return exportPrompt != null
                && (exportLink.waiting()
                        || exportLink.fetchingNow()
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
        return Optional.of(exportLink.call(new Action.StartExportWindow(params)));
    }

    /** Forgets the export window, whose session went or goes. */
    private void forgetExport() {
        exportPrompt = null;
        exportLink.forget();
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
        return overviewLink.waiting() || overviewLink.fetchingNow();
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
        return commits != null && (commits.loading() || commitsLink.waiting() || commitsLink.fetchingNow());
    }

    /** Whether the terms screen waits for a fetch. */
    boolean loadingTerms() {
        return terms != null && (terms.loading() || termsLink.waiting() || termsLink.fetchingNow());
    }

    /** Whether the check screen runs a check. */
    boolean checking() {
        return check != null && check.running();
    }

    /**
     * The update check's choice and what it found (ADR 0171); with {@code ask}, the question whether
     * to check at start, if nothing was chosen and a choice can be saved.
     */
    public void updateCheckLoaded(UpdateCheckResult result, boolean ask) {
        updateChoice = result.choice();
        result.newer().ifPresent(found -> update = found);
        if (ask && result.choice() == UpdateCheckChoice.UNSET && result.canSave()) {
            updateQuestion = new UpdateQuestion(words);
        }
    }

    /** The check at start found a newer release (ADR 0171). */
    public void updateFound(UpdateInfo found) {
        update = found;
    }

    /** {@code y} and {@code n} answer the update question and save the answer; Esc asks again next time. */
    private Optional<Action> updateQuestionKey(KeyEvent key) {
        if (key.code() == KeyCode.ESCAPE) {
            updateQuestion = null;
            return Optional.empty();
        }
        if (key.code() != KeyCode.CHAR || key.hasCtrl() || key.hasAlt()) {
            return Optional.empty();
        }
        int letter = Character.toLowerCase(key.codePoint());
        if (letter != 'y' && letter != 'n') {
            return Optional.empty();
        }
        boolean on = letter == 'y';
        updateQuestion = null;
        updateChoice = on ? UpdateCheckChoice.ON : UpdateCheckChoice.OFF;
        return Optional.of(new Action.SetUpdateCheck(on));
    }

    /** Whether the update question shows. */
    public boolean updateQuestionShown() {
        return updateQuestion != null;
    }

    /** The update check in the about window: on or off, and the newer release found. */
    private String updateText() {
        String state = switch (updateChoice) {
            case ON -> words.t("tui-about-update-check-on");
            case OFF -> words.t("tui-about-update-check-off");
            case UNSET -> words.t("tui-about-update-check-unset");
        };
        return update == null
                ? state
                : words.t(
                        "tui-about-update-check-found",
                        Arg.text("state", state),
                        Arg.text("version", update.version()),
                        Arg.text("url", update.url()));
    }

    /**
     * A screen session's view changed (ADR 0140): the view of the screen or window it is of is
     * fetched, unless it has that version or a fetch is under way; a window whose session ended goes.
     * A notification of a session whose screen shows no view yet is kept for its first.
     */
    public Optional<Action> sessionChanged(SessionChanged change) {
        for (ScreenLink<?> link : links) {
            if (link.owns(change.session())) {
                return link.changed(change);
            }
        }
        if (!change.closed()) {
            unclaimed.merge(change.session(), change.version(), Math::max);
        }
        return Optional.empty();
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

    /** {@code action}, an operation of the overview's session: the overview's keys wait for its answer. */
    private Optional<Action> overviewCall(Action action) {
        return Optional.of(overviewLink.call(action));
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
        if (overviewLink.waiting()) {
            overviewLink.hold(key);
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
        return List.copyOf(jumps);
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
        if (updateQuestion != null) {
            return updateQuestionKey(key);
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
        if (logLink.waiting()) {
            logLink.hold(key);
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
            case LogWindow.Op op -> Optional.of(logLink.call(new Action.LogOp(session, op)));
        };
    }

    /** {@code L}: opens the log window over whatever is shown (ADR 0087), whose session starts (ADR 0151). */
    private Optional<Action> openLog() {
        if (logWindow != null) {
            return Optional.empty();
        }
        logWindow = new LogWindow(words);
        return Optional.of(logLink.call(new Action.StartLogWindow()));
    }

    /** The log window went, or its session ended. */
    private void forgetLog() {
        logWindow = null;
        logLink.forget();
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
                commits != null && !commitsLink.waiting()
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
        lines.add(labelLine(words.t("tui-about-update-check"), updateText()));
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
        if (runtimesLink.waiting()) {
            runtimesLink.hold(key);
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
                runtimesLink.forget();
                yield session == 0 ? Optional.empty() : Optional.of(new Action.CloseSession(session));
            }
            case RuntimeWindow.Op op -> Optional.of(runtimesLink.call(new Action.RuntimesOp(session, op)));
        };
    }

    /**
     * What the window of {@code W} does with a key (ADR 0147). While an operation of its session waits
     * for its answer, the key waits too, Esc included.
     */
    private Optional<Action> convertWindowKey(KeyEvent key) {
        if (convertLink.waiting()) {
            convertLink.hold(key);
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
                convertLink.forget();
                yield Optional.of(new Action.CloseSession(session));
            }
            case ConvertWindow.Input.Open open -> {
                // As o would: the open prompt shows the copy being opened, and its error if it fails. The
                // open ends the window's session.
                convertWindow = null;
                convertLink.forget();
                yield Optional.of(openPath(open.path(), OpenMode.READER));
            }
            case ConvertWindow.Op op -> Optional.of(convertLink.call(new Action.ConvertOp(session, op)));
        };
    }

    /** Whether the window of {@code W} waits for the backend. */
    public boolean converting() {
        return convertWindow != null && (convertLink.waiting() || convertLink.fetchingNow() || convertWindow.busy());
    }

    /** Opens the window of {@code W}, whose session first asks for the runtimes that can write a copy (ADR 0134, ADR 0147). */
    private Optional<Action> openConvert() {
        if (opened == null) {
            return Optional.empty();
        }
        convertWindow = new ConvertWindow(words, home);
        return Optional.of(convertLink.call(new Action.StartConvertWindow()));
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
        if (openLink.waiting()) {
            openLink.hold(key);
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
                yield Optional.of(openLink.call(new Action.OpenOp(session, open)));
            }
            case PathPrompt.Op op -> Optional.of(openLink.call(new Action.OpenOp(session, op)));
        };
    }

    /** Forgets the open window, whose session went or goes. */
    private void forgetOpen() {
        prompt = null;
        openLink.forget();
        openOnStart = null;
        startingScreens = false;
    }

    /**
     * The open window's session started: its first view, then the open of the path asked for at
     * once, if any; if the window went meanwhile, the close of the session.
     */
    public Optional<Action> openStarted(OpenView view) {
        String path = openOnStart;
        PathPrompt window = prompt;
        if (path == null || window == null) {
            return openLink.startAnswered(view);
        }
        openOnStart = null;
        openLink.answered();
        openLink.claim(view.session());
        window.show(view);
        return Optional.of(openLink.call(new Action.OpenOp(view.session(), new PathPrompt.Op.Open(path))));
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
        if (openLink.waiting()) {
            return Optional.empty();
        }
        return openLink.replay();
    }

    /** What the export prompt does with a key: while an operation of its session waits, the key waits too. */
    private Optional<Action> exportPromptKey(KeyEvent key) {
        if (exportLink.waiting()) {
            exportLink.hold(key);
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
            case ExportPrompt.Op op -> Optional.of(exportLink.call(new Action.ExportOp(session, op)));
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
        if (overviewLink.waiting()) {
            overviewLink.hold(KeyEvent.ofKey(KeyCode.ESCAPE));
            return Optional.empty();
        }
        if (screen == Screen.CHECK && checkLink.waiting()) {
            checkLink.hold(KeyEvent.ofKey(KeyCode.ESCAPE));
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
            case 'U' -> {
                // Only on the start screen, as T: turns the update check at start on or off (ADR 0171).
                if (opened != null || screen == Screen.ANALYSIS) {
                    return screenKey(key);
                }
                boolean on = updateChoice != UpdateCheckChoice.ON;
                updateChoice = on ? UpdateCheckChoice.ON : UpdateCheckChoice.OFF;
                notice = new Notice.UpdateCheckChanged(on);
                return Optional.of(new Action.SetUpdateCheck(on));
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
        return Optional.of(openLink.call(new Action.StartOpenWindow(null, null)));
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
            termsLink.dropHeld();
        }
        if (screen == Screen.DOCUMENTS && to != Screen.DOCUMENTS) {
            documentsLink.dropHeld();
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
            termsLink.dropHeld();
            queueTermsCall(new Action.RestoreTerms(terms.session(), termsMark));
        }
        Commits.Mark commitsMark = to.commits();
        if (commits != null && commits.view() != null && commitsMark != null) {
            commitsLink.dropHeld();
            queueCommitsCall(commits.restore(commitsMark));
        }
        Long searchMark = to.search();
        if (search != null && search.view() != null && searchMark != null) {
            search.closePrompt();
            searchLink.dropHeld();
            queueSearchCall(new Search.Op.Restore(searchMark));
        }
        Long documentsMark = to.documents();
        if (documents != null && documents.view() != null && documentsMark != null) {
            documentsLink.dropHeld();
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
        if (updateQuestion != null) {
            updateQuestion.render(frame, body);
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
        if (update != null) {
            lines.add(Line.styled(
                    words.t("tui-update-found", Arg.text("version", update.version()), Arg.text("url", update.url())),
                    Palette.current().secondary()));
        }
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
            return withUpdate(Line.from(exporting.get()));
        }
        return withUpdate(opened != null ? marker(opened) : null);
    }

    /** {@code line} with the newer release found at its end, quietly (ADR 0171). */
    private @Nullable Line withUpdate(@Nullable Line line) {
        if (update == null) {
            return line;
        }
        Span marker = Span.styled(
                words.t("tui-update-marker", Arg.text("version", update.version())),
                Palette.current().secondary());
        if (line == null) {
            return Line.from(marker);
        }
        List<Span> spans = new ArrayList<>(line.spans());
        spans.add(Span.raw("  "));
        spans.add(marker);
        return Line.from(spans);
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
