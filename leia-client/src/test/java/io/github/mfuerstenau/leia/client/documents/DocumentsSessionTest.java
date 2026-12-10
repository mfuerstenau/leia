package io.github.mfuerstenau.leia.client.documents;

import static io.github.mfuerstenau.leia.client.documents.TestFilters.built;
import static io.github.mfuerstenau.leia.client.documents.TestFilters.filterParams;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import io.github.mfuerstenau.leia.client.session.ManualScheduler;
import io.github.mfuerstenau.leia.client.session.RecordingSink;
import io.github.mfuerstenau.leia.client.session.ScriptedBackend;
import io.github.mfuerstenau.leia.protocol.ErrorCode;
import io.github.mfuerstenau.leia.protocol.Methods;
import io.github.mfuerstenau.leia.protocol.RpcException;
import io.github.mfuerstenau.leia.protocol.analysis.Analyzer;
import io.github.mfuerstenau.leia.protocol.app.documents.DocumentsJump;
import io.github.mfuerstenau.leia.protocol.app.documents.DocumentsJumpKind;
import io.github.mfuerstenau.leia.protocol.app.documents.DocumentsMatchQuery;
import io.github.mfuerstenau.leia.protocol.app.documents.DocumentsNormLength;
import io.github.mfuerstenau.leia.protocol.app.documents.DocumentsRebuildState;
import io.github.mfuerstenau.leia.protocol.app.documents.DocumentsRow;
import io.github.mfuerstenau.leia.protocol.app.documents.DocumentsSeek;
import io.github.mfuerstenau.leia.protocol.app.documents.DocumentsSort;
import io.github.mfuerstenau.leia.protocol.app.documents.DocumentsValueOpen;
import io.github.mfuerstenau.leia.protocol.app.documents.DocumentsView;
import io.github.mfuerstenau.leia.protocol.app.documents.DocumentsWalk;
import io.github.mfuerstenau.leia.protocol.app.i18n.Message;
import io.github.mfuerstenau.leia.protocol.app.session.SessionChanged;
import io.github.mfuerstenau.leia.protocol.app.terms.TermsHit;
import io.github.mfuerstenau.leia.protocol.app.terms.TermsRowKind;
import io.github.mfuerstenau.leia.protocol.document.BytesValue;
import io.github.mfuerstenau.leia.protocol.document.DocValues;
import io.github.mfuerstenau.leia.protocol.document.DocumentField;
import io.github.mfuerstenau.leia.protocol.document.GetDocumentParams;
import io.github.mfuerstenau.leia.protocol.document.GetDocumentResult;
import io.github.mfuerstenau.leia.protocol.document.GetReconstructResult;
import io.github.mfuerstenau.leia.protocol.document.GetTermVectorParams;
import io.github.mfuerstenau.leia.protocol.document.GetTermVectorResult;
import io.github.mfuerstenau.leia.protocol.document.ReconstructResult;
import io.github.mfuerstenau.leia.protocol.document.ReconstructSource;
import io.github.mfuerstenau.leia.protocol.document.ReconstructedField;
import io.github.mfuerstenau.leia.protocol.document.StartReconstructParams;
import io.github.mfuerstenau.leia.protocol.document.StoredType;
import io.github.mfuerstenau.leia.protocol.document.StoredValue;
import io.github.mfuerstenau.leia.protocol.document.TermPosition;
import io.github.mfuerstenau.leia.protocol.document.TermVectorTerm;
import io.github.mfuerstenau.leia.protocol.filter.FilterMatch;
import io.github.mfuerstenau.leia.protocol.filter.ReleaseFilterParams;
import io.github.mfuerstenau.leia.protocol.filter.StepFilterParams;
import io.github.mfuerstenau.leia.protocol.filter.StepFilterResult;
import io.github.mfuerstenau.leia.protocol.index.DocValuesType;
import io.github.mfuerstenau.leia.protocol.index.Feature;
import io.github.mfuerstenau.leia.protocol.index.GetIndexStatsResult;
import io.github.mfuerstenau.leia.protocol.index.IndexCommitStats;
import io.github.mfuerstenau.leia.protocol.index.IndexField;
import io.github.mfuerstenau.leia.protocol.index.IndexOptions;
import io.github.mfuerstenau.leia.protocol.index.ReaderSegment;
import io.github.mfuerstenau.leia.protocol.index.TermStats;
import io.github.mfuerstenau.leia.protocol.job.JobParams;
import io.github.mfuerstenau.leia.protocol.job.JobStarted;
import io.github.mfuerstenau.leia.protocol.search.DocValuesNumber;
import io.github.mfuerstenau.leia.protocol.search.DocumentHighlight;
import io.github.mfuerstenau.leia.protocol.search.FieldMatches;
import io.github.mfuerstenau.leia.protocol.search.GetHighlightResult;
import io.github.mfuerstenau.leia.protocol.search.HighlightOptions;
import io.github.mfuerstenau.leia.protocol.search.MatchSpan;
import io.github.mfuerstenau.leia.protocol.search.OffsetSource;
import io.github.mfuerstenau.leia.protocol.search.SearchQuery;
import io.github.mfuerstenau.leia.protocol.search.StartHighlightParams;
import io.github.mfuerstenau.leia.protocol.search.TermQuery;
import io.github.mfuerstenau.leia.protocol.search.ValueHighlight;
import io.github.mfuerstenau.leia.protocol.terms.GetPositionsParams;
import io.github.mfuerstenau.leia.protocol.terms.GetPositionsResult;
import java.util.EnumSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.OptionalInt;
import java.util.OptionalLong;
import java.util.Set;
import org.jspecify.annotations.Nullable;
import org.junit.jupiter.api.Test;

