package io.github.mfuerstenau.leia.tui.search;

import static io.github.mfuerstenau.leia.tui.TestScreens.ctrl;
import static io.github.mfuerstenau.leia.tui.TestScreens.key;
import static org.assertj.core.api.Assertions.assertThat;

import dev.tamboui.tui.event.KeyCode;
import dev.tamboui.tui.event.KeyEvent;
import io.github.mfuerstenau.leia.client.documents.DocumentsModel;
import io.github.mfuerstenau.leia.client.query.AnalysisSettings;
import io.github.mfuerstenau.leia.client.query.AnalyzerSettings;
import io.github.mfuerstenau.leia.client.search.SearchModel;
import io.github.mfuerstenau.leia.client.search.SearchModel.Mode;
import io.github.mfuerstenau.leia.client.search.SearchModel.Request;
import io.github.mfuerstenau.leia.client.values.Optionals;
import io.github.mfuerstenau.leia.protocol.analysis.Analyzer;
import io.github.mfuerstenau.leia.protocol.analysis.AutoStopWords;
import io.github.mfuerstenau.leia.protocol.analysis.FieldStopWords;
import io.github.mfuerstenau.leia.protocol.document.BytesValue;
import io.github.mfuerstenau.leia.protocol.document.GetReconstructResult;
import io.github.mfuerstenau.leia.protocol.document.KnnVector;
import io.github.mfuerstenau.leia.protocol.document.ReconstructResult;
import io.github.mfuerstenau.leia.protocol.document.ReconstructSource;
import io.github.mfuerstenau.leia.protocol.document.ReconstructedField;
import io.github.mfuerstenau.leia.protocol.document.StoredType;
import io.github.mfuerstenau.leia.protocol.document.StoredValue;
import io.github.mfuerstenau.leia.protocol.document.TermVectorTerm;
import io.github.mfuerstenau.leia.protocol.filter.FilterPattern;
import io.github.mfuerstenau.leia.protocol.filter.StartFilterParams;
import io.github.mfuerstenau.leia.protocol.index.DocValuesType;
import io.github.mfuerstenau.leia.protocol.index.Feature;
import io.github.mfuerstenau.leia.protocol.index.IndexField;
import io.github.mfuerstenau.leia.protocol.index.IndexOptions;
import io.github.mfuerstenau.leia.protocol.index.TermStats;
import io.github.mfuerstenau.leia.protocol.index.VectorEncoding;
import io.github.mfuerstenau.leia.protocol.index.VectorSimilarity;
import io.github.mfuerstenau.leia.protocol.knn.GetKnnRecallResult;
import io.github.mfuerstenau.leia.protocol.knn.KnnRecallMiss;
import io.github.mfuerstenau.leia.protocol.knn.KnnRecallResult;
import io.github.mfuerstenau.leia.protocol.knn.KnnRecallTarget;
import io.github.mfuerstenau.leia.protocol.search.Bm25Similarity;
import io.github.mfuerstenau.leia.protocol.search.ClassicQuery;
import io.github.mfuerstenau.leia.protocol.search.ClassicSimilarity;
import io.github.mfuerstenau.leia.protocol.search.DocValuesNumber;
import io.github.mfuerstenau.leia.protocol.search.DocValuesQuery;
import io.github.mfuerstenau.leia.protocol.search.DocValuesRange;
import io.github.mfuerstenau.leia.protocol.search.DocumentHighlight;
import io.github.mfuerstenau.leia.protocol.search.Explanation;
import io.github.mfuerstenau.leia.protocol.search.FieldMatches;
import io.github.mfuerstenau.leia.protocol.search.FieldSort;
import io.github.mfuerstenau.leia.protocol.search.GetExplainResult;
import io.github.mfuerstenau.leia.protocol.search.GetHighlightResult;
import io.github.mfuerstenau.leia.protocol.search.GetQueryTermsResult;
import io.github.mfuerstenau.leia.protocol.search.GetSearchResult;
import io.github.mfuerstenau.leia.protocol.search.GetStoredScanResult;
import io.github.mfuerstenau.leia.protocol.search.HighlightOptions;
import io.github.mfuerstenau.leia.protocol.search.HighlightPassage;
import io.github.mfuerstenau.leia.protocol.search.Hit;
import io.github.mfuerstenau.leia.protocol.search.HitField;
import io.github.mfuerstenau.leia.protocol.search.HitHighlight;
import io.github.mfuerstenau.leia.protocol.search.KnnQuery;
import io.github.mfuerstenau.leia.protocol.search.LikeTerm;
import io.github.mfuerstenau.leia.protocol.search.MatchSpan;
import io.github.mfuerstenau.leia.protocol.search.MoreLikeThisQuery;
import io.github.mfuerstenau.leia.protocol.search.OffsetSource;
import io.github.mfuerstenau.leia.protocol.search.ParserOptions;
import io.github.mfuerstenau.leia.protocol.search.PointField;
import io.github.mfuerstenau.leia.protocol.search.PointType;
import io.github.mfuerstenau.leia.protocol.search.QueryLeaf;
import io.github.mfuerstenau.leia.protocol.search.QueryLeafKind;
import io.github.mfuerstenau.leia.protocol.search.QueryOperator;
import io.github.mfuerstenau.leia.protocol.search.ScoreSort;
import io.github.mfuerstenau.leia.protocol.search.SearchQuery;
import io.github.mfuerstenau.leia.protocol.search.SearchResults;
import io.github.mfuerstenau.leia.protocol.search.Similarity;
import io.github.mfuerstenau.leia.protocol.search.Snippet;
import io.github.mfuerstenau.leia.protocol.search.SortKey;
import io.github.mfuerstenau.leia.protocol.search.SortMissing;
import io.github.mfuerstenau.leia.protocol.search.SortSelector;
import io.github.mfuerstenau.leia.protocol.search.SortType;
import io.github.mfuerstenau.leia.protocol.search.SortValue;
import io.github.mfuerstenau.leia.protocol.search.StandardQuery;
import io.github.mfuerstenau.leia.protocol.search.StartExplainParams;
import io.github.mfuerstenau.leia.protocol.search.StartHighlightParams;
import io.github.mfuerstenau.leia.protocol.search.StartSearchParams;
import io.github.mfuerstenau.leia.protocol.search.StartStoredScanParams;
import io.github.mfuerstenau.leia.protocol.search.StoredScanHit;
import io.github.mfuerstenau.leia.protocol.search.StoredScanResult;
import io.github.mfuerstenau.leia.protocol.search.TermQuery;
import io.github.mfuerstenau.leia.protocol.search.TotalHitsRelation;
import io.github.mfuerstenau.leia.protocol.search.ValueHighlight;
import io.github.mfuerstenau.leia.protocol.terms.GetTermDocFreqsResult;
import io.github.mfuerstenau.leia.protocol.terms.TermDocFreq;
import io.github.mfuerstenau.leia.tui.TestScreens;
import io.github.mfuerstenau.leia.tui.widgets.GoMenu;
import io.github.mfuerstenau.leia.tui.widgets.Jump;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Optional;
import java.util.OptionalInt;
import java.util.OptionalLong;
import java.util.Set;
import java.util.stream.IntStream;
import org.jspecify.annotations.Nullable;
import org.junit.jupiter.api.Test;

/** The tests of {@code search.rs}, ported, and what the asynchronous replies add. */
class SearchTest {

    private static final Analyzer STANDARD = AnalyzerSettings.standardAnalyzer();
    private static final int PAGE = SearchModel.SEARCH_PAGE;

    private static Similarity bm25() {
        return new Similarity(Optional.of(new Bm25Similarity(1.2f, 0.75f)), Optional.empty(), Optional.empty());
    }

    private static IndexField field(String name, IndexOptions indexOptions) {
        return new IndexField(
                name,
                0,
                indexOptions,
                false,
                false,
                false,
                DocValuesType.NONE,
                0,
                0,
                0,
                Optional.empty(),
                Optional.empty(),
                Optional.of(new TermStats(1, 1, 1)));
    }

    private static IndexField point(String name, int bytes, DocValuesType docValues) {
        return new IndexField(
                name,
                0,
                IndexOptions.NONE,
                false,
                false,
                false,
                docValues,
                1,
                bytes,
                0,
                Optional.empty(),
                Optional.empty(),
                Optional.empty());
    }

    private static IndexField docValues(String name, DocValuesType docValues) {
        return new IndexField(
                name,
                0,
                IndexOptions.NONE,
                false,
                false,
                false,
                docValues,
                0,
                0,
                0,
                Optional.empty(),
                Optional.empty(),
                Optional.empty());
    }

    /**
     * {@code id} (docs only), {@code stored} (no postings), {@code title} and {@code body}
     * (positions), the points {@code price} (8 bytes, with numeric doc values) and {@code quantity} (4
     * bytes), and {@code category} (sorted doc values).
     */
    private static List<IndexField> fields() {
        return List.of(
                field("id", IndexOptions.DOCS),
                field("stored", IndexOptions.NONE),
                field("title", IndexOptions.DOCS_AND_FREQS_AND_POSITIONS),
                field("body", IndexOptions.DOCS_AND_FREQS_AND_POSITIONS_AND_OFFSETS),
                point("price", 8, DocValuesType.NUMERIC),
                point("quantity", 4, DocValuesType.NONE),
                docValues("category", DocValuesType.SORTED));
    }

    private static SearchPlay search() {
        return new SearchPlay(fields(), 500);
    }

    private static Optional<Request> press(SearchPlay search, KeyEvent key) {
        return search.handleKey(key);
    }

    private static Optional<Request> press(SearchPlay search, KeyCode code) {
        return search.handleKey(key(code));
    }

    private static Optional<Request> press(SearchPlay search, char c) {
        return search.handleKey(key(c));
    }

    private static void typed(SearchPlay search, String text) {
        text.codePoints()
                .forEach(c -> assertThat(press(search, KeyEvent.ofChar(c))).isEmpty());
    }

    private static SearchQuery classic(String expression, String field, QueryOperator operator) {
        return new SearchQuery(
                Optional.of(new ClassicQuery(
                        expression,
                        field,
                        operator,
                        new ParserOptions(
                                false, 0, 0, true, Optional.empty(), List.of(), Optional.empty(), Optional.empty()),
                        2,
                        false,
                        false,
                        STANDARD)),
                Optional.empty(),
                Optional.empty(),
                Optional.empty(),
                Optional.empty(),
                Optional.empty());
    }

    private static StartSearchParams params(SearchQuery query, int offset, int limit) {
        return new StartSearchParams(
                query,
                bm25(),
                List.of(),
                offset,
                limit,
                false,
                Optional.empty(),
                Optional.of(
                        new HighlightOptions(SearchModel.HIGHLIGHT_PASSAGES, true, new AnalysisSettings().analyzer())));
    }

    /** The search that {@code request} starts. */
    private static Request.Start started(Request request) {
        assertThat(request).isInstanceOf(Request.Start.class);
        return (Request.Start) request;
    }

    /** Asserts that {@code request} starts a search with these params, cancelling these jobs. */
    private static Request.Start assertSearch(
            Request request, SearchQuery query, int offset, int limit, List<Long> cancel) {
        Request.Start start = started(request);
        assertThat(start.params()).isEqualTo(params(query, offset, limit));
        assertThat(start.cancel()).isEqualTo(cancel);
        return start;
    }

