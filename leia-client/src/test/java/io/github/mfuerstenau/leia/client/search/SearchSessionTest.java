package io.github.mfuerstenau.leia.client.search;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.assertj.core.api.Assertions.tuple;

import io.github.mfuerstenau.leia.client.query.AnalysisSettings;
import io.github.mfuerstenau.leia.client.query.AnalyzerSettings;
import io.github.mfuerstenau.leia.client.session.ManualScheduler;
import io.github.mfuerstenau.leia.client.session.RecordingSink;
import io.github.mfuerstenau.leia.client.session.ScriptedBackend;
import io.github.mfuerstenau.leia.protocol.ErrorCode;
import io.github.mfuerstenau.leia.protocol.Methods;
import io.github.mfuerstenau.leia.protocol.RpcException;
import io.github.mfuerstenau.leia.protocol.app.i18n.Message;
import io.github.mfuerstenau.leia.protocol.app.search.SearchClauseComparison;
import io.github.mfuerstenau.leia.protocol.app.search.SearchComparison;
import io.github.mfuerstenau.leia.protocol.app.search.SearchHandOff;
import io.github.mfuerstenau.leia.protocol.app.search.SearchHandOffKind;
import io.github.mfuerstenau.leia.protocol.app.search.SearchHighlights;
import io.github.mfuerstenau.leia.protocol.app.search.SearchHint;
import io.github.mfuerstenau.leia.protocol.app.search.SearchHintJump;
import io.github.mfuerstenau.leia.protocol.app.search.SearchHintKind;
import io.github.mfuerstenau.leia.protocol.app.search.SearchHitList;
import io.github.mfuerstenau.leia.protocol.app.search.SearchLike;
import io.github.mfuerstenau.leia.protocol.app.search.SearchList;
import io.github.mfuerstenau.leia.protocol.app.search.SearchMode;
import io.github.mfuerstenau.leia.protocol.app.search.SearchParser;
import io.github.mfuerstenau.leia.protocol.app.search.SearchPoint;
import io.github.mfuerstenau.leia.protocol.app.search.SearchScoring;
import io.github.mfuerstenau.leia.protocol.app.search.SearchSimilarityKind;
import io.github.mfuerstenau.leia.protocol.app.search.SearchSortLevel;
import io.github.mfuerstenau.leia.protocol.app.search.SearchSortTarget;
import io.github.mfuerstenau.leia.protocol.app.search.SearchView;
import io.github.mfuerstenau.leia.protocol.app.search.SearchWhyNot;
import io.github.mfuerstenau.leia.protocol.app.session.ListColumn;
import io.github.mfuerstenau.leia.protocol.app.session.ListSort;
import io.github.mfuerstenau.leia.protocol.document.BytesValue;
import io.github.mfuerstenau.leia.protocol.document.GetReconstructResult;
import io.github.mfuerstenau.leia.protocol.document.ReconstructResult;
import io.github.mfuerstenau.leia.protocol.document.ReconstructSource;
import io.github.mfuerstenau.leia.protocol.document.ReconstructedField;
import io.github.mfuerstenau.leia.protocol.document.StartReconstructParams;
import io.github.mfuerstenau.leia.protocol.document.StoredType;
import io.github.mfuerstenau.leia.protocol.document.StoredValue;
import io.github.mfuerstenau.leia.protocol.document.TermVectorTerm;
import io.github.mfuerstenau.leia.protocol.index.DocValuesType;
import io.github.mfuerstenau.leia.protocol.index.Feature;
import io.github.mfuerstenau.leia.protocol.index.GetIndexStatsResult;
import io.github.mfuerstenau.leia.protocol.index.IndexCommitStats;
import io.github.mfuerstenau.leia.protocol.index.IndexField;
import io.github.mfuerstenau.leia.protocol.index.IndexOptions;
import io.github.mfuerstenau.leia.protocol.index.ReaderSegment;
import io.github.mfuerstenau.leia.protocol.index.TermStats;
import io.github.mfuerstenau.leia.protocol.index.VectorEncoding;
import io.github.mfuerstenau.leia.protocol.index.VectorSimilarity;
import io.github.mfuerstenau.leia.protocol.job.JobParams;
import io.github.mfuerstenau.leia.protocol.job.JobStarted;
import io.github.mfuerstenau.leia.protocol.knn.GetKnnRecallResult;
import io.github.mfuerstenau.leia.protocol.knn.KnnRecallMiss;
import io.github.mfuerstenau.leia.protocol.knn.KnnRecallResult;
import io.github.mfuerstenau.leia.protocol.knn.KnnRecallTarget;
import io.github.mfuerstenau.leia.protocol.knn.StartKnnRecallParams;
import io.github.mfuerstenau.leia.protocol.search.DocValuesNumber;
import io.github.mfuerstenau.leia.protocol.search.DocumentHighlight;
import io.github.mfuerstenau.leia.protocol.search.Explanation;
import io.github.mfuerstenau.leia.protocol.search.FieldMatches;
import io.github.mfuerstenau.leia.protocol.search.GetExplainResult;
import io.github.mfuerstenau.leia.protocol.search.GetHighlightResult;
import io.github.mfuerstenau.leia.protocol.search.GetQueryTermsParams;
import io.github.mfuerstenau.leia.protocol.search.GetQueryTermsResult;
import io.github.mfuerstenau.leia.protocol.search.GetSearchResult;
import io.github.mfuerstenau.leia.protocol.search.GetStoredScanParams;
import io.github.mfuerstenau.leia.protocol.search.GetStoredScanResult;
import io.github.mfuerstenau.leia.protocol.search.HighlightPassage;
import io.github.mfuerstenau.leia.protocol.search.Hit;
import io.github.mfuerstenau.leia.protocol.search.HitField;
import io.github.mfuerstenau.leia.protocol.search.HitHighlight;
import io.github.mfuerstenau.leia.protocol.search.MatchSpan;
import io.github.mfuerstenau.leia.protocol.search.OffsetSource;
import io.github.mfuerstenau.leia.protocol.search.ParserOptions;
import io.github.mfuerstenau.leia.protocol.search.PointType;
import io.github.mfuerstenau.leia.protocol.search.QueryLeaf;
import io.github.mfuerstenau.leia.protocol.search.QueryLeafKind;
import io.github.mfuerstenau.leia.protocol.search.QueryOperator;
import io.github.mfuerstenau.leia.protocol.search.SearchResults;
import io.github.mfuerstenau.leia.protocol.search.Snippet;
import io.github.mfuerstenau.leia.protocol.search.SortMissing;
import io.github.mfuerstenau.leia.protocol.search.SortSelector;
import io.github.mfuerstenau.leia.protocol.search.SortType;
import io.github.mfuerstenau.leia.protocol.search.StartExplainParams;
import io.github.mfuerstenau.leia.protocol.search.StartSearchParams;
import io.github.mfuerstenau.leia.protocol.search.StartStoredScanParams;
import io.github.mfuerstenau.leia.protocol.search.StoredScanHit;
import io.github.mfuerstenau.leia.protocol.search.StoredScanResult;
import io.github.mfuerstenau.leia.protocol.search.TotalHitsRelation;
import io.github.mfuerstenau.leia.protocol.search.ValueHighlight;
import io.github.mfuerstenau.leia.protocol.terms.GetTermDocFreqsParams;
import io.github.mfuerstenau.leia.protocol.terms.GetTermDocFreqsResult;
import io.github.mfuerstenau.leia.protocol.terms.TermDocFreq;
import java.util.ArrayList;
import java.util.EnumSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.OptionalDouble;
import java.util.OptionalInt;
import java.util.OptionalLong;
import java.util.Set;
import java.util.stream.IntStream;
import java.util.stream.Stream;
import org.junit.jupiter.api.Test;

