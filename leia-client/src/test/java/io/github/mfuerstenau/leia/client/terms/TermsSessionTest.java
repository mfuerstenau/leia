package io.github.mfuerstenau.leia.client.terms;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import io.github.mfuerstenau.leia.client.session.ManualScheduler;
import io.github.mfuerstenau.leia.client.session.RecordingSink;
import io.github.mfuerstenau.leia.client.session.ScriptedBackend;
import io.github.mfuerstenau.leia.protocol.ErrorCode;
import io.github.mfuerstenau.leia.protocol.Methods;
import io.github.mfuerstenau.leia.protocol.RpcException;
import io.github.mfuerstenau.leia.protocol.app.i18n.Message;
import io.github.mfuerstenau.leia.protocol.app.session.ListColumn;
import io.github.mfuerstenau.leia.protocol.app.session.ListSort;
import io.github.mfuerstenau.leia.protocol.app.session.ListSorting;
import io.github.mfuerstenau.leia.protocol.app.session.SessionChanged;
import io.github.mfuerstenau.leia.protocol.app.terms.KnnGraphRowKind;
import io.github.mfuerstenau.leia.protocol.app.terms.TermsColumn;
import io.github.mfuerstenau.leia.protocol.app.terms.TermsOpen;
import io.github.mfuerstenau.leia.protocol.app.terms.TermsRowKind;
import io.github.mfuerstenau.leia.protocol.app.terms.TermsTermList;
import io.github.mfuerstenau.leia.protocol.app.terms.TermsView;
import io.github.mfuerstenau.leia.protocol.document.BytesValue;
import io.github.mfuerstenau.leia.protocol.index.DocValuesType;
import io.github.mfuerstenau.leia.protocol.index.Feature;
import io.github.mfuerstenau.leia.protocol.index.IndexField;
import io.github.mfuerstenau.leia.protocol.index.IndexOptions;
import io.github.mfuerstenau.leia.protocol.index.TermStats;
import io.github.mfuerstenau.leia.protocol.index.VectorEncoding;
import io.github.mfuerstenau.leia.protocol.index.VectorSimilarity;
import io.github.mfuerstenau.leia.protocol.knn.GetKnnGraphNodeParams;
import io.github.mfuerstenau.leia.protocol.knn.GetKnnGraphNodeResult;
import io.github.mfuerstenau.leia.protocol.knn.GetKnnGraphResult;
import io.github.mfuerstenau.leia.protocol.knn.KnnGraphLevel;
import io.github.mfuerstenau.leia.protocol.knn.KnnGraphNeighbour;
import io.github.mfuerstenau.leia.protocol.knn.KnnGraphNode;
import io.github.mfuerstenau.leia.protocol.knn.KnnGraphSegment;
import io.github.mfuerstenau.leia.protocol.knn.KnnGraphShape;
import io.github.mfuerstenau.leia.protocol.points.GetPointCellResult;
import io.github.mfuerstenau.leia.protocol.points.GetPointTreeResult;
import io.github.mfuerstenau.leia.protocol.points.LeafPoint;
import io.github.mfuerstenau.leia.protocol.points.PointCell;
import io.github.mfuerstenau.leia.protocol.points.PointSegment;
import io.github.mfuerstenau.leia.protocol.points.PointValue;
import io.github.mfuerstenau.leia.protocol.terms.GetPostingsParams;
import io.github.mfuerstenau.leia.protocol.terms.GetPostingsResult;
import io.github.mfuerstenau.leia.protocol.terms.GetTermsParams;
import io.github.mfuerstenau.leia.protocol.terms.GetTermsResult;
import io.github.mfuerstenau.leia.protocol.terms.Posting;
import io.github.mfuerstenau.leia.protocol.terms.PostingsFilter;
import io.github.mfuerstenau.leia.protocol.terms.TermEntry;
import java.util.List;
import java.util.Optional;
import java.util.OptionalInt;
import java.util.OptionalLong;
import java.util.stream.IntStream;
import java.util.stream.Stream;
import org.jspecify.annotations.Nullable;
import org.junit.jupiter.api.Test;