    private static Hit hit(int docId) {
        return new Hit(
                docId,
                1.5f,
                List.of(),
                List.of(new HitField("id", List.of(new StoredValue(StoredType.STRING, "doc-" + docId, false)))),
                List.of());
    }

    private static GetSearchResult results(int from, int to, long totalHits) {
        return new GetSearchResult(
                500,
                Optional.of(new SearchResults(
                        "title:red",
                        "title:red",
                        totalHits,
                        TotalHitsRelation.EQUAL_TO,
                        IntStream.range(from, to).mapToObj(SearchTest::hit).toList(),
                        3,
                        Optional.empty())));
    }

    private static String render(SearchPlay search) {
        return render(search, 100, 24);
    }

    private static String render(SearchPlay search, int width, int height) {
        return TestScreens.render(frame -> search.render(frame, frame.area()), width, height);
    }

    @Test
    void aClassicOnlyIndexSearchesWithoutHighlightsOrOtherModes() {
        SearchPlay search = search().withFeatures(Set.of(Feature.CLASSIC_SEARCH, Feature.DOCUMENTS));
        assertThat(TestScreens.allKeys(search.keys()))
                .contains("/ query", "p parser options", "l stored fields", "⏎ open doc")
                .doesNotContain("m mode", "x explain", "H highlight", "v view", "b/B browse", "s/S sort");
        assertThat(press(search, 'm')).hasValue(new Request.Unsupported("Other modes"));
        assertThat(press(search, 's')).hasValue(new Request.Unsupported("Similarity and sort"));

        press(search, '/');
        typed(search, "red");
        Request.Start start = started(press(search, KeyCode.ENTER).orElseThrow());
        assertThat(start.params().query().classic()).isPresent();
        assertThat(start.params().highlight()).isEmpty();
        assertThat(search.searchStarted(start.searchId(), 1)).isEmpty();
        search.searchProgress(start.searchId(), results(0, 2, 2));
        assertThat(render(search))
                .contains("p parser options · l stored fields per hit")
                .doesNotContain("x explains", "s similarity");
        assertThat(press(search, 'x')).hasValue(new Request.Unsupported("Explain"));
        assertThat(press(search, 'y')).hasValue(new Request.Unsupported("Explain"));
        assertThat(press(search, 'H')).hasValue(new Request.Unsupported("Highlight"));
    }

    /** A runtime with term queries has the term mode, without similarity and sort (ADR 0058). */
    @Test
    void aRuntimeWithTermQueriesHasTheTermMode() {
        SearchPlay search =
                search().withFeatures(Set.of(Feature.CLASSIC_SEARCH, Feature.TERM_SEARCH, Feature.DOCUMENTS));
        assertThat(search.keys().text()).contains("m mode");
        assertThat(press(search, 'm')).isEmpty();
        assertThat(search.mode()).isEqualTo(Mode.TERM);
        assertThat(press(search, 'm')).isEmpty();
        assertThat(search.mode()).isEqualTo(Mode.CLASSIC);
        assertThat(press(search, 's')).hasValue(new Request.Unsupported("Similarity and sort"));
    }

    /** A runtime that scores has the similarity and sort popup in its modes (ADR 0064). */
    @Test
    void aRuntimeThatScoresHasTheSimilarityAndSort() {
        SearchPlay search = search().withFeatures(Set.of(Feature.CLASSIC_SEARCH, Feature.SCORING, Feature.DOCUMENTS));
        assertThat(TestScreens.allKeys(search.keys())).contains("p parser options", "s/S sort", "l stored fields");

        press(search, '/');
        typed(search, "red");
        Request.Start start = started(press(search, KeyCode.ENTER).orElseThrow());
        search.searchProgress(start.searchId(), results(0, 2, 2));
        assertThat(render(search)).contains("p parser options · s similarity and sort · l stored fields per hit");
        assertThat(press(search, 's')).isEmpty();
        assertThat(search.prompting()).isTrue();
        assertThat(render(search)).contains("Similarity and sort");
    }

    /** A runtime that reads vectors searches them with its classic search (ADR 0049). */
    @Test
    void aClassicOnlyIndexWithVectorsSearchesTheNearestToo() {
        SearchPlay search =
                knnSearch().withFeatures(Set.of(Feature.CLASSIC_SEARCH, Feature.KNN_VECTORS, Feature.DOCUMENTS));
        assertThat(search.keys().text()).contains("m mode");
        assertThat(press(search, 'm')).isEmpty();
        assertThat(search.mode()).isEqualTo(Mode.KNN);
        assertThat(press(search, 'm')).isEmpty();
        assertThat(search.mode()).isEqualTo(Mode.CLASSIC);

        Request.Start start = started(search.knnQuery("embedding", 3).orElseThrow());
        assertThat(start.params().query().knn()).isPresent();
        assertThat(start.params().highlight()).isEmpty();
        assertThat(press(search, 's')).hasValue(new Request.Unsupported("Similarity and sort"));
        assertThat(render(search)).doesNotContain("s similarity");
    }

    /** A runtime with the parts of ADR 0066 has their modes; doc values need DOC_VALUES too. */
    @Test
    void aRuntimeWithTheOtherQueriesHasTheirModes() {
        Set<Feature> classic = Set.of(Feature.CLASSIC_SEARCH, Feature.DOCUMENTS, Feature.DOC_VALUES);
        assertThat(cycle(search().withFeatures(classic))).containsExactly(Mode.CLASSIC);

        Set<Feature> parts = new HashSet<>(classic);
        parts.addAll(List.of(Feature.STANDARD_SEARCH, Feature.MORE_LIKE_THIS, Feature.DOC_VALUES_SEARCH));
        assertThat(cycle(search().withFeatures(parts)))
                .containsExactly(Mode.CLASSIC, Mode.STANDARD, Mode.DOC_VALUES, Mode.LIKE, Mode.LIKE_TEXT);
        parts.remove(Feature.DOC_VALUES);
        assertThat(cycle(search().withFeatures(parts)))
                .containsExactly(Mode.CLASSIC, Mode.STANDARD, Mode.LIKE, Mode.LIKE_TEXT);
    }

    /** The modes that {@code m} goes through, from the first back to it. */
    private static List<Mode> cycle(SearchPlay search) {
        List<Mode> modes = new ArrayList<>(List.of(search.mode()));
        while (true) {
            press(search, 'm');
            if (search.mode() == modes.getFirst()) {
                return modes;
            }
            modes.add(search.mode());
        }
    }

    @Test
    void cyclesOnlyThroughTheModesTheIndexHas() {
        SearchPlay search = search().withFeatures(Set.of(Feature.CLASSIC_SEARCH, Feature.STORED_SCAN));
        assertThat(search.keys().text()).startsWith(" / query").contains("m mode");
        assertThat(press(search, 'm')).isEmpty();
        assertThat(search.keys().text()).startsWith(" / pattern");
        assertThat(press(search, 'm')).isEmpty();
        assertThat(search.keys().text()).startsWith(" / query");
    }

    /** A search for {@code red} whose first page is in: hits 0 to {@code count - 1} of {@code totalHits}. */
    private static SearchPlay searched(int count, long totalHits) {
        return searched(search(), count, totalHits);
    }

    /** {@code search} with the hits of {@code red}, {@code count} of {@code totalHits}, for the fit tests too. */
    static SearchPlay searched(SearchPlay search, int count, long totalHits) {
        press(search, '/');
        typed(search, "red");
        long id = started(press(search, KeyCode.ENTER).orElseThrow()).searchId();
        assertThat(search.searchStarted(id, 1)).isEmpty();
        search.searchProgress(id, results(0, count, totalHits));
        return search;
    }

    /** The id of the running search. */
    private static long runningId(SearchPlay search) {
        return search.searchJob().orElseThrow()[0];
    }

    /** Starts the running search as {@code jobId} and returns its id. */
    private static long start(SearchPlay search, Request request, long jobId) {
        long id = started(request).searchId();
        assertThat(search.searchStarted(id, jobId)).isEmpty();
        return id;
    }

    /** The search screen in regex mode, with {@code pattern} submitted. */
    private static Request.StoredScan regex(SearchPlay search, String pattern) {
        for (int i = 0; i < 7; i++) {
            assertThat(press(search, 'm')).isEmpty();
        }
        press(search, '/');
        typed(search, pattern);
        Optional<Request> request = press(search, KeyCode.ENTER);
        assertThat(request).containsInstanceOf(Request.StoredScan.class);
        Request.StoredScan scan = (Request.StoredScan) request.orElseThrow();
        assertThat(scan.cancel()).isEmpty();
        return scan;
    }

    private static StoredScanHit scanHit(int docId, String field) {
        return new StoredScanHit(
                docId, docId == 37, field, 1, 12, 1, List.of(new MatchSpan(4, 7)), new Snippet(0, "the red lamp"));
    }

    private static GetStoredScanResult scanPoll(List<StoredScanHit> hits, boolean done) {
        return new GetStoredScanResult(
                250,
                2,
                2,
                hits,
                done ? Optional.of(new StoredScanResult(500, 2, 2, false, 0, List.of(), 9)) : Optional.empty());
    }

    @Test
    void regexModeScansTheStoredValues() {
        SearchPlay search = search();
        Request.StoredScan scan = regex(search, "re+d (x)");

        assertThat(scan.params()).isEqualTo(new StartStoredScanParams("re+d (x)", false, Optional.empty(), false));
        search.storedScanStarted(scan.scanId(), 6);
        assertThat(search.storedScanJob().map(job -> job[1])).hasValue(6L);
        assertThat(search.jobs()).containsExactly(6L);
        search.storedScanProgress(scan.scanId(), scanPoll(List.of(scanHit(3, "body")), false));
        assertThat(search.storedScanFromHit()).isEqualTo(1);
        assertThat(render(search))
                .contains(
                        "Regex over stored values · fields all · match case",
                        "2 values · scanning… 50% of 500 docs",
                        "the red lamp");

        search.storedScanProgress(scan.scanId(), scanPoll(List.of(scanHit(37, "title")), true));
        assertThat(search.storedScanJob()).isEmpty();
        assertThat(render(search)).contains("2 values in 2 docs in 9 ms", "37✗");
    }

    @Test
    void regexModeSettingsScanAgainAndOtherKeysDoNothing() {
        SearchPlay search = search();
        Request.StoredScan scan = regex(search, "red");
        search.storedScanStarted(scan.scanId(), 6);

        Request.StoredScan again = (Request.StoredScan) press(search, 'i').orElseThrow();
        assertThat(again.params().caseInsensitive()).isTrue();
        assertThat(again.cancel()).containsExactly(6L);
        Request.StoredScan deleted = (Request.StoredScan) press(search, 'd').orElseThrow();
        assertThat(deleted.params().includeDeleted()).isTrue();
        for (char c : "psfFatx".toCharArray()) {
            assertThat(press(search, c)).as("%s", c).isEmpty();
            assertThat(search.hasForm()).as("%s", c).isFalse();
        }
        assertThat(render(search)).contains("ignore case · deleted docs too");
    }

    @Test
    void regexHitsOpenTheirDocumentAndValue() {
        SearchPlay search = search();
        Request.StoredScan scan = regex(search, "red");
        search.storedScanStarted(scan.scanId(), 6);
        search.storedScanProgress(
                scan.scanId(), scanPoll(List.of(scanHit(3, "body"), scanHit(3, "title"), scanHit(8, "body")), true));

        assertThat(press(search, KeyCode.ENTER)).hasValue(new Request.Document(3));
        press(search, KeyCode.DOWN);
        assertThat(press(search, 'v')).hasValue(new Request.View(3, "title", 1, List.of(new MatchSpan(4, 7)), 1));
        assertThat(search.step(true)).hasValue(new Request.Document(8));
        assertThat(search.step(true)).isEmpty();
    }