/**
 * The search screen's session (ADR 0140, ADR 0143): it performs the model's searches, explanations,
 * highlights, scans and recall checks on the server, answers each operation with the view, notifies
 * the changes its replies and polls made, and hands documents, values and filters to the documents
 * screen through the view.
 */
class SearchSessionTest {

    private static IndexField schema(
            String name, int number, IndexOptions options, DocValuesType docValues, int points, int dimension) {
        return new IndexField(
                name,
                number,
                options,
                options != IndexOptions.NONE,
                false,
                false,
                docValues,
                points > 0 ? 1 : 0,
                points,
                dimension,
                dimension > 0 ? Optional.of(VectorEncoding.FLOAT32) : Optional.empty(),
                dimension > 0 ? Optional.of(VectorSimilarity.COSINE) : Optional.empty(),
                options != IndexOptions.NONE ? Optional.of(new TermStats(1, 1, 1)) : Optional.empty());
    }

    /**
     * {@code id} indexed, {@code body} with positions, {@code rank} with doc values to sort by, {@code
     * price} an int point, {@code vec} a vector.
     */
    private static final List<IndexField> FIELDS = List.of(
            schema("id", 0, IndexOptions.DOCS, DocValuesType.NONE, 0, 0),
            schema("body", 1, IndexOptions.DOCS_AND_FREQS_AND_POSITIONS, DocValuesType.NONE, 0, 0),
            schema("rank", 2, IndexOptions.NONE, DocValuesType.SORTED_NUMERIC, 0, 0),
            schema("price", 3, IndexOptions.NONE, DocValuesType.NONE, 4, 0),
            schema("vec", 4, IndexOptions.NONE, DocValuesType.NONE, 0, 3));

    private static GetIndexStatsResult stats(List<IndexField> fields, int maxDoc) {
        return new GetIndexStatsResult(
                "/idx",
                "fs",
                1,
                maxDoc,
                maxDoc,
                List.of(new IndexCommitStats(
                        "/idx",
                        0,
                        "segments_1",
                        1,
                        1,
                        1,
                        maxDoc,
                        maxDoc,
                        10,
                        "10.2.0",
                        Optional.empty(),
                        Map.of(),
                        List.of(new ReaderSegment("_0", 0, maxDoc, maxDoc)))),
                fields);
    }

    private static final GetIndexStatsResult STATS = stats(FIELDS, 500);

    private final ScriptedBackend server = new ScriptedBackend();
    private final RecordingSink sink = new RecordingSink();
    private final ManualScheduler scheduler = new ManualScheduler();

    private SearchSession session(Set<Feature> features, int window) {
        return new SearchSession(7, server, Runnable::run, scheduler, sink, STATS, features, window);
    }

    private SearchSession session() {
        return session(Feature.all(), 100);
    }

    private static StoredValue string(String value) {
        return new StoredValue(StoredType.STRING, value, false);
    }

    /** A hit of document {@code docId}, with {@code body} stored and one passage of it highlighted. */
    private static Hit hit(int docId) {
        return new Hit(
                docId,
                1f,
                List.of(),
                List.of(new HitField("body", List.of(string("red blue")))),
                List.of(new HitHighlight(
                        "body",
                        OffsetSource.POSTINGS,
                        List.of(new HighlightPassage(
                                0, new Snippet(0, "red blue"), List.of(new MatchSpan(0, 3)), 1f)))));
    }

    /** A page of the hits of documents {@code from} to before {@code to}, of {@code total} in all. */
    private static GetSearchResult page(int from, int to, long total) {
        return new GetSearchResult(
                500,
                Optional.of(new SearchResults(
                        "body:red",
                        "body:red",
                        total,
                        TotalHitsRelation.EQUAL_TO,
                        IntStream.range(from, to)
                                .mapToObj(SearchSessionTest::hit)
                                .toList(),
                        3,
                        Optional.empty())));
    }

    /** Starts the search's job as {@code jobId}, polls it once and answers the poll with {@code page}. */
    private void runSearch(long jobId, GetSearchResult page) {
        server.last(Methods.START_SEARCH).complete(new JobStarted(jobId));
        scheduler.advance(10);
        ScriptedBackend.Call poll = server.last(Methods.GET_SEARCH);
        assertThat(poll.params()).isEqualTo(new JobParams(jobId));
        poll.complete(page);
    }

    /** A session that shows the hits of {@code red}, a page of {@code to} hits of {@code total}, taken. */
    private SearchSession searched(SearchSession session, int to, long total) {
        session.submit("red", "", null);
        runSearch(5, page(0, to, total));
        session.view();
        sink.clear();
        server.clear();
        return session;
    }

    private static SearchHitList hits(SearchView view) {
        return view.submitted().orElseThrow().hits().orElseThrow();
    }

    private static ErrorCode code(Throwable e) {
        return ((RpcException) e).code();
    }

    @Test
    void itsStartAnswersTheFirstViewAndCallsNothing() {
        SearchView view = session().start();

        assertThat(view.session()).isEqualTo(7);
        assertThat(view.mode()).isEqualTo(SearchMode.CLASSIC);
        assertThat(view.field()).hasValue("body");
        assertThat(view.fields()).containsExactly("id", "body");
        assertThat(view.docValuesFields()).extracting(IndexField::name).containsExactly("rank");
        assertThat(view.vectorFields()).extracting(IndexField::name).containsExactly("vec");
        assertThat(view.modes()).contains(SearchMode.REGEX, SearchMode.KNN);
        assertThat(view.k()).isEqualTo(SearchModel.DEFAULT_K);
        assertThat(view.submitted()).isEmpty();
        assertThat(view.handOff()).isEmpty();
        assertThat(view.busy()).isFalse();
        assertThat(server.calls()).isEmpty();
        assertThat(sink.changes()).isEmpty();
    }

    @Test
    void theWindowIsChecked() {
        assertThatThrownBy(() -> SearchSession.checkWindow(0))
                .satisfies(e -> assertThat(code(e)).isEqualTo(ErrorCode.INVALID_PARAMS));
        assertThatThrownBy(() -> SearchSession.checkWindow(1001)).isInstanceOf(RpcException.class);
    }

