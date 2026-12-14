package io.github.mfuerstenau.leia.tui.app;

import static io.github.mfuerstenau.leia.client.documents.TestFilters.built;
import static io.github.mfuerstenau.leia.client.documents.TestFilters.filterParams;
import static io.github.mfuerstenau.leia.tui.TestScreens.ctrl;
import static io.github.mfuerstenau.leia.tui.TestScreens.key;
import static org.assertj.core.api.Assertions.assertThat;

import dev.tamboui.tui.event.KeyCode;
import dev.tamboui.tui.event.KeyEvent;
import dev.tamboui.tui.event.KeyModifiers;
import io.github.mfuerstenau.leia.client.i18n.Messages;
import io.github.mfuerstenau.leia.client.log.LogBuffer;
import io.github.mfuerstenau.leia.client.log.LogSession;
import io.github.mfuerstenau.leia.client.platform.DefaultJars;
import io.github.mfuerstenau.leia.client.platform.RuntimesDirs;
import io.github.mfuerstenau.leia.client.query.AnalyzerSettings;
import io.github.mfuerstenau.leia.protocol.ErrorCode;
import io.github.mfuerstenau.leia.protocol.Methods;
import io.github.mfuerstenau.leia.protocol.RpcException;
import io.github.mfuerstenau.leia.protocol.analysis.AnalyzeParams;
import io.github.mfuerstenau.leia.protocol.analysis.AnalyzeResult;
import io.github.mfuerstenau.leia.protocol.app.convert.ConvertView;
import io.github.mfuerstenau.leia.protocol.app.convert.ConvertWindowState;
import io.github.mfuerstenau.leia.protocol.app.overview.OverviewView;
import io.github.mfuerstenau.leia.protocol.app.runtimes.RuntimesLine;
import io.github.mfuerstenau.leia.protocol.app.runtimes.RuntimesLineTone;
import io.github.mfuerstenau.leia.protocol.app.runtimes.RuntimesTotal;
import io.github.mfuerstenau.leia.protocol.app.runtimes.RuntimesView;
import io.github.mfuerstenau.leia.protocol.app.runtimes.RuntimesWindowState;
import io.github.mfuerstenau.leia.protocol.app.session.SessionChanged;
import io.github.mfuerstenau.leia.protocol.check.CheckTarget;
import io.github.mfuerstenau.leia.protocol.check.CheckTargetIndex;
import io.github.mfuerstenau.leia.protocol.check.CheckTargetSegment;
import io.github.mfuerstenau.leia.protocol.check.GetCheckIndexResult;
import io.github.mfuerstenau.leia.protocol.check.GetCheckTargetsResult;
import io.github.mfuerstenau.leia.protocol.check.StartCheckIndexParams;
import io.github.mfuerstenau.leia.protocol.commits.Commit;
import io.github.mfuerstenau.leia.protocol.commits.GetCommitParams;
import io.github.mfuerstenau.leia.protocol.commits.GetCommitResult;
import io.github.mfuerstenau.leia.protocol.commits.GetCommitsResult;
import io.github.mfuerstenau.leia.protocol.commits.Segment;
import io.github.mfuerstenau.leia.protocol.convert.ConvertNorms;
import io.github.mfuerstenau.leia.protocol.convert.ConvertPlan;
import io.github.mfuerstenau.leia.protocol.convert.ConvertResult;
import io.github.mfuerstenau.leia.protocol.convert.ConvertSegments;
import io.github.mfuerstenau.leia.protocol.convert.ConvertTarget;
import io.github.mfuerstenau.leia.protocol.document.BytesValue;
import io.github.mfuerstenau.leia.protocol.document.DocValues;
import io.github.mfuerstenau.leia.protocol.document.DocumentField;
import io.github.mfuerstenau.leia.protocol.document.GetDocumentResult;
import io.github.mfuerstenau.leia.protocol.document.GetReconstructResult;
import io.github.mfuerstenau.leia.protocol.document.ReconstructResult;
import io.github.mfuerstenau.leia.protocol.document.ReconstructSource;
import io.github.mfuerstenau.leia.protocol.document.ReconstructedField;
import io.github.mfuerstenau.leia.protocol.document.StartReconstructParams;
import io.github.mfuerstenau.leia.protocol.document.StoredField;
import io.github.mfuerstenau.leia.protocol.document.StoredFields;
import io.github.mfuerstenau.leia.protocol.document.StoredType;
import io.github.mfuerstenau.leia.protocol.document.StoredValue;
import io.github.mfuerstenau.leia.protocol.document.TermVectorTerm;
import io.github.mfuerstenau.leia.protocol.filter.FilterMatch;
import io.github.mfuerstenau.leia.protocol.filter.ReleaseFilterParams;
import io.github.mfuerstenau.leia.protocol.filter.StartFilterParams;
import io.github.mfuerstenau.leia.protocol.filter.StepFilterParams;
import io.github.mfuerstenau.leia.protocol.filter.StepFilterResult;
import io.github.mfuerstenau.leia.protocol.index.CloseIndexResult;
import io.github.mfuerstenau.leia.protocol.index.DirectoryImpl;
import io.github.mfuerstenau.leia.protocol.index.DocValuesType;
import io.github.mfuerstenau.leia.protocol.index.Feature;
import io.github.mfuerstenau.leia.protocol.index.GetIndexStatsResult;
import io.github.mfuerstenau.leia.protocol.index.IndexCommitStats;
import io.github.mfuerstenau.leia.protocol.index.IndexEntry;
import io.github.mfuerstenau.leia.protocol.index.IndexField;
import io.github.mfuerstenau.leia.protocol.index.IndexOptions;
import io.github.mfuerstenau.leia.protocol.index.OpenIndexParams;
import io.github.mfuerstenau.leia.protocol.index.OpenIndexResult;
import io.github.mfuerstenau.leia.protocol.index.OpenMode;
import io.github.mfuerstenau.leia.protocol.index.ReaderInfo;
import io.github.mfuerstenau.leia.protocol.index.ReaderSegment;
import io.github.mfuerstenau.leia.protocol.index.ReopenIndexResult;
import io.github.mfuerstenau.leia.protocol.index.SkippedIndex;
import io.github.mfuerstenau.leia.protocol.index.TermStats;
import io.github.mfuerstenau.leia.protocol.index.VectorEncoding;
import io.github.mfuerstenau.leia.protocol.index.VectorSimilarity;
import io.github.mfuerstenau.leia.protocol.jars.AddJarsResult;
import io.github.mfuerstenau.leia.protocol.jars.GetRuntimesResult;
import io.github.mfuerstenau.leia.protocol.jars.JarComponents;
import io.github.mfuerstenau.leia.protocol.jars.RuntimeFolder;
import io.github.mfuerstenau.leia.protocol.jars.RuntimeState;
import io.github.mfuerstenau.leia.protocol.jars.ServerRuntimeInfo;
import io.github.mfuerstenau.leia.protocol.job.JobParams;
import io.github.mfuerstenau.leia.protocol.job.JobStarted;
import io.github.mfuerstenau.leia.protocol.points.GetPointTreeResult;
import io.github.mfuerstenau.leia.protocol.points.PointSegment;
import io.github.mfuerstenau.leia.protocol.points.PointValue;
import io.github.mfuerstenau.leia.protocol.search.ClassicQuery;
import io.github.mfuerstenau.leia.protocol.search.DocValuesQuery;
import io.github.mfuerstenau.leia.protocol.search.DocumentHighlight;
import io.github.mfuerstenau.leia.protocol.search.Explanation;
import io.github.mfuerstenau.leia.protocol.search.FieldMatches;
import io.github.mfuerstenau.leia.protocol.search.GetExplainResult;
import io.github.mfuerstenau.leia.protocol.search.GetHighlightResult;
import io.github.mfuerstenau.leia.protocol.search.GetQueryTermsResult;
import io.github.mfuerstenau.leia.protocol.search.GetSearchResult;
import io.github.mfuerstenau.leia.protocol.search.GetStoredScanParams;
import io.github.mfuerstenau.leia.protocol.search.GetStoredScanResult;
import io.github.mfuerstenau.leia.protocol.search.Hit;
import io.github.mfuerstenau.leia.protocol.search.MatchSpan;
import io.github.mfuerstenau.leia.protocol.search.MoreLikeThisQuery;
import io.github.mfuerstenau.leia.protocol.search.OffsetSource;
import io.github.mfuerstenau.leia.protocol.search.QueryLeaf;
import io.github.mfuerstenau.leia.protocol.search.QueryLeafKind;
import io.github.mfuerstenau.leia.protocol.search.SearchResults;
import io.github.mfuerstenau.leia.protocol.search.Snippet;
import io.github.mfuerstenau.leia.protocol.search.StartExplainParams;
import io.github.mfuerstenau.leia.protocol.search.StartHighlightParams;
import io.github.mfuerstenau.leia.protocol.search.StartSearchParams;
import io.github.mfuerstenau.leia.protocol.search.StartStoredScanParams;
import io.github.mfuerstenau.leia.protocol.search.StoredScanHit;
import io.github.mfuerstenau.leia.protocol.search.TermQuery;
import io.github.mfuerstenau.leia.protocol.search.TotalHitsRelation;
import io.github.mfuerstenau.leia.protocol.search.ValueHighlight;
import io.github.mfuerstenau.leia.protocol.terms.ExportTermsResult;
import io.github.mfuerstenau.leia.protocol.terms.FieldTerms;
import io.github.mfuerstenau.leia.protocol.terms.GetExportTermsResult;
import io.github.mfuerstenau.leia.protocol.terms.GetPositionsParams;
import io.github.mfuerstenau.leia.protocol.terms.GetPostingsParams;
import io.github.mfuerstenau.leia.protocol.terms.GetPostingsResult;
import io.github.mfuerstenau.leia.protocol.terms.GetTermDocFreqsResult;
import io.github.mfuerstenau.leia.protocol.terms.GetTermsParams;
import io.github.mfuerstenau.leia.protocol.terms.Posting;
import io.github.mfuerstenau.leia.protocol.terms.PostingsFilter;
import io.github.mfuerstenau.leia.protocol.terms.StartExportTermsParams;
import io.github.mfuerstenau.leia.protocol.terms.StartFieldTermScanParams;
import io.github.mfuerstenau.leia.protocol.terms.TermDelimiter;
import io.github.mfuerstenau.leia.protocol.terms.TermDocFreq;
import io.github.mfuerstenau.leia.protocol.terms.TermExportFormat;
import io.github.mfuerstenau.leia.protocol.terms.TopTerm;
import io.github.mfuerstenau.leia.protocol.version.JavaRuntime;
import io.github.mfuerstenau.leia.protocol.version.VersionResult;
import io.github.mfuerstenau.leia.tui.TestScreens;
import io.github.mfuerstenau.leia.tui.convert.ConvertWindow;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Arrays;
import java.util.EnumSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.OptionalInt;
import java.util.OptionalLong;
import java.util.Set;
import java.util.logging.Level;
import java.util.logging.LogRecord;
import org.jspecify.annotations.Nullable;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

/** The shell of {@code app.rs}: its tests, ported, and what the asynchronous calls add. */
class AppTest {

    private static final VersionResult VERSION =
            new VersionResult("leia-server", "1", "abc", "t", new JavaRuntime("25", "v", "/h"));

    private static App app() {
        return app(null);
    }

    private static App app(@Nullable Path home) {
        return new App(VERSION, home);
    }

    private static IndexCommitStats index(String path, int docBase, int maxDoc, String segmentsFile) {
        return new IndexCommitStats(
                path,
                docBase,
                segmentsFile,
                1,
                1,
                maxDoc == 0 ? 0 : 1,
                maxDoc,
                maxDoc,
                10,
                "10.5.2",
                Optional.empty(),
                Map.of(),
                maxDoc == 0 ? List.of() : List.of(new ReaderSegment("_0", docBase, maxDoc, maxDoc)));
    }

    private static GetIndexStatsResult stats(String path) {
        return new GetIndexStatsResult(
                path, "MMapDirectory", 0, 0, 0, List.of(index(path, 0, 0, "segments_1")), List.of());
    }

    private static IndexField field(String name, int number) {
        return field(name, number, true);
    }

    private static IndexField field(String name, int number, boolean indexed) {
        return new IndexField(
                name,
                number,
                indexed ? IndexOptions.DOCS : IndexOptions.NONE,
                false,
                false,
                false,
                DocValuesType.NONE,
                0,
                0,
                0,
                Optional.empty(),
                Optional.empty(),
                indexed ? Optional.of(new TermStats(1, 1, 1)) : Optional.empty());
    }

    private static GetIndexStatsResult withFields(GetIndexStatsResult stats, IndexField... fields) {
        return new GetIndexStatsResult(
                stats.path(),
                stats.directoryImpl(),
                stats.segmentCount(),
                stats.numDocs(),
                stats.maxDoc(),
                stats.indexes(),
                List.of(fields));
    }

    /** An index with the fields {@code id} and {@code body}, and {@code rank} without postings. */
    private static App appWithFields() {
        App app = app();
        app.opened(
                withFields(stats("/data/idx"), field("id", 0), field("body", 1), field("rank", 2, false)), List.of());
        return app;
    }

    /** The path that the open window's session asked the server to open last. */
    private static String openedPath(ClientPlay play) {
        return ((OpenIndexParams) play.server.last(Methods.OPEN_INDEX).params()).path();
    }

    /** The server fails the open asked for last with {@code code} and {@code message}, and the app learns of it. */
    private static void openFails(ClientPlay play, ErrorCode code, String message) {
        play.server.last(Methods.OPEN_INDEX).fail(new RpcException(code, message));
        play.perform(Optional.empty());
    }

    private static void typed(App app, String text) {
        text.codePoints()
                .forEach(c -> assertThat(app.handleKey(KeyEvent.ofChar(c))).isEmpty());
    }

    private static String render(App app) {
        return TestScreens.render(app::render, 100, 20);
    }

    @Test
    void theTabsLoseTheirPaddingInsteadOfBeingCutOffOnAnEightyColumnTerminal() {
        App app = appWithFields();

        String tabs =
                TestScreens.render(app::render, 80, 24).lines().findFirst().orElseThrow();

        // With a space on both sides of each title the line is 82 columns wide.
        assertThat(tabs).contains("1 Overview│2 Documents│3 Terms│4 Commits│5 Search│6 Analysis│7 Check");
    }

    @Test
    void theNextPromptStartsFromAPathThatFailedToOpen() {
        ClientPlay play = new ClientPlay(app());
        App app = play.app;
        play.key(key('o'));
        typed(app, "/data/es");
        play.key(key(KeyCode.ENTER));
        openFails(play, ErrorCode.MISSING_CODEC, "Missing codec");
        play.key(key(KeyCode.ESCAPE));

        play.key(key('o'));
        assertThat(render(app)).contains("/data/es");
        // Only once, and not after a prompt that was closed without a failure.
        play.key(key(KeyCode.ESCAPE));
        play.key(key('o'));
        assertThat(render(app)).doesNotContain("/data/es");
    }

    @Test
    void theOpenWindowStartsTheScreensOfWhatItOpened() {
        ClientPlay play = new ClientPlay(app());
        App app = play.app;
        play.key(key('o'));
        typed(app, "/data/idx");
        play.key(key(KeyCode.ENTER));
        assertThat(app.busy()).isTrue();
        assertThat(render(app)).contains("Opening…");
        long session = play.openSession().id();
        OpenIndexResult result = new OpenIndexResult(
                "/data/idx",
                OpenMode.READER,
                OptionalInt.of(0),
                OptionalInt.of(0),
                List.of(new IndexEntry("/data/idx", Optional.empty())),
                List.of(),
                Feature.all(),
                "10.5.2",
                Optional.empty());

        play.server.last(Methods.OPEN_INDEX).complete(result);
        play.server.last(Methods.GET_INDEX_STATS).complete(stats("/data/idx"));
        Optional<Action> next = play.perform(Optional.empty());

        assertThat(next).hasValue(new Action.StartScreens(session, result));
        assertThat(app.busy()).as("until the screens are shown").isTrue();
        assertThat(play.history().paths()).containsExactly("/data/idx");
        play.open(stats("/data/idx"));
        assertThat(app.busy()).isFalse();
        assertThat(render(app)).doesNotContain("Open index").contains("Path       /data/idx");
    }

    @Test
    void statisticsThatFailCloseTheIndexTheOpenReplaced() {
        ClientPlay play = new ClientPlay(app());
        App app = play.app;
        play.open(stats("/data/first"));
        play.key(key('o'));
        typed(app, "x");
        play.key(key(KeyCode.ENTER));
        play.server
                .last(Methods.OPEN_INDEX)
                .complete(new OpenIndexResult(
                        "/data/firstx",
                        OpenMode.READER,
                        OptionalInt.of(0),
                        OptionalInt.of(0),
                        List.of(),
                        List.of(),
                        Feature.all(),
                        "10.5.2",
                        Optional.empty()));

        play.server.last(Methods.GET_INDEX_STATS).fail(new RpcException(ErrorCode.MISSING_CODEC, "no codec Foo"));
        play.server.last(Methods.CLOSE_INDEX).complete(new CloseIndexResult(Optional.of("/data/firstx")));
        play.perform(Optional.empty());

        assertThat(app.hasIndex()).isFalse();
        assertThat(app.busy()).isFalse();
        assertThat(render(app)).contains("cannot read the index statistics: no codec Foo", "Add a jar");
    }

    @Test
    void theAnalysisScreenNeedsNoIndex() {
        ClientPlay play = new ClientPlay(app());
        App app = play.app;
        assertThat(render(app)).contains("6 analysis");
        play.startAnalysis();

        assertThat(play.key(key('6'))).isEmpty();
        play.server.last(Methods.GET_ANALYSIS_COMPONENTS).fail(new RpcException(ErrorCode.INTERNAL_ERROR, "down"));
        play.deliver();
        String screen = render(app);
        assertThat(screen)
                .contains(
                        "6 Analysis",
                        "standard analyzer",
                        "/ text",
                        "q quit   o open",
                        "Cannot list the components: down");
        // The other screens need an index.
        assertThat(play.key(key('5'))).isEmpty();
        assertThat(render(app)).contains("standard analyzer");

        // e builds a custom analyzer, which the backend tries first.
        assertThat(play.key(key('e'))).isEmpty();
        assertThat(play.key(key(KeyCode.LEFT))).isEmpty();
        assertThat(play.key(key(KeyCode.ENTER))).isEmpty();
        AnalyzeParams params = (AnalyzeParams) play.server.last(Methods.ANALYZE).params();
        assertThat(params.analyzer().custom()).isPresent();
        assertThat(render(app)).as("until the backend took it").doesNotContain("standard › lowercase");
        play.answered(Methods.ANALYZE, new AnalyzeResult(List.of(), List.of()));
        assertThat(render(app)).contains("standard › lowercase");

        // An index opened now keeps the analysis screen shown, with its analyzer.
        play.open(stats("/data/idx"));
        assertThat(render(app)).contains("6 Analysis", "standard › lowercase").doesNotContain("q quit");
    }

    @Test
    void analyzesAStoredValueOnTheAnalysisScreen() {
        ClientPlay play = playWithDocuments();
        App app = play.app;
        play.startAnalysis();
        play.key(key('2'));
        assertThat(wide(app)).contains("g go to");

        // For the value's field, which the index indexes.
        assertThat(play.goTo('a')).isEmpty();
        assertThat(play.server.last(Methods.ANALYZE).params())
                .isEqualTo(new AnalyzeParams(AnalyzerSettings.standardAnalyzer(), "doc-0", Optional.of("id")));
        play.answered(Methods.ANALYZE, new AnalyzeResult(List.of(), List.of()));
        String screen = render(app);
        assertThat(screen).contains("6 Analysis", "Text · doc 0 · id");

        // So does the viewer, for the value it shows.
        assertThat(play.key(key('2'))).isEmpty();
        assertThat(play.key(key('v'))).isEmpty();
        assertThat(wide(app)).contains("g go to");
        assertThat(play.goTo('a')).isEmpty();
        assertThat(play.server.calls(Methods.ANALYZE)).hasSize(2);
        assertThat(app.handleKey(key('c'))).hasValue(new Action.Close());
        app.closed();
        assertThat(app.hasIndex()).isFalse();
    }