    @Test
    void leavingRegexModeStopsTheScan() {
        SearchPlay search = search();
        Request.StoredScan scan = regex(search, "red");
        search.storedScanStarted(scan.scanId(), 6);

        assertThat(press(search, 'm')).hasValue(new Request.Cancel(List.of(6L)));
        assertThat(search.mode()).isEqualTo(Mode.CLASSIC);
        assertThat(search.hasScan()).isFalse();
        // Back in regex mode, nothing runs by itself.
        for (int i = 0; i < 7; i++) {
            assertThat(press(search, 'm')).isEmpty();
        }
        assertThat(search.hasScan()).isFalse();
    }

    @Test
    void aStoppedScanKeepsItsHits() {
        SearchPlay search = search();
        Request.StoredScan scan = regex(search, "red");
        search.storedScanStarted(scan.scanId(), 6);
        search.storedScanProgress(scan.scanId(), scanPoll(List.of(scanHit(3, "body")), false));

        assertThat(search.cancel()).containsExactly(6L);

        assertThat(search.jobs()).isEmpty();
        assertThat(search.running()).isFalse();
        assertThat(render(search)).contains("2 values so far · stopped", "the red lamp");
    }

    @Test
    void parsesWithTheAnalysisOfTheAnalysisScreen() {
        SearchPlay search = search();
        var found = new AutoStopWords(1, List.of(new FieldStopWords("body", List.of("the"))));
        AnalysisSettings analysis = new AnalysisSettings()
                .withAnalyzer("title", new AnalyzerSettings())
                .withStopWords(found);
        search.setAnalyzer(analysis);

        assertThat(render(search, 130, 24))
                .contains("Analyzer   standard analyzer · 1 field own · 1 auto stop word in 1 field");
        press(search, '/');
        typed(search, "fox");
        Request.Start start = (Request.Start) press(search, KeyCode.ENTER).orElseThrow();
        assertThat(start.params().query().classic().orElseThrow().analyzer()).isEqualTo(analysis.analyzer());
    }

    @Test
    void typesAQueryForTheFirstTextField() {
        SearchPlay search = search();
        assertThat(render(search)).contains("Press / to type a query.", "default field title · OR · count to 1000");

        assertThat(press(search, '/')).isEmpty();
        assertThat(search.prompting()).isTrue();
        typed(search, "red qx");
        press(search, ctrl('w'));
        typed(search, "fox");

        assertSearch(
                press(search, KeyCode.ENTER).orElseThrow(),
                classic("red fox", "title", QueryOperator.OR),
                0,
                PAGE,
                List.of());
        assertThat(search.prompting()).isFalse();
        // Esc leaves the line without searching; a blank line searches nothing.
        press(search, '/');
        assertThat(press(search, KeyCode.ESCAPE)).isEmpty();
        assertThat(search.prompting()).isFalse();
    }

    @Test
    void aBlankQuerySearchesNothing() {
        SearchPlay search = search();
        press(search, '/');
        typed(search, "  ");

        assertThat(press(search, KeyCode.ENTER)).isEmpty();
        assertThat(press(search, 't')).isEmpty();
    }

    @Test
    void showsTheProgressThenTheHits() {
        SearchPlay search = search();
        press(search, '/');
        typed(search, "red");
        long id = start(search, press(search, KeyCode.ENTER).orElseThrow(), 1);
        assertThat(search.searchJob())
                .hasValueSatisfying(job -> assertThat(job[1]).isEqualTo(1));
        search.searchProgress(id, new GetSearchResult(200, Optional.empty()));
        assertThat(render(search)).contains("searching… 40%");

        assertThat(search.searchProgress(id, results(0, 2, 2))).isEmpty();
        assertThat(search.searchJob()).isEmpty();
        assertThat(render(search)).contains("2 hits in 3 ms", "id=doc-1", "Parsed     title:red");
        assertThat(press(search, KeyCode.DOWN)).isEmpty();
        assertThat(press(search, KeyCode.ENTER)).hasValue(new Request.Document(1));
    }

    @Test
    void fetchesTheNextPageAtTheLastRow() {
        SearchPlay search = searched(PAGE, 150);
        SearchQuery query = classic("red", "title", QueryOperator.OR);

        long id = assertSearch(press(search, KeyCode.END).orElseThrow(), query, PAGE, PAGE, List.of())
                .searchId();
        search.searchStarted(id, 2);
        // No second request while the page is on its way.
        assertThat(press(search, KeyCode.END)).isEmpty();
        assertThat(search.searchProgress(id, results(100, 150, 150))).isEmpty();
        assertThat(render(search)).contains("150 hits");

        // That was the last page.
        assertThat(press(search, KeyCode.END)).isEmpty();
        assertThat(render(search)).doesNotContain("…");
    }

    @Test
    void aFailedPageKeepsTheHits() {
        SearchPlay search = searched(PAGE, 150);
        long id = start(search, press(search, KeyCode.END).orElseThrow(), 2);

        search.searchFailed(id, "Cannot search the index: gone");

        assertThat(render(search)).contains("150 hits in 3 ms · cannot read more");
        assertThat(press(search, KeyCode.UP)).isEmpty();
        assertThat(press(search, KeyCode.END)).isEmpty();
    }

    @Test
    void showsWhyASearchFailed() {
        SearchPlay search = search();
        press(search, '/');
        typed(search, "title:(red");
        long id = started(press(search, KeyCode.ENTER).orElseThrow()).searchId();

        search.searchFailed(id, "Invalid query: Cannot parse 'title:(red'");

        assertThat(render(search)).contains("Search failed", "Cannot parse 'title:(red'");
        assertThat(search.searchJob()).isEmpty();
    }

    @Test
    void aChangedSettingSearchesAgainAndStopsTheRunningSearch() {
        SearchPlay search = searched(2, 2);
        press(search, '/');
        start(search, press(search, KeyCode.ENTER).orElseThrow(), 7);

        assertSearch(
                press(search, 'a').orElseThrow(), classic("red", "title", QueryOperator.AND), 0, PAGE, List.of(7L));
        assertSearch(press(search, 'f').orElseThrow(), classic("red", "body", QueryOperator.AND), 0, PAGE, List.of());
        // f wraps around, and F steps back.
        press(search, 'f');
        assertSearch(press(search, 'F').orElseThrow(), classic("red", "body", QueryOperator.AND), 0, PAGE, List.of());
        assertThat(started(press(search, 't').orElseThrow()).params().exactTotalHits())
                .isTrue();
        assertThat(render(search)).contains("AND · exact count");
    }

    @Test
    void termModeTakesTheLineAsOneTerm() {
        SearchPlay search = searched(2, 2);

        press(search, 'm');
        StartSearchParams params = started(press(search, 'm').orElseThrow()).params();
        assertThat(params.query().term()).hasValue(new TermQuery("title", new BytesValue("red", false)));
        assertThat(render(search)).contains("Term · field title");
        // There is no operator and there are no parser options for a term.
        assertThat(press(search, 'a')).isEmpty();
        assertThat(press(search, 'p')).isEmpty();
        assertThat(search.prompting()).isFalse();
    }

    private static DocValuesQuery docValuesOf(Request request) {
        return started(request).params().query().docValues().orElseThrow();
    }

    private static BytesValue text(String value) {
        return new BytesValue(value, false);
    }

    /** The search screen in doc values mode, on {@code price}. */
    private static SearchPlay docValuesMode() {
        SearchPlay search = search();
        for (int i = 0; i < 3; i++) {
            assertThat(press(search, 'm')).isEmpty();
        }
        assertThat(search.mode()).isEqualTo(Mode.DOC_VALUES);
        return search;
    }

    @Test
    void docValuesModeSearchesTheValuesOfAField() {
        SearchPlay search = docValuesMode();
        assertThat(render(search))
                .contains(
                        "Doc values · field price (NUMERIC) · long · count to 1000",
                        "Press / to type a value, several values, a range, or a prefix.");
        assertThat(search.keys().text()).startsWith(" / values");

        press(search, '/');
        typed(search, "{1 TO *]");
        assertThat(docValuesOf(press(search, KeyCode.ENTER).orElseThrow()))
                .isEqualTo(new DocValuesQuery(
                        "price",
                        Optional.of(DocValuesNumber.LONG),
                        Optional.empty(),
                        Optional.of(new DocValuesRange(Optional.of(text("1")), Optional.empty(), false, true)),
                        Optional.empty()));

        // n steps the encoding of the numbers, and searches again.
        assertThat(docValuesOf(press(search, 'n').orElseThrow()).number()).hasValue(DocValuesNumber.DOUBLE);
        assertThat(render(search)).contains("price (NUMERIC) · double bits");
        // There is no operator and there are no parser options; h is for bytes only.
        assertThat(press(search, 'a')).isEmpty();
        assertThat(press(search, 'p')).isEmpty();
        assertThat(press(search, 'h')).isEmpty();
        assertThat(search.prompting()).isFalse();
    }

    @Test
    void docValuesModeStepsThroughTheFieldsWithDocValues() {
        SearchPlay search = docValuesMode();
        press(search, '/');
        typed(search, "books \"new york\"");
        press(search, KeyCode.ENTER);

        DocValuesQuery query = docValuesOf(press(search, 'f').orElseThrow());
        assertThat(query.field()).isEqualTo("category");
        assertThat(query.number()).isEmpty();
        assertThat(query.values()).hasValue(List.of(text("books"), text("new york")));
        assertThat(render(search)).contains("Doc values · field category (SORTED) · text");
        // n is for numbers only.
        assertThat(press(search, 'n')).isEmpty();
        // f goes round to price again.
        assertThat(docValuesOf(press(search, 'f').orElseThrow()).field()).isEqualTo("price");
    }

    @Test
    void docValuesModeSearchesByAPrefix() {
        SearchPlay search = docValuesMode();
        press(search, '/');
        typed(search, "1*");
        assertThat(press(search, KeyCode.ENTER)).isEmpty();
        assertThat(render(search)).contains("A prefix is for doc values of bytes; numbers take a range.");

        DocValuesQuery query = docValuesOf(press(search, 'f').orElseThrow());
        assertThat(query.field()).isEqualTo("category");
        assertThat(query.prefix()).hasValue(text("1"));
        assertThat(query.values()).isEmpty();
        assertThat(query.range()).isEmpty();
    }

    @Test
    void aDocValuesLineThatDoesntReadSaysWhy() {
        SearchPlay search = docValuesMode();
        press(search, 'f');
        press(search, '/');
        typed(search, "80ff");
        start(search, press(search, KeyCode.ENTER).orElseThrow(), 4);

        // In hex, "80ff" reads; "8" doesn't, and the running search stops.
        Optional<Request> hex = press(search, 'h');
        assertThat(docValuesOf(hex.orElseThrow()).values()).hasValue(List.of(new BytesValue("80ff", true)));
        start(search, hex.orElseThrow(), 5);
        press(search, '/');
        press(search, KeyCode.BACKSPACE);
        press(search, KeyCode.BACKSPACE);
        press(search, KeyCode.BACKSPACE);
        assertThat(press(search, KeyCode.ENTER)).hasValue(new Request.Cancel(List.of(5L)));
        assertThat(render(search)).contains("Cannot read the values", "'8' is not hex", "category (SORTED) · hex");

        press(search, '/');
        typed(search, "0");
        assertThat(docValuesOf(press(search, KeyCode.ENTER).orElseThrow()).values())
                .isPresent();
        assertThat(render(search)).doesNotContain("Cannot read the values");
    }