    @Test
    void aSubmitStartsASearchWhosePageIsNotifiedOnceUntilTheViewIsTaken() {
        SearchSession session = session();
        session.start();

        SearchView submitted = session.submit("red", "", null);

        assertThat(submitted.line()).isEqualTo("red");
        assertThat(submitted.busy()).isTrue();
        assertThat(submitted.submitted())
                .hasValueSatisfying(s -> assertThat(s.hits()).isEmpty());
        StartSearchParams params =
                (StartSearchParams) server.last(Methods.START_SEARCH).params();
        assertThat(params.query().classic())
                .hasValueSatisfying(q -> assertThat(q.expression()).isEqualTo("red"));
        assertThat(params.offset()).isZero();

        server.last(Methods.START_SEARCH).complete(new JobStarted(5));
        scheduler.advance(10);
        server.last(Methods.GET_SEARCH).complete(new GetSearchResult(200, Optional.empty()));
        assertThat(sink.changes()).hasSize(1);
        scheduler.advance(10);
        server.last(Methods.GET_SEARCH).complete(page(0, 3, 3));
        assertThat(sink.changes()).hasSize(1);

        SearchView view = session.view();
        assertThat(view.busy()).isFalse();
        assertThat(view.running()).isEmpty();
        SearchHitList list = hits(view);
        assertThat(list.size()).isEqualTo(3);
        assertThat(list.selected()).hasValue(0);
        assertThat(list.more()).isFalse();
        assertThat(list.total().fallback()).isEqualTo("3 hits");
        assertThat(view.document()).hasValue(0);
        assertThat(view.matches()).isPresent();
    }

    @Test
    void theHitsComeAsAWindowAroundTheSelection() {
        SearchSession session = searched(session(Feature.all(), 2), 10, 10);
        long list = hits(session.view()).list();

        SearchHitList window = hits(session.selectRow(SearchList.HITS, 5));

        assertThat(window.offset()).isEqualTo(3);
        assertThat(window.hits()).extracting(Hit::docId).containsExactly(3, 4, 5, 6, 7);
        assertThat(window.selected()).hasValue(5);
        assertThat(window.size()).isEqualTo(10);
        assertThat(window.list()).isEqualTo(list);
        assertThat(hits(session.selectRow(SearchList.HITS, 99)).selected()).hasValue(9);
        assertThat(server.calls()).isEmpty();
    }

    @Test
    void theNextPageIsFetchedAtTheLastRowAndKeepsTheList() {
        SearchSession session = searched(session(), 100, 250);
        long list = hits(session.view()).list();

        SearchView selected = session.selectRow(SearchList.HITS, 99);

        assertThat(selected.running())
                .hasValueSatisfying(r -> assertThat(r.more()).isTrue());
        StartSearchParams next =
                (StartSearchParams) server.last(Methods.START_SEARCH).params();
        assertThat(next.offset()).isEqualTo(100);
        runSearch(6, page(100, 200, 250));
        SearchHitList more = hits(session.view());
        assertThat(more.size()).isEqualTo(200);
        assertThat(more.list()).isEqualTo(list);
        assertThat(more.selected()).hasValue(99);
    }

    @Test
    void anOrderLoadsTheHitsWholeThenSortsThemWithTheirRanks() throws RpcException {
        SearchSession session = searched(session(Feature.all(), 2), 100, 150);
        session.selectRow(SearchList.HITS, 3);

        SearchView view = session.order(SearchList.HITS, ListColumn.RANK, true);
        assertThat(hits(view).sort())
                .hasValueSatisfying(sort -> assertThat(sort.sorting()).isPresent());
        assertThat(((StartSearchParams) server.last(Methods.START_SEARCH).params()).offset())
                .isEqualTo(100);

        runSearch(6, page(100, 150, 150));
        SearchHitList sorted = hits(session.view());
        assertThat(sorted.sort()).hasValue(new ListSort(ListColumn.RANK, true));
        assertThat(sorted.size()).isEqualTo(150);
        // Hit 3 is at position 146 now: the window around it, with each hit's rank in the search.
        assertThat(sorted.selected()).hasValue(146);
        assertThat(sorted.hits()).extracting(Hit::docId).containsExactly(5, 4, 3, 2, 1);
        assertThat(sorted.ranks()).containsExactly(6, 5, 4, 3, 2);

        // A row the frontend selects is a position of the order shown.
        assertThat(hits(session.selectRow(SearchList.HITS, 0)).hits())
                .extracting(Hit::docId)
                .contains(149);
        assertThat(session.view().document()).hasValue(149);
    }

    @Test
    void theRecallChecksRowsSortInTheFrontend() {
        SearchSession session = searched(session(), 10, 10);

        assertThatThrownBy(() -> session.order(SearchList.RECALL, ListColumn.DOC, false))
                .isInstanceOf(RpcException.class);
        assertThatThrownBy(() -> session.order(SearchList.HITS, ListColumn.TERM, false))
                .isInstanceOf(RpcException.class);
    }

    @Test
    void aScrollMovesTheHitsWindowWithoutTheSelection() {
        SearchSession session = searched(session(Feature.all(), 2), 10, 10);

        SearchView scrolled = session.scroll(SearchList.HITS, 8);

        assertThat(hits(scrolled).offset()).isEqualTo(6);
        assertThat(hits(scrolled).hits()).extracting(Hit::docId).containsExactly(6, 7, 8, 9);
        assertThat(hits(scrolled).selected()).hasValue(0);
        assertThat(scrolled.document()).hasValue(0);
        assertThat(hits(session.scroll(SearchList.HITS, 99)).offset()).isEqualTo(7);
        assertThat(hits(session.scroll(SearchList.HITS, -5)).offset()).isZero();
        assertThat(server.calls()).isEmpty();

        session.scroll(SearchList.HITS, 8);
        assertThat(hits(session.selectRow(SearchList.HITS, 3)).offset()).isEqualTo(1);
    }

    @Test
    void aScrollToTheLastHitFetchesTheNextPageAndKeepsTheSelection() {
        SearchSession session = searched(session(), 100, 250);

        SearchView scrolled = session.scroll(SearchList.HITS, 99);

        assertThat(scrolled.running())
                .hasValueSatisfying(r -> assertThat(r.more()).isTrue());
        assertThat(((StartSearchParams) server.last(Methods.START_SEARCH).params()).offset())
                .isEqualTo(100);
        runSearch(6, page(100, 200, 250));
        SearchHitList more = hits(session.view());
        assertThat(more.size()).isEqualTo(200);
        assertThat(more.selected()).hasValue(0);
    }

    @Test
    void aScrollMovesTheScanWindowAndTheRecallRowsComeWhole() throws RpcException {
        SearchSession session = session(Feature.all(), 1);
        session.start();
        session.setMode(SearchMode.REGEX);
        session.submit("re.", "", null);
        server.last(Methods.START_STORED_SCAN).complete(new JobStarted(11));
        scheduler.advance(10);
        List<StoredScanHit> found = new ArrayList<>();
        for (int doc = 0; doc < 4; doc++) {
            found.add(new StoredScanHit(
                    doc, false, "body", 0, 8, 1, List.of(new MatchSpan(0, 3)), new Snippet(0, "red blue")));
        }
        server.last(Methods.GET_STORED_SCAN)
                .complete(new GetStoredScanResult(
                        500, 4, 4, found, Optional.of(new StoredScanResult(500, 4, 4, false, 0, List.of(), 7))));
        session.view();
        server.clear();
        sink.clear();

        var scan = session.scroll(SearchList.SCAN, 3).scan().orElseThrow();

        assertThat(scan.offset()).isEqualTo(2);
        assertThat(scan.selected()).hasValue(0);
        assertThat(session.scroll(SearchList.RECALL, 3).recall()).isEmpty();
        assertThat(server.calls()).isEmpty();
    }