/**
 * The documents screen's session (ADR 0140, ADR 0142): it performs the model's fetches and jobs on the
 * server, answers each operation with the view, and notifies the changes its replies and polls made.
 */
class DocumentsSessionTest {

    private static IndexField schema(String name, int number, IndexOptions options, DocValuesType docValues) {
        return new IndexField(
                name,
                number,
                options,
                options != IndexOptions.NONE,
                false,
                name.equals("body"),
                docValues,
                0,
                0,
                0,
                Optional.empty(),
                Optional.empty(),
                Optional.of(new TermStats(1, 1, 1)));
    }

    /** {@code id} and {@code body} indexed, {@code body} with term vectors, {@code rank} doc values only, {@code extra} empty. */
    private static final List<IndexField> FIELDS = List.of(
            schema("id", 0, IndexOptions.DOCS, DocValuesType.NONE),
            schema("body", 1, IndexOptions.DOCS_AND_FREQS_AND_POSITIONS, DocValuesType.NONE),
            schema("rank", 2, IndexOptions.NONE, DocValuesType.SORTED_NUMERIC),
            schema("extra", 3, IndexOptions.DOCS, DocValuesType.NONE));

    /** Five documents in two segments, {@code _0} with 0–2 and {@code _1} with 3–4, in one index. */
    private static final GetIndexStatsResult STATS = new GetIndexStatsResult(
            "/idx",
            "fs",
            2,
            5,
            5,
            List.of(new IndexCommitStats(
                    "/idx",
                    0,
                    "segments_2",
                    2,
                    1,
                    2,
                    5,
                    5,
                    10,
                    "10.2.0",
                    Optional.empty(),
                    Map.of(),
                    List.of(new ReaderSegment("_0", 0, 3, 3), new ReaderSegment("_1", 3, 2, 2)))),
            FIELDS);

    private static final BytesValue RED = new BytesValue("red", false);

    private final ScriptedBackend server = new ScriptedBackend();
    private final RecordingSink sink = new RecordingSink();
    private final ManualScheduler scheduler = new ManualScheduler();