    @Test
    void theDocumentsScreenSearchesDocValues() {
        SearchPlay search = search();

        DocValuesQuery query =
                docValuesOf(search.docValuesQuery("category", DocValuesNumber.FLOAT, false, List.of("new york", "*"))
                        .orElseThrow());

        assertThat(query.number()).isEmpty();
        assertThat(query.values()).hasValue(List.of(text("new york"), text("*")));
        assertThat(search.inputText()).isEqualTo("\"new york\" \"*\"");
        // A value ending in * is quoted, so it is not a prefix.
        assertThat(docValuesOf(search.docValuesQuery("category", DocValuesNumber.LONG, false, List.of("kit*"))
                                .orElseThrow())
                        .values())
                .hasValue(List.of(text("kit*")));
        assertThat(search.inputText()).isEqualTo("\"kit*\"");
        query = docValuesOf(search.docValuesQuery("price", DocValuesNumber.FLOAT, false, List.of("1.5"))
                .orElseThrow());
        assertThat(query.number()).hasValue(DocValuesNumber.FLOAT);
        assertThat(query.values()).hasValue(List.of(text("1.5")));
        assertThat(search.docValuesQuery("title", DocValuesNumber.LONG, false, List.of()))
                .isEmpty();
    }

    @Test
    void docValuesBrowseTheDocumentsAndSurviveAReopen() {
        SearchPlay search = docValuesMode();
        search.docValuesQuery("category", DocValuesNumber.LONG, true, List.of("00"));

        Request.Filter filter = (Request.Filter) press(search, 'b').orElseThrow();
        assertThat(filter.label()).isEqualTo("category:00");
        assertThat(filter.params().query().flatMap(SearchQuery::docValues).map(DocValuesQuery::field))
                .hasValue("category");

        search.setNumber(DocValuesNumber.SORTABLE_FLOAT);
        SearchPlay reopened = search.reopened(
                List.of(
                        docValues("category", DocValuesType.SORTED),
                        field("title", IndexOptions.DOCS_AND_FREQS_AND_POSITIONS)),
                500,
                false);
        assertThat(reopened.mode()).isEqualTo(Mode.DOC_VALUES);
        assertThat(reopened.docValuesFieldName()).hasValue("category");
        assertThat(reopened.number()).isEqualTo(DocValuesNumber.SORTABLE_FLOAT);
        assertThat(reopened.hex()).isTrue();
    }

    private static IndexField vector(String name, int dimension, VectorEncoding encoding, VectorSimilarity similarity) {
        return new IndexField(
                name,
                0,
                IndexOptions.NONE,
                false,
                false,
                false,
                DocValuesType.NONE,
                0,
                0,
                dimension,
                Optional.of(encoding),
                Optional.of(similarity),
                Optional.empty());
    }

    /** The fields of {@link #fields}, and a float and a byte vector field. */
    private static SearchPlay knnSearch() {
        List<IndexField> fields = new ArrayList<>(fields());
        fields.add(vector("embedding", 3, VectorEncoding.FLOAT32, VectorSimilarity.COSINE));
        fields.add(vector("fingerprint", 2, VectorEncoding.BYTE, VectorSimilarity.EUCLIDEAN));
        return new SearchPlay(fields, 500);
    }

    /** {@link #knnSearch} in the KNN mode, after classic, standard, term and doc values. */
    private static SearchPlay knnMode() {
        SearchPlay search = knnSearch();
        for (int i = 0; i < 4; i++) {
            assertThat(press(search, 'm')).isEmpty();
        }
        assertThat(search.mode()).isEqualTo(Mode.KNN);
        return search;
    }

    private static KnnQuery knnOf(Request request) {
        return started(request).params().query().knn().orElseThrow();
    }

    /** Replaces the query line with {@code text} and searches. */
    private static Optional<Request> line(SearchPlay search, String text) {
        press(search, '/');
        press(search, ctrl('u'));
        typed(search, text);
        return press(search, KeyCode.ENTER);
    }

    @Test
    void knnModeSearchesFromADocumentOrAVector() {
        SearchPlay search = knnMode();
        assertThat(render(search))
                .contains(
                        "KNN · embedding (3d float, cosine) · k 10 · approximate",
                        "Press / to type a document id or a [vector]",
                        "w types a filter in classic syntax, default field title");
        assertThat(TestScreens.allKeys(search.keys())).startsWith("/ target   m mode   w filter");

        assertThat(knnOf(line(search, "42").orElseThrow()))
                .isEqualTo(new KnnQuery(
                        "embedding",
                        OptionalInt.of(42),
                        Optional.empty(),
                        OptionalInt.of(10),
                        false,
                        Optional.empty()));
        assertThat(knnOf(line(search, "[0.5, -1 2]").orElseThrow()).vector())
                .hasValue(new KnnVector(VectorEncoding.FLOAT32, List.of(0.5f, -1f, 2f), List.of()));
    }

    @Test
    void knnModeStepsTheFieldAndSaysWhyALineDoesntRead() {
        SearchPlay search = knnMode();
        line(search, "[0.5, -1, 2]");

        // f goes on to the byte field, which can't take floats.
        assertThat(press(search, 'f')).isEmpty();
        assertThat(render(search))
                .contains("KNN · fingerprint (2d byte, euclidean)", "Cannot read the target", "'0.5' is not a byte");
        assertThat(knnOf(line(search, "[1, -2]").orElseThrow()).vector())
                .hasValue(new KnnVector(VectorEncoding.BYTE, List.of(), List.of((byte) 1, (byte) -2)));
        assertThat(knnOf(press(search, 'F').orElseThrow()).field()).isEqualTo("embedding");
    }

    @Test
    void knnModeSetsKExactnessAndAFilter() {
        SearchPlay search = knnMode();
        line(search, "7");

        // e scores every document instead, without k.
        KnnQuery exact = knnOf(press(search, 'e').orElseThrow());
        assertThat(exact.exact()).isTrue();
        assertThat(exact.k()).isEmpty();
        assertThat(render(search)).contains("KNN · embedding (3d float, cosine) · exact");
        assertThat(knnOf(press(search, 'e').orElseThrow()).k()).hasValue(10);

        // k takes digits only, and stays within 1 to 10,000.
        assertThat(press(search, 'k')).isEmpty();
        assertThat(search.prompting()).isTrue();
        assertThat(search.promptKeys())
                .hasValueSatisfying(keys -> assertThat(keys).contains("set k"));
        press(search, ctrl('u'));
        typed(search, "2x5");
        assertThat(knnOf(press(search, KeyCode.ENTER).orElseThrow()).k()).hasValue(25);
        press(search, 'k');
        press(search, ctrl('u'));
        typed(search, "99999");
        assertThat(knnOf(press(search, KeyCode.ENTER).orElseThrow()).k()).hasValue(KnnQuery.MAX_K);

        // w types the filter, which a and p set as a classic query.
        press(search, 'w');
        typed(search, "red blue");
        ClassicQuery filter =
                knnOf(press(search, KeyCode.ENTER).orElseThrow()).filter().orElseThrow();
        assertThat(filter.expression()).isEqualTo("red blue");
        assertThat(filter.defaultField()).isEqualTo("title");
        assertThat(knnOf(press(search, 'a').orElseThrow())
                        .filter()
                        .orElseThrow()
                        .defaultOperator())
                .isEqualTo(QueryOperator.AND);
        assertThat(render(search)).contains("where  red blue");
        press(search, 'p');
        assertThat(search.prompting()).isTrue();
        press(search, KeyCode.ESCAPE);

        Request.Filter browse = (Request.Filter) press(search, 'b').orElseThrow();
        assertThat(browse.label()).isEqualTo("nearest embedding 7 where red blue");
        assertThat(browse.params().query().flatMap(SearchQuery::knn)).isPresent();
    }

    @Test
    void knnFromTheDocumentsScreenAndAfterAReopen() {
        SearchPlay search = knnSearch();
        assertThat(search.knnQuery("nope", 3)).isEmpty();

        KnnQuery query = knnOf(search.knnQuery("fingerprint", 3).orElseThrow());
        assertThat(query.field()).isEqualTo("fingerprint");
        assertThat(query.docId()).hasValue(3);
        assertThat(search.mode()).isEqualTo(Mode.KNN);
        press(search, 'k');
        press(search, ctrl('u'));
        typed(search, "5");
        press(search, KeyCode.ENTER);
        press(search, 'w');
        typed(search, "red");
        press(search, KeyCode.ENTER);

        SearchPlay reopened = search.reopened(
                List.of(
                        field("title", IndexOptions.DOCS_AND_FREQS_AND_POSITIONS),
                        vector("fingerprint", 2, VectorEncoding.BYTE, VectorSimilarity.EUCLIDEAN)),
                500,
                false);
        assertThat(render(reopened))
                .contains("KNN · fingerprint (2d byte, euclidean) · k 5 · approximate", "where  red");
    }

    private static Request.Recall recallOf(Request request) {
        assertThat(request).isInstanceOf(Request.Recall.class);
        return (Request.Recall) request;
    }

    private static KnnRecallResult recallResult(int targets, double mean, List<KnnRecallTarget> worst) {
        return new KnnRecallResult(
                "embedding",
                10,
                targets,
                mean,
                worst.stream().mapToDouble(KnnRecallTarget::recall).min().orElse(1),
                (int) worst.stream().filter(t -> t.missed().isEmpty()).count(),
                java.util.OptionalDouble.of(0),
                java.util.OptionalDouble.of(0),
                worst);
    }

    @Test
    void capitalKChecksTheRecallOfTheLinesTargetAndOpensAMissedDocument() {
        SearchPlay search = knnMode();
        line(search, "42");
        assertThat(TestScreens.allKeys(search.keys())).contains("K recall");

        Request.Recall recall = recallOf(press(search, 'K').orElseThrow());
        assertThat(recall.params().sample()).isEmpty();
        assertThat(recall.params().query())
                .isEqualTo(new KnnQuery(
                        "embedding",
                        OptionalInt.of(42),
                        Optional.empty(),
                        OptionalInt.of(10),
                        false,
                        Optional.empty()));
        // The search's job is stopped for it.
        assertThat(search.running()).isTrue();
        assertThat(search.knnRecallStarted(recall.recallId(), 9)).isEmpty();
        assertThat(search.knnRecallJob())
                .hasValueSatisfying(job -> assertThat(job).containsExactly(recall.recallId(), 9));
        assertThat(render(search)).contains("Recall · k 10 · checking…");

        search.knnRecallProgress(
                recall.recallId(),
                new GetKnnRecallResult(
                        1,
                        Optional.of(recallResult(
                                1,
                                0.8,
                                List.of(new KnnRecallTarget(
                                        OptionalInt.of(42),
                                        0.8,
                                        List.of(new KnnRecallMiss(4, 77, 0.5f), new KnnRecallMiss(9, 13, 0.25f))))))));
        assertThat(search.knnRecallJob()).isEmpty();
        assertThat(render(search))
                .contains(
                        "Recall · k 10 · 0.80 · missed by approximate",
                        "#4    77  0.5",
                        "#9    13  0.25",
                        "Recall     0.800 · 2 exact nearest documents missed");
        press(search, KeyCode.DOWN);
        assertThat(press(search, KeyCode.ENTER)).hasValue(new Request.Document(13));

        // The next search shows its hits again.
        assertThat(line(search, "7")).containsInstanceOf(Request.Start.class);
        assertThat(render(search)).doesNotContain("Recall ·");
    }