    @Test
    void aSearchReplacedBeforeItStartsIsCancelledOnceItDoes() {
        SearchSession session = session();
        session.start();
        session.submit("red", "", null);
        ScriptedBackend.Call first = server.last(Methods.START_SEARCH);

        session.submit("blue", "", null);
        first.complete(new JobStarted(5));

        assertThat(server.last(Methods.CANCEL_JOB).params()).isEqualTo(new JobParams(5));
        server.last(Methods.START_SEARCH).complete(new JobStarted(6));
        scheduler.advance(10);
        assertThat(server.calls(Methods.GET_SEARCH))
                .extracting(ScriptedBackend.Call::params)
                .containsExactly(new JobParams(6));
    }

    @Test
    void anExplanationRunsAsAJobAndShowsForTheSelectedHit() {
        SearchSession session = searched(session(), 3, 3);
        session.selectRow(SearchList.HITS, 1);

        SearchView explaining = session.explain();

        assertThat(explaining.explain()).hasValueSatisfying(e -> {
            assertThat(e.docId()).isEqualTo(1);
            assertThat(e.explanation()).isEmpty();
            assertThat(e.error()).isEmpty();
        });
        assertThat(((StartExplainParams) server.last(Methods.START_EXPLAIN).params()).docId())
                .isEqualTo(1);
        server.last(Methods.START_EXPLAIN).complete(new JobStarted(8));
        scheduler.advance(10);
        Explanation explanation = new Explanation(true, "1.0", "weight(body:red)", List.of());
        server.last(Methods.GET_EXPLAIN).complete(new GetExplainResult(Optional.of(explanation)));
        assertThat(session.view().explain().orElseThrow().explanation()).hasValue(explanation);
        assertThat(session.selectRow(SearchList.HITS, 2).explain()).isEmpty();
    }

    @Test
    void aDocumentThatIsNoHitIsExplainedForTheSearchShown() throws RpcException {
        SearchSession session = searched(session(), 3, 3);
        session.selectRow(SearchList.HITS, 1);

        SearchView explaining = session.explainDocument(400);

        assertThat(explaining.explain()).hasValueSatisfying(e -> {
            assertThat(e.docId()).isEqualTo(400);
            assertThat(e.asked()).isTrue();
            assertThat(e.rank()).isEmpty();
        });
        assertThat(((StartExplainParams) server.last(Methods.START_EXPLAIN).params()).docId())
                .isEqualTo(400);
        server.last(Methods.START_EXPLAIN).complete(new JobStarted(8));
        scheduler.advance(10);
        Explanation none = new Explanation(false, "0.0", "no matching term", List.of());
        server.last(Methods.GET_EXPLAIN).complete(new GetExplainResult(Optional.of(none)));
        assertThat(session.view().explain().orElseThrow().explanation()).hasValue(none);
        assertThat(session.explainDocument(2).explain().orElseThrow().rank()).hasValue(3);
        assertThat(session.selectRow(SearchList.HITS, 2).explain()).isEmpty();
        assertThatThrownBy(() -> session.explainDocument(500))
                .satisfies(e -> assertThat(code(e)).isEqualTo(ErrorCode.INVALID_PARAMS));
    }

    @Test
    void openHandsTheSelectedDocumentOverWithANewSerialEachTime() throws RpcException {
        SearchSession session = searched(session(), 3, 3);
        session.selectRow(SearchList.HITS, 2);

        SearchHandOff first = session.open().handOff().orElseThrow();
        SearchHandOff second = session.open().handOff().orElseThrow();

        assertThat(first.kind()).isEqualTo(SearchHandOffKind.DOCUMENT);
        assertThat(first.docId()).isEqualTo(2);
        assertThat(first.matches()).isPresent();
        assertThat(second.serial()).isGreaterThan(first.serial());
        assertThat(server.calls()).isEmpty();
    }

    @Test
    void viewFindsTheMatchesFirstAndThenHandsTheValueOver() {
        SearchSession session = searched(session(), 3, 3);

        SearchView finding = session.viewHit();

        assertThat(finding.highlighting()).hasValueSatisfying(h -> {
            assertThat(h.field()).isEqualTo("body");
            assertThat(h.error()).isEmpty();
        });
        assertThat(finding.handOff()).isEmpty();
        server.last(Methods.START_HIGHLIGHT).complete(new JobStarted(9));
        scheduler.advance(10);
        server.last(Methods.GET_HIGHLIGHT)
                .complete(new GetHighlightResult(Optional.of(new DocumentHighlight(List.of(new FieldMatches(
                        "body",
                        OffsetSource.POSTINGS,
                        List.of(new ValueHighlight(0, 2, List.of(new MatchSpan(0, 3), new MatchSpan(9, 12)))),
                        false))))));

        assertThat(sink.changes()).hasSize(1);
        SearchView view = session.view();
        assertThat(view.highlighting()).isEmpty();
        SearchHandOff handOff = view.handOff().orElseThrow();
        assertThat(handOff.kind()).isEqualTo(SearchHandOffKind.VIEW);
        assertThat(handOff.docId()).isZero();
        assertThat(handOff.field()).hasValue("body");
        assertThat(handOff.matchCount()).hasValue(2);
        assertThat(handOff.spans()).hasSize(2);
    }

    @Test
    void aStepPastTheLastHitHandsOverTheFirstOfTheNextPage() {
        SearchSession session = searched(session(), 100, 250);
        session.selectRow(SearchList.HITS, 98);
        SearchHandOff last = session.step(true).handOff().orElseThrow();
        assertThat(last.docId()).isEqualTo(99);
        assertThat(server.calls()).isEmpty();

        SearchView stepped = session.step(true);

        assertThat(stepped.handOff()).hasValue(last);
        assertThat(((StartSearchParams) server.last(Methods.START_SEARCH).params()).offset())
                .isEqualTo(100);
        runSearch(6, page(100, 200, 250));
        SearchHandOff next = session.view().handOff().orElseThrow();
        assertThat(next.kind()).isEqualTo(SearchHandOffKind.DOCUMENT);
        assertThat(next.docId()).isEqualTo(100);
        assertThat(next.serial()).isGreaterThan(last.serial());
        assertThat(session.step(false).handOff().orElseThrow().docId()).isEqualTo(99);
    }

    @Test
    void theRegexScanRunsAsAJobAndItsHitsComeAsAWindow() throws RpcException {
        SearchSession session = session(Feature.all(), 1);
        session.start();
        session.setMode(SearchMode.REGEX);

        SearchView scanning = session.submit("re.", "", null);

        assertThat(scanning.scan())
                .hasValueSatisfying(scan -> assertThat(scan.running()).isTrue());
        assertThat(((StartStoredScanParams)
                                server.last(Methods.START_STORED_SCAN).params())
                        .pattern())
                .isEqualTo("re.");
        server.last(Methods.START_STORED_SCAN).complete(new JobStarted(11));
        scheduler.advance(10);
        ScriptedBackend.Call poll = server.last(Methods.GET_STORED_SCAN);
        assertThat(poll.params()).isEqualTo(new GetStoredScanParams(11, 0));
        List<StoredScanHit> found = new ArrayList<>();
        for (int doc = 0; doc < 4; doc++) {
            found.add(new StoredScanHit(
                    doc, false, "body", 0, 8, 1, List.of(new MatchSpan(0, 3)), new Snippet(0, "red blue")));
        }
        poll.complete(new GetStoredScanResult(
                500, 4, 4, found, Optional.of(new StoredScanResult(500, 4, 4, false, 0, List.of(), 7))));

        SearchView view = session.selectRow(SearchList.SCAN, 2);
        var scan = view.scan().orElseThrow();
        assertThat(scan.running()).isFalse();
        assertThat(scan.size()).isEqualTo(4);
        assertThat(scan.offset()).isEqualTo(1);
        assertThat(scan.hits()).extracting(StoredScanHit::docId).containsExactly(1, 2, 3);
        assertThat(view.document()).hasValue(2);
        SearchHandOff value = session.viewHit().handOff().orElseThrow();
        assertThat(value.kind()).isEqualTo(SearchHandOffKind.VIEW);
        assertThat(value.docId()).isEqualTo(2);
    }