    private DocumentsSession session(Set<Feature> features) {
        return new DocumentsSession(7, server, Runnable::run, scheduler, sink, STATS, features);
    }

    private DocumentsSession session() {
        return session(Feature.all());
    }

    private static StoredValue string(String value) {
        return new StoredValue(StoredType.STRING, value, false);
    }

    private static DocumentField field(String name, List<StoredValue> stored, @Nullable DocValues docValues) {
        return new DocumentField(
                name,
                OptionalLong.empty(),
                stored,
                Optional.ofNullable(docValues),
                name.equals("body"),
                Optional.empty());
    }

    /** {@code id} and {@code body} stored, {@code rank} with doc values 7, 7 and 9, {@code extra} empty. */
    private static GetDocumentResult document(int docId) {
        return new GetDocumentResult(
                docId,
                false,
                List.of(
                        field("id", List.of(string("doc-" + docId)), null),
                        field("body", List.of(string("red blue")), null),
                        field(
                                "rank",
                                List.of(),
                                new DocValues(DocValuesType.SORTED_NUMERIC, List.of(7L, 7L, 9L), List.of())),
                        field("extra", List.of(), null)));
    }

    /** Answers the last fetch of document {@code docId}. */
    private void answerDocument(int docId) {
        ScriptedBackend.Call call = server.last(Methods.GET_DOCUMENT);
        assertThat(call.params()).isEqualTo(new GetDocumentParams(docId));
        call.complete(document(docId));
    }

    /** A session that shows document {@code docId}, with nothing notified or called yet. */
    private DocumentsSession showing(int docId) {
        DocumentsSession session = session();
        session.start(docId);
        answerDocument(docId);
        session.view();
        sink.clear();
        server.clear();
        return session;
    }

    private static List<String> names(DocumentsView view) {
        return view.rows().stream()
                .map(DocumentsRow::field)
                .map(DocumentField::name)
                .toList();
    }

    private static String selected(DocumentsView view) {
        return names(view).get(view.selectedRow().orElseThrow());
    }

    private static DocumentsJump jump(DocumentsView view, DocumentsJumpKind kind) {
        return view.jumps().stream()
                .filter(jump -> jump.kind() == kind)
                .findFirst()
                .orElseThrow();
    }

    private static DocumentsMatchQuery redQuery() {
        return new DocumentsMatchQuery(
                new SearchQuery(
                        Optional.empty(),
                        Optional.empty(),
                        Optional.of(new TermQuery("body", RED)),
                        Optional.empty(),
                        Optional.empty(),
                        Optional.empty()),
                new HighlightOptions(
                        1,
                        false,
                        new Analyzer(
                                Optional.empty(),
                                Optional.empty(),
                                Optional.empty(),
                                Optional.empty(),
                                Optional.empty(),
                                List.of(),
                                List.of())));
    }

    @Test
    void itsStartFetchesTheFirstDocument() {
        DocumentsSession session = session();

        DocumentsView first = session.start(null);

        assertThat(server.names()).containsExactly("getDocument");
        assertThat(first.session()).isEqualTo(7);
        assertThat(first.version()).isEqualTo(1);
        assertThat(first.loading()).isTrue();
        assertThat(first.loaded()).isFalse();
        assertThat(first.maxDoc()).isEqualTo(5);
        assertThat(first.segments()).hasSize(2);
        assertThat(sink.changes()).isEmpty();

        answerDocument(0);

        assertThat(sink.changes()).containsExactly(new SessionChanged(7, 2, false));
        DocumentsView view = session.view();
        assertThat(view.version()).isEqualTo(2);
        assertThat(view.loaded()).isTrue();
        assertThat(view.loading()).isFalse();
        assertThat(view.docId()).isZero();
        assertThat(view.shown()).isEqualTo(1);
        assertThat(view.fields()).isEqualTo(4);
        assertThat(names(view)).containsExactly("id", "body", "rank", "extra");
        assertThat(view.selectedRow()).hasValue(0);
        assertThat(view.segment()).hasValue(0);
        assertThat(view.createdVersionMajor()).isEqualTo(10);
        assertThat(view.index()).isEmpty();
        DocumentsRow extra = view.rows().get(3);
        assertThat(extra.empty()).isTrue();
        assertThat(extra.indexed())
                .hasValueSatisfying(field -> assertThat(field.number()).isEqualTo(3));
    }