    @Test
    void capitalKOnABlankLineSamplesDocumentsAndSearchesAWorstTarget() {
        SearchPlay search = knnMode();
        press(search, 'w');
        typed(search, "red");
        press(search, KeyCode.ENTER);
        press(search, '/');
        press(search, ctrl('u'));
        press(search, KeyCode.ESCAPE);

        Request.Recall recall = recallOf(press(search, 'K').orElseThrow());
        assertThat(recall.params().sample()).hasValue(SearchModel.RECALL_SAMPLE);
        assertThat(recall.params().query().docId()).isEmpty();
        assertThat(recall.params().query().vector()).isEmpty();
        assertThat(recall.params().query().filter().map(ClassicQuery::expression))
                .hasValue("red");
        search.knnRecallStarted(recall.recallId(), 3);
        search.knnRecallProgress(recall.recallId(), new GetKnnRecallResult(37, Optional.empty()));
        assertThat(render(search)).contains("checking… 37 of 100 targets");

        search.knnRecallProgress(
                recall.recallId(),
                new GetKnnRecallResult(
                        100,
                        Optional.of(recallResult(
                                100,
                                0.997,
                                List.of(
                                        new KnnRecallTarget(
                                                OptionalInt.of(63), 0.9, List.of(new KnnRecallMiss(9, 363, 0.1f))),
                                        new KnnRecallTarget(OptionalInt.of(3), 1.0, List.of()))))));
        assertThat(render(search))
                .contains("100 targets · mean 0.997 · worst first", "63    0.90  #9 doc 363", "3    1.00  -");

        // Enter searches the nearest to the selected target.
        Optional<Request> searched = press(search, KeyCode.ENTER);
        assertThat(knnOf(searched.orElseThrow()).docId()).hasValue(63);
    }

    @Test
    void escStopsARecallCheck() {
        SearchPlay search = knnMode();
        Request.Recall recall = recallOf(press(search, 'K').orElseThrow());
        search.knnRecallStarted(recall.recallId(), 5);

        assertThat(search.cancel()).containsExactly(5L);
        assertThat(search.running()).isFalse();
        assertThat(render(search)).contains("Recall · k 10 · stopped", "Stopped.");
        // A start of a check that was stopped is cancelled.
        Request.Recall again = recallOf(press(search, 'K').orElseThrow());
        assertThat(search.knnRecallStarted(recall.recallId(), 6)).hasValue(6);
        assertThat(search.knnRecallStarted(again.recallId(), 7)).isEmpty();
    }

    @Test
    void aSampledRecallCheckBelongsToItsField() {
        SearchPlay search = knnMode();
        assertThat(search.keys().text()).contains("⏎ open doc");
        Request.Recall recall = recallOf(press(search, 'K').orElseThrow());
        assertThat(recall.params().sample()).hasValue(SearchModel.RECALL_SAMPLE);
        search.knnRecallStarted(recall.recallId(), 5);
        // Enter on a sampled target searches its nearest.
        assertThat(search.keys().text()).contains("⏎ nearest").doesNotContain("⏎ open doc");

        // The next field searches nothing on a blank line, but stops the check and drops it.
        assertThat(press(search, 'f')).hasValue(new Request.Cancel(List.of(5L)));
        assertThat(search.knnRecallJob()).isEmpty();
        assertThat(render(search)).contains("KNN · fingerprint").doesNotContain("Recall ·");
        assertThat(search.keys().text()).contains("⏎ open doc");
    }

    @Test
    void knnModeWithoutVectorsSaysSo() {
        SearchPlay search = search();
        for (int i = 0; i < 4; i++) {
            press(search, 'm');
        }
        assertThat(render(search)).contains("No field has KNN vectors");
        press(search, '/');
        assertThat(search.prompting()).isFalse();
    }

    @Test
    void docValuesModeWithoutDocValuesSaysSo() {
        SearchPlay search = new SearchPlay(List.of(field("title", IndexOptions.DOCS_AND_FREQS_AND_POSITIONS)), 5);
        for (int i = 0; i < 3; i++) {
            press(search, 'm');
        }
        assertThat(render(search)).contains("No field has doc values");
        press(search, '/');
        assertThat(search.prompting()).isFalse();
    }

    @Test
    void restoreShowsTheMarkedSearchAndCancelsTheNewOne() {
        SearchPlay search = searched(3, 3);
        search.step(true);
        SearchModel.Mark mark = search.mark();

        // A More-Like-This search replaces it and runs.
        start(search, search.moreLikeThis(1).orElseThrow(), 7);
        assertThat(render(search)).contains("More like this");

        assertThat(search.restore(mark)).hasValue(new Request.Cancel(List.of(7L)));
        assertThat(search.mode()).isEqualTo(Mode.CLASSIC);
        assertThat(search.jobs()).isEmpty();
        assertThat(search.running()).isFalse();
        assertThat(render(search)).contains("│red", "3 hits").doesNotContain("More like this");
        // The selection is the marked one: the next step goes to the third hit.
        assertThat(search.step(true)).hasValue(new Request.Document(2));
    }

    @Test
    void restoreOfAMarkWhoseFirstPageNeverCameShowsItCancelled() {
        SearchPlay search = search();
        press(search, '/');
        typed(search, "red");
        start(search, press(search, KeyCode.ENTER).orElseThrow(), 1);
        SearchModel.Mark mark = search.mark();
        // The next search stops the first one.
        start(search, search.moreLikeThis(1).orElseThrow(), 2);

        assertThat(search.restore(mark)).hasValue(new Request.Cancel(List.of(2L)));
        assertThat(search.running()).isFalse();
        assertThat(render(search)).contains("Cancelled.");
    }

    @Test
    void restoreOfTheShownSearchChangesNothing() {
        SearchPlay search = searched(3, 3);
        SearchModel.Mark mark = search.mark();
        search.step(true);

        assertThat(search.restore(mark)).isEmpty();
        // The step made since stays.
        assertThat(search.step(true)).hasValue(new Request.Document(2));
    }

    private static MoreLikeThisQuery like(@Nullable Integer docId, @Nullable String text, boolean boost) {
        return new MoreLikeThisQuery(
                Optionals.optionalInt(docId),
                Optional.ofNullable(text),
                List.of("title", "body"),
                2,
                5,
                OptionalInt.empty(),
                25,
                boost,
                STANDARD,
                0,
                OptionalInt.empty(),
                List.of());
    }

    private static MoreLikeThisQuery like(int docId) {
        return like(docId, null, false);
    }

    private static LikeTerm likeTerm(String field, String term, int tf, int docFreq, float score) {
        return new LikeTerm(field, term, tf, docFreq, score / tf, score);
    }

    @Test
    void likeTextModeTakesTheLineAsATextAndShowsTheChosenTerms() {
        SearchPlay search = search();
        for (int i = 0; i < 6; i++) {
            assertThat(press(search, 'm')).isEmpty();
        }
        assertThat(render(search))
                .contains("More like this text · fields title · body · count to 1000", "Press / to type a text");
        assertThat(search.keys().text()).startsWith(" / text");

        press(search, '/');
        // Anything goes into the line, unlike a document id.
        typed(search, "Red lamp 42");
        Request.Start start = started(press(search, KeyCode.ENTER).orElseThrow());
        assertThat(start.params().query().moreLikeThis()).hasValue(like(null, "Red lamp 42", false));
        // The popup is the same as for a document; f/F don't step a field.
        assertThat(press(search, 'f')).isEmpty();
        assertThat(press(search, 'p')).isEmpty();
        assertThat(search.promptKeys())
                .hasValueSatisfying(keys -> assertThat(keys).contains("a/n all/no fields"));
        press(search, KeyCode.ESCAPE);

        search.searchStarted(start.searchId(), 1);
        SearchResults found = results(2, 4, 2).results().orElseThrow();
        search.searchProgress(
                start.searchId(),
                new GetSearchResult(
                        500,
                        Optional.of(new SearchResults(
                                "like(text \"Red lamp 42\", …)",
                                found.rewrittenQuery(),
                                found.totalHits(),
                                found.totalHitsRelation(),
                                found.hits(),
                                found.tookMillis(),
                                Optional.of(List.of(
                                        likeTerm("title", "lamp", 1, 19, 4.218876f),
                                        likeTerm("body", "red\u0007", 12, 1234, 2.5f)))))));
        String screen = render(search, 100, 40);
        assertThat(screen)
                .contains(
                        "Terms          score    tf    df  field  term",
                        "              4.2189     1    19  title  lamp",
                        "              2.5000    12  1234  body   red\\u{7}");
        // A text has no source among the hits.
        assertThat(screen).doesNotContain("◆");

        // m goes on to the regex mode, which runs nothing by itself: the search is done.
        assertThat(press(search, 'm')).isEmpty();
        assertThat(search.mode()).isEqualTo(Mode.REGEX);
    }

    @Test
    void moreLikeThisModeTakesTheLineAsADocumentId() {
        SearchPlay search = search();
        for (int i = 0; i < 5; i++) {
            assertThat(press(search, 'm')).isEmpty();
        }
        assertThat(render(search))
                .contains(
                        "More like this document · fields title · body · count to 1000",
                        "Press / to type a document id");

        press(search, '/');
        // Only digits go into the line.
        typed(search, "4x2 ");
        assertThat(started(press(search, KeyCode.ENTER).orElseThrow())
                        .params()
                        .query()
                        .moreLikeThis())
                .hasValue(like(42));
        // The fields are the popup's, and there is no operator.
        assertThat(press(search, 'f')).isEmpty();
        assertThat(press(search, 'a')).isEmpty();

        assertThat(press(search, 'p')).isEmpty();
        assertThat(search.prompting()).isTrue();
        assertThat(search.promptKeys())
                .hasValueSatisfying(keys -> assertThat(keys).contains("a/n all/no fields"));
        for (int i = 0; i < 4; i++) {
            press(search, KeyCode.DOWN);
        }
        press(search, ' ');
        assertThat(started(press(search, KeyCode.ENTER).orElseThrow())
                        .params()
                        .query()
                        .moreLikeThis())
                .hasValue(like(42, null, true));
    }

    @Test
    void marksTheSourceAmongTheHits() {
        SearchPlay search = search();
        Request.Start start = started(search.moreLikeThis(3).orElseThrow());
        assertThat(start.cancel()).isEmpty();
        assertThat(start.params().query().moreLikeThis()).hasValue(like(3));
        search.searchStarted(start.searchId(), 1);
        search.searchProgress(start.searchId(), results(2, 5, 3));
        assertThat(render(search)).contains("◆ id=doc-3", "◆ marks document 3, the source.");

        long id = started(search.moreLikeThis(4).orElseThrow()).searchId();
        search.searchStarted(id, 2);
        search.searchProgress(
                id,
                new GetSearchResult(
                        500,
                        Optional.of(new SearchResults(
                                "like(doc 4, …)",
                                "MatchNoDocsQuery(\"empty BooleanQuery\")",
                                0,
                                TotalHitsRelation.EQUAL_TO,
                                List.of(),
                                1,
                                Optional.of(List.of())))));
        assertThat(render(search)).contains("No term of the document passed the limits");
    }