    /**
     * The search screen of an index of three documents with {@code id} and {@code body}, over the
     * client's sessions, after {@code query} was submitted and its job started, whose first poll is
     * under way.
     */
    private ClientPlay playSearching(String query) {
        ClientPlay play = new ClientPlay(app());
        play.open(withDocs(stats("/data/idx"), 3, field("id", 0), field("body", 1)));
        App app = play.app;
        assertThat(play.key(key('5'))).isEmpty();
        play.key(key('/'));
        typed(app, query);
        assertThat(play.key(key(KeyCode.ENTER))).isEmpty();
        assertThat(lastSearch(play).query().classic().orElseThrow().expression())
                .isEqualTo(query);
        assertThat(play.cancelled()).isEmpty();
        searchJob = play.jobStarted(Methods.START_SEARCH);
        return play;
    }

    /** The job of the search that {@link #playSearching} started. */
    private long searchJob;

    /** The search that the search screen's session started last. */
    private static StartSearchParams lastSearch(ClientPlay play) {
        return (StartSearchParams) play.server.last(Methods.START_SEARCH).params();
    }

    private static GetSearchResult page(int... docIds) {
        return new GetSearchResult(
                3,
                Optional.of(new SearchResults(
                        "body:q",
                        "body:q",
                        docIds.length,
                        TotalHitsRelation.EQUAL_TO,
                        Arrays.stream(docIds)
                                .mapToObj(docId -> new Hit(docId, 1f, List.of(), List.of(), List.of()))
                                .toList(),
                        1,
                        Optional.empty())));
    }

    @Test
    void theQueryLineTakesEveryKey() {
        // q and 1 are typed, not handled as quit and screen keys.
        ClientPlay play = playSearching("q1");

        assertThat(render(play.app)).contains("5 Search", "│q1", "Esc cancel");
        assertThat(play.server.pending(Methods.GET_SEARCH))
                .singleElement()
                .satisfies(poll -> assertThat(poll.params()).isEqualTo(new JobParams(searchJob)));
    }

    @Test
    void escStopsTheSearchJobsBeforeItQuits() {
        ClientPlay play = playSearching("q");
        App app = play.app;
        play.answered(Methods.GET_SEARCH, page(2));
        assertThat(play.key(key('x'))).isEmpty();
        assertThat(((StartExplainParams) play.server.last(Methods.START_EXPLAIN).params()).docId())
                .isEqualTo(2);
        long explain = play.jobStarted(Methods.START_EXPLAIN);

        assertThat(play.key(key(KeyCode.ESCAPE))).isEmpty();
        assertThat(play.cancelled()).containsExactly(explain);
        assertThat(render(app)).contains("Cancelled.");
        assertThat(play.key(key(KeyCode.ESCAPE))).hasValue(new Action.Quit());
    }

    @Test
    void aSearchJobThatStartsAfterEscIsCancelled() {
        ClientPlay play = new ClientPlay(app());
        play.open(withDocs(stats("/data/idx"), 3, field("id", 0)));
        App app = play.app;
        play.key(key('5'));
        play.key(key('/'));
        typed(app, "q");
        assertThat(play.key(key(KeyCode.ENTER))).isEmpty();

        // Esc before the job has started: nothing to cancel yet, but nothing quits either.
        assertThat(play.key(key(KeyCode.ESCAPE))).isEmpty();
        long job = play.jobStarted(Methods.START_SEARCH);
        assertThat(play.cancelled()).containsExactly(job);
        assertThat(play.server.pending(Methods.GET_SEARCH)).isEmpty();
    }

    @Test
    void enterOnAHitOpensItsDocumentAndTheBracketsStepThroughTheHits() {
        ClientPlay play = playSearching("q");
        App app = play.app;
        assertThat(play.answered(Methods.GET_SEARCH, page(2, 0))).isEmpty();

        assertThat(play.key(key(KeyCode.ENTER))).isEmpty();
        assertThat(highlighted(play)).containsExactly(2);
        assertThat(play.lastFetched()).isEqualTo(2);
        assertThat(wide(app)).contains("2 Documents", "[ ] hits").doesNotContain("[ ] term docs");

        assertThat(play.key(key(']'))).isEmpty();
        assertThat(play.lastFetched()).isZero();
        assertThat(play.key(key(']'))).isEmpty();
        assertThat(play.lastFetched()).isZero();
        assertThat(play.key(key('['))).isEmpty();
        assertThat(highlighted(play)).containsExactly(2, 0, 2);
        assertThat(play.cancelled()).isEmpty();
    }

    @Test
    void aHitOpenedFromASearchMarksItsMatches() {
        ClientPlay play = playSearching("q");
        App app = play.app;
        play.answered(Methods.GET_SEARCH, page(2, 0));

        play.key(key(KeyCode.ENTER));
        StartHighlightParams matches =
                (StartHighlightParams) play.server.last(Methods.START_HIGHLIGHT).params();
        assertThat(matches.docId()).isEqualTo(2);
        assertThat(matches.field()).isEmpty();
        play.jobStarted(Methods.START_HIGHLIGHT);
        assertThat(wide(app)).contains("Fields (1, finding matches…, / seeks)");

        play.answered(
                Methods.GET_HIGHLIGHT,
                new GetHighlightResult(Optional.of(new DocumentHighlight(List.of(new FieldMatches(
                        "id",
                        OffsetSource.ANALYSIS,
                        List.of(new ValueHighlight(0, 1, List.of(new MatchSpan(4, 5)))),
                        false))))));
        assertThat(TestScreens.render(app::render, 140, 24))
                .contains("Fields (1, matches in 1, / seeks)", "Matches     1 in 1 value, offsets from analysis");

        // The next hit's matches still run when → steps on to a document that isn't a hit: they
        // stay for when it comes back, but a new hit cancels their job.
        play.key(key(']'));
        long next = play.jobStarted(Methods.START_HIGHLIGHT);
        assertThat(play.key(key(KeyCode.RIGHT))).isEmpty();
        assertThat(play.lastFetched()).isEqualTo(1);
        assertThat(wide(app)).doesNotContain("matches");
        play.key(key('['));
        assertThat(play.cancelled()).containsExactly(next);
    }

    /** The documents whose matches the documents screen's session started finding, in order. */
    private static List<Integer> highlighted(ClientPlay play) {
        return play.server.calls(Methods.START_HIGHLIGHT).stream()
                .map(call -> ((StartHighlightParams) call.params()).docId())
                .toList();
    }

    @Test
    void bBrowsesTheDocumentsThroughTheQuery() {
        ClientPlay play = playSearching("q");
        App app = play.app;
        play.answered(Methods.GET_SEARCH, page(2, 0));

        assertThat(play.key(key('b'))).isEmpty();
        StartFilterParams params =
                (StartFilterParams) play.server.last(Methods.START_FILTER).params();
        assertThat(params.includeDeleted()).isFalse();
        assertThat(render(app)).contains("2 Documents");
    }

    @Test
    void aRegexScanIsPolledFromItsLastHitAndOpensAValue() {
        ClientPlay play = new ClientPlay(app());
        play.open(withDocs(stats("/data/idx"), 3, field("id", 0), field("body", 1)));
        App app = play.app;
        play.key(key('5'));
        for (int i = 0; i < 7; i++) {
            assertThat(play.key(key('m'))).isEmpty();
        }
        play.key(key('/'));
        typed(app, "q+");
        assertThat(play.key(key(KeyCode.ENTER))).isEmpty();
        StartStoredScanParams scan = (StartStoredScanParams)
                play.server.last(Methods.START_STORED_SCAN).params();
        assertThat(scan.pattern()).isEqualTo("q+");
        assertThat(play.cancelled()).isEmpty();
        long job = play.jobStarted(Methods.START_STORED_SCAN);
        assertThat(play.server.last(Methods.GET_STORED_SCAN).params()).isEqualTo(new GetStoredScanParams(job, 0));

        StoredScanHit hit =
                new StoredScanHit(2, false, "body", 0, 2, 1, List.of(new MatchSpan(0, 2)), new Snippet(0, "qq"));
        play.answered(Methods.GET_STORED_SCAN, new GetStoredScanResult(1, 1, 1, List.of(hit), Optional.empty()));
        play.scheduler.advance(10);
        assertThat(play.server.last(Methods.GET_STORED_SCAN).params()).isEqualTo(new GetStoredScanParams(job, 1));
        assertThat(play.key(key(KeyCode.ESCAPE))).isEmpty();
        assertThat(play.cancelled()).containsExactly(job);

        assertThat(play.key(key('v'))).isEmpty();
        assertThat(play.lastFetched()).isEqualTo(2);
        assertThat(render(app)).contains("2 Documents");
    }

    @Test
    void reopeningKeepsTheQueryOfTheSearchScreenWithoutRunningIt() {
        ClientPlay play = playSearching("red");
        App app = play.app;
        app.handleKey(key('R'));

        // id would be the default field of a new search screen, as it is the first with postings.
        play.reopen(withDocs(stats("/data/idx"), 3, field("title", 0), field("id", 1)), Feature.all());

        assertThat(play.server.calls(Methods.START_SEARCH)).hasSize(1);
        play.key(key('/'));
        assertThat(play.key(key(KeyCode.ENTER))).isEmpty();
        ClassicQuery classic = lastSearch(play).query().classic().orElseThrow();
        assertThat(classic.expression()).isEqualTo("red");
        assertThat(classic.defaultField()).isEqualTo("id");
    }

    @Test
    void goToSimilarSearchesForDocumentsLikeTheDocument() {
        ClientPlay play = new ClientPlay(app());
        play.open(withDocs(stats("/data/idx"), 3, field("id", 0), field("body", 1)));
        App app = play.app;
        assertThat(play.key(key('2'))).isEmpty();

        assertThat(play.goTo('m')).isEmpty();
        assertThat(play.cancelled()).isEmpty();
        MoreLikeThisQuery like = lastSearch(play).query().moreLikeThis().orElseThrow();
        assertThat(like.docId()).hasValue(0);
        // No field has positions: the first indexed one.
        assertThat(like.fields()).containsExactly("id");
        assertThat(render(app)).contains("More like this document · field id");
    }

    @Test
    void goToExplainExplainsTheDocumentForTheSearchShown() {
        ClientPlay play = playSearching("q");
        App app = play.app;
        play.answered(Methods.GET_SEARCH, page(2));
        assertThat(play.key(key('2'))).isEmpty();

        assertThat(play.goTo('x')).isEmpty();

        StartExplainParams explain =
                (StartExplainParams) play.server.last(Methods.START_EXPLAIN).params();
        assertThat(explain.docId()).isZero();
        assertThat(explain.query()).isEqualTo(lastSearch(play).query());
        assertThat(render(app)).contains("Explanation of doc 0");
    }

    /** {@code g t} and {@code g d} go where the hints why an explained document doesn't match lead (ADR 0162). */
    @Test
    void goToFollowsTheHintsWhyADocumentDoesntMatch() {
        ClientPlay play = playSearching("q");
        App app = play.app;
        play.answered(Methods.GET_SEARCH, page(2));
        play.key(key('x'));
        play.jobStarted(Methods.START_EXPLAIN);
        play.answered(
                Methods.GET_EXPLAIN,
                new GetExplainResult(Optional.of(new Explanation(false, "0.0", "no matching term", List.of()))));
        play.answered(
                Methods.GET_QUERY_TERMS,
                new GetQueryTermsResult(List.of(
                        new QueryLeaf("body", QueryLeafKind.TERM, List.of("q"), "body:q", true),
                        new QueryLeaf("body", QueryLeafKind.TERM, List.of("r"), "body:r", true),
                        new QueryLeaf("id", QueryLeafKind.TERM, List.of("x"), "id:x", true))));
        // A lookup per field, each answered with every term, whichever comes first.
        GetTermDocFreqsResult docFreqs = new GetTermDocFreqsResult(
                List.of(new TermDocFreq("q", 0), new TermDocFreq("r", 0), new TermDocFreq("x", 3)));
        play.answered(Methods.GET_TERM_DOC_FREQS, docFreqs);
        play.answered(Methods.GET_TERM_DOC_FREQS, docFreqs);
        assertThat(play.server.last(Methods.START_RECONSTRUCT).params())
                .as("body too, for the terms like q the document holds (ADR 0163)")
                .isEqualTo(new StartReconstructParams(2, Optional.of(List.of("body", "id"))));
        play.jobStarted(Methods.START_RECONSTRUCT);
        play.answered(
                Methods.GET_RECONSTRUCT,
                new GetReconstructResult(
                        0,
                        OptionalLong.of(0),
                        Optional.of(new ReconstructResult(
                                List.of(new ReconstructedField(
                                        "id", IndexOptions.DOCS, ReconstructSource.POSTINGS, List.of(), List.of())),
                                1))));
        assertThat(wide(app))
                .contains("No document has q in body", "No document has r in body", "The document has no terms in id.");

        play.goTo('t');

        // The terms before q show too (ADR 0164).
        assertThat(play.server.last(Methods.GET_TERMS).params())
                .isEqualTo(
                        new GetTermsParams("body", Optional.of(new BytesValue("q", false)), 100, OptionalInt.of(10)));
        play.key(key('5'));
        play.goTo('d');
        assertThat(play.lastFetched()).isEqualTo(2);

        // ] marks the next hint, r's, which g t then shows.
        play.key(key('5'));
        play.key(key(']'));
        assertThat(wide(app)).contains("› No document has r in body");
        play.goTo('t');
        assertThat(play.server.last(Methods.GET_TERMS).params())
                .isEqualTo(
                        new GetTermsParams("body", Optional.of(new BytesValue("r", false)), 100, OptionalInt.of(10)));
    }

    @Test
    void goToExplainWithoutASearchSaysToSearchFirst() {
        ClientPlay play = new ClientPlay(app());
        play.open(withDocs(stats("/data/idx"), 3, field("id", 0), field("body", 1)));
        App app = play.app;
        assertThat(play.key(key('2'))).isEmpty();

        assertThat(play.goTo('x')).isEmpty();

        assertThat(play.server.calls(Methods.START_EXPLAIN)).isEmpty();
        assertThat(render(app)).contains("Search first");
    }

    @Test
    void goToSearchOnADocValueSearchesForTheDocumentsWithIt() {
        IndexField id = new IndexField(
                "id",
                0,
                IndexOptions.DOCS,
                false,
                false,
                false,
                DocValuesType.SORTED,
                0,
                0,
                0,
                Optional.empty(),
                Optional.empty(),
                Optional.of(new TermStats(1, 1, 1)));
        ClientPlay play = new ClientPlay(app())
                .documents(docId -> new GetDocumentResult(
                        docId,
                        false,
                        List.of(new DocumentField(
                                "id",
                                OptionalLong.empty(),
                                List.of(new StoredValue(StoredType.STRING, "doc-0", false)),
                                Optional.of(new DocValues(
                                        DocValuesType.SORTED, List.of(), List.of(new BytesValue("a b", false)))),
                                false,
                                Optional.empty()))));
        play.open(withDocs(stats("/data/idx"), 3, id));
        App app = play.app;
        assertThat(play.key(key('2'))).isEmpty();

        assertThat(play.goTo('s')).isEmpty();
        DocValuesQuery query = lastSearch(play).query().docValues().orElseThrow();
        assertThat(query.field()).isEqualTo("id");
        assertThat(query.values()).hasValue(List.of(new BytesValue("a b", false)));
        assertThat(render(app)).contains("Doc values · field id (SORTED) · text");
    }

    /** A doc value on the terms screen's doc values row (ADR 0167): Enter searches it, Esc stops a count. */
    @Test
    void aDocValueOnTheTermsScreenSearchesItsDocumentsAndEscStopsItsCount() {
        IndexField brand = new IndexField(
                "brand",
                0,
                IndexOptions.DOCS,
                false,
                false,
                false,
                DocValuesType.SORTED,
                0,
                0,
                0,
                Optional.empty(),
                Optional.empty(),
                Optional.of(new TermStats(1, 1, 1)));
        ClientPlay play = new ClientPlay(app()).terms("brand", "acme").docValues("brand", "Acme", "Bolt");
        play.open(withDocs(stats("/data/idx"), 3, brand));
        App app = play.app;
        play.key(key('3'));
        play.key(key(KeyCode.DOWN));
        assertThat(render(app)).contains("brand dv", "Acme", "Bolt");

        // s counts; Esc stops the count rather than quitting.
        play.key(key('s'));
        long job = play.jobStarted(Methods.START_DOC_VALUES_STATS);
        assertThat(render(app)).contains("counting…");
        play.key(key(KeyCode.ESCAPE));
        assertThat(play.cancelled()).containsExactly(job);
        assertThat(render(app)).contains("brand dv").doesNotContain("counting…");

        play.key(key(KeyCode.RIGHT));
        play.key(key(KeyCode.DOWN));
        assertThat(play.key(key(KeyCode.ENTER))).isEmpty();
        DocValuesQuery query = lastSearch(play).query().docValues().orElseThrow();
        assertThat(query.field()).isEqualTo("brand");
        assertThat(query.values()).hasValue(List.of(new BytesValue("Bolt", false)));
        assertThat(render(app)).contains("Doc values · field brand (SORTED)");
    }

    @Test
    void goToSearchOnATopTermSearchesForIt() {
        App app = app();
        ClientPlay play = played(app);
        play.key(key(KeyCode.DOWN));
        assertThat(app.handleKey(key(KeyCode.ENTER))).hasValue(new Action.ScanOverviewFields(1, List.of("body")));
        app.overviewLink.failed(null);
        play.key(key(KeyCode.ENTER));
        play.scan(terms("body", 1, new TopTerm("ff", true, 1, 1)));
        app.handleKey(key(KeyCode.TAB));
        assertThat(wide(app)).contains("g go to");

        assertThat(play.goTo('s')).isEmpty();
        assertThat(lastSearch(play).query().term()).hasValue(new TermQuery("body", new BytesValue("ff", true)));
        assertThat(render(app)).contains("Term · field body · hex");
    }

    @Test
    void anAnalyzerAppliedOnTheAnalysisScreenParsesTheQueries() {
        ClientPlay play = playSearching("q");
        play.startAnalysis();
        play.key(key('6'));
        play.key(key('e'));
        play.key(key(KeyCode.LEFT));
        play.key(key(KeyCode.ENTER));
        play.answered(Methods.ANALYZE, new AnalyzeResult(List.of(), List.of()));

        play.key(key('5'));
        play.key(key('/'));
        assertThat(play.key(key(KeyCode.ENTER))).isEmpty();
        assertThat(lastSearch(play).query().classic().orElseThrow().analyzer().custom())
                .isPresent();
    }

    @Test
    void thePromptOffersTheOpenedPaths() {
        ClientPlay play = new ClientPlay(app());
        play.history().add("/data/a");
        play.history().add("/data/b");
        play.open(stats("/data/b"));

        play.key(key('o'));
        play.key(key(KeyCode.UP));
        play.key(key(KeyCode.ENTER));

        assertThat(openedPath(play)).isEqualTo("/data/a");
    }

    @Test
    void opensWithTheDirectoryChosenLast() {
        ClientPlay play = new ClientPlay(app()).withDirectory(DirectoryImpl.NIO);
        App app = play.app;
        play.key(key('o'));
        assertThat(render(app)).contains("directory: NIO");
        typed(app, "/data/idx");

        play.key(ctrl('d'));
        play.key(ctrl('d'));
        play.key(key(KeyCode.ENTER));
        assertThat(play.server.last(Methods.OPEN_INDEX).params())
                .isEqualTo(new OpenIndexParams(
                        "/data/idx", Optional.of(DirectoryImpl.MMAP), Optional.of(OpenMode.READER)));
        openFails(play, ErrorCode.INDEX_NOT_FOUND, "No such file or directory: /data/idx");
        assertThat(render(app)).contains("directory: MMap");
        play.key(key(KeyCode.ESCAPE));
        play.key(key('o'));
        assertThat(render(app)).contains("directory: MMap");
    }