    @Test
    void itsStartChecksTheDocumentAndAnEmptyIndexFetchesNothing() {
        assertThatThrownBy(() -> DocumentsSession.checkDocument(5, 5))
                .isInstanceOfSatisfying(
                        RpcException.class, e -> assertThat(e.code()).isEqualTo(ErrorCode.INVALID_PARAMS));
        assertThatThrownBy(() -> DocumentsSession.checkDocument(-1, 5)).isInstanceOf(RpcException.class);
    }

    @Test
    void aReplyIsNotifiedOnceUntilTheViewIsTaken() {
        DocumentsSession session = showing(0);
        session.step(true);
        session.step(true);
        sink.clear();

        // The reply for document 1 is no longer wanted: 2 is.
        server.calls(Methods.GET_DOCUMENT).get(0).complete(document(1));
        assertThat(session.view().docId()).isZero();
        answerDocument(2);

        assertThat(sink.changes()).hasSize(1);
        DocumentsView view = session.view();
        assertThat(view.docId()).isEqualTo(2);
        assertThat(view.shown()).isEqualTo(2);
    }

    @Test
    void anOperationAnswersItsViewWithoutANotification() throws RpcException {
        DocumentsSession session = showing(0);

        DocumentsView sorted = session.arrange(DocumentsSort.NAME, false, true, DocValuesNumber.LONG);

        assertThat(names(sorted)).containsExactly("body", "id", "rank");
        assertThat(selected(sorted)).isEqualTo("id");
        assertThat(sorted.sort()).isEqualTo(DocumentsSort.NAME);
        assertThat(sorted.hideEmpty()).isTrue();
        assertThat(session.selectRow(9).selectedRow()).hasValue(2);
        assertThat(session.arrange(DocumentsSort.NUMBER, true, false, DocValuesNumber.DOUBLE)
                        .numbers())
                .isEqualTo(DocValuesNumber.DOUBLE);
        assertThat(server.calls()).isEmpty();
        assertThat(sink.changes()).isEmpty();
    }

    @Test
    void aSeekSelectsTheFieldItFinds() {
        DocumentsSession session = showing(0);

        DocumentsView found = session.seek("BO");

        assertThat(selected(found)).isEqualTo("body");
        assertThat(found.seek()).hasValue(new DocumentsSeek("BO", OptionalInt.of(1)));
        DocumentsView none = session.seek("zz");
        assertThat(selected(none)).isEqualTo("body");
        assertThat(none.seek()).hasValue(new DocumentsSeek("zz", OptionalInt.empty()));
        assertThat(session.selectRow(0).seek()).isEmpty();
    }

    @Test
    void showsADocumentInRange() throws RpcException {
        DocumentsSession session = showing(0);

        session.show(4);

        assertThat(server.last(Methods.GET_DOCUMENT).params()).isEqualTo(new GetDocumentParams(4));
        assertThatThrownBy(() -> session.show(5))
                .isInstanceOfSatisfying(
                        RpcException.class, e -> assertThat(e.code()).isEqualTo(ErrorCode.INVALID_PARAMS));
    }