    @Test
    void theRecallCheckBelongsToTheKnnMode() throws RpcException {
        SearchSession session = session();
        session.start();
        assertThatThrownBy(session::checkRecall)
                .satisfies(e -> assertThat(code(e)).isEqualTo(ErrorCode.NOT_SUPPORTED));
        session.setMode(SearchMode.KNN);

        SearchView checking = session.checkRecall();

        assertThat(checking.recall())
                .hasValueSatisfying(recall -> assertThat(recall.running()).isTrue());
        StartKnnRecallParams params =
                (StartKnnRecallParams) server.last(Methods.START_KNN_RECALL).params();
        assertThat(params.sample()).hasValue(SearchModel.RECALL_SAMPLE);
        server.last(Methods.START_KNN_RECALL).complete(new JobStarted(12));
        scheduler.advance(10);
        server.last(Methods.GET_KNN_RECALL)
                .complete(new GetKnnRecallResult(
                        100,
                        Optional.of(new KnnRecallResult(
                                "vec",
                                10,
                                100,
                                0.9,
                                0.5,
                                80,
                                OptionalDouble.empty(),
                                OptionalDouble.empty(),
                                List.of(
                                        new KnnRecallTarget(
                                                OptionalInt.of(3), 0.5, List.of(new KnnRecallMiss(1, 4, 0.9f))),
                                        new KnnRecallTarget(OptionalInt.of(8), 0.6, List.of()))))));
        SearchView view = session.selectRow(SearchList.RECALL, 1);
        assertThat(view.recall()).hasValueSatisfying(recall -> {
            assertThat(recall.running()).isFalse();
            assertThat(recall.rows()).isEqualTo(2);
            assertThat(recall.selected()).isEqualTo(1);
        });

        // Enter on a sampled target searches for its nearest.
        SearchView nearest = session.open();
        assertThat(nearest.line()).isEqualTo("8");
        assertThat(nearest.recall()).isEmpty();
        assertThat(server.last(Methods.START_SEARCH)).isNotNull();
    }

    @Test
    void cancelStopsWhatRuns() {
        SearchSession session = session();
        session.start();
        session.submit("red", "", null);
        server.last(Methods.START_SEARCH).complete(new JobStarted(5));

        SearchView cancelled = session.cancel();

        assertThat(cancelled.busy()).isFalse();
        assertThat(cancelled.submitted().orElseThrow().error()).isPresent();
        assertThat(server.last(Methods.CANCEL_JOB).params()).isEqualTo(new JobParams(5));
    }

    @Test
    void theOptionsSearchAgainOnlyIfOneChanged() {
        SearchSession session = searched(session(), 3, 3);
        SearchView view = session.view();

        session.setOptions(
                view.operator(),
                view.exactCount(),
                view.highlights(),
                view.caseInsensitive(),
                view.includeDeleted(),
                view.knnExact(),
                view.number(),
                view.hex());
        assertThat(server.calls()).isEmpty();

        SearchView and = session.setOptions(
                QueryOperator.AND,
                true,
                SearchHighlights.OFF,
                view.caseInsensitive(),
                view.includeDeleted(),
                view.knnExact(),
                DocValuesNumber.DOUBLE,
                view.hex());

        assertThat(and.operator()).isEqualTo(QueryOperator.AND);
        assertThat(and.exactCount()).isTrue();
        assertThat(and.highlights()).isEqualTo(SearchHighlights.OFF);
        StartSearchParams params =
                (StartSearchParams) server.last(Methods.START_SEARCH).params();
        assertThat(params.exactTotalHits()).isTrue();
        assertThat(params.highlight()).isEmpty();
    }

    @Test
    void withoutHighlightsTheHitsStayWithoutThem() {
        SearchSession session = session(EnumSet.complementOf(EnumSet.of(Feature.HIGHLIGHT)), 100);
        SearchView view = session.start();

        assertThat(view.highlights()).isEqualTo(SearchHighlights.OFF);
        assertThat(session.setOptions(
                                view.operator(),
                                view.exactCount(),
                                SearchHighlights.QUERY_FIELDS,
                                false,
                                false,
                                false,
                                DocValuesNumber.LONG,
                                false)
                        .highlights())
                .isEqualTo(SearchHighlights.OFF);
    }

    @Test
    void theSettingsAreRecordsAndAChangedOneSearchesAgain() throws RpcException {
        SearchSession session = searched(session(), 3, 3);
        var settings = session.view().settings();
        assertThat(settings.sortable()).singleElement().satisfies(s -> {
            assertThat(s.field()).isEqualTo("rank");
            assertThat(s.selectors()).containsExactly(SortSelector.MIN, SortSelector.MAX);
        });
        assertThat(settings.parser().points()).containsExactly(new SearchPoint("price", 4, PointType.INT));
        assertThat(settings.likeFields()).containsExactly("id", "body");
        assertThat(settings.like().fields()).containsExactly("body");
        assertThat(settings.hitFields()).containsExactly("id", "body", "rank", "price", "vec");

        SearchScoring byRank = new SearchScoring(
                SearchSimilarityKind.BM25,
                120,
                75,
                List.of(new SearchSortLevel(
                        SearchSortTarget.FIELD, "rank", SortType.LONG, true, SortSelector.MAX, SortMissing.DEFAULT)));
        SearchView sorted = session.setScoring(byRank);

        assertThat(sorted.settings().scoring()).isEqualTo(byRank);
        assertThat(sorted.settings().sortText()).extracting(Message::fallback).containsExactly("rank MAX ↓");
        assertThat(((StartSearchParams) server.last(Methods.START_SEARCH).params()).sort())
                .singleElement()
                .satisfies(key -> assertThat(key.field()).isPresent());
        server.clear();
        session.setScoring(byRank);
        assertThat(server.calls()).isEmpty();

        SearchScoring byNothing = new SearchScoring(
                SearchSimilarityKind.BM25,
                120,
                75,
                List.of(new SearchSortLevel(
                        SearchSortTarget.FIELD, "body", SortType.LONG, false, SortSelector.MIN, SortMissing.DEFAULT)));
        assertThatThrownBy(() -> session.setScoring(byNothing))
                .satisfies(e -> assertThat(code(e)).isEqualTo(ErrorCode.FIELD_NOT_FOUND));
        SearchSortLevel score = new SearchSortLevel(
                SearchSortTarget.SCORE, (String) null, SortType.LONG, false, SortSelector.MIN, SortMissing.DEFAULT);
        assertThatThrownBy(() -> session.setScoring(
                        new SearchScoring(SearchSimilarityKind.BM25, 120, 75, List.of(score, score, score))))
                .satisfies(e -> assertThat(code(e)).isEqualTo(ErrorCode.INVALID_PARAMS));

        SearchParser parser = settings.parser();
        SearchParser slop = new SearchParser(
                new ParserOptions(false, 2, 0, true, Optional.empty(), List.of(), Optional.empty(), Optional.empty()),
                parser.fuzzyMaxEdits(),
                false,
                false,
                parser.points());
        assertThat(session.setParser(slop).settings().parserChanged())
                .extracting(Message::fallback)
                .contains("phrase slop 2");
        assertThatThrownBy(() -> session.setParser(
                        new SearchParser(parser.options(), parser.fuzzyMaxEdits(), false, false, List.of())))
                .satisfies(e -> assertThat(code(e)).isEqualTo(ErrorCode.INVALID_PARAMS));

        SearchLike like = settings.like();
        assertThatThrownBy(() -> session.setLike(new SearchLike(
                        List.of("rank"),
                        like.minTermFreq(),
                        like.minDocFreq(),
                        like.maxDocFreq(),
                        like.maxQueryTerms(),
                        like.boost(),
                        like.minWordLen(),
                        like.maxWordLen(),
                        like.stopWords())))
                .satisfies(e -> assertThat(code(e)).isEqualTo(ErrorCode.FIELD_NOT_FOUND));

        SearchView fewer = session.setHitFields(List.of("id"));
        assertThat(fewer.settings().shownHitFields()).containsExactly("id");
        assertThat(((StartSearchParams) server.last(Methods.START_SEARCH).params()).fields())
                .hasValue(List.of("id"));
        assertThatThrownBy(() -> session.setHitFields(List.of("nope")))
                .satisfies(e -> assertThat(code(e)).isEqualTo(ErrorCode.FIELD_NOT_FOUND));
    }