    @Test
    void theAboutScreenNamesTheLoadedRuntimesAndWhyTheOthersAreNot() {
        App app = app().withRuntimeFolders(RuntimesDirs.of(Path.of("/opt/leia/runtimes")));
        app.runtimesLoaded(new GetRuntimesResult(
                List.of(
                        new RuntimeFolder("lucene10", List.of(9, 10), RuntimeState.LOADED, "10.5.2", null),
                        new RuntimeFolder("lucene9", List.of(8), RuntimeState.MISSING, null, null),
                        new RuntimeFolder(
                                "lucene7", List.of(6, 7), RuntimeState.INCOMPLETE, null, "lucene-core-7.7.3.jar"),
                        new RuntimeFolder("lucene5", List.of(4, 5), RuntimeState.REFUSED, null, "too new"),
                        new RuntimeFolder("lucene3", List.of(2, 3), RuntimeState.LOADED, "3.6.2", null)),
                List.of(new ServerRuntimeInfo(
                        "/opt/elasticsearch", Optional.of("Elasticsearch 8.15.3"), "9.11.1", List.of(8, 9)))));

        assertThat(TestScreens.render(app::render, 200, 30))
                .contains(
                        "Runtimes: Lucene 10.5.2 (9–10), 3.6.2 (2–3)",
                        "Server: Elasticsearch 8.15.3, Lucene 9.11.1 (8–9), in /opt/elasticsearch",
                        "Missing lucene9 (Lucene 8): press D to download them into /opt/leia/runtimes",
                        "Incomplete runtimes/lucene7: lucene-core-7.7.3.jar is missing; press D to download it",
                        "Refused runtimes/lucene5: too new")
                .doesNotContain("Without runtimes");
    }

    @Test
    void theAboutScreenSaysWhereALoadedRuntimeCameFrom() {
        App app = app();
        app.runtimesLoaded(new GetRuntimesResult(
                List.of(new RuntimeFolder(
                        "lucene3",
                        List.of(2, 3),
                        RuntimeState.LOADED,
                        Optional.of("3.6.2"),
                        Optional.empty(),
                        Optional.of("/usr/share/leia/runtimes/lucene3"))),
                List.of()));

        assertThat(TestScreens.render(app::render, 200, 30)).contains("lucene3 from /usr/share/leia/runtimes/lucene3");
    }

    /** Every state a runtime can be in, one per folder. */
    private static GetRuntimesResult everyState() {
        return new GetRuntimesResult(
                List.of(
                        new RuntimeFolder("lucene10", List.of(9, 10), RuntimeState.RESTART, null, null),
                        new RuntimeFolder("lucene9", List.of(8), RuntimeState.MISSING, null, null),
                        new RuntimeFolder(
                                "lucene7", List.of(6, 7), RuntimeState.INCOMPLETE, null, "lucene-core-7.7.3.jar"),
                        new RuntimeFolder("lucene5", List.of(4, 5), RuntimeState.REFUSED, null, "too new"),
                        new RuntimeFolder("lucene3", List.of(2, 3), RuntimeState.LOADED, "3.6.2", null)),
                List.of());
    }

    @Test
    void theAboutScreenSaysWhenARuntimeNeedsARestart() {
        App app = app().withRuntimeFolders(RuntimesDirs.of(Path.of("/opt/leia/runtimes")));
        app.runtimesLoaded(everyState());

        assertThat(TestScreens.render(app::render, 200, 30))
                .contains("runtimes/lucene10 is installed; restart leia to load it")
                .contains("D runtimes");
    }

    /** A view of the runtimes window's session 7. */
    private static RuntimesView runtimesView(
            long version, RuntimesWindowState state, List<RuntimeFolder> runtimes, List<RuntimesLine> loadLines) {
        RuntimesTotal none = new RuntimesTotal(0, 0, 0);
        return new RuntimesView(
                7,
                version,
                state,
                Optional.empty(),
                "/opt/leia/runtimes",
                Messages.verbatim("Downloads from Maven Central"),
                List.of(),
                List.of(),
                false,
                List.of(),
                List.of(),
                none,
                none,
                Optional.empty(),
                Optional.empty(),
                Optional.empty(),
                Optional.empty(),
                loadLines,
                false,
                runtimes);
    }

    @Test
    void dOnTheStartScreenStartsTheRuntimesWindowsSession() {
        App app = app().withRuntimeFolders(RuntimesDirs.of(Path.of("/opt/leia/runtimes")));
        app.runtimesLoaded(everyState());

        Optional<Action> action = app.handleKey(key('D'));

        assertThat(action).hasValue(new Action.StartRuntimesWindow());
        assertThat(TestScreens.render(app::render, 160, 40)).contains(" Download runtimes ", "Reading runtimes/…");
        assertThat(app.animating()).isTrue();
        // The window takes the keys, and holds them until its session answers: Esc closes it then.
        assertThat(app.handleKey(key(KeyCode.ESCAPE))).isEmpty();
        assertThat(TestScreens.render(app::render, 160, 40)).contains(" Download runtimes ");
        assertThat(app.runtimesLink.startAnswered(runtimesView(
                        1, RuntimesWindowState.PLANNING, everyState().runtimes(), List.of())))
                .hasValue(new Action.CloseSession(7));
        assertThat(TestScreens.render(app::render, 160, 40)).doesNotContain(" Download runtimes ");
        assertThat(app.handleKey(key(KeyCode.ESCAPE))).hasValue(new Action.Quit());
    }

    @Test
    void aRuntimesWindowThatCannotStartSaysWhy() {
        App app = app().withRuntimeFolders(RuntimesDirs.of(Path.of("/opt/leia/runtimes")));
        app.handleKey(key('D'));

        assertThat(app.runtimesLink.failed("runtimes/ can't be written")).isEmpty();

        assertThat(TestScreens.render(app::render, 160, 30))
                .contains("Cannot download runtimes: runtimes/ can't be written")
                .doesNotContain(" Download runtimes ");
    }

    private static App appWithLog() {
        return app().withLogFile(Path.of("/state/leia/leia.log"));
    }

    /** The app with a log window whose session shows {@code log}'s records (ADR 0151). */
    private static ClientPlay playWithLog(LogBuffer log) {
        return new ClientPlay(appWithLog()).withLog(log);
    }

    private static void log(LogBuffer log, Level level, String message) {
        LogRecord record = new LogRecord(level, message);
        record.setLoggerName("leia.Test");
        log.publish(record);
    }

    @Test
    void lShowsTheLogOnTheStartScreenAndEscClosesIt() {
        LogBuffer log = LogBuffer.detached();
        log(log, Level.INFO, "leia started");
        ClientPlay play = playWithLog(log);
        App app = play.app;
        assertThat(TestScreens.render(app::render, 160, 30)).contains("L log", "L shows the log, which is written to");

        assertThat(play.key(key('L'))).isEmpty();
        assertThat(TestScreens.render(app::render, 160, 30)).contains(" Log: INFO and above", "[Test] leia started");
        log(log, Level.WARNING, "something new");
        play.scheduler.advance(LogSession.REFRESH.toMillis());
        assertThat(play.deliver()).isEmpty();
        assertThat(TestScreens.render(app::render, 160, 30)).contains("something new");

        // The window takes the keys: Esc closes it and its session, and doesn't quit.
        assertThat(play.key(key(KeyCode.ESCAPE))).isEmpty();
        assertThat(play.logSession()).isNull();
        assertThat(TestScreens.render(app::render, 160, 30)).doesNotContain(" Log: ");
        assertThat(play.key(key(KeyCode.ESCAPE))).hasValue(new Action.Quit());
    }

    @Test
    void lShowsTheLogWithAnIndexOpenAndCopies() {
        LogBuffer log = LogBuffer.detached();
        log(log, Level.INFO, "opened");
        ClientPlay play = playWithLog(log);
        App app = play.app;
        play.open(stats("/data/idx"));

        play.key(key('L'));
        assertThat(TestScreens.render(app::render, 160, 30)).contains(" Log: INFO and above", "[Test] opened");

        assertThat(play.key(key('y')))
                .hasValueSatisfying(action -> assertThat(action)
                        .isInstanceOfSatisfying(
                                Action.Copy.class,
                                copy -> assertThat(copy.text()).contains("[leia.Test] opened")));
        assertThat(TestScreens.render(app::render, 160, 30)).contains("Copied 1 record");
    }

    @Test
    void yWithNothingInTheLogCopiesNothing() {
        ClientPlay play = playWithLog(LogBuffer.detached());
        play.key(key('L'));

        assertThat(play.key(key('y'))).isEmpty();
        assertThat(TestScreens.render(play.app::render, 160, 30))
                .contains("Nothing to copy.", "No records at INFO and above yet");
    }

    @Test
    void questionMarkShowsTheKeysAndTheAboutTabOnTheStartScreenAndEscClosesIt() {
        App app = app();

        assertThat(app.handleKey(key('?'))).isEmpty();
        app.handleKey(key(KeyCode.TAB));
        assertThat(TestScreens.render(app::render, 160, 60))
                .contains(" Keys  About · leia", "by ", "Java 25")
                .doesNotContain("Read with");

        assertThat(app.handleKey(key(KeyCode.ESCAPE))).isEmpty();
        assertThat(render(app)).doesNotContain("Keys  About");
        assertThat(app.handleKey(key(KeyCode.ESCAPE))).hasValue(new Action.Quit());
    }

    @Test
    void questionMarkShowsTheAboutWindowWithTheOpenIndex() {
        App app = app();
        app.opened(stats("/data/idx"), List.of());

        app.handleKey(key('?'));
        app.handleKey(key(KeyCode.TAB));

        assertThat(TestScreens.render(app::render, 160, 60))
                .contains(" Keys  About · leia", "/data/idx", "Read with", "Lucene 10");
        assertThat(app.handleKey(key('y')))
                .hasValueSatisfying(action -> assertThat(action).isInstanceOf(Action.Copy.class));
        app.handleKey(key('?'));
        assertThat(render(app)).doesNotContain("Keys  About");
    }

    @Test
    void lShowsTheLogOverTheAboutWindow() {
        ClientPlay play = playWithLog(LogBuffer.detached());
        App app = play.app;
        play.key(key('?'));

        play.key(key('L'));
        assertThat(render(app)).contains(" Log: ");

        play.key(key(KeyCode.ESCAPE));
        assertThat(render(app)).doesNotContain(" Log: ").contains("Keys  About");
    }

    @Test
    void theKeyAndLogWindowsOpenOnEveryScreenButOnlyTheStartFooterListsTheirKeys() {
        ClientPlay play = playWithDocuments();
        App app = play.app;
        play.key(key('2'));
        for (char screen : new char[] {'1', '2', '6'}) {
            play.key(key(screen));
            String footer = TestScreens.render(app::render, 230, 30);
            assertThat(footer).doesNotContain("? about", "L log", "X jars");

            play.key(key('?'));
            assertThat(TestScreens.render(app::render, 160, 60)).contains("Keys  About");
            play.key(key(KeyCode.ESCAPE));
            play.key(key('L'));
            assertThat(TestScreens.render(app::render, 160, 60)).contains(" Log: ");
            play.key(key(KeyCode.ESCAPE));
            assertThat(render(app)).doesNotContain("Keys  About", " Log: ");
        }
        assertThat(render(app())).contains("L log", "? keys");
    }

    @Test
    void questionMarkInTheOpenPromptIsTyped() {
        ClientPlay play = new ClientPlay(app());
        App app = play.app;
        play.key(key('o'));

        typed(app, "/data/*?");

        assertThat(render(app)).contains("/data/*?").doesNotContain(" About leia");
    }

    @Test
    void lInTheOpenPromptIsTyped() {
        ClientPlay play = new ClientPlay(appWithLog());
        App app = play.app;
        play.key(key('o'));

        typed(app, "/data/L");

        assertThat(render(app)).contains("/data/L").doesNotContain(" Log: ");
    }

    @Test
    void theLogsLevelOutlastsTheWindow() {
        LogBuffer log = LogBuffer.detached();
        log(log, Level.FINE, "a call");
        ClientPlay play = playWithLog(log);

        play.key(key('L'));
        play.key(key('-'));
        play.key(key('-'));
        play.key(key(KeyCode.ESCAPE));
        play.key(key('L'));

        assertThat(TestScreens.render(play.app::render, 160, 30)).contains(" Log: FINE and above", "a call");
    }

    @Test
    void dWithoutRuntimesBesideLeiaJarSaysWhy() {
        App app = app();

        assertThat(app.handleKey(key('D'))).isEmpty();

        assertThat(TestScreens.render(app::render, 160, 30))
                .contains("Cannot download runtimes: leia doesn't run from leia.jar")
                .doesNotContain(" Download runtimes ");
    }

    @Test
    void dOnTheAnalysisTabIsTheAnalysisTabs() {
        App app = app().withRuntimeFolders(RuntimesDirs.of(Path.of("/opt/leia/runtimes")));
        app.handleKey(key('6'));

        Optional<Action> action = app.handleKey(key('D'));

        assertThat(action.filter(Action.StartRuntimesWindow.class::isInstance)).isEmpty();

        assertThat(TestScreens.render(app::render, 160, 30)).doesNotContain(" Download runtimes ");
    }

    @Test
    void theAboutScreenFollowsTheRuntimesTheWindowLoaded() {
        App app = app().withRuntimeFolders(RuntimesDirs.of(Path.of("/opt/leia/runtimes")));
        app.runtimesLoaded(everyState());
        app.handleKey(key('D'));
        app.runtimesLink.startAnswered(
                runtimesView(1, RuntimesWindowState.PLANNING, everyState().runtimes(), List.of()));

        // The session's work is notified, and the window fetches its view.
        assertThat(app.sessionChanged(new SessionChanged(7, 2, false))).hasValue(new Action.FetchRuntimes(7));
        app.runtimesLink.fetched(runtimesView(
                2,
                RuntimesWindowState.DONE,
                List.of(new RuntimeFolder("lucene9", List.of(8), RuntimeState.LOADED, "9.12.3", null)),
                List.of(new RuntimesLine(
                        RuntimesLineTone.SUCCESS, Messages.verbatim("Loaded lucene9 (Lucene 9.12.3)")))));
        assertThat(TestScreens.render(app::render, 200, 30)).contains("Loaded lucene9 (Lucene 9.12.3)");

        assertThat(app.handleKey(key(KeyCode.ENTER))).hasValue(new Action.CloseSession(7));

        assertThat(TestScreens.render(app::render, 200, 30)).contains("Runtimes: Lucene 9.12.3 (8)");
    }

    @Test
    void theAboutScreenSaysWhatWorksWithoutRuntimes() {
        App app = app();
        app.runtimesLoaded(new GetRuntimesResult(
                List.of(
                        new RuntimeFolder("lucene10", List.of(9, 10), RuntimeState.MISSING, null, null),
                        new RuntimeFolder("lucene9", List.of(8), RuntimeState.MISSING, null, null)),
                List.of()));

        assertThat(TestScreens.render(app::render, 200, 30))
                .contains(
                        "Runtimes: none",
                        "Missing lucene10 (Lucene 9–10), lucene9 (Lucene 8): (not run from leia.jar)",
                        "Without runtimes, indexes open only without a reader, and the analysis tab is off.");
    }

    @Test
    void opensAnIndexFromThePrompt() {
        ClientPlay play = new ClientPlay(app());
        App app = play.app;
        assertThat(render(app)).contains("No index open");

        play.key(key('o'));
        typed(app, "/data/idx");
        assertThat(render(app)).contains("Open index");

        play.key(key(KeyCode.ENTER));
        assertThat(openedPath(play)).isEqualTo("/data/idx");
        assertThat(render(app)).contains("Opening…");
        play.open(stats("/data/idx"));

        String screen = render(app);
        assertThat(app.hasIndex()).isTrue();
        assertThat(screen).contains("Path       /data/idx").doesNotContain("Open index");
    }

    @Test
    void showsTheLogoWithoutAnIndexWhereItFits() {
        App app = app();
        String screen = TestScreens.render(app::render, 100, 40);
        // The gazelle's last row, half blocks.
        String bottom = "▄▄▄▄▄▄▄▄▀";
        assertThat(screen).contains(bottom, "leia 1", "build abc", "Java 25 (v) in /h");

        // On 80×25, without the rows at the top that don't fit: the first drawn is the logo's tenth.
        List<String> small = TestScreens.render(app::render, 80, 25).lines().toList();
        assertThat(small.get(2)).contains("▄▄▄▄▄▀      ▄▄▄▄▄▄▄▀");
        assertThat(small.get(22)).contains(bottom);

        assertThat(render(app)).doesNotContain(bottom).contains("leia 1");
        assertThat(TestScreens.render(app::render, 50, 40))
                .doesNotContain(bottom)
                .contains("leia 1");
    }

    @Test
    void theKeyLegendWrapsOnANarrowTerminal() {
        App app = app();
        List<String> rows = TestScreens.render(app::render, 30, 20).lines().toList();
        assertThat(rows.subList(17, 20))
                .containsExactly(
                        " q quit   o open   6 analysis ",
                        " X jars   D runtimes   L log  ",
                        " T theme   ? keys             ");
        // The screen ends above the footer.
        assertThat(rows.get(16)).startsWith("└").endsWith("┘");

        app = playWithDocuments().app;
        app.handleKey(key('2'));
        String screen = TestScreens.render(app::render, 60, 30);
        assertThat(screen).contains(" ←→ doc   i go to doc  │  / seek field");
        // Two lines at 60 columns.
        assertThat(screen.lines().toList().getLast())
                .isEqualTo(" v view  │  s/S sort  │  E export  │  g go to  │  ? keys    ");
    }

    @Test
    void aLegendThatWrapsTakesAThirdOfTheScreenAtMost() {
        App app = playWithDocuments().app;
        app.handleKey(key('2'));
        List<String> rows = TestScreens.render(app::render, 30, 12).lines().toList();
        assertThat(rows.get(7)).startsWith("└").endsWith("┘");
        assertThat(rows.get(8)).startsWith(" ←→ doc   i go to doc ");
    }

    @Test
    void aFailedOpenKeepsThePromptAndThePreviousIndex() {
        ClientPlay play = new ClientPlay(app());
        App app = play.app;
        play.open(stats("/data/first"));
        play.key(key('o'));
        typed(app, "x");

        play.key(key(KeyCode.ENTER));
        assertThat(openedPath(play)).isEqualTo("/data/firstx");
        openFails(play, ErrorCode.INDEX_NOT_FOUND, "No such file or directory: /data/firstx");

        String screen = render(app);
        assertThat(screen).contains("No such file or directory", "Path       /data/first");
        // Esc closes the prompt, not leia.
        assertThat(play.key(key(KeyCode.ESCAPE))).isEmpty();
        assertThat(render(app)).doesNotContain("Open index");
        assertThat(app.hasIndex()).isTrue();
    }

    private static final ConvertTarget LUCENE10 = new ConvertTarget("lucene10", "10.6.0", 10);