    @Test
    void aPinnedSegmentKeepsTheStepsInside() throws RpcException {
        DocumentsSession session = showing(2);

        DocumentsView pinned = session.pin(true);
        DocumentsView stopped = session.step(true);

        assertThat(pinned.pinned()).hasValue(0);
        assertThat(server.calls()).isEmpty();
        assertThat(stopped.note().map(Message::fallback)).hasValue("last document of _0");
        assertThat(session.stepSegment(true).pinned()).hasValue(1);
        answerDocument(3);
        assertThat(session.pin(false).pinned()).isEmpty();
    }

    @Test
    void showsASegmentOfTheOpenReaderPinned() throws RpcException {
        DocumentsSession session = showing(0);

        DocumentsView view = session.showSegment(0, "_1");

        assertThat(view.pinned()).hasValue(1);
        answerDocument(3);
        assertThatThrownBy(() -> session.showSegment(0, "_9"))
                .isInstanceOfSatisfying(
                        RpcException.class, e -> assertThat(e.code()).isEqualTo(ErrorCode.INVALID_PARAMS));
    }

    @Test
    void enterFetchesTheSelectedFieldsTermVector() {
        DocumentsSession session = showing(0);
        session.seek("body");

        DocumentsView asked = session.openRow();

        assertThat(asked.loading()).isTrue();
        assertThat(server.last(Methods.GET_TERM_VECTOR).params()).isEqualTo(new GetTermVectorParams(0, "body"));
        TermVectorTerm red = new TermVectorTerm("red", false, 1, List.of());
        server.last(Methods.GET_TERM_VECTOR).complete(new GetTermVectorResult(List.of(red)));
        DocumentsView view = session.view();
        assertThat(view.loading()).isFalse();
        assertThat(view.termVector())
                .hasValueSatisfying(vector -> assertThat(vector.terms()).containsExactly(red));
        assertThat(session.selectRow(0).termVector()).isEmpty();
    }

    @Test
    void aRowSaysTheLengthsItsNormStandsFor() {
        DocumentsSession session = session();
        session.start(0);
        DocumentField body = new DocumentField(
                "body", OptionalLong.of(57), List.of(string("red")), Optional.empty(), false, Optional.empty());
        server.last(Methods.GET_DOCUMENT)
                .complete(new GetDocumentResult(0, false, List.of(field("id", List.of(string("doc-0")), null), body)));

        List<DocumentsRow> rows = session.view().rows();

        assertThat(rows.get(0).normLength()).isEmpty();
        assertThat(rows.get(1).normLength()).hasValue(new DocumentsNormLength(96, 103, false));
    }

    @Test
    void aRebuildIsPolledUntilItIsDone() {
        DocumentsSession session = showing(0);

        DocumentsView asked = session.rebuild();

        assertThat(asked.rebuilding()).isTrue();
        assertThat(asked.rebuild())
                .hasValueSatisfying(rebuild -> assertThat(rebuild.state()).isEqualTo(DocumentsRebuildState.STARTING));
        assertThat(server.last(Methods.START_RECONSTRUCT).params())
                .isEqualTo(new StartReconstructParams(0, Optional.of(List.of("id"))));
        server.last(Methods.START_RECONSTRUCT).complete(new JobStarted(5));
        scheduler.advance(10);
        assertThat(server.last(Methods.GET_RECONSTRUCT).params()).isEqualTo(new JobParams(5));
        ReconstructedField rebuilt = new ReconstructedField(
                "id",
                IndexOptions.DOCS,
                ReconstructSource.POSTINGS,
                List.of(new TermVectorTerm(
                        "doc-0",
                        false,
                        1,
                        List.of(new TermPosition(
                                OptionalInt.of(0), OptionalInt.empty(), OptionalInt.empty(), Optional.empty())))),
                List.of());
        server.last(Methods.GET_RECONSTRUCT)
                .complete(new GetReconstructResult(
                        1, OptionalLong.of(1), Optional.of(new ReconstructResult(List.of(rebuilt), 3))));

        DocumentsView view = session.view();
        assertThat(view.rebuilding()).isFalse();
        assertThat(view.rebuild()).hasValueSatisfying(rebuild -> {
            assertThat(rebuild.state()).isEqualTo(DocumentsRebuildState.DONE);
            assertThat(rebuild.result()).hasValue(rebuilt);
            assertThat(rebuild.summary().fallback()).isEqualTo("1 term, from the postings");
            assertThat(rebuild.tokens()).hasValue("doc-0");
            assertThat(rebuild.freqs()).isFalse();
        });
        server.clear();
        scheduler.advance(1000);
        assertThat(server.calls()).isEmpty();
    }