    @Test
    void reverseSortWithoutLevelsSortsByTheWorstScoreFirst() throws RpcException {
        SearchSession session = searched(session(), 3, 3);

        SearchView reversed = session.reverseSort();

        assertThat(reversed.settings().scoring().levels()).singleElement().satisfies(level -> {
            assertThat(level.target()).isEqualTo(SearchSortTarget.SCORE);
            assertThat(level.reverse()).isTrue();
        });
        assertThat(server.last(Methods.START_SEARCH)).isNotNull();
    }

    /** The analysis with {@code EnglishAnalyzer} as the default analyzer. */
    private static AnalysisSettings english() {
        AnalyzerSettings english = new AnalyzerSettings();
        english.setKind(AnalyzerSettings.Kind.PRESET);
        return new AnalysisSettings().withAnalyzer(null, english);
    }

    @Test
    void theAnalyzerIsTheClientsAndTheStoredFieldsComeFromTheFrontend() {
        SearchSession session = session().analyzing(english());
        SearchView first = session.start();
        assertThat(first.settings().analyzer().stream().map(Message::fallback)).containsExactly("EnglishAnalyzer");

        session.analysisChanged(new AnalysisSettings());
        assertThat(sink.changes()).hasSize(1);
        assertThat(session.view().settings().analyzer()).isEmpty();
        assertThat(session.view().version()).isGreaterThan(first.version());

        SearchView stored = session.setStoredFields(List.of("id", "body"));
        assertThat(stored.settings().hitFields()).containsExactly("id", "body");
        assertThat(server.calls()).isEmpty();
    }

    @Test
    void anAnalysisChangeKeepsTheHitsAndRunsNothing() {
        SearchSession session = searched(session(), 3, 3);

        session.analysisChanged(english());

        SearchView view = session.view();
        assertThat(hits(view).hits()).hasSize(3);
        assertThat(view.settings().analyzer().stream().map(Message::fallback)).containsExactly("EnglishAnalyzer");
        assertThat(server.calls()).isEmpty();
    }

    @Test
    void theModeAndTheFieldAreChecked() throws RpcException {
        SearchSession session = session(EnumSet.complementOf(EnumSet.of(Feature.KNN_VECTORS)), 100);
        session.start();

        assertThat(session.view().modes()).doesNotContain(SearchMode.KNN);
        assertThatThrownBy(() -> session.setMode(SearchMode.KNN))
                .satisfies(e -> assertThat(code(e)).isEqualTo(ErrorCode.NOT_SUPPORTED));
        assertThat(session.setField("id").field()).hasValue("id");
        assertThatThrownBy(() -> session.setField("rank"))
                .satisfies(e -> assertThat(code(e)).isEqualTo(ErrorCode.FIELD_NOT_FOUND));
        assertThat(session.setMode(SearchMode.DOC_VALUES).docValuesField()).hasValue("rank");
        assertThat(session.setField("rank").docValuesField()).hasValue("rank");
        assertThat(session.view().numberField()).isTrue();
    }

    @Test
    void otherScreensSearchThroughTheSession() throws RpcException {
        SearchSession session = session();
        session.start();

        SearchView term = session.searchTerm("id", new BytesValue("a1", false));
        assertThat(term.mode()).isEqualTo(SearchMode.TERM);
        assertThat(term.field()).hasValue("id");
        assertThat(term.line()).isEqualTo("a1");
        assertThat(((StartSearchParams) server.last(Methods.START_SEARCH).params())
                        .query()
                        .term())
                .isPresent();
        assertThatThrownBy(() -> session.searchTerm("rank", new BytesValue("1", false)))
                .satisfies(e -> assertThat(code(e)).isEqualTo(ErrorCode.FIELD_NOT_FOUND));

        assertThat(session.searchLike(4).mode()).isEqualTo(SearchMode.LIKE);
        assertThatThrownBy(() -> session.searchLike(500))
                .satisfies(e -> assertThat(code(e)).isEqualTo(ErrorCode.INVALID_PARAMS));

        SearchView values = session.searchDocValues("rank", DocValuesNumber.LONG, false, List.of("7", "9"));
        assertThat(values.mode()).isEqualTo(SearchMode.DOC_VALUES);
        assertThat(values.line()).isEqualTo("7 9");
        assertThatThrownBy(() -> session.searchDocValues("body", DocValuesNumber.LONG, false, List.of("7")))
                .satisfies(e -> assertThat(code(e)).isEqualTo(ErrorCode.FIELD_NOT_FOUND));

        SearchView nearest = session.searchNearest("vec", 3);
        assertThat(nearest.mode()).isEqualTo(SearchMode.KNN);
        assertThat(nearest.vectorField()).hasValue("vec");
        assertThatThrownBy(() -> session.searchNearest("body", 3))
                .satisfies(e -> assertThat(code(e)).isEqualTo(ErrorCode.FIELD_NOT_FOUND));
    }

    @Test
    void aFilterIsHandedOverWithTheSelectedHitToStartAt() {
        SearchSession session = searched(session(), 3, 3);
        session.selectRow(SearchList.HITS, 2);

        SearchHandOff filter = session.filter(true).handOff().orElseThrow();

        assertThat(filter.kind()).isEqualTo(SearchHandOffKind.FILTER);
        assertThat(filter.docId()).isEqualTo(2);
        assertThat(filter.label()).hasValue("red");
        assertThat(filter.filter())
                .hasValueSatisfying(
                        params -> assertThat(params.includeDeleted()).isTrue());
    }

