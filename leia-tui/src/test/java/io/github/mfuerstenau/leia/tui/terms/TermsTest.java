package io.github.mfuerstenau.leia.tui.terms;

import static io.github.mfuerstenau.leia.tui.TestScreens.ctrl;
import static io.github.mfuerstenau.leia.tui.TestScreens.key;
import static org.assertj.core.api.Assertions.assertThat;

import dev.tamboui.tui.event.KeyCode;
import dev.tamboui.tui.event.KeyEvent;
import io.github.mfuerstenau.leia.client.session.ManualScheduler;
import io.github.mfuerstenau.leia.client.session.ScriptedBackend;
import io.github.mfuerstenau.leia.client.terms.TermHit;
import io.github.mfuerstenau.leia.client.terms.TermsSession;
import io.github.mfuerstenau.leia.client.values.PointFormat;
import io.github.mfuerstenau.leia.protocol.ErrorCode;
import io.github.mfuerstenau.leia.protocol.Methods;
import io.github.mfuerstenau.leia.protocol.NotificationSink;
import io.github.mfuerstenau.leia.protocol.RpcException;
import io.github.mfuerstenau.leia.protocol.RpcMethod;
import io.github.mfuerstenau.leia.protocol.app.terms.TermsColumn;
import io.github.mfuerstenau.leia.protocol.app.terms.TermsDocValueSearch;
import io.github.mfuerstenau.leia.protocol.app.terms.TermsDocument;
import io.github.mfuerstenau.leia.protocol.app.terms.TermsDocumentKind;
import io.github.mfuerstenau.leia.protocol.app.terms.TermsRowKind;
import io.github.mfuerstenau.leia.protocol.app.terms.TermsView;
import io.github.mfuerstenau.leia.protocol.document.BytesValue;
import io.github.mfuerstenau.leia.protocol.docvalues.DocValueCount;
import io.github.mfuerstenau.leia.protocol.docvalues.DocValueEntry;
import io.github.mfuerstenau.leia.protocol.docvalues.DocValuesComparison;
import io.github.mfuerstenau.leia.protocol.docvalues.DocValuesStats;
import io.github.mfuerstenau.leia.protocol.docvalues.GetDocValuesComparisonResult;
import io.github.mfuerstenau.leia.protocol.docvalues.GetDocValuesResult;
import io.github.mfuerstenau.leia.protocol.docvalues.GetDocValuesStatsResult;
import io.github.mfuerstenau.leia.protocol.index.DocValuesType;
import io.github.mfuerstenau.leia.protocol.index.Feature;
import io.github.mfuerstenau.leia.protocol.index.IndexField;
import io.github.mfuerstenau.leia.protocol.index.IndexOptions;
import io.github.mfuerstenau.leia.protocol.index.TermStats;
import io.github.mfuerstenau.leia.protocol.index.VectorEncoding;
import io.github.mfuerstenau.leia.protocol.index.VectorSimilarity;
import io.github.mfuerstenau.leia.protocol.job.JobStarted;
import io.github.mfuerstenau.leia.protocol.knn.GetKnnGraphNodeResult;
import io.github.mfuerstenau.leia.protocol.knn.GetKnnGraphNodesResult;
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
import io.github.mfuerstenau.leia.protocol.search.DocValuesNumber;
import io.github.mfuerstenau.leia.protocol.terms.GetPostingsResult;
import io.github.mfuerstenau.leia.protocol.terms.GetTermsResult;
import io.github.mfuerstenau.leia.protocol.terms.Posting;
import io.github.mfuerstenau.leia.protocol.terms.TermEntry;
import io.github.mfuerstenau.leia.tui.TestScreens;
import io.github.mfuerstenau.leia.tui.points.PointFormats;
import io.github.mfuerstenau.leia.tui.text.Words;
import io.github.mfuerstenau.leia.tui.widgets.GoMenu;
import io.github.mfuerstenau.leia.tui.widgets.Jump;
import java.util.List;
import java.util.Optional;
import java.util.OptionalInt;
import java.util.OptionalLong;
import java.util.Set;
import java.util.stream.IntStream;
import java.util.stream.Stream;
import org.jspecify.annotations.Nullable;
import org.junit.jupiter.api.Test;

/**
 * The terms screen (ADR 0007, ADR 0140, ADR 0141): it draws the view of a real terms session over a
 * scripted server, and turns its keys into the session's operations, which the test performs as the
 * app does.
 */
class TermsTest {