    @Test
    void cancelStopsTheRebuildThenTheFilter() throws RpcException {
        DocumentsSession session = showing(0);
        session.rebuild();
        server.last(Methods.START_RECONSTRUCT).complete(new JobStarted(5));
        session.filter("red", filterParams(false), 0);
        server.last(Methods.START_FILTER).complete(new JobStarted(9));

        DocumentsView stopped = session.cancel();

        assertThat(stopped.rebuilding()).isFalse();
        assertThat(server.last(Methods.CANCEL_JOB).params()).isEqualTo(new JobParams(5));
        assertThat(stopped.filter())
                .hasValueSatisfying(filter -> assertThat(filter.building()).isTrue());
        assertThat(session.cancel().filter()).isEmpty();
        assertThat(server.last(Methods.CANCEL_JOB).params()).isEqualTo(new JobParams(9));
    }

    @Test
    void aFilterIsBuiltThenShowsItsMatchAndIsReleasedWhenCleared() throws RpcException {
        DocumentsSession session = showing(0);

        DocumentsView building = session.filter("red", filterParams(false), 2);

        assertThat(building.filter()).hasValueSatisfying(filter -> {
            assertThat(filter.building()).isTrue();
            assertThat(filter.id()).isEmpty();
        });
        server.last(Methods.START_FILTER).complete(new JobStarted(9));
        scheduler.advance(10);
        server.last(Methods.GET_FILTER).complete(built(3, 2, 5));
        assertThat(server.last(Methods.STEP_FILTER).params()).isEqualTo(new StepFilterParams(3, 2, true));
        server.last(Methods.STEP_FILTER).complete(new StepFilterResult(Optional.of(new FilterMatch(4, 1))));
        answerDocument(4);

        DocumentsView view = session.view();
        assertThat(view.docId()).isEqualTo(4);
        assertThat(view.filter()).hasValueSatisfying(filter -> {
            assertThat(filter.building()).isFalse();
            assertThat(filter.id()).hasValue(3);
            assertThat(filter.title().fallback()).isEqualTo("filter red: 2 of 2");
        });
        assertThat(session.clearFilter().filter()).isEmpty();
        assertThat(server.last(Methods.RELEASE_FILTER).params()).isEqualTo(new ReleaseFilterParams(3));
    }

    @Test
    void aTermHitShowsWhereItsTermOccursAndWalksTheTermsDocs() throws RpcException {
        DocumentsSession session = showing(0);

        DocumentsView asked = session.showHit(new TermsHit("body", RED, 1, 0, 2, OptionalInt.of(1)));

        assertThat(asked.walk()).hasValue(DocumentsWalk.TERM_DOCS);
        assertThat(asked.hitShown()).isFalse();
        answerDocument(1);
        TermPosition at =
                new TermPosition(OptionalInt.of(0), OptionalInt.empty(), OptionalInt.empty(), Optional.empty());
        assertThat(server.last(Methods.GET_POSITIONS).params()).isEqualTo(new GetPositionsParams(1, "body", RED));
        server.last(Methods.GET_POSITIONS).complete(new GetPositionsResult(List.of(at)));

        DocumentsView view = session.view();
        assertThat(view.hitShown()).isTrue();
        assertThat(selected(view)).isEqualTo("body");
        assertThat(view.positions())
                .hasValueSatisfying(
                        positions -> assertThat(positions.positions()).containsExactly(at));
        assertThat(jump(view, DocumentsJumpKind.TERMS).term()).hasValue(RED);
    }