/**
 * The terms screen's session (ADR 0140, ADR 0141): it performs the model's fetches on the server,
 * answers each operation with the view, and notifies the changes its replies made.
 */
class TermsSessionTest {

    private static IndexField field(String name, int number, IndexOptions options, int points, int vector) {
        return new IndexField(
                name,
                number,
                options,
                false,
                false,
                false,
                DocValuesType.NONE,
                points,
                points == 0 ? 0 : 4,
                vector,
                vector == 0 ? Optional.empty() : Optional.of(VectorEncoding.FLOAT32),
                vector == 0 ? Optional.empty() : Optional.of(VectorSimilarity.COSINE),
                Optional.of(new TermStats(1, 1, 1)));
    }

    /** {@code id} and {@code body} have postings, {@code price} points, {@code vec} vectors. */
    private static final List<IndexField> FIELDS = List.of(
            field("id", 0, IndexOptions.DOCS, 0, 0),
            field("body", 1, IndexOptions.DOCS_AND_FREQS, 0, 0),
            field("price", 2, IndexOptions.NONE, 1, 0),
            field("vec", 3, IndexOptions.NONE, 0, 4));

    private static final PointValue ONE = new PointValue(List.of("01"));

    private final ScriptedBackend server = new ScriptedBackend();
    private final RecordingSink sink = new RecordingSink();
    private final ManualScheduler scheduler = new ManualScheduler();

    private TermsSession session(int window) {
        return new TermsSession(7, server, Runnable::run, scheduler, sink, FIELDS, Feature.all(), window, null);
    }

    private static BytesValue text(String value) {
        return new BytesValue(value, false);
    }

    private static GetTermsResult terms(int count, @Nullable String next) {
        return new GetTermsResult(
                IntStream.range(0, count)
                        .mapToObj(i -> new TermEntry("t" + i, false, 2, 2))
                        .toList(),
                Optional.ofNullable(next).map(TermsSessionTest::text));
    }

    private static GetPostingsResult postings(List<Integer> docs, @Nullable Integer nextDoc) {
        return new GetPostingsResult(
                9,
                9,
                docs.stream().map(doc -> new Posting(doc, false, 1, null)).toList(),
                nextDoc == null ? OptionalInt.empty() : OptionalInt.of(nextDoc));
    }

    /** A session whose {@code id} shows terms t0 … t{@code count - 1} and t0's postings, docs 1 and 4, more from 7. */
    private TermsSession loaded(int window, int count) {
        TermsSession session = session(window);
        session.start();
        server.last(Methods.GET_TERMS).complete(terms(count, null));
        server.last(Methods.GET_POSTINGS).complete(postings(List.of(1, 4), 7));
        session.view();
        sink.clear();
        server.clear();
        return session;
    }

    private static GetKnnGraphNodeResult node(int ord, int... neighbours) {
        return new GetKnnGraphNodeResult(
                0,
                new KnnGraphNode(ord, ord + 100, false, 0),
                List.of(new KnnGraphLevel(
                        0,
                        IntStream.of(neighbours)
                                .mapToObj(n -> new KnnGraphNeighbour(new KnnGraphNode(n, n + 100, false, 0), 0.5f))
                                .toList())));
    }

    @Test
    void itsStartFetchesTheFirstFieldsFirstTerms() {
        TermsView view = session(100).start();

        assertThat(view.session()).isEqualTo(7);
        assertThat(view.version()).isEqualTo(1);
        assertThat(view.loading()).isTrue();
        assertThat(view.rows())
                .extracting(row -> row.kind())
                .containsExactly(TermsRowKind.TERMS, TermsRowKind.TERMS, TermsRowKind.POINTS, TermsRowKind.GRAPH);
        assertThat(server.last(Methods.GET_TERMS).params())
                .isEqualTo(new GetTermsParams("id", Optional.empty(), TermsModel.TERMS_PAGE));
        assertThat(sink.changes()).isEmpty();
    }

