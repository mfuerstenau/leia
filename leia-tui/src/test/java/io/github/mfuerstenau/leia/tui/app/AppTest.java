package io.github.mfuerstenau.leia.tui.app;

import static io.github.mfuerstenau.leia.client.documents.TestFilters.built;
import static io.github.mfuerstenau.leia.client.documents.TestFilters.filterParams;
import static io.github.mfuerstenau.leia.tui.TestScreens.ctrl;
import static io.github.mfuerstenau.leia.tui.TestScreens.key;
import static org.assertj.core.api.Assertions.assertThat;

import dev.tamboui.tui.event.KeyCode;
import dev.tamboui.tui.event.KeyEvent;
import dev.tamboui.tui.event.KeyModifiers;
import io.github.mfuerstenau.leia.catalog.RuntimeCatalog.Known;
import io.github.mfuerstenau.leia.client.documents.DocFilter.FilterStep;
import io.github.mfuerstenau.leia.client.documents.DocumentsModel;
import io.github.mfuerstenau.leia.client.export.DocumentExporter;
import io.github.mfuerstenau.leia.client.export.ExportJob;
import io.github.mfuerstenau.leia.client.export.FakeExportCalls;
import io.github.mfuerstenau.leia.client.history.History;
import io.github.mfuerstenau.leia.client.log.LogBuffer;
import io.github.mfuerstenau.leia.client.platform.DefaultJars;
import io.github.mfuerstenau.leia.client.platform.RuntimesDirs;
import io.github.mfuerstenau.leia.client.query.AnalyzerSettings;
import io.github.mfuerstenau.leia.client.runtimes.RuntimeInstall;
import io.github.mfuerstenau.leia.protocol.ErrorCode;
import io.github.mfuerstenau.leia.protocol.Methods;
import io.github.mfuerstenau.leia.protocol.RpcException;
import io.github.mfuerstenau.leia.protocol.analysis.AnalyzeParams;
import io.github.mfuerstenau.leia.protocol.analysis.AnalyzeResult;
import io.github.mfuerstenau.leia.protocol.analysis.GetAnalysisComponentsResult;
import io.github.mfuerstenau.leia.protocol.app.overview.OverviewView;
import io.github.mfuerstenau.leia.protocol.app.session.SessionChanged;
import io.github.mfuerstenau.leia.protocol.check.CheckTarget;
import io.github.mfuerstenau.leia.protocol.check.CheckTargetIndex;
import io.github.mfuerstenau.leia.protocol.check.CheckTargetSegment;
import io.github.mfuerstenau.leia.protocol.check.GetCheckIndexResult;
import io.github.mfuerstenau.leia.protocol.check.GetCheckTargetsResult;
import io.github.mfuerstenau.leia.protocol.commits.Commit;
import io.github.mfuerstenau.leia.protocol.commits.GetCommitResult;
import io.github.mfuerstenau.leia.protocol.commits.GetCommitsResult;
import io.github.mfuerstenau.leia.protocol.commits.Segment;
import io.github.mfuerstenau.leia.protocol.convert.ConvertNorms;
import io.github.mfuerstenau.leia.protocol.convert.ConvertPlan;
import io.github.mfuerstenau.leia.protocol.convert.ConvertResult;
import io.github.mfuerstenau.leia.protocol.convert.ConvertTarget;
import io.github.mfuerstenau.leia.protocol.convert.GetConvertResult;
import io.github.mfuerstenau.leia.protocol.convert.PlanConvertResult;
import io.github.mfuerstenau.leia.protocol.document.BytesValue;
import io.github.mfuerstenau.leia.protocol.document.DocValues;
import io.github.mfuerstenau.leia.protocol.document.DocumentField;
import io.github.mfuerstenau.leia.protocol.document.GetDocumentResult;
import io.github.mfuerstenau.leia.protocol.document.GetReconstructResult;
import io.github.mfuerstenau.leia.protocol.document.ReconstructResult;
import io.github.mfuerstenau.leia.protocol.document.ReconstructSource;
import io.github.mfuerstenau.leia.protocol.document.ReconstructedField;
import io.github.mfuerstenau.leia.protocol.document.StoredField;
import io.github.mfuerstenau.leia.protocol.document.StoredFields;
import io.github.mfuerstenau.leia.protocol.document.StoredType;
import io.github.mfuerstenau.leia.protocol.document.StoredValue;
import io.github.mfuerstenau.leia.protocol.document.TermVectorTerm;
import io.github.mfuerstenau.leia.protocol.filter.FilterMatch;
import io.github.mfuerstenau.leia.protocol.filter.StartFilterParams;
import io.github.mfuerstenau.leia.protocol.filter.StepFilterParams;
import io.github.mfuerstenau.leia.protocol.index.DirectoryImpl;
import io.github.mfuerstenau.leia.protocol.index.DocValuesType;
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
import io.github.mfuerstenau.leia.protocol.index.TermStats;
import io.github.mfuerstenau.leia.protocol.index.VectorEncoding;
import io.github.mfuerstenau.leia.protocol.index.VectorSimilarity;
import io.github.mfuerstenau.leia.protocol.jars.AddJarsResult;
import io.github.mfuerstenau.leia.protocol.jars.GetRuntimesResult;
import io.github.mfuerstenau.leia.protocol.jars.JarComponents;
import io.github.mfuerstenau.leia.protocol.jars.LoadRuntimesResult;
import io.github.mfuerstenau.leia.protocol.jars.RuntimeFolder;
import io.github.mfuerstenau.leia.protocol.jars.RuntimeState;
import io.github.mfuerstenau.leia.protocol.jars.ServerRuntimeInfo;
import io.github.mfuerstenau.leia.protocol.points.GetPointTreeResult;
import io.github.mfuerstenau.leia.protocol.points.PointSegment;
import io.github.mfuerstenau.leia.protocol.points.PointValue;
import io.github.mfuerstenau.leia.protocol.search.ClassicQuery;
import io.github.mfuerstenau.leia.protocol.search.DocValuesQuery;
import io.github.mfuerstenau.leia.protocol.search.DocumentHighlight;
import io.github.mfuerstenau.leia.protocol.search.FieldMatches;
import io.github.mfuerstenau.leia.protocol.search.GetExplainResult;
import io.github.mfuerstenau.leia.protocol.search.GetHighlightResult;
import io.github.mfuerstenau.leia.protocol.search.GetSearchResult;
import io.github.mfuerstenau.leia.protocol.search.GetStoredScanResult;
import io.github.mfuerstenau.leia.protocol.search.Hit;
import io.github.mfuerstenau.leia.protocol.search.MatchSpan;
import io.github.mfuerstenau.leia.protocol.search.MoreLikeThisQuery;
import io.github.mfuerstenau.leia.protocol.search.OffsetSource;
import io.github.mfuerstenau.leia.protocol.search.SearchResults;
import io.github.mfuerstenau.leia.protocol.search.Snippet;
import io.github.mfuerstenau.leia.protocol.search.StoredScanHit;
import io.github.mfuerstenau.leia.protocol.search.TermQuery;
import io.github.mfuerstenau.leia.protocol.search.TotalHitsRelation;
import io.github.mfuerstenau.leia.protocol.search.ValueHighlight;
import io.github.mfuerstenau.leia.protocol.terms.ExportTermsResult;
import io.github.mfuerstenau.leia.protocol.terms.FieldTerms;
import io.github.mfuerstenau.leia.protocol.terms.GetExportTermsResult;
import io.github.mfuerstenau.leia.protocol.terms.GetPostingsResult;
import io.github.mfuerstenau.leia.protocol.terms.GetTermsResult;
import io.github.mfuerstenau.leia.protocol.terms.Posting;
import io.github.mfuerstenau.leia.protocol.terms.PostingsFilter;
import io.github.mfuerstenau.leia.protocol.terms.StartExportTermsParams;
import io.github.mfuerstenau.leia.protocol.terms.StartFieldTermScanParams;
import io.github.mfuerstenau.leia.protocol.terms.TermDelimiter;
import io.github.mfuerstenau.leia.protocol.terms.TermEntry;
import io.github.mfuerstenau.leia.protocol.terms.TermExportFormat;
import io.github.mfuerstenau.leia.protocol.terms.TopTerm;
import io.github.mfuerstenau.leia.protocol.version.JavaRuntime;
import io.github.mfuerstenau.leia.protocol.version.VersionResult;
import io.github.mfuerstenau.leia.tui.TestScreens;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Duration;
import java.util.Arrays;
import java.util.EnumSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.OptionalInt;
import java.util.OptionalLong;
import java.util.Set;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.TimeUnit;
import java.util.function.Predicate;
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
        return new App(VERSION, home, History.inMemory(), DirectoryImpl.FS);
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

    private static Optional<Action> open(String path) {
        return Optional.of(new Action.Open(path, DirectoryImpl.FS, OpenMode.READER));
    }

    private static void typed(App app, String text) {
        text.codePoints()
                .forEach(c -> assertThat(app.handleKey(KeyEvent.ofChar(c))).isEmpty());
    }

    private static String render(App app) {
        return TestScreens.render(app::render, 100, 20);
    }

    @Test
    void theNextPromptStartsFromAPathThatFailedToOpen() {
        App app = app();
        app.handleKey(key('o'));
        typed(app, "/data/es");
        app.handleKey(key(KeyCode.ENTER));
        app.openFailed("Missing codec", false);
        app.handleKey(key(KeyCode.ESCAPE));

        app.handleKey(key('o'));
        assertThat(render(app)).contains("/data/es");
        // Only once, and not after a prompt that was cancelled without a failure.
        app.handleKey(key(KeyCode.ESCAPE));
        app.handleKey(key('o'));
        assertThat(render(app)).doesNotContain("/data/es");
    }

    @Test
    void theAnalysisScreenNeedsNoIndex() {
        App app = app();
        assertThat(render(app)).contains("6 analysis");

        assertThat(app.handleKey(key('6'))).hasValue(new Action.LoadAnalysisComponents());
        app.componentsFailed("down");
        String screen = render(app);
        assertThat(screen).contains("6 Analysis", "standard analyzer", "/ text", "q quit   o open");
        // The other screens need an index.
        assertThat(app.handleKey(key('5'))).isEmpty();
        assertThat(render(app)).contains("standard analyzer");

        // b builds a custom analyzer, which the backend tries first.
        assertThat(app.handleKey(key('e'))).isEmpty();
        assertThat(app.handleKey(key(KeyCode.LEFT))).isEmpty();
        Optional<Action> applied = app.handleKey(key(KeyCode.ENTER));
        assertThat(applied).containsInstanceOf(Action.Analyze.class);
        AnalyzeParams params = ((Action.Analyze) applied.orElseThrow()).params();
        assertThat(params.analyzer().custom()).isPresent();
        assertThat(app.analyzed(params.text(), new AnalyzeResult(List.of(), List.of())))
                .isEmpty();
        assertThat(render(app)).contains("standard › lowercase");

        // An index opened now keeps the analysis screen shown.
        assertThat(app.opened(stats("/data/idx"), List.of())).isEmpty();
        assertThat(render(app)).contains("6 Analysis", "standard › lowercase").doesNotContain("q quit");
    }

    @Test
    void analyzesAStoredValueOnTheAnalysisScreen() {
        App app = appWithDocuments();
        app.handleKey(key('2'));
        // The Rust test answered with another document, which the port drops (ADR 0034 §10).
        app.documentLoaded(document(0));
        assertThat(wide(app)).contains("g go to");

        Optional<Action> analyze = goTo(app, 'a');
        assertThat(analyze)
                .hasValue(new Action.Analyze(
                        new AnalyzeParams(AnalyzerSettings.standardAnalyzer(), "doc-0", Optional.empty())));
        // The screen came without its components, which follow the analysis.
        assertThat(app.analyzed("doc-0", new AnalyzeResult(List.of(), List.of())))
                .hasValue(new Action.LoadAnalysisComponents());
        String screen = render(app);
        assertThat(screen).contains("6 Analysis", "Text · doc 0 · id");

        // So does the viewer, for the value it shows.
        assertThat(app.handleKey(key('2'))).isEmpty();
        assertThat(app.handleKey(key('v'))).isEmpty();
        assertThat(wide(app)).contains("g go to");
        assertThat(goTo(app, 'a'))
                .hasValue(new Action.Analyze(
                        new AnalyzeParams(AnalyzerSettings.standardAnalyzer(), "doc-0", Optional.empty())));
        assertThat(app.handleKey(key('c'))).hasValue(new Action.Close());
        app.closed();
        assertThat(app.hasIndex()).isFalse();
    }

    /** The search screen of an index of three documents with {@code id} and {@code body}, after {@code query} was submitted and its job started. */
    private App searching(String query) {
        App app = app();
        app.opened(withDocs(stats("/data/idx"), 3, field("id", 0), field("body", 1)), List.of());
        assertThat(app.handleKey(key('5'))).isEmpty();
        app.handleKey(key('/'));
        typed(app, query);
        Optional<Action> start = app.handleKey(key(KeyCode.ENTER));
        assertThat(start).containsInstanceOf(Action.StartSearch.class);
        searchId = ((Action.StartSearch) start.orElseThrow()).searchId();
        assertThat(((Action.StartSearch) start.orElseThrow()).cancel()).isEmpty();
        assertThat(app.searchStarted(searchId, 1)).isEmpty();
        return app;
    }

    /** The id of the search that {@link #searching} started. */
    private long searchId;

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
        App app = searching("q1");

        assertThat(render(app)).contains("5 Search", "│q1", "Esc cancel");
        assertThat(app.polls()).containsExactly(new Poll.Search(searchId, 1));
    }

    @Test
    void escStopsTheSearchJobsBeforeItQuits() {
        App app = searching("q");
        app.searchProgress(searchId, page(2));
        Optional<Action> explain = app.handleKey(key('x'));
        assertThat(explain).containsInstanceOf(Action.StartExplain.class);
        long explainId = ((Action.StartExplain) explain.orElseThrow()).explainId();
        assertThat(app.explainStarted(explainId, 2)).isEmpty();
        assertThat(app.polls()).containsExactly(new Poll.Explain(explainId, 2));

        assertThat(app.handleKey(key(KeyCode.ESCAPE))).hasValue(new Action.CancelSearch(List.of(2L)));
        assertThat(app.polls()).isEmpty();
        assertThat(render(app)).contains("Cancelled.");
        // A late reply changes nothing.
        app.explainProgress(explainId, new GetExplainResult(Optional.empty()));
        assertThat(app.handleKey(key(KeyCode.ESCAPE))).hasValue(new Action.Quit());
    }

    @Test
    void aSearchJobThatStartsAfterEscIsCancelled() {
        App app = app();
        app.opened(withDocs(stats("/data/idx"), 3, field("id", 0)), List.of());
        app.handleKey(key('5'));
        app.handleKey(key('/'));
        typed(app, "q");
        long id = ((Action.StartSearch) app.handleKey(key(KeyCode.ENTER)).orElseThrow()).searchId();

        // Esc before the job has started: nothing to cancel yet, but nothing quits either.
        assertThat(app.handleKey(key(KeyCode.ESCAPE))).isEmpty();
        assertThat(app.searchStarted(id, 7)).hasValue(new Action.CancelSearch(List.of(7L)));
        assertThat(app.polls()).isEmpty();
    }

    @Test
    void enterOnAHitOpensItsDocumentAndTheBracketsStepThroughTheHits() {
        App app = searching("q");
        assertThat(app.searchProgress(searchId, page(2, 0))).isEmpty();

        Action.LoadDocument open =
                loadWithMatches(app.handleKey(key(KeyCode.ENTER)).orElseThrow(), 2);
        app.documentLoaded(document(2));
        assertThat(wide(app)).contains("2 Documents", "[ ] hits").doesNotContain("[ ] term docs");

        Action.LoadDocument next = loadWithMatches(app.handleKey(key(']')).orElseThrow(), 0);
        app.documentLoaded(document(0));
        assertThat(app.handleKey(key(']'))).isEmpty();
        Action.LoadDocument back = loadWithMatches(app.handleKey(key('[')).orElseThrow(), 2);
        assertThat(List.of(open, next, back))
                .allSatisfy(load -> assertThat(load.cancel()).isEmpty());
    }

    @Test
    void aHitOpenedFromASearchMarksItsMatches() {
        App app = searching("q");
        app.searchProgress(searchId, page(2, 0));

        Action.LoadDocument open =
                loadWithMatches(app.handleKey(key(KeyCode.ENTER)).orElseThrow(), 2);
        DocumentsModel.MatchesStart matches = open.matches();
        assertThat(matches.params().field()).isEmpty();
        app.documentLoaded(document(2));
        assertThat(app.documentMatchesStarted(matches.matchesId(), 4)).isEmpty();
        assertThat(app.polls()).contains(new Poll.DocumentMatches(matches.matchesId(), 4));
        assertThat(wide(app)).contains("Fields (1, finding matches…, / seeks)");

        app.documentMatchesProgress(
                matches.matchesId(),
                new GetHighlightResult(Optional.of(new DocumentHighlight(List.of(new FieldMatches(
                        "id",
                        OffsetSource.ANALYSIS,
                        List.of(new ValueHighlight(0, 1, List.of(new MatchSpan(4, 5)))),
                        false))))));
        assertThat(app.polls()).doesNotContain(new Poll.DocumentMatches(matches.matchesId(), 4));
        assertThat(TestScreens.render(app::render, 140, 24))
                .contains("Fields (1, matches in 1, / seeks)", "Matches     1 in 1 value, offsets from analysis");

        // The next hit's matches still run when → steps on to a document that isn't a hit: they
        // stay for when it comes back, but a new hit cancels their job.
        Action.LoadDocument next = loadWithMatches(app.handleKey(key(']')).orElseThrow(), 0);
        app.documentLoaded(document(0));
        assertThat(app.documentMatchesStarted(next.matches().matchesId(), 5)).isEmpty();
        assertThat(app.handleKey(key(KeyCode.RIGHT))).isEqualTo(load(1));
        app.documentLoaded(document(1));
        assertThat(wide(app)).doesNotContain("matches");
        assertThat(app.handleKey(key('[')))
                .hasValueSatisfying(action ->
                        assertThat(((Action.LoadDocument) action).cancel()).containsExactly(5L));
    }

    /** A load of {@code docId} that finds the matches of the search in it. */
    private static Action.LoadDocument loadWithMatches(Action action, int docId) {
        assertThat(action).isInstanceOf(Action.LoadDocument.class);
        Action.LoadDocument load = (Action.LoadDocument) action;
        assertThat(load.docId()).isEqualTo(docId);
        assertThat(load.matches()).isNotNull();
        assertThat(load.matches().params().docId()).isEqualTo(docId);
        return load;
    }

    @Test
    void bBrowsesTheDocumentsThroughTheQuery() {
        App app = searching("q");
        app.searchProgress(searchId, page(2, 0));

        Optional<Action> filter = app.handleKey(key('b'));
        assertThat(filter).containsInstanceOf(Action.StartFilter.class);
        assertThat(((Action.StartFilter) filter.orElseThrow()).params().includeDeleted())
                .isFalse();
        assertThat(render(app)).contains("2 Documents");
    }

    @Test
    void aRegexScanIsPolledFromItsLastHitAndOpensAValue() {
        App app = app();
        app.opened(withDocs(stats("/data/idx"), 3, field("id", 0), field("body", 1)), List.of());
        app.handleKey(key('5'));
        for (int i = 0; i < 7; i++) {
            assertThat(app.handleKey(key('m'))).isEmpty();
        }
        app.handleKey(key('/'));
        typed(app, "q+");
        Optional<Action> start = app.handleKey(key(KeyCode.ENTER));
        assertThat(start).containsInstanceOf(Action.StartStoredScan.class);
        Action.StartStoredScan scan = (Action.StartStoredScan) start.orElseThrow();
        assertThat(scan.params().pattern()).isEqualTo("q+");
        assertThat(scan.cancel()).isEmpty();
        app.storedScanStarted(scan.scanId(), 3);
        assertThat(app.polls()).containsExactly(new Poll.StoredScan(scan.scanId(), 3, 0));

        StoredScanHit hit =
                new StoredScanHit(2, false, "body", 0, 2, 1, List.of(new MatchSpan(0, 2)), new Snippet(0, "qq"));
        app.storedScanProgress(scan.scanId(), new GetStoredScanResult(1, 1, 1, List.of(hit), Optional.empty()));
        assertThat(app.polls()).containsExactly(new Poll.StoredScan(scan.scanId(), 3, 1));
        assertThat(app.handleKey(key(KeyCode.ESCAPE))).hasValue(new Action.CancelSearch(List.of(3L)));
        assertThat(app.polls()).isEmpty();

        assertThat(app.handleKey(key('v'))).isEqualTo(load(2));
        assertThat(render(app)).contains("2 Documents");
    }

    @Test
    void reopeningKeepsTheQueryOfTheSearchScreenWithoutRunningIt() {
        App app = searching("red");
        app.handleKey(key('R'));

        // id would be the default field of a new search screen, as it is the first with postings.
        app.reopened(withDocs(stats("/data/idx"), 3, field("title", 0), field("id", 1)), Feature.all());

        assertThat(app.polls()).isEmpty();
        app.handleKey(key('/'));
        Optional<Action> start = app.handleKey(key(KeyCode.ENTER));
        ClassicQuery classic = ((Action.StartSearch) start.orElseThrow())
                .params()
                .query()
                .classic()
                .orElseThrow();
        assertThat(classic.expression()).isEqualTo("red");
        assertThat(classic.defaultField()).isEqualTo("id");
    }

    @Test
    void goToSimilarSearchesForDocumentsLikeTheDocument() {
        App app = app();
        app.opened(withDocs(stats("/data/idx"), 3, field("id", 0), field("body", 1)), List.of());
        assertThat(app.handleKey(key('2'))).isEqualTo(load(0));
        app.documentLoaded(document(0));

        Optional<Action> start = goTo(app, 'm');
        assertThat(start).containsInstanceOf(Action.StartSearch.class);
        assertThat(((Action.StartSearch) start.orElseThrow()).cancel()).isEmpty();
        MoreLikeThisQuery like = ((Action.StartSearch) start.orElseThrow())
                .params()
                .query()
                .moreLikeThis()
                .orElseThrow();
        assertThat(like.docId()).hasValue(0);
        // No field has positions: the first indexed one.
        assertThat(like.fields()).containsExactly("id");
        assertThat(render(app)).contains("More like this document · field id");
    }

    @Test
    void goToSearchOnADocValueSearchesForTheDocumentsWithIt() {
        App app = app();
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
        app.opened(withDocs(stats("/data/idx"), 3, id), List.of());
        assertThat(app.handleKey(key('2'))).isEqualTo(load(0));
        app.documentLoaded(new GetDocumentResult(
                0,
                false,
                List.of(new DocumentField(
                        "id",
                        OptionalLong.empty(),
                        List.of(new StoredValue(StoredType.STRING, "doc-0", false)),
                        Optional.of(
                                new DocValues(DocValuesType.SORTED, List.of(), List.of(new BytesValue("a b", false)))),
                        false,
                        Optional.empty()))));

        Optional<Action> start = goTo(app, 's');
        assertThat(start).containsInstanceOf(Action.StartSearch.class);
        DocValuesQuery query = ((Action.StartSearch) start.orElseThrow())
                .params()
                .query()
                .docValues()
                .orElseThrow();
        assertThat(query.field()).isEqualTo("id");
        assertThat(query.values()).hasValue(List.of(new BytesValue("a b", false)));
        assertThat(render(app)).contains("Doc values · field id (SORTED) · text");
    }

    @Test
    void goToSearchOnATopTermSearchesForIt() {
        App app = app();
        OverviewPlay play = played(app);
        play.key(key(KeyCode.DOWN));
        assertThat(app.handleKey(key(KeyCode.ENTER))).hasValue(new Action.ScanOverviewFields(1, List.of("body")));
        app.overviewFailed(null);
        play.key(key(KeyCode.ENTER));
        play.scan(terms("body", 1, new TopTerm("ff", true, 1, 1)));
        app.handleKey(key(KeyCode.TAB));
        assertThat(wide(app)).contains("g go to");

        Optional<Action> start = goTo(app, 's');
        assertThat(start).containsInstanceOf(Action.StartSearch.class);
        assertThat(((Action.StartSearch) start.orElseThrow()).params().query().term())
                .hasValue(new TermQuery("body", new BytesValue("ff", true)));
        assertThat(render(app)).contains("Term · field body · hex");
    }

    @Test
    void anAnalyzerAppliedOnTheAnalysisScreenParsesTheQueries() {
        App app = searching("q");
        app.handleKey(key('6'));
        app.componentsFailed("down");
        app.handleKey(key('e'));
        app.handleKey(key(KeyCode.LEFT));
        Action.Analyze analyze =
                (Action.Analyze) app.handleKey(key(KeyCode.ENTER)).orElseThrow();
        app.analyzed(analyze.params().text(), new AnalyzeResult(List.of(), List.of()));

        app.handleKey(key('5'));
        app.handleKey(key('/'));
        Optional<Action> start = app.handleKey(key(KeyCode.ENTER));
        assertThat(((Action.StartSearch) start.orElseThrow())
                        .params()
                        .query()
                        .classic()
                        .orElseThrow()
                        .analyzer()
                        .custom())
                .isPresent();
    }

    @Test
    void thePromptOffersTheOpenedPaths() {
        App app = app();
        app.opened(stats("/data/a"), List.of());
        app.opened(stats("/data/b"), List.of());

        app.handleKey(key('o'));
        app.handleKey(key(KeyCode.UP));

        assertThat(app.handleKey(key(KeyCode.ENTER))).isEqualTo(open("/data/a"));
    }

    @Test
    void opensWithTheDirectoryChosenLast() {
        App app = new App(VERSION, null, History.inMemory(), DirectoryImpl.NIO);
        app.handleKey(key('o'));
        typed(app, "/data/idx");

        app.handleKey(ctrl('d'));
        app.handleKey(ctrl('d'));
        assertThat(app.handleKey(key(KeyCode.ENTER)))
                .hasValue(new Action.Open("/data/idx", DirectoryImpl.MMAP, OpenMode.READER));
        app.openFailed("No such file or directory: /data/idx", false);
        assertThat(render(app)).contains("directory: MMap");
        app.handleKey(key(KeyCode.ESCAPE));
        assertThat(app.directory()).isEqualTo(DirectoryImpl.MMAP);
        app.handleKey(key('o'));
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

    @Test
    void dOnTheStartScreenPlansOnlyTheMissingAndIncompleteRuntimes() {
        App app = app().withRuntimeFolders(RuntimesDirs.of(Path.of("/opt/leia/runtimes")));
        app.runtimesLoaded(everyState());

        Optional<Action> action = app.handleKey(key('D'));

        assertThat(action)
                .hasValueSatisfying(plan -> assertThat(plan)
                        .isInstanceOfSatisfying(Action.PlanRuntimes.class, planned -> {
                            assertThat(planned.runtimes())
                                    .extracting(Known::folder)
                                    .containsExactly("lucene9", "lucene7");
                            // The others are planned only to be shown.
                            assertThat(planned.present())
                                    .extracting(Known::folder)
                                    .containsExactly("lucene10", "lucene5", "lucene3");
                        }));
        assertThat(TestScreens.render(app::render, 160, 40)).contains(" Download runtimes ", "Reading runtimes/…");
        assertThat(app.animating()).isTrue();
        // The window takes the keys: Esc closes it, and doesn't quit.
        assertThat(app.handleKey(key(KeyCode.ESCAPE))).isEmpty();
        assertThat(TestScreens.render(app::render, 160, 40)).doesNotContain(" Download runtimes ");
        assertThat(app.handleKey(key(KeyCode.ESCAPE))).hasValue(new Action.Quit());
    }

    private static App appWithLog(LogBuffer log) {
        return app().withLog(log, Path.of("/state/leia/leia.log"));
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
        App app = appWithLog(log);
        assertThat(TestScreens.render(app::render, 160, 30)).contains("L log", "L shows the log, which is written to");

        assertThat(app.handleKey(key('L'))).isEmpty();
        assertThat(TestScreens.render(app::render, 160, 30)).contains(" Log: INFO and above", "[Test] leia started");
        assertThat(app.tick()).isFalse();
        log(log, Level.WARNING, "something new");
        assertThat(app.tick()).isTrue();
        assertThat(TestScreens.render(app::render, 160, 30)).contains("something new");

        // The window takes the keys: Esc closes it, and doesn't quit.
        assertThat(app.handleKey(key(KeyCode.ESCAPE))).isEmpty();
        assertThat(TestScreens.render(app::render, 160, 30)).doesNotContain(" Log: ");
        assertThat(app.tick()).isFalse();
        assertThat(app.handleKey(key(KeyCode.ESCAPE))).hasValue(new Action.Quit());
    }

    @Test
    void lShowsTheLogWithAnIndexOpenAndCopies() {
        LogBuffer log = LogBuffer.detached();
        log(log, Level.INFO, "opened");
        App app = appWithLog(log);
        app.opened(stats("/data/idx"), List.of());

        app.handleKey(key('L'));
        assertThat(TestScreens.render(app::render, 160, 30)).contains(" Log: INFO and above", "[Test] opened");

        assertThat(app.handleKey(key('y')))
                .hasValueSatisfying(action -> assertThat(action)
                        .isInstanceOfSatisfying(
                                Action.Copy.class,
                                copy -> assertThat(copy.text()).contains("[leia.Test] opened")));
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
        App app = appWithLog(LogBuffer.detached());
        app.handleKey(key('?'));

        app.handleKey(key('L'));
        assertThat(render(app)).contains(" Log: ");

        app.handleKey(key(KeyCode.ESCAPE));
        assertThat(render(app)).doesNotContain(" Log: ").contains("Keys  About");
    }

    @Test
    void theKeyAndLogWindowsOpenOnEveryScreenButOnlyTheStartFooterListsTheirKeys() {
        App app = appWithDocuments();
        app.handleKey(key('2'));
        app.documentLoaded(document(0));
        for (char screen : new char[] {'1', '2', '6'}) {
            app.handleKey(key(screen));
            String footer = TestScreens.render(app::render, 230, 30);
            assertThat(footer).doesNotContain("? about", "L log", "X jars");

            app.handleKey(key('?'));
            assertThat(TestScreens.render(app::render, 160, 60)).contains("Keys  About");
            app.handleKey(key(KeyCode.ESCAPE));
            app.handleKey(key('L'));
            assertThat(TestScreens.render(app::render, 160, 60)).contains(" Log: ");
            app.handleKey(key(KeyCode.ESCAPE));
            assertThat(render(app)).doesNotContain("Keys  About", " Log: ");
        }
        assertThat(render(app())).contains("L log", "? keys");
    }

    @Test
    void questionMarkInTheOpenPromptIsTyped() {
        App app = app();
        app.handleKey(key('o'));

        typed(app, "/data/*?");

        assertThat(render(app)).contains("/data/*?").doesNotContain(" About leia");
    }

    @Test
    void lInTheOpenPromptIsTyped() {
        App app = appWithLog(LogBuffer.detached());
        app.handleKey(key('o'));

        typed(app, "/data/L");

        assertThat(render(app)).contains("/data/L").doesNotContain(" Log: ");
    }

    @Test
    void theLogsFilterOutlastsTheWindow() {
        LogBuffer log = LogBuffer.detached();
        log(log, Level.FINE, "a call");
        App app = appWithLog(log);

        app.handleKey(key('L'));
        app.handleKey(key('-'));
        app.handleKey(key('-'));
        app.handleKey(key(KeyCode.ESCAPE));
        app.handleKey(key('L'));

        assertThat(TestScreens.render(app::render, 160, 30)).contains(" Log: FINE and above", "a call");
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

        assertThat(action.filter(Action.PlanRuntimes.class::isInstance)).isEmpty();

        assertThat(TestScreens.render(app::render, 160, 30)).doesNotContain(" Download runtimes ");
    }

    @Test
    void theNewRuntimesAreLoadedOnceInstalledAndTheAboutScreenFollows() {
        App app = app().withRuntimeFolders(RuntimesDirs.of(Path.of("/opt/leia/runtimes")));
        app.runtimesLoaded(everyState());
        app.handleKey(key('D'));

        // An outcome while the window doesn't install loads nothing.
        assertThat(app.runtimesInstalled(new RuntimeInstall.Outcome(Map.of()))).isEmpty();

        app.runtimesReloaded(new LoadRuntimesResult(
                List.of("lucene9"),
                List.of(new RuntimeFolder("lucene9", List.of(8), RuntimeState.LOADED, "9.12.3", null))));
        app.handleKey(key(KeyCode.ESCAPE));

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
        App app = app();
        assertThat(render(app)).contains("No index open");

        app.handleKey(key('o'));
        typed(app, "/data/idx");
        assertThat(render(app)).contains("Open index");

        assertThat(app.handleKey(key(KeyCode.ENTER))).isEqualTo(open("/data/idx"));
        assertThat(render(app)).contains("Opening…");
        app.opened(stats("/data/idx"), List.of());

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

        app = appWithDocuments();
        app.handleKey(key('2'));
        app.documentLoaded(document(0));
        String screen = TestScreens.render(app::render, 60, 30);
        assertThat(screen).contains(" ←→ doc   i go to doc  │  / seek field");
        // Two lines at 60 columns.
        assertThat(screen.lines().toList().getLast())
                .isEqualTo(" v view  │  s/S sort  │  E export  │  g go to  │  ? keys    ");
    }

    @Test
    void aLegendThatWrapsTakesAThirdOfTheScreenAtMost() {
        App app = appWithDocuments();
        app.handleKey(key('2'));
        app.documentLoaded(document(0));
        List<String> rows = TestScreens.render(app::render, 30, 12).lines().toList();
        assertThat(rows.get(7)).startsWith("└").endsWith("┘");
        assertThat(rows.get(8)).startsWith(" ←→ doc   i go to doc ");
    }

    @Test
    void aFailedOpenKeepsThePromptAndThePreviousIndex() {
        App app = app();
        app.opened(stats("/data/first"), List.of());
        app.handleKey(key('o'));
        typed(app, "x");

        assertThat(app.handleKey(key(KeyCode.ENTER))).isEqualTo(open("/data/firstx"));
        app.openFailed("No such file or directory: /data/firstx", false);

        String screen = render(app);
        assertThat(screen).contains("No such file or directory", "Path       /data/first");
        // Esc closes the prompt, not leia.
        assertThat(app.handleKey(key(KeyCode.ESCAPE))).isEmpty();
        assertThat(render(app)).doesNotContain("Open index");
        assertThat(app.hasIndex()).isTrue();
    }

    @Test
    void opensTheCopyOnceItIsWritten() {
        App app = appWithFields();
        ConvertTarget lucene10 = new ConvertTarget("lucene10", "10.6.0", 10);
        ConvertPlan plan = new ConvertPlan(lucene10, 1, 0, 0, ConvertNorms.COPY, List.of(), List.of(), List.of());
        assertThat(app.handleKey(key('W'))).hasValue(new Action.PlanConvert(null));
        app.convertPlanned(new PlanConvertResult(List.of(lucene10), Optional.of(plan)));
        assertThat(app.handleKey(key(KeyCode.ENTER)))
                .hasValueSatisfying(action -> assertThat(action).isInstanceOf(Action.StartConvert.class));
        app.convertStarted(7);
        app.convertProgress(new GetConvertResult(
                0,
                1,
                Optional.empty(),
                0,
                Optional.of(new ConvertResult("/data/idx-lucene10", "10.6.0", 1, 0, List.of()))));

        assertThat(app.handleKey(key(KeyCode.ENTER))).isEqualTo(open("/data/idx-lucene10"));
        assertThat(render(app)).contains("│/data/idx-lucene10", "Opening…").doesNotContain("Wrote");
    }

    @Test
    void aFailedOpenFromTheCommandLineShowsThePath() {
        App app = app();

        app.opening("/data/missing", OpenMode.READER);
        app.openFailed("No such file or directory: /data/missing", false);

        assertThat(render(app)).contains("│/data/missing", "No such file or directory: /data/missing");
    }

    @Test
    void expandsTheHomeDirectoryOnSubmit() {
        App app = app(Path.of("/home/me"));
        app.handleKey(key('o'));
        typed(app, "~/idx");

        assertThat(app.handleKey(key(KeyCode.ENTER))).isEqualTo(open(Path.of("/home/me") + "/idx"));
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
        App app = app();
        app.opened(stats("/data/idx"), List.of());
        app.handleKey(key('o'));

        assertThat(app.handleKey(key(KeyCode.ENTER))).isEqualTo(open("/data/idx"));
    }

    @Test
    void whileACallRunsOnlyCtrlCDoesAnything() {
        App app = app();
        app.handleKey(key('o'));
        typed(app, "/data/idx");
        app.handleKey(key(KeyCode.ENTER));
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
        App app = app();
        app.opened(multiStats("segments_1"), List.of(new SkippedIndex("/data/c", "Corrupt index")));

        String screen = render(app);
        assertThat(screen).contains("2 indexes", "Indexes    2 (1 skipped)", "c  skipped: Corrupt index");

        assertThat(app.handleKey(key('4'))).hasValue(new Action.LoadCommits(0));
        assertThat(render(app)).contains("Indexes (2)");
        app.commitsLoaded(0, list(commit(1, true)));
        // From the commits back to the indexes.
        app.handleKey(KeyEvent.ofKey(KeyCode.TAB, KeyModifiers.SHIFT));
        assertThat(app.handleKey(key(KeyCode.DOWN))).hasValue(new Action.LoadCommits(1));
        assertThat(app.commitsLoaded(1, list(commit(3, true)))).hasValue(new Action.LoadCommit(1, 3));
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
        return app.openedWithoutReader(new OpenIndexResult(
                "/data/broken",
                OpenMode.DIRECTORY_ONLY,
                OptionalInt.empty(),
                OptionalInt.empty(),
                List.of(new IndexEntry("/data/broken", Optional.empty())),
                List.of(),
                Feature.withoutReader(),
                "10.5.2",
                Optional.empty()));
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
        App app = oldLuceneApp(Feature.CHECK_INDEX);
        app.handleKey(key('7'));
        app.handleKey(key('t'));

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
        App app = oldLuceneApp(Feature.REOPEN);
        app.handleKey(key('5'));
        app.handleKey(key('m'));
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
        app.reopened(withFields(stats("/data/old"), field("id", 0), field("body", 1), embedding), features);
        app.handleKey(key('m'));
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
        App app = oldLuceneApp();
        assertThat(app.handleKey(key('2'))).isEqualTo(load(0));
        assertThat(app.documentLoaded(document(0))).isEmpty();
        assertThat(legend(app))
                .contains("⏎ term vector", "v view", "E export")
                .doesNotContain("I indexed terms", "t point format");

        assertThat(app.handleKey(key('I'))).isEmpty();
        assertThat(render(app)).contains("Rebuild: not for Lucene 2.x");
        assertThat(goTo(app, 'm')).isEmpty();
        assertThat(render(app)).contains("Similar: not for Lucene 2.x");
    }

    @Test
    void anOldLuceneIndexFetchesNoPositionsForAPosting() {
        App app = oldLuceneApp();
        app.handleKey(key('3'));
        app.termsLoaded(loadTerms("id", null), termPage("1", "2"));
        app.postingsLoaded(loadPostings("id", "1"), postingsOf());
        assertThat(legend(app)).contains("/ seek", "⏎ open doc").doesNotContain("E export");
        assertThat(app.handleKey(key('E'))).isEmpty();
        assertThat(render(app)).contains("Export: not for Lucene 2.x");

        app.handleKey(key(KeyCode.ENTER));
        app.handleKey(key(KeyCode.ENTER));
        assertThat(app.handleKey(key(KeyCode.ENTER))).isEqualTo(load(0));
        assertThat(app.documentLoaded(document(0))).isEmpty();
    }

    @Test
    void anOldLuceneIndexSearchesWithAClassicQueryOnly() {
        App app = oldLuceneApp();
        assertThat(app.handleKey(key('5'))).isEmpty();
        assertThat(legend(app))
                .contains("/ query", "⏎ open doc")
                .doesNotContain("m mode", "s/S sort", "v view", "x explain", "b/B browse");
        assertThat(app.handleKey(key('m'))).isEmpty();
        assertThat(render(app)).contains("Other modes: not for Lucene 2.x");

        app.handleKey(key('/'));
        typed(app, "q");
        Action.StartSearch start =
                (Action.StartSearch) app.handleKey(key(KeyCode.ENTER)).orElseThrow();
        assertThat(start.params().query().classic()).isPresent();
        assertThat(start.params().highlight()).isEmpty();
        app.searchStarted(start.searchId(), 1);
        app.searchProgress(start.searchId(), page(0, 1));

        assertThat(app.handleKey(key('x'))).isEmpty();
        assertThat(render(app)).contains("Explain: not for Lucene 2.x");
        assertThat(app.handleKey(key('s'))).isEmpty();
        assertThat(legend(app)).contains("Similarity and sort: not for Lucene 2.x");
    }

    @Test
    void withoutAReaderOnlyTheCommitsScreenWorks() {
        App app = appWithFields();
        app.handleKey(key('2'));

        assertThat(openedWithoutReader(app)).hasValue(new Action.LoadCommits(0));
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
        App app = app();
        app.handleKey(key('o'));
        typed(app, "/data/broken");
        app.handleKey(ctrl('n'));

        assertThat(app.handleKey(key(KeyCode.ENTER)))
                .hasValue(new Action.Open("/data/broken", DirectoryImpl.FS, OpenMode.DIRECTORY_ONLY));
    }

    @Test
    void aCorruptIndexOffersToOpenItWithoutAReader() {
        App app = app();
        app.opening("/data/broken", OpenMode.READER);
        app.openFailed("Corrupt index", true);

        assertThat(render(app)).contains("^N and Enter open it without a reader.");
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
        App app = appWithFields();
        app.handleKey(key('5'));

        var buffer = TestScreens.buffer(app::render, 100, 20);
        String tabs = TestScreens.text(buffer).lines().findFirst().orElseThrow();
        int search = tabs.indexOf("5 Search");
        assertThat(buffer.get(search, 0).style().addModifiers()).contains(dev.tamboui.style.Modifier.REVERSED);
        assertThat(buffer.get(tabs.indexOf("1 Overview"), 0).style().addModifiers())
                .doesNotContain(dev.tamboui.style.Modifier.REVERSED);
        assertThat(render(app)).contains("Classic query · default field");
    }

    @Test
    void anIndexOpenedAgainIsAddedToTheHistory() {
        History history = History.inMemory();
        App app = new App(VERSION, null, history, DirectoryImpl.FS);

        app.opened(stats("/data/a"), List.of());
        openedWithoutReader(app);

        assertThat(history.paths()).containsExactly("/data/broken", "/data/a");
    }

    /** The app with the fields id, body and rank, over an overview's session that the test plays. */
    private static OverviewPlay played(App app) {
        OverviewPlay play = new OverviewPlay(app);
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
                view.busy());
    }

    @Test
    void enterScansTheSelectedFieldThroughTheSessionAndShowsItsProgress() {
        App app = app();
        OverviewPlay play = played(app);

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
        assertThat(app.polls()).isEmpty();
    }

    @Test
    void theOverviewsKeysWaitForTheAnswerBeforeThem() {
        App app = app();
        OverviewPlay play = played(app);

        Optional<Action> down = app.handleKey(key(KeyCode.DOWN));
        assertThat(down).hasValue(new Action.SelectOverviewField(1, 1));
        assertThat(app.handleKey(key(KeyCode.DOWN))).isEmpty();
        assertThat(app.handleKey(key(KeyCode.DOWN))).isEmpty();
        assertThat(app.overviewWaiting()).isTrue();

        // The answer takes the next key, against the view that it brought.
        Optional<Action> next = app.overviewAnswered(play.session().selectField(1));
        assertThat(next).hasValue(new Action.SelectOverviewField(1, 2));
        play.perform(next);

        assertThat(app.overviewWaiting()).isFalse();
        assertThat(wide(app)).contains("Terms: rank");
    }

    @Test
    void aViewOfAnotherSessionOrAnOlderOneIsDropped() {
        App app = app();
        OverviewPlay play = played(app);
        OverviewView selected = play.session().selectField(2);

        app.overviewFetched(version(selected, 1));
        assertThat(wide(app)).contains("Terms: id");
        app.overviewFetched(new OverviewView(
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
                selected.busy()));
        assertThat(wide(app)).contains("Terms: id");

        app.overviewFetched(selected);
        assertThat(wide(app)).contains("Terms: rank");
    }

    @Test
    void aNotificationFetchesTheNewestViewOnce() {
        App app = app();
        OverviewPlay play = played(app);
        OverviewView view = play.session().view();

        assertThat(app.sessionChanged(new SessionChanged(1, 5, false))).hasValue(new Action.FetchOverview(1));
        // A fetch is under way, and the others aren't the overview's.
        assertThat(app.sessionChanged(new SessionChanged(1, 6, false))).isEmpty();
        assertThat(app.sessionChanged(new SessionChanged(2, 9, false))).isEmpty();
        assertThat(app.sessionChanged(new SessionChanged(1, 9, true))).isEmpty();

        // Version 6 came meanwhile, so it is fetched next.
        assertThat(app.overviewFetched(version(view, 5))).hasValue(new Action.FetchOverview(1));
        assertThat(app.overviewFetched(version(view, 6))).isEmpty();
        assertThat(app.overviewWaiting()).isFalse();
        assertThat(app.sessionChanged(new SessionChanged(1, 6, false))).isEmpty();
    }

    @Test
    void findsTheStoredFieldsThroughTheSession() {
        App app = app();
        OverviewPlay play = played(app);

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
        OverviewPlay play = new OverviewPlay(app);
        play.open(withDocs(stats("/data/idx"), 3, field("id", 0), field("body", 1)));
        assertThat(wide(app)).contains("b/B docs storing it");

        Optional<Action> live = app.handleKey(key('b'));
        assertThat(live).containsInstanceOf(Action.StartFilter.class);
        StartFilterParams params = ((Action.StartFilter) live.orElseThrow()).params();
        assertThat(params.storedField()).contains("id");
        assertThat(params.query()).isEmpty();
        assertThat(params.pattern()).isEmpty();
        assertThat(params.includeDeleted()).isFalse();
        assertThat(render(app)).contains("2 Documents");

        app.handleKey(key('1'));
        Optional<Action> withDeleted = app.handleKey(key('B'));
        assertThat(withDeleted).containsInstanceOf(Action.StartFilter.class);
        assertThat(((Action.StartFilter) withDeleted.orElseThrow()).params().includeDeleted())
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
        OverviewPlay play = played(app);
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
        OverviewPlay play = played(app);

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
        OverviewPlay play = played(app);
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
        OverviewPlay play = played(app);
        assertThat(app.handleKey(key('a'))).hasValue(new Action.ScanOverviewFields(1, List.of("id", "body")));

        assertThat(app.handleKey(key(KeyCode.ESCAPE))).isEmpty();

        // The answer, a scan that runs, takes the Esc that waited for it.
        Optional<Action> cancel = app.overviewAnswered(play.session().scanFields(List.of("id", "body")));
        assertThat(cancel).hasValue(new Action.CancelOverview(1));
    }

    @Test
    void enterIgnoresAFieldWithoutPostings() {
        App app = app();
        OverviewPlay play = played(app);
        play.key(key(KeyCode.END));

        assertThat(app.handleKey(key(KeyCode.ENTER))).isEmpty();
        assertThat(app.scanning()).isFalse();
    }

    @Test
    void plusAndMinusChangeTheTopNOfTheNextScans() {
        App app = app();
        OverviewPlay play = played(app);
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
        app.overviewFailed(null);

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
        OverviewPlay play = played(app);
        play.key(key('a'));
        play.scanStarted();

        play.open(stats("/data/other"));

        assertThat(app.scanning()).isFalse();
        assertThat(app.handleKey(key(KeyCode.ESCAPE))).hasValue(new Action.Quit());
    }

    @Test
    void reopeningKeepsTheScanOfAnUnchangedIndexAndForgetsItOtherwise() {
        App app = app();
        OverviewPlay play = played(app);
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
        OverviewPlay play = played(app);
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

    @Test
    void switchesToTheCommitsAndFetchesThem() {
        App app = appWithFields();

        assertThat(app.handleKey(key('4'))).hasValue(new Action.LoadCommits(0));
        assertThat(app.commitsLoaded(0, list(commit(2, true), commit(1, false))))
                .hasValue(new Action.LoadCommit(0, 2));
        app.commitLoaded(0, 2, new GetCommitResult(commit(2, true), List.of(), List.of()));
        String screen = render(app);
        assertThat(screen).contains("4 Commits", "No segments.", "r read again");

        assertThat(app.handleKey(key(KeyCode.DOWN))).hasValue(new Action.LoadCommit(0, 1));
        assertThat(app.handleKey(key('r'))).hasValue(new Action.LoadCommits(0));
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
        App app = app();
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
        app.opened(
                new GetIndexStatsResult("/data/idx", "MMapDirectory", 2, 5, 5, List.of(index), List.of(field("id", 0))),
                List.of());
        app.handleKey(key('4'));
        app.commitsLoaded(0, list(commit(2, true), commit(1, false)));
        app.commitLoaded(
                0,
                2,
                new GetCommitResult(
                        commit(2, true), List.of(commitSegment("_0", 0, 3), commitSegment("_1", 3, 2)), List.of()));
        app.commitLoaded(0, 1, new GetCommitResult(commit(1, false), List.of(commitSegment("_5", 0, 3)), List.of()));

        // A segment of the older commit, merged away since.
        assertThat(app.handleKey(key(KeyCode.DOWN))).isEmpty();
        app.handleKey(key(KeyCode.ENTER));
        assertThat(render(app)).contains("⏎ documents");
        assertThat(app.handleKey(key(KeyCode.ENTER))).isEmpty();
        assertThat(render(app)).contains("_5 isn't in the opened commit", "4 Commits");

        app.handleKey(KeyEvent.ofKey(KeyCode.TAB, KeyModifiers.SHIFT));
        app.handleKey(key(KeyCode.UP));
        app.handleKey(key(KeyCode.ENTER));
        app.handleKey(key(KeyCode.DOWN));
        assertThat(app.handleKey(key(KeyCode.ENTER))).isEqualTo(load(3));
        app.documentLoaded(document(3));
        assertThat(render(app)).contains("Document segment _1 ", "#3 of 0–4   _1 #0 of 0–1");
        // ← stays in the segment.
        assertThat(app.handleKey(key(KeyCode.LEFT))).isEmpty();
    }

    /** On the terms screen of an index of 3 documents in segment _0, with id's terms "1" and "2". */
    private static App appOnSegmentTerms() {
        App app = app();
        app.opened(
                new GetIndexStatsResult(
                        "/data/idx",
                        "MMapDirectory",
                        1,
                        3,
                        3,
                        List.of(index("/data/idx", 0, 3, "segments_1")),
                        List.of(field("id", 0), field("body", 1))),
                List.of());
        assertThat(app.handleKey(key('3'))).hasValue(loadTerms("id", null));
        app.termsLoaded(loadTerms("id", null), termPage("1", "2"));
        app.postingsLoaded(loadPostings("id", "1"), postingsOf());
        return app;
    }

    @Test
    void backspaceRetracesTheJumps() {
        App app = appOnSegmentTerms();
        assertThat(legend(app)).doesNotContain("⌫ back");
        assertThat(app.handleKey(key(KeyCode.BACKSPACE))).isEmpty();

        // Terms ⏎ → documents.
        app.handleKey(key(KeyCode.ENTER));
        app.handleKey(key(KeyCode.ENTER));
        assertThat(app.handleKey(key(KeyCode.ENTER))).isEqualTo(load(0));
        app.documentLoaded(document(0));
        assertThat(legend(app)).contains("⌫ back", "g go to");

        // Documents C → the commits screen, on the document's segment of the opened commit.
        assertThat(goTo(app, 'c')).hasValue(new Action.LoadCommits(0));
        assertThat(app.commitsLoaded(0, list(commit(2, false), commit(1, true))))
                .hasValue(new Action.LoadCommit(0, 1));
        app.commitLoaded(0, 1, new GetCommitResult(commit(1, true), List.of(commitSegment("_0", 0, 3)), List.of()));
        assertThat(legend(app)).contains("Segments of segments_1", "Segment _0", "⏎ documents", "⌫ back");

        // Back to the document as it was left, then to the terms.
        assertThat(app.handleKey(key(KeyCode.BACKSPACE))).isEmpty();
        assertThat(legend(app)).contains("Document ", "#0 of 0–2");
        assertThat(app.handleKey(key(KeyCode.BACKSPACE))).isEmpty();
        assertThat(legend(app)).contains("id (/ seeks)", "Postings (2)").doesNotContain("⌫ back");
        assertThat(app.handleKey(key(KeyCode.BACKSPACE))).isEmpty();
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
        App app = appOnSegmentTerms();
        app.handleKey(key(KeyCode.ENTER));
        app.handleKey(key(KeyCode.ENTER));
        app.handleKey(key(KeyCode.ENTER));
        app.documentLoaded(documentWithBody(0));
        app.handleKey(key(KeyCode.DOWN));
        assertThat(legend(app)).contains("g go to");

        assertThat(app.handleKey(key('g'))).isEmpty();
        assertThat(legend(app)).contains("Go to", "t  terms of body", "c  commit of segment _0", "g  top");
        // g again: the top, as Home, and the menu is closed.
        assertThat(app.handleKey(key('g'))).isEmpty();
        assertThat(legend(app)).doesNotContain("Go to");
        app.handleKey(key('g'));
        assertThat(legend(app)).contains("t  terms of id");
        // Any other key closes it and does nothing else.
        assertThat(app.handleKey(key('q'))).isEmpty();
        assertThat(legend(app)).doesNotContain("Go to").contains("Document ");
    }

    /** {@code ?} lists every key of the shown screen, the jumps of its selection and the app's (ADR 0120). */
    @Test
    void questionMarkListsTheKeysOfTheShownScreen() {
        App app = appOnSegmentTerms();
        app.handleKey(key(KeyCode.ENTER));
        app.handleKey(key(KeyCode.ENTER));
        app.handleKey(key(KeyCode.ENTER));
        app.documentLoaded(documentWithBody(0));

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
        App app = appOnSegmentTerms();
        app.handleKey(key(KeyCode.ENTER));
        app.handleKey(key(KeyCode.ENTER));
        assertThat(app.handleKey(key(KeyCode.ENTER))).isEqualTo(load(0));
        app.documentLoaded(documentWithBody(0));

        // g t on body: the terms screen shows body's terms and postings.
        app.handleKey(key(KeyCode.DOWN));
        assertThat(goTo(app, 't')).hasValue(loadTerms("body", null));
        app.termsLoaded(loadTerms("body", null), termPage("text"));
        app.postingsLoaded(
                loadPostings("body", "text"),
                new GetPostingsResult(1, 1, List.of(new Posting(1, false, null, null)), OptionalInt.empty()));
        assertThat(legend(app)).contains("body (/ seeks)", "Postings (1)");

        // Back to the document, which fetches nothing, and whose ] steps along id/1's postings.
        assertThat(app.handleKey(key(KeyCode.BACKSPACE))).isEmpty();
        assertThat(legend(app)).contains("Document ", "[ ] term docs");
        assertThat(app.handleKey(key(']'))).isEqualTo(load(2));
        app.documentLoaded(documentWithBody(2));

        // Back to the terms of id at 1, with the posting ] stepped to.
        assertThat(app.handleKey(key(KeyCode.BACKSPACE))).isEmpty();
        assertThat(legend(app)).contains("id (/ seeks)", "Postings (2)").doesNotContain("body (/ seeks)");
    }

    @Test
    void backspaceShowsTheDocumentAsTheJumpLeftIt() {
        App app = appOnSegmentTerms();
        app.handleKey(key(KeyCode.ENTER));
        app.handleKey(key(KeyCode.ENTER));
        assertThat(app.handleKey(key(KeyCode.ENTER))).isEqualTo(load(0));
        app.documentLoaded(document(0));

        // m searches for documents like it; ⏎ on a hit shows document 2.
        Action.StartSearch like = (Action.StartSearch) goTo(app, 'm').orElseThrow();
        app.searchStarted(like.searchId(), 1);
        app.searchProgress(like.searchId(), page(2));
        Action.LoadDocument hit =
                (Action.LoadDocument) app.handleKey(key(KeyCode.ENTER)).orElseThrow();
        assertThat(hit.docId()).isEqualTo(2);
        app.documentLoaded(document(2));
        assertThat(legend(app)).contains("[ ] hits");

        // Back to the search, then to document 0 of the term, fetched again.
        app.handleKey(key(KeyCode.BACKSPACE));
        assertThat(legend(app)).contains("5 Search");
        assertThat(app.handleKey(key(KeyCode.BACKSPACE))).isEqualTo(load(0));
        app.documentLoaded(document(0));
        assertThat(legend(app)).contains("Document ", "[ ] term docs").doesNotContain("[ ] hits");
    }

    @Test
    void backspaceShowsTheSearchAsTheJumpLeftIt() {
        App app = appOnSegmentTerms();
        // s searches the term id:1; ⏎ on its first hit shows document 0.
        Action.StartSearch term = (Action.StartSearch) goTo(app, 's').orElseThrow();
        app.searchStarted(term.searchId(), 1);
        app.searchProgress(term.searchId(), page(0, 2));
        assertThat(docId(app.handleKey(key(KeyCode.ENTER)).orElseThrow())).isEqualTo(0);
        app.documentLoaded(document(0));

        // m searches for documents like it, whose job still runs.
        Action.StartSearch like = (Action.StartSearch) goTo(app, 'm').orElseThrow();
        app.searchStarted(like.searchId(), 2);
        assertThat(legend(app)).contains("More like this document");

        // Back to the document, which cancels the search like it; ] steps along id:1's hits.
        assertThat(app.handleKey(key(KeyCode.BACKSPACE))).hasValue(new Action.CancelSearch(List.of(2L)));
        assertThat(legend(app)).contains("Document ", "[ ] hits");
        assertThat(docId(app.handleKey(key(']')).orElseThrow())).isEqualTo(2);
        app.documentLoaded(document(2));

        // Back to the search of id:1, on the hit ] stepped to.
        assertThat(app.handleKey(key(KeyCode.BACKSPACE))).isEmpty();
        assertThat(legend(app)).contains("Term · field id", "2 hits").doesNotContain("More like this");
        Action.StartExplain explain =
                (Action.StartExplain) app.handleKey(key('x')).orElseThrow();
        assertThat(explain.params().docId()).isEqualTo(2);
    }

    private static int docId(Action load) {
        return ((Action.LoadDocument) load).docId();
    }

    @Test
    void backspaceShowsTheCommitsAsTheJumpLeftThem() {
        App app = app();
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
        app.opened(
                new GetIndexStatsResult("/data/idx", "MMapDirectory", 2, 5, 5, List.of(index), List.of(field("id", 0))),
                List.of());
        app.handleKey(key('4'));
        app.commitsLoaded(0, list(commit(2, true)));
        app.commitLoaded(
                0,
                2,
                new GetCommitResult(
                        commit(2, true), List.of(commitSegment("_0", 0, 3), commitSegment("_1", 3, 2)), List.of()));

        // ⏎ on segment _0 shows its documents; i goes to document 3, of _1, and C shows _1.
        app.handleKey(key(KeyCode.ENTER));
        assertThat(app.handleKey(key(KeyCode.ENTER))).isEqualTo(load(0));
        app.documentLoaded(document(0));
        app.handleKey(key('i'));
        app.handleKey(key('3'));
        assertThat(app.handleKey(key(KeyCode.ENTER))).isEqualTo(load(3));
        app.documentLoaded(document(3));
        assertThat(goTo(app, 'c')).isEmpty();
        assertThat(legend(app)).contains("Segment _1");

        // Back to document 3, then to the commits screen on _0.
        app.handleKey(key(KeyCode.BACKSPACE));
        assertThat(legend(app)).contains("Document ");
        app.handleKey(key(KeyCode.BACKSPACE));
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
        app.opened(
                new GetIndexStatsResult(
                        "/data/idx",
                        "MMapDirectory",
                        1,
                        3,
                        3,
                        List.of(index("/data/idx", 0, 3, "segments_1")),
                        List.of(field("id", 0), price)),
                List.of());
        app.handleKey(key('3'));
        app.termsLoaded(loadTerms("id", null), termPage("1", "2"));
        Action.LoadPointTree load =
                (Action.LoadPointTree) app.handleKey(key(KeyCode.DOWN)).orElseThrow();
        PointValue value = new PointValue(List.of("00"));
        app.pointTreeLoaded(
                load,
                new GetPointTreeResult(
                        "price",
                        1,
                        1,
                        8,
                        3,
                        3,
                        Optional.of(value),
                        Optional.of(value),
                        List.of(new PointSegment(0, 0, Optional.of("_0"), 0, 3, 3, 3, value, value))));
        goTo(app, 's');
        assertThat(legend(app)).contains("g s searches terms only");

        app.handleKey(key('2'));
        app.handleKey(key('3'));
        assertThat(legend(app)).contains("price · 1 segment").doesNotContain("terms only");
    }

    @Test
    void aReopenForgetsWhatTheJumpsLeft() {
        App app = appOnSegmentTerms();
        app.handleKey(key(KeyCode.ENTER));
        app.handleKey(key(KeyCode.ENTER));
        app.handleKey(key(KeyCode.ENTER));
        app.documentLoaded(documentWithBody(0));
        app.handleKey(key(KeyCode.DOWN));
        goTo(app, 't');
        app.termsLoaded(loadTerms("body", null), termPage("text"));

        app.handleKey(key('R'));
        Optional<Action> fetch = app.reopened(
                new GetIndexStatsResult(
                        "/data/idx",
                        "MMapDirectory",
                        1,
                        3,
                        3,
                        List.of(index("/data/idx", 0, 3, "segments_2")),
                        List.of(field("id", 0), field("body", 1))),
                Feature.all());
        assertThat(fetch).hasValue(loadTerms("body", null));

        // Back still goes to the document and then the terms, as they are now: fetched again, on body.
        assertThat(app.handleKey(key(KeyCode.BACKSPACE))).isEqualTo(load(0));
        assertThat(legend(app)).contains("2 Documents", "⌫ back");
        assertThat(app.handleKey(key(KeyCode.BACKSPACE))).isEmpty();
        app.termsLoaded(loadTerms("body", null), termPage("text"));
        assertThat(legend(app)).contains("body (/ seeks)").doesNotContain("⌫ back");
    }

    @Test
    void aNumberKeyForgetsTheJumps() {
        App app = appOnSegmentTerms();
        app.handleKey(key(KeyCode.ENTER));
        app.handleKey(key(KeyCode.ENTER));
        app.handleKey(key(KeyCode.ENTER));
        app.documentLoaded(document(0));

        app.handleKey(key('2'));
        assertThat(legend(app)).doesNotContain("⌫ back");
        app.handleKey(key(KeyCode.BACKSPACE));
        assertThat(legend(app)).contains("Document ");
    }

    @Test
    void backspaceInAPromptEditsIt() {
        App app = appOnSegmentTerms();
        app.handleKey(key(KeyCode.ENTER));
        app.handleKey(key(KeyCode.ENTER));
        app.handleKey(key(KeyCode.ENTER));
        app.documentLoaded(document(0));

        app.handleKey(key('i'));
        app.handleKey(key('1'));
        app.handleKey(key(KeyCode.BACKSPACE));
        // Still the documents screen, with the prompt open and its keys in the footer.
        assertThat(legend(app))
                .contains("Document ", "type a document id   ⏎ go   Esc cancel")
                .doesNotContain("⌫ back");
        app.handleKey(key(KeyCode.ESCAPE));
        app.handleKey(key(KeyCode.BACKSPACE));
        assertThat(legend(app)).contains("id (/ seeks)");
    }

    @Test
    void goToTermsOpensTheFieldAndGoToSearchSearchesTheTerm() {
        App app = appOnSegmentTerms();
        app.handleKey(key(KeyCode.ENTER));
        app.handleKey(key(KeyCode.ENTER));
        app.handleKey(key(KeyCode.ENTER));
        app.documentLoaded(document(0));
        app.handleKey(key('1'));
        app.handleKey(key('2'));

        // The hit's field opens at the hit's term, whose page is fetched again.
        assertThat(goTo(app, 't')).hasValue(loadTerms("id", "1"));
        assertThat(legend(app)).contains("⌫ back");

        // s on the terms screen searches for the term.
        assertThat(goTo(app, 's'))
                .hasValueSatisfying(action -> assertThat(action).isInstanceOf(Action.StartSearch.class));
        assertThat(legend(app)).contains("5 Search");
        app.handleKey(key(KeyCode.BACKSPACE));
        app.handleKey(key(KeyCode.BACKSPACE));
        assertThat(legend(app)).contains("Document ").doesNotContain("⌫ back");
    }

    @Test
    void theJumpsRefuseWhatAnOldLuceneIndexLacks() {
        App app = oldLuceneApp();
        assertThat(app.handleKey(key('2'))).isEqualTo(load(0));
        app.documentLoaded(document(0));
        assertThat(keyList(app)).doesNotContain("g c");
        assertThat(goTo(app, 'c')).isEmpty();
        assertThat(render(app)).contains("Commits: not for Lucene 2.x");

        app.handleKey(key('3'));
        app.termsLoaded(loadTerms("id", null), termPage("1", "2"));
        assertThat(goTo(app, 's')).isEmpty();
        assertThat(render(app)).contains("Search term: not for Lucene 2.x");
    }

    /** A runtime searches a term without the rest of search (ADR 0058). */
    @Test
    void anOldLuceneIndexWithTermQueriesSearchesATerm() {
        App app = app();
        OverviewPlay play = new OverviewPlay(app);
        play.open(oldLuceneStats(), List.of(), oldLuceneFeatures(Feature.TOP_TERMS, Feature.TERM_SEARCH), "3.6.2");
        play.key(key(KeyCode.DOWN));
        play.key(key(KeyCode.ENTER));
        play.scan(terms("body", 1, new TopTerm("ff", true, 1, 1)));
        app.handleKey(key(KeyCode.TAB));
        assertThat(wide(app)).contains("g go to");
        Action.StartSearch top = (Action.StartSearch) goTo(app, 's').orElseThrow();
        assertThat(top.params().query().term()).hasValue(new TermQuery("body", new BytesValue("ff", true)));
        assertThat(legend(app)).contains("m mode").doesNotContain("s/S sort");

        app.handleKey(key('3'));
        app.termsLoaded(loadTerms("id", null), termPage("1", "2"));
        assertThat(legend(app)).contains("g go to");
        Action.StartSearch term = (Action.StartSearch) goTo(app, 's').orElseThrow();
        assertThat(term.params().query().term()).hasValue(new TermQuery("id", new BytesValue("1", false)));
    }

    @Test
    void anOldLuceneIndexWithRebuildRebuildsADocument() {
        App app = oldLuceneApp(Feature.RECONSTRUCT);
        assertThat(app.handleKey(key('2'))).isEqualTo(load(0));
        app.documentLoaded(document(0));
        assertThat(keyList(app)).containsPattern("I +indexed terms");

        assertThat(app.handleKey(key('I'))).hasValue(new Action.StartReconstruct(0, "id", List.of()));
        app.reconstructStarted(0, "id", 7);
        app.reconstructProgress(
                7,
                new GetReconstructResult(
                        3,
                        OptionalLong.of(3),
                        Optional.of(new ReconstructResult(
                                List.of(new ReconstructedField(
                                        "id",
                                        IndexOptions.DOCS,
                                        ReconstructSource.POSTINGS,
                                        List.of(new TermVectorTerm("doc-0", false, 1, List.of())),
                                        List.of())),
                                2))));
        app.handleKey(key(KeyCode.TAB));
        app.handleKey(key(KeyCode.END));
        assertThat(render(app)).contains("1 term, from the postings", "  doc-0");
    }

    @Test
    void openingAnotherIndexOnTheCommitsScreenFetchesItsCommits() {
        App app = appWithFields();
        app.handleKey(key('4'));
        app.commitsFailed(0, "unreadable");
        assertThat(render(app)).contains("Cannot list the commits: unreadable");

        assertThat(app.opened(stats("/data/other"), List.of())).hasValue(new Action.LoadCommits(0));
    }

    @Test
    void reopeningOnTheCommitsScreenFetchesTheCommitsAgain() {
        App app = appWithFields();
        app.handleKey(key('4'));
        app.commitsLoaded(0, list(commit(1, true)));
        app.handleKey(key('R'));

        assertThat(app.reopened(stats("/data/idx"), Feature.all())).hasValue(new Action.LoadCommits(0));
    }

    private static BytesValue text(String value) {
        return new BytesValue(value, false);
    }

    private static Action.LoadTerms loadTerms(String field, String from) {
        return new Action.LoadTerms(field, from == null ? null : text(from), false);
    }

    private static Action.LoadPostings loadPostings(String field, String term) {
        return new Action.LoadPostings(field, text(term), 0, false, null);
    }

    private static GetTermsResult termPage(String... terms) {
        return new GetTermsResult(
                List.of(terms).stream()
                        .map(term -> new TermEntry(term, false, 1, 1))
                        .toList(),
                Optional.empty());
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
    private static App appOnTerms() {
        App app = appWithFields();
        assertThat(app.handleKey(key('3'))).hasValue(loadTerms("id", null));
        assertThat(app.loadingTerms()).isTrue();
        assertThat(app.termsLoaded(loadTerms("id", null), termPage("1", "2"))).hasValue(loadPostings("id", "1"));
        assertThat(app.postingsLoaded(loadPostings("id", "1"), postingsOf())).isEmpty();
        assertThat(app.loadingTerms()).isFalse();
        return app;
    }

    @Test
    void showsTheTermsAndPostingsOfTheFirstField() {
        App app = appOnTerms();

        String screen = render(app);
        assertThat(screen)
                .contains("3 Terms", "id (/ seeks)", "Postings (2)", "/ seek", "⏎ open doc", "E export", "←→ column");
        // The terms screen has everything it shows.
        app.handleKey(key('1'));
        assertThat(app.handleKey(key('3'))).isEmpty();
    }

    @Test
    void theSeekPromptTakesTheKeys() {
        App app = appOnTerms();
        app.handleKey(key('/'));

        assertThat(app.handleKey(key('q'))).hasValue(loadTerms("id", "q"));
        assertThat(app.handleKey(key('1'))).hasValue(loadTerms("id", "q1"));
        assertThat(render(app)).contains("type to seek", "⏎/Esc done   Ctrl+U clear");
        assertThat(app.handleKey(key(KeyCode.ESCAPE))).isEmpty();
        assertThat(render(app)).contains("3 Terms", "/ seek");
        assertThat(app.handleKey(key('q'))).hasValue(new Action.Quit());
    }

    @Test
    void reopeningKeepsTheFieldOfTheTermsScreen() {
        App app = appWithFields();
        app.handleKey(key('3'));
        app.termsFailed(loadTerms("id", null), "unreadable");
        assertThat(app.handleKey(key(KeyCode.DOWN))).hasValue(loadTerms("body", null));
        app.handleKey(key('R'));

        assertThat(app.reopened(
                        withFields(stats("/data/idx"), field("title", 0), field("id", 1), field("body", 2)),
                        Feature.all()))
                .hasValue(loadTerms("body", null));
    }

    @Test
    void openingAnotherIndexOnTheTermsScreenFetchesItsTerms() {
        App app = appOnTerms();

        assertThat(app.opened(withFields(stats("/data/other"), field("title", 0)), List.of()))
                .hasValue(loadTerms("title", null));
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
        OverviewPlay play = played(app);
        play.key(key(KeyCode.ENTER));
        play.scan(terms("id", 2, new TopTerm("1", false, 1, 1), new TopTerm("2", false, 1, 1)));
        app.handleKey(key(KeyCode.TAB));
        play.key(key(KeyCode.DOWN));
        assertThat(render(app)).contains("⏎ term's docs");

        assertThat(app.handleKey(key(KeyCode.ENTER))).hasValue(loadTerms("id", "2"));
        assertThat(app.termsLoaded(loadTerms("id", "2"), termPage("2"))).hasValue(loadPostings("id", "2"));
        app.postingsLoaded(loadPostings("id", "2"), postingsOf());
        assertThat(render(app)).contains("3 Terms", "id from 2 (/ seeks)", "Postings (2)");
    }

    private static Optional<Action> load(int docId) {
        return Optional.of(new Action.LoadDocument(docId, List.of(), null, null));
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

    /** An index of three documents with the field {@code id}. */
    private static App appWithDocuments() {
        App app = app();
        app.opened(withDocs(stats("/data/idx"), 3, field("id", 0)), List.of());
        return app;
    }

    @Test
    void switchesToTheDocumentsAndFetchesTheFirst() {
        App app = appWithDocuments();
        assertThat(render(app)).contains("1 Overview");

        assertThat(app.handleKey(key('2'))).isEqualTo(load(0));
        assertThat(app.loadingDocuments()).isTrue();
        app.documentLoaded(document(0));
        assertThat(app.loadingDocuments()).isFalse();
        assertThat(render(app)).contains("#0 of 0–2", "doc-0", "←→ doc", "i go to");

        assertThat(app.handleKey(key(KeyCode.RIGHT))).isEqualTo(load(1));
        app.documentLoaded(document(1));
        // Back and forth fetches nothing new.
        assertThat(app.handleKey(key('1'))).isEmpty();
        assertThat(render(app)).contains("Path       /data/idx");
        assertThat(app.handleKey(key('2'))).isEmpty();
    }

    @Test
    void viewsAValueFetchesItWholeAndCopiesIt() {
        App app = appWithDocuments();
        app.handleKey(key('2'));
        app.documentLoaded(document(
                0,
                new StoredValue(
                        StoredType.STRING, "doc-0", false, OptionalLong.of(100_000), OptionalLong.of(100_000))));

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
        App app = appWithDocuments();
        app.handleKey(key('2'));
        app.documentLoaded(document(0));

        assertThat(app.opened(withDocs(stats("/data/other"), 1), List.of())).isEqualTo(load(0));
        assertThat(app.opened(stats("/data/empty"), List.of())).isEmpty();
    }

    @Test
    void theDocumentPromptTakesTheKeys() {
        App app = appWithDocuments();
        app.handleKey(key('2'));
        app.documentLoaded(document(0));
        app.handleKey(key('i'));

        // Digits go to the prompt, not to the screen switch; Esc closes the prompt, not leia.
        assertThat(app.handleKey(key('1'))).isEmpty();
        assertThat(render(app)).contains("Go to document");
        assertThat(app.handleKey(key(KeyCode.ESCAPE))).isEmpty();
        assertThat(render(app)).doesNotContain("Go to document");

        app.handleKey(key('i'));
        app.handleKey(key('2'));
        assertThat(app.handleKey(key(KeyCode.ENTER))).isEqualTo(load(2));
        assertThat(app.handleKey(key(KeyCode.ESCAPE))).hasValue(new Action.Quit());
    }

    @Test
    void aFailedDocumentShowsTheError() {
        App app = appWithDocuments();
        app.handleKey(key('2'));

        app.documentFailed(0, "Cannot read document 0");

        assertThat(render(app)).contains("Cannot read it: Cannot read document 0");
    }

    @Test
    void theDocumentsScreenSaysWhichIndexADocumentIsIn() {
        App app = app();
        app.opened(multiStats("segments_1"), List.of());
        app.handleKey(key('2'));
        app.documentLoaded(document(0));
        assertThat(render(app)).contains("#0 of 0–4   in a");
        app.handleKey(key(KeyCode.RIGHT));
        app.documentLoaded(document(1));
        app.handleKey(key(KeyCode.RIGHT));
        app.documentLoaded(document(2));
        assertThat(render(app)).contains("#2 of 0–4   in b");
    }

    @Test
    void reopeningKeepsTheDocumentShownWithinTheNewMaxDoc() {
        App app = appWithDocuments();
        app.handleKey(key('2'));
        app.documentLoaded(document(0));
        app.handleKey(key('i'));
        app.handleKey(key('2'));
        app.handleKey(key(KeyCode.ENTER));
        app.documentLoaded(document(2));

        assertThat(app.reopened(withDocs(stats("/data/idx"), 5, field("id", 0)), Feature.all()))
                .isEqualTo(load(2));
        assertThat(app.reopened(withDocs(stats("/data/idx"), 2, field("id", 0)), Feature.all()))
                .isEqualTo(load(1));
        assertThat(app.reopened(withDocs(stats("/data/idx"), 0, field("id", 0)), Feature.all()))
                .isEmpty();
    }

    @Test
    void theDocumentsScreenNeedsAReader() {
        App app = app();
        openedWithoutReader(app);

        assertThat(app.handleKey(key('2'))).isEmpty();
        assertThat(render(app)).contains("Documents: needs a reader", "r read again");
    }

    /** On the terms screen of an index of three documents, with the postings 0 and 2 of the term "1". */
    private static App appOnTermsWithDocuments() {
        App app = appWithDocuments();
        app.handleKey(key('3'));
        app.termsLoaded(loadTerms("id", null), termPage("1", "2"));
        app.postingsLoaded(loadPostings("id", "1"), postingsOf());
        return app;
    }

    @Test
    void opensAPostingOnTheDocumentsScreen() {
        App app = appOnTermsWithDocuments();
        assertThat(render(app)).contains("3 Terms");
        app.handleKey(key(KeyCode.ENTER));
        app.handleKey(key(KeyCode.ENTER));

        assertThat(app.handleKey(key(KeyCode.ENTER))).isEqualTo(load(0));
        assertThat(app.documentLoaded(document(0))).hasValue(new Action.LoadPositions(0, "id", text("1")));
        app.positionsLoaded(0, "id", text("1"), List.of());
        assertThat(TestScreens.render(app::render, 100, 24))
                .contains("id:1  1 of 2", "[ ] term docs", "no positions indexed");

        assertThat(app.handleKey(key(']'))).isEqualTo(load(2));
        assertThat(app.handleKey(key(']'))).isEmpty();
        // The terms screen has everything it shows.
        assertThat(app.handleKey(key('3'))).isEmpty();
    }

    @Test
    void aDocumentThatLoadsLateDoesNotTakeThePostingsField() {
        App app = appOnTermsWithDocuments();
        // The documents screen asks for its first document, and the terms screen for another one.
        app.handleKey(key('2'));
        app.handleKey(key('3'));
        app.handleKey(key(KeyCode.ENTER));
        app.handleKey(key(KeyCode.ENTER));
        assertThat(app.handleKey(key(KeyCode.DOWN))).isEmpty();
        assertThat(app.handleKey(key(KeyCode.ENTER))).isEqualTo(load(2));

        assertThat(app.documentLoaded(document(0))).isEmpty();
        assertThat(app.loadingDocuments()).isTrue();
        assertThat(app.documentLoaded(document(2))).hasValue(new Action.LoadPositions(2, "id", text("1")));
        assertThat(render(app)).contains("#2 of 0–2", "id:1  2 of 2");
    }

    @Test
    void enterOnATopTermBrowsesItsDocumentsOnTheDocumentsScreen() {
        App app = app();
        OverviewPlay play = new OverviewPlay(app);
        play.open(withDocs(stats("/data/idx"), 3, field("id", 0)));
        play.key(key(KeyCode.ENTER));
        play.scan(terms("id", 2, new TopTerm("1", false, 1, 1), new TopTerm("2", false, 1, 1)));
        app.handleKey(key(KeyCode.TAB));
        play.key(key(KeyCode.DOWN));

        assertThat(app.handleKey(key(KeyCode.ENTER))).hasValue(loadTerms("id", "2"));
        assertThat(app.termsLoaded(loadTerms("id", "2"), termPage("2"))).hasValue(loadPostings("id", "2"));
        app.postingsLoaded(loadPostings("id", "2"), postingsOf());
        app.handleKey(key(KeyCode.RIGHT));
        assertThat(app.handleKey(key(KeyCode.ENTER))).isEqualTo(load(0));
        assertThat(app.documentLoaded(document(0))).hasValue(new Action.LoadPositions(0, "id", text("2")));
    }

    /** On the documents screen of an index of three documents, with document 0 shown. */
    private static App appShowingADocument() {
        App app = appWithDocuments();
        app.handleKey(key('2'));
        app.documentLoaded(document(0));
        return app;
    }

    @Test
    void rebuildsAFieldAndStopsWhenTheDocumentChanges() {
        App app = appShowingADocument();

        assertThat(app.handleKey(key('I'))).hasValue(new Action.StartReconstruct(0, "id", List.of()));
        assertThat(app.reconstructStarted(0, "id", 7)).isEmpty();
        assertThat(app.polls()).containsExactly(new Poll.Reconstruct(7));
        app.reconstructProgress(7, new GetReconstructResult(1024, OptionalLong.of(3000), Optional.empty()));
        // The details panel at its end.
        app.handleKey(key(KeyCode.TAB));
        app.handleKey(key(KeyCode.END));
        assertThat(render(app)).contains("Esc stop rebuild", "rebuilding… 1024 of 3000 terms");
        assertThat(TestScreens.render(app::render, 260, 20)).contains("E export", "g go to");

        // Another document stops it.
        assertThat(app.handleKey(key(KeyCode.RIGHT))).hasValue(new Action.LoadDocument(1, List.of(7L), null, null));
        assertThat(app.polls()).isEmpty();
        app.documentLoaded(document(1));

        // So does Esc, before it quits.
        app.handleKey(key('I'));
        app.reconstructStarted(1, "id", 8);
        assertThat(app.handleKey(key(KeyCode.ESCAPE))).hasValue(new Action.CancelReconstruct(8));
        assertThat(app.polls()).isEmpty();
        app.handleKey(key(KeyCode.END));
        assertThat(render(app)).contains("I rebuilds the terms");
        assertThat(app.handleKey(key(KeyCode.ESCAPE))).hasValue(new Action.Quit());
    }

    @Test
    void aRebuildStoppedBeforeItsJobStartedIsCancelledOnceItHas() {
        App app = appShowingADocument();
        app.handleKey(key('I'));

        assertThat(app.handleKey(key(KeyCode.ESCAPE))).isEmpty();
        assertThat(app.reconstructStarted(0, "id", 7)).hasValue(new Action.CancelReconstruct(7));
        assertThat(app.polls()).isEmpty();
    }

    @Test
    void showsTheRebuiltField() {
        App app = appShowingADocument();
        app.handleKey(key('I'));
        app.reconstructStarted(0, "id", 7);

        app.reconstructProgress(
                7,
                new GetReconstructResult(
                        3,
                        OptionalLong.of(3),
                        Optional.of(new ReconstructResult(
                                List.of(new ReconstructedField(
                                        "id",
                                        IndexOptions.DOCS,
                                        ReconstructSource.POSTINGS,
                                        List.of(new TermVectorTerm("doc-0", false, 1, List.of())),
                                        List.of())),
                                2))));

        assertThat(app.polls()).isEmpty();
        app.handleKey(key(KeyCode.TAB));
        app.handleKey(key(KeyCode.END));
        String screen = render(app);
        assertThat(screen).contains("1 term, from the postings", "  doc-0").doesNotContain("×1");
        // Rebuilt once is enough.
        assertThat(app.handleKey(key('I'))).isEmpty();
    }

    @Test
    void aFilterStepsThroughItsMatchesAndTheTermsScreenReadsThePostingsThroughIt() {
        App app = appShowingADocument();
        app.handleKey(key('1'));

        assertThat(app.startFilter("red", filterParams(false), 0))
                .hasValue(new Action.StartFilter(1, filterParams(false), null, null));
        assertThat(render(app)).contains("2 Documents");
        assertThat(app.filterStarted(1, 4)).isEmpty();
        assertThat(app.polls()).containsExactly(new Poll.Filter(1, 4));
        assertThat(render(app)).contains("Esc stop filter", "filter red: finding matches… 0%");
        // Esc stops building it.
        assertThat(app.handleKey(key(KeyCode.ESCAPE))).hasValue(new Action.ClearFilter(4L, null));
        assertThat(app.polls()).isEmpty();

        app.startFilter("red", filterParams(false), 2);
        app.filterStarted(2, 5);
        StepFilterParams params = new StepFilterParams(5, 2, true);
        // Once it is built, it starts on its document.
        assertThat(app.filterProgress(2, built(5, 2, 3)))
                .hasValue(new Action.StepFilter(2, params, FilterStep.NEAREST));
        assertThat(app.loadingDocuments()).isTrue();
        assertThat(app.filterStepped(2, params, FilterStep.NEAREST, new FilterMatch(2, 1)))
                .isEqualTo(load(2));
        app.documentLoaded(document(2));
        assertThat(app.loadingDocuments()).isFalse();
        assertThat(render(app)).contains("filter red: 2 of 2", "←→ match", "b unfilter");

        // The terms screen reads the postings through it.
        assertThat(app.handleKey(key('3'))).hasValue(loadTerms("id", null));
        Action.LoadPostings marked = new Action.LoadPostings("id", text("1"), 0, false, new PostingsFilter(5, false));
        assertThat(app.termsLoaded(loadTerms("id", null), termPage("1", "2"))).hasValue(marked);
        app.postingsLoaded(marked, postingsOf());
        assertThat(render(app)).contains("b filter only");

        // A document shown some other way is located in it.
        app.handleKey(key(KeyCode.ENTER));
        app.handleKey(key(KeyCode.ENTER));
        assertThat(app.handleKey(key(KeyCode.ENTER)))
                .hasValue(new Action.LoadDocument(0, List.of(), new DocumentsModel.Locate(2, 5), null));
        StepFilterParams located = new StepFilterParams(5, 0, true);
        app.filterLocated(2, located, new FilterMatch(2, 1));
        app.documentLoaded(document(0));
        assertThat(render(app)).contains("filter red: not a match, 2 in all");

        assertThat(app.handleKey(key('b'))).hasValue(new Action.ClearFilter(null, 5L));
        // The terms screen shows all postings again.
        app.handleKey(key('3'));
        assertThat(render(app)).doesNotContain("b filter only");
    }

    @Test
    void aFilterClearedBeforeItsJobStartedIsCancelledOnceItHas() {
        App app = appShowingADocument();
        app.startFilter("red", filterParams(false), 0);

        assertThat(app.handleKey(key('b'))).hasValue(new Action.ClearFilter(null, null));
        assertThat(app.filterStarted(1, 4)).hasValue(new Action.ClearFilter(4L, null));
        // Nor does what the job finds count.
        assertThat(app.filterProgress(1, built(4, 2, 3))).isEmpty();
        app.filterFailed(1, "too late");
        assertThat(render(app)).doesNotContain("filter red");
    }

    @Test
    void aReopenThatFoundANewCommitBuildsTheFilterAgain() {
        App app = appShowingADocument();
        app.startFilter("red", filterParams(false), 1);
        app.filterStarted(1, 5);
        Optional<Action> step = app.filterProgress(1, built(5, 2, 3));
        StepFilterParams params = new StepFilterParams(5, 1, true);
        assertThat(step).hasValue(new Action.StepFilter(1, params, FilterStep.NEAREST));
        assertThat(app.filterStepped(1, params, FilterStep.NEAREST, new FilterMatch(1, 0)))
                .isEqualTo(load(1));
        app.documentLoaded(document(1));
        assertThat(app.rebuildFilter()).isEmpty();

        assertThat(app.reopened(withDocs(stats("/data/idx"), 3, field("id", 0)), Feature.all()))
                .isEqualTo(load(1));

        assertThat(render(app)).contains("Reopened: segments_1; rebuildi…");
        assertThat(app.rebuildFilter()).hasValue(new Action.StartFilter(2, filterParams(false), null, null));
        // A poll of the old job, which the reopen stopped, changes nothing.
        assertThat(app.filterProgress(1, built(5, 2, 3))).isEmpty();
        app.filterStarted(2, 9);
        assertThat(app.rebuildFilter()).isEmpty();
        assertThat(app.polls()).containsExactly(new Poll.Filter(2, 9));
        app.documentLoaded(document(1));
        // Once built, it only locates the document shown.
        assertThat(app.filterProgress(2, built(9, 2, 3)))
                .hasValue(new Action.StepFilter(2, new StepFilterParams(9, 1, true), FilterStep.LOCATE));
    }

    /** The documents screen on document 0, with relative export paths against {@code dir}. */
    private static App appExporting(Path dir) {
        return appShowingADocument().withCwd(dir);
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

    /** Starts the export that {@code action} asks for against {@code calls}, as the session does. */
    private static ExportJob started(App app, Action action, FakeExportCalls calls) {
        assertThat(action).isInstanceOf(Action.StartDocumentExport.class);
        Action.StartDocumentExport start = (Action.StartDocumentExport) action;
        ExportJob job = new DocumentExporter(calls, Duration.ofMillis(1)).start(start.request());
        app.documentExportStarted(start.exportId(), job);
        return job;
    }

    private static ExportJob.Snapshot awaitExport(ExportJob job, Predicate<ExportJob.Snapshot> condition) {
        long end = System.nanoTime() + Duration.ofSeconds(30).toNanos();
        while (System.nanoTime() < end) {
            ExportJob.Snapshot snapshot = job.snapshot();
            if (condition.test(snapshot)) {
                return snapshot;
            }
            // Until the export ends, or for 2 ms
            job.done()
                    .copy()
                    .completeOnTimeout(snapshot, 2, TimeUnit.MILLISECONDS)
                    .join();
        }
        throw new AssertionError("no such snapshot: " + job.snapshot());
    }

    private static ExportJob.Snapshot ended(ExportJob job) throws Exception {
        return job.done().get(30, TimeUnit.SECONDS);
    }

    @Test
    void exportsADocumentWithItsIndexedTerms(@TempDir Path dir) throws Exception {
        App app = appExporting(dir);
        assertThat(app.handleKey(key('E'))).isEmpty();
        assertThat(render(app)).contains("Export document 0 as JSON", "Tab terms and points: on");

        Optional<Action> start = app.handleKey(key(KeyCode.ENTER));
        assertThat(start).hasValueSatisfying(action -> {
            Action.StartDocumentExport export = (Action.StartDocumentExport) action;
            assertThat(export.exportId()).isEqualTo(1);
            assertThat(export.request().docId()).isZero();
            assertThat(export.request().termVectors()).isTrue();
            assertThat(export.request().indexedTerms()).isTrue();
            assertThat(export.request().index()).isEqualTo("/data/idx");
            assertThat(export.request().target())
                    .isEqualTo(
                            new DocumentExporter.Target.File(dir.resolve("doc-0.json"), false, List.of("/data/idx")));
        });
        assertThat(render(app)).contains("Exporting…");
        FakeExportCalls calls = new FakeExportCalls(document(0));
        calls.reconstruct = FakeExportCalls.running(1024, 3000);
        ExportJob job = started(app, start.orElseThrow(), calls);
        awaitExport(job, snapshot -> snapshot.scanned() == 1024);

        // The prompt closes once the rebuild runs, and the tab line follows it.
        assertThat(app.tick()).isTrue();
        assertThat(wide(app)).contains("Exporting doc 0: 1024/3000 terms", "Esc cancel export");
        // One export at a time.
        app.handleKey(key('E'));
        assertThat(wide(app)).contains("An export runs; Esc cancels it").doesNotContain("as JSON");

        calls.rebuilt(rebuiltId(0));
        ExportJob.Snapshot done = ended(job);
        assertThat(done.path()).isEqualTo(dir.resolve("doc-0.json"));
        assertThat(Files.readString(dir.resolve("doc-0.json")))
                .contains("\"indexedTerms\": true", "\"source\": \"POSTINGS\"");
        assertThat(app.documentExportDone(1, done)).isEmpty();
        assertThat(render(app)).contains(" Exported document 0 to doc-0.json");
        assertThat(app.exporting()).isFalse();
        // A late end of the finished export changes nothing.
        assertThat(app.documentExportDone(1, done)).isEmpty();
    }

    @Test
    void copiesADocumentWithoutItsIndexedTerms(@TempDir Path dir) throws Exception {
        App app = appExporting(dir);
        app.handleKey(key('E'));
        app.handleKey(key(KeyCode.TAB));
        assertThat(render(app)).contains("Tab terms and points: off");

        FakeExportCalls calls = new FakeExportCalls(document(0));
        ExportJob job = started(app, app.handleKey(ctrl('y')).orElseThrow(), calls);

        Optional<Action> copy = app.documentExportDone(1, ended(job));
        assertThat(copy).containsInstanceOf(Action.Copy.class);
        assertThat(((Action.Copy) copy.get()).text()).contains("\"indexedTerms\": false", "\"value\": \"doc-0\"");
        assertThat(render(app)).doesNotContain("Export document").contains(" Copied document 0 as JSON, ");
        assertThat(calls.cancelled).isEmpty();
        try (var files = Files.list(dir)) {
            assertThat(files).isEmpty();
        }
    }

    @Test
    void aDocumentExportThatFailsSaysWhy(@TempDir Path dir) throws Exception {
        App app = appExporting(dir);
        // Without indexed terms, the prompt stays open until the export has ended.
        app.handleKey(key('E'));
        app.handleKey(key(KeyCode.TAB));
        FakeExportCalls failing = new FakeExportCalls(document(0));
        failing.document = CompletableFuture.failedFuture(new IllegalStateException("Cannot read doc 0: gone"));
        ExportJob job = started(app, app.handleKey(key(KeyCode.ENTER)).orElseThrow(), failing);
        assertThat(app.documentExportDone(1, ended(job))).isEmpty();
        assertThat(render(app)).contains("Cannot read doc 0: gone");
        assertThat(app.handleKey(key(KeyCode.ESCAPE))).isEmpty();
        assertThat(render(app)).doesNotContain("Export document");

        // With them, Esc stops the rebuild, and its job.
        app.handleKey(key('E'));
        FakeExportCalls calls = new FakeExportCalls(document(0));
        ExportJob rebuilding = started(app, app.handleKey(key(KeyCode.ENTER)).orElseThrow(), calls);
        awaitExport(rebuilding, snapshot -> snapshot.state() == ExportJob.State.REBUILDING);
        app.tick();
        assertThat(app.handleKey(key(KeyCode.ESCAPE))).isEmpty();
        assertThat(ended(rebuilding).state()).isEqualTo(ExportJob.State.CANCELLED);
        assertThat(calls.cancelled).containsExactly(7L);
        assertThat(app.exporting()).isFalse();
        assertThat(app.documentExportDone(2, ended(rebuilding))).isEmpty();

        // A failure once the prompt has closed is a notice.
        app.handleKey(key('E'));
        ExportJob third =
                started(app, app.handleKey(key(KeyCode.ENTER)).orElseThrow(), new FakeExportCalls(document(0)));
        awaitExport(third, snapshot -> snapshot.state() == ExportJob.State.REBUILDING);
        app.tick();
        third.cancel();
        app.exportFailed(3, "Cannot write doc-0.json: disk full");
        assertThat(render(app)).contains("Export failed: Cannot write doc-0.json: disk full");
    }

    @Test
    void aReopenStopsTheExportAndItsJobIsCancelledOnceItStarts(@TempDir Path dir) throws Exception {
        App app = appExporting(dir);
        app.handleKey(key('E'));
        Optional<Action> start = app.handleKey(key(KeyCode.ENTER));
        assertThat(start).containsInstanceOf(Action.StartDocumentExport.class);

        assertThat(app.reopened(withDocs(stats("/data/idx"), 3, field("id", 0)), Feature.all()))
                .isEqualTo(load(0));
        app.documentLoaded(document(0));

        assertThat(wide(app)).contains("Reopened: segments_1; export stopped").doesNotContain("Export document");
        FakeExportCalls calls = new FakeExportCalls(document(0));
        ExportJob late = started(app, start.orElseThrow(), calls);
        assertThat(ended(late).state()).isEqualTo(ExportJob.State.CANCELLED);
        // The next export is a new one.
        app.handleKey(key('E'));
        assertThat(app.handleKey(key(KeyCode.ENTER)))
                .hasValueSatisfying(action -> assertThat(((Action.StartDocumentExport) action).exportId())
                        .isEqualTo(2));
        app.exportFailed(1, "too late");
        assertThat(render(app)).doesNotContain("too late").contains("Exporting…");
    }

    /** The threads of a check on a Lucene that has them: all the processors, the JVM's being the server's. */
    private static int processors() {
        return Runtime.getRuntime().availableProcessors();
    }

    @Test
    void checksTheIndexOnScreen7() {
        App app = appWithFields();
        // The first showing fetches the segments, for the list to mark.
        assertThat(app.handleKey(key('7'))).hasValue(new Action.LoadCheckTargets());
        String screen = render(app);
        assertThat(screen).contains("Lucene's CheckIndex", "⏎ check all   Space mark   a mark all");

        app.handleKey(key('l'));
        assertThat(app.handleKey(key(KeyCode.ENTER))).hasValue(new Action.StartCheck(1, 2, processors(), null));
        assertThat(app.checking()).isTrue();
        assertThat(app.polls()).isEmpty();
        assertThat(app.checkStarted(1, 5)).isEmpty();
        assertThat(app.polls()).containsExactly(new Poll.Check(1, 5, 0));
        app.checkProgress(
                1, new GetCheckIndexResult(2, List.of("Checking /data/idx", "1 of 1: name=_0"), Optional.empty()));
        assertThat(app.polls()).containsExactly(new Poll.Check(1, 5, 2));
        assertThat(render(app)).contains("Esc cancel check");

        // Esc cancels the check rather than quitting.
        assertThat(app.handleKey(key(KeyCode.ESCAPE))).hasValue(new Action.CancelCheck(5));
        assertThat(app.polls()).isEmpty();
        assertThat(render(app)).contains("Cancelled.");
        assertThat(app.handleKey(key(KeyCode.ESCAPE))).hasValue(new Action.Quit());
    }

    @Test
    void theCheckScreenListsTheSegmentsAndChecksWhatIsMarked() {
        App app = appWithFields();
        assertThat(app.handleKey(key('7'))).hasValue(new Action.LoadCheckTargets());
        app.checkTargetsLoaded(new GetCheckTargetsResult(List.of(new CheckTargetIndex(
                "/data/idx",
                false,
                Optional.of("segments_2"),
                List.of(
                        new CheckTargetSegment("_0", 3, OptionalLong.of(2048)),
                        new CheckTargetSegment("_1", 5, OptionalLong.of(4096))),
                Optional.empty()))));
        assertThat(wide(app)).contains("[ ] .  segments_2, 2 segments", "[ ] _1  5 docs, 4.0 KiB");

        // Space on the second segment: only it is checked.
        app.handleKey(key('j'));
        app.handleKey(key('j'));
        app.handleKey(key(' '));
        assertThat(app.handleKey(key(KeyCode.ENTER)))
                .hasValue(new Action.StartCheck(
                        1, 1, processors(), List.of(new CheckTarget("/data/idx", Optional.of(List.of("_1"))))));
        app.checkStarted(1, 5);
        app.handleKey(key(KeyCode.ESCAPE));

        // Showing the screen again doesn't fetch the list again, but a reopen does: at once on the
        // screen, otherwise when it is shown.
        app.handleKey(key('1'));
        assertThat(app.handleKey(key('7'))).isEmpty();
        assertThat(app.reopened(stats("/data/idx"), Feature.all())).hasValue(new Action.LoadCheckTargets());
        app.handleKey(key('1'));
        app.reopened(stats("/data/idx"), Feature.all());
        assertThat(app.handleKey(key('7'))).hasValue(new Action.LoadCheckTargets());
        app.checkTargetsFailed("gone");
        assertThat(wide(app)).contains("Cannot list the segments: gone");
    }

    @Test
    void escBeforeTheCheckStartsStopsItAndItsJobIsCancelledOnceItStarts() {
        App app = appWithFields();
        app.handleKey(key('7'));
        assertThat(app.handleKey(key(KeyCode.ENTER))).hasValue(new Action.StartCheck(1, 1, processors(), null));
        assertThat(app.handleKey(key(KeyCode.ESCAPE))).isEmpty();
        assertThat(app.checking()).isFalse();
        assertThat(app.checkStarted(1, 8)).hasValue(new Action.CancelCheck(8));
        assertThat(app.polls()).isEmpty();
        // A failure of the stopped check doesn't show.
        app.checkFailed(1, "too late");
        assertThat(render(app)).contains("Cancelled.").doesNotContain("too late");
    }

    @Test
    void checksWithoutAReaderAndStopsOnReopen() {
        App app = app();
        openedWithoutReader(app);
        app.handleKey(key('1'));
        assertThat(render(app)).contains("only the commits (4) and check (7) work");
        app.handleKey(key('7'));
        assertThat(app.handleKey(key(KeyCode.ENTER))).hasValue(new Action.StartCheck(1, 1, processors(), null));
        app.checkStarted(1, 1);

        // Opening the path again keeps the screen, with a new check.
        openedWithoutReader(app);
        assertThat(app.polls()).isEmpty();
        assertThat(render(app)).contains("Lucene's CheckIndex");
        // The job of the old check is cancelled if it starts late.
        assertThat(app.checkStarted(1, 2)).hasValue(new Action.CancelCheck(2));

        app = appWithFields();
        app.handleKey(key('7'));
        app.handleKey(key(KeyCode.ENTER));
        app.checkStarted(1, 2);
        app.reopened(stats("/data/idx"), Feature.all());
        assertThat(app.polls()).isEmpty();
        assertThat(render(app)).contains("Stopped: the index was reopened.");

        // Closed, there is no check screen.
        app.closed();
        app.handleKey(key('7'));
        assertThat(render(app)).doesNotContain("CheckIndex");
    }

    @Test
    void exportsTheTermsOfTheSelectedField(@TempDir Path dir) {
        App app = appOnTerms().withCwd(dir);
        assertThat(app.handleKey(key('E'))).isEmpty();
        assertThat(render(app)).contains("Export the terms of id", "Tab delimiter: tab");
        app.handleKey(ctrl('u'));
        typed(app, "ids.out");

        assertThat(app.handleKey(key(KeyCode.ENTER)))
                .hasValue(new Action.StartExportTerms(
                        1,
                        new StartExportTermsParams(
                                "id",
                                dir.resolve("ids.out").toString(),
                                Optional.of(TermDelimiter.TAB),
                                Optional.of(false),
                                Optional.of(TermExportFormat.LUKE))));
        assertThat(app.exporting()).isTrue();
        assertThat(render(app)).contains("Exporting…");
        assertThat(app.exportStarted(1, 9)).isEmpty();
        assertThat(app.polls()).containsExactly(new Poll.ExportTerms(1, 9));
        app.termsExportProgress(1, new GetExportTermsResult(1024, Optional.empty()));
        assertThat(wide(app)).contains("Exporting id: 1024 terms", "Esc cancel export");
        // One export at a time.
        app.handleKey(key('E'));
        assertThat(wide(app)).contains("An export runs; Esc cancels it").doesNotContain("Export the terms");

        app.termsExportProgress(
                1,
                new GetExportTermsResult(
                        2,
                        Optional.of(new ExportTermsResult(dir.resolve("ids.out").toString(), 2, 6))));
        assertThat(app.polls()).isEmpty();
        assertThat(app.exporting()).isFalse();
        assertThat(render(app)).contains(" Exported 2 terms to ids.out");
        // Until the next key.
        app.handleKey(key(KeyCode.DOWN));
        assertThat(render(app)).doesNotContain("Exported");
    }

    @Test
    void aTermsExportThatCantStartSaysWhyInItsPrompt(@TempDir Path dir) {
        App app = appOnTerms().withCwd(dir);
        app.handleKey(key('E'));
        assertThat(app.handleKey(key(KeyCode.ENTER))).containsInstanceOf(Action.StartExportTerms.class);
        app.exportFailed(1, "Not writing into the index directory " + dir);
        assertThat(wide(app)).contains("Not writing into the index directory");
        assertThat(app.handleKey(key(KeyCode.ESCAPE))).isEmpty();
        assertThat(render(app)).doesNotContain("Export the terms");
    }

    @Test
    void escCancelsARunningTermsExportAndAFailureIsShown(@TempDir Path dir) {
        App app = appOnTerms().withCwd(dir);
        app.handleKey(key('E'));
        app.handleKey(key(KeyCode.ENTER));
        app.exportStarted(1, 4);
        assertThat(app.handleKey(key(KeyCode.ESCAPE))).hasValue(new Action.CancelExport(4));
        assertThat(app.polls()).isEmpty();
        // A late poll changes nothing.
        app.termsExportProgress(1, new GetExportTermsResult(5, Optional.empty()));
        assertThat(app.exporting()).isFalse();

        app.handleKey(key('E'));
        app.handleKey(key(KeyCode.ENTER));
        app.exportStarted(2, 5);
        app.exportFailed(2, "Cannot write x: disk full");
        assertThat(app.polls()).isEmpty();
        assertThat(render(app)).contains("Export failed: Cannot write x: disk full");

        // A job that starts for an export that a close forgot is cancelled.
        app.handleKey(key('E'));
        app.handleKey(key(KeyCode.ENTER));
        app.closed();
        assertThat(app.exportStarted(3, 6)).hasValue(new Action.CancelExport(6));
    }

    private static final JarComponents NO_COMPONENTS =
            new JarComponents(List.of(), List.of(), List.of(), List.of(), List.of(), List.of(), List.of(), List.of());

    private static AddJarsResult jarsResult(String... jars) {
        return new AddJarsResult(List.of(jars), List.of(), NO_COMPONENTS);
    }

    private static final GetAnalysisComponentsResult COMPONENTS =
            new GetAnalysisComponentsResult(List.of(), List.of(), List.of(), List.of());

    @Test
    void xOpensTheJarsPopupFromAnyScreenAndAddsJars() {
        Path home = Path.of("/home/me");
        Path dir = home.resolve(".config/leia/jars");
        App app = app(home).withDefaultJars(new DefaultJars(dir, DefaultJars.State.LOADED));
        assertThat(render(app)).contains("X jars", "X to add");
        assertThat(app.handleKey(key('6'))).hasValue(new Action.LoadAnalysisComponents());
        app.componentsLoaded(COMPONENTS);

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
        // The analysis components are fetched again only if the jars were loaded.
        assertThat(app.jarsAdded(jarsResult())).isEmpty();
        assertThat(app.jarsAdded(jarsResult("/home/me/kuromoji/lucene-analysis-kuromoji.jar")))
                .hasValue(new Action.LoadAnalysisComponents());
        assertThat(app.analyzing()).isTrue();
        app.componentsLoaded(COMPONENTS);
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
    void jarsAddedBeforeTheAnalysisScreenWasShownFetchNothing() {
        App app = app();
        app.handleKey(key('X'));

        assertThat(app.jarsAdded(jarsResult("/a.jar"))).isEmpty();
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