    @Test
    void aSearchHitFindsItsMatches() throws RpcException {
        DocumentsSession session = showing(0);

        session.showSearchHit(2, redQuery());

        assertThat(server.names()).containsExactly("startHighlight", "getDocument");
        StartHighlightParams highlight =
                (StartHighlightParams) server.last(Methods.START_HIGHLIGHT).params();
        assertThat(highlight.docId()).isEqualTo(2);
        answerDocument(2);
        server.last(Methods.START_HIGHLIGHT).complete(new JobStarted(4));
        scheduler.advance(10);
        FieldMatches body = new FieldMatches(
                "body", OffsetSource.POSTINGS, List.of(new ValueHighlight(0, 1, List.of(new MatchSpan(0, 3)))), false);
        server.last(Methods.GET_HIGHLIGHT)
                .complete(new GetHighlightResult(Optional.of(new DocumentHighlight(List.of(body)))));

        DocumentsView view = session.seek("body");
        assertThat(view.walk()).hasValue(DocumentsWalk.SEARCH_HITS);
        assertThat(view.rows().get(1).matched()).isTrue();
        assertThat(view.matches()).hasValueSatisfying(matches -> {
            assertThat(matches.finding()).isFalse();
            assertThat(matches.fields()).isEqualTo(1);
            assertThat(matches.selected()).hasValue(body);
        });
    }

    @Test
    void viewMatchesOpensTheValueOnceItsDocumentIsShown() throws RpcException {
        DocumentsSession session = showing(0);
        List<MatchSpan> spans = List.of(new MatchSpan(0, 3));

        DocumentsView asked = session.viewMatches(3, null, "body", 0, spans, 1);

        assertThat(asked.valueToOpen()).isEmpty();
        answerDocument(3);
        DocumentsView view = session.view();
        assertThat(selected(view)).isEqualTo("body");
        assertThat(view.valueToOpen()).hasValue(new DocumentsValueOpen(1, 3, "body", 0, spans, 1));
        assertThat(session.viewMatches(3, null, "body", 0, spans, 1).valueToOpen())
                .hasValueSatisfying(open -> assertThat(open.serial()).isEqualTo(2));
    }

    @Test
    void theJumpsSayWhereTheSelectionLeads() {
        DocumentsSession session = showing(0);

        DocumentsView view = session.view();

        DocumentsJump terms = jump(view, DocumentsJumpKind.TERMS);
        assertThat(terms.does().map(Message::fallback)).hasValue("terms of id");
        assertThat(terms.field()).hasValue("id");
        assertThat(terms.row()).hasValue(TermsRowKind.TERMS);
        assertThat(jump(view, DocumentsJumpKind.ANALYSIS).text()).hasValue("doc-0");
        DocumentsJump commit = jump(view, DocumentsJumpKind.COMMIT);
        assertThat(commit.index()).hasValue(0);
        assertThat(commit.segment()).hasValue("_0");
        assertThat(jump(view, DocumentsJumpKind.SIMILAR).docId()).hasValue(0);
        DocumentsJump explain = jump(view, DocumentsJumpKind.EXPLAIN);
        assertThat(explain.docId()).hasValue(0);
        assertThat(explain.does().map(Message::fallback)).hasValue("explain doc 0 for the search");
        assertThat(view.jumps()).noneMatch(jump -> jump.kind() == DocumentsJumpKind.SEARCH);

        DocumentsView rank = session.seek("rank");
        assertThat(jump(rank, DocumentsJumpKind.TERMS).note().map(Message::fallback))
                .hasValue("rank has no terms");
        assertThat(jump(rank, DocumentsJumpKind.TERMS).does()).isEmpty();
        DocumentsJump search = jump(rank, DocumentsJumpKind.SEARCH);
        assertThat(search.values()).containsExactly("7", "9");
        assertThat(search.number()).hasValue(DocValuesNumber.LONG);
    }