    @Test
    void aLineThatIsNoDocumentIdForgetsTheHits() {
        SearchPlay search = searched(2, 2);
        press(search, 'm');
        start(search, press(search, 'm').orElseThrow(), 6);
        // The doc values mode takes "red" as a value too.
        Optional<Request> running = press(search, 'm');
        assertThat(started(running.orElseThrow()).cancel()).containsExactly(6L);
        start(search, running.orElseThrow(), 7);

        // "red" is no KNN target (and there is no vector field here): the doc values search's hits and
        // job go.
        assertThat(press(search, 'm')).hasValue(new Request.Cancel(List.of(7L)));
        assertThat(search.searchJob()).isEmpty();
        assertThat(search.mode()).isEqualTo(Mode.KNN);
        // Nor a document id: nothing comes back.
        assertThat(press(search, 'm')).isEmpty();
        assertThat(render(search)).doesNotContain("Search failed").contains("More like this document");
        assertThat(render(search)).doesNotContain("doc-0");
    }

    @Test
    void standardModeSendsThePointTypes() {
        SearchPlay search = searched(2, 2);

        Request.Start start = started(press(search, 'm').orElseThrow());
        assertThat(start.params().query().standard())
                .hasValue(new StandardQuery(
                        "red",
                        "title",
                        QueryOperator.OR,
                        new ParserOptions(
                                false, 0, 0, true, Optional.empty(), List.of(), Optional.empty(), Optional.empty()),
                        List.of(new PointField("price", PointType.LONG), new PointField("quantity", PointType.INT)),
                        STANDARD));
        search.searchStarted(start.searchId(), 2);
        search.searchProgress(start.searchId(), results(0, 2, 2));
        assertThat(render(search))
                .contains("Standard query · default field title", "Points     price LONG · quantity INT");
    }

    @Test
    void theOptionsPopupSearchesAgainOnceApplied() {
        SearchPlay search = searched(2, 2);

        assertThat(press(search, 'p')).isEmpty();
        assertThat(search.prompting()).isTrue();
        assertThat(render(search)).contains("Classic parser options");
        // Esc cancels: nothing changes, nothing is searched.
        press(search, ' ');
        assertThat(press(search, KeyCode.ESCAPE)).isEmpty();
        assertThat(search.prompting()).isFalse();
        // Enter without a change searches nothing either.
        press(search, 'p');
        assertThat(press(search, KeyCode.ENTER)).isEmpty();

        // Leading wildcards on, phrase slop 2.
        press(search, 'p');
        press(search, ' ');
        press(search, KeyCode.DOWN);
        press(search, '2');
        Request.Start start = started(press(search, KeyCode.ENTER).orElseThrow());
        assertThat(start.cancel()).isEmpty();
        ClassicQuery classic = start.params().query().classic().orElseThrow();
        assertThat(classic.options().allowLeadingWildcard()).isTrue();
        assertThat(classic.options().phraseSlop()).isEqualTo(2);
        assertThat(search.prompting()).isFalse();
        search.searchStarted(start.searchId(), 3);
        search.searchProgress(start.searchId(), results(0, 2, 2));
        assertThat(render(search)).contains("Options    leading wildcards · phrase slop 2");
    }

    @Test
    void theOptionsPopupListsThePointTypesForTheStandardParser() {
        SearchPlay search = searched(2, 2);
        long id = start(search, press(search, 'm').orElseThrow(), 2);
        search.searchProgress(id, results(0, 2, 2));

        press(search, 'p');
        String screen = render(search);
        assertThat(screen).contains("Standard parser options", "price                  LONG");
        assertThat(screen).doesNotContain("Fuzzy max edits");
        // The last row is quantity: INT becomes FLOAT.
        press(search, KeyCode.END);
        press(search, KeyCode.RIGHT);
        assertThat(started(press(search, KeyCode.ENTER).orElseThrow())
                        .params()
                        .query()
                        .standard()
                        .orElseThrow()
                        .points()
                        .get(1))
                .isEqualTo(new PointField("quantity", PointType.FLOAT));
    }

    @Test
    void searchesATopTermUntilItIsEdited() {
        SearchPlay search = search();
        BytesValue binary = new BytesValue("ff00", true);

        assertThat(started(search.termQuery("body", binary).orElseThrow())
                        .params()
                        .query()
                        .term()
                        .orElseThrow()
                        .term())
                .isEqualTo(binary);
        assertThat(render(search)).contains("Term · field body · hex");

        press(search, '/');
        typed(search, "1");
        assertThat(started(press(search, KeyCode.ENTER).orElseThrow())
                        .params()
                        .query()
                        .term()
                        .orElseThrow()
                        .term())
                .isEqualTo(new BytesValue("ff001", false));
        assertThat(search.termQuery("stored", binary)).isEmpty();
    }

    @Test
    void explainsTheSelectedHit() {
        SearchPlay search = searched(2, 2);
        SearchQuery query = classic("red", "title", QueryOperator.OR);

        Optional<Request> request = press(search, 'x');
        assertThat(request).containsInstanceOf(Request.Explain.class);
        Request.Explain explain = (Request.Explain) request.orElseThrow();
        assertThat(explain.params()).isEqualTo(new StartExplainParams(query, bm25(), 0));
        assertThat(explain.cancel()).isEmpty();
        assertThat(search.explainStarted(explain.explainId(), 4)).isEmpty();
        assertThat(search.explainJob().map(job -> job[1])).hasValue(4L);
        assertThat(search.jobs()).containsExactly(4L);
        assertThat(render(search)).contains("Explaining…");
        // Asked for already.
        assertThat(press(search, 'x')).isEmpty();

        search.explainProgress(
                explain.explainId(),
                new GetExplainResult(Optional.of(new Explanation(
                        true,
                        "1.5",
                        "sum of:",
                        List.of(new Explanation(false, "0.0", "no matching term", List.of()))))));
        assertThat(search.explainJob()).isEmpty();
        assertThat(render(search)).contains("Explanation of doc 0", "1.5  sum of:", "  0.0  no matching term");

        // Another hit shows the query until it is explained too.
        press(search, KeyCode.DOWN);
        assertThat(render(search)).contains("x explains the selected hit.");
        Request.Explain next = (Request.Explain) press(search, 'x').orElseThrow();
        assertThat(next.params().docId()).isEqualTo(1);
    }

    @Test
    void explainsADocumentByItsIdThatIsNoHit() {
        SearchPlay search = searched(2, 2);
        SearchQuery query = classic("red", "title", QueryOperator.OR);

        assertThat(press(search, 'y')).isEmpty();
        assertThat(render(search)).contains("Explain doc");
        typed(search, "4x2");
        Optional<Request> request = press(search, KeyCode.ENTER);
        assertThat(request).containsInstanceOf(Request.Explain.class);
        Request.Explain explain = (Request.Explain) request.orElseThrow();
        assertThat(explain.params()).isEqualTo(new StartExplainParams(query, bm25(), 42));
        search.explainStarted(explain.explainId(), 4);
        search.explainProgress(
                explain.explainId(),
                new GetExplainResult(
                        Optional.of(new Explanation(false, "0.0", "no matching term in title", List.of()))));

        assertThat(render(search))
                .contains(
                        "Explanation of doc 42",
                        "Not a hit: it doesn't match the query.",
                        "0.0  no matching term in title");
        // The selection moving shows the hit again.
        press(search, KeyCode.DOWN);
        assertThat(render(search)).doesNotContain("Explanation of doc 42");
    }

    /** Explains document 42, which doesn't match: the request that starts the look for why (ADR 0162). */
    static Request.WhyNotLeaves missed(SearchPlay search) {
        press(search, 'y');
        typed(search, "42");
        Request.Explain explain = (Request.Explain) press(search, KeyCode.ENTER).orElseThrow();
        search.explainStarted(explain.explainId(), 4);
        return (Request.WhyNotLeaves) search.explainProgress(
                        explain.explainId(),
                        new GetExplainResult(Optional.of(new Explanation(false, "0.0", "no matching term", List.of()))))
                .orElseThrow();
    }

    /**
     * Explains document 42 for {@code +title:red +title:lampx}, which doesn't match: it has {@code Red}
     * in title, and no document has {@code lampx}.
     */
    static void whyNot(SearchPlay search) {
        whyNot(search, List.of("lampx"));
    }

    /**
     * Explains document 42 for {@code +title:red} and a {@code +title:<term>} of each of {@code
     * nowhere}, which doesn't match: it has {@code Red} in title, and no document has those terms.
     */
    static void whyNot(SearchPlay search, List<String> nowhere) {
        Request.WhyNotLeaves leaves = missed(search);
        List<QueryLeaf> leafs = new ArrayList<>();
        List<TermDocFreq> docFreqs = new ArrayList<>();
        leafs.add(new QueryLeaf("title", QueryLeafKind.TERM, List.of("red"), "title:red", true));
        docFreqs.add(new TermDocFreq("red", 2));
        for (String term : nowhere) {
            leafs.add(new QueryLeaf("title", QueryLeafKind.TERM, List.of(term), "title:" + term, true));
            docFreqs.add(new TermDocFreq(term, 0));
        }
        List<Request> lookups = search.whyNotLeaves(leaves.explainId(), new GetQueryTermsResult(leafs));
        Request.WhyNotDocFreqs lookup = (Request.WhyNotDocFreqs) lookups.getFirst();
        Request.WhyNotRebuild rebuild = (Request.WhyNotRebuild)
                search.whyNotDocFreqs(lookup.explainId(), lookup.params(), new GetTermDocFreqsResult(docFreqs))
                        .getFirst();
        assertThat(search.whyNotRebuildStarted(rebuild.explainId(), 9)).isEmpty();
        search.whyNotRebuildProgress(
                rebuild.explainId(),
                new GetReconstructResult(
                        1,
                        OptionalLong.of(1),
                        Optional.of(new ReconstructResult(
                                List.of(new ReconstructedField(
                                        "title",
                                        IndexOptions.DOCS_AND_FREQS_AND_POSITIONS,
                                        ReconstructSource.POSTINGS,
                                        List.of(new TermVectorTerm("Red", false, 1, List.of())),
                                        List.of())),
                                1))));
    }

    @Test
    void looksForWhyADocumentDoesntMatch() {
        SearchPlay search = searched(2, 2);

        missed(search);

        assertThat(render(search, 160, 40)).contains("Why not", "Looking for why…");
    }

    @Test
    void showsWhyADocumentDoesntMatchAndJumpsToItsHints() {
        SearchPlay search = searched(2, 2);

        whyNot(search);

        assertThat(render(search, 160, 40))
                .contains(
                        "Not a hit: it doesn't match the query.",
                        "Why not",
                        "› The document has Red in title, not red: they differ in case or accents only.",
                        "• No document has lampx in title: the index may be analyzed otherwise.",
                        "g t shows lampx in title on the terms screen.",
                        "g d shows title of doc 42.",
                        "0.0  no matching term");
        assertThat(search.jumps()).extracting(GoMenu.Target::does).containsExactly("title of doc 42", "lampx in title");
        assertThat(search.jump(Jump.TERMS)).contains(new Search.Input.ShowTerm("title", "lampx"));
        assertThat(search.jump(Jump.DOCUMENT)).contains(new Search.Input.ShowDocumentField(42, "title"));
    }