    @Test
    void aReplyIsNotifiedOnceUntilTheViewIsTaken() {
        TermsSession session = session(100);
        session.start();

        server.last(Methods.GET_TERMS).complete(terms(3, null));
        assertThat(sink.changes()).containsExactly(new SessionChanged(7, 2, false));
        assertThat(server.last(Methods.GET_POSTINGS).params())
                .isEqualTo(new GetPostingsParams("id", text("t0"), 0, TermsModel.POSTINGS_PAGE, null));

        server.last(Methods.GET_POSTINGS).complete(postings(List.of(1), null));
        assertThat(sink.changes()).hasSize(1);

        TermsView view = session.view();
        assertThat(view.version()).isEqualTo(3);
        assertThat(view.loading()).isFalse();
        assertThat(view.postings().orElseThrow().postings()).hasSize(1);
    }

    @Test
    void anOperationAnswersItsViewAndFetchesWhatItNeeds() {
        TermsSession session = loaded(100, 3);

        TermsView view = session.selectRow(TermsColumn.TERMS, 2);

        assertThat(view.terms().orElseThrow().selected()).isEqualTo(2);
        assertThat(view.loading()).isTrue();
        assertThat(((GetPostingsParams) server.last(Methods.GET_POSTINGS).params()).term())
                .isEqualTo(text("t2"));
        assertThat(sink.changes()).isEmpty();
    }

    @Test
    void theReplyForATermNoLongerSelectedIsDropped() {
        TermsSession session = loaded(100, 3);
        session.selectRow(TermsColumn.TERMS, 1);
        session.selectRow(TermsColumn.TERMS, 2);

        server.calls(Methods.GET_POSTINGS).getFirst().complete(postings(List.of(2), null));

        assertThat(session.view().postings().orElseThrow().term()).isEqualTo(text("t0"));
    }

    @Test
    void theViewHasAWindowOfTheTerms() {
        TermsSession session = loaded(2, 10);

        TermsView view = session.selectRow(TermsColumn.TERMS, 5);

        assertThat(view.terms().orElseThrow().offset()).isEqualTo(3);
        assertThat(view.terms().orElseThrow().entries()).hasSize(5);
        assertThat(view.terms().orElseThrow().size()).isEqualTo(10);
    }

    @Test
    void aScrollMovesTheWindowWithoutTheSelection() {
        TermsSession session = loaded(2, 10);

        TermsView view = session.scroll(TermsColumn.TERMS, 8);

        assertThat(view.terms().orElseThrow().offset()).isEqualTo(6);
        assertThat(view.terms().orElseThrow().selected()).isZero();
        assertThat(view.postings().orElseThrow().term()).isEqualTo(text("t0"));
    }

    private static GetTermsResult page(@Nullable String next, Object... termsAndDocs) {
        List<TermEntry> entries = new java.util.ArrayList<>();
        for (int i = 0; i < termsAndDocs.length; i += 2) {
            entries.add(new TermEntry((String) termsAndDocs[i], false, (Integer) termsAndDocs[i + 1], 1));
        }
        return new GetTermsResult(entries, Optional.ofNullable(next).map(TermsSessionTest::text));
    }