    private static IndexField field(String name, int number, IndexOptions indexOptions) {
        return new IndexField(
                name,
                number,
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

    private static IndexField pointField(String name, int number, IndexOptions indexOptions, int bytes) {
        return new IndexField(
                name,
                number,
                indexOptions,
                false,
                false,
                false,
                DocValuesType.NONE,
                1,
                bytes,
                0,
                Optional.empty(),
                Optional.empty(),
                Optional.empty());
    }

    private static IndexField vectorField(String name, int number) {
        return new IndexField(
                name,
                number,
                IndexOptions.NONE,
                false,
                false,
                false,
                DocValuesType.NONE,
                0,
                0,
                8,
                Optional.of(VectorEncoding.FLOAT32),
                Optional.of(VectorSimilarity.COSINE),
                Optional.empty());
    }

    /** {@code id} and {@code body} have postings, {@code rank} has none. */
    private static final List<IndexField> FIELDS = List.of(
            field("id", 0, IndexOptions.DOCS),
            field("rank", 1, IndexOptions.NONE),
            field("body", 2, IndexOptions.DOCS_AND_FREQS_AND_POSITIONS));

    private static BytesValue text(String value) {
        return new BytesValue(value, false);
    }

    private static GetTermsResult page(List<String> terms, @Nullable String next) {
        return new GetTermsResult(
                terms.stream().map(term -> new TermEntry(term, false, 3, 6L)).toList(),
                Optional.ofNullable(next).map(TermsTest::text));
    }

    private static GetPostingsResult postings(List<Integer> docIds, @Nullable Integer nextDoc) {
        return new GetPostingsResult(
                5,
                10,
                docIds.stream().map(doc -> new Posting(doc, false, 2, null)).toList(),
                nextDoc == null ? OptionalInt.empty() : OptionalInt.of(nextDoc));
    }

    /** The terms screen over a terms session, whose operations it performs as the app does. */
    private static final class Play {

        final ScriptedBackend server = new ScriptedBackend();
        final ManualScheduler scheduler = new ManualScheduler();
        final TermsSession session;
        final Terms terms;

        /** The filter of the documents screen that {@code b} reads the postings through. */
        private @Nullable Long filter;

        Play(List<IndexField> fields, Set<Feature> features, int window) {
            session = new TermsSession(
                    1, server, Runnable::run, scheduler, NotificationSink.NONE, fields, features, window, null);
            terms = new Terms(Words.english(), features);
            terms.show(session.start());
        }

        Play(List<IndexField> fields) {
            this(fields, Feature.all(), Terms.WINDOW);
        }

        /** The input of {@code key}, performed on the session. */
        Optional<Terms.Input> key(KeyEvent key) {
            Optional<Terms.Input> input = terms.handleKey(key);
            input.ifPresent(this::apply);
            return input;
        }

        /** The input of {@code jump}, performed on the session. */
        Optional<Terms.Input> jump(Jump jump) {
            Optional<Terms.Input> input = terms.jump(jump);
            input.ifPresent(this::apply);
            return input;
        }

        private void apply(Terms.Input input) {
            TermsView answer = switch (input) {
                case Terms.Input.SelectRow select -> session.selectRow(select.column(), select.row());
                case Terms.Input.Focus focus -> session.focus(focus.column());
                case Terms.Input.Open _ -> session.open();
                case Terms.Input.WalkBack _ -> session.walkBack();
                case Terms.Input.Seek seek -> session.seek(seek.text());
                case Terms.Input.Filter only -> session.filter(filter, only.onlyFiltered());
                case Terms.Input.CountDocValues _ -> session.countDocValues();
                case Terms.Input.CompareDocValues _ -> session.compareDocValues();
                case Terms.Input.DocValuesNumberFormat format -> session.number(format.number());
                default -> null;
            };
            if (answer != null) {
                terms.show(answer);
            }
        }

        /** The documents screen built filter {@code id}, as the app hands it to the session. */
        void filter(long id) {
            filter = id;
            terms.show(session.filter(id, false));
        }

        /** Answers the last call of {@code method} under way with {@code result}, and shows the view. */
        void answer(RpcMethod<?, ?> method, Object result) {
            List<ScriptedBackend.Call> pending = server.pending(method);
            assertThat(pending).as("a call of " + method.name() + " under way").isNotEmpty();
            pending.getLast().complete(result);
            terms.show(session.view());
        }

        /** Fails the last call of {@code method} under way, and shows the view. */
        void fail(RpcMethod<?, ?> method, String message) {
            server.pending(method).getLast().fail(new RpcException(ErrorCode.INTERNAL_ERROR, message));
            terms.show(session.view());
        }

        String render() {
            return render(100);
        }

        String render(int width) {
            return render(width, 12);
        }

        String render(int width, int height) {
            return TestScreens.render(frame -> terms.render(frame, frame.area()), width, height);
        }
    }

    /** The terms of {@code id}, a, b, c and more from d, and the postings of a, 1 and 4 and more from 7, are in. */
    private static Play loaded(Set<Feature> features) {
        Play play = new Play(FIELDS, features, Terms.WINDOW);
        play.answer(Methods.GET_TERMS, page(List.of("a", "b", "c"), "d"));
        play.answer(Methods.GET_POSTINGS, postings(List.of(1, 4), 7));
        assertThat(play.terms.loading()).isFalse();
        return play;
    }

    private static Play loaded() {
        return loaded(Feature.all());
    }

    @Test
    void refusesAndLeavesOutTheKeysTheIndexLacks() {
        Play play = loaded(Set.of(Feature.TERMS, Feature.POSTINGS));

        assertThat(play.terms.keys().text()).contains("/ seek").doesNotContain("E export", "⏎ open doc");
        assertThat(play.key(key('E'))).hasValue(new Terms.Input.Unsupported("Export"));
        play.key(key(KeyCode.ENTER));
        play.key(key(KeyCode.ENTER));
        assertThat(play.key(key(KeyCode.ENTER))).hasValue(new Terms.Input.Unsupported("Open doc"));
        assertThat(loaded().terms.keys().text()).contains("E export", "⏎ open doc");
    }

    @Test
    void listsTheFieldsWithPostingsTheTermsAndThePostings() {
        String screen = loaded().render();

        assertThat(screen).contains("┃id", "┃body", "id (/ seeks)", "│a ", "3     6│", "Postings (5)", "1     2");
        assertThat(screen).doesNotContain("rank");
        // More terms and postings follow.
        assertThat(screen.chars().filter(c -> c == '…').count()).isEqualTo(2);
    }

    @Test
    void theArrowsSelectRowsAndMoveTheFocus() {
        Play play = loaded();

        assertThat(play.key(key(KeyCode.DOWN))).hasValue(new Terms.Input.SelectRow(TermsColumn.FIELDS, 1));
        assertThat(play.terms.view().selectedRow()).hasValue(1);
        assertThat(play.key(key(KeyCode.UP))).hasValue(new Terms.Input.SelectRow(TermsColumn.FIELDS, 0));
        assertThat(play.key(key(KeyCode.RIGHT))).hasValue(new Terms.Input.Focus(TermsColumn.TERMS));
        assertThat(play.key(key(KeyCode.DOWN))).hasValue(new Terms.Input.SelectRow(TermsColumn.TERMS, 1));
        assertThat(play.key(key(KeyCode.LEFT))).hasValue(new Terms.Input.Focus(TermsColumn.FIELDS));
        assertThat(play.key(key(KeyCode.LEFT))).hasValue(new Terms.Input.Consumed());
        assertThat(play.key(key(KeyCode.TAB))).hasValue(new Terms.Input.Focus(TermsColumn.TERMS));
    }

    @Test
    void theWindowOfAListIsDrawnWhereTheSelectionIs() {
        Play play = new Play(FIELDS, Feature.all(), 3);
        play.answer(
                Methods.GET_TERMS,
                page(IntStream.range(0, 40).mapToObj(i -> "t" + i).toList(), null));
        play.key(key(KeyCode.RIGHT));
        for (int i = 0; i < 30; i++) {
            play.key(key(KeyCode.DOWN));
        }

        TermsView view = play.terms.view();
        assertThat(view.terms().orElseThrow().offset()).isEqualTo(27);
        assertThat(view.terms().orElseThrow().entries()).hasSize(7);
        String screen = play.render();
        assertThat(screen).contains("t30").doesNotContain("t0 ", "t20");
        // The tail row shows at the end of the list only.
        assertThat(screen.chars().filter(c -> c == '…').count()).isZero();
    }

    @Test
    void enterMovesRightThenShowsTheSelectedDocument() {
        Play play = loaded();

        assertThat(play.key(key(KeyCode.ENTER))).hasValue(new Terms.Input.Open());
        assertThat(play.terms.view().focus()).isEqualTo(TermsColumn.TERMS);
        assertThat(play.key(key(KeyCode.ENTER))).hasValue(new Terms.Input.Open());
        play.key(key(KeyCode.DOWN));

        assertThat(play.key(key(KeyCode.ENTER)))
                .hasValue(new Terms.Input.Document(
                        new TermsDocument(TermsDocumentKind.POSTING, "id", 4),
                        new TermHit("id", text("a"), 4, 1, 5, 2)));
    }

    @Test
    void ctrlUClearsTheSeekWhereverTheCursorIs() {
        Play play = loaded();
        assertThat(play.key(key('/'))).hasValue(new Terms.Input.Focus(TermsColumn.TERMS));
        assertThat(play.terms.prompting()).isTrue();
        play.key(key('q'));
        play.key(key(KeyCode.LEFT));

        assertThat(play.key(ctrl('u'))).hasValue(new Terms.Input.Seek(""));
        // Ctrl+U on an empty text starts from the first term again too.
        assertThat(play.key(ctrl('u'))).hasValue(new Terms.Input.Seek(""));
    }

    @Test
    void seeksWhileTyping() {
        Play play = loaded();
        play.key(key('/'));

        assertThat(play.key(key('q'))).hasValue(new Terms.Input.Seek("q"));
        assertThat(play.key(key('1'))).hasValue(new Terms.Input.Seek("q1"));
        assertThat(play.render()).contains("id at q1▏");
        play.answer(Methods.GET_TERMS, page(List.of("q1x"), null));
        assertThat(play.render()).contains("q1x");

        assertThat(play.key(key(KeyCode.ESCAPE))).hasValue(new Terms.Input.Consumed());
        assertThat(play.terms.prompting()).isFalse();
        assertThat(play.render()).contains("id at q1 (/ seeks)");
    }

    @Test
    void showsWhyAPageFailed() {
        Play play = new Play(FIELDS);
        play.fail(Methods.GET_TERMS, "unreadable");

        assertThat(play.render()).contains("Cannot read the terms", "unreadable");
    }

    @Test
    void marksThePostingsInTheFilterAndBShowsOnlyThose() {
        Play play = loaded();
        assertThat(play.terms.keys().text()).doesNotContain("filter only");

        play.filter(5);
        play.answer(
                Methods.GET_POSTINGS,
                new GetPostingsResult(
                        2,
                        2,
                        List.of(new Posting(1, false, 2, true), new Posting(4, false, 2, false)),
                        OptionalInt.empty()));
        assertThat(play.render()).contains("Postings (2) · • filter", "• 1");
        assertThat(play.terms.keys().text()).contains("b filter only");

        assertThat(play.key(key('b'))).hasValue(new Terms.Input.Filter(true));
        play.answer(
                Methods.GET_POSTINGS,
                new GetPostingsResult(1, 1, List.of(new Posting(1, false, 2, true)), OptionalInt.empty()));
        assertThat(play.render()).contains("Postings (1) · filter only");
        assertThat(play.terms.keys().text()).contains("b all postings");
    }

    @Test
    void capitalEExportsTheSelectedField() {
        assertThat(loaded().key(key('E'))).hasValue(new Terms.Input.Export("id"));
    }

    private static PointValue intPoint(int value) {
        return new PointValue(List.of(String.format("%08x", value ^ Integer.MIN_VALUE)));
    }

    private static PointCell cell(int min, int max, long size, boolean leaf) {
        return new PointCell(intPoint(min), intPoint(max), size, leaf);
    }

    /** {@code id} has postings; {@code code} postings and int points; {@code price} only double points. */
    private static final List<IndexField> POINT_FIELDS = List.of(
            field("id", 0, IndexOptions.DOCS),
            pointField("code", 1, IndexOptions.DOCS, 4),
            pointField("price", 2, IndexOptions.NONE, 8));

    /** {@code code}'s points row, with its tree in: one segment of 3 points, a root with two leaves. */
    private static Play codeTree() {
        Play play = new Play(POINT_FIELDS);
        play.answer(Methods.GET_TERMS, page(List.of("a"), null));
        play.key(key(KeyCode.DOWN));
        play.key(key(KeyCode.DOWN));
        play.answer(
                Methods.GET_POINT_TREE,
                new GetPointTreeResult(
                        "code",
                        1,
                        1,
                        4,
                        3,
                        3,
                        Optional.of(intPoint(-5)),
                        Optional.of(intPoint(40)),
                        List.of(new PointSegment(0, 0, Optional.of("_0"), 0, 3, 3, 3, intPoint(-5), intPoint(40)))));
        return play;
    }

    @Test
    void listsPointFieldsOnARowOfTheirOwn() {
        String screen = new Play(POINT_FIELDS).render();

        assertThat(screen).contains("id", "code", "code pt 1×4", "price pt 1×8");
        assertThat(screen.indexOf("code pt 1×4")).isGreaterThan(screen.indexOf("code "));
    }

    @Test
    void expandsASegmentDownToALeafAndShowsItsPoints() {
        Play play = codeTree();
        assertThat(play.render()).contains("code · 1 segment · 3 points in 3 docs · as int", "▸ _0  3 pts  -5 … 40");

        play.key(key(KeyCode.RIGHT));
        assertThat(play.key(key(KeyCode.ENTER))).hasValue(new Terms.Input.Open());
        play.answer(
                Methods.GET_POINT_CELL,
                new GetPointCellResult(
                        cell(-5, 40, 3, false),
                        List.of(cell(-5, 7, 2, true), cell(40, 40, 1, true)),
                        List.of(),
                        false));
        assertThat(play.render()).contains("▾ _0  3 pts", "  • 2 pts  -5 … 7", "  • 1 pts  40 … 40");

        play.key(key(KeyCode.DOWN));
        play.key(key(KeyCode.ENTER));
        play.answer(
                Methods.GET_POINT_CELL,
                new GetPointCellResult(
                        cell(-5, 7, 2, true),
                        List.of(),
                        List.of(new LeafPoint(3, false, intPoint(7)), new LeafPoint(8, true, intPoint(-5))),
                        false));
        assertThat(play.render()).contains("Points (2)", "3  7", "8  -5");

        // The focus is on the points now: Enter opens the selected one's document.
        play.key(key(KeyCode.DOWN));
        assertThat(play.key(key(KeyCode.ENTER)))
                .hasValue(new Terms.Input.Document(new TermsDocument(TermsDocumentKind.POINT, "code", 8), null));

        // Collapsing the segment hides its cells.
        play.key(key(KeyCode.LEFT));
        play.key(key(KeyCode.UP));
        play.key(key(KeyCode.ENTER));
        assertThat(play.render()).contains("▸ _0").doesNotContain("• 2 pts");
    }

    @Test
    void tCyclesThePointFormatSharedWithTheDocumentsScreen() {
        PointFormats formats = new PointFormats();
        Play play = codeTree();
        play.terms.withPointFormats(formats);

        assertThat(play.key(key('t'))).hasValue(new Terms.Input.Consumed());

        assertThat(play.render()).contains("as float");
        assertThat(formats.of(pointField("code", 1, IndexOptions.DOCS, 4))).isEqualTo(PointFormat.FLOAT);
    }

    @Test
    void seekAndExportSayTheyWorkOnTermsOnly() {
        Play play = codeTree();

        assertThat(play.key(key('/'))).hasValue(new Terms.Input.Consumed());
        assertThat(play.terms.prompting()).isFalse();
        assertThat(play.render()).contains("/ seeks terms only");
        assertThat(play.key(key('E'))).hasValue(new Terms.Input.Consumed());
        assertThat(play.render()).contains("E exports terms only");
    }

    @Test
    void gsSearchesTheSelectedTermOrThePostingsTerm() {
        Play play = loaded();
        assertThat(play.terms.jumps()).containsExactly(new GoMenu.Target(Jump.SEARCH, "search id for the term"));
        // On the fields column, the selected term.
        assertThat(play.jump(Jump.SEARCH)).hasValue(new Terms.Input.Search("id", text("a")));

        play.key(key(KeyCode.RIGHT));
        play.key(key(KeyCode.DOWN));
        assertThat(play.jump(Jump.SEARCH)).hasValue(new Terms.Input.Search("id", text("b")));
        // On the postings column, the postings' term, which is a's until b's are in.
        play.key(key(KeyCode.RIGHT));
        assertThat(play.jump(Jump.SEARCH)).hasValue(new Terms.Input.Search("id", text("a")));
    }

    @Test
    void gsNeedsSearchAndWorksOnTermsOnly() {
        Play play = loaded(Set.of(Feature.TERMS, Feature.POSTINGS));
        assertThat(play.terms.jumps()).isEmpty();
        assertThat(play.jump(Jump.SEARCH)).hasValue(new Terms.Input.Unsupported("Search term"));

        // A runtime searches a term with term queries alone (ADR 0058).
        Play runtime = loaded(Set.of(Feature.TERMS, Feature.POSTINGS, Feature.TERM_SEARCH));
        assertThat(runtime.terms.jumps()).extracting(GoMenu.Target::jump).containsExactly(Jump.SEARCH);
        assertThat(runtime.jump(Jump.SEARCH)).hasValue(new Terms.Input.Search("id", text("a")));

        Play points = codeTree();
        assertThat(points.jump(Jump.SEARCH)).hasValue(new Terms.Input.Consumed());
        assertThat(points.render()).contains("g s searches terms only");
    }

    @Test
    void leavingTheScreenEndsTheNotes() {
        Play play = codeTree();
        play.jump(Jump.SEARCH);
        assertThat(play.render()).contains("g s searches terms only");

        play.terms.leave();
        assertThat(play.render()).doesNotContain("terms only");
    }

    @Test
    void anotherScreensTermInNoDocumentShowsTheTermsAroundItWithANote() throws Exception {
        Play play = loaded();

        play.terms.show(play.session.show("body", TermsRowKind.TERMS, text("lampshade")));
        play.answer(
                Methods.GET_TERMS,
                new GetTermsResult(
                        Stream.of("lamp", "lamps", "large")
                                .map(term -> new TermEntry(term, false, 3, 6L))
                                .toList(),
                        Optional.empty(),
                        2));

        // The terms before it above, the focus on them, the note on their bottom border (ADR 0164).
        String screen = play.render();
        assertThat(screen).contains("lamp ", "lamps", "large", "lampshade is in no document: the terms around it");
        assertThat(play.render(60)).contains("┗ lampshade… ┛");
        play.terms.leave();
        assertThat(play.render()).doesNotContain("in no document");
    }

    @Test
    void thePointTreeTitleFitsItsPanel() {
        Play play = codeTree();
        play.jump(Jump.SEARCH);

        // Too narrow for the whole title: it leaves out the segments, inside the corners.
        assertThat(play.render(120).lines().findFirst().orElseThrow())
                .contains("┌ code · g s searches terms only · 3 points in 3 docs · as int ─")
                .doesNotContain("segment");
        // Narrower than the note: the title is cut and the corner stays.
        assertThat(play.render(60).lines().findFirst().orElseThrow()).contains("┓┌ c", "┐┌ Points");
    }

    private static KnnGraphNode node(int ord, int docId, int topLevel) {
        return new KnnGraphNode(ord, docId, false, topLevel);
    }

    private static final KnnGraphNode ENTRY = node(17, 18, 1);

    private static final List<IndexField> VECTOR_FIELDS =
            List.of(field("id", 0, IndexOptions.DOCS), vectorField("embedding", 1));

    /**
     * {@code id} has postings, {@code embedding} vectors, with its graphs in: {@code _0} with 20
     * vectors on two levels, entry ord 17, and {@code _1} without a graph.
     */
    private static Play graphTerms() {
        Play play = new Play(VECTOR_FIELDS);
        play.answer(Methods.GET_TERMS, page(List.of("a"), null));
        play.key(key(KeyCode.DOWN));
        play.answer(Methods.GET_KNN_GRAPH, graphResult());
        return play;
    }

    /** The graphs of {@code embedding}, as {@link #graphTerms} describes them. */
    private static GetKnnGraphResult graphResult() {
        return new GetKnnGraphResult(
                "embedding",
                8,
                VectorEncoding.FLOAT32,
                VectorSimilarity.COSINE,
                List.of(
                        new KnnGraphSegment(
                                0,
                                0,
                                Optional.of("_0"),
                                0,
                                21,
                                20,
                                Optional.of(new KnnGraphShape(List.of(20, 2), ENTRY, OptionalInt.of(16)))),
                        new KnnGraphSegment(1, 0, Optional.of("_1"), 21, 5, 5, Optional.empty())));
    }

    private static GetKnnGraphNodeResult neighbours(KnnGraphNode node, List<KnnGraphLevel> levels) {
        return new GetKnnGraphNodeResult(0, node, levels);
    }

    @Test
    void listsVectorFieldsOnARowOfTheirOwnWithTheirSegments() {
        Play play = graphTerms();

        assertThat(play.terms.showsGraph()).isTrue();
        assertThat(play.render(140))
                .contains(
                        "embedding hnsw 8d",
                        "embedding · 2 segments · 25 vectors · cosine",
                        "▸ _0  20 vectors · 2 levels · M 16",
                        "_1  5 vectors · no graph",
                        "⏎ on a node shows its",
                        "neighbours.");
        assertThat(play.terms.keys().text()).contains("< walk back");
    }

    @Test
    void expandsASegmentAndALevelAndWalksFromNodeToNode() {
        Play play = graphTerms();
        play.key(key(KeyCode.RIGHT));
        assertThat(play.key(key(KeyCode.ENTER))).hasValue(new Terms.Input.Open());
        assertThat(play.render()).contains("▾ _0", "entry  ord 17 · doc 18", "▸ L1  2 nodes", "▸ L0  20 nodes");

        // L0 fetches its first page.
        play.key(key(KeyCode.DOWN));
        play.key(key(KeyCode.DOWN));
        play.key(key(KeyCode.DOWN));
        play.key(key(KeyCode.ENTER));
        play.answer(Methods.GET_KNN_GRAPH_NODES, new GetKnnGraphNodesResult(20, List.of(node(0, 0, 0), node(1, 2, 1))));
        assertThat(play.render())
                .contains("▾ L0  20 nodes", "ord 0 · doc 0", "ord 1 · doc 2 · top L1", "⏎ more (2 of 20)");

        // A node's neighbours, by level; the focus moves to them.
        play.key(key(KeyCode.DOWN));
        play.key(key(KeyCode.DOWN));
        play.key(key(KeyCode.ENTER));
        play.answer(
                Methods.GET_KNN_GRAPH_NODE,
                neighbours(
                        node(1, 2, 1),
                        List.of(
                                new KnnGraphLevel(1, List.of(new KnnGraphNeighbour(ENTRY, 0.75f))),
                                new KnnGraphLevel(
                                        0,
                                        List.of(
                                                new KnnGraphNeighbour(node(0, 0, 0), 0.9312f),
                                                new KnnGraphNeighbour(
                                                        new KnnGraphNode(5, 6, true, 0), 1.1744533e-5f))))));
        assertThat(play.render())
                .contains(
                        " ord 1 ",
                        "Lvl    Ord   Doc  Top   Score",
                        "node     1     2  L1",
                        "L1      17    18  L1   0.7500",
                        "L0       0     0  L0   0.9312",
                        "         5     6  L0   1.2e-5");

        // Enter walks on to the selected neighbour; g d opens its document.
        play.key(key(KeyCode.DOWN));
        assertThat(play.jump(Jump.DOCUMENT))
                .hasValue(new Terms.Input.Document(new TermsDocument(TermsDocumentKind.VECTOR, "embedding", 0), null));
        assertThat(play.key(key(KeyCode.ENTER))).hasValue(new Terms.Input.Open());
        play.answer(
                Methods.GET_KNN_GRAPH_NODE,
                neighbours(
                        node(0, 0, 0),
                        List.of(new KnnGraphLevel(0, List.of(new KnnGraphNeighbour(node(1, 2, 1), 0.9312f))))));
        assertThat(play.render())
                .contains(" ord 1 › 0 ", "node     0     0  L0")
                .doesNotContain("L1      17");

        // < goes back, without a fetch, to where the walk came from.
        assertThat(play.key(key('<'))).hasValue(new Terms.Input.WalkBack());
        assertThat(play.render()).contains(" ord 1 ", "L1      17    18").doesNotContain("› 0");
        play.key(key('<'));
        assertThat(play.render()).contains("the walk's first node");
    }

    @Test
    void theNeighboursColumnIsNoWiderThanTheGraphsNeed() {
        Play play = graphTerms();

        // Ordinals and documents of four digits fit the postings' width, which leaves the rest to the
        // middle column.
        String top = play.render(80).lines().findFirst().orElseThrow();
        assertThat(top.substring(top.indexOf("┌ Neighbours"))).hasSize(34);
    }

    @Test
    void aSegmentWithoutAGraphSaysSo() {
        Play play = graphTerms();
        play.key(key(KeyCode.RIGHT));
        play.key(key(KeyCode.DOWN));

        play.key(key(KeyCode.ENTER));
        assertThat(play.render()).contains("no graph in this segment");
        assertThat(play.key(key('/'))).hasValue(new Terms.Input.Consumed());
        assertThat(play.render()).contains("/ seeks terms only");
    }

    @Test
    void keysPastTheFieldsWaitForTheTreeOrGraphs() {
        Play play = new Play(VECTOR_FIELDS);
        play.answer(Methods.GET_TERMS, page(List.of("a"), null));
        play.key(key(KeyCode.DOWN));
        assertThat(play.terms.waiting()).isFalse();

        play.key(key(KeyCode.RIGHT));
        assertThat(play.terms.waiting()).isTrue();
        play.answer(Methods.GET_KNN_GRAPH, graphResult());
        assertThat(play.terms.waiting()).isFalse();
    }

    @Test
    void theGraphNeedsItsFeature() {
        Play play = new Play(VECTOR_FIELDS, Set.of(Feature.TERMS, Feature.POSTINGS, Feature.KNN_VECTORS), Terms.WINDOW);
        play.answer(Methods.GET_TERMS, page(List.of("a"), null));

        play.key(key(KeyCode.DOWN));
        assertThat(play.server.pending(Methods.GET_KNN_GRAPH)).isEmpty();
        assertThat(play.render()).contains("doesn't", "read HNSW graphs.");
        play.key(key(KeyCode.RIGHT));
        assertThat(play.key(key(KeyCode.ENTER))).hasValue(new Terms.Input.Unsupported("HNSW graph"));
        assertThat(play.terms.keys().text()).doesNotContain("< back");
    }

    @Test
    void aLongWalkLeavesOutItsStart() {
        assertThat(Terms.walkTitle(Words.english(), List.of("1", "2", "3"), 30)).isEqualTo(" ord 1 › 2 › 3 ");
        assertThat(Terms.walkTitle(Words.english(), List.of("100", "200", "300", "400"), 19))
                .isEqualTo(" ord … › 300 › 400 ");
    }

    private static IndexField docValuesField(String name, int number, IndexOptions options, DocValuesType type) {
        return new IndexField(
                name,
                number,
                options,
                false,
                false,
                false,
                type,
                0,
                0,
                0,
                Optional.empty(),
                Optional.empty(),
                options == IndexOptions.NONE ? Optional.empty() : Optional.of(new TermStats(1, 1, 1)));
    }

    /** {@code brand} has terms and sorted doc values, {@code price} sorted numeric doc values alone. */
    private static final List<IndexField> DOC_VALUES_FIELDS = List.of(
            docValuesField("brand", 0, IndexOptions.DOCS, DocValuesType.SORTED),
            docValuesField("price", 1, IndexOptions.NONE, DocValuesType.SORTED_NUMERIC));

    /** {@code brand}'s doc values row, its values Acme and Bolt in, with {@code features}. */
    private static Play brandValues(Set<Feature> features) {
        Play play = new Play(DOC_VALUES_FIELDS, features, Terms.WINDOW);
        play.answer(Methods.GET_TERMS, page(List.of("acme", "bolt"), null));
        play.key(key(KeyCode.DOWN));
        assertThat(play.terms.showsDocValues()).isTrue();
        play.answer(
                Methods.GET_DOC_VALUES,
                new GetDocValuesResult(
                        DocValuesType.SORTED,
                        List.of(new DocValueEntry(text("Acme"), 2), new DocValueEntry(text("Bolt"), 1)),
                        Optional.empty(),
                        0));
        return play;
    }

    private static Play brandValues() {
        return brandValues(Feature.all());
    }

    @Test
    void listsDocValuesOnARowOfTheirOwnWithTheValuesOfASortedField() {
        Play play = brandValues();

        assertThat(play.render()).contains("brand dv", "price dv", "Value", "Segs", "Acme", "Bolt", "sorted");
        assertThat(play.render()).contains("s counts the doc values.", "= compares them with the terms.");
        assertThat(play.terms.keys().sections().toString()).contains("count", "compare with terms");
    }

    @Test
    void sCountsAndEqualsComparesTheDocValues() {
        Play play = brandValues();

        assertThat(play.key(key('s'))).hasValue(new Terms.Input.CountDocValues());
        play.answer(Methods.START_DOC_VALUES_STATS, new JobStarted(7));
        assertThat(play.terms.docValuesRunning()).isTrue();
        assertThat(play.render()).contains("counting… 0 docs read");
        play.scheduler.advance(10);
        play.answer(
                Methods.GET_DOC_VALUES_STATS,
                new GetDocValuesStatsResult(
                        3,
                        Optional.of(new DocValuesStats(
                                "brand",
                                DocValuesType.SORTED,
                                3,
                                0,
                                3,
                                2,
                                false,
                                List.of(new DocValueCount(text("Acme"), 2), new DocValueCount(text("Bolt"), 1)),
                                List.of(),
                                OptionalLong.empty(),
                                OptionalLong.empty(),
                                OptionalInt.empty(),
                                OptionalInt.empty()))));
        assertThat(play.terms.docValuesRunning()).isFalse();
        assertThat(play.render()).contains("Docs with a value", "Distinct", "Most docs");

        assertThat(play.key(key('='))).hasValue(new Terms.Input.CompareDocValues());
        play.answer(Methods.START_DOC_VALUES_COMPARISON, new JobStarted(8));
        play.scheduler.advance(10);
        play.answer(
                Methods.GET_DOC_VALUES_COMPARISON,
                new GetDocValuesComparisonResult(
                        4,
                        Optional.of(new DocValuesComparison(
                                "brand",
                                0,
                                2,
                                2,
                                List.of(text("Acme"), text("Bolt")),
                                List.of(text("acme"), text("bolt")),
                                2,
                                2,
                                2,
                                0))));
        assertThat(play.render(120, 24))
                .contains("In both", "Doc values only", "Terms only", "dv only: Acme, Bolt", "terms only: acme, bolt");
    }

    @Test
    void enterAndGsSearchTheSelectedValue() {
        Play play = brandValues();
        play.key(key(KeyCode.RIGHT));
        play.key(key(KeyCode.DOWN));

        Terms.Input bolt = new Terms.Input.SearchDocValue(
                new TermsDocValueSearch("brand", DocValuesNumber.LONG, false, List.of("Bolt")));
        assertThat(play.key(key(KeyCode.ENTER))).hasValue(bolt);
        assertThat(play.terms.jumps()).containsExactly(new GoMenu.Target(Jump.SEARCH, "search brand for the value"));
        assertThat(play.jump(Jump.SEARCH)).hasValue(bolt);

        Play without = brandValues(Set.of(Feature.TERMS, Feature.POSTINGS, Feature.DOC_VALUES));
        without.key(key(KeyCode.RIGHT));
        assertThat(without.key(key(KeyCode.ENTER))).hasValue(new Terms.Input.Unsupported("Search doc values"));
        assertThat(without.terms.jumps()).isEmpty();
    }

    @Test
    void aNumericRowCountsAndCyclesItsNumberFormatButNeitherListsNorCompares() {
        Play play = brandValues();
        play.key(key(KeyCode.DOWN));
        assertThat(play.terms.showsDocValues()).isTrue();
        assertThat(play.render()).contains("Only sorted doc values list", "sorted numeric · long");

        assertThat(play.key(key('t'))).hasValue(new Terms.Input.DocValuesNumberFormat(DocValuesNumber.DOUBLE));
        assertThat(play.render()).contains("sorted numeric · double");
        assertThat(play.key(key('='))).hasValue(new Terms.Input.Consumed());
        assertThat(play.render()).contains("= works on sorted doc values only");
        assertThat(play.key(key('/'))).hasValue(new Terms.Input.Consumed());
        assertThat(play.terms.prompting()).isFalse();
        assertThat(play.key(key('s'))).hasValue(new Terms.Input.CountDocValues());

        // On the sorted row, t says it works on numbers only.
        play.key(key(KeyCode.UP));
        assertThat(play.key(key('t'))).hasValue(new Terms.Input.Consumed());
        assertThat(play.render()).contains("t works on numbers only");
    }

    @Test
    void slashSeeksTheValues() {
        Play play = brandValues();

        assertThat(play.key(key('/'))).hasValue(new Terms.Input.Focus(TermsColumn.TERMS));
        assertThat(play.terms.prompting()).isTrue();
        play.key(key('B'));
        play.answer(
                Methods.GET_DOC_VALUES,
                new GetDocValuesResult(
                        DocValuesType.SORTED, List.of(new DocValueEntry(text("Bolt"), 1)), Optional.empty(), 0));
        assertThat(play.render()).contains("brand at B▏", "Bolt");
    }
}