    @Test
    void aRestoredMarkShowsItsSearchAgainAndStopsTheNewerOne() {
        SearchSession session = searched(session(), 3, 3);
        session.selectRow(SearchList.HITS, 2);
        session.mark(1);
        session.submit("blue", "", null);
        server.last(Methods.START_SEARCH).complete(new JobStarted(6));

        SearchView restored = session.restore(1);

        assertThat(restored.line()).isEqualTo("red");
        assertThat(hits(restored).selected()).hasValue(2);
        assertThat(restored.busy()).isFalse();
        assertThat(server.last(Methods.CANCEL_JOB).params()).isEqualTo(new JobParams(6));
        server.clear();
        assertThat(session.restore(99).line()).isEqualTo("red");
        assertThat(server.calls()).isEmpty();
    }

    @Test
    void aReopenKeepsTheLineDropsTheHitsAndTheMarksAndIsNotified() {
        SearchSession session = searched(session(), 3, 3);
        session.mark(1);

        session.reopened(stats(FIELDS, 600), Feature.all());

        assertThat(sink.changes()).hasSize(1);
        SearchView view = session.view();
        assertThat(view.maxDoc()).isEqualTo(600);
        assertThat(view.line()).isEqualTo("red");
        assertThat(view.submitted()).isEmpty();
        server.clear();
        session.submit("blue", "", null);
        server.last(Methods.START_SEARCH).complete(new JobStarted(6));
        assertThat(session.restore(1).line()).isEqualTo("blue");
    }

    @Test
    void closeStopsTheJobsQuietlyAndAnEndIsNotified() {
        SearchSession session = session();
        session.start();
        session.submit("red", "", null);
        server.last(Methods.START_SEARCH).complete(new JobStarted(5));
        sink.clear();

        session.close();

        assertThat(server.last(Methods.CANCEL_JOB).params()).isEqualTo(new JobParams(5));
        assertThat(sink.changes()).isEmpty();
        session.ended();
        assertThat(sink.changes())
                .singleElement()
                .satisfies(change -> assertThat(change.closed()).isTrue());
    }

    /** A sum over the one clause {@code body:red}, which scores {@code value} in {@code doc}. */
    private static Explanation red(int doc, String value) {
        return new Explanation(
                true,
                value,
                "sum of:",
                List.of(new Explanation(
                        true, value, "weight(body:red in " + doc + ") [BM25Similarity], result of:", List.of())));
    }

    /** Selects hit {@code row}, explains it as job {@code jobId} and answers {@code explanation}. */
    private void explained(SearchSession session, int row, long jobId, Explanation explanation) {
        session.selectRow(SearchList.HITS, row);
        session.explain();
        server.last(Methods.START_EXPLAIN).complete(new JobStarted(jobId));
        scheduler.advance(10);
        server.last(Methods.GET_EXPLAIN).complete(new GetExplainResult(Optional.of(explanation)));
    }

    @Test
    void aPinnedExplanationIsComparedWithTheOneShownByClause() {
        SearchSession session = searched(session(), 3, 3);
        assertThat(session.pinExplain().pinned()).isEmpty();
        explained(session, 0, 8, red(0, "1.0"));

        SearchView pinned = session.pinExplain();

        assertThat(pinned.pinned().orElseThrow().docId()).isZero();
        assertThat(pinned.comparison()).isEmpty();
        explained(session, 1, 9, red(1, "0.25"));
        SearchView compared = session.view();
        assertThat(compared.pinned().orElseThrow().docId()).isZero();
        SearchComparison comparison = compared.comparison().orElseThrow();
        assertThat(comparison.pinnedDoc()).isZero();
        assertThat(comparison.shownDoc()).isEqualTo(1);
        assertThat(comparison.pinnedScore()).isEqualTo("1.0");
        assertThat(comparison.shownScore()).isEqualTo("0.25");
        assertThat(comparison.difference()).isEqualTo("+0.75");
        assertThat(comparison.clauses())
                .containsExactly(
                        new SearchClauseComparison("body:red", Optional.of("1.0"), Optional.of("0.25"), "+0.75"));

        // The shown one pinned in its place, then pinned again: unpinned.
        assertThat(session.pinExplain().pinned().orElseThrow().docId()).isEqualTo(1);
        assertThat(session.pinExplain().pinned()).isEmpty();
        session.pinExplain();
        assertThat(session.unpinExplain().pinned()).isEmpty();
        assertThat(server.calls(Methods.START_EXPLAIN)).hasSize(2);
    }

    @Test
    void aRunningExplanationCantBePinned() {
        SearchSession session = searched(session(), 3, 3);
        session.selectRow(SearchList.HITS, 0);
        session.explain();

        assertThat(session.pinExplain().pinned()).isEmpty();
    }

    @Test
    void thePinGoesWithAnotherSearchAndAReopenAndComesBackWithItsMark() {
        SearchSession session = searched(session(), 3, 3);
        explained(session, 0, 8, red(0, "1.0"));
        session.pinExplain();
        session.mark(1);

        session.submit("blue", "", null);

        assertThat(session.view().pinned()).isEmpty();
        server.last(Methods.START_SEARCH).complete(new JobStarted(6));
        assertThat(session.restore(1).pinned().orElseThrow().docId()).isZero();
        session.reopened(stats(FIELDS, 600), Feature.all());
        assertThat(session.view().pinned()).isEmpty();
    }

    /** Explains document {@code docId} as job {@code jobId}, which doesn't match. */
    private SearchSession missed(SearchSession session, int docId, long jobId) throws RpcException {
        session.explainDocument(docId);
        server.last(Methods.START_EXPLAIN).complete(new JobStarted(jobId));
        scheduler.advance(10);
        server.last(Methods.GET_EXPLAIN)
                .complete(new GetExplainResult(
                        Optional.of(new Explanation(false, "0.0", "no matching term", List.of()))));
        return session;
    }

    private static final QueryLeaf LAMP = new QueryLeaf("body", QueryLeafKind.TERM, List.of("lamp"), "body:lamp", true);

    /** The rebuild of {@code field} with {@code terms}. */
    private static GetReconstructResult rebuilt(String field, String... terms) {
        return new GetReconstructResult(
                terms.length,
                OptionalLong.of(terms.length),
                Optional.of(new ReconstructResult(
                        List.of(new ReconstructedField(
                                field,
                                IndexOptions.DOCS_AND_FREQS_AND_POSITIONS,
                                ReconstructSource.POSTINGS,
                                Stream.of(terms)
                                        .map(term -> new TermVectorTerm(term, false, 1, List.of()))
                                        .toList(),
                                List.of())),
                        1)));
    }

    private static SearchWhyNot whyNot(SearchView view) {
        return view.explain().orElseThrow().whyNot().orElseThrow();
    }