    /** A view of the convert window's session 3, in {@code state}, with lucene10's plan and {@code result}. */
    private static ConvertView convertView(long version, ConvertWindowState state, @Nullable ConvertResult result) {
        ConvertPlan plan = new ConvertPlan(LUCENE10, 1, 0, 0, ConvertNorms.COPY, List.of(), List.of(), List.of());
        return new ConvertView(
                3,
                version,
                "/data/idx",
                state,
                List.of(LUCENE10),
                Optional.of(LUCENE10),
                "/data/idx-lucene10",
                ConvertSegments.KEEP,
                ConvertNorms.COPY,
                true,
                Messages.verbatim("copied"),
                List.of(),
                List.of(),
                List.of(),
                Optional.of(plan),
                Optional.of(Messages.verbatim("0 documents in 1 segment")),
                List.of(),
                List.of(),
                List.of(),
                Optional.empty(),
                Optional.empty(),
                state == ConvertWindowState.STARTING || state == ConvertWindowState.RUNNING,
                true,
                Optional.empty(),
                Optional.empty(),
                Optional.ofNullable(result),
                Optional.ofNullable(result).map(written -> Messages.verbatim("Wrote 0 documents to " + written.path())),
                Optional.empty());
    }

    @Test
    void opensTheCopyOnceItIsWritten() {
        ClientPlay play = new ClientPlay(appWithFields());
        App app = play.app;
        assertThat(app.handleKey(key('W'))).hasValue(new Action.StartConvertWindow());
        app.convertLink.startAnswered(convertView(1, ConvertWindowState.FORM, null));
        assertThat(app.handleKey(key(KeyCode.ENTER)))
                .hasValue(new Action.ConvertOp(3, new ConvertWindow.Op.Write("/data/idx-lucene10")));
        app.convertLink.answered(convertView(2, ConvertWindowState.STARTING, null));
        assertThat(app.converting()).isTrue();
        assertThat(app.sessionChanged(new SessionChanged(3, 3, false))).hasValue(new Action.FetchConvert(3));
        app.convertLink.fetched(convertView(
                3, ConvertWindowState.DONE, new ConvertResult("/data/idx-lucene10", "10.6.0", 1, 0, List.of())));
        assertThat(app.converting()).isFalse();

        play.key(key(KeyCode.ENTER));
        assertThat(openedPath(play)).isEqualTo("/data/idx-lucene10");
        assertThat(render(app)).contains("│/data/idx-lucene10", "Opening…").doesNotContain("Wrote");
    }

    @Test
    void theConvertWindowHoldsItsKeysEscIncludedWhileAnOperationWaits() {
        App app = appWithFields();
        app.handleKey(key('W'));
        // Before its session answered, Esc waits, and closes the window once it is there.
        assertThat(app.handleKey(key(KeyCode.ESCAPE))).isEmpty();
        assertThat(app.convertLink.startAnswered(convertView(1, ConvertWindowState.FORM, null)))
                .hasValue(new Action.CloseSession(3));
        assertThat(render(app)).doesNotContain("Write a copy in a newer Lucene");

        app.handleKey(key('W'));
        app.convertLink.startAnswered(convertView(1, ConvertWindowState.FORM, null));
        assertThat(app.handleKey(ctrl('s')))
                .hasValue(
                        new Action.ConvertOp(3, new ConvertWindow.Op.Options(ConvertSegments.ONE, ConvertNorms.COPY)));
        assertThat(app.handleKey(key(KeyCode.ESCAPE))).isEmpty();
        assertThat(render(app)).contains("Write a copy in a newer Lucene");

        assertThat(app.convertLink.answered(convertView(2, ConvertWindowState.FORM, null)))
                .hasValue(new Action.CloseSession(3));
        assertThat(app.converting()).isFalse();
    }

    @Test
    void theConvertWindowGoesWithItsSession() {
        App app = appWithFields();
        app.handleKey(key('W'));
        app.convertLink.startAnswered(convertView(1, ConvertWindowState.RUNNING, null));
        assertThat(render(app)).contains("Write a copy in a newer Lucene");

        app.sessionChanged(new SessionChanged(3, 2, true));

        assertThat(render(app)).doesNotContain("Write a copy in a newer Lucene");
        assertThat(app.converting()).isFalse();
    }

    @Test
    void aFailedOpenFromTheCommandLineShowsThePath() {
        ClientPlay play = new ClientPlay(app());
        App app = play.app;

        Action open = app.openPath("/data/missing", OpenMode.READER);
        // The first frame, before the session's first view.
        assertThat(render(app)).contains("│/data/missing", "Opening…");
        play.perform(Optional.of(open));
        assertThat(openedPath(play)).isEqualTo("/data/missing");
        openFails(play, ErrorCode.INDEX_NOT_FOUND, "No such file or directory: /data/missing");

        assertThat(render(app)).contains("│/data/missing", "No such file or directory: /data/missing");
        assertThat(app.busy()).isFalse();
    }

    @Test
    void expandsTheHomeDirectoryOnSubmit() {
        ClientPlay play = new ClientPlay(app(Path.of("/home/me"))).withHome(Path.of("/home/me"));
        play.key(key('o'));
        typed(play.app, "~/idx");

        play.key(key(KeyCode.ENTER));

        assertThat(openedPath(play)).isEqualTo(Path.of("/home/me") + "/idx");
    }

    @Test
    void closesAndQuits() {
        App app = app();
        assertThat(app.handleKey(key('c'))).isEmpty();

        app.opened(stats("/data/idx"), List.of());
        assertThat(app.handleKey(key('c'))).hasValue(new Action.Close());
        app.closed();
        assertThat(app.hasIndex()).isFalse();
        assertThat(render(app)).contains("No index open");

        assertThat(app.handleKey(key('q'))).hasValue(new Action.Quit());
        assertThat(app.handleKey(key(KeyCode.ESCAPE))).hasValue(new Action.Quit());
    }

    @Test
    void typingQInThePromptDoesNotQuitButCtrlCDoes() {
        App app = app();
        app.handleKey(key('o'));

        typed(app, "q");

        assertThat(app.handleKey(ctrl('c'))).hasValue(new Action.Quit());
    }

    @Test
    void thePromptStartsFromTheOpenIndex() {
        ClientPlay play = new ClientPlay(app());
        play.open(stats("/data/idx"));
        play.key(key('o'));

        play.key(key(KeyCode.ENTER));

        assertThat(openedPath(play)).isEqualTo("/data/idx");
    }

    @Test
    void whileACallRunsOnlyCtrlCDoesAnything() {
        ClientPlay play = new ClientPlay(app());
        App app = play.app;
        play.key(key('o'));
        typed(app, "/data/idx");
        play.key(key(KeyCode.ENTER));
        assertThat(app.busy()).isTrue();

        assertThat(app.handleKey(key(KeyCode.ESCAPE))).isEmpty();
        assertThat(app.handleKey(key('q'))).isEmpty();
        assertThat(render(app)).contains("Opening…", "/data/idx");
        assertThat(app.handleKey(ctrl('c'))).hasValue(new Action.Quit());

        app.opened(stats("/data/idx"), List.of());
        assertThat(app.busy()).isFalse();
        assertThat(app.handleKey(key('c'))).hasValue(new Action.Close());
        assertThat(app.busy()).isTrue();
        assertThat(app.handleKey(key('q'))).isEmpty();
        app.closed();
        assertThat(app.handleKey(key('q'))).hasValue(new Action.Quit());
    }

    private static ReopenIndexResult reopenResult(int indexes) {
        IndexEntry entry =
                new IndexEntry("/data/idx", Optional.of(new ReaderInfo(0, "segments_1", 0, 0, 10, Optional.empty())));
        return new ReopenIndexResult(
                false,
                "/data/idx",
                OpenMode.READER,
                OptionalInt.of(0),
                OptionalInt.of(0),
                java.util.Collections.nCopies(indexes, entry),
                List.of(),
                Feature.all());
    }

    @Test
    void rReopensAndTheTabLineSaysWhatCameOfIt() {
        assertThat(app().handleKey(key('R'))).isEmpty();
        App app = appWithFields();
        assertThat(keyList(app)).containsPattern("R +reopen");

        assertThat(app.handleKey(key('R'))).hasValue(new Action.Reopen());
        assertThat(render(app)).contains("Reopening…");
        app.reopenUnchanged(reopenResult(1));
        // At the right end of the tab line.
        assertThat(render(app).lines().findFirst().orElseThrow()).endsWith("  Unchanged: segments_1");

        // The next key clears it.
        app.handleKey(key(KeyCode.DOWN));
        assertThat(render(app)).doesNotContain("Unchanged");

        app.handleKey(key('R'));
        GetIndexStatsResult changed = stats("/data/idx");
        app.reopened(
                new GetIndexStatsResult(
                        changed.path(),
                        changed.directoryImpl(),
                        0,
                        0,
                        0,
                        List.of(index("/data/idx", 0, 0, "segments_2")),
                        List.of()),
                Feature.all());
        assertThat(render(app)).contains("Reopened: segments_2");
    }

    /** Two index directories below {@code /data}, {@code a} with 2 documents and {@code b} with 3. */
    private static GetIndexStatsResult multiStats(String segmentsFileOfB) {
        return new GetIndexStatsResult(
                "/data",
                "MMapDirectory",
                0,
                5,
                5,
                List.of(index("/data/a", 0, 2, "segments_1"), index("/data/b", 2, 3, segmentsFileOfB)),
                List.of(field("id", 0)));
    }

    @Test
    void opensSeveralIndexes() {
        ClientPlay play = new ClientPlay(app());
        App app = play.app;
        play.open(multiStats("segments_1"), List.of(new SkippedIndex("/data/c", "Corrupt index")), Feature.all(), "");

        String screen = render(app);
        assertThat(screen).contains("2 indexes", "Indexes    2 (1 skipped)", "c  skipped: Corrupt index");

        assertThat(play.key(key('4'))).isEmpty();
        assertThat(render(app)).contains("Indexes (2)");
        play.commitsListed(0, list(commit(1, true)));
        // From the commits back to the indexes.
        play.key(KeyEvent.ofKey(KeyCode.TAB, KeyModifiers.SHIFT));
        play.key(key(KeyCode.DOWN));
        play.commitsListed(1, list(commit(3, true)));
        assertThat(play.server.last(Methods.GET_COMMIT).params()).isEqualTo(new GetCommitParams(3, OptionalInt.of(1)));
    }

    @Test
    void reopeningSeveralIndexesSaysHowManyChanged() {
        App app = app();
        app.opened(multiStats("segments_1"), List.of());
        app.handleKey(key('R'));
        app.reopened(multiStats("segments_2"), Feature.all());
        assertThat(render(app)).contains("Reopened: 1 of 2 indexes");

        app.handleKey(key('R'));
        app.reopenUnchanged(reopenResult(2));
        assertThat(render(app)).contains("Unchanged: 2 indexes");
    }

    private static Optional<Action> openedWithoutReader(App app) {
        return app.openedWithoutReader(withoutReader());
    }

    /** {@code /data/broken}, opened without a reader. */
    private static OpenIndexResult withoutReader() {
        return new OpenIndexResult(
                "/data/broken",
                OpenMode.DIRECTORY_ONLY,
                OptionalInt.empty(),
                OptionalInt.empty(),
                List.of(new IndexEntry("/data/broken", Optional.empty())),
                List.of(),
                Feature.withoutReader(),
                "10.5.2",
                Optional.empty());
    }

    /**
     * An index written by Lucene 2.4, which Lucene 3.6 reads with fewer features (ADR 0044), and
     * {@code more} of them.
     */
    private static App oldLuceneApp(Feature... more) {
        App app = app();
        app.opened(oldLuceneStats(), List.of(), oldLuceneFeatures(more), "3.6.2");
        return app;
    }

    /** As {@link #oldLuceneApp}, over the client's sessions, with id's terms "1" and "2". */
    private static ClientPlay oldLucenePlay(Feature... more) {
        ClientPlay play = new ClientPlay(app()).terms("id", "1", "2");
        play.open(oldLuceneStats(), List.of(), oldLuceneFeatures(more), "3.6.2");
        return play;
    }

    private static GetIndexStatsResult oldLuceneStats() {
        IndexCommitStats index = new IndexCommitStats(
                "/data/old",
                0,
                "segments_2",
                2,
                1,
                1,
                3,
                3,
                2,
                "2.x",
                Optional.of("2.x"),
                Map.of(),
                List.of(new ReaderSegment("_0", 0, 3, 3)));
        return new GetIndexStatsResult(
                "/data/old", "FS", 1, 3, 3, List.of(index), List.of(field("id", 0), field("body", 1)));
    }

    private static Set<Feature> oldLuceneFeatures(Feature... more) {
        Set<Feature> features = EnumSet.of(
                Feature.INDEX_STATS,
                Feature.DOCUMENTS,
                Feature.STORED_VALUES,
                Feature.TERM_VECTORS,
                Feature.TERMS,
                Feature.POSTINGS,
                Feature.CLASSIC_SEARCH);
        features.addAll(List.of(more));
        return features;
    }

    @Test
    void anOldLuceneIndexRefusesTheScreensItLacks() {
        App app = oldLuceneApp();
        String overview = render(app);
        assertThat(overview).contains("Lucene 2.x, read with 3.6.2").doesNotContain("R reopen", "a all terms");

        assertThat(app.handleKey(key('4'))).isEmpty();
        assertThat(render(app)).contains("Commits: not for Lucene 2.x");
        app.handleKey(key('7'));
        assertThat(render(app)).contains("Check: not for Lucene 2.x");
        app.handleKey(key('R'));
        assertThat(render(app)).contains("Reopen: not for Lucene 2.x");
        app.handleKey(key('a'));
        assertThat(render(app)).contains("Top terms: not for Lucene 2.x");

        // The screens it has still switch.
        app.handleKey(key('3'));
        assertThat(render(app)).doesNotContain("not for");
        app.handleKey(key('5'));
        assertThat(render(app)).doesNotContain("not for");
    }

    /** A notice keeps a column between it and the tabs, and ends in an ellipsis if it is cut. */
    @Test
    void aNoticeKeepsAGapAndShowsThatItWasCut() {
        ClientPlay play = oldLucenePlay(Feature.CHECK_INDEX);
        App app = play.app;
        play.key(key('7'));
        play.key(key('t'));

        // The tabs and the notice (27 columns) just fit at 96, with the gap between them.
        assertThat(TestScreens.render(app::render, 96, 20)).contains("7 Check Threads: not for Lucene 2.x");
        String narrow = TestScreens.render(app::render, 80, 20);
        assertThat(narrow.lines().findFirst().orElseThrow())
                .contains("7 Check Threads: ")
                .endsWith("…");
    }

    /** A new commit that adds KNN vectors to an index that a runtime reads brings the KNN mode (ADR 0060). */
    @Test
    void aReopenOffersWhatTheNewCommitAdds() {
        ClientPlay play = oldLucenePlay(Feature.REOPEN);
        App app = play.app;
        play.key(key('5'));
        play.key(key('m'));
        assertThat(render(app)).doesNotContain(" KNN · ");

        assertThat(app.handleKey(key('R'))).hasValue(new Action.Reopen());
        IndexField embedding = new IndexField(
                "embedding",
                2,
                IndexOptions.NONE,
                false,
                false,
                false,
                DocValuesType.NONE,
                0,
                0,
                4,
                Optional.of(VectorEncoding.FLOAT32),
                Optional.of(VectorSimilarity.COSINE),
                Optional.empty());
        Set<Feature> features = EnumSet.of(
                Feature.INDEX_STATS,
                Feature.DOCUMENTS,
                Feature.STORED_VALUES,
                Feature.TERM_VECTORS,
                Feature.TERMS,
                Feature.POSTINGS,
                Feature.CLASSIC_SEARCH,
                Feature.REOPEN,
                Feature.KNN_VECTORS);
        play.reopen(withFields(stats("/data/old"), field("id", 0), field("body", 1), embedding), features);
        play.key(key('m'));
        assertThat(render(app)).contains(" KNN · embedding");
    }

    @Test
    void anOldLuceneIndexOpensOnTheOverviewFromAScreenItLacks() {
        App app = appWithFields();
        app.handleKey(key('4'));
        App old = oldLuceneApp();
        assertThat(render(old)).contains("Lucene 2.x");
        // The commits screen was shown: the overview is shown instead.
        app.opened(stats("/data/old"), List.of(), Set.of(Feature.INDEX_STATS), "3.6.2");
        assertThat(render(app)).doesNotContain("r read again");
    }

    /** {@code g} and {@code letter}: a jump of the go-to menu (ADR 0120). */
    private static Optional<Action> goTo(App app, char letter) {
        assertThat(app.handleKey(key('g'))).isEmpty();
        return app.handleKey(key(letter));
    }

    /** The key list that {@code ?} opens, which it closes again. */
    private static String keyList(App app) {
        app.handleKey(key('?'));
        String list = TestScreens.render(app::render, 160, 60);
        app.handleKey(key(KeyCode.ESCAPE));
        return list;
    }

    private static String legend(App app) {
        return TestScreens.render(app::render, 240, 30);
    }

    @Test
    void anOldLuceneIndexLeavesOutTheDocumentKeysItLacks() {
        ClientPlay play = oldLucenePlay();
        App app = play.app;
        assertThat(play.key(key('2'))).isEmpty();
        assertThat(legend(app))
                .contains("⏎ term vector", "v view", "E export")
                .doesNotContain("I indexed terms", "t point format");

        assertThat(play.key(key('I'))).isEmpty();
        assertThat(render(app)).contains("Rebuild: not for Lucene 2.x");
        assertThat(play.goTo('m')).isEmpty();
        assertThat(render(app)).contains("Similar: not for Lucene 2.x");
    }

    @Test
    void anOldLuceneIndexFetchesNoPositionsForAPosting() {
        ClientPlay play = oldLucenePlay();
        App app = play.app;
        play.key(key('3'));
        assertThat(legend(app)).contains("/ seek", "⏎ open doc").doesNotContain("E export");
        assertThat(play.key(key('E'))).isEmpty();
        assertThat(render(app)).contains("Export: not for Lucene 2.x");

        play.key(key(KeyCode.ENTER));
        play.key(key(KeyCode.ENTER));
        assertThat(play.key(key(KeyCode.ENTER))).isEmpty();
        assertThat(play.lastFetched()).isZero();
        assertThat(play.server.calls(Methods.GET_POSITIONS)).isEmpty();
    }

    @Test
    void anOldLuceneIndexSearchesWithAClassicQueryOnly() {
        ClientPlay play = oldLucenePlay();
        App app = play.app;
        assertThat(play.key(key('5'))).isEmpty();
        assertThat(legend(app))
                .contains("/ query", "⏎ open doc")
                .doesNotContain("m mode", "s/S sort", "v view", "x explain", "b/B browse");
        assertThat(play.key(key('m'))).isEmpty();
        assertThat(render(app)).contains("Other modes: not for Lucene 2.x");

        play.key(key('/'));
        typed(app, "q");
        assertThat(play.key(key(KeyCode.ENTER))).isEmpty();
        StartSearchParams start = lastSearch(play);
        assertThat(start.query().classic()).isPresent();
        assertThat(start.highlight()).isEmpty();
        play.jobStarted(Methods.START_SEARCH);
        play.answered(Methods.GET_SEARCH, page(0, 1));

        assertThat(play.key(key('x'))).isEmpty();
        assertThat(render(app)).contains("Explain: not for Lucene 2.x");
        assertThat(play.key(key('s'))).isEmpty();
        assertThat(legend(app)).contains("Similarity and sort: not for Lucene 2.x");
    }

    @Test
    void withoutAReaderOnlyTheCommitsScreenWorks() {
        App app = appWithFields();
        app.handleKey(key('2'));

        assertThat(openedWithoutReader(app)).isEmpty();
        String screen = render(app);
        assertThat(screen)
                .contains("no reader", "4 Commits", "Reading the commits…", "r read again")
                .doesNotContain("R reopen");

        assertThat(app.handleKey(key('2'))).isEmpty();
        assertThat(render(app)).contains("Documents: needs a reader", "r read again");
        assertThat(app.handleKey(key('5'))).isEmpty();
        assertThat(render(app)).contains("Search: needs a reader");
        assertThat(app.handleKey(key('R'))).isEmpty();
        assertThat(render(app)).contains("Reopen: needs a reader");
        app.handleKey(key('1'));
        assertThat(render(app)).contains("Reader     none").doesNotContain("needs a reader");

        assertThat(app.handleKey(key('c'))).hasValue(new Action.Close());
        app.closed();
        assertThat(app.hasIndex()).isFalse();
    }