    @Test
    void stepsThroughTheHintsThatJumpAndGoesWhereTheMarkedOneLeads() {
        SearchPlay search = searched(2, 2);
        whyNot(search, List.of("lampx", "lampy"));
        assertThat(search.keys().text()).contains("[/] hint");

        press(search, ']');
        press(search, ']');

        assertThat(render(search, 160, 40))
                .contains(
                        "• The document has Red in title, not red: they differ in case or accents only.",
                        "• No document has lampx in title: the index may be analyzed otherwise.",
                        "› No document has lampy in title: the index may be analyzed otherwise.",
                        "g t shows lampy in title on the terms screen.",
                        "g d shows title of doc 42.");
        assertThat(search.jump(Jump.TERMS)).contains(new Search.Input.ShowTerm("title", "lampy"));
        // The document's field is the first hint's that leads there.
        assertThat(search.jump(Jump.DOCUMENT)).contains(new Search.Input.ShowDocumentField(42, "title"));
        assertThat(search.jumps()).extracting(GoMenu.Target::does).containsExactly("title of doc 42", "lampy in title");

        // Past the last it stays; back to the first, whose term is the first's that leads there.
        press(search, ']');
        assertThat(search.jump(Jump.TERMS)).contains(new Search.Input.ShowTerm("title", "lampy"));
        press(search, '[');
        press(search, '[');
        press(search, '[');
        assertThat(search.jump(Jump.TERMS)).contains(new Search.Input.ShowTerm("title", "lampx"));
        assertThat(render(search, 160, 40)).contains("› The document has Red");

        // Another explanation starts at its first hint again.
        press(search, ']');
        press(search, ']');
        press(search, KeyCode.DOWN);
        whyNot(search, List.of("lampx", "lampy"));
        assertThat(search.jump(Jump.TERMS)).contains(new Search.Input.ShowTerm("title", "lampx"));
    }

    @Test
    void oneHintThatJumpsHasNothingToStepThrough() {
        SearchPlay search = searched(2, 2);
        whyNot(search, List.of());

        assertThat(search.keys().text()).doesNotContain("[/]");
        assertThat(render(search, 160, 40))
                .contains("• The document has Red in title, not red: they differ in case or accents only.")
                .doesNotContain("› ");
    }

    @Test
    void anEmptyDocumentIdExplainsNothing() {
        SearchPlay search = searched(2, 2);

        press(search, 'y');

        assertThat(press(search, KeyCode.ENTER)).isEmpty();
        assertThat(search.explainJob()).isEmpty();
    }

    @Test
    void showsTheHighlightedPassagesAndViewsAValueWithEveryMatch() {
        SearchPlay search = search();
        press(search, '/');
        typed(search, "red");
        Request.Start start = started(press(search, KeyCode.ENTER).orElseThrow());
        assertThat(search.searchStarted(start.searchId(), 1)).isEmpty();
        Hit hit = new Hit(
                7,
                1.5f,
                List.of(),
                List.of(new HitField(
                        "title",
                        List.of(
                                new StoredValue(StoredType.STRING, "a cup", false),
                                new StoredValue(StoredType.STRING, "the big red lamp shines", false)))),
                List.of(new HitHighlight(
                        "title",
                        OffsetSource.POSTINGS,
                        List.of(new HighlightPassage(
                                1, new Snippet(4, "big red lamp"), List.of(new MatchSpan(8, 11)), 1f)))));
        search.searchProgress(
                start.searchId(),
                new GetSearchResult(
                        500,
                        Optional.of(new SearchResults(
                                "title:red",
                                "title:red",
                                1,
                                TotalHitsRelation.EQUAL_TO,
                                List.of(hit),
                                3,
                                Optional.empty()))));

        assertThat(render(search))
                .contains(
                        "title: …big red lamp…",
                        "Highlights of doc 7 · terms of the field",
                        "title · offsets from the postings",
                        "  [1] …big red lamp…",
                        "v views title[1] with every match marked.");

        Optional<Request> request = press(search, 'v');
        assertThat(request).containsInstanceOf(Request.Highlight.class);
        Request.Highlight highlight = (Request.Highlight) request.orElseThrow();
        assertThat(highlight.params())
                .isEqualTo(new StartHighlightParams(
                        start.params().query(),
                        7,
                        Optional.of("title"),
                        start.params().highlight().orElseThrow()));
        assertThat(search.highlightStarted(highlight.highlightId(), 9)).isEmpty();
        assertThat(search.jobs()).containsExactly(9L);
        assertThat(search.running()).isTrue();
        assertThat(render(search)).contains("finding the matches…", "Finding every match in title[1]…");

        // Asked for again: the first one's reply is dropped, and its job cancelled.
        Request.Highlight again = (Request.Highlight) press(search, 'v').orElseThrow();
        assertThat(again.cancel()).containsExactly(9L);
        List<MatchSpan> spans = List.of(new MatchSpan(8, 11), new MatchSpan(30, 33));
        GetHighlightResult found = new GetHighlightResult(Optional.of(new DocumentHighlight(List.of(new FieldMatches(
                "title",
                OffsetSource.POSTINGS,
                List.of(new ValueHighlight(0, 1, List.of(new MatchSpan(0, 3))), new ValueHighlight(1, 2, spans)),
                false)))));
        assertThat(search.highlightProgress(highlight.highlightId(), found)).isEmpty();
        assertThat(search.highlightStarted(highlight.highlightId(), 9)).hasValue(9L);

        assertThat(search.highlightStarted(again.highlightId(), 10)).isEmpty();
        assertThat(search.highlightProgress(again.highlightId(), found))
                .contains(new Request.View(7, "title", 1, spans, 2));
        assertThat(search.highlightJob()).isEmpty();
        assertThat(search.running()).isFalse();
        // The documents screen marks the matches of a hit it opens with the same query and options.
        assertThat(search.matchesQuery())
                .hasValue(new DocumentsModel.MatchQuery(
                        start.params().query(), start.params().highlight().orElseThrow()));
    }

    @Test
    void vDoesNothingForAHitWithoutPassages() {
        SearchPlay search = searched(1, 1);
        // The hits of searched() have no passages, so v has nothing to view.
        assertThat(press(search, 'v')).isEmpty();
    }

    @Test
    void hCyclesTheHighlightingAndSearchesAgain() {
        SearchPlay search = searched(2, 2);
        SearchQuery query = classic("red", "title", QueryOperator.OR);

        Request.Start any = started(press(search, 'H').orElseThrow());
        assertThat(any.params().highlight())
                .hasValue(
                        new HighlightOptions(SearchModel.HIGHLIGHT_PASSAGES, false, new AnalysisSettings().analyzer()));
        assertThat(render(search)).contains("count to 1000 · highlight any field's terms");
        Request.Start off = started(press(search, 'H').orElseThrow());
        assertThat(off.params().highlight()).isEmpty();
        assertThat(search.matchesQuery()).isEmpty();
        assertThat(render(search)).contains("count to 1000 · no highlights");
        // Back to the query's fields; the searches before never started a job.
        assertSearch(press(search, 'H').orElseThrow(), query, 0, SearchModel.SEARCH_PAGE, List.of());
    }

    /** {@code S} reverses the first sort level and searches again (ADR 0120). */
    @Test
    void capitalSReversesTheFirstSortLevel() {
        SearchPlay search = searched(2, 2);

        // Without a sort, the score with the worst hits first.
        Request.Start worst = started(press(search, 'S').orElseThrow());
        assertThat(worst.params().sort())
                .containsExactly(new SortKey(Optional.empty(), Optional.of(new ScoreSort(true)), Optional.empty()));
        // Again: the best first.
        Request.Start best = started(press(search, 'S').orElseThrow());
        assertThat(best.params().sort())
                .containsExactly(new SortKey(Optional.empty(), Optional.of(new ScoreSort(false)), Optional.empty()));

        // A field's level flips its direction.
        press(search, 's');
        for (KeyCode code : List.of(KeyCode.DOWN, KeyCode.DOWN, KeyCode.DOWN, KeyCode.RIGHT, KeyCode.RIGHT)) {
            press(search, code);
        }
        Request.Start price = started(press(search, KeyCode.ENTER).orElseThrow());
        assertThat(price.params().sort().getFirst().field())
                .hasValueSatisfying(field -> assertThat(field.reverse()).isFalse());
        Request.Start reversed = started(press(search, 'S').orElseThrow());
        assertThat(reversed.params().sort().getFirst().field())
                .hasValue(new FieldSort("price", SortType.LONG, true, SortSelector.MIN, SortMissing.DEFAULT));
    }

    @Test
    void theSortPopupSearchesAgainAndTheHitsShowTheirSortValues() {
        SearchPlay search = searched(2, 2);

        assertThat(press(search, 's')).isEmpty();
        assertThat(search.prompting()).isTrue();
        assertThat(render(search)).contains("Similarity and sort");
        // Similarity, k1, b, then "Sort by": past the score and the document id to price, read as LONG.
        for (KeyCode code :
                List.of(KeyCode.DOWN, KeyCode.DOWN, KeyCode.DOWN, KeyCode.RIGHT, KeyCode.RIGHT, KeyCode.RIGHT)) {
            assertThat(press(search, code)).isEmpty();
        }
        Request.Start start = started(press(search, KeyCode.ENTER).orElseThrow());
        assertThat(start.params().sort())
                .containsExactly(new SortKey(
                        Optional.of(
                                new FieldSort("price", SortType.LONG, false, SortSelector.MIN, SortMissing.DEFAULT)),
                        Optional.empty(),
                        Optional.empty()));
        assertThat(start.params().similarity()).isEqualTo(bm25());
        search.searchStarted(start.searchId(), 2);
        List<Hit> hits =
                new ArrayList<>(results(0, 2, 2).results().orElseThrow().hits());
        hits.set(
                0,
                new Hit(
                        0,
                        1.5f,
                        List.of(new SortValue(Optional.of("4621819117588971520"), Optional.empty())),
                        hits.get(0).fields(),
                        List.of()));
        hits.set(
                1,
                new Hit(
                        1,
                        1.5f,
                        List.of(new SortValue(Optional.empty(), Optional.empty())),
                        hits.get(1).fields(),
                        List.of()));
        search.searchProgress(
                start.searchId(),
                new GetSearchResult(
                        500,
                        Optional.of(new SearchResults(
                                "title:red", "title:red", 2, TotalHitsRelation.EQUAL_TO, hits, 3, Optional.empty()))));

        assertThat(render(search)).contains("sorted by price ↑", "Sorted by", "4621819117588971520", "–");
        // The direction in the title has the theme's sort marker colour (ADR 0130).
        assertThat(TestScreens.stylesOf(TestScreens.buffer(frame -> search.render(frame, frame.area()), 100, 24), "↑"))
                .extracting(style -> style.fg())
                .contains(io.github.mfuerstenau.leia.tui.theme.Palette.current()
                        .sortMarker()
                        .fg());
    }

    @Test
    void theSimilarityGoesToTheSearchAndItsExplanations() {
        SearchPlay search = searched(2, 2);

        press(search, 's');
        press(search, ' ');
        Request.Start start = started(press(search, KeyCode.ENTER).orElseThrow());
        Similarity classic = new Similarity(Optional.empty(), Optional.of(new ClassicSimilarity()), Optional.empty());
        assertThat(start.params().similarity()).isEqualTo(classic);
        assertThat(start.params().sort()).isEmpty();
        search.searchStarted(start.searchId(), 2);
        search.searchProgress(start.searchId(), results(0, 2, 2));
        assertThat(render(search)).contains("Similarity classic TF-IDF");
        assertThat(((Request.Explain) press(search, 'x').orElseThrow()).params().similarity())
                .isEqualTo(classic);
        // Esc in the popup changes nothing.
        press(search, 's');
        press(search, ' ');
        assertThat(press(search, KeyCode.ESCAPE)).isEmpty();
        assertThat(search.prompting()).isFalse();
    }