    @Test
    void aMissLooksForWhyThroughTheQuerysTermsTheirDocumentsAndTheDocumentsTerms() throws RpcException {
        SearchSession session = missed(searched(session(), 3, 3), 400, 8);

        assertThat(whyNot(session.view()).running()).isTrue();
        GetQueryTermsParams asked =
                (GetQueryTermsParams) server.last(Methods.GET_QUERY_TERMS).params();
        assertThat(asked.query().classic().orElseThrow().expression()).isEqualTo("red");
        server.last(Methods.GET_QUERY_TERMS).complete(new GetQueryTermsResult(List.of(LAMP)));
        assertThat(server.last(Methods.GET_TERM_DOC_FREQS).params())
                .isEqualTo(new GetTermDocFreqsParams("body", List.of("lamp")));
        server.last(Methods.GET_TERM_DOC_FREQS)
                .complete(new GetTermDocFreqsResult(List.of(new TermDocFreq("lamp", 4))));
        assertThat(server.last(Methods.START_RECONSTRUCT).params())
                .isEqualTo(new StartReconstructParams(400, Optional.of(List.of("body"))));
        server.last(Methods.START_RECONSTRUCT).complete(new JobStarted(11));
        assertThat(session.view().busy()).isTrue();
        scheduler.advance(10);
        assertThat(server.last(Methods.GET_RECONSTRUCT).params()).isEqualTo(new JobParams(11));
        server.last(Methods.GET_RECONSTRUCT).complete(rebuilt("body", "Lamp", "table"));

        SearchWhyNot done = whyNot(session.view());
        assertThat(done.running()).isFalse();
        assertThat(done.error()).isEmpty();
        assertThat(done.hints()).singleElement().satisfies(hint -> {
            assertThat(hint.kind()).isEqualTo(SearchHintKind.TERM_LIKE);
            assertThat(hint.field()).hasValue("body");
            assertThat(hint.term()).hasValue("lamp");
            assertThat(hint.jump()).isEqualTo(SearchHintJump.DOCUMENT_FIELD);
        });
        assertThat(session.view().busy()).isFalse();
    }

    @Test
    void aMatchAndAQueryWithoutTermsLookForNothing() {
        SearchSession session = searched(session(), 3, 3);
        explained(session, 0, 8, red(0, "1.0"));

        assertThat(session.view().explain().orElseThrow().whyNot()).isEmpty();
        assertThat(server.calls(Methods.GET_QUERY_TERMS)).isEmpty();
    }

    @Test
    void aTermInNoDocumentHasItsFieldRebuiltForTheTermsLikeIt() throws RpcException {
        SearchSession session = missed(searched(session(), 3, 3), 400, 8);
        server.last(Methods.GET_QUERY_TERMS).complete(new GetQueryTermsResult(List.of(LAMP)));
        server.last(Methods.GET_TERM_DOC_FREQS)
                .complete(new GetTermDocFreqsResult(List.of(new TermDocFreq("lamp", 0))));
        assertThat(server.last(Methods.START_RECONSTRUCT).params())
                .isEqualTo(new StartReconstructParams(400, Optional.of(List.of("body"))));
        server.last(Methods.START_RECONSTRUCT).complete(new JobStarted(11));
        scheduler.advance(10);
        server.last(Methods.GET_RECONSTRUCT).complete(rebuilt("body", "Lamp", "table"));

        assertThat(whyNot(session.view()).hints())
                .extracting(SearchHint::kind, SearchHint::jump)
                .containsExactly(
                        tuple(SearchHintKind.TERM_NOWHERE, SearchHintJump.TERM),
                        tuple(SearchHintKind.TERM_LIKE, SearchHintJump.DOCUMENT_FIELD));
    }

    @Test
    void aRebuildTooLargeIsCancelledAndItsFieldsNotChecked() throws RpcException {
        SearchSession session = missed(searched(session(), 3, 3), 400, 8);
        server.last(Methods.GET_QUERY_TERMS).complete(new GetQueryTermsResult(List.of(LAMP)));
        server.last(Methods.GET_TERM_DOC_FREQS)
                .complete(new GetTermDocFreqsResult(List.of(new TermDocFreq("lamp", 4))));
        server.last(Methods.START_RECONSTRUCT).complete(new JobStarted(11));
        scheduler.advance(10);

        server.last(Methods.GET_RECONSTRUCT)
                .complete(new GetReconstructResult(0, OptionalLong.of(WhyNot.MAX_REBUILD_TERMS + 1), Optional.empty()));

        assertThat(server.last(Methods.CANCEL_JOB).params()).isEqualTo(new JobParams(11));
        SearchWhyNot done = whyNot(session.view());
        assertThat(done.running()).isFalse();
        assertThat(done.total()).hasValue(WhyNot.MAX_REBUILD_TERMS + 1);
        assertThat(done.hints()).extracting(SearchHint::kind).containsExactly(SearchHintKind.NOT_CHECKED);
    }

    @Test
    void aRuntimeWithoutRebuildsLeavesTheFieldsNotChecked() throws RpcException {
        Set<Feature> features = EnumSet.allOf(Feature.class);
        features.remove(Feature.RECONSTRUCT);
        SearchSession session = missed(searched(session(features, 100), 3, 3), 400, 8);
        server.last(Methods.GET_QUERY_TERMS).complete(new GetQueryTermsResult(List.of(LAMP)));
        server.last(Methods.GET_TERM_DOC_FREQS)
                .complete(new GetTermDocFreqsResult(List.of(new TermDocFreq("lamp", 4))));

        assertThat(server.calls(Methods.START_RECONSTRUCT)).isEmpty();
        assertThat(whyNot(session.view()).hints())
                .extracting(SearchHint::kind)
                .containsExactly(SearchHintKind.NOT_CHECKED);
    }

    @Test
    void anotherExplanationStopsTheLookAndItsRebuild() throws RpcException {
        SearchSession session = missed(searched(session(), 3, 3), 400, 8);
        server.last(Methods.GET_QUERY_TERMS).complete(new GetQueryTermsResult(List.of(LAMP)));
        server.last(Methods.GET_TERM_DOC_FREQS)
                .complete(new GetTermDocFreqsResult(List.of(new TermDocFreq("lamp", 4))));
        server.last(Methods.START_RECONSTRUCT).complete(new JobStarted(11));

        session.explainDocument(401);

        assertThat(server.calls(Methods.CANCEL_JOB))
                .extracting(call -> call.params())
                .contains(new JobParams(11));
        server.last(Methods.START_EXPLAIN).complete(new JobStarted(12));
        assertThat(session.view().explain().orElseThrow().whyNot()).isEmpty();
    }

    @Test
    void aFailedStepShowsWithTheHintsKnown() throws RpcException {
        SearchSession session = missed(searched(session(), 3, 3), 400, 8);

        server.last(Methods.GET_QUERY_TERMS).fail(new RpcException(ErrorCode.INVALID_QUERY, "no"));

        SearchWhyNot failed = whyNot(session.view());
        assertThat(failed.running()).isFalse();
        assertThat(failed.error()).isPresent();
        assertThat(failed.hints()).isEmpty();
    }

    @Test
    void thePinnedExplanationShowsNoLook() throws RpcException {
        SearchSession session = missed(searched(session(), 3, 3), 400, 8);
        server.last(Methods.GET_QUERY_TERMS).complete(new GetQueryTermsResult(List.of(LAMP)));
        server.last(Methods.GET_TERM_DOC_FREQS)
                .complete(new GetTermDocFreqsResult(List.of(new TermDocFreq("lamp", 0))));
        session.pinExplain();

        explained(session, 0, 9, red(0, "1.0"));

        SearchView view = session.view();
        assertThat(view.pinned().orElseThrow().whyNot()).isEmpty();
        assertThat(view.explain().orElseThrow().whyNot()).isEmpty();
    }
}