    @Test
    void openingWithoutAReaderKeepsTheAnalysisScreen() {
        App app = app();
        app.handleKey(key('6'));
        openedWithoutReader(app);
        assertThat(render(app)).contains("Analyzer");
    }

    @Test
    void opensWithoutAReaderFromThePrompt() {
        ClientPlay play = new ClientPlay(app());
        play.key(key('o'));
        typed(play.app, "/data/broken");
        play.key(ctrl('n'));

        play.key(key(KeyCode.ENTER));

        assertThat(play.server.last(Methods.OPEN_INDEX).params())
                .isEqualTo(new OpenIndexParams(
                        "/data/broken", Optional.of(DirectoryImpl.FS), Optional.of(OpenMode.DIRECTORY_ONLY)));
    }

    @Test
    void aCorruptIndexOffersToOpenItWithoutAReader() {
        ClientPlay play = new ClientPlay(app());
        play.perform(Optional.of(play.app.openPath("/data/broken", OpenMode.READER)));

        openFails(play, ErrorCode.CORRUPT_INDEX, "Corrupt index");

        assertThat(render(play.app)).contains("^N and Enter open it without a reader.");
    }

    @Test
    void aFailedReopenKeepsTheIndexAndSaysWhy() {
        App app = appWithFields();
        app.handleKey(key('R'));

        app.reopenFailed("Corrupt index");

        assertThat(render(app)).contains("Reopen failed: Corrupt index", "Path       /data/idx");
    }

    @Test
    void theTabsMakeRoomForALongNotice() {
        App app = appWithFields();
        assertThat(render(app)).contains("6 Analysis │ 7 Check");
        app.reopenFailed("Corrupt index");

        assertThat(render(app)).contains("6 Analysis│7 Check", "Reopen failed: Corrupt index");
    }

    @Test
    void theTabsMarkTheSelectedScreen() {
        ClientPlay play = new ClientPlay(app());
        play.open(withFields(stats("/data/idx"), field("id", 0), field("body", 1), field("rank", 2, false)));
        App app = play.app;
        play.key(key('5'));

        var buffer = TestScreens.buffer(app::render, 100, 20);
        String tabs = TestScreens.text(buffer).lines().findFirst().orElseThrow();
        int search = tabs.indexOf("5 Search");
        assertThat(buffer.get(search, 0).style().addModifiers()).contains(dev.tamboui.style.Modifier.REVERSED);
        assertThat(buffer.get(tabs.indexOf("1 Overview"), 0).style().addModifiers())
                .doesNotContain(dev.tamboui.style.Modifier.REVERSED);
        assertThat(render(app)).contains("Classic query · default field");
    }

    /** The app with the fields id, body and rank, over an overview's session that the test plays. */
    private static ClientPlay played(App app) {
        ClientPlay play = new ClientPlay(app).terms("id", "1", "2");
        play.open(withFields(stats("/data/idx"), field("id", 0), field("body", 1), field("rank", 2, false)));
        return play;
    }

    private static FieldTerms terms(String field, long uniqueTerms, TopTerm... top) {
        return new FieldTerms(field, uniqueTerms, List.of(top));
    }

    private static OverviewView version(OverviewView view, long version) {
        return new OverviewView(
                view.session(),
                version,
                view.stats(),
                view.skipped(),
                view.topN(),
                view.sort(),
                view.descending(),
                view.rows(),
                view.selectedRow(),
                view.totalTerms(),
                view.topTerms(),
                view.storedFields(),
                view.scanning(),
                view.busy(),
                view.schema());
    }

    @Test
    void enterScansTheSelectedFieldThroughTheSessionAndShowsItsProgress() {
        App app = app();
        ClientPlay play = played(app);

        Optional<Action> scan = app.handleKey(key(KeyCode.ENTER));
        assertThat(scan).hasValue(new Action.ScanOverviewFields(1, List.of("id")));
        assertThat(play.perform(scan)).isEmpty();
        play.scanStarted();
        play.scanRunning(1024);
        assertThat(render(app)).contains("1024…", "Esc cancel scan");
        // A running scan is not started again.
        assertThat(app.handleKey(key(KeyCode.ENTER))).isEmpty();

        play.scanDone(terms("id", 3));
        assertThat(render(app)).contains("id: 3 terms, top 0");
    }

    @Test
    void theOverviewsKeysWaitForTheAnswerBeforeThem() {
        App app = app();
        ClientPlay play = played(app);

        Optional<Action> down = app.handleKey(key(KeyCode.DOWN));
        assertThat(down).hasValue(new Action.SelectOverviewField(1, 1));
        assertThat(app.handleKey(key(KeyCode.DOWN))).isEmpty();
        assertThat(app.handleKey(key(KeyCode.DOWN))).isEmpty();
        assertThat(app.overviewWaiting()).isTrue();

        // The answer takes the next key, against the view that it brought.
        Optional<Action> next = app.overviewLink.answered(play.session().selectField(1));
        assertThat(next).hasValue(new Action.SelectOverviewField(1, 2));
        play.perform(next);

        assertThat(app.overviewWaiting()).isFalse();
        assertThat(wide(app)).contains("Terms: rank");
    }

    @Test
    void aViewOfAnotherSessionOrAnOlderOneIsDropped() {
        App app = app();
        ClientPlay play = played(app);
        OverviewView selected = play.session().selectField(2);

        app.overviewLink.fetched(version(selected, 1));
        assertThat(wide(app)).contains("Terms: id");
        app.overviewLink.fetched(new OverviewView(
                9,
                9,
                selected.stats(),
                selected.skipped(),
                selected.topN(),
                selected.sort(),
                selected.descending(),
                selected.rows(),
                selected.selectedRow(),
                selected.totalTerms(),
                selected.topTerms(),
                selected.storedFields(),
                selected.scanning(),
                selected.busy(),
                selected.schema()));
        assertThat(wide(app)).contains("Terms: id");

        app.overviewLink.fetched(selected);
        assertThat(wide(app)).contains("Terms: rank");
    }

    @Test
    void aNotificationFetchesTheNewestViewOnce() {
        App app = app();
        ClientPlay play = played(app);
        OverviewView view = play.session().view();

        assertThat(app.sessionChanged(new SessionChanged(1, 5, false))).hasValue(new Action.FetchOverview(1));
        // A fetch is under way, and the others aren't the overview's.
        assertThat(app.sessionChanged(new SessionChanged(1, 6, false))).isEmpty();
        assertThat(app.sessionChanged(new SessionChanged(7, 9, false))).isEmpty();
        assertThat(app.sessionChanged(new SessionChanged(1, 9, true))).isEmpty();
        // The terms screen's session, 2, is fetched on its own.
        assertThat(app.sessionChanged(new SessionChanged(2, 9, false))).hasValue(new Action.FetchTerms(2));

        // Version 6 came meanwhile, so it is fetched next.
        assertThat(app.overviewLink.fetched(version(view, 5))).hasValue(new Action.FetchOverview(1));
        assertThat(app.overviewLink.fetched(version(view, 6))).isEmpty();
        assertThat(app.overviewWaiting()).isFalse();
        assertThat(app.sessionChanged(new SessionChanged(1, 6, false))).isEmpty();
    }

    @Test
    void findsTheStoredFieldsThroughTheSession() {
        App app = app();
        ClientPlay play = played(app);

        Optional<Action> scan = app.handleKey(key('f'));
        assertThat(scan).hasValue(new Action.ScanOverviewStoredFields(1));
        play.perform(scan);
        play.storedFieldsStarted();
        assertThat(wide(app)).contains("stored fields 0/", "Esc cancel scan");
        // A running scan is not started again.
        assertThat(app.handleKey(key('f'))).isEmpty();

        play.storedFieldsDone(new StoredFields(List.of(new StoredField("id", 2, 3)), 1, 0, 4));
        assertThat(wide(app)).contains("1 stored", "f stored fields").doesNotContain("Esc cancel scan");
    }

    @Test
    void bBrowsesTheDocumentsThatStoreTheSelectedField() {
        App app = app();
        ClientPlay play = new ClientPlay(app);
        play.open(withDocs(stats("/data/idx"), 3, field("id", 0), field("body", 1)));
        assertThat(wide(app)).contains("b/B docs storing it");

        assertThat(play.key(key('b'))).isEmpty();
        StartFilterParams params =
                (StartFilterParams) play.server.last(Methods.START_FILTER).params();
        assertThat(params.storedField()).contains("id");
        assertThat(params.query()).isEmpty();
        assertThat(params.pattern()).isEmpty();
        assertThat(params.includeDeleted()).isFalse();
        assertThat(render(app)).contains("2 Documents");

        app.handleKey(key('1'));
        assertThat(play.key(key('B'))).isEmpty();
        assertThat(((StartFilterParams) play.server.last(Methods.START_FILTER).params()).includeDeleted())
                .isTrue();

        // Once the stored fields are known, a field that no document stores has nothing to browse.
        app.handleKey(key('1'));
        play.key(key('f'));
        play.storedFieldsStarted();
        play.storedFieldsDone(new StoredFields(List.of(new StoredField("id", 2, 3)), 1, 0, 4));
        play.key(key('j'));
        assertThat(app.handleKey(key('b'))).isEmpty();
        assertThat(wide(app)).contains("No document stores body");
    }

    @Test
    void escCancelsTheStoredFieldsScanAndAFailureIsShown() {
        App app = app();
        ClientPlay play = played(app);
        play.key(key('f'));
        long job = play.storedFieldsStarted();

        Optional<Action> cancel = app.handleKey(key(KeyCode.ESCAPE));
        assertThat(cancel).hasValue(new Action.CancelOverview(1));
        play.perform(cancel);
        assertThat(play.cancelled()).containsExactly(job);
        assertThat(wide(app)).doesNotContain("Esc cancel scan");

        play.key(key('f'));
        play.storedFieldsStarted();
        play.storedFieldsFailed(new RpcException(ErrorCode.INDEX_NOT_READABLE, "Cannot read"));
        assertThat(wide(app)).contains("Stored fields failed: Cannot read");
    }

    @Test
    void scansAllFieldsOneAfterAnother() {
        App app = app();
        ClientPlay play = played(app);

        Optional<Action> all = app.handleKey(key('a'));
        assertThat(all).hasValue(new Action.ScanOverviewFields(1, List.of("id", "body")));
        play.perform(all);
        play.scanStarted();
        assertThat(render(app)).contains("queued");

        play.scanDone(terms("id", 3));
        play.scanStarted();
        play.scanFailed(new RpcException(ErrorCode.INDEX_NOT_READABLE, "Cannot read"));
        assertThat(wide(app)).contains("failed");
        assertThat(app.scanning()).isFalse();

        // A failed field is scanned again; the others are done or have no postings.
        assertThat(app.handleKey(key('a'))).hasValue(new Action.ScanOverviewFields(1, List.of("body")));
    }

    @Test
    void escCancelsTheScansBeforeItQuits() {
        App app = app();
        ClientPlay play = played(app);
        play.key(key('a'));
        long job = play.scanStarted();

        Optional<Action> cancel = app.handleKey(key(KeyCode.ESCAPE));
        assertThat(cancel).hasValue(new Action.CancelOverview(1));
        play.perform(cancel);

        assertThat(play.cancelled()).containsExactly(job);
        assertThat(render(app)).doesNotContain("queued").doesNotContain("…");
        assertThat(app.handleKey(key(KeyCode.ESCAPE))).hasValue(new Action.Quit());
    }

    @Test
    void escRightAfterAScanWaitsForItsAnswerAndStopsIt() throws Exception {
        App app = app();
        ClientPlay play = played(app);
        assertThat(app.handleKey(key('a'))).hasValue(new Action.ScanOverviewFields(1, List.of("id", "body")));

        assertThat(app.handleKey(key(KeyCode.ESCAPE))).isEmpty();

        // The answer, a scan that runs, takes the Esc that waited for it.
        Optional<Action> cancel = app.overviewLink.answered(play.session().scanFields(List.of("id", "body")));
        assertThat(cancel).hasValue(new Action.CancelOverview(1));
    }

    @Test
    void enterIgnoresAFieldWithoutPostings() {
        App app = app();
        ClientPlay play = played(app);
        play.key(key(KeyCode.END));

        assertThat(app.handleKey(key(KeyCode.ENTER))).isEmpty();
        assertThat(app.scanning()).isFalse();
    }

    @Test
    void plusAndMinusChangeTheTopNOfTheNextScans() {
        App app = app();
        ClientPlay play = played(app);
        assertThat(app.handleKey(key('-'))).hasValue(new Action.SetOverviewTopN(1, 20));
        play.perform(Optional.of(new Action.SetOverviewTopN(1, 20)));
        play.key(key(KeyCode.ENTER));
        assertThat(play.server.last(Methods.START_FIELD_TERM_SCAN).params())
                .isEqualTo(new StartFieldTermScanParams("id", 20));
        // id has more terms than the 20 it got.
        play.scan(terms("id", 30));
        assertThat(app.handleKey(key(KeyCode.ENTER))).isEmpty();

        play.key(key('+'));
        assertThat(TestScreens.render(app::render, 140, 30)).contains("id: 30 terms, top 0 (⏎ top 50)");
        // A scan for 20 isn't enough any more.
        assertThat(app.handleKey(key(KeyCode.ENTER))).hasValue(new Action.ScanOverviewFields(1, List.of("id")));
        app.overviewLink.failed(null);

        // The top N is kept for another index.
        play.key(key('+'));
        assertThat(app.overviewTopN()).isEqualTo(100);
        play.open(withFields(stats("/data/idx"), field("id", 0)));
        play.key(key(KeyCode.ENTER));
        assertThat(play.server.last(Methods.START_FIELD_TERM_SCAN).params())
                .isEqualTo(new StartFieldTermScanParams("id", 100));
    }

    @Test
    void openingAnotherIndexForgetsTheScans() {
        App app = app();
        ClientPlay play = played(app);
        play.key(key('a'));
        play.scanStarted();

        play.open(stats("/data/other"));

        assertThat(app.scanning()).isFalse();
        assertThat(app.handleKey(key(KeyCode.ESCAPE))).hasValue(new Action.Quit());
    }

    @Test
    void reopeningKeepsTheScanOfAnUnchangedIndexAndForgetsItOtherwise() {
        App app = app();
        ClientPlay play = played(app);
        play.key(key('a'));
        play.scanStarted();
        app.handleKey(key('R'));

        app.reopenUnchanged(reopenResult(1));
        assertThat(app.scanning()).isTrue();

        app.handleKey(key('R'));
        play.reopen(stats("/data/idx"), Feature.all());
        assertThat(app.scanning()).isFalse();
    }

    @Test
    void escCancelsAScanFromAnyScreen() {
        App app = app();
        ClientPlay play = played(app);
        play.key(key('a'));
        play.scanStarted();
        app.handleKey(key('4'));
        assertThat(render(app)).contains("Esc cancel scan");

        assertThat(app.handleKey(key(KeyCode.ESCAPE))).hasValue(new Action.CancelOverview(1));
        // The screens that aren't ported take no overview keys.
        assertThat(app.handleKey(key('a'))).isEmpty();
    }

    private static GetCommitsResult list(Commit... commits) {
        return new GetCommitsResult(List.of(commits), List.of());
    }

    private static Commit commit(long generation, boolean current) {
        return new Commit(generation, "segments_" + generation, current, 1, 1, 1, 0, "10.5.2", Map.of());
    }

    /** An index with the fields id and body, opened through the client's sessions. */
    private static ClientPlay playWithFields() {
        ClientPlay play = new ClientPlay(app());
        play.open(withFields(stats("/data/idx"), field("id", 0), field("body", 1)));
        return play;
    }

    @Test
    void switchesToTheCommitsAndFetchesThem() {
        ClientPlay play = playWithFields();
        App app = play.app;

        assertThat(play.key(key('4'))).isEmpty();
        assertThat(render(app)).contains("Reading the commits…");
        play.commitsListed(0, list(commit(2, true), commit(1, false)));
        play.commitRead(0, new GetCommitResult(commit(2, true), List.of(), List.of()));
        String screen = render(app);
        assertThat(screen).contains("4 Commits", "No segments.", "r read again");

        assertThat(play.key(key(KeyCode.DOWN))).isEmpty();
        assertThat(play.server.last(Methods.GET_COMMIT).params()).isEqualTo(new GetCommitParams(1, OptionalInt.of(0)));
        assertThat(play.key(key('r'))).isEmpty();
        assertThat(play.server.pending(Methods.GET_COMMITS)).hasSize(1);
    }

    /** A segment of a commit, as {@code getCommit} lists it. */
    private static Segment commitSegment(String name, int docBase, int maxDoc) {
        return new Segment(
                name,
                Optional.empty(),
                maxDoc,
                docBase,
                0,
                0,
                OptionalLong.empty(),
                OptionalLong.empty(),
                OptionalLong.empty(),
                0,
                0,
                "10.5.2",
                Optional.empty(),
                Optional.of("Lucene104"),
                Optional.empty(),
                List.of(),
                Optional.empty(),
                false,
                false,
                Optional.empty(),
                OptionalLong.empty(),
                Map.of(),
                Map.of());
    }

    @Test
    void enterOnASegmentShowsItsDocumentsPinnedToIt() {
        IndexCommitStats index = new IndexCommitStats(
                "/data/idx",
                0,
                "segments_2",
                2,
                1,
                2,
                5,
                5,
                10,
                "10.5.2",
                Optional.empty(),
                Map.of(),
                List.of(new ReaderSegment("_0", 0, 3, 3), new ReaderSegment("_1", 3, 2, 2)));
        ClientPlay play = new ClientPlay(app());
        play.open(new GetIndexStatsResult(
                "/data/idx", "MMapDirectory", 2, 5, 5, List.of(index), List.of(field("id", 0))));
        App app = play.app;
        play.key(key('4'));
        play.commitsListed(0, list(commit(2, true), commit(1, false)));
        play.commitRead(
                0,
                new GetCommitResult(
                        commit(2, true), List.of(commitSegment("_0", 0, 3), commitSegment("_1", 3, 2)), List.of()));

        // A segment of the older commit, merged away since.
        assertThat(play.key(key(KeyCode.DOWN))).isEmpty();
        play.commitRead(0, new GetCommitResult(commit(1, false), List.of(commitSegment("_5", 0, 3)), List.of()));
        play.key(key(KeyCode.ENTER));
        assertThat(render(app)).contains("⏎ documents");
        assertThat(play.key(key(KeyCode.ENTER))).isEmpty();
        assertThat(render(app)).contains("_5 isn't in the opened commit", "4 Commits");

        play.key(KeyEvent.ofKey(KeyCode.TAB, KeyModifiers.SHIFT));
        play.key(key(KeyCode.UP));
        play.key(key(KeyCode.ENTER));
        play.key(key(KeyCode.DOWN));
        assertThat(play.key(key(KeyCode.ENTER))).isEmpty();
        assertThat(play.lastFetched()).isEqualTo(3);
        assertThat(render(app)).contains("Document segment _1 ", "#3 of 0–4   _1 #0 of 0–1");
        // ← stays in the segment.
        assertThat(play.key(key(KeyCode.LEFT))).isEmpty();
        assertThat(play.lastFetched()).isEqualTo(3);
        assertThat(render(app)).contains("first document of _1");
    }

    /** On the terms screen of an index of 3 documents in segment _0, with id's terms "1" and "2" and body's "text". */
    private static ClientPlay playOnSegmentTerms() {
        ClientPlay play = new ClientPlay(app()).terms("id", "1", "2").terms("body", "text");
        play.open(new GetIndexStatsResult(
                "/data/idx",
                "MMapDirectory",
                1,
                3,
                3,
                List.of(index("/data/idx", 0, 3, "segments_1")),
                List.of(field("id", 0), field("body", 1))));
        assertThat(play.key(key('3'))).isEmpty();
        return play;
    }