    @Test
    void anOrderLoadsTheTermsWholeThenSortsThemWithTheSelectionOnItsTerm() throws RpcException {
        TermsSession session = session(1);
        session.start();
        server.last(Methods.GET_TERMS).complete(page("t2", "t0", 5, "t1", 9));
        server.last(Methods.GET_POSTINGS).complete(postings(List.of(1), null));
        session.selectRow(TermsColumn.TERMS, 1);

        TermsView view = session.order(TermsColumn.TERMS, ListColumn.DOC_FREQ, true);
        assertThat(view.terms().orElseThrow().sort())
                .hasValue(new ListSort(
                        ListColumn.DOC_FREQ,
                        true,
                        Optional.of(new ListSorting(2, OptionalLong.empty(), Optional.empty()))));
        assertThat(((GetTermsParams) server.last(Methods.GET_TERMS).params()).from())
                .hasValue(text("t2"));

        server.last(Methods.GET_TERMS).complete(page(null, "t2", 7));
        var terms = session.view().terms().orElseThrow();
        assertThat(terms.sort()).hasValue(new ListSort(ListColumn.DOC_FREQ, true));
        assertThat(terms.offset()).isZero();
        assertThat(terms.entries()).extracting(TermEntry::term).containsExactly("t1", "t2");
        assertThat(terms.selected()).isZero();

        // A row the frontend selects is a position of the order shown.
        terms = session.selectRow(TermsColumn.TERMS, 2).terms().orElseThrow();
        assertThat(terms.selected()).isEqualTo(2);
        assertThat(terms.entries().get(terms.selected() - terms.offset()).term())
                .isEqualTo("t0");

        session.seek("t1");
        server.last(Methods.GET_TERMS).complete(page(null, "t1", 9, "t2", 7));
        assertThat(session.view().terms().orElseThrow().sort()).isEmpty();
    }

    @Test
    void aColumnTheTermsDontShowIsRefused() {
        TermsSession session = loaded(100, 3);

        assertThatThrownBy(() -> session.order(TermsColumn.TERMS, ListColumn.SCORE, false))
                .isInstanceOf(RpcException.class);
        assertThatThrownBy(() -> session.order(TermsColumn.FIELDS, ListColumn.TERM, false))
                .isInstanceOf(RpcException.class);
    }

    @Test
    void aStepAcrossAPageWaitsForItsPage() {
        TermsSession session = loaded(100, 3);

        TermsView view = session.step(true);
        assertThat(view.hit().orElseThrow().docId()).isEqualTo(4);
        assertThat(view.stepping()).isFalse();

        view = session.step(true);
        assertThat(view.stepping()).isTrue();
        assertThat(view.hit().orElseThrow().docId()).isEqualTo(4);

        server.last(Methods.GET_POSTINGS).complete(postings(List.of(7), null));
        assertThat(sink.changes()).hasSize(1);
        view = session.view();
        assertThat(view.stepping()).isFalse();
        assertThat(view.hit().orElseThrow().docId()).isEqualTo(7);
        assertThat(view.hit().orElseThrow().index()).isEqualTo(2);
    }

    @Test
    void enterOpensACellAndThenALeafsPointLeadsToItsDocument() throws RpcException {
        TermsSession session = loaded(100, 1);
        session.show("price", TermsRowKind.POINTS, null);
        server.last(Methods.GET_POINT_TREE)
                .complete(new GetPointTreeResult(
                        "price",
                        1,
                        1,
                        4,
                        2,
                        2,
                        Optional.of(ONE),
                        Optional.of(ONE),
                        List.of(new PointSegment(0, 0, Optional.of("_0"), 0, 2, 2, 2, ONE, ONE))));
        TermsView view = session.view();
        assertThat(view.focus()).isEqualTo(TermsColumn.TERMS);
        assertThat(view.open()).isEqualTo(TermsOpen.OPEN);

        session.open();
        server.last(Methods.GET_POINT_CELL)
                .complete(new GetPointCellResult(
                        new PointCell(ONE, ONE, 2, true), List.of(), List.of(new LeafPoint(5, false, ONE)), false));

        view = session.view();
        assertThat(view.focus()).isEqualTo(TermsColumn.POSTINGS);
        assertThat(view.open()).isEqualTo(TermsOpen.DOCUMENT);
        assertThat(view.document().orElseThrow().docId()).isEqualTo(5);
    }