    @Test
    void aJumpThatTheIndexCantMakeSaysSo() {
        DocumentsSession session = session(EnumSet.of(Feature.STORED_VALUES));
        session.start(null);
        answerDocument(0);

        DocumentsView view = session.view();

        assertThat(jump(view, DocumentsJumpKind.TERMS).unsupported().map(Message::fallback))
                .hasValue("Terms");
        assertThat(jump(view, DocumentsJumpKind.COMMIT).unsupported().map(Message::fallback))
                .hasValue("Commits");
        assertThat(jump(view, DocumentsJumpKind.SIMILAR).unsupported().map(Message::fallback))
                .hasValue("Similar");
        assertThat(jump(view, DocumentsJumpKind.EXPLAIN).unsupported().map(Message::fallback))
                .hasValue("Explain");
        assertThat(jump(view, DocumentsJumpKind.EXPLAIN).does()).isEmpty();
    }

    @Test
    void aMarkBringsBackTheDocument() throws RpcException {
        DocumentsSession session = showing(0);
        session.mark(1);
        session.showHit(new TermsHit("body", RED, 3, 0, 2, OptionalInt.empty()));
        answerDocument(3);
        server.clear();

        DocumentsView restored = session.restore(1);

        assertThat(restored.walk()).isEmpty();
        answerDocument(0);
        assertThat(session.restore(99).docId()).isZero();
    }

    @Test
    void aReopenBuildsTheFilterAgainAndFetchesTheDocumentAgain() throws RpcException {
        DocumentsSession session = showing(2);
        session.filter("red", filterParams(false), 0);
        server.last(Methods.START_FILTER).complete(new JobStarted(9));
        scheduler.advance(10);
        server.last(Methods.GET_FILTER).complete(built(3, 2, 5));
        server.last(Methods.STEP_FILTER).complete(new StepFilterResult(Optional.of(new FilterMatch(2, 0))));
        answerDocument(2);
        session.view();
        sink.clear();
        server.clear();

        session.reopened(STATS, Feature.all());

        assertThat(server.names()).containsExactly("startFilter", "getDocument");
        assertThat(sink.changes()).hasSize(1);
        DocumentsView view = session.view();
        assertThat(view.filter())
                .hasValueSatisfying(filter -> assertThat(filter.building()).isTrue());
    }

    @Test
    void aClosedSessionCancelsItsJobsAndDropsItsReplies() {
        DocumentsSession session = showing(0);
        session.rebuild();
        server.last(Methods.START_RECONSTRUCT).complete(new JobStarted(5));
        session.step(true);
        sink.clear();

        session.close();
        answerDocument(1);

        assertThat(server.last(Methods.CANCEL_JOB).params()).isEqualTo(new JobParams(5));
        assertThat(sink.changes()).isEmpty();
        server.clear();
        scheduler.advance(1000);
        assertThat(server.calls()).isEmpty();
    }

    @Test
    void anEndedSessionSaysSoOnce() {
        DocumentsSession session = showing(0);

        session.ended();
        session.ended();

        assertThat(sink.changes()).containsExactly(new SessionChanged(7, 2, true));
    }

    @Test
    void aFailedFetchShowsWhy() {
        DocumentsSession session = showing(0);
        session.step(true);

        server.last(Methods.GET_DOCUMENT).fail(new RpcException(ErrorCode.INVALID_PARAMS, "no such document"));

        DocumentsView view = session.view();
        assertThat(view.loaded()).isFalse();
        assertThat(view.docId()).isEqualTo(1);
        assertThat(view.error().map(Message::fallback))
                .hasValueSatisfying(error -> assertThat(error).contains("no such document"));
        assertThat(view.loading()).isFalse();
    }
}