    @Test
    void backspaceRetracesTheJumps() {
        ClientPlay play = playOnSegmentTerms();
        App app = play.app;
        assertThat(legend(app)).doesNotContain("⌫ back");
        assertThat(play.key(key(KeyCode.BACKSPACE))).isEmpty();

        // Terms ⏎ → documents.
        play.key(key(KeyCode.ENTER));
        play.key(key(KeyCode.ENTER));
        assertThat(play.key(key(KeyCode.ENTER))).isEmpty();
        assertThat(play.lastFetched()).isZero();
        assertThat(legend(app)).contains("⌫ back", "g go to");

        // Documents C → the commits screen, on the document's segment of the opened commit.
        assertThat(play.goTo('c')).isEmpty();
        play.commitsListed(0, list(commit(2, false), commit(1, true)));
        play.commitRead(0, new GetCommitResult(commit(1, true), List.of(commitSegment("_0", 0, 3)), List.of()));
        assertThat(legend(app)).contains("Segments of segments_1", "Segment _0", "⏎ documents", "⌫ back");

        // Back to the document as it was left, then to the terms.
        assertThat(play.key(key(KeyCode.BACKSPACE))).isEmpty();
        assertThat(legend(app)).contains("Document ", "#0 of 0–2");
        assertThat(play.key(key(KeyCode.BACKSPACE))).isEmpty();
        assertThat(legend(app)).contains("id (/ seeks)", "Postings (2)").doesNotContain("⌫ back");
        assertThat(play.key(key(KeyCode.BACKSPACE))).isEmpty();
        assertThat(legend(app)).contains("id (/ seeks)");
    }

    /** Document 0 with the fields id and body, body selected once {@code ↓} is pressed. */
    private static GetDocumentResult documentWithBody(int docId) {
        return new GetDocumentResult(
                docId,
                false,
                List.of(
                        new DocumentField(
                                "id",
                                OptionalLong.empty(),
                                List.of(new StoredValue(StoredType.STRING, "doc-" + docId, false)),
                                Optional.empty(),
                                false,
                                Optional.empty()),
                        new DocumentField(
                                "body",
                                OptionalLong.empty(),
                                List.of(new StoredValue(StoredType.STRING, "text", false)),
                                Optional.empty(),
                                false,
                                Optional.empty())));
    }

    /** {@code g} lists the jumps of the selection above the footer; {@code g g} goes to the top (ADR 0120). */
    @Test
    void theGoToMenuListsTheJumpsOfTheSelectionAndGGoesToTheTop() {
        ClientPlay play = playOnSegmentTerms();
        App app = play.app;
        play.documents(AppTest::documentWithBody);
        play.key(key(KeyCode.ENTER));
        play.key(key(KeyCode.ENTER));
        play.key(key(KeyCode.ENTER));
        play.key(key(KeyCode.DOWN));
        assertThat(legend(app)).contains("g go to");

        assertThat(play.key(key('g'))).isEmpty();
        assertThat(legend(app)).contains("Go to", "t  terms of body", "c  commit of segment _0", "g  top");
        // g again: the top, as Home, and the menu is closed.
        assertThat(play.key(key('g'))).isEmpty();
        assertThat(legend(app)).doesNotContain("Go to");
        play.key(key('g'));
        assertThat(legend(app)).contains("t  terms of id");
        // Any other key closes it and does nothing else.
        assertThat(play.key(key('q'))).isEmpty();
        assertThat(legend(app)).doesNotContain("Go to").contains("Document ");
    }

    /** {@code ?} lists every key of the shown screen, the jumps of its selection and the app's (ADR 0120). */
    @Test
    void questionMarkListsTheKeysOfTheShownScreen() {
        ClientPlay play = playOnSegmentTerms();
        App app = play.app;
        play.documents(AppTest::documentWithBody);
        play.key(key(KeyCode.ENTER));
        play.key(key(KeyCode.ENTER));
        play.key(key(KeyCode.ENTER));

        assertThat(keyList(app))
                .contains("Keys  About · Documents")
                .containsPattern("Sort +s/S +sort")
                .containsPattern("n +number format")
                .containsPattern("g t +terms of id")
                .containsPattern("Tab/Shift\\+Tab +next / previous panel")
                .containsPattern("App +q +quit");
        // The footer has the common keys only.
        assertThat(app.footerKeys().text())
                .contains("←→ doc", "s/S sort", "g go to", "? keys")
                .doesNotContain("n number format", "q quit", "1-7");
    }

    @Test
    void backspaceShowsTheTermsAsTheJumpLeftThem() {
        ClientPlay play = playOnSegmentTerms();
        App app = play.app;
        play.key(key(KeyCode.ENTER));
        play.key(key(KeyCode.ENTER));
        play.documents(AppTest::documentWithBody);
        assertThat(play.key(key(KeyCode.ENTER))).isEmpty();
        assertThat(play.lastFetched()).isZero();

        // g t on body: the terms screen shows body's terms and postings.
        play.key(key(KeyCode.DOWN));
        play.postings(new GetPostingsResult(1, 1, List.of(new Posting(1, false, null, null)), OptionalInt.empty()));
        assertThat(play.goTo('t')).isEmpty();
        assertThat(legend(app)).contains("body (/ seeks)", "Postings (1)");

        // Back to the document, which fetches nothing, and whose ] steps along id/1's postings.
        assertThat(play.key(key(KeyCode.BACKSPACE))).isEmpty();
        assertThat(legend(app)).contains("Document ", "[ ] term docs");
        assertThat(play.key(key(']'))).isEmpty();
        assertThat(play.lastFetched()).isEqualTo(2);

        // Back to the terms of id at 1, with the posting ] stepped to.
        assertThat(play.key(key(KeyCode.BACKSPACE))).isEmpty();
        assertThat(legend(app)).contains("id (/ seeks)", "Postings (2)").doesNotContain("body (/ seeks)");
    }

    @Test
    void backspaceShowsTheDocumentAsTheJumpLeftIt() {
        ClientPlay play = playOnSegmentTerms();
        App app = play.app;
        play.key(key(KeyCode.ENTER));
        play.key(key(KeyCode.ENTER));
        assertThat(play.key(key(KeyCode.ENTER))).isEmpty();
        assertThat(play.lastFetched()).isZero();

        // m searches for documents like it; ⏎ on a hit shows document 2.
        assertThat(play.goTo('m')).isEmpty();
        play.jobStarted(Methods.START_SEARCH);
        play.answered(Methods.GET_SEARCH, page(2));
        assertThat(play.key(key(KeyCode.ENTER))).isEmpty();
        assertThat(play.lastFetched()).isEqualTo(2);
        assertThat(legend(app)).contains("[ ] hits");

        // Back to the search, then to document 0 of the term, fetched again.
        play.key(key(KeyCode.BACKSPACE));
        assertThat(legend(app)).contains("5 Search");
        assertThat(play.key(key(KeyCode.BACKSPACE))).isEmpty();
        assertThat(play.lastFetched()).isZero();
        assertThat(legend(app)).contains("Document ", "[ ] term docs").doesNotContain("[ ] hits");
    }

    @Test
    void backspaceShowsTheSearchAsTheJumpLeftIt() {
        ClientPlay play = playOnSegmentTerms();
        App app = play.app;
        // s searches the term id:1; ⏎ on its first hit shows document 0.
        assertThat(play.goTo('s')).isEmpty();
        play.jobStarted(Methods.START_SEARCH);
        play.answered(Methods.GET_SEARCH, page(0, 2));
        assertThat(play.key(key(KeyCode.ENTER))).isEmpty();
        assertThat(play.lastFetched()).isZero();

        // m searches for documents like it, whose job still runs.
        assertThat(play.goTo('m')).isEmpty();
        long like = play.jobStarted(Methods.START_SEARCH);
        assertThat(legend(app)).contains("More like this document");

        // Back to the document, which cancels the search like it; ] steps along id:1's hits.
        assertThat(play.key(key(KeyCode.BACKSPACE))).isEmpty();
        assertThat(play.cancelled()).containsExactly(like);
        assertThat(legend(app)).contains("Document ", "[ ] hits");
        assertThat(play.key(key(']'))).isEmpty();
        assertThat(play.lastFetched()).isEqualTo(2);

        // Back to the search of id:1, on the hit ] stepped to.
        assertThat(play.key(key(KeyCode.BACKSPACE))).isEmpty();
        assertThat(legend(app)).contains("Term · field id", "2 hits").doesNotContain("More like this");
        assertThat(play.key(key('x'))).isEmpty();
        assertThat(((StartExplainParams) play.server.last(Methods.START_EXPLAIN).params()).docId())
                .isEqualTo(2);
    }

    @Test
    void backspaceShowsTheCommitsAsTheJumpLeftThem() {
        IndexCommitStats index = new IndexCommitStats(
                "/data/idx",
                0,
                "segments_2",
                2,
                1,
                2,
                5,
                5,
                10,
                "10.5.2",
                Optional.empty(),
                Map.of(),
                List.of(new ReaderSegment("_0", 0, 3, 3), new ReaderSegment("_1", 3, 2, 2)));
        ClientPlay play = new ClientPlay(app());
        play.open(new GetIndexStatsResult(
                "/data/idx", "MMapDirectory", 2, 5, 5, List.of(index), List.of(field("id", 0))));
        App app = play.app;
        play.key(key('4'));
        play.commitsListed(0, list(commit(2, true)));
        play.commitRead(
                0,
                new GetCommitResult(
                        commit(2, true), List.of(commitSegment("_0", 0, 3), commitSegment("_1", 3, 2)), List.of()));

        // ⏎ on segment _0 shows its documents; i goes to document 3, of _1, and C shows _1.
        play.key(key(KeyCode.ENTER));
        assertThat(play.key(key(KeyCode.ENTER))).isEmpty();
        assertThat(play.lastFetched()).isZero();
        play.key(key('i'));
        play.key(key('3'));
        assertThat(play.key(key(KeyCode.ENTER))).isEmpty();
        assertThat(play.lastFetched()).isEqualTo(3);
        assertThat(play.goTo('c')).isEmpty();
        assertThat(legend(app)).contains("Segment _1");

        // Back to document 3, then to the commits screen on _0.
        play.key(key(KeyCode.BACKSPACE));
        assertThat(legend(app)).contains("Document ");
        play.key(key(KeyCode.BACKSPACE));
        assertThat(legend(app)).contains("Segment _0").doesNotContain("Segment _1");
    }

    @Test
    void theTermsNoteEndsWhenTheScreenIsLeft() {
        App app = app();
        IndexField price = new IndexField(
                "price",
                1,
                IndexOptions.NONE,
                false,
                false,
                false,
                DocValuesType.NONE,
                1,
                8,
                0,
                Optional.empty(),
                Optional.empty(),
                Optional.empty());
        ClientPlay play = new ClientPlay(app).terms("id", "1", "2");
        play.open(new GetIndexStatsResult(
                "/data/idx",
                "MMapDirectory",
                1,
                3,
                3,
                List.of(index("/data/idx", 0, 3, "segments_1")),
                List.of(field("id", 0), price)));
        play.key(key('3'));
        assertThat(play.key(key(KeyCode.DOWN))).isEmpty();
        PointValue value = new PointValue(List.of("00"));
        play.server
                .last(Methods.GET_POINT_TREE)
                .complete(new GetPointTreeResult(
                        "price",
                        1,
                        1,
                        8,
                        3,
                        3,
                        Optional.of(value),
                        Optional.of(value),
                        List.of(new PointSegment(0, 0, Optional.of("_0"), 0, 3, 3, 3, value, value))));
        play.deliver();
        play.goTo('s');
        assertThat(legend(app)).contains("g s searches terms only");

        play.key(key('2'));
        play.key(key('3'));
        assertThat(legend(app)).contains("price · 1 segment").doesNotContain("terms only");
    }

    @Test
    void aReopenForgetsWhatTheJumpsLeft() {
        ClientPlay play = playOnSegmentTerms();
        App app = play.app;
        play.documents(AppTest::documentWithBody);
        play.key(key(KeyCode.ENTER));
        play.key(key(KeyCode.ENTER));
        play.key(key(KeyCode.ENTER));
        play.key(key(KeyCode.DOWN));
        play.goTo('t');

        play.key(key('R'));
        Optional<Action> fetch = play.reopen(
                new GetIndexStatsResult(
                        "/data/idx",
                        "MMapDirectory",
                        1,
                        3,
                        3,
                        List.of(index("/data/idx", 0, 3, "segments_2")),
                        List.of(field("id", 0), field("body", 1))),
                Feature.all());
        assertThat(fetch).isEmpty();

        // Back still goes to the document and then the terms, as they are now: fetched again, on body.
        assertThat(play.key(key(KeyCode.BACKSPACE))).isEmpty();
        assertThat(legend(app)).contains("2 Documents", "⌫ back");
        assertThat(play.key(key(KeyCode.BACKSPACE))).isEmpty();
        assertThat(legend(app)).contains("body (/ seeks)").doesNotContain("⌫ back");
    }

    @Test
    void aNumberKeyForgetsTheJumps() {
        ClientPlay play = playOnSegmentTerms();
        App app = play.app;
        play.key(key(KeyCode.ENTER));
        play.key(key(KeyCode.ENTER));
        play.key(key(KeyCode.ENTER));

        play.key(key('2'));
        assertThat(legend(app)).doesNotContain("⌫ back");
        play.key(key(KeyCode.BACKSPACE));
        assertThat(legend(app)).contains("Document ");
    }

    @Test
    void backspaceInAPromptEditsIt() {
        ClientPlay play = playOnSegmentTerms();
        App app = play.app;
        play.key(key(KeyCode.ENTER));
        play.key(key(KeyCode.ENTER));
        play.key(key(KeyCode.ENTER));

        play.key(key('i'));
        play.key(key('1'));
        play.key(key(KeyCode.BACKSPACE));
        // Still the documents screen, with the prompt open and its keys in the footer.
        assertThat(legend(app))
                .contains("Document ", "type a document id   ⏎ go   Esc cancel")
                .doesNotContain("⌫ back");
        play.key(key(KeyCode.ESCAPE));
        play.key(key(KeyCode.BACKSPACE));
        assertThat(legend(app)).contains("id (/ seeks)");
    }

    @Test
    void goToTermsOpensTheFieldAndGoToSearchSearchesTheTerm() {
        ClientPlay play = playOnSegmentTerms();
        App app = play.app;
        play.key(key(KeyCode.ENTER));
        play.key(key(KeyCode.ENTER));
        play.key(key(KeyCode.ENTER));
        play.key(key('1'));
        play.key(key('2'));

        // The hit's field opens at the hit's term, whose page is fetched again.
        assertThat(play.goTo('t')).isEmpty();
        assertThat(legend(app)).contains("⌫ back");

        // s on the terms screen searches for the term.
        assertThat(play.goTo('s')).isEmpty();
        assertThat(lastSearch(play).query().term()).isPresent();
        assertThat(legend(app)).contains("5 Search");
        play.key(key(KeyCode.BACKSPACE));
        play.key(key(KeyCode.BACKSPACE));
        assertThat(legend(app)).contains("Document ").doesNotContain("⌫ back");
    }

    @Test
    void theJumpsRefuseWhatAnOldLuceneIndexLacks() {
        ClientPlay play = oldLucenePlay();
        App app = play.app;
        assertThat(play.key(key('2'))).isEmpty();
        assertThat(keyList(app)).doesNotContain("g c");
        assertThat(play.goTo('c')).isEmpty();
        assertThat(render(app)).contains("Commits: not for Lucene 2.x");

        play.key(key('3'));
        assertThat(play.goTo('s')).isEmpty();
        assertThat(render(app)).contains("Search term: not for Lucene 2.x");
    }

    /** A runtime searches a term without the rest of search (ADR 0058). */
    @Test
    void anOldLuceneIndexWithTermQueriesSearchesATerm() {
        App app = app();
        ClientPlay play = new ClientPlay(app).terms("id", "1", "2");
        play.open(oldLuceneStats(), List.of(), oldLuceneFeatures(Feature.TOP_TERMS, Feature.TERM_SEARCH), "3.6.2");
        play.key(key(KeyCode.DOWN));
        play.key(key(KeyCode.ENTER));
        play.scan(terms("body", 1, new TopTerm("ff", true, 1, 1)));
        play.key(key(KeyCode.TAB));
        assertThat(wide(app)).contains("g go to");
        assertThat(play.goTo('s')).isEmpty();
        assertThat(lastSearch(play).query().term()).hasValue(new TermQuery("body", new BytesValue("ff", true)));
        assertThat(legend(app)).contains("m mode").doesNotContain("s/S sort");

        play.key(key('3'));
        assertThat(legend(app)).contains("g go to");
        assertThat(play.goTo('s')).isEmpty();
        assertThat(lastSearch(play).query().term()).hasValue(new TermQuery("id", new BytesValue("1", false)));
    }

    @Test
    void anOldLuceneIndexWithRebuildRebuildsADocument() {
        ClientPlay play = oldLucenePlay(Feature.RECONSTRUCT);
        App app = play.app;
        assertThat(play.key(key('2'))).isEmpty();
        assertThat(keyList(app)).containsPattern("I +indexed terms");

        assertThat(play.key(key('I'))).isEmpty();
        assertThat(play.server.last(Methods.START_RECONSTRUCT).params())
                .isEqualTo(new StartReconstructParams(0, Optional.of(List.of("id"))));
        play.jobStarted(Methods.START_RECONSTRUCT);
        play.answered(Methods.GET_RECONSTRUCT, rebuiltId(0));
        app.handleKey(key(KeyCode.TAB));
        app.handleKey(key(KeyCode.END));
        assertThat(render(app)).contains("1 term, from the postings", "  doc-0");
    }

    @Test
    void openingAnotherIndexOnTheCommitsScreenFetchesItsCommits() {
        ClientPlay play = playWithFields();
        App app = play.app;
        play.key(key('4'));
        play.commitsFailed(0, "unreadable");
        assertThat(render(app)).contains("Cannot list the commits: unreadable");

        play.open(stats("/data/other"));
        assertThat(render(app)).contains("4 Commits", "Reading the commits…");
        assertThat(play.server.pending(Methods.GET_COMMITS)).hasSize(1);
    }

    @Test
    void reopeningOnTheCommitsScreenFetchesTheCommitsAgain() {
        ClientPlay play = playWithFields();
        play.key(key('4'));
        play.commitsListed(0, list(commit(1, true)));
        play.commitRead(0, new GetCommitResult(commit(1, true), List.of(), List.of()));
        play.key(key('R'));

        play.reopen(stats("/data/idx"), Feature.all());
        assertThat(play.server.pending(Methods.GET_COMMITS)).hasSize(1);
    }

    private static BytesValue text(String value) {
        return new BytesValue(value, false);
    }

    /** The postings of a term: documents 0 and 2. */
    private static GetPostingsResult postingsOf() {
        return new GetPostingsResult(
                2,
                2,
                List.of(new Posting(0, false, null, null), new Posting(2, false, null, null)),
                OptionalInt.empty());
    }

    /** On the terms screen, with the terms "1" and "2" of {@code id} and the postings of "1". */
    private static ClientPlay playOnTerms() {
        ClientPlay play = new ClientPlay(app()).terms("id", "1", "2");
        play.open(withFields(stats("/data/idx"), field("id", 0), field("body", 1), field("rank", 2, false)));
        assertThat(play.key(key('3'))).isEmpty();
        assertThat(play.app.loadingTerms()).isFalse();
        return play;
    }