    @Test
    void walksTheGraphsAndBack() throws RpcException {
        TermsSession session = loaded(100, 1);
        session.show("vec", TermsRowKind.GRAPH, null);
        server.last(Methods.GET_KNN_GRAPH)
                .complete(new GetKnnGraphResult(
                        "vec",
                        4,
                        VectorEncoding.FLOAT32,
                        VectorSimilarity.COSINE,
                        List.of(new KnnGraphSegment(
                                0,
                                0,
                                Optional.of("_0"),
                                0,
                                3,
                                3,
                                Optional.of(new KnnGraphShape(
                                        List.of(3), new KnnGraphNode(0, 100, false, 0), OptionalInt.of(16)))))));

        TermsView view = session.open();
        assertThat(view.graph().orElseThrow().rows())
                .extracting(row -> row.kind())
                .containsExactly(KnnGraphRowKind.SEGMENT, KnnGraphRowKind.ENTRY, KnnGraphRowKind.LEVEL);

        session.selectRow(TermsColumn.TERMS, 1);
        session.open();
        assertThat(server.last(Methods.GET_KNN_GRAPH_NODE).params())
                .isEqualTo(GetKnnGraphNodeParams.ofOrd("vec", 0, 0));
        server.last(Methods.GET_KNN_GRAPH_NODE).complete(node(0, 1, 2));
        view = session.view();
        assertThat(view.focus()).isEqualTo(TermsColumn.POSTINGS);
        assertThat(view.graph().orElseThrow().walk()).containsExactly(0);

        session.selectRow(TermsColumn.POSTINGS, 1);
        session.open();
        server.last(Methods.GET_KNN_GRAPH_NODE).complete(node(2, 0));
        assertThat(session.view().graph().orElseThrow().walk()).containsExactly(0, 2);

        assertThat(session.walkBack().graph().orElseThrow().walk()).containsExactly(0);
        view = session.walkBack();
        assertThat(view.note().map(Message::fallback)).hasValue("the walk's first node");
        assertThat(session.focus(TermsColumn.TERMS).note()).isEmpty();
    }

    @Test
    void aMarkBringsBackWhereTheScreenWas() throws RpcException {
        TermsSession session = loaded(100, 3);
        session.selectRow(TermsColumn.TERMS, 1);
        session.mark(11);
        session.show("body", TermsRowKind.TERMS, null);

        TermsView view = session.restore(11);

        assertThat(view.selectedRow()).hasValue(0);
        assertThat(view.terms().orElseThrow().selected()).isEqualTo(1);
        assertThat(session.restore(99)).isEqualTo(view);
    }

    @Test
    void keepsTheLastMarksOnly() {
        TermsSession session = loaded(100, 3);
        session.selectRow(TermsColumn.FIELDS, 1);
        session.mark(0);
        for (int mark = 1; mark <= TermsSession.MAX_MARKS; mark++) {
            session.selectRow(TermsColumn.FIELDS, mark % 2);
            session.mark(mark);
        }
        session.selectRow(TermsColumn.FIELDS, 0);

        assertThat(session.restore(0).selectedRow()).hasValue(0);
        assertThat(session.restore(1).selectedRow()).hasValue(1);
    }

    @Test
    void aReopenKeepsTheFieldAndFetchesItsTermsAgain() throws RpcException {
        TermsSession session = loaded(100, 3);
        session.show("body", TermsRowKind.TERMS, null);
        server.last(Methods.GET_TERMS).complete(terms(1, null));
        session.view();
        session.mark(1);
        sink.clear();
        server.clear();

        session.reopened(FIELDS);

        assertThat(((GetTermsParams) server.last(Methods.GET_TERMS).params()).field())
                .isEqualTo("body");
        assertThat(sink.changes()).hasSize(1);
        assertThat(session.restore(1).terms()).isEmpty();
    }

    @Test
    void aClosedSessionDropsItsRepliesAndAnEndedOneSaysSo() {
        TermsSession closed = session(100);
        closed.start();
        closed.close();
        server.last(Methods.GET_TERMS).complete(terms(1, null));
        assertThat(sink.changes()).isEmpty();
        assertThat(server.calls(Methods.GET_POSTINGS)).isEmpty();

        TermsSession ended = session(100);
        ended.start();
        ended.ended();
        assertThat(sink.changes()).containsExactly(new SessionChanged(7, 1, true));
    }