    @Test
    void theFieldsPopupChoosesTheStoredFieldsPerHit() {
        SearchPlay search = searched(2, 2);

        assertThat(press(search, 'l')).isEmpty();
        assertThat(render(search)).contains("Stored fields per hit");
        press(search, 'n');
        press(search, ' ');
        Request.Start start = started(press(search, KeyCode.ENTER).orElseThrow());
        assertThat(start.params().fields()).hasValue(List.of("id"));
        search.searchStarted(start.searchId(), 2);
        search.searchProgress(start.searchId(), results(0, 2, 2));
        assertThat(render(search)).contains("Fields     id");

        // The next page asks for the same fields.
        search = searched(PAGE, 150);
        press(search, 'l');
        press(search, ' ');
        long id = start(search, press(search, KeyCode.ENTER).orElseThrow(), 2);
        search.searchProgress(id, results(0, PAGE, 150));
        StartSearchParams next =
                started(press(search, KeyCode.END).orElseThrow()).params();
        assertThat(next.offset()).isEqualTo(PAGE);
        assertThat(next.fields().orElseThrow()).hasSize(6);
    }

    @Test
    void browsesTheDocumentsThatMatchFromTheSelectedHit() {
        SearchPlay search = searched(3, 3);
        press(search, KeyCode.DOWN);

        assertThat(press(search, 'b'))
                .hasValue(new Request.Filter(
                        new StartFilterParams(
                                Optional.of(classic("red", "title", QueryOperator.OR)),
                                Optional.empty(),
                                Optional.empty(),
                                false),
                        "red",
                        1));
        Request.Filter withDeleted = (Request.Filter) press(search, 'B').orElseThrow();
        assertThat(withDeleted.params().includeDeleted()).isTrue();

        // Without a query, there is nothing to browse.
        assertThat(press(search(), 'b')).isEmpty();
    }

    @Test
    void browsesTheDocumentsWithAValueThatTheRegexFinds() {
        SearchPlay search = search();
        regex(search, "re[d]");
        Request.StoredScan scan = (Request.StoredScan) press(search, 'i').orElseThrow();
        search.storedScanStarted(scan.scanId(), 6);
        search.storedScanProgress(scan.scanId(), scanPoll(List.of(scanHit(3, "body"), scanHit(8, "title")), true));
        press(search, KeyCode.DOWN);

        assertThat(press(search, 'B'))
                .hasValue(new Request.Filter(
                        new StartFilterParams(
                                Optional.empty(),
                                Optional.of(new FilterPattern("re[d]", true, Optional.empty())),
                                Optional.empty(),
                                true),
                        "/re[d]/i",
                        8));
    }

    @Test
    void stepsThroughTheHitsAndIntoTheNextPage() {
        SearchPlay search = searched(PAGE, 150);

        assertThat(search.step(false)).isEmpty();
        assertThat(search.step(true)).hasValue(new Request.Document(1));
        for (int docId = 2; docId < PAGE; docId++) {
            assertThat(search.step(true)).hasValue(new Request.Document(docId));
        }
        // Past the last hit: the next page first, then its first hit.
        long id = assertSearch(
                        search.step(true).orElseThrow(),
                        classic("red", "title", QueryOperator.OR),
                        PAGE,
                        PAGE,
                        List.of())
                .searchId();
        assertThat(search.step(true)).isEmpty();
        search.searchStarted(id, 2);
        assertThat(search.searchProgress(id, results(100, 150, 150))).hasValue(new Request.Document(100));
        assertThat(search.step(false)).hasValue(new Request.Document(99));
        assertThat(render(search)).contains("150 hits");
    }

    @Test
    void cancellingTurnsAMissingFirstPageIntoAnError() {
        SearchPlay search = search();
        press(search, '/');
        typed(search, "red");
        start(search, press(search, KeyCode.ENTER).orElseThrow(), 1);
        assertThat(search.jobs()).containsExactly(1L);

        assertThat(search.cancel()).containsExactly(1L);

        assertThat(search.jobs()).isEmpty();
        assertThat(render(search)).contains("Cancelled.");
    }

    @Test
    void marksCutValuesAndApproximateCounts() {
        SearchPlay search = search();
        press(search, '/');
        typed(search, "red");
        long id = started(press(search, KeyCode.ENTER).orElseThrow()).searchId();
        Hit hit = new Hit(
                0,
                1.5f,
                List.of(),
                List.of(
                        new HitField("id", List.of(new StoredValue(StoredType.STRING, "doc-0", false))),
                        new HitField(
                                "key",
                                List.of(new StoredValue(
                                        StoredType.BINARY, "ff00", true, OptionalLong.of(300), OptionalLong.of(600))))),
                List.of());

        search.searchProgress(
                id,
                new GetSearchResult(
                        500,
                        Optional.of(new SearchResults(
                                "title:red",
                                "title:red",
                                1000,
                                TotalHitsRelation.GREATER_THAN_OR_EQUAL_TO,
                                List.of(hit),
                                3,
                                Optional.empty()))));

        assertThat(render(search)).contains("at least 1,000 hits", "id=doc-0  key=0xff00…");
    }

    @Test
    void moreHitsFollowAFullPageWithinTheWindow() {
        TotalHitsRelation equal = TotalHitsRelation.EQUAL_TO;
        TotalHitsRelation atLeast = TotalHitsRelation.GREATER_THAN_OR_EQUAL_TO;
        assertThat(SearchModel.moreHits(true, 100, 150, equal)).isTrue();
        assertThat(SearchModel.moreHits(true, 100, 100, equal)).isFalse();
        assertThat(SearchModel.moreHits(false, 50, 150, equal)).isFalse();
        assertThat(SearchModel.moreHits(true, 1000, 1000, atLeast)).isTrue();
        assertThat(SearchModel.moreHits(true, StartSearchParams.MAX_WINDOW, 20_000, atLeast))
                .isFalse();
    }

    @Test
    void anIndexWithoutPostingsHasNothingToSearch() {
        SearchPlay search = new SearchPlay(List.of(field("stored", IndexOptions.NONE)), 1);

        assertThat(press(search, '/')).isEmpty();
        assertThat(search.prompting()).isFalse();
        assertThat(render(search)).contains("nothing to search");
    }

    // What the asynchronous replies add (ADR 0034 §10).

    @Test
    void aLateReplyOfAReplacedSearchIsDroppedAndItsJobCancelled() {
        SearchPlay search = search();
        press(search, '/');
        typed(search, "red");
        long first = started(press(search, KeyCode.ENTER).orElseThrow()).searchId();
        // A changed setting replaces the search before its job has started.
        long second = started(press(search, 't').orElseThrow()).searchId();

        assertThat(search.searchStarted(first, 3)).hasValue(3);
        assertThat(search.searchStarted(second, 4)).isEmpty();
        search.searchProgress(first, results(0, 1, 1));
        assertThat(render(search)).doesNotContain("doc-0");
        search.searchFailed(first, "late");
        assertThat(render(search)).doesNotContain("late");
        search.searchProgress(second, results(0, 2, 2));
        assertThat(render(search)).contains("2 hits");
    }

    @Test
    void escBeforeTheJobStartedCancelsItOnceItStarts() {
        SearchPlay search = search();
        press(search, '/');
        typed(search, "red");
        long id = started(press(search, KeyCode.ENTER).orElseThrow()).searchId();
        assertThat(search.running()).isTrue();

        assertThat(search.cancel()).isEmpty();

        assertThat(search.running()).isFalse();
        assertThat(search.searchStarted(id, 9)).hasValue(9);
        assertThat(render(search)).contains("Cancelled.");
    }

    @Test
    void aReopenedSearchKeepsTheLineAndRunsNothing() {
        SearchPlay search = searched(2, 2);
        SearchPlay reopened = search.reopened(fields(), 500, true);

        assertThat(reopened.running()).isFalse();
        assertThat(reopened.inputText()).isEqualTo("red");
        assertThat(render(reopened)).doesNotContain("doc-0");
        reopened.handleKey(key('/'));
        assertThat(started(reopened.handleKey(key(KeyCode.ENTER)).orElseThrow())
                        .params()
                        .query())
                .isEqualTo(classic("red", "title", QueryOperator.OR));
    }

    /** {@code title:red} in a sum, scoring {@code value} in {@code doc}, with a detail below. */
    static Explanation redIn(int doc, String value) {
        return new Explanation(
                true,
                value,
                "sum of:",
                List.of(new Explanation(
                        true,
                        value,
                        "weight(title:red in " + doc + ") [BM25Similarity], result of:",
                        List.of(new Explanation(
                                true, value, "score(freq=1.0), computed as boost * idf * tf from:", List.of())))));
    }

    /** Explains the selected hit, which answers {@code explanation}. */
    static void explained(SearchPlay search, Explanation explanation) {
        Request.Explain explain = (Request.Explain) press(search, 'x').orElseThrow();
        search.explainStarted(explain.explainId(), 4);
        search.explainProgress(explain.explainId(), new GetExplainResult(Optional.of(explanation)));
    }

    @Test
    void pinsAnExplanationAndComparesItWithTheNextSideBySide() {
        SearchPlay search = searched(2, 2);
        assertThat(TestScreens.allKeys(search.keys())).doesNotContain("P pin");
        explained(search, redIn(0, "1.5"));
        assertThat(TestScreens.allKeys(search.keys())).contains("P pin");

        assertThat(press(search, 'P')).isEmpty();

        assertThat(TestScreens.allKeys(search.keys())).contains("P unpin");
        assertThat(render(search, 140, 40))
                .contains(
                        "Explanation of doc 0 · pinned", "x on another hit compares it with this one.", "1.5  sum of:");
        press(search, KeyCode.DOWN);
        explained(search, redIn(1, "0.5"));
        assertThat(TestScreens.allKeys(search.keys())).contains("P pin");
        String screen = render(search, 140, 40);
        assertThat(screen)
                .contains("Explanation of doc 1 · pinned 0", "doc 0: 1.5 · doc 1: 0.5 · Δ +1", "Clause", "title:red");
        // Both trees on one line each, the pinned one at the left.
        assertThat(screen.lines().filter(line -> line.contains("1.5  sum of:") && line.contains("0.5  sum of:")))
                .hasSize(1);
        assertThat(screen.lines().filter(line -> line.contains("title:red") && line.contains("+1")))
                .hasSize(1);
    }

    @Test
    void aNarrowPanelStacksTheTwoTreesWithTheirHeadings() {
        SearchPlay search = searched(2, 2);
        explained(search, redIn(0, "1.5"));
        press(search, 'P');
        press(search, KeyCode.DOWN);
        explained(search, new Explanation(false, "0.0", "no matching term", List.of()));

        String screen = render(search, 80, 60);

        assertThat(screen).contains("Pinned: doc 0", "Shown: doc 1", "doc 0: 1.5 · doc 1: 0.0 · Δ +1.5");
        assertThat(screen.lines().filter(line -> line.contains("1.5  sum of:") && line.contains("0.0  no matching")))
                .isEmpty();
        // title:red matches only in the pinned document.
        assertThat(screen.lines().filter(line -> line.contains("title:red") && line.contains("–")))
                .hasSize(1);
    }
}