    @Test
    void showsTheTermsAndPostingsOfTheFirstField() {
        ClientPlay play = playOnTerms();
        App app = play.app;

        String screen = render(app);
        assertThat(screen)
                .contains("3 Terms", "id (/ seeks)", "Postings (2)", "/ seek", "⏎ open doc", "E export", "←→ column");
        // The terms screen has everything it shows.
        play.key(key('1'));
        assertThat(play.key(key('3'))).isEmpty();
    }

    @Test
    void theSeekPromptTakesTheKeys() {
        ClientPlay play = playOnTerms();
        App app = play.app;
        play.key(key('/'));

        assertThat(play.key(key('q'))).isEmpty();
        assertThat(play.key(key('1'))).isEmpty();
        assertThat(render(app)).contains("type to seek", "⏎/Esc done   Ctrl+U clear", "id at q1");
        assertThat(play.key(key(KeyCode.ESCAPE))).isEmpty();
        assertThat(render(app)).contains("3 Terms", "/ seek");
        assertThat(play.key(key('q'))).hasValue(new Action.Quit());
    }

    @Test
    void reopeningKeepsTheFieldOfTheTermsScreen() {

        ClientPlay play = new ClientPlay(app()).terms("id", "1").terms("body", "b");
        App app = play.app;
        play.open(withFields(stats("/data/idx"), field("id", 0), field("body", 1), field("rank", 2, false)));
        play.key(key('3'));
        play.key(key(KeyCode.DOWN));
        assertThat(legend(app)).contains("body (/ seeks)");
        play.key(key('R'));

        assertThat(play.reopen(
                        withFields(stats("/data/idx"), field("title", 0), field("id", 1), field("body", 2)),
                        Feature.all()))
                .isEmpty();
        assertThat(legend(app)).contains("body (/ seeks)");
        assertThat(play.termsSession().view().selectedRow()).hasValue(2);
    }

    @Test
    void openingAnotherIndexOnTheTermsScreenFetchesItsTerms() {

        ClientPlay play = playOnTerms().terms("title", "t");

        assertThat(play.open(withFields(stats("/data/other"), field("title", 0))))
                .isEmpty();
        assertThat(legend(play.app)).contains("3 Terms", "title (/ seeks)");
    }

    @Test
    void theTermsScreenNeedsAReader() {
        App app = app();
        openedWithoutReader(app);

        assertThat(app.handleKey(key('3'))).isEmpty();
        assertThat(render(app)).contains("Terms: needs a reader", "r read again");
    }

    @Test
    void enterOnATopTermBrowsesItsDocuments() {
        App app = app();
        ClientPlay play = played(app);
        play.key(key(KeyCode.ENTER));
        play.scan(terms("id", 2, new TopTerm("1", false, 1, 1), new TopTerm("2", false, 1, 1)));
        play.key(key(KeyCode.TAB));
        play.key(key(KeyCode.DOWN));
        assertThat(render(app)).contains("⏎ term's docs");

        assertThat(play.key(key(KeyCode.ENTER))).isEmpty();
        assertThat(render(app)).contains("3 Terms", "id at 2 (/ seeks)", "Postings (2)");
    }

    /** An index of three documents with the field {@code id}, over the client's sessions, with id's terms "1" and "2". */
    private static ClientPlay playWithDocuments() {
        ClientPlay play = new ClientPlay(app()).terms("id", "1", "2");
        play.open(withDocs(stats("/data/idx"), 3, field("id", 0)));
        return play;
    }

    private static GetIndexStatsResult withDocs(GetIndexStatsResult stats, int maxDoc, IndexField... fields) {
        return new GetIndexStatsResult(
                stats.path(),
                stats.directoryImpl(),
                stats.segmentCount(),
                maxDoc,
                maxDoc,
                stats.indexes(),
                List.of(fields));
    }

    /** A document with {@code doc-<docId>} stored in {@code id}. */
    private static GetDocumentResult document(int docId) {
        return document(docId, new StoredValue(StoredType.STRING, "doc-" + docId, false));
    }

    private static GetDocumentResult document(int docId, StoredValue id) {
        return new GetDocumentResult(
                docId,
                false,
                List.of(new DocumentField(
                        "id", OptionalLong.empty(), List.of(id), Optional.empty(), false, Optional.empty())));
    }

    @Test
    void switchesToTheDocumentsAndFetchesTheFirst() {
        ClientPlay play = new ClientPlay(app()).pendingDocuments();
        play.open(withDocs(stats("/data/idx"), 3, field("id", 0)));
        App app = play.app;
        assertThat(render(app)).contains("1 Overview");

        // The documents screen's session fetched its first document when the index opened.
        assertThat(play.key(key('2'))).isEmpty();
        assertThat(play.fetched()).containsExactly(0);
        assertThat(app.loadingDocuments()).isTrue();
        play.answered(Methods.GET_DOCUMENT, document(0));
        assertThat(app.loadingDocuments()).isFalse();
        assertThat(render(app)).contains("#0 of 0–2", "doc-0", "←→ doc", "i go to");

        assertThat(play.key(key(KeyCode.RIGHT))).isEmpty();
        play.answered(Methods.GET_DOCUMENT, document(1));
        // Back and forth fetches nothing new.
        assertThat(play.key(key('1'))).isEmpty();
        assertThat(render(app)).contains("Path       /data/idx");
        assertThat(play.key(key('2'))).isEmpty();
        assertThat(play.fetched()).containsExactly(0, 1);
    }

    @Test
    void viewsAValueFetchesItWholeAndCopiesIt() {
        ClientPlay play = new ClientPlay(app())
                .documents(docId -> document(
                        docId,
                        new StoredValue(
                                StoredType.STRING,
                                "doc-" + docId,
                                false,
                                OptionalLong.of(100_000),
                                OptionalLong.of(100_000))));
        play.open(withDocs(stats("/data/idx"), 3, field("id", 0)));
        App app = play.app;
        play.key(key('2'));

        assertThat(app.handleKey(key('v'))).hasValue(new Action.LoadStoredValue(0, "id", 0));
        assertThat(render(app)).contains("←→ value", "t text   h hex   J json   d delimited", "y copy", "Esc close");
        // The viewer takes q and the screen keys.
        assertThat(app.handleKey(key('1'))).isEmpty();
        app.storedValueLoaded(0, "id", 0, new StoredValue(StoredType.STRING, "doc-0, whole", false));
        assertThat(render(app)).contains("doc-0, whole");
        assertThat(app.handleKey(key('y'))).hasValue(new Action.Copy("doc-0, whole"));
        assertThat(app.handleKey(key('q'))).isEmpty();
        assertThat(render(app)).contains("v view");
        app.storedValueFailed(0, "id", 0, "late");
        assertThat(app.handleKey(key('q'))).hasValue(new Action.Quit());
    }

    @Test
    void openingAnotherIndexOnTheDocumentsScreenFetchesItsFirstDocument() {
        ClientPlay play = playWithDocuments();
        play.key(key('2'));

        play.open(withDocs(stats("/data/other"), 1));
        assertThat(play.fetched()).containsExactly(0, 0);
        assertThat(render(play.app)).contains("2 Documents", "#0 of 0–0");
        play.open(stats("/data/empty"));
        assertThat(play.fetched()).hasSize(2);
        assertThat(render(play.app)).contains("The index has no documents.");
    }

    @Test
    void theDocumentPromptTakesTheKeys() {
        ClientPlay play = playWithDocuments();
        App app = play.app;
        play.key(key('2'));
        app.handleKey(key('i'));

        // Digits go to the prompt, not to the screen switch; Esc closes the prompt, not leia.
        assertThat(app.handleKey(key('1'))).isEmpty();
        assertThat(render(app)).contains("Go to document");
        assertThat(app.handleKey(key(KeyCode.ESCAPE))).isEmpty();
        assertThat(render(app)).doesNotContain("Go to document");

        app.handleKey(key('i'));
        app.handleKey(key('2'));
        assertThat(play.key(key(KeyCode.ENTER))).isEmpty();
        assertThat(play.lastFetched()).isEqualTo(2);
        assertThat(app.handleKey(key(KeyCode.ESCAPE))).hasValue(new Action.Quit());
    }

    @Test
    void aFailedDocumentShowsTheError() {
        ClientPlay play = new ClientPlay(app()).pendingDocuments();
        play.open(withDocs(stats("/data/idx"), 3, field("id", 0)));
        play.key(key('2'));

        play.server
                .last(Methods.GET_DOCUMENT)
                .fail(new RpcException(ErrorCode.INVALID_PARAMS, "Cannot read document 0"));
        play.deliver();

        assertThat(render(play.app)).contains("Cannot read it: ", "Cannot read document 0");
    }

    @Test
    void theDocumentsScreenSaysWhichIndexADocumentIsIn() {
        ClientPlay play = new ClientPlay(app());
        play.open(multiStats("segments_1"));
        App app = play.app;
        play.key(key('2'));
        assertThat(render(app)).contains("#0 of 0–4   in a");
        play.key(key(KeyCode.RIGHT));
        play.key(key(KeyCode.RIGHT));
        assertThat(render(app)).contains("#2 of 0–4   in b");
    }

    @Test
    void reopeningKeepsTheDocumentShownWithinTheNewMaxDoc() {
        ClientPlay play = playWithDocuments();
        play.key(key('2'));
        play.app.handleKey(key('i'));
        play.app.handleKey(key('2'));
        play.key(key(KeyCode.ENTER));
        assertThat(play.lastFetched()).isEqualTo(2);

        play.reopen(withDocs(stats("/data/idx"), 5, field("id", 0)), Feature.all());
        assertThat(play.lastFetched()).isEqualTo(2);
        play.reopen(withDocs(stats("/data/idx"), 2, field("id", 0)), Feature.all());
        assertThat(play.lastFetched()).isEqualTo(1);
        int fetched = play.fetched().size();
        play.reopen(withDocs(stats("/data/idx"), 0, field("id", 0)), Feature.all());
        assertThat(play.fetched()).hasSize(fetched);
        assertThat(render(play.app)).contains("The index has no documents.");
    }

    @Test
    void theDocumentsScreenNeedsAReader() {
        App app = app();
        openedWithoutReader(app);

        assertThat(app.handleKey(key('2'))).isEmpty();
        assertThat(render(app)).contains("Documents: needs a reader", "r read again");
    }

    /** On the terms screen of an index of three documents, with the postings 0 and 2 of the term "1". */
    private static ClientPlay playOnTermsWithDocuments() {
        ClientPlay play = new ClientPlay(app()).terms("id", "1", "2");
        play.open(withDocs(stats("/data/idx"), 3, field("id", 0)));
        play.key(key('3'));
        return play;
    }

    @Test
    void opensAPostingOnTheDocumentsScreen() {
        ClientPlay play = playOnTermsWithDocuments();
        App app = play.app;
        assertThat(render(app)).contains("3 Terms");
        play.key(key(KeyCode.ENTER));
        play.key(key(KeyCode.ENTER));

        assertThat(play.key(key(KeyCode.ENTER))).isEmpty();
        assertThat(play.lastFetched()).isZero();
        assertThat(play.server.last(Methods.GET_POSITIONS).params())
                .isEqualTo(new GetPositionsParams(0, "id", text("1")));
        assertThat(TestScreens.render(app::render, 100, 24))
                .contains("id:1  1 of 2", "[ ] term docs", "no positions indexed");

        assertThat(play.key(key(']'))).isEmpty();
        assertThat(play.lastFetched()).isEqualTo(2);
        assertThat(play.key(key(']'))).isEmpty();
        assertThat(play.lastFetched()).isEqualTo(2);
        // The terms screen has everything it shows.
        assertThat(play.key(key('3'))).isEmpty();
    }

    @Test
    void aDocumentThatLoadsLateDoesNotTakeThePostingsField() {
        ClientPlay play = new ClientPlay(app()).terms("id", "1", "2").pendingDocuments();
        play.open(withDocs(stats("/data/idx"), 3, field("id", 0)));
        App app = play.app;
        // The documents screen asks for its first document, and the terms screen for another one.
        play.key(key('2'));
        play.key(key('3'));
        play.key(key(KeyCode.ENTER));
        play.key(key(KeyCode.ENTER));
        assertThat(play.key(key(KeyCode.DOWN))).isEmpty();
        assertThat(play.key(key(KeyCode.ENTER))).isEmpty();
        assertThat(play.fetched()).containsExactly(0, 2);

        play.server.calls(Methods.GET_DOCUMENT).getFirst().complete(document(0));
        play.deliver();
        assertThat(app.loadingDocuments()).isTrue();
        play.answered(Methods.GET_DOCUMENT, document(2));
        assertThat(play.server.last(Methods.GET_POSITIONS).params())
                .isEqualTo(new GetPositionsParams(2, "id", text("1")));
        assertThat(render(app)).contains("#2 of 0–2", "id:1  2 of 2");
    }

    @Test
    void enterOnATopTermBrowsesItsDocumentsOnTheDocumentsScreen() {
        App app = app();
        ClientPlay play = new ClientPlay(app).terms("id", "1", "2");
        play.open(withDocs(stats("/data/idx"), 3, field("id", 0)));
        play.key(key(KeyCode.ENTER));
        play.scan(terms("id", 2, new TopTerm("1", false, 1, 1), new TopTerm("2", false, 1, 1)));
        play.key(key(KeyCode.TAB));
        play.key(key(KeyCode.DOWN));

        assertThat(play.key(key(KeyCode.ENTER))).isEmpty();
        play.key(key(KeyCode.RIGHT));
        assertThat(play.key(key(KeyCode.ENTER))).isEmpty();
        assertThat(play.lastFetched()).isZero();
        assertThat(play.server.last(Methods.GET_POSITIONS).params())
                .isEqualTo(new GetPositionsParams(0, "id", text("2")));
    }

    /** On the documents screen of an index of three documents, with document 0 shown, over the client's sessions. */
    private static ClientPlay playShowingADocument() {
        ClientPlay play = playWithDocuments();
        play.key(key('2'));
        return play;
    }

    /** On the documents screen of an index of three documents, with document 0 shown. */
    private static App appShowingADocument() {
        return playShowingADocument().app;
    }

    @Test
    void rebuildsAFieldAndStopsWhenTheDocumentChanges() {
        ClientPlay play = playShowingADocument();
        App app = play.app;

        assertThat(play.key(key('I'))).isEmpty();
        assertThat(play.server.last(Methods.START_RECONSTRUCT).params())
                .isEqualTo(new StartReconstructParams(0, Optional.of(List.of("id"))));
        long job = play.jobStarted(Methods.START_RECONSTRUCT);
        play.answered(Methods.GET_RECONSTRUCT, new GetReconstructResult(1024, OptionalLong.of(3000), Optional.empty()));
        // The details panel at its end.
        app.handleKey(key(KeyCode.TAB));
        app.handleKey(key(KeyCode.END));
        assertThat(render(app)).contains("Esc stop rebuild", "rebuilding… 1,024 of 3,000 terms");
        assertThat(TestScreens.render(app::render, 260, 20)).contains("E export", "g go to");

        // Another document stops it.
        assertThat(play.key(key(KeyCode.RIGHT))).isEmpty();
        assertThat(play.cancelled()).containsExactly(job);
        assertThat(play.lastFetched()).isEqualTo(1);

        // So does Esc, before it quits.
        play.key(key('I'));
        long second = play.jobStarted(Methods.START_RECONSTRUCT);
        assertThat(play.key(key(KeyCode.ESCAPE))).isEmpty();
        assertThat(play.cancelled()).containsExactly(job, second);
        app.handleKey(key(KeyCode.END));
        assertThat(render(app)).contains("I rebuilds the terms");
        assertThat(app.handleKey(key(KeyCode.ESCAPE))).hasValue(new Action.Quit());
    }

    @Test
    void aRebuildStoppedBeforeItsJobStartedIsCancelledOnceItHas() {
        ClientPlay play = playShowingADocument();
        play.key(key('I'));

        assertThat(play.key(key(KeyCode.ESCAPE))).isEmpty();
        long job = play.jobStarted(Methods.START_RECONSTRUCT);
        assertThat(play.cancelled()).containsExactly(job);
        assertThat(play.server.pending(Methods.GET_RECONSTRUCT)).isEmpty();
    }

    @Test
    void showsTheRebuiltField() {
        ClientPlay play = playShowingADocument();
        App app = play.app;
        play.key(key('I'));
        play.jobStarted(Methods.START_RECONSTRUCT);

        play.answered(Methods.GET_RECONSTRUCT, rebuiltId(0));

        app.handleKey(key(KeyCode.TAB));
        app.handleKey(key(KeyCode.END));
        String screen = render(app);
        assertThat(screen).contains("1 term, from the postings", "  doc-0").doesNotContain("×1");
        // Rebuilt once is enough.
        assertThat(play.key(key('I'))).isEmpty();
        assertThat(play.server.calls(Methods.START_RECONSTRUCT)).hasSize(1);
    }

    @Test
    void aFilterStepsThroughItsMatchesAndTheTermsScreenReadsThePostingsThroughIt() {
        ClientPlay play = playShowingADocument();
        App app = play.app;
        play.key(key('1'));

        assertThat(play.perform(app.startFilter("red", filterParams(false), 0))).isEmpty();
        assertThat(play.server.last(Methods.START_FILTER).params()).isEqualTo(filterParams(false));
        assertThat(render(app)).contains("2 Documents");
        long first = play.jobStarted(Methods.START_FILTER);
        assertThat(render(app)).contains("Esc stop filter", "filter red: finding matches… 0%");
        // Esc stops building it.
        assertThat(play.key(key(KeyCode.ESCAPE))).isEmpty();
        assertThat(play.cancelled()).containsExactly(first);

        play.perform(app.startFilter("red", filterParams(false), 2));
        long job = play.jobStarted(Methods.START_FILTER);
        // Once it is built, it starts on its document.
        play.answered(Methods.GET_FILTER, built(job, 2, 3));
        assertThat(play.server.last(Methods.STEP_FILTER).params()).isEqualTo(new StepFilterParams(job, 2, true));
        assertThat(app.loadingDocuments()).isTrue();
        play.answered(Methods.STEP_FILTER, new StepFilterResult(Optional.of(new FilterMatch(2, 1))));
        assertThat(play.lastFetched()).isEqualTo(2);
        assertThat(app.loadingDocuments()).isFalse();
        assertThat(render(app)).contains("filter red: 2 of 2", "←→ match", "b unfilter");

        // The terms screen reads the postings through it.
        assertThat(play.key(key('3'))).isEmpty();
        assertThat(((GetPostingsParams) play.server.last(Methods.GET_POSTINGS).params()).filter())
                .hasValue(new PostingsFilter(job, false));
        assertThat(render(app)).contains("b filter only");

        // A document shown some other way is located in it.
        play.key(key(KeyCode.ENTER));
        play.key(key(KeyCode.ENTER));
        assertThat(play.key(key(KeyCode.ENTER))).isEmpty();
        assertThat(play.server.last(Methods.STEP_FILTER).params()).isEqualTo(new StepFilterParams(job, 0, true));
        play.answered(Methods.STEP_FILTER, new StepFilterResult(Optional.of(new FilterMatch(2, 1))));
        assertThat(render(app)).contains("filter red: not a match, 2 in all");

        assertThat(play.key(key('b'))).isEmpty();
        assertThat(play.server.last(Methods.RELEASE_FILTER).params()).isEqualTo(new ReleaseFilterParams(job));
        // The terms screen shows all postings again.
        play.key(key('3'));
        assertThat(render(app)).doesNotContain("b filter only");
    }

    @Test
    void aFilterClearedBeforeItsJobStartedIsCancelledOnceItHas() {
        ClientPlay play = playShowingADocument();
        App app = play.app;
        play.perform(app.startFilter("red", filterParams(false), 0));

        assertThat(play.key(key('b'))).isEmpty();
        long job = play.jobStarted(Methods.START_FILTER);
        assertThat(play.cancelled()).containsExactly(job);
        assertThat(play.server.pending(Methods.GET_FILTER)).isEmpty();
        assertThat(render(app)).doesNotContain("filter red");
    }