    @Test
    void aFieldWithoutSuchARowIsNotFound() {
        TermsSession session = loaded(100, 1);

        assertThatThrownBy(() -> session.show("nope", TermsRowKind.TERMS, null))
                .isInstanceOfSatisfying(
                        RpcException.class, e -> assertThat(e.code()).isEqualTo(ErrorCode.FIELD_NOT_FOUND));
        assertThatThrownBy(() -> session.show("id", TermsRowKind.POINTS, null))
                .isInstanceOfSatisfying(
                        RpcException.class, e -> assertThat(e.code()).isEqualTo(ErrorCode.FIELD_NOT_FOUND));
        assertThatThrownBy(() -> session.showNode("id", 3))
                .isInstanceOfSatisfying(
                        RpcException.class, e -> assertThat(e.code()).isEqualTo(ErrorCode.FIELD_NOT_FOUND));
    }

    @Test
    void aFilterReadsThePostingsThroughIt() {
        TermsSession session = loaded(100, 1);

        TermsView view = session.filter(42L, true);

        assertThat(view.filter()).hasValue(42);
        assertThat(view.onlyFiltered()).isTrue();
        assertThat(((GetPostingsParams) server.last(Methods.GET_POSTINGS).params()).filter())
                .hasValue(new PostingsFilter(42, true));
    }

    @Test
    void aSeekShowsTheTermsFromThere() {
        TermsSession session = loaded(100, 1);

        session.seek("m");

        assertThat(server.last(Methods.GET_TERMS).params())
                .isEqualTo(new GetTermsParams(
                        "id", Optional.of(text("m")), TermsModel.TERMS_PAGE, OptionalInt.of(TermsModel.TERMS_BEFORE)));
        server.last(Methods.GET_TERMS).complete(terms(1, null));
        assertThat(session.view().terms().orElseThrow().from()).hasValue(text("m"));
    }

    @Test
    void anotherScreensTermInNoDocumentShowsTheTermsBeforeIt() throws RpcException {
        TermsSession session = loaded(2, 10);

        session.show("body", TermsRowKind.TERMS, text("lampshade"));

        assertThat(server.last(Methods.GET_TERMS).params())
                .isEqualTo(new GetTermsParams(
                        "body",
                        Optional.of(text("lampshade")),
                        TermsModel.TERMS_PAGE,
                        OptionalInt.of(TermsModel.TERMS_BEFORE)));
        server.last(Methods.GET_TERMS)
                .complete(new GetTermsResult(
                        Stream.of("apple", "lamp", "lamps", "large", "lazy")
                                .map(term -> new TermEntry(term, false, 2, 2))
                                .toList(),
                        Optional.empty(),
                        3));
        TermsView view = session.view();
        TermsTermList terms = view.terms().orElseThrow();
        assertThat(terms.selected()).isEqualTo(3);
        assertThat(terms.entries()).extracting(TermEntry::term).contains("lamps", "large");
        assertThat(view.focus()).isEqualTo(TermsColumn.TERMS);
        assertThat(view.note().orElseThrow().key()).isEqualTo("client-terms-in-no-document");
        assertThat(((GetPostingsParams) server.last(Methods.GET_POSTINGS).params()).term())
                .isEqualTo(text("large"));
    }

    @Test
    void aNextPageAsksForNoTermsBefore() {
        TermsSession session = loaded(100, 2);
        server.clear();
        session.seek("t");
        server.last(Methods.GET_TERMS).complete(terms(2, "t2"));

        session.selectRow(TermsColumn.TERMS, 1);

        assertThat(server.last(Methods.GET_TERMS).params())
                .isEqualTo(new GetTermsParams("id", Optional.of(text("t2")), TermsModel.TERMS_PAGE));
    }

    @Test
    void aFailedFetchShowsWhy() {
        TermsSession session = session(100);
        session.start();

        server.last(Methods.GET_TERMS).fail(new RpcException(ErrorCode.FIELD_NOT_FOUND, "No field id"));

        assertThat(session.view().terms().orElseThrow().error()).isPresent();
    }
}