    @Test
    void aReopenThatFoundANewCommitBuildsTheFilterAgain() {
        ClientPlay play = playShowingADocument();
        App app = play.app;
        play.perform(app.startFilter("red", filterParams(false), 1));
        long job = play.jobStarted(Methods.START_FILTER);
        play.answered(Methods.GET_FILTER, built(job, 2, 3));
        assertThat(play.server.last(Methods.STEP_FILTER).params()).isEqualTo(new StepFilterParams(job, 1, true));
        play.answered(Methods.STEP_FILTER, new StepFilterResult(Optional.of(new FilterMatch(1, 0))));
        assertThat(play.lastFetched()).isEqualTo(1);

        play.reopen(withDocs(stats("/data/idx"), 3, field("id", 0)), Feature.all());

        assertThat(render(app)).contains("Reopened: segments_1; rebuildi…");
        assertThat(play.server.calls(Methods.START_FILTER)).hasSize(2);
        assertThat(play.lastFetched()).isEqualTo(1);
        long rebuilt = play.jobStarted(Methods.START_FILTER);
        // Once built, it only locates the document shown.
        play.answered(Methods.GET_FILTER, built(rebuilt, 2, 3));
        assertThat(play.server.last(Methods.STEP_FILTER).params()).isEqualTo(new StepFilterParams(rebuilt, 1, true));
    }

    /** The documents screen on document 0, with relative export paths against {@code dir}. */
    private static ClientPlay playExporting(Path dir) {
        return playShowingADocument().withCwd(dir);
    }

    private static GetReconstructResult rebuiltId(int docId) {
        return new GetReconstructResult(
                3,
                OptionalLong.of(3),
                Optional.of(new ReconstructResult(
                        List.of(new ReconstructedField(
                                "id",
                                IndexOptions.DOCS,
                                ReconstructSource.POSTINGS,
                                List.of(new TermVectorTerm("doc-" + docId, false, 1, List.of())),
                                List.of())),
                        2)));
    }

    private static String wide(App app) {
        return TestScreens.render(app::render, 140, 20);
    }

    @Test
    void exportsADocumentWithItsIndexedTerms(@TempDir Path dir) throws Exception {
        ClientPlay play = playExporting(dir);
        App app = play.app;
        assertThat(play.key(key('E'))).isEmpty();
        assertThat(render(app)).contains("Export document 0 as JSON", "Tab terms and points: on");

        assertThat(play.key(key(KeyCode.ENTER))).isEmpty();
        assertThat(render(app)).contains("Exporting…");
        play.answered(Methods.START_RECONSTRUCT, new JobStarted(7));
        play.server
                .last(Methods.GET_RECONSTRUCT)
                .complete(new GetReconstructResult(1024, OptionalLong.of(3000), Optional.empty()));
        play.scheduler.advance(10);
        play.deliver();

        // The prompt closes once the rebuild runs, and the tab line follows it.
        assertThat(wide(app)).contains("Exporting doc 0: 1,024/3,000 terms", "Esc cancel export");
        // One export at a time.
        play.key(key('E'));
        assertThat(wide(app)).contains("An export runs; Esc cancels it").doesNotContain("as JSON");
        assertThat(app.exporting()).isTrue();
        play.exportSession().close();
    }

    @Test
    void writesADocumentToItsFile(@TempDir Path dir) throws Exception {
        ClientPlay play = playExporting(dir);
        App app = play.app;
        play.key(key('E'));
        play.key(key(KeyCode.TAB));

        Optional<Action> finished = play.key(key(KeyCode.ENTER));

        assertThat(finished)
                .hasValueSatisfying(action ->
                        assertThat(((Action.FinishExport) action).copy()).isNull());
        assertThat(Files.readString(dir.resolve("doc-0.json"))).contains("\"indexedTerms\": false");
        assertThat(render(app)).doesNotContain("Export document").contains(" Exported document 0 to doc-0.json");
        assertThat(app.exporting()).isFalse();
    }

    @Test
    void copiesADocumentWithoutItsIndexedTerms(@TempDir Path dir) throws Exception {
        ClientPlay play = playExporting(dir);
        App app = play.app;
        play.key(key('E'));
        play.key(key(KeyCode.TAB));
        assertThat(render(app)).contains("Tab terms and points: off");

        Optional<Action> copy = play.key(ctrl('y'));

        assertThat(copy).containsInstanceOf(Action.FinishExport.class);
        assertThat(((Action.FinishExport) copy.get()).copy())
                .contains("\"indexedTerms\": false", "\"value\": \"doc-0\"");
        assertThat(render(app)).doesNotContain("Export document").contains(" Copied document 0 as JSON, ");
        try (var files = Files.list(dir)) {
            assertThat(files).isEmpty();
        }
    }

    @Test
    void aDocumentExportThatFailsSaysWhy(@TempDir Path dir) throws Exception {
        ClientPlay play = playExporting(dir);
        App app = play.app;
        // Without indexed terms, the prompt stays open until the export has ended.
        play.key(key('E'));
        play.key(key(KeyCode.TAB));
        play.pendingDocuments();
        play.key(key(KeyCode.ENTER));
        play.server
                .last(Methods.GET_DOCUMENT)
                .fail(new RpcException(ErrorCode.DOC_NOT_FOUND, "Cannot read doc 0: gone"));
        play.deliver();
        assertThat(render(app)).contains("Cannot read doc 0: gone");
        assertThat(play.key(key(KeyCode.ESCAPE))).isEmpty();
        assertThat(render(app)).doesNotContain("Export document");
        assertThat(app.exporting()).isFalse();
    }

    @Test
    void escStopsTheRebuildOfADocumentExport(@TempDir Path dir) throws Exception {
        ClientPlay play = playExporting(dir);
        App app = play.app;
        play.key(key('E'));
        play.key(key(KeyCode.ENTER));
        play.answered(Methods.START_RECONSTRUCT, new JobStarted(7));
        play.server
                .last(Methods.GET_RECONSTRUCT)
                .complete(new GetReconstructResult(1, OptionalLong.of(3), Optional.empty()));
        play.scheduler.advance(10);
        play.deliver();

        assertThat(play.key(key(KeyCode.ESCAPE))).isEmpty();

        assertThat(play.server.last(Methods.CANCEL_JOB).params()).isEqualTo(new JobParams(7));
        assertThat(app.exporting()).isFalse();
    }

    @Test
    void aReopenStopsTheExport(@TempDir Path dir) throws Exception {
        ClientPlay play = playExporting(dir);
        App app = play.app;
        play.key(key('E'));
        play.key(key(KeyCode.ENTER));

        play.reopen(withDocs(stats("/data/idx"), 3, field("id", 0)), Feature.all());

        assertThat(wide(app)).contains("Reopened: segments_1; export stopped").doesNotContain("Export document");
        assertThat(app.exporting()).isFalse();
        // The next export is a new one.
        play.key(key('E'));
        assertThat(render(app)).contains("Export document 0 as JSON");
    }

    /** The index {@code /data/idx} with the segments {@code _0} and {@code _1}, as the check screen lists them. */
    private static final GetCheckTargetsResult CHECK_TARGETS = new GetCheckTargetsResult(List.of(new CheckTargetIndex(
            "/data/idx",
            false,
            Optional.of("segments_2"),
            List.of(
                    new CheckTargetSegment("_0", 3, OptionalLong.of(2048)),
                    new CheckTargetSegment("_1", 5, OptionalLong.of(4096))),
            Optional.empty())));

    private static StartCheckIndexParams lastCheck(ClientPlay play) {
        return (StartCheckIndexParams)
                play.server.last(Methods.START_CHECK_INDEX).params();
    }

    @Test
    void checksTheIndexOnScreen7() {
        ClientPlay play = playWithFields();
        App app = play.app;
        // The first showing starts the session, which lists the segments to mark (ADR 0146).
        assertThat(play.key(key('7'))).isEmpty();
        assertThat(play.server.pending(Methods.GET_CHECK_TARGETS)).hasSize(1);
        assertThat(render(app)).contains("Lucene's CheckIndex", "⏎ check all   Space mark   a mark all");

        play.key(key('l'));
        assertThat(play.key(key(KeyCode.ENTER))).isEmpty();
        assertThat(app.checking()).isTrue();
        assertThat(lastCheck(play))
                .isEqualTo(new StartCheckIndexParams(
                        OptionalInt.of(2), OptionalInt.of(ClientPlay.PROCESSORS), Optional.empty()));
        long job = play.jobStarted(Methods.START_CHECK_INDEX);
        play.answered(
                Methods.GET_CHECK_INDEX,
                new GetCheckIndexResult(2, List.of("Checking /data/idx", "1 of 1: name=_0"), Optional.empty()));
        assertThat(render(app)).contains("Esc cancel check", "1 of 1: name=_0");

        // Esc cancels the check rather than quitting.
        assertThat(play.key(key(KeyCode.ESCAPE))).isEmpty();
        assertThat(play.server.last(Methods.CANCEL_JOB).params()).isEqualTo(new JobParams(job));
        assertThat(render(app)).contains("Cancelled.");
        assertThat(play.key(key(KeyCode.ESCAPE))).hasValue(new Action.Quit());
    }

    @Test
    void theCheckScreenListsTheSegmentsAndChecksWhatIsMarked() {
        ClientPlay play = playWithFields();
        App app = play.app;
        play.key(key('7'));
        play.answered(Methods.GET_CHECK_TARGETS, CHECK_TARGETS);
        assertThat(wide(app)).contains("[ ] .  segments_2, 2 segments", "[ ] _1  5 docs, 4.0 KiB");

        // Space on the second segment: only it is checked.
        play.key(key('j'));
        play.key(key('j'));
        play.key(key(' '));
        play.key(key(KeyCode.ENTER));
        assertThat(lastCheck(play).only()).hasValue(List.of(new CheckTarget("/data/idx", Optional.of(List.of("_1")))));
        play.jobStarted(Methods.START_CHECK_INDEX);
        play.key(key(KeyCode.ESCAPE));

        // Showing the screen again doesn't list the segments again, but a reopen does, at once.
        play.key(key('1'));
        play.key(key('7'));
        assertThat(play.server.calls(Methods.GET_CHECK_TARGETS)).hasSize(1);
        play.reopen(withFields(stats("/data/idx"), field("id", 0), field("body", 1)), Feature.all());
        assertThat(play.server.calls(Methods.GET_CHECK_TARGETS)).hasSize(2);
        play.server
                .pending(Methods.GET_CHECK_TARGETS)
                .getLast()
                .fail(new RpcException(ErrorCode.INDEX_NOT_READABLE, "gone"));
        play.deliver();
        assertThat(wide(app)).contains("Cannot list the segments: gone");
    }

    @Test
    void escBeforeTheCheckStartsStopsItAndItsJobIsCancelledOnceItStarts() {
        ClientPlay play = playWithFields();
        play.key(key('7'));
        play.key(key(KeyCode.ENTER));

        assertThat(play.key(key(KeyCode.ESCAPE))).isEmpty();

        assertThat(play.app.checking()).isFalse();
        assertThat(play.server.calls(Methods.CANCEL_JOB)).isEmpty();
        long job = play.jobStarted(Methods.START_CHECK_INDEX);
        assertThat(play.server.last(Methods.CANCEL_JOB).params()).isEqualTo(new JobParams(job));
        assertThat(render(play.app)).contains("Cancelled.");
    }

    @Test
    void escBeforeTheRunIsAnsweredWaitsAndCancelsTheCheck() {
        ClientPlay play = playWithFields();
        play.key(key('7'));
        App app = play.app;

        Action run = app.handleKey(key(KeyCode.ENTER)).orElseThrow();
        assertThat(app.handleKey(key(KeyCode.ESCAPE)))
                .as("Esc waits for the run's answer")
                .isEmpty();
        play.perform(Optional.of(run));

        assertThat(app.checking()).isFalse();
        assertThat(render(app)).contains("Cancelled.");
    }

    @Test
    void checksWithoutAReaderAndStopsOnReopen() {
        ClientPlay play = new ClientPlay(app());
        play.openWithoutReader(withoutReader());
        play.key(key('1'));
        assertThat(render(play.app)).contains("only the commits (4) and check (7) work");
        play.key(key('7'));
        play.key(key(KeyCode.ENTER));
        play.jobStarted(Methods.START_CHECK_INDEX);
        assertThat(render(play.app)).contains("Checking…");

        // Opening the path again keeps the screen, with a new session and no check.
        play.openWithoutReader(withoutReader());
        assertThat(play.server.calls(Methods.GET_CHECK_TARGETS)).hasSize(2);
        assertThat(render(play.app)).contains("Lucene's CheckIndex").doesNotContain("Checking…");

        play = playWithFields();
        play.key(key('7'));
        play.key(key(KeyCode.ENTER));
        play.jobStarted(Methods.START_CHECK_INDEX);
        play.reopen(stats("/data/idx"), Feature.all());
        assertThat(render(play.app)).contains("Stopped: the index was reopened.");

        // Closed, there is no check screen.
        play.app.closed();
        play.key(key('7'));
        assertThat(render(play.app)).doesNotContain("CheckIndex");
    }

    @Test
    void exportsTheTermsOfTheSelectedField(@TempDir Path dir) {
        ClientPlay play = playOnTerms().withCwd(dir);
        App app = play.app;
        assertThat(play.key(key('E'))).isEmpty();
        assertThat(render(app)).contains("Export the terms of id", "Tab delimiter: tab");
        play.key(ctrl('u'));
        typed(app, "ids.out");

        assertThat(play.key(key(KeyCode.ENTER))).isEmpty();
        assertThat(play.server.last(Methods.START_EXPORT_TERMS).params())
                .isEqualTo(new StartExportTermsParams(
                        "id",
                        dir.resolve("ids.out").toString(),
                        Optional.of(TermDelimiter.TAB),
                        Optional.of(false),
                        Optional.of(TermExportFormat.LUKE)));
        assertThat(app.exporting()).isTrue();
        assertThat(render(app)).contains("Exporting…");
        play.answered(Methods.START_EXPORT_TERMS, new JobStarted(9));
        play.scheduler.advance(10);
        assertThat(play.server.last(Methods.GET_EXPORT_TERMS).params()).isEqualTo(new JobParams(9));
        play.answered(Methods.GET_EXPORT_TERMS, new GetExportTermsResult(1024, Optional.empty()));
        assertThat(wide(app)).contains("Exporting id: 1,024 terms", "Esc cancel export");
        // One export at a time.
        play.key(key('E'));
        assertThat(wide(app)).contains("An export runs; Esc cancels it").doesNotContain("Export the terms");

        play.scheduler.advance(10);
        Optional<Action> finished = play.answered(
                Methods.GET_EXPORT_TERMS,
                new GetExportTermsResult(
                        2,
                        Optional.of(new ExportTermsResult(dir.resolve("ids.out").toString(), 2, 6))));
        assertThat(finished).containsInstanceOf(Action.FinishExport.class);
        assertThat(app.exporting()).isFalse();
        assertThat(render(app)).contains(" Exported 2 terms to ids.out");
        // Until the next key.
        play.key(key(KeyCode.DOWN));
        assertThat(render(app)).doesNotContain("Exported");
    }

    @Test
    void aTermsExportThatCantStartSaysWhyInItsPrompt(@TempDir Path dir) {
        ClientPlay play = playOnTerms().withCwd(dir);
        App app = play.app;
        play.key(key('E'));
        play.key(key(KeyCode.ENTER));
        play.server
                .last(Methods.START_EXPORT_TERMS)
                .fail(new RpcException(ErrorCode.OUTPUT_NOT_WRITABLE, "Not writing into the index directory " + dir));
        play.deliver();
        assertThat(wide(app)).contains("Not writing into the index directory");
        assertThat(play.key(key(KeyCode.ESCAPE))).isEmpty();
        assertThat(render(app)).doesNotContain("Export the terms");
        assertThat(app.exporting()).isFalse();
    }

    @Test
    void escCancelsARunningTermsExportAndAFailureIsShown(@TempDir Path dir) {
        ClientPlay play = playOnTerms().withCwd(dir);
        App app = play.app;
        play.key(key('E'));
        play.key(key(KeyCode.ENTER));
        play.answered(Methods.START_EXPORT_TERMS, new JobStarted(4));
        assertThat(play.key(key(KeyCode.ESCAPE))).isEmpty();
        assertThat(play.server.last(Methods.CANCEL_JOB).params()).isEqualTo(new JobParams(4));
        assertThat(app.exporting()).isFalse();

        play.key(key('E'));
        play.key(key(KeyCode.ENTER));
        play.answered(Methods.START_EXPORT_TERMS, new JobStarted(5));
        play.scheduler.advance(10);
        play.server
                .last(Methods.GET_EXPORT_TERMS)
                .fail(new RpcException(ErrorCode.OUTPUT_NOT_WRITABLE, "Cannot write x: disk full"));
        play.deliver();
        assertThat(app.exporting()).isFalse();
        assertThat(render(app)).contains("Export failed: Cannot write x: disk full");
    }

    private static final JarComponents NO_COMPONENTS =
            new JarComponents(List.of(), List.of(), List.of(), List.of(), List.of(), List.of(), List.of(), List.of());

    private static AddJarsResult jarsResult(String... jars) {
        return new AddJarsResult(List.of(jars), List.of(), NO_COMPONENTS);
    }

    @Test
    void xOpensTheJarsPopupFromAnyScreenAndAddsJars() {
        Path home = Path.of("/home/me");
        Path dir = home.resolve(".config/leia/jars");
        App app = app(home).withDefaultJars(new DefaultJars(dir, DefaultJars.State.LOADED));
        assertThat(render(app)).contains("X jars", "X to add");
        assertThat(app.handleKey(key('6'))).isEmpty();

        assertThat(app.handleKey(key('X'))).hasValue(new Action.LoadJars());
        assertThat(app.jarsWaiting()).isTrue();
        app.jarsLoaded(List.of(dir.resolve("mine.jar").toString()));
        assertThat(render(app)).contains("mine.jar  default folder");
        assertThat(app.jarsWaiting()).isFalse();
        // The popup takes the keys.
        assertThat(app.handleKey(key('q'))).isEmpty();
        app.handleKey(key(KeyCode.BACKSPACE));
        "~/kuromoji".chars().forEach(c -> app.handleKey(key((char) c)));

        assertThat(app.handleKey(key(KeyCode.ENTER)))
                .hasValue(new Action.AddJars(List.of(home.resolve("kuromoji").toString())));
        assertThat(app.jarsWaiting()).isTrue();
        // The client fetches the analysis components again itself (ADR 0144 §8).
        app.jarsAdded(jarsResult());
        app.jarsAdded(jarsResult("/home/me/kuromoji/lucene-analysis-kuromoji.jar"));
        assertThat(app.analyzing()).isFalse();
        assertThat(render(app)).contains("Loaded: 2 jars");
        app.addJarsFailed("Cannot add the jars: not a jar: /x");
        assertThat(render(app)).contains("not a jar: /x");

        assertThat(app.handleKey(key(KeyCode.ESCAPE))).isEmpty();
        assertThat(render(app)).doesNotContain("Default folder");
        assertThat(app.handleKey(key('q'))).hasValue(new Action.Quit());
    }

    @Test
    void xOpensTheJarsPopupOverAnIndex() {
        App app = appWithFields();

        assertThat(app.handleKey(key('X'))).hasValue(new Action.LoadJars());

        assertThat(render(app)).contains(" Jars ", "Listing the jars…");
    }

    @Test
    void repliesForAClosedJarsPopupAreDropped() {
        App app = app();
        app.handleKey(key('X'));
        app.handleKey(key(KeyCode.ESCAPE));

        app.jarsLoaded(List.of("/a.jar"));
        app.jarsFailed("boom");
        app.addJarsFailed("boom");

        assertThat(app.jarsWaiting()).isFalse();
        assertThat(render(app)).doesNotContain("a.jar", "boom");
    }
}
